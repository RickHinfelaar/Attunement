package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Receives corners under the names that newer versions of the game use, so the drawing code is the same everywhere. */
public interface Corners extends VertexConsumer {
    VertexConsumer addVertex(float x, float y, float z);

    VertexConsumer setColor(int r, int g, int b, int a);

    VertexConsumer setUv(float u, float v);

    VertexConsumer setUv1(int u, int v);

    VertexConsumer setUv2(int u, int v);

    VertexConsumer setNormal(float x, float y, float z);

    @Override
    default VertexConsumer vertex(double x, double y, double z) {
        return addVertex((float) x, (float) y, (float) z);
    }

    @Override
    default VertexConsumer color(int r, int g, int b, int a) {
        return setColor(r, g, b, a);
    }

    @Override
    default VertexConsumer uv(float u, float v) {
        return setUv(u, v);
    }

    @Override
    default VertexConsumer overlayCoords(int u, int v) {
        return setUv1(u, v);
    }

    @Override
    default VertexConsumer uv2(int u, int v) {
        return setUv2(u, v);
    }

    @Override
    default VertexConsumer normal(float x, float y, float z) {
        return setNormal(x, y, z);
    }

    @Override
    default void endVertex() {}

    @Override
    default void defaultColor(int r, int g, int b, int a) {}

    @Override
    default void unsetDefaultColor() {}
}
