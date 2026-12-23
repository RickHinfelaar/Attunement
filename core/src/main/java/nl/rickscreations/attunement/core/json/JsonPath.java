package nl.rickscreations.attunement.core.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * One place inside a JSON file, written as {@code when.neighbors.count} or {@code feed.1.item}. A number picks an entry of
 * a list, {@code +} adds one. A single value also counts as a list with one entry, because rules may write it that way.
 */
public record JsonPath(List<String> steps) {
    public static JsonPath of(String path) {
        List<String> steps = List.of(path.split("\\.", -1));
        if (steps.size() > JsonLimits.MAX_DEPTH) throw new RuleException(path, "is too deep");
        for (String s : steps)
            if (s.isBlank()) throw new RuleException(path, "is not a field. Use names with dots, such as when.time");
        return new JsonPath(steps);
    }

    private static boolean isIndex(String step) {
        return step.matches("[0-9]{1,4}|\\+");
    }

    /** The names without the places in lists. */
    public String names() {
        return String.join(".", steps.stream().filter(s -> !isIndex(s)).toList());
    }

    /** Null when there is nothing. */
    public JsonElement get(JsonElement root) {
        JsonElement at = root;
        for (String step : steps) {
            if (at instanceof JsonArray list) {
                if (!isIndex(step) || step.equals("+") || Integer.parseInt(step) >= list.size()) return null;
                at = list.get(Integer.parseInt(step));
            } else if (at instanceof JsonObject o && o.has(step)) at = o.get(step);
            else if (!step.equals("0")) return null;
        }
        return at;
    }

    /** Puts a value there and returns the new root. Makes what is missing on the way. */
    public JsonElement set(JsonElement root, JsonElement value) {
        return set(root, 0, value);
    }

    private JsonElement set(JsonElement at, int depth, JsonElement value) {
        if (depth == steps.size()) return value;
        String step = steps.get(depth);
        if (isIndex(step) && !(at instanceof JsonObject o && o.has(step))) {
            JsonArray list = new JsonArray();
            if (at instanceof JsonArray a) a.forEach(list::add);
            else if (at != null) list.add(at);
            int i = step.equals("+") ? list.size() : Integer.parseInt(step);
            if (i > list.size())
                throw new RuleException(until(depth), "there are only " + list.size() + " entries. Use + to add one");
            JsonElement next = set(i < list.size() ? list.get(i) : null, depth + 1, value);
            if (i < list.size()) list.set(i, next);
            else list.add(next);
            return list.size() == 1 && !(at instanceof JsonArray) ? list.get(0) : list;
        }
        JsonObject o;
        if (at == null) o = new JsonObject();
        else if (at instanceof JsonObject x) o = x;
        else
            throw new RuleException(
                    until(depth - 1),
                    at.isJsonArray()
                            ? "is a list. Pick an entry with a number, such as " + until(depth - 1) + ".0." + step
                            : "is " + at + " and has no fields. Set it as a whole");
        o.add(step, set(o.get(step), depth + 1, value));
        return o;
    }

    /** Takes it out. Returns false when it was not there. */
    public boolean remove(JsonObject root) {
        JsonElement parent = steps.size() == 1 ? root : new JsonPath(steps.subList(0, steps.size() - 1)).get(root);
        String last = steps.get(steps.size() - 1);
        if (parent instanceof JsonObject o) return o.remove(last) != null;
        if (!(parent instanceof JsonArray list) || !last.matches("[0-9]{1,4}") || Integer.parseInt(last) >= list.size())
            return false;
        list.remove(Integer.parseInt(last));
        return true;
    }

    private String until(int depth) {
        return String.join(".", steps.subList(0, Math.max(0, depth + 1)));
    }

    @Override
    public String toString() {
        return String.join(".", steps);
    }
}
