package dev.ixa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 3D lance: white/silver cone, mechanical guard, dark grip. */
public class LanceRenderer extends BlockEntityWithoutLevelRenderer {
    public LanceRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack ps,
                             MultiBufferSource buffers, int light, int overlay) {
        var level = Minecraft.getInstance().level;
        if (level != null && context != ItemDisplayContext.GUI && dev.ixa.IxaItem.isThrown(stack, level)) return;
        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        draw(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(Mesh.WHITE)), light);
        ps.popPose();
    }

    static void draw(PoseStack ps, VertexConsumer vc, int light) {
        ps.pushPose();
        // grip and pommel
        cylinder(ps, vc, -0.55F, -0.10F, 0.045F, 0.045F, 8, 0x1A1A1F, light);
        for (int i = 0; i < 5; i++) cylinder(ps, vc, -0.50F + i * 0.08F, -0.47F + i * 0.08F, 0.055F, 0.055F, 8, 0x3A3A44, light);
        cylinder(ps, vc, -0.65F, -0.55F, 0.01F, 0.075F, 6, 0xB8BCC6, light);
        // guard: flared collar, red core ring, four fins
        cylinder(ps, vc, -0.10F, 0.04F, 0.07F, 0.19F, 8, 0x50545E, light);
        cylinder(ps, vc, 0.04F, 0.09F, 0.19F, 0.19F, 8, 0x8A0016, Mesh.GLOW);
        cylinder(ps, vc, 0.09F, 0.20F, 0.19F, 0.12F, 8, 0xC8CCD6, light);
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90 * i + 45));
            ps.translate(0.17, 0, 0);
            ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-14));
            cylinder(ps, vc, -0.05F, 0.42F, 0.04F, 0.002F, 4, 0xD8DCE6, light);
            ps.popPose();
        }
        // conical blade with silver spiral ridges
        cylinder(ps, vc, 0.20F, 1.55F, 0.12F, 0.001F, 16, 0xF2F3F7, light);
        ps.translate(0, 0.20, 0);
        for (int i = 0; i < 2; i++)
            Mesh.strand(ps, vc, 1.33F, 0.12F, 0.016F, 2F, (float) Math.PI * i, 0, 32, 4, 0x9CA3B2, light);
        ps.popPose();
    }

    private static void cylinder(PoseStack ps, VertexConsumer vc, float y0, float y1, float r0, float r1,
                                 int sides, int rgb, int light) {
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (Math.PI * 2 * i / sides), a1 = (float) (Math.PI * 2 * (i + 1) / sides);
            int c = (i % 2 == 0) ? rgb : Mesh.shade(rgb, 0.85F);
            Mesh.quad(ps, vc, v(a0, r0, y0), v(a1, r0, y0), v(a1, r1, y1), v(a0, r1, y1), c, light);
            Mesh.quad(ps, vc, v(a0, 0, y0), v(a1, 0, y0), v(a1, r0, y0), v(a0, r0, y0), c, light);
        }
    }

    private static org.joml.Vector3f v(float a, float r, float y) {
        return new org.joml.Vector3f((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
    }
}
