package nl.rickscreations.attunement.core.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import nl.rickscreations.attunement.core.data.IdCheck;

/** Reads a JSON object, remembers which fields were used, and reports every problem with the full field path. */
public final class JsonView {
    public final JsonObject json;
    public final String path;
    public final IdCheck ids;
    private final Set<String> known = new LinkedHashSet<>();

    public JsonView(JsonObject json, String path, IdCheck ids) {
        this.json = json;
        this.path = path;
        this.ids = ids;
    }

    public static JsonView of(JsonElement e, String path, IdCheck ids) {
        if (!e.isJsonObject()) throw new RuleException(path, "expected an object { } but got " + e);
        return new JsonView(e.getAsJsonObject(), path, ids);
    }

    public String at(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    public boolean has(String key) {
        if (known.add(key)) ids.field(at(key), null, List.of(), null);
        return json.has(key) && !json.get(key).isJsonNull();
    }

    public JsonElement get(String key) {
        return has(key) ? json.get(key) : null;
    }

    public JsonElement need(String key) {
        if (!has(key)) throw new RuleException(at(key), "is required");
        return json.get(key);
    }

    /** Reads an optional field. A bad value is logged with the rest of the file and the default is used. */
    public <T> T read(String key, T def, java.util.function.Function<JsonElement, T> parser) {
        return has(key) ? ParseLog.attempt(ids, def, () -> parser.apply(json.get(key))) : def;
    }

    public String string(String key, String def) {
        ids.field(at(key), "text", List.of(), def);
        return read(key, def, e -> string(e, at(key)));
    }

    public boolean bool(String key, boolean def) {
        ids.field(at(key), "flag", List.of("true", "false"), def);
        return read(key, def, e -> {
            if (!isBool(e)) throw new RuleException(at(key), "expected true or false but got " + e);
            return e.getAsBoolean();
        });
    }

    public double number(String key, double def, double min, double max) {
        ids.field(at(key), "number", List.of(), def);
        return read(key, def, e -> {
            double d = number(e, at(key));
            if (!(d >= min && d <= max))
                throw new RuleException(
                        at(key), "must be between " + trim(min) + " and " + trim(max) + " but is " + trim(d));
            return d;
        });
    }

    public int integer(String key, int def, int min, int max) {
        ids.field(at(key), "number", List.of(), def);
        return read(key, def, e -> {
            double d = number(e, at(key));
            if (d != Math.rint(d)) throw new RuleException(at(key), "must be a whole number but is " + d);
            if (d < min || d > max)
                throw new RuleException(at(key), "must be between " + min + " and " + max + " but is " + trim(d));
            return (int) d;
        });
    }

    /** Ticks as a number, or text such as "10s", "2m", "1h" or "40t". */
    public int ticks(String key, int def) {
        ids.field(at(key), "time", List.of(), def);
        return read(key, def, e -> ticks(e, at(key)));
    }

    public String choice(String key, String def, String... allowed) {
        ids.field(at(key), "choice", List.of(allowed), def);
        return read(key, def, e -> {
            String s = string(e, at(key));
            oneOf(s, at(key), allowed);
            return s;
        });
    }

    /** Warns about any field nobody asked for, with a suggestion. Fields starting with _ and "comment" are free. */
    public void finish() {
        for (String key : json.keySet()) {
            if (known.contains(key) || key.startsWith("_") || key.equals("comment")) continue;
            String message = "unknown field, ignored" + suggest(key, known);
            if (ids instanceof ParseLog log) log.warn(at(key), message);
            else throw new RuleException(at(key), message);
        }
    }

    // ---- element helpers ----

    public static boolean isBool(JsonElement e) {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean();
    }

    public static boolean isString(JsonElement e) {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    public static boolean isNumber(JsonElement e) {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }

    public static String string(JsonElement e, String path) {
        if (!isString(e)) throw new RuleException(path, "expected text in quotes but got " + e);
        return e.getAsString();
    }

    public static double number(JsonElement e, String path) {
        if (!isNumber(e)) throw new RuleException(path, "expected a number but got " + e);
        double d;
        try {
            d = e.getAsDouble();
        } catch (NumberFormatException x) {
            d = Double.NaN;
        }
        if (!Double.isFinite(d)) throw new RuleException(path, "is not a usable number: " + e);
        return d;
    }

    public static int ticks(JsonElement e, String path) {
        double t;
        if (isNumber(e)) t = e.getAsDouble();
        else {
            String s = string(e, path).trim();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*([tsmh]?)")
                    .matcher(s);
            if (!m.matches())
                throw new RuleException(path, "'" + s + "' is not a time. Use ticks (200) or 10s, 2m, 1h, 40t");
            double n = Double.parseDouble(m.group(1));
            t = switch (m.group(2)) {
                case "s" -> n * 20;
                case "m" -> n * 1200;
                case "h" -> n * 72000;
                default -> n;
            };
        }
        if (t < 0 || t > 1_000_000_000) throw new RuleException(path, "time is out of range: " + e);
        return (int) Math.round(t);
    }

    public static List<JsonElement> list(JsonElement e) {
        List<JsonElement> out = new ArrayList<>();
        if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) out.add(x);
        else out.add(e);
        return out;
    }

    public static void oneOf(String s, String path, String... allowed) {
        for (String a : allowed) if (a.equals(s)) return;
        throw new RuleException(
                path,
                "'" + s + "' is not one of " + String.join(", ", allowed) + hint(s, java.util.Arrays.asList(allowed)));
    }

    /** ", did you mean 'x'?" for a close match, otherwise nothing. */
    public static String hint(String key, Iterable<String> options) {
        String s = suggest(key, options);
        return s.startsWith(",") ? s : "";
    }

    public static String suggest(String key, Iterable<String> options) {
        String best = null;
        int bestD = 4;
        List<String> all = new ArrayList<>();
        for (String k : options) {
            all.add(k);
            if (key.length() > 100) continue;
            int d = distance(key, k);
            if (d < bestD) {
                bestD = d;
                best = k;
            }
        }
        return best != null ? ", did you mean '" + best + "'?" : ". Known here: " + String.join(", ", all);
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(
                        Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            prev = cur;
        }
        return prev[b.length()];
    }

    public static String trim(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.toString((long) d) : Double.toString(d);
    }

    public static JsonArray array(Object... values) {
        JsonArray a = new JsonArray();
        for (Object v : values)
            a.add(v instanceof Number n ? new JsonPrimitive(n) : new JsonPrimitive(String.valueOf(v)));
        return a;
    }
}
