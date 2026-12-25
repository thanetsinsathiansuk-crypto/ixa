package dev.ixa;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One spike. The entity stays at its anchor; only the tip distance along DIR changes. */
public class SpikeEntity extends Entity {
    public static final int ERUPT = 0, BARRAGE = 1, PORTAL = 2;
    public static final double BARRAGE_SPEED = 8, PORTAL_SPEED = 10;

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DELAY = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MAX_TIP = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> DIR = SynchedEntityData.defineId(SpikeEntity.class, EntityDataSerializers.VECTOR3);

    private UUID owner, target;
    private Vec3 safeSpot = Vec3.ZERO;
    private double carved;
    private final Set<UUID> hit = new HashSet<>();

    public SpikeEntity(EntityType<? extends SpikeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    static void spawn(ServerLevel level, ServerPlayer owner, int mode, Vec3 anchor, Vec3 dir,
                      float width, float length, int delay, int life, LivingEntity target, double maxTip) {
        SpikeEntity s = new SpikeEntity(IxaMod.SPIKE.get(), level);
        s.setPos(anchor);
        s.owner = owner.getUUID();
        s.safeSpot = owner.position();
        s.target = target == null ? null : target.getUUID();
        s.entityData.set(MODE, mode);
        s.entityData.set(DELAY, delay);
        s.entityData.set(LIFE, life);
        s.entityData.set(WIDTH, width);
        s.entityData.set(LENGTH, length);
        s.entityData.set(MAX_TIP, (float) maxTip);
        s.entityData.set(DIR, dir.toVector3f());
        level.addFreshEntity(s);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(MODE, 0);
        entityData.define(DELAY, 0);
        entityData.define(LIFE, 40);
        entityData.define(WIDTH, 20F);
        entityData.define(LENGTH, 120F);
        entityData.define(MAX_TIP, 0F);
        entityData.define(DIR, new Vector3f(0, 1, 0));
    }

    public int mode() { return entityData.get(MODE); }
    public int delay() { return entityData.get(DELAY); }
    public int life() { return entityData.get(LIFE); }
    public float width() { return entityData.get(WIDTH); }
    public float length() { return entityData.get(LENGTH); }
    public Vector3f dir() { return new Vector3f(entityData.get(DIR)); }

    /** Distance of the tip from the anchor at this age (ticks since spawn). */
    public double tipAt(float age) {
        float t = age - delay();
        if (t <= 0) return 0;
        float len = length();
        if (mode() == ERUPT) {
            if (t < 8) return len * easeOut(t / 8);
            float retract = Mth.clamp((age - (life() - 10)) / 10F, 0, 1);
            return len * (1 - retract * retract);
        }
        if (mode() == BARRAGE) {
            if (t < 10) return len * easeOut(t / 10);
            float fly = age - (24 + delay() / 2 * 3); // launches 3 ticks apart
            return fly <= 0 ? len : Math.min(entityData.get(MAX_TIP), len + fly * BARRAGE_SPEED);
        }
        return Math.min(entityData.get(MAX_TIP), t * PORTAL_SPEED);
    }

    /** Barrage spikes rise vertically, then tilt toward the aim point. */
    public Vector3f dirAt(float age) {
        Vector3f aim = dir();
        if (mode() != BARRAGE) return aim;
        float k = Mth.clamp((age - delay() - 8) / 10F, 0, 1);
        return new Vector3f(0, 1, 0).lerp(aim, k).normalize();
    }

    private static float easeOut(float x) {
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }

    @Override
    public void tick() {
        // no super.tick(): anchors below the world must not be removed
        if (!(level() instanceof ServerLevel level)) return;
        if (tickCount >= life()) {
            discard();
            return;
        }
        if (target != null && level.getEntity(target) instanceof LivingEntity t && t.isAlive()) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(position());
            // keep tracking until the tip is close
            if (tipAt(tickCount) < to.length() - PORTAL_SPEED) entityData.set(DIR, to.normalize().toVector3f());
        }
        if (mode() == PORTAL && tickCount == life() - 10) burst(level);

        int flightStart = mode() == BARRAGE ? 24 + delay() / 2 * 3 : delay();
        if (tickCount <= flightStart) return;

        double tip = tipAt(tickCount);
        if (tip <= carved) return;
        Vec3 d = new Vec3(dir());
        Vec3 from = position().add(d.scale(carved));
        Vec3 to = position().add(d.scale(tip));
        double radius = width() / 2;
        BlockBreaker.add(level, from, to, radius, safeSpot);
        damage(level, from, to, radius);
        particles(level, ParticleTypes.EXPLOSION_EMITTER, to, 1, radius / 3);
        particles(level, ParticleTypes.LARGE_SMOKE, to, 30, radius / 2);
        if (tickCount % 4 == 0) Abilities.sound(level, to, 0.7F);
        carved = tip;
    }

    private void damage(ServerLevel level, Vec3 from, Vec3 to, double radius) {
        ServerPlayer p = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (p == null) return;
        float amount = mode() == PORTAL ? 100F : 150F;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius + 4))) {
            if (e == p || !e.isAlive() || hit.contains(e.getUUID())) continue;
            Vec3 c = e.getBoundingBox().getCenter();
            double reach = radius + e.getBbWidth() / 2;
            if (BlockBreaker.distSqr(c.x, c.y, c.z, from, to) > reach * reach) continue;
            hit.add(e.getUUID());
            e.invulnerableTime = 0; // let every spike land
            e.hurt(level.damageSources().playerAttack(p), amount);
        }
    }

    private void burst(ServerLevel level) {
        Vec3 d = new Vec3(dir());
        for (int i = 0; i < 8; i++) {
            Vec3 at = position().add(d.scale(tipAt(tickCount) - i * length() / 10));
            particles(level, ParticleTypes.LARGE_SMOKE, at, 15, 5);
            particles(level, new DustParticleOptions(new Vector3f(0.6F, 0F, 0.05F), 4F), at, 20, 6);
        }
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread) {
        for (ServerPlayer p : level.players())
            level.sendParticles(p, type, true, at.x, at.y, at.z, count, spread, spread, spread, 0.05);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return true; }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
