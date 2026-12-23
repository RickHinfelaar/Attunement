package nl.rickscreations.attunement.core.rule;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.ParseLog;
import nl.rickscreations.attunement.core.json.RuleException;

/** One output, a weighted list, or a table by dimension or biome. {@code by} is null for a plain list. */
public record OutputSpec(String by, Map<String, List<Option>> table) {
    public record Option(String block, Map<String, String> state, boolean copyState, double weight, Condition when) {
        /** The output for this input: defaults, then shared properties of the input, then the rule's own state. */
        public BlockRef resolve(BlockRef input, IdCheck blocks) {
            BlockRef def = blocks.defaultState(block);
            Map<String, String> props = new TreeMap<>(def.props());
            Map<String, List<String>> known = blocks.properties(block);
            if (copyState)
                input.props().forEach((k, v) -> {
                    if (known == null || known.containsKey(k) && known.get(k).contains(v)) props.put(k, v);
                });
            props.putAll(state);
            return new BlockRef(block, props);
        }
    }

    /** Null when no option applies here. */
    public Option pick(WorldView w, double random) {
        List<Option> l = options(w), ok = new ArrayList<>();
        double total = 0;
        for (Option o : l)
            if (o.when.test(w)) {
                ok.add(o);
                total += o.weight;
            }
        double r = random * total;
        for (Option o : ok) {
            r -= o.weight;
            if (r < 0) return o;
        }
        return ok.isEmpty() ? null : ok.get(ok.size() - 1);
    }

    private List<Option> options(WorldView w) {
        if (by == null) return table.get("");
        boolean dim = by.equals("dimension");
        String id = dim ? w.dimension() : w.biome();
        List<Option> l = table.get(id);
        if (l == null)
            for (Map.Entry<String, List<Option>> e : table.entrySet()) {
                if (e.getKey().startsWith("#")
                        && (dim
                                ? w.dimensionHasTag(e.getKey().substring(1))
                                : w.biomeHasTag(e.getKey().substring(1)))) {
                    l = e.getValue();
                    break;
                }
            }
        return l != null ? l : table.getOrDefault("default", List.of());
    }

    public List<Option> all() {
        List<Option> l = new ArrayList<>();
        table.values().forEach(l::addAll);
        return l;
    }

    public static OutputSpec parse(JsonElement e, String path, IdCheck ids) {
        if (e.isJsonObject())
            for (String by : new String[] {"dimension", "biome"}) {
                String key = "by_" + by;
                if (!e.getAsJsonObject().has(key)) continue;
                JsonView v = JsonView.of(e, path, ids);
                JsonView t = JsonView.of(v.need(key), v.at(key), ids);
                v.finish();
                Map<String, List<Option>> table = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> x : t.json.entrySet()) {
                    String k = x.getKey(), p = t.at(k);
                    String id = k.equals("default")
                            ? k
                            : k.startsWith("#") ? "#" + Ids.check(k.substring(1), p) : Ids.check(k, p);
                    List<Option> l = ParseLog.attempt(ids, null, () -> list(x.getValue(), p, ids));
                    if (l != null) table.put(id, l);
                }
                if (table.isEmpty()) throw new RuleException(t.path, "needs at least one entry");
                return new OutputSpec(by, table);
            }
        return new OutputSpec(null, Map.of("", list(e, path, ids)));
    }

    private static List<Option> list(JsonElement e, String path, IdCheck ids) {
        List<Option> out = new ArrayList<>();
        int i = 0;
        for (JsonElement x : JsonView.list(e)) out.add(option(x, e.isJsonArray() ? path + "[" + i++ + "]" : path, ids));
        if (out.isEmpty()) throw new RuleException(path, "needs at least one block");
        return List.copyOf(out);
    }

    public static Option option(JsonElement e, String path, IdCheck ids) {
        ids.field(path, "block", List.of(), null);
        String s;
        Map<String, String> state = new TreeMap<>();
        boolean copy = true;
        double weight = 1;
        Condition when = Conditions.ALWAYS;
        String propPath = path;
        if (e.isJsonObject()) {
            JsonView v = JsonView.of(e, path, ids);
            s = JsonView.string(v.need("block"), v.at("block"));
            if (v.has("state")) {
                state.putAll(BlockSpec.state(v.get("state"), v.at("state")));
                propPath = v.at("state");
            }
            copy = v.bool("copy_state", true);
            weight = v.number("weight", 1, 0.0001, 1e6);
            when = v.read("when", Conditions.ALWAYS, x -> Conditions.parse(x, v.at("when"), ids));
            v.finish();
        } else s = JsonView.string(e, path);
        int b = s.indexOf('[');
        if (b >= 0) {
            state.putAll(BlockRef.parseProps(s.substring(b), path));
            s = s.substring(0, b);
        }
        if (s.startsWith("#")) throw new RuleException(path, "an output must be one block, not the tag '" + s + "'");
        String id = Ids.check(s, path);
        BlockSpec.checkBlock(id, state, path, propPath, ids);
        return new Option(id, Map.copyOf(state), copy, weight, when);
    }
}
