package nl.rickscreations.attunement.core.action;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.data.Names;
import nl.rickscreations.attunement.core.data.Text;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.ParseLog;
import nl.rickscreations.attunement.core.json.RuleException;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.rule.OutputSpec;

/** Registry of actions. Every action also takes an optional {@code chance} from 0 to 1. */
public final class Actions {
    private static final Map<String, Action.Parser> TYPES = Collections.synchronizedMap(new LinkedHashMap<>());

    private Actions() {}

    public static void register(String type, Action.Parser p) {
        if (TYPES.putIfAbsent(type, p) != null)
            throw new IllegalArgumentException("Action '" + type + "' is already registered");
    }

    public static List<String> keys() {
        synchronized (TYPES) {
            return List.copyOf(TYPES.keySet());
        }
    }

    public static List<Action> parse(JsonElement e, String path, IdCheck ids) {
        List<Action> out = new ArrayList<>();
        int i = 0;
        for (JsonElement x : JsonView.list(e)) {
            String p = e.isJsonArray() ? path + "[" + i++ + "]" : path;
            Action a = ParseLog.attempt(ids, null, () -> {
                JsonView v = JsonView.of(x, p, ids);
                ids.field(v.at("type"), "choice", keys(), null);
                String type = JsonView.string(v.need("type"), v.at("type"));
                Action.Parser parser = TYPES.get(type);
                if (parser == null)
                    throw new RuleException(
                            v.at("type"), "unknown action '" + type + "'" + JsonView.suggest(type, keys()));
                double chance = v.number("chance", 1, 0, 1);
                Action inner = parser.parse(v);
                v.finish();
                return chance >= 1
                        ? inner
                        : of(Text.of("attunement.action.chance", JsonView.trim(chance * 100), inner.describe()), h -> {
                            if (h.random() < chance) inner.run(h);
                        });
            });
            if (a != null) out.add(a);
        }
        return List.copyOf(out);
    }

    public static Action of(Text text, java.util.function.Consumer<Action.Host> run) {
        return new Action() {
            @Override
            public void run(Host h) {
                run.accept(h);
            }

            @Override
            public Text describe() {
                return text;
            }
        };
    }

    private static String id(JsonView v, String key, String kind) {
        v.ids.field(v.at(key), kind, List.of(), null);
        String id = Ids.check(JsonView.string(v.need(key), v.at(key)), v.at(key));
        if (kind != null && !v.ids.exists(kind, id)) throw v.ids.unknown(kind, id, v.at(key));
        return id;
    }

    static {
        register("drop", v -> {
            String id = id(v, "item", "item");
            int n = v.integer("count", 1, 1, 640);
            return of(Text.of("attunement.action.drop", n, Names.of("item", id)), h -> h.drop(id, n));
        });
        register("xp", v -> {
            int n = v.integer("amount", 1, 1, 10000);
            return of(Text.of("attunement.action.xp", n), h -> h.xp(n));
        });
        register("function", v -> {
            String id = id(v, "id", null);
            return of(Text.of("attunement.action.special"), h -> h.function(id));
        });
        register("command", v -> {
            String c = JsonView.string(v.need("command"), v.at("command"));
            return of(Text.of("attunement.action.special"), h -> h.command(c));
        });
        register("sound", v -> {
            Effects.Sound s = Effects.sound(v.need("sound"), v.at("sound"), v.ids);
            return of(Text.of("attunement.action.sound"), h -> {
                if (s != null) h.play(s);
            });
        });
        register("effect", v -> {
            String id = id(v, "id", "effect");
            int t = v.ticks("duration", 200), l = v.integer("level", 1, 1, 255);
            double r = v.number("radius", 4, 0.5, 32);
            return of(Text.of("attunement.action.effect", Names.of("effect", id)), h -> h.effect(id, t, l, r));
        });
        register("change_neighbor", v -> {
            BlockSpec from = v.read("block", null, x -> BlockSpec.parse(x, v.at("block"), v.ids));
            List<Dir> sides = v.read("side", List.of(Dir.values()), x -> Dir.sides(x, v.at("side")));
            BlockRef to = v.read("to", BlockRef.AIR, x -> {
                OutputSpec.Option o = OutputSpec.option(x, v.at("to"), v.ids);
                return new BlockRef(o.block(), o.state());
            });
            int max = v.integer("max", 1, 1, 6);
            if (from == null && sides.size() > 1)
                throw new RuleException(v.path, "needs \"block\" (what to change) or one \"side\"");
            return of(
                    Text.of(
                            "attunement.action.change_neighbor" + (from == null ? ".side" : to.isAir() ? ".gone" : ""),
                            from == null ? Names.of("side", sides.get(0).id()) : from.names(),
                            Names.of("block", to.id())),
                    h -> {
                        int n = 0;
                        for (Dir d : sides) {
                            BlockRef b = h.view().block(d.dx, d.dy, d.dz);
                            if (n < max && b != null && !b.isAir() && (from == null || from.test(b, h.view()))) {
                                h.setNeighbor(d, to);
                                n++;
                            }
                        }
                    });
        });
        register("spread", v -> {
            int r = v.integer("radius", 1, 1, 4),
                    max = v.integer("max", 1, 1, 26),
                    g = v.integer("generations", 3, 1, 64);
            Action spread = of(Text.of("attunement.action.spread", max, g), h -> h.spread(r, max, g));
            return new Action() {
                @Override
                public void run(Host h) {
                    spread.run(h);
                }

                @Override
                public Text describe() {
                    return spread.describe();
                }

                @Override
                public boolean spreads() {
                    return true;
                }
            };
        });
    }
}
