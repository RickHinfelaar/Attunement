package nl.rickscreations.attunement.core.rule;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.json.JsonPath;
import nl.rickscreations.attunement.core.json.RuleException;

/**
 * Which fields a rule or booster can have at the places it uses. The parser itself tells, so this never runs behind.
 * Paths have no list numbers: {@code feed.item}.
 */
public final class Fields {
    /** @see IdCheck#field */
    public record Field(String kind, List<String> values, String normal) {}

    private static final Pattern MISSING = Pattern.compile("field '([^']+)': is required");
    /** Something that fits in nearly every required field. */
    private static final List<JsonElement> EXAMPLES = List.of(
            new JsonPrimitive("stone"),
            new JsonPrimitive("stick"),
            new JsonPrimitive("water"),
            new JsonPrimitive("xp"),
            new JsonPrimitive(1),
            new JsonPrimitive(0.5),
            new JsonObject(),
            new JsonPrimitive("luck"),
            pattern());

    private Fields() {}

    private static JsonElement pattern() {
        JsonArray row = new JsonArray(), layers = new JsonArray();
        row.add("@");
        layers.add(row);
        return layers;
    }

    /** Every field the parser looks at while it reads this file. */
    public static Map<String, Field> of(JsonElement json, IdCheck ids) {
        Map<String, Field> found = new LinkedHashMap<>();
        read(json, ids, found);
        return found;
    }

    private static List<String> read(JsonElement json, IdCheck ids, Map<String, Field> found) {
        IdCheck listener = new Listener(ids, found);
        // A rule that is switched off is not read any further.
        if (json.isJsonObject() && json.getAsJsonObject().has("enabled")) {
            json = json.deepCopy();
            json.getAsJsonObject().remove("enabled");
        }
        Parsed<?> p = RuleParser.isBooster(json)
                ? RuleParser.booster("x:x", json, listener)
                : RuleParser.rule("x:x", json, listener);
        return p.log().errors;
    }

    /** The names that fit right below a path, also when the file has nothing there yet. An empty path is the file itself. */
    public static Map<String, Field> below(JsonObject json, String path, IdCheck ids) {
        JsonElement copy = json.deepCopy();
        String names = path.isEmpty() ? "" : JsonPath.of(path).names();
        Map<String, Field> found = new LinkedHashMap<>();
        try {
            if (!path.isEmpty()) {
                JsonElement there = JsonPath.of(path).get(copy);
                if (there == null || !there.isJsonObject())
                    copy = JsonPath.of(path).set(copy, new JsonObject());
            }
            List<String> errors = read(copy, ids, found);
            // The parser stops at a required field, so fill those in to hear about the rest.
            for (int i = 0; i < 6; i++) {
                String missing = missing(errors, names);
                if (missing == null) break;
                for (JsonElement example : EXAMPLES) {
                    copy = JsonPath.of(missing.replaceAll("\\[([0-9]+)]", ".$1"))
                            .set(copy, example.deepCopy());
                    errors = read(copy, ids, found);
                    if (errors.stream().noneMatch(e -> e.contains("'" + missing + "'"))) break;
                }
            }
        } catch (RuleException e) {
            // The path does not fit this file. What was found so far is all there is.
        }
        Map<String, Field> out = new LinkedHashMap<>();
        String start = names.isEmpty() ? "" : names + ".";
        found.forEach((name, field) -> {
            if (name.startsWith(start) && name.indexOf('.', start.length()) < 0)
                out.put(name.substring(start.length()), field);
        });
        return out;
    }

    /** One field, also when the file does not have it yet. Null when there is no such field. */
    public static Field at(JsonObject json, String path, IdCheck ids) {
        String names = JsonPath.of(path).names();
        int dot = names.lastIndexOf('.');
        String parent = path.contains(".") ? path.substring(0, path.lastIndexOf('.')) : "";
        // The entry of a list holds the same as the list.
        if (path.matches(".*\\.([0-9]+|\\+)")) return at(json, parent, ids);
        Field known = below(json, parent, ids).get(names.substring(dot + 1));
        if (known == null || known.kind() != null) return known;
        // Some places only tell what belongs there once something is there.
        for (JsonElement example : EXAMPLES) {
            Map<String, Field> found = new LinkedHashMap<>();
            try {
                read(JsonPath.of(path).set(json.deepCopy(), example.deepCopy()), ids, found);
            } catch (RuleException e) {
                return known;
            }
            Field f = found.get(names);
            if (f != null && f.kind() != null) return f;
        }
        return known;
    }

    private static String missing(List<String> errors, String below) {
        for (String e : errors) {
            Matcher m = MISSING.matcher(e);
            if (m.find() && names(m.group(1)).startsWith(below)) return m.group(1);
        }
        return null;
    }

    private static String names(String path) {
        return path.replaceAll("\\[[0-9]+]", "");
    }

    private record Listener(IdCheck ids, Map<String, Field> found) implements IdCheck {
        @Override
        public void field(String path, String kind, List<String> values, Object normal) {
            Field f = new Field(kind, List.copyOf(values), normal == null ? null : String.valueOf(normal));
            found.merge(names(path), f, (old, now) -> now.kind == null ? old : now);
        }

        @Override
        public boolean exists(String kind, String id) {
            return ids.exists(kind, id);
        }

        @Override
        public List<String> all(String kind) {
            return List.of();
        }

        @Override
        public Map<String, List<String>> properties(String blockId) {
            return ids.properties(blockId);
        }

        @Override
        public boolean modLoaded(String modId) {
            return true;
        }

        @Override
        public BlockRef defaultState(String blockId) {
            return ids.defaultState(blockId);
        }
    }
}
