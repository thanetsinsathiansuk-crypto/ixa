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
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = IxaMod.ID, value = Dist.CLIENT)
public class ClientEvents {
    private static final KeyMapping BARRAGE = key("barrage", GLFW.GLFW_KEY_V);
    private static final KeyMapping EXECUTE = key("execute", GLFW.GLFW_KEY_C);
    private static int barrageLeft, executeLeft;
    private static boolean attackHeld, aiming;
    private static int shake, flash;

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
        while (BARRAGE.consumeClick()) { /* V is handled as hold to aim, release to throw */ }
        boolean wants = BARRAGE.isDown() && holding() && barrageLeft == 0 && mc.screen == null;
        if (aiming && !wants && !BARRAGE.isDown() && holding() && mc.screen == null)
            Net.CHANNEL.sendToServer(new Net.Cast(1));
        aiming = wants;
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof dev.ixa.ThrownLance t) || t.impactAge() == -1000 || t.distance() <= 0) continue;
            int since = t.tickCount - t.impactAge();
            if (since >= 0 && since <= 2) {
                shake = 30;
                flash = 8;
            }
        }
        while (EXECUTE.consumeClick()) if (holding()) Net.CHANNEL.sendToServer(new Net.Cast(2));
    }

    @SubscribeEvent
    public static void zoom(ViewportEvent.ComputeFov event) {
        if (aiming) event.setFOV(event.getFOV() * 0.2);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        if (aiming) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if (shake <= 0) return;
        double time = System.nanoTime() / 1.0E7;
        float power = shake / 30F * 3F;
        event.setRoll(event.getRoll() + (float) Math.sin(time) * power);
        event.setPitch(event.getPitch() + (float) Math.cos(time * 1.3) * power);
    }

    private static void scope(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.gui.Font font, int w, int h) {
        int cx = w / 2, cy = h / 2, r = h * 45 / 100;
        for (int y = 0; y < h; y++) {
            int dy = y - cy;
            int half = Math.abs(dy) < r ? (int) Math.sqrt(r * r - dy * dy) : 0;
            g.fill(0, y, cx - half, y + 1, 0xFF000000);
            g.fill(cx + half, y, w, y + 1, 0xFF000000);
        }
        g.fill(cx - r, cy, cx - 4, cy + 1, 0xFFB0081C);
        g.fill(cx + 4, cy, cx + r, cy + 1, 0xFFB0081C);
        g.fill(cx, cy - r, cx + 1, cy - 4, 0xFFB0081C);
        g.fill(cx, cy + 4, cx + 1, cy + r, 0xFFB0081C);
        g.fill(cx, cy, cx + 1, cy + 1, 0xFFFF0000);
        var player = Minecraft.getInstance().player;
        var hit = player.pick(400, 1F, false);
        String text = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                ? "---" : (int) hit.getLocation().distanceTo(player.getEyePosition()) + " m";
        g.drawString(font, text, cx + 8, cy + 8, 0xFF5555);
    }

    @Mod.EventBusSubscriber(modid = IxaMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(IxaMod.SPIKE.get(), SpikeRenderer::new);
            e.registerEntityRenderer(IxaMod.THROWN.get(), ThrownRenderer::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(BARRAGE);
            e.register(EXECUTE);
        }

        @SubscribeEvent
        public static void hud(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("scope", (gui, g, partial, w, h) -> {
                if (aiming) scope(g, gui.getFont(), w, h);
                if (flash > 0) g.fill(0, 0, w, h, (flash * 25) << 24 | 0xFFE0E0);
            });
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
