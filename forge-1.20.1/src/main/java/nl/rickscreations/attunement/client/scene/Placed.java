package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import nl.rickscreations.attunement.client.render.Corners;

/** Puts vertices somewhere else, more see-through, and counts them. */
final class Placed implements Corners {
    private final VertexConsumer out;
    private final PoseStack.Pose pose;
    private final float alpha;
    int count;

    /** @param pose null when the vertices are in the right place already */
    Placed(VertexConsumer out, PoseStack.Pose pose, float alpha) {
        this.out = out;
        this.pose = pose;
        this.alpha = alpha;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        count++;
        if (pose == null) out.vertex(x, y, z);
        else out.vertex(pose.pose(), x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        out.color(r, g, b, Math.round(a * alpha));
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        out.uv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        out.uv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        if (pose == null) out.normal(x, y, z);
        else out.normal(pose.normal(), x, y, z);
        return this;
    }

    @Override
    public void endVertex() {
        out.endVertex();
    }
}
