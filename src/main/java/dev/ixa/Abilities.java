package dev.ixa;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Abilities {
    private static final int COOLDOWN = 200; // 10 s
    private static final double AIM_RANGE = 100;

    public static void cast(ServerPlayer p, int action) {
        if (p.isSpectator() || !p.getMainHandItem().is(IxaMod.LANCE.get())) return;
        ServerLevel level = p.serverLevel();
        if (IxaItem.isThrown(p.getMainHandItem(), level)) return;
        if (action == 0) {
            stab(level, p);
            return;
        }
        String key = action == 1 ? "ixaBarrageReady" : "ixaExecuteReady";
        long now = level.getServer().getTickCount();
        long ready = p.getPersistentData().getLong(key);
        // the second test discards values saved during an earlier server session
        if (ready > now && ready - now <= COOLDOWN) {
            sync(p, now);
            return;
        }
        boolean done = action == 1 ? throwLance(level, p) : execution(level, p);
        if (done) p.getPersistentData().putLong(key, now + COOLDOWN);
        sync(p, now);
    }

    private static void sync(ServerPlayer p, long now) {
        Net.sync(p, left(p, "ixaBarrageReady", now), left(p, "ixaExecuteReady", now));
    }

    private static int left(ServerPlayer p, String key, long now) {
        long d = p.getPersistentData().getLong(key) - now;
        return d > 0 && d <= COOLDOWN ? (int) d : 0;
    }

    private static Vec3 aimPoint(ServerPlayer p) {
        return p.pick(AIM_RANGE, 1.0F, false).getLocation();
    }

    private static final double PORTAL_DISTANCE = 100;
    private static final double SIDE_ANGLE = 75; // degrees away from the look direction

    /** A portal opens beside the player and a spike stabs out of it toward the crosshair. */
    private static void stab(ServerLevel level, ServerPlayer p) {
        Vec3 aim = aimPoint(p);
        boolean right = !p.getPersistentData().getBoolean("ixaRight");
        p.getPersistentData().putBoolean("ixaRight", right); // alternate sides
        double a = Math.toRadians(p.getYRot() + (right ? SIDE_ANGLE : -SIDE_ANGLE));
        Vec3 portal = p.getEyePosition().add(-Math.sin(a) * PORTAL_DISTANCE, 15, Math.cos(a) * PORTAL_DISTANCE);
        double reach = aim.distanceTo(portal) + 15;
        SpikeEntity.spawn(level, p, SpikeEntity.STAB, portal, aim.subtract(portal).normalize(),
                20, (float) reach, 0, 42, null, reach);
        sound(level, p.position(), 0.6F);
    }

    private static boolean throwLance(ServerLevel level, ServerPlayer p) {
        ThrownLance.spawn(level, p);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 3.0F, 0.6F);
        return true;
    }

    private static boolean execution(ServerLevel level, ServerPlayer p) {
        Vec3 start = p.getEyePosition();
        Vec3 end = aimPoint(p);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, end,
                new AABB(start, end).inflate(2), Abilities::canTarget, start.distanceToSqr(end) + 1);
        if (hit == null) return false; // no cooldown when nothing is targeted
        LivingEntity target = (LivingEntity) hit.getEntity();
        Events.freeze(target, 150);

        Vec3 center = target.getBoundingBox().getCenter();
        for (int i = 0; i < 20; i++) {
            // Fibonacci sphere: 20 evenly spread directions
            double y = 1 - 2 * (i + 0.5) / 20;
            double r = Math.sqrt(1 - y * y);
            double a = i * 2.39996323;
            Vec3 out = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            Vec3 portal = center.add(out.scale(100));
            SpikeEntity.spawn(level, p, SpikeEntity.PORTAL, portal, out.scale(-1), 30, 150, 20 + i * 4, 140, target, 130);
        }
        sound(level, center, 0.4F);
        return true;
    }

    private static boolean canTarget(Entity e) {
        return e instanceof LivingEntity l && l.isAlive() && !(e instanceof ArmorStand) && !e.isSpectator();
    }

    static void sound(ServerLevel level, Vec3 at, float pitch) {
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 6.0F, pitch);
    }
}
