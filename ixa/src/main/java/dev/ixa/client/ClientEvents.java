package dev.ixa.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.ixa.IxaMod;
import dev.ixa.Net;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = IxaMod.ID, value = Dist.CLIENT)
public class ClientEvents {
    private static final KeyMapping BARRAGE = key("barrage", GLFW.GLFW_KEY_V);
    private static final KeyMapping EXECUTE = key("execute", GLFW.GLFW_KEY_C);
    private static int barrageLeft, executeLeft;
    private static boolean attackHeld;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.ixalance." + name, InputConstants.Type.KEYSYM, code, "key.categories.ixalance");
    }

    public static void setCooldowns(int barrage, int execute) {
        barrageLeft = barrage;
        executeLeft = execute;
    }

    private static boolean holding() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getMainHandItem().is(IxaMod.LANCE.get());
    }

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || !holding()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (attackHeld) return; // one spike per click
        attackHeld = true;
        Minecraft.getInstance().player.swing(InteractionHand.MAIN_HAND);
        Net.CHANNEL.sendToServer(new Net.Cast(0));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyAttack.isDown()) attackHeld = false;
        if (mc.player == null) {
            barrageLeft = executeLeft = 0;
            return;
        }
        if (mc.isPaused()) return;
        if (barrageLeft > 0) barrageLeft--;
        if (executeLeft > 0) executeLeft--;
        while (BARRAGE.consumeClick()) if (holding()) Net.CHANNEL.sendToServer(new Net.Cast(1));
        while (EXECUTE.consumeClick()) if (holding()) Net.CHANNEL.sendToServer(new Net.Cast(2));
    }

    @Mod.EventBusSubscriber(modid = IxaMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(IxaMod.SPIKE.get(), SpikeRenderer::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(BARRAGE);
            e.register(EXECUTE);
        }

        @SubscribeEvent
        public static void hud(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("cooldowns", (gui, g, partial, w, h) -> {
                if (!holding()) return;
                g.drawString(gui.getFont(), label("V", barrageLeft), w / 2 + 100, h - 32, 0xFFFFFF);
                g.drawString(gui.getFont(), label("C", executeLeft), w / 2 + 100, h - 20, 0xFFFFFF);
            });
        }

        private static String label(String key, int ticks) {
            return key + ": " + (ticks > 0 ? (ticks + 19) / 20 + "s" : "READY");
        }
    }
}
