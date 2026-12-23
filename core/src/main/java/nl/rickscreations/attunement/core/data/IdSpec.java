package nl.rickscreations.attunement.core.data;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

/** One or more ids or #tags of anything that is not a block: items, biomes, entities, fluids, dimensions. */
public record IdSpec(List<String> entries) {
    public static IdSpec parse(JsonElement e, String path, String kind, IdCheck ids) {
        if (kind != null) ids.field(path, kind, List.of(), null);
        List<String> out = new ArrayList<>();
        int i = 0;
        for (JsonElement x : JsonView.list(e)) {
            String p = e.isJsonArray() ? path + "[" + i++ + "]" : path, s = JsonView.string(x, p);
            if (s.startsWith("#")) out.add("#" + Ids.check(s.substring(1), p));
            else {
                String id = Ids.check(s, p);
                if (kind != null && !ids.exists(kind, id)) throw ids.unknown(kind, id, p);
                out.add(id);
            }
        }
        if (out.isEmpty()) throw new RuleException(path, "needs at least one entry");
        return new IdSpec(List.copyOf(out));
    }

    public boolean test(String id, BiPredicate<String, String> hasTag) {
        for (String s : entries) if (s.startsWith("#") ? hasTag.test(id, s.substring(1)) : s.equals(id)) return true;
        return false;
    }

    public Names names(String kind) {
        return new Names(kind, entries);
    }

    @Override
    public String toString() {
        return String.join(" / ", entries);
    }
}
