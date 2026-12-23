package nl.rickscreations.attunement.core.condition;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.scene.Need;

/** Registry of condition types. Other mods can add their own from their constructor: {@code Conditions.register("mymod:mana", parser)}. */
public final class Conditions {
    private static final Map<String, Condition.Parser> TYPES = Collections.synchronizedMap(new LinkedHashMap<>());
    public static final Condition ALWAYS = new All(List.of());

    private Conditions() {}

    public static void register(String key, Condition.Parser parser) {
        if (TYPES.putIfAbsent(key, parser) != null)
            throw new IllegalArgumentException("Condition '" + key + "' is already registered");
    }

    public static List<String> keys() {
        synchronized (TYPES) {
            return List.copyOf(TYPES.keySet());
        }
    }

    /** An object where every field is a condition and all of them must hold. */
    public static Condition parse(JsonElement e, String path, IdCheck ids) {
        JsonObject o = JsonView.of(e, path, ids).json;
        for (String key : keys()) ids.field(path + "." + key, null, List.of(), null);
        List<Condition> out = new ArrayList<>();
        for (Map.Entry<String, JsonElement> f : o.entrySet()) {
            String key = f.getKey(), p = path + "." + key;
            if (key.startsWith("_") || key.equals("comment")) continue;
            Condition c = ParseLog.attempt(ids, null, () -> {
                Condition.Parser parser = TYPES.get(key);
                // An unknown condition is an error, not a warning: ignoring it would make the rule fire everywhere.
                if (parser == null) throw new RuleException(p, "unknown condition" + JsonView.suggest(key, keys()));
                return parser.parse(f.getValue(), p, ids);
            });
            if (c != null) out.add(c);
        }
        return out.isEmpty() ? ALWAYS : new All(List.copyOf(out));
    }

    public record All(List<Condition> parts) implements Condition {
        @Override
        public boolean test(WorldView w) {
            for (Condition c : parts) if (!c.test(w)) return false;
            return true;
        }

        @Override
        public Text describe() {
            return join("attunement.condition.all_of", parts);
        }

        @Override
        public Changes changes() {
            return Changes.most(parts);
        }

        @Override
        public List<Need> needs() {
            return parts.stream().flatMap(c -> c.needs().stream()).toList();
        }

        @Override
        public int weight() {
            int n = 0;
            for (Condition c : parts) n += c.weight();
            return n;
        }

        /** False when a fixed part already failed, so waiting is pointless. */
        public boolean possible(WorldView w) {
            for (Condition c : parts) {
                if (c instanceof All a) {
                    if (!a.possible(w)) return false;
                } else if (c.fixed() && !c.test(w)) return false;
            }
            return true;
        }
    }

    public record Any(List<Condition> parts) implements Condition {
        @Override
        public boolean test(WorldView w) {
            for (Condition c : parts) if (c.test(w)) return true;
            return false;
        }

        @Override
        public Text describe() {
            return join("attunement.condition.any_of", parts);
        }

        @Override
        public List<Need> needs() {
            return parts.stream().flatMap(c -> c.needs().stream()).toList();
        }

        @Override
        public Changes changes() {
            return Changes.most(parts);
        }
    }

    private record Not(Condition part) implements Condition {
        @Override
        public boolean test(WorldView w) {
            return !part.test(w);
        }

        @Override
        public Text describe() {
            return Text.of("attunement.condition.not", part.describe());
        }

        @Override
        public Changes changes() {
            return part.changes();
        }
    }

    private static Text join(String key, List<Condition> parts) {
        Object text = "";
        for (Condition c : parts)
            text = text.equals("") ? c.describe() : Text.of("attunement.join", text, c.describe());
        return Text.of(key, text);
    }

    private static List<Condition> list(JsonElement e, String path, IdCheck ids) {
        List<Condition> out = new ArrayList<>();
        int i = 0;
        for (JsonElement x : JsonView.list(e)) out.add(parse(x, path + "[" + i++ + "]", ids));
        if (out.isEmpty()) throw new RuleException(path, "needs at least one entry");
        return out;
    }

    static {
        register("all_of", (e, p, ids) -> new All(list(e, p, ids)));
        register("any_of", (e, p, ids) -> new Any(list(e, p, ids)));
        register("not", (e, p, ids) -> new Not(parse(e, p, ids)));
        PlaceConditions.registerAll();
        BlockConditions.registerAll();
        WorldConditions.registerAll();
        PlacerConditions.registerAll();
    }
}
