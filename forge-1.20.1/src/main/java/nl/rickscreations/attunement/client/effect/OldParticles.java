package nl.rickscreations.attunement.client.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** Rules write particle options the way 1.21.1 does. This turns them into what this version reads. */
final class OldParticles {
    private OldParticles() {}

    static JsonObject of(JsonObject rule) {
        JsonObject o = rule.deepCopy();
        if (o.has("block_state")) {
            JsonElement state = o.remove("block_state");
            o.add("value", state.isJsonPrimitive() ? with("Name", state) : state);
        }
        if (o.has("item")) {
            JsonElement item = o.remove("item");
            JsonObject stack = with("id", item);
            if (item instanceof JsonObject full && full.has("id")) stack = with("id", full.get("id"));
            stack.add("Count", new JsonPrimitive(1));
            o.add("value", stack);
        }
        if (o.has("from_color")) o.add("fromColor", o.remove("from_color"));
        if (o.has("to_color")) o.add("toColor", o.remove("to_color"));
        return o;
    }

    private static JsonObject with(String key, JsonElement value) {
        JsonObject o = new JsonObject();
        o.add(key, value);
        return o;
    }
}
