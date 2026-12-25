package dev.ixa;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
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
        if (action == 0) {
            erupt(level, p);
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
        boolean done = action == 1 ? barrage(level, p) : execution(level, p);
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

    private static void erupt(ServerLevel level, ServerPlayer p) {
        HitResult hit = p.pick(AIM_RANGE, 1.0F, false);
        Vec3 at = hit.getLocation();
        if (hit.getType() == HitResult.Type.MISS) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
            at = new Vec3(at.x, y, at.z);
        }
        SpikeEntity.spawn(level, p, SpikeEntity.ERUPT, at.add(0, -3, 0), new Vec3(0, 1, 0), 20, 120, 0, 40, null, 0);
        sound(level, at, 0.6F);
    }

    private static boolean barrage(ServerLevel level, ServerPlayer p) {
        Vec3 target = aimPoint(p);
        double back = Math.toRadians(p.getYRot()) - Math.PI / 2; // angle pointing behind the player
        for (int i = 0; i < 10; i++) {
            double a = back + Math.toRadians(-112.5 + 25 * i);
            double r = (i % 2 == 0) ? 24 : 42;
            double x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
            Vec3 from = new Vec3(x, p.getY() + 10, z);
            HitResult down = level.clip(new ClipContext(from, from.add(0, -50, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
            Vec3 base = down.getType() == HitResult.Type.MISS ? new Vec3(x, p.getY(), z) : down.getLocation();
            Vec3 dir = target.subtract(base).normalize();
            double maxTip = 120 + target.distanceTo(base) + 40;
            int launch = 24 + i * 3;
            int life = launch + (int) Math.ceil((maxTip - 120) / SpikeEntity.BARRAGE_SPEED) + 12;
            SpikeEntity.spawn(level, p, SpikeEntity.BARRAGE, base, dir, 20, 120, i * 2, life, null, maxTip);
            sound(level, base, 0.5F);
        }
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
