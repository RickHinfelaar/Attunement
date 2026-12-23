package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/** Puts vertices somewhere else, more see-through, and counts them. */
final class Placed implements VertexConsumer {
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
        if (pose == null) out.addVertex(x, y, z);
        else out.addVertex(pose, x, y, z);
        // Fluids do not say this. Whoever does is simply ignored after it.
        out.setOverlay(OverlayTexture.NO_OVERLAY);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        out.setColor(r, g, b, Math.round(a * alpha));
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        out.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        out.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        if (pose == null) out.setNormal(x, y, z);
        else {
            Vector3f n = pose.transformNormal(x, y, z, new Vector3f());
            out.setNormal(n.x, n.y, n.z);
        }
        return this;
    }
}
