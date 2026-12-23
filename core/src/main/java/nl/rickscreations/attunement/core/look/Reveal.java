package nl.rickscreations.attunement.core.look;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.data.Dir;

/**
 * Transform styles. A style gives every pixel of the block the moment (0 to 1) at which it flips to the new texture.
 * Pure maths, so all versions look the same. Add your own with {@link #register}.
 */
public interface Reveal {
    /** x, y, z are 0 to 1 inside the block. {@code from} is the side the change starts at. Return 0 to 1. */
    float threshold(float x, float y, float z, Dir from, int seed);

    Map<String, Reveal> STYLES = Collections.synchronizedMap(new LinkedHashMap<>());

    static void register(String id, Reveal r) {
        if (STYLES.putIfAbsent(id, r) != null)
            throw new IllegalArgumentException("Style '" + id + "' is already registered");
    }

    static Reveal get(String id) {
        Builtin.load();
        Reveal r = STYLES.get(id);
        return r == null ? Builtin.SWEEP : r;
    }

    static List<String> ids() {
        Builtin.load();
        synchronized (STYLES) {
            return List.copyOf(STYLES.keySet());
        }
    }

    /** Deterministic noise per pixel, 0 to 1. */
    static float hash(float x, float y, float z, int seed) {
        int h = (int) Math.floor(x * 16 + 0.01f) * 374761393
                + (int) Math.floor(y * 16 + 0.01f) * 668265263
                + (int) Math.floor(z * 16 + 0.01f) * 1274126177
                + seed * 1103515245;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    static float depth(float x, float y, float z, Dir from) {
        return switch (from) {
            case DOWN -> y;
            case UP -> 1 - y;
            case NORTH -> z;
            case SOUTH -> 1 - z;
            case WEST -> x;
            case EAST -> 1 - x;
        };
    }

    final class Builtin {
        private Builtin() {}

        static final Reveal SWEEP = (x, y, z, from, seed) -> depth(x, y, z, from) * 0.86f + hash(x, y, z, seed) * 0.12f;

        /** Distance from the middle of the face the pixel is on. */
        private static float faceDistance(float x, float y, float z) {
            float a = Math.abs(x - 0.5f), b = Math.abs(y - 0.5f), c = Math.abs(z - 0.5f);
            float mid = a + b + c - Math.max(a, Math.max(b, c)) - Math.min(a, Math.min(b, c));
            return Math.min(1, mid * 2);
        }

        private static float noise(float x, float y, float z, int seed) {
            float fx = x * 4, fy = y * 4, fz = z * 4, r = 0;
            int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy), iz = (int) Math.floor(fz);
            for (int i = 0; i < 8; i++) {
                int ox = i & 1, oy = i >> 1 & 1, oz = i >> 2;
                float w = (ox == 0 ? 1 - (fx - ix) : fx - ix)
                        * (oy == 0 ? 1 - (fy - iy) : fy - iy)
                        * (oz == 0 ? 1 - (fz - iz) : fz - iz);
                r += w * hash((ix + ox) / 16f, (iy + oy) / 16f, (iz + oz) / 16f, seed);
            }
            return r;
        }

        static {
            register("sweep", SWEEP);
            register("wipe", (x, y, z, from, seed) -> depth(x, y, z, from) * 0.98f);
            register("center_out", (x, y, z, from, seed) -> faceDistance(x, y, z) * 0.88f + hash(x, y, z, seed) * 0.1f);
            register(
                    "edges_in",
                    (x, y, z, from, seed) -> (1 - faceDistance(x, y, z)) * 0.88f + hash(x, y, z, seed) * 0.1f);
            register(
                    "patches",
                    (x, y, z, from, seed) -> Math.max(
                            0, Math.min(0.98f, (noise(x, y, z, seed) - 0.15f) * 1.35f + hash(x, y, z, seed) * 0.05f)));
            register("dissolve", (x, y, z, from, seed) -> hash(x, y, z, seed) * 0.98f);
            // The renderer turns fade into transparency, and draws nothing for none.
            register("fade", (x, y, z, from, seed) -> 0);
            register("none", (x, y, z, from, seed) -> 1);
        }

        static void load() {}
    }
}
