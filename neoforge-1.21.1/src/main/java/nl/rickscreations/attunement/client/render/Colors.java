package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/** Colours as they are on screen. Kept as red, green and blue from 0 to 1 until they are drawn. */
public final class Colors {
    private static final float[] GREY = {0.5f, 0.5f, 0.5f};
    /** Average of every texture, without tint or shade. Those differ per place. */
    private static final Map<ResourceLocation, float[]> AVERAGES = new ConcurrentHashMap<>();

    private Colors() {}

    /** Textures may have changed. */
    public static void clear() {
        AVERAGES.clear();
    }

    static float[] average(TextureAtlasSprite sprite) {
        return AVERAGES.computeIfAbsent(sprite.contents().name(), k -> measure(sprite));
    }

    private static float[] measure(TextureAtlasSprite sprite) {
        // Only the first picture of an animation. The others lie below it.
        int w = sprite.contents().width(), h = sprite.contents().height(), n = 0;
        float[] sum = new float[3];
        for (int x = 0; x < w; x += Math.max(1, w / 32))
            for (int y = 0; y < h; y += Math.max(1, h / 32)) {
                float[] c = pixel(sprite, x, y);
                if (c == null) continue;
                for (int i = 0; i < 3; i++) sum[i] += c[i];
                n++;
            }
        return n == 0 ? GREY : times(sum, 1f / n);
    }

    /** Null where the texture is see-through. */
    private static float[] pixel(TextureAtlasSprite sprite, int x, int y) {
        NativeImage image = sprite.contents().getOriginalImage();
        int c = image.getPixelRGBA(Math.clamp(x, 0, image.getWidth() - 1), Math.clamp(y, 0, image.getHeight() - 1));
        return (c >>> 24) < 32 ? null : new float[] {(c & 255) / 255f, (c >> 8 & 255) / 255f, (c >> 16 & 255) / 255f};
    }

    /** The texture at a place in the atlas, or its average where there is nothing to see. */
    static float[] at(TextureAtlasSprite sprite, float u, float v) {
        float s = (u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()),
                t = (v - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
        float[] c = pixel(sprite, (int) (s * sprite.contents().width()), (int)
                (t * sprite.contents().height()));
        return c == null ? average(sprite) : c;
    }

    static float[] mix(float[] a, float[] b, float t) {
        float[] c = new float[3];
        for (int i = 0; i < 3; i++) c[i] = a[i] + (b[i] - a[i]) * t;
        return c;
    }

    static float[] times(float[] a, float f) {
        return new float[] {a[0] * f, a[1] * f, a[2] * f};
    }

    static float[] times(float[] a, float[] b) {
        return new float[] {a[0] * b[0], a[1] * b[1], a[2] * b[2]};
    }

    /** A bit brighter, with the same hue. */
    static float[] lift(float[] c, float by) {
        float top = Math.max(c[0], Math.max(c[1], c[2]));
        return top <= 0 ? c : times(c, Math.min(by, 1 / top));
    }

    static int pack(float[] c) {
        return Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    static float[] unpack(int c) {
        return new float[] {(c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f};
    }
}
