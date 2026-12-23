package nl.rickscreations.attunement.core.data;

/** A translatable text without Minecraft types. Arguments are strings, numbers, {@link Names} or other Texts. */
public record Text(String key, Object... args) {
    public static Text of(String key, Object... args) {
        return new Text(key, args);
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder(key);
        for (Object a : args) b.append(' ').append(a);
        return b.toString();
    }
}
