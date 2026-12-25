package dev.ixa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.ixa.ThrownLance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class ThrownRenderer extends EntityRenderer<ThrownLance> {
    public ThrownRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(ThrownLance e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThrownLance e, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        float age = e.tickCount + partial;
        Vector3f dir = e.dir();
        int impact = e.impactAge();
        boolean hit = impact != -1000;
        float since = hit ? age - impact : -1;
        Vector3f hitPoint = new Vector3f(dir).mul(e.distance());
        Vector3f at = new Vector3f(dir).mul((float) Math.min(age * ThrownLance.SPEED, e.distance()));
        Vector3f facing = new Vector3f(dir);

        if (hit && since >= ThrownLance.BOOM_TICKS) { // flying home
            Entity owner = e.level().getEntity(e.ownerEntityId());
            if (owner != null) {
                Vec3 home = owner.getEyePosition(partial).subtract(e.position()).add(0, -0.4, 0);
                float k = Mth.clamp((since - ThrownLance.BOOM_TICKS) / ThrownLance.RETURN_TICKS, 0, 1);
                at = new Vector3f(hitPoint).lerp(home.toVector3f(), k * k);
                facing = home.toVector3f().sub(hitPoint).normalize();
            }
        }

        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), facing));
        ps.mulPose(Axis.YP.rotationDegrees(age * 60));
        float scale = 4F * Mth.clamp(at.length() / 8F, 0.25F, 1F);
        ps.scale(scale, scale, scale);
        LanceRenderer.draw(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(Mesh.WHITE)), Mesh.GLOW);
        ps.popPose();

        if (hit && since >= 0 && since < ThrownLance.BOOM_TICKS && e.distance() > 0) {
            // only real impacts glow; a miss sets the age straight to the return phase
            ps.pushPose();
            ps.translate(hitPoint.x, hitPoint.y, hitPoint.z);
            blast(ps, buffers, since);
            ps.popPose();
        }
    }

    private static void blast(PoseStack ps, MultiBufferSource buffers, float t) {
        float life = t / ThrownLance.BOOM_TICKS;
        float grow = 1 - (float) Math.pow(1 - Mth.clamp(t / 14F, 0, 1), 3);
        float fade = 1 - life;
        float r = ThrownLance.RADIUS * grow;

        // black spikes bursting in every direction
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(Mesh.WHITE));
        for (int i = 0; i < 18; i++) {
            float y = 1 - 2 * (i + 0.5F) / 18, s = Mth.sqrt(1 - y * y), a = i * 2.39996323F;
            ps.pushPose();
            ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                    new Vector3f(Mth.cos(a) * s, y, Mth.sin(a) * s)));
            float len = r * (0.8F + (i % 3) * 0.2F);
            Mesh.cluster(ps, solid, len, 7 * fade, len, 7, 6);
            ps.popPose();
        }

        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        sphere(ps, glow, r * 0.45F, 255, 235, 220, (int) (230 * fade * fade));
        sphere(ps, glow, r * 0.75F, 220, 20, 40, (int) (120 * fade));
        sphere(ps, glow, r * 1.15F, 110, 0, 160, (int) (60 * fade));
        for (int i = 0; i < 3; i++) { // shock rings
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(i * 28 - 28));
            ps.mulPose(Axis.XP.rotationDegrees(i * 17));
            ring(ps, glow, r * (1.3F + i * 0.2F), 6 * fade + 1, 255, 40, 60, (int) (220 * fade));
            ps.popPose();
        }
        // pillar of light
        float w = 9 * fade;
        for (int i = 0; i < 12; i++) {
            float a0 = Mth.TWO_PI * i / 12, a1 = Mth.TWO_PI * (i + 1) / 12;
            quad(ps, glow, 255, 60, 80, (int) (180 * fade),
                    Mth.cos(a0) * w, -40, Mth.sin(a0) * w, Mth.cos(a1) * w, -40, Mth.sin(a1) * w,
                    Mth.cos(a1) * w, 220, Mth.sin(a1) * w, Mth.cos(a0) * w, 220, Mth.sin(a0) * w);
        }
    }

    private static void sphere(PoseStack ps, VertexConsumer vc, float r, int red, int green, int blue, int alpha) {
        int lat = 12, lon = 24;
        for (int i = 0; i < lat; i++) {
            float p0 = Mth.PI * i / lat - Mth.HALF_PI, p1 = Mth.PI * (i + 1) / lat - Mth.HALF_PI;
            for (int j = 0; j < lon; j++) {
                float a0 = Mth.TWO_PI * j / lon, a1 = Mth.TWO_PI * (j + 1) / lon;
                quad(ps, vc, red, green, blue, alpha,
                        r * Mth.cos(p0) * Mth.cos(a0), r * Mth.sin(p0), r * Mth.cos(p0) * Mth.sin(a0),
                        r * Mth.cos(p0) * Mth.cos(a1), r * Mth.sin(p0), r * Mth.cos(p0) * Mth.sin(a1),
                        r * Mth.cos(p1) * Mth.cos(a1), r * Mth.sin(p1), r * Mth.cos(p1) * Mth.sin(a1),
                        r * Mth.cos(p1) * Mth.cos(a0), r * Mth.sin(p1), r * Mth.cos(p1) * Mth.sin(a0));
            }
        }
    }

    private static void ring(PoseStack ps, VertexConsumer vc, float r, float width, int red, int green, int blue, int alpha) {
        for (int i = 0; i < 64; i++) {
            float a0 = Mth.TWO_PI * i / 64, a1 = Mth.TWO_PI * (i + 1) / 64, o = r + width;
            quad(ps, vc, red, green, blue, alpha,
                    Mth.cos(a0) * r, 0, Mth.sin(a0) * r, Mth.cos(a1) * r, 0, Mth.sin(a1) * r,
                    Mth.cos(a1) * o, 0, Mth.sin(a1) * o, Mth.cos(a0) * o, 0, Mth.sin(a0) * o);
        }
    }

    /** Emits both windings so the glow is visible from inside too. */
    private static void quad(PoseStack ps, VertexConsumer vc, int r, int g, int b, int a, float... p) {
        for (int i = 0; i < 4; i++) vertex(ps, vc, p, i, r, g, b, a);
        for (int i = 3; i >= 0; i--) vertex(ps, vc, p, i, r, g, b, a);
    }

    private static void vertex(PoseStack ps, VertexConsumer vc, float[] p, int i, int r, int g, int b, int a) {
        vc.vertex(ps.last().pose(), p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownLance e) {
        return Mesh.WHITE;
    }
}
