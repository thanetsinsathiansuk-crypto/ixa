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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

import java.util.UUID;

/** The thrown lance. The entity stays at the launch point; the lance position is derived from its age. */
public class ThrownLance extends Entity {
    public static final double SPEED = 20, RANGE = 400;
    public static final int RADIUS = 75; // 150 blocks wide
    public static final int BOOM_TICKS = 30, RETURN_TICKS = 16;

    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(ThrownLance.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> IMPACT = SynchedEntityData.defineId(ThrownLance.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DIST = SynchedEntityData.defineId(ThrownLance.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> DIR = SynchedEntityData.defineId(ThrownLance.class, EntityDataSerializers.VECTOR3);

    private UUID ownerId;
    private boolean hitsBlock;

    public ThrownLance(EntityType<? extends ThrownLance> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    static void spawn(ServerLevel level, ServerPlayer p) {
        ThrownLance t = new ThrownLance(IxaMod.THROWN.get(), level);
        Vec3 start = p.getEyePosition(), look = p.getLookAngle();
        HitResult block = level.clip(new ClipContext(start, start.add(look.scale(RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        t.setPos(start);
        t.ownerId = p.getUUID();
        t.hitsBlock = block.getType() != HitResult.Type.MISS;
        t.entityData.set(OWNER, p.getId());
        t.entityData.set(DIST, (float) block.getLocation().distanceTo(start));
        t.entityData.set(DIR, look.toVector3f());
        p.getMainHandItem().getOrCreateTag().putLong(IxaItem.BACK_AT, level.getGameTime() + 100);
        level.addFreshEntity(t);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, 0);
        entityData.define(IMPACT, -1000);
        entityData.define(DIST, 0F);
        entityData.define(DIR, new Vector3f(0, 0, 1));
    }

    public int ownerEntityId() { return entityData.get(OWNER); }
    /** Age at which the lance hit, or -1000 while still flying. */
    public int impactAge() { return entityData.get(IMPACT); }
    public float distance() { return entityData.get(DIST); }
    public Vector3f dir() { return new Vector3f(entityData.get(DIR)); }

    @Override
    public void tick() {
        if (!(level() instanceof ServerLevel level)) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(ownerId);
        if (p == null || p.level() != level || !p.isAlive()) {
            discard();
            return;
        }
        if (impactAge() == -1000) {
            fly(level, p);
        } else if (tickCount >= impactAge() + BOOM_TICKS + RETURN_TICKS) {
            setBackAt(p, 0);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 3.0F, 0.8F);
            discard();
        }
    }

    private void fly(ServerLevel level, ServerPlayer p) {
        Vec3 d = new Vec3(dir());
        double end = Math.min(tickCount * SPEED, distance());
        Vec3 a = position().add(d.scale((tickCount - 1) * SPEED));
        Vec3 b = position().add(d.scale(end));
        double nearest = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(2))) {
            if (e == p || !e.isAlive() || e.isSpectator()) continue;
            AABB box = e.getBoundingBox().inflate(1);
            Vec3 at = box.contains(a) ? a : box.clip(a, b).orElse(null);
            if (at != null) nearest = Math.min(nearest, at.distanceTo(position()));
        }
        particle(level, ParticleTypes.SOUL_FIRE_FLAME, b, 20, 0.8);
        if (nearest < Double.MAX_VALUE) {
            entityData.set(DIST, (float) nearest);
            explode(level, p, position().add(d.scale(nearest)));
        } else if (end >= distance()) {
            if (hitsBlock) explode(level, p, b);
            else { // nothing within range: come straight back
                entityData.set(IMPACT, tickCount - BOOM_TICKS);
                setBackAt(p, level.getGameTime() + RETURN_TICKS);
            }
        }
    }

    private void explode(ServerLevel level, ServerPlayer p, Vec3 at) {
        entityData.set(IMPACT, tickCount);
        setBackAt(p, level.getGameTime() + BOOM_TICKS + RETURN_TICKS);
        BlockBreaker.crater(level, at, RADIUS, p.position());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(RADIUS))) {
            if (e == p || e.distanceToSqr(at) > RADIUS * RADIUS) continue;
            e.invulnerableTime = 0;
            e.hurt(level.damageSources().playerAttack(p), 2000F);
        }
        particle(level, ParticleTypes.EXPLOSION_EMITTER, at, 120, 25);
        particle(level, ParticleTypes.FLAME, at, 1500, 20);
        particle(level, ParticleTypes.SOUL_FIRE_FLAME, at, 1000, 30);
        particle(level, ParticleTypes.LARGE_SMOKE, at, 800, 35);
        particle(level, new DustParticleOptions(new Vector3f(0.8F, 0F, 0.1F), 4F), at, 1500, 40);
        particle(level, ParticleTypes.SONIC_BOOM, at, 30, 20);
        for (int i = 0; i < 12; i++) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) continue;
            double angle = Math.PI * 2 * i / 12, r = 20 + (i % 3) * 20;
            bolt.moveTo(at.x + Math.cos(angle) * r, at.y, at.z + Math.sin(angle) * r);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 30F, 0.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 30F, 0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 30F, 0.5F);
    }

    private static void setBackAt(ServerPlayer p, long time) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(IxaMod.LANCE.get()) && s.hasTag() && s.getTag().contains(IxaItem.BACK_AT))
                s.getTag().putLong(IxaItem.BACK_AT, time);
        }
    }

    private static void particle(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread) {
        for (ServerPlayer p : level.players())
            level.sendParticles(p, type, true, at.x, at.y, at.z, count, spread, spread, spread, 0.3);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return true; }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
