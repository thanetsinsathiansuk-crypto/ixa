package dev.ixa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ixa.IxaMod;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** Procedural geometry, all built along +Y. */
final class Mesh {
    static final ResourceLocation WHITE = new ResourceLocation(IxaMod.ID, "textures/white.png");
    static final int GLOW = LightTexture.FULL_BRIGHT;

    /** Tapered tube whose centre follows a helix. t runs 0 (base) to 1 (tip). */
    static void strand(PoseStack ps, VertexConsumer vc, float length, float helix, float thick, float turns,
                       float phase, float from, int segments, int sides, int rgb, int light) {
        for (int i = 0; i < segments; i++) {
            float t0 = from + (1 - from) * i / segments;
            float t1 = from + (1 - from) * (i + 1) / segments;
            for (int s = 0; s < sides; s++) {
                float a0 = (float) (Math.PI * 2 * s / sides), a1 = (float) (Math.PI * 2 * (s + 1) / sides);
                Vector3f p0 = point(length, helix, thick, turns, phase, t0, a0);
                Vector3f p1 = point(length, helix, thick, turns, phase, t0, a1);
                Vector3f p2 = point(length, helix, thick, turns, phase, t1, a1);
                Vector3f p3 = point(length, helix, thick, turns, phase, t1, a0);
                // flat shading: alternate faces slightly so the twist reads
                quad(ps, vc, p0, p1, p2, p3, (s % 2 == 0) ? rgb : shade(rgb, 0.7F), light);
            }
        }
    }

    private static Vector3f point(float length, float helix, float thick, float turns, float phase, float t, float a) {
        float taper = (float) Math.pow(Math.max(0, 1 - t), 0.75);
        float h = phase + t * turns * (float) (Math.PI * 2);
        float cx = (float) Math.cos(h) * helix * taper, cz = (float) Math.sin(h) * helix * taper;
        float r = thick * taper;
        return new Vector3f(cx + (float) Math.cos(a + h) * r, t * length, cz + (float) Math.sin(a + h) * r);
    }

    static void quad(PoseStack ps, VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, int light) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a));
        if (n.lengthSquared() < 1.0E-8F) n = new Vector3f(c).sub(b).cross(new Vector3f(d).sub(b));
        if (n.lengthSquared() < 1.0E-8F) n.set(0, 1, 0);
        n.normalize();
        for (Vector3f v : new Vector3f[]{a, b, c, d}) {
            vc.vertex(ps.last().pose(), v.x, v.y, v.z)
                    .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255)
                    .uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                    .normal(ps.last().normal(), n.x, n.y, n.z).endVertex();
        }
    }

    static int shade(int rgb, float k) {
        return ((int) ((rgb >> 16 & 255) * k) << 16) | ((int) ((rgb >> 8 & 255) * k) << 8) | (int) ((rgb & 255) * k);
    }
}
