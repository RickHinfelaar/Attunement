package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * What a scene draws. The game only takes shapes that it draws later, when an error would stop the game. So the corners
 * are kept here first, and only what is complete goes to the game.
 */
final class Drawing {
    private final SubmitNodeCollector out;
    private final Map<RenderType, Corners> open = new LinkedHashMap<>();
    private int order;

    Drawing(SubmitNodeCollector out) {
        this.out = out;
    }

    SubmitNodeCollector collector() {
        return out;
    }

    VertexConsumer getBuffer(RenderType type) {
        return open.computeIfAbsent(type, t -> new Corners());
    }

    /** Hands in what was drawn so far. What comes after this is drawn over it. */
    void endBatch() {
        if (open.isEmpty()) return;
        var layer = out.order(order++);
        // The corners are in their place already.
        PoseStack nowhere = new PoseStack();
        open.forEach((type, c) -> layer.submitCustomGeometry(nowhere, type, (pose, to) -> c.put(to)));
        open.clear();
    }

    /** Drops what was not handed in yet: after an error it can hold half a shape. */
    void forget() {
        open.clear();
    }

    /** Corners in one row of numbers, as a big scene has thousands of them in every frame. */
    private static final class Corners implements VertexConsumer {
        /** x, y, z, colour, u, v, overlay, light and the three of the normal. Decimals are kept as their bits. */
        private static final int SIZE = 11;

        private int[] data = new int[256 * SIZE];
        /** Where the last corner starts, and where the next one will. */
        private int at, end;

        void put(VertexConsumer to) {
            for (int i = 0; i < end; i += SIZE)
                to.addVertex(decimal(i), decimal(i + 1), decimal(i + 2))
                        .setColor(data[i + 3])
                        .setUv(decimal(i + 4), decimal(i + 5))
                        .setUv1((short) data[i + 6], data[i + 6] >> 16)
                        .setUv2((short) data[i + 7], data[i + 7] >> 16)
                        .setNormal(decimal(i + 8), decimal(i + 9), decimal(i + 10));
        }

        private float decimal(int i) {
            return Float.intBitsToFloat(data[i]);
        }

        private void set(int i, float value) {
            data[at + i] = Float.floatToRawIntBits(value);
        }

        private static int pair(int u, int v) {
            return u & 0xffff | v << 16;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            at = end;
            end += SIZE;
            if (end > data.length) data = Arrays.copyOf(data, data.length * 2);
            set(0, x);
            set(1, y);
            set(2, z);
            data[at + 3] = -1;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255);
        }

        @Override
        public VertexConsumer setColor(int color) {
            data[at + 3] = color;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            set(4, u);
            set(5, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            data[at + 6] = pair(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            data[at + 7] = pair(u, v);
            return this;
        }

        // New in 26.3.
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            set(8, x);
            set(9, y);
            set(10, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
