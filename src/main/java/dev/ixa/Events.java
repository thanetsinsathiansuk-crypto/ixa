package dev.ixa;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = IxaMod.ID)
public class Events {
    private static final String LEFT = "ixaFrozenLeft", HAD_NO_AI = "ixaHadNoAi";

    static void freeze(LivingEntity e, int ticks) {
        CompoundTag data = e.getPersistentData();
        if (e instanceof Mob mob) {
            if (!data.contains(LEFT)) data.putBoolean(HAD_NO_AI, mob.isNoAi());
            mob.setNoAi(true);
        }
        data.putInt(LEFT, ticks);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        CompoundTag data = e.getPersistentData();
        if (!data.contains(LEFT)) return;
        int left = data.getInt(LEFT) - 1;
        e.setDeltaMovement(Vec3.ZERO);
        if (left > 0) {
            data.putInt(LEFT, left);
            return;
        }
        if (e instanceof Mob mob) mob.setNoAi(data.getBoolean(HAD_NO_AI));
        data.remove(LEFT);
        data.remove(HAD_NO_AI);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) BlockBreaker.tick();
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent event) {
        BlockBreaker.clear();
    }
}
