package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.core.look.Reveal;

/**
 * The visible faces of the old and new block, cut into pixels. Each pixel shows the old or the new texture,
 * depending on the style and the progress. Rebuilt only when that changes.
 */
public final class BlockMesh {
    /** One face as the block renderer would draw it, with its shading and light. */
    private static final class Face {
        final float[] x = new float[4],
                y = new float[4],
                z = new float[4],
                u = new float[4],
                v = new float[4],
                r = new float[4],
                g = new float[4],
                b = new float[4],
                bl = new float[4],
                sl = new float[4];
        float nx, ny, nz;
        RenderType type;
        TextureAtlasSprite sprite;
        /** Biome colour and the like, without shade. */
        float[] tint = {1, 1, 1};

        int cols, rows;
        /** When each pixel flips. */
        float[] at;

        float mix(float[] a, float s, float t) {
            return (a[0] * (1 - s) + a[3] * s) * (1 - t) + (a[1] * (1 - s) + a[2] * s) * t;
        }

        /** Tint and shade together. */
        float[] light(float s, float t) {
            return new float[] {mix(r, s, t), mix(g, s, t), mix(b, s, t)};
        }

        float[] average() {
            return Colors.times(Colors.average(sprite), light(0.5f, 0.5f));
        }

        float[] pixel(float s, float t) {
            return Colors.times(Colors.at(sprite, mix(u, s, t), mix(v, s, t)), light(s, t));
        }

        /** The side it is on, or -1 for slanted faces such as those of plants. */
        int side() {
            return Math.abs(ny) > 0.9f
                    ? ny > 0 ? 1 : 0
                    : Math.abs(nz) > 0.9f ? nz > 0 ? 3 : 2 : Math.abs(nx) > 0.9f ? nx > 0 ? 5 : 4 : -1;
        }
    }

    /** A piece ready to draw. Eleven numbers per corner. */
    private record Piece(RenderType type, float[] data, float nx, float ny, float nz) {
        /** The game does not draw the back of a face, so there is no need to send it. */
        boolean faces(float x, float y, float z) {
            return towards(data, 11, x, y, z);
        }
    }

    /** True when this eye, relative to the block, is on the front of a quad. */
    static boolean towards(float[] c, int step, float x, float y, float z) {
        float ax = c[2 * step] - c[0], ay = c[2 * step + 1] - c[1], az = c[2 * step + 2] - c[2];
        float bx = c[3 * step] - c[step], by = c[3 * step + 1] - c[step + 1], bz = c[3 * step + 2] - c[step + 2];
        return (ay * bz - az * by) * (x - c[0]) + (az * bx - ax * bz) * (y - c[1]) + (ax * by - ay * bx) * (z - c[2])
                > 0;
    }

    /** A glowing pixel: corners, strength, and a colour between the old and the new block there. */
    record Glow(float[] corners, float strength, int color) {}

    /** What a chip of the new block looks like. */
    public record Chip(TextureAtlasSprite sprite, int color) {}

    private final List<Face> now = new ArrayList<>(), old = new ArrayList<>();
    private final List<Piece> pieces = new ArrayList<>();
    /** How the old block looks on each side, and on the whole. */
    private final float[][] before = new float[7][];

    private final List<Chip> chips = new ArrayList<>();
    /** The new block on average. */
    final int color;
    /** The new block has no model that fits, so its texture is on another shape. */
    final boolean borrowed;

    final List<Glow> glow = new ArrayList<>();
    /** The outside of the block, for the soft shine over all of it. */
    final List<float[]> shell = new ArrayList<>();

    private int builtStep = Integer.MIN_VALUE;
    /** Pixels along one side of a block. */
    final int size;
    /** Light and blocks around it when this was made. */
    final long surroundings;
    /** When the surroundings were last compared. */
    long looked;

    private final boolean fade;
    /** How much of the progress one pixel takes to melt from the old into the new texture. */
    private final float blend;

    BlockMesh(ClientLevel level, ChargingBlock s, String style, float softness, int size, long surroundings) {
        blend = softness;
        this.size = size;
        this.surroundings = surroundings;
        fade = style.equals("fade");
        boolean covers = s.to.isSolidRender(level, s.pos), solid = s.old.isSolidRender(level, s.pos);
        // The neighbours do not draw the faces behind a full block, so then the old shape stays and only gets a new
        // skin.
        if (!(solid && !covers)) capture(level, s.to, s, now);
        borrowed = now.isEmpty() && !s.to.isAir();
        if (borrowed) {
            capture(level, s.old, s, now);
            if (now.isEmpty()) box(level, s, now);
            reskin(level, s);
        }
        List<Face> was = s.hidden ? old : new ArrayList<>();
        capture(level, s.old, s, was);
        measure(was);
        color = Colors.pack(average(now.isEmpty() ? was : now));
        for (Face f : now) chips.add(new Chip(f.sprite, Colors.pack(f.tint)));
        for (Face f : now.isEmpty() ? was : now) shell.add(corners(f, 0, 0, 1, 1, 0.004f));
        Reveal reveal = Reveal.get(style);
        for (Face f : now) cut(f, reveal, s, size);
        for (Face f : old) cut(f, reveal, s, size);
    }

    /** Changes when a face could look different: other light, or another block next to it. */
    static long surroundings(ClientLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        long h = 0;
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 1; y++)
                for (int z = -1; z <= 1; z++) {
                    BlockState b = level.getBlockState(p.setWithOffset(pos, x, y, z));
                    h = h * 31 + LevelRenderer.getLightColor(level, b, p);
                    h = h * 31 + System.identityHashCode(b);
                }
        return h;
    }

    /** Adds nothing for blocks that are not drawn from a model, such as chests. */
    private static void capture(ClientLevel level, BlockState state, ChargingBlock s, List<Face> out) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = blocks.getBlockModel(state);
        ModelData data = model.getModelData(level, s.pos, state, ModelData.EMPTY);
        long seed = state.getSeed(s.pos);
        for (RenderType t : model.getRenderTypes(state, RandomSource.create(seed), data)) {
            Capture c = new Capture(RenderTypeHelper.getMovingBlockRenderType(t), icon(level, s, state), out);
            blocks.getModelRenderer()
                    .tesselateBlock(
                            level,
                            model,
                            state,
                            s.pos,
                            new PoseStack(),
                            c,
                            true,
                            RandomSource.create(seed),
                            seed,
                            OverlayTexture.NO_OVERLAY,
                            data,
                            t);
        }
    }

    private static TextureAtlasSprite icon(ClientLevel level, ChargingBlock s, BlockState state) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        return model.getParticleIcon(model.getModelData(level, s.pos, state, ModelData.EMPTY));
    }

    /** Neither block has a model to borrow faces from, so use the outside of its shape. */
    private static void box(ClientLevel level, ChargingBlock s, List<Face> out) {
        VoxelShape shape = s.old.getShape(level, s.pos);
        AABB b = shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds();
        int light = LevelRenderer.getLightColor(level, s.pos);
        for (Direction d : Direction.values()) {
            Face f = new Face();
            f.type = RenderType.cutoutMipped();
            f.nx = d.getStepX();
            f.ny = d.getStepY();
            f.nz = d.getStepZ();
            for (int i = 0; i < 4; i++) {
                boolean a = CORNERS[i][0] == 0, t = CORNERS[i][1] == 0;
                boolean high = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                Direction.Axis axis = d.getAxis();
                f.x[i] = (float) ((axis == Direction.Axis.X ? high : a != high) ? b.maxX : b.minX);
                f.y[i] = (float) ((axis == Direction.Axis.Y ? high : t) ? b.maxY : b.minY);
                f.z[i] = (float)
                        ((axis == Direction.Axis.Z ? high : axis == Direction.Axis.X ? a == high : t != high)
                                ? b.maxZ
                                : b.minZ);
                f.bl[i] = light & 0xFFFF;
                f.sl[i] = light >> 16;
                f.r[i] = f.g[i] = f.b[i] = level.getShade(d, true);
            }
            out.add(f);
        }
    }

    /** Puts the texture of the new block on the shape of the old one. */
    private void reskin(ClientLevel level, ChargingBlock s) {
        TextureAtlasSprite sprite = icon(level, s, s.to);
        for (Face f : now) {
            // Map each face straight onto the texture, whatever the old model did.
            float shade = level.getShade(Direction.getNearest(f.nx, f.ny, f.nz), true);
            for (int i = 0; i < 4; i++) {
                float a = Math.abs(f.ny) > 0.5f ? f.x[i] : Math.abs(f.nx) > 0.5f ? f.z[i] : f.x[i],
                        b = Math.abs(f.ny) > 0.5f ? f.z[i] : 1 - f.y[i];
                f.u[i] = sprite.getU(Math.clamp(a, 0, 1));
                f.v[i] = sprite.getV(Math.clamp(b, 0, 1));
                f.r[i] = f.g[i] = f.b[i] = shade;
            }
            f.type = RenderType.cutoutMipped();
            f.sprite = sprite;
            f.tint = new float[] {1, 1, 1};
        }
    }

    private void measure(List<Face> faces) {
        for (int side = 0; side < 6; side++) {
            int at = side;
            List<Face> there = faces.stream().filter(f -> f.side() == at).toList();
            before[side] = there.isEmpty() ? null : average(there);
        }
        before[6] = faces.isEmpty() ? null : average(faces);
    }

    private static float[] average(List<Face> faces) {
        float[] sum = new float[3];
        for (Face f : faces) {
            float[] c = f.average();
            for (int i = 0; i < 3; i++) sum[i] += c[i];
        }
        return Colors.times(sum, 1f / Math.max(1, faces.size()));
    }

    /** The colour of one pixel while it changes: between what was there and what comes, so no hue of its own. */
    private int edge(Face f, float s, float t, float done, boolean isNew) {
        float[] here = f.pixel(s, t);
        float[] was = f.side() < 0 || before[f.side()] == null ? before[6] : before[f.side()];
        return Colors.pack(Colors.lift(!isNew || was == null ? here : Colors.mix(was, here, done), 1.35f));
    }

    /** Null when there is nothing to take one from. */
    public Chip chip(RandomSource random) {
        return chips.isEmpty() ? null : chips.get(random.nextInt(chips.size()));
    }

    private static void cut(Face f, Reveal reveal, ChargingBlock s, int size) {
        f.cols = cells(f, 0, 3, size);
        f.rows = cells(f, 0, 1, size);
        f.at = new float[f.cols * f.rows];
        for (int j = 0; j < f.rows; j++)
            for (int i = 0; i < f.cols; i++) {
                float a = (i + 0.5f) / f.cols, b = (j + 0.5f) / f.rows;
                f.at[j * f.cols + i] = reveal.threshold(
                        clamp(f.mix(f.x, a, b)), clamp(f.mix(f.y, a, b)), clamp(f.mix(f.z, a, b)), s.from, s.seed);
            }
    }

    private static float clamp(float v) {
        return Math.max(0.001f, Math.min(0.999f, v));
    }

    private static int cells(Face f, int a, int b, int size) {
        float dx = f.x[a] - f.x[b], dy = f.y[a] - f.y[b], dz = f.z[a] - f.z[b];
        return Math.max(1, Math.min(size, Math.round((float) Math.sqrt(dx * dx + dy * dy + dz * dz) * size)));
    }

    /** Recomputes what is visible at this progress. */
    void update(float p, float glowStrength) {
        int step = Math.round(p * 32 * size);
        if (step == builtStep) return;
        builtStep = step;
        pieces.clear();
        glow.clear();
        if (fade) {
            if (p < 1) for (Face f : old) pieces.add(piece(f, 0, 0, 1, 1, 1, 0));
            for (Face f : now) pieces.add(piece(f, 0, 0, 1, 1, Math.min(1, p), p < 1 ? 0.002f : 0));
            return;
        }
        for (Face f : now) runs(f, p, true, glowStrength);
        for (Face f : old) runs(f, p, false, now.isEmpty() ? glowStrength : 0);
    }

    /** Steps in which one pixel melts from the old into the new texture. */
    private static final int LEVELS = 8;

    private int level(float at, float p) {
        return Math.max(0, Math.min(LEVELS, (int) ((p * (1 + blend) - at) / blend * LEVELS)));
    }

    private static final int USED = -1;

    private static boolean sameRow(int[] levels, int row, int from, int to, int level) {
        for (int i = from; i < to; i++) if (levels[row + i] != level) return false;
        return true;
    }

    int pieces() {
        return pieces.size();
    }

    private void runs(Face f, float p, boolean isNew, float glowStrength) {
        int[] levels = new int[f.at.length];
        for (int i = 0; i < levels.length; i++) levels[i] = level(f.at[i], p);
        for (int j = 0; j < f.rows; j++)
            for (int i = 0; i < f.cols; i++) {
                int l = levels[j * f.cols + i];
                if (l == USED) continue;
                // As wide as possible, then as high as possible.
                int right = i + 1, down = j + 1;
                while (right < f.cols && levels[j * f.cols + right] == l) right++;
                while (down < f.rows && sameRow(levels, down * f.cols, i, right, l)) down++;
                for (int y = j; y < down; y++) java.util.Arrays.fill(levels, y * f.cols + i, y * f.cols + right, USED);
                float s0 = (float) i / f.cols,
                        t0 = (float) j / f.rows,
                        s1 = (float) right / f.cols,
                        t1 = (float) down / f.rows;
                // The old pixel stays underneath until the new one covers it completely.
                if (isNew ? l == LEVELS : l < LEVELS) pieces.add(piece(f, s0, t0, s1, t1, 1, 0));
                else if (isNew && l > 0) pieces.add(piece(f, s0, t0, s1, t1, (float) l / LEVELS, 0.002f));
            }
        if (glowStrength <= 0 || p <= 0 || p >= 1) return;
        for (int j = 0; j < f.rows; j++)
            for (int i = 0; i < f.cols; i++) {
                float d = (p * (1 + blend) - f.at[j * f.cols + i]) / blend;
                // Strongest where a pixel is half way, gone when it is done.
                float g = d <= 0 || d >= 1 ? 0 : (float) Math.sin(d * Math.PI);
                if (g > 0.05f)
                    glow.add(new Glow(
                            corners(
                                    f,
                                    (float) i / f.cols,
                                    (float) j / f.rows,
                                    (i + 1f) / f.cols,
                                    (j + 1f) / f.rows,
                                    0.004f),
                            g * 0.42f * glowStrength,
                            edge(f, (i + 0.5f) / f.cols, (j + 0.5f) / f.rows, d, isNew)));
            }
    }

    private static final float[][] CORNERS = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

    private static float[] corners(Face f, float s0, float t0, float s1, float t1, float out) {
        float[] c = new float[12];
        for (int i = 0; i < 4; i++) {
            float s = CORNERS[i][0] == 0 ? s0 : s1, t = CORNERS[i][1] == 0 ? t0 : t1;
            c[i * 3] = f.mix(f.x, s, t) + f.nx * out;
            c[i * 3 + 1] = f.mix(f.y, s, t) + f.ny * out;
            c[i * 3 + 2] = f.mix(f.z, s, t) + f.nz * out;
        }
        return c;
    }

    private static Piece piece(Face f, float s0, float t0, float s1, float t1, float alpha, float out) {
        float[] d = new float[44];
        for (int i = 0; i < 4; i++) {
            float s = CORNERS[i][0] == 0 ? s0 : s1, t = CORNERS[i][1] == 0 ? t0 : t1;
            int o = i * 11;
            d[o] = f.mix(f.x, s, t) + f.nx * out;
            d[o + 1] = f.mix(f.y, s, t) + f.ny * out;
            d[o + 2] = f.mix(f.z, s, t) + f.nz * out;
            d[o + 3] = f.mix(f.r, s, t);
            d[o + 4] = f.mix(f.g, s, t);
            d[o + 5] = f.mix(f.b, s, t);
            d[o + 6] = alpha;
            d[o + 7] = f.mix(f.u, s, t);
            d[o + 8] = f.mix(f.v, s, t);
            d[o + 9] = f.mix(f.bl, s, t);
            d[o + 10] = f.mix(f.sl, s, t);
        }
        return new Piece(alpha < 1 ? RenderType.translucentMovingBlock() : f.type, d, f.nx, f.ny, f.nz);
    }

    /** Draws one layer. The caller goes layer by layer, so blending is right and buffers are not switched all the time. */
    void draw(PoseStack.Pose pose, VertexConsumer c, RenderType layer, float eyeX, float eyeY, float eyeZ) {
        for (Piece p : pieces)
            if (p.type == layer && p.faces(eyeX, eyeY, eyeZ)) {
                float[] d = p.data;
                for (int o = 0; o < 44; o += 11)
                    c.addVertex(pose, d[o], d[o + 1], d[o + 2])
                            .setColor(d[o + 3], d[o + 4], d[o + 5], d[o + 6])
                            .setUv(d[o + 7], d[o + 8])
                            .setUv2(Math.round(d[o + 9]), Math.round(d[o + 10]))
                            .setNormal(pose, p.nx, p.ny, p.nz);
            }
    }

    boolean has(RenderType layer) {
        for (Piece p : pieces) if (p.type == layer) return true;
        return false;
    }

    /** Takes over the faces from the normal block renderer, so shading, tint and light match the real block exactly. */
    private static final class Capture implements VertexConsumer {
        private final RenderType type;
        private final List<Face> out;
        private Face f;
        private int i = 4;

        private TextureAtlasSprite sprite;
        private float[] tint = {1, 1, 1};

        /** @param sprite for renderers that do not tell */
        Capture(RenderType type, TextureAtlasSprite sprite, List<Face> out) {
            this.type = type;
            this.sprite = sprite;
            this.out = out;
        }

        @Override
        public void putBulkData(
                PoseStack.Pose pose,
                BakedQuad quad,
                float[] brightness,
                float r,
                float g,
                float b,
                float a,
                int[] light,
                int overlay,
                boolean readColor) {
            sprite = quad.getSprite();
            tint = new float[] {r, g, b};
            VertexConsumer.super.putBulkData(pose, quad, brightness, r, g, b, a, light, overlay, readColor);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (i == 4) {
                f = new Face();
                f.type = type;
                f.sprite = sprite;
                f.tint = tint;
                out.add(f);
                i = 0;
            }
            f.x[i] = x;
            f.y[i] = y;
            f.z[i] = z;
            i++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            f.r[i - 1] = r / 255f;
            f.g[i - 1] = g / 255f;
            f.b[i - 1] = b / 255f;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            f.u[i - 1] = u;
            f.v[i - 1] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            f.bl[i - 1] = u;
            f.sl[i - 1] = v;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            f.nx = x;
            f.ny = y;
            f.nz = z;
            return this;
        }
    }
}
