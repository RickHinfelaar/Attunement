package nl.rickscreations.attunement.core.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Deque;

/** Refuses JSON that no rule needs, before anything walks through it. Rules also come from servers, which nobody has to trust. */
public final class JsonLimits {
    public static final int MAX_DEPTH = 32, MAX_ELEMENTS = 20_000, MAX_TEXT = 4096;

    private JsonLimits() {}

    private record Level(JsonElement json, int depth) {}

    /** Without recursion, so depth itself can do no harm. */
    public static void check(JsonElement json) {
        Deque<Level> open = new ArrayDeque<>();
        open.push(new Level(json, 1));
        int count = 0;
        while (!open.isEmpty()) {
            Level at = open.pop();
            if (++count > MAX_ELEMENTS) throw new RuleException("", "has more than " + MAX_ELEMENTS + " values");
            if (at.depth > MAX_DEPTH) throw new RuleException("", "is nested deeper than " + MAX_DEPTH + " levels");
            if (at.json instanceof JsonArray list) for (JsonElement e : list) open.push(new Level(e, at.depth + 1));
            else if (at.json instanceof JsonObject o)
                for (var field : o.entrySet()) {
                    checkText(field.getKey());
                    open.push(new Level(field.getValue(), at.depth + 1));
                }
            else if (at.json.isJsonPrimitive()) checkText(at.json.getAsString());
        }
    }

    private static void checkText(String text) {
        if (text.length() > MAX_TEXT) throw new RuleException("", "has a text longer than " + MAX_TEXT + " characters");
    }
}
