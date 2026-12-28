package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Gives every face of a block as the game would draw it, with the light and the shade in its corners. */
public final class Quads implements VertexConsumer {
    public interface To {
        void take(ChunkSectionLayer layer, BakedQuad quad, PoseStack.Pose at, int[] colors, int[] light);
    }

    private final ChunkSectionLayer layer;
    private final To to;

    private Quads(ChunkSectionLayer layer, To to) {
        this.layer = layer;
        this.to = to;
    }

    /** @param hide leaves out faces that are against another block */
    public static void read(
            BlockAndTintGetter level, BlockPos pos, BlockState state, PoseStack pose, boolean hide, To to) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        var parts =
                blocks.getBlockModel(state).collectParts(level, pos, state, RandomSource.create(state.getSeed(pos)));
        pose.pushPose();
        try {
            blocks.getModelRenderer()
                    .tesselateBlock(
                            level, parts, state, pos, pose, l -> new Quads(l, to), hide, OverlayTexture.NO_OVERLAY);
        } finally {
            // A block that fails must not move the ones after it.
            pose.popPose();
        }
    }

    @Override
    public void putBulkData(
            PoseStack.Pose at,
            BakedQuad quad,
            float[] shade,
            float r,
            float g,
            float b,
            float a,
            int[] light,
            int overlay) {
        int[] colors = new int[4], lights = new int[4];
        for (int i = 0; i < 4; i++) {
            colors[i] = ARGB.multiply(
                    ARGB.colorFromFloat(a, shade[i] * r, shade[i] * g, shade[i] * b),
                    quad.bakedColors().color(i));
            lights[i] = LightTexture.lightCoordsWithEmission(light[i], quad.lightEmission());
        }
        to.take(layer, quad, at, colors, lights);
    }

    // The renderer only hands in whole faces.

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return this;
    }

    @Override
    public VertexConsumer setColor(int color) {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }
}
