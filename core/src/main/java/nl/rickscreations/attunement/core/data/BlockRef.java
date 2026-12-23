package nl.rickscreations.attunement.core.data;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import nl.rickscreations.attunement.core.json.RuleException;

/** A block with its state properties, written as {@code minecraft:oak_log[axis=y]}. */
public record BlockRef(String id, Map<String, String> props) {
    public static final BlockRef AIR = new BlockRef("minecraft:air", Map.of());

    public BlockRef {
        props = props.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(props));
    }

    public boolean isAir() {
        return id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air");
    }

    @Override
    public String toString() {
        if (props.isEmpty()) return id;
        StringBuilder b = new StringBuilder(id).append('[');
        props.forEach((k, v) -> b.append(k).append('=').append(v).append(','));
        b.setCharAt(b.length() - 1, ']');
        return b.toString();
    }

    public static BlockRef parse(String s) {
        int i = s.indexOf('[');
        if (i < 0) return new BlockRef(Ids.full(s), Map.of());
        return new BlockRef(Ids.full(s.substring(0, i)), parseProps(s.substring(i), ""));
    }

    public static Map<String, String> parseProps(String bracketed, String field) {
        if (!bracketed.endsWith("]")) throw new RuleException(field, "missing ']' in '" + bracketed + "'");
        Map<String, String> map = new TreeMap<>();
        String inner = bracketed.substring(1, bracketed.length() - 1).trim();
        if (inner.isEmpty()) return map;
        for (String part : inner.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) throw new RuleException(field, "expected name=value but got '" + part.trim() + "'");
            map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
        }
        return map;
    }
}
