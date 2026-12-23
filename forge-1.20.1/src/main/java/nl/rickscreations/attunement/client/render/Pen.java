package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Sends corners under the names that newer versions of the game use. Here a corner has to be closed: after its normal,
 * or after its colour when that is all it has.
 */
public final class Pen {
    private final VertexConsumer out;
    private final boolean onlyColor;

    private Pen(VertexConsumer out, boolean onlyColor) {
        this.out = out;
        this.onlyColor = onlyColor;
    }

    public static Pen textured(VertexConsumer out) {
        return new Pen(out, false);
    }

    public static Pen colored(VertexConsumer out) {
        return new Pen(out, true);
    }

    public Pen addVertex(PoseStack.Pose pose, float x, float y, float z) {
        out.vertex(pose.pose(), x, y, z);
        return this;
    }

    public Pen setColor(int r, int g, int b, int a) {
        out.color(r, g, b, a);
        if (onlyColor) out.endVertex();
        return this;
    }

    public Pen setColor(float r, float g, float b, float a) {
        return setColor((int) (r * 255), (int) (g * 255), (int) (b * 255), (int) (a * 255));
    }

    public Pen setColor(int argb) {
        return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    public Pen setUv(float u, float v) {
        out.uv(u, v);
        return this;
    }

    public Pen setUv2(int u, int v) {
        out.uv2(u, v);
        return this;
    }

    public Pen setNormal(PoseStack.Pose pose, float x, float y, float z) {
        out.normal(pose.normal(), x, y, z).endVertex();
        return this;
    }
}
