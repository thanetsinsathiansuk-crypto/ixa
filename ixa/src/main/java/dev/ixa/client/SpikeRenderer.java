package dev.ixa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ixa.SpikeEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class SpikeRenderer extends EntityRenderer<SpikeEntity> {
    private static final int BLACK = 0x0C0A0E, CRIMSON = 0xB0081C;

    public SpikeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(SpikeEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(SpikeEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        float age = e.tickCount + partial;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(Mesh.WHITE));
        float fade = Mth.clamp((e.life() - age) / 10F, 0, 1);
        if (e.mode() == SpikeEntity.PORTAL) {
            float open = Mth.clamp(age / 15F, 0, 1) * fade;
            portal(ps, vc, e.dir(), 20 * open, age);
        }
        double tip = e.tipAt(age);
        if (tip <= 0.1) return;
        float length = e.length();
        float radius = e.width() / 2 * (e.mode() == SpikeEntity.PORTAL ? fade : 1);
        float from = (float) Math.max(0, 1 - tip / length); // hide what is still inside ground or portal
        Vector3f d = e.dirAt(age);
        float shift = (float) tip - length;

        ps.pushPose();
        ps.translate(d.x * shift, d.y * shift, d.z * shift);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d));
        for (int i = 0; i < 4; i++) {
            float phase = (float) (Math.PI / 2 * i);
            Mesh.strand(ps, vc, length, radius * 0.55F, radius * 0.45F, 2.5F, phase, from, 36, 6, BLACK, 0x400040);
            // glowing vein riding on the outside of each strand
            Mesh.strand(ps, vc, length, radius * 0.98F, radius * 0.045F, 2.5F, phase, from, 36, 4, CRIMSON, Mesh.GLOW);
        }
        ps.popPose();
    }

    private static void portal(PoseStack ps, VertexConsumer vc, Vector3f dir, float radius, float age) {
        if (radius <= 0.1F) return;
        ps.pushPose();
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dir));
        int n = 48;
        for (int i = 0; i < n; i++) {
            float a0 = (float) (Math.PI * 2 * i / n), a1 = (float) (Math.PI * 2 * (i + 1) / n);
            Vector3f center = new Vector3f(0, 0, 0);
            Mesh.quad(ps, vc, center, at(a0, radius * 0.9F, 0), at(a1, radius * 0.9F, 0), center, 0x020003, Mesh.GLOW);
            float w = (float) Math.sin(a0 * 6 + age * 0.3F);
            int color = w > 0 ? 0x8A0016 : 0x2A0038;
            Mesh.quad(ps, vc, at(a0, radius * 0.9F, 0), at(a0 + 0.1F, radius, 0.2F),
                    at(a1 + 0.1F, radius, 0.2F), at(a1, radius * 0.9F, 0), color, Mesh.GLOW);
        }
        ps.popPose();
    }

    private static Vector3f at(float a, float r, float y) {
        return new Vector3f((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
    }

    @Override
    public ResourceLocation getTextureLocation(SpikeEntity e) {
        return Mesh.WHITE;
    }
}
