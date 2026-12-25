package dev.ixa;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(IxaMod.ID)
public class IxaMod {
    public static final String ID = "ixalance";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);

    public static final RegistryObject<Item> LANCE = ITEMS.register("ixa", IxaItem::new);
    public static final RegistryObject<EntityType<SpikeEntity>> SPIKE = ENTITIES.register("spike",
            () -> EntityType.Builder.<SpikeEntity>of(SpikeEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(32).updateInterval(20)
                    .noSave().noSummon().fireImmune().build("spike"));

    public static final RegistryObject<EntityType<ThrownLance>> THROWN = ENTITIES.register("thrown",
            () -> EntityType.Builder.<ThrownLance>of(ThrownLance::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(32).updateInterval(20)
                    .noSave().noSummon().fireImmune().build("thrown"));

    public IxaMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) e.accept(LANCE);
        });
        Net.register();
    }
}
