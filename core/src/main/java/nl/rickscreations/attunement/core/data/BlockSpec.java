package nl.rickscreations.attunement.core.data;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

/** Matches blocks: an id, a #tag, {@code id[prop=value]}, {@code {"block":..,"state":{..}}}, or a list of those. */
public record BlockSpec(List<Entry> entries) {
    public record Entry(String id, boolean tag, Map<String, String> props) {
        boolean testBlock(String blockId, WorldTags tags) {
            return tag ? tags.blockHasTag(blockId, id) : id.equals(blockId);
        }

        boolean test(BlockRef b, WorldTags tags) {
            if (!testBlock(b.id(), tags)) return false;
            for (Map.Entry<String, String> p : props.entrySet())
                if (!p.getValue().equals(b.props().get(p.getKey()))) return false;
            return true;
        }

        @Override
        public String toString() {
            return (tag ? "#" : "") + new BlockRef(id, props);
        }
    }

    public interface WorldTags {
        boolean blockHasTag(String blockId, String tag);
    }

    public boolean test(BlockRef b, WorldTags tags) {
        for (Entry e : entries) if (e.test(b, tags)) return true;
        return false;
    }

    /** Ignores state properties. */
    public boolean testBlock(String id, WorldTags tags) {
        for (Entry e : entries) if (e.testBlock(id, tags)) return true;
        return false;
    }

    public Names names() {
        return new Names("block", entries.stream().map(Entry::toString).toList());
    }

    public static BlockSpec parse(JsonElement e, String path, IdCheck ids) {
        ids.field(path, "block", List.of(), null);
        List<Entry> out = new ArrayList<>();
        int i = 0;
        for (JsonElement x : JsonView.list(e)) out.add(entry(x, e.isJsonArray() ? path + "[" + i++ + "]" : path, ids));
        if (out.isEmpty()) throw new RuleException(path, "needs at least one block");
        return new BlockSpec(List.copyOf(out));
    }

    private static Entry entry(JsonElement e, String path, IdCheck ids) {
        String s;
        Map<String, String> props = new TreeMap<>();
        String propPath = path;
        if (e.isJsonObject()) {
            JsonView v = JsonView.of(e, path, ids);
            if (v.has("tag")) s = "#" + v.string("tag", null);
            else {
                v.need("block");
                s = v.string("block", null);
            }
            if (v.has("state")) {
                props.putAll(state(v.get("state"), v.at("state")));
                propPath = v.at("state");
            }
            v.finish();
        } else s = JsonView.string(e, path);
        int b = s.indexOf('[');
        if (b >= 0) {
            props.putAll(BlockRef.parseProps(s.substring(b), path));
            s = s.substring(0, b);
        }
        boolean tag = s.startsWith("#");
        String id = Ids.check(tag ? s.substring(1) : s, path);
        if (!tag) checkBlock(id, props, path, propPath, ids);
        return new Entry(id, tag, Map.copyOf(props));
    }

    public static Map<String, String> state(JsonElement e, String path) {
        if (!e.isJsonObject())
            throw new RuleException(path, "expected an object such as {\"axis\": \"y\"} but got " + e);
        Map<String, String> m = new TreeMap<>();
        for (Map.Entry<String, JsonElement> p : e.getAsJsonObject().entrySet()) {
            if (!p.getValue().isJsonPrimitive())
                throw new RuleException(path + "." + p.getKey(), "expected a simple value");
            m.put(p.getKey(), p.getValue().getAsString());
        }
        return m;
    }

    public static void checkBlock(String id, Map<String, String> props, String path, String propPath, IdCheck ids) {
        if (!ids.exists("block", id)) throw ids.unknown("block", id, path);
        Map<String, List<String>> known = ids.properties(id);
        if (known == null) return;
        props.forEach((k, v) -> {
            List<String> values = known.get(k);
            if (values == null)
                throw new RuleException(
                        propPath,
                        id + " has no property '" + k + "'. It has: "
                                + (known.isEmpty() ? "none" : String.join(", ", known.keySet())));
            if (!values.contains(v))
                throw new RuleException(
                        propPath, "'" + v + "' is not a value of " + k + ", use one of " + String.join(", ", values));
        });
    }

    @Override
    public String toString() {
        List<String> l = new ArrayList<>();
        for (Entry e : entries) l.add(e.toString());
        return String.join(" / ", l);
    }
}
