package nl.rickscreations.attunement.core.rule;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import nl.rickscreations.attunement.core.action.*;
import nl.rickscreations.attunement.core.charge.*;
import nl.rickscreations.attunement.core.condition.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.look.*;

/** Reads rule files. Never throws for bad input: every problem ends up in the log of the result. */
public final class RuleParser {
    public static final int FORMAT_VERSION = 1;

    private RuleParser() {}

    public static Parsed<Rule> rule(String id, JsonElement json, IdCheck ids) {
        return Parsed.read(json, ids, v -> {
            Rule rule = new Rule(id, v);
            v.finish();
            crossCheck(rule, v);
            return rule;
        });
    }

    public static Parsed<Booster> booster(String id, JsonElement json, IdCheck ids) {
        return Parsed.read(json, ids, v -> {
            Booster booster = new Booster(id, v, true);
            v.finish();
            return booster;
        });
    }

    public static boolean isBooster(JsonElement json) {
        JsonElement type = json.isJsonObject() ? json.getAsJsonObject().get("type") : null;
        return type != null && JsonView.isString(type) && type.getAsString().equals("booster");
    }

    /** The fields every kind of file has. Returns why it is not active, or null. */
    static String header(JsonView v) {
        if (v.json.has("type")) v.choice("type", "rule", "rule", "booster");
        if (!v.bool("enabled", true)) return "disabled";
        if (v.has("requires_mods"))
            for (JsonElement m : JsonView.list(v.get("requires_mods"))) {
                String mod = JsonView.string(m, "requires_mods");
                if (!v.ids.modLoaded(mod)) return "mod '" + mod + "' is not installed";
            }
        int format = v.integer("format_version", FORMAT_VERSION, 1, 1_000_000);
        if (format > FORMAT_VERSION)
            throw new RuleException(
                    "format_version",
                    "is " + format + " but this version of the mod only understands up to " + FORMAT_VERSION
                            + ". Update the mod");
        return null;
    }

    private static void crossCheck(Rule rule, JsonView v) {
        if (!(v.ids instanceof ParseLog log)) return;
        if (v.has("random_steps") && !rule.randomTick)
            log.warn("random_steps", "does nothing unless mode is random_tick");
        List<Action> actions = new ArrayList<>(rule.onStart);
        actions.addAll(rule.onFinish);
        if (rule.fail != null) actions.addAll(rule.fail.actions());
        if (rule.playerPlacedOnly && actions.stream().anyMatch(Action::spreads))
            log.warn(
                    "player_placed_only",
                    "must be false for 'spread' to do anything. Placed blocks that match already change by themselves");
        if (rule.input == null || rule.output == null) return;
        List<OutputSpec.Option> outputs = rule.output.all();
        long same = outputs.stream().filter(o -> isInput(rule.input, o)).count();
        if (same == outputs.size())
            log.error(new RuleException(
                    "output",
                    "is the same block as the input (" + outputs.get(0).block() + ")"));
        else if (same > 0) log.warn("output", "one of the outputs is the same block as the input");
    }

    private static boolean isInput(BlockSpec input, OutputSpec.Option output) {
        for (BlockSpec.Entry e : input.entries())
            if (!e.tag()
                    && e.id().equals(output.block())
                    && e.props().entrySet().containsAll(output.state().entrySet())) return true;
        return false;
    }

    static List<Rule.Multiplier> multipliers(JsonElement e, IdCheck ids) {
        List<Rule.Multiplier> out = new ArrayList<>();
        for (JsonElement x : JsonView.list(e)) {
            JsonView v = JsonView.of(x, "speed[" + out.size() + "]", ids);
            Condition when = Conditions.parse(v.need("when"), v.at("when"), ids);
            v.need("multiply");
            out.add(new Rule.Multiplier(when, v.number("multiply", 1, 0, 1000)));
            v.finish();
        }
        return List.copyOf(out);
    }

    static List<Rule.Feed> feeds(JsonElement e, IdCheck ids) {
        List<Rule.Feed> out = new ArrayList<>();
        for (JsonElement x : JsonView.list(e)) out.add(feed(x, "feed[" + out.size() + "]", ids));
        return List.copyOf(out);
    }

    static List<Booster> boosters(String rule, JsonElement e, IdCheck ids) {
        List<Booster> out = new ArrayList<>();
        for (JsonElement x : JsonView.list(e)) {
            JsonView v = JsonView.of(x, "boosters[" + out.size() + "]", ids);
            out.add(new Booster(rule + "/booster_" + out.size(), v, false));
            v.finish();
        }
        return List.copyOf(out);
    }

    static Rule.Limits limits(JsonElement e, IdCheck ids) {
        JsonView v = JsonView.of(e, "limits", ids);
        Rule.Limits limits = new Rule.Limits(
                v.integer("per_chunk", 0, 0, 65536),
                v.integer("per_player", 0, 0, 65536),
                v.ticks("cooldown", 0),
                v.integer("max_uses", 0, 0, Integer.MAX_VALUE),
                v.choice("scope", "world", "world", "player"));
        v.finish();
        return limits;
    }

    static Rule.Fail fail(JsonElement e, IdCheck ids) {
        JsonView v = JsonView.of(e, "fail", ids);
        v.need("chance");
        Rule.Fail fail = new Rule.Fail(
                v.number("chance", 0, 0, 1),
                v.read("output", null, o -> OutputSpec.option(o, "fail.output", ids)),
                v.read("actions", List.of(), a -> Actions.parse(a, "fail.actions", ids)));
        v.finish();
        return fail;
    }

    static <T> T required(JsonView v, String key, Function<JsonElement, T> f) {
        return ParseLog.attempt(v.ids, null, () -> f.apply(v.need(key)));
    }

    static Rule.Feed feed(JsonElement e, String path, IdCheck ids) {
        if (JsonView.isString(e)) return new Rule.Feed(IdSpec.parse(e, path, "item", ids), 1, true, 1, 0, true, true);
        JsonView v = JsonView.of(e, path, ids);
        IdSpec item = IdSpec.parse(v.need("item"), v.at("item"), "item", ids);
        boolean boost = v.has("speed");
        Rule.Feed f = new Rule.Feed(
                item,
                v.integer("count", 1, 1, 4096),
                v.bool("required", !boost),
                v.number("speed", 1, 0.01, 1000),
                v.ticks("duration", 100),
                v.bool("hand", true),
                v.bool("dropped", true));
        v.finish();
        if (!f.required() && !boost)
            throw new RuleException(path, "an optional feed needs \"speed\", otherwise it does nothing");
        if (!f.hand() && !f.dropped())
            throw new RuleException(path, "hand and dropped are both false, so it can never be fed");
        return f;
    }

    static List<Rule.Stage> stages(JsonElement e, IdCheck ids, Effects base) {
        List<Rule.Stage> l = new ArrayList<>();
        double last = 0;
        int i = 0;
        for (JsonElement x : JsonView.list(e)) {
            JsonView v = JsonView.of(x, "stages[" + i++ + "]", ids);
            v.need("at");
            double at = v.number("at", 0.5, 0.001, 0.999);
            if (at <= last)
                throw new RuleException(v.at("at"), "stages must go up, but " + at + " comes after " + last);
            last = at;
            l.add(new Rule.Stage(
                    at,
                    v.read("block", null, o -> OutputSpec.option(o, v.at("block"), ids)),
                    v.read("effects", base, o -> Effects.parse(o, v.at("effects"), ids, base)),
                    v.read("sound", null, o -> Effects.sound(o, v.at("sound"), ids))));
            v.finish();
        }
        return List.copyOf(l);
    }

    static Rule.Break onBreak(JsonElement e, IdCheck ids) {
        ids.field("on_break", "choice", List.of("normal", "input", "output", "nothing"), "normal");
        if (JsonView.isString(e)) {
            JsonView.oneOf(e.getAsString(), "on_break", "normal", "input", "output", "nothing");
            return new Rule.Break(e.getAsString(), List.of(), 0, false, null);
        }
        JsonView v = JsonView.of(e, "on_break", ids);
        List<Rule.Drop> items = v.read("items", List.of(), a -> {
            List<Rule.Drop> l = new ArrayList<>();
            for (JsonElement x : JsonView.list(a)) {
                JsonView d = JsonView.isString(x) ? null : JsonView.of(x, "on_break.items", ids);
                String item =
                        Ids.check(JsonView.string(d == null ? x : d.need("item"), "on_break.items"), "on_break.items");
                if (!ids.exists("item", item)) throw ids.unknown("item", item, "on_break.items");
                l.add(new Rule.Drop(item, d == null ? 1 : d.integer("count", 1, 1, 640)));
                if (d != null) d.finish();
            }
            return List.copyOf(l);
        });
        Rule.Break b = new Rule.Break(
                items.isEmpty() ? v.choice("drops", "normal", "normal", "input", "output", "nothing") : "items",
                items,
                v.number("after", 0, 0, 1),
                v.bool("silk_touch", false),
                v.read("tool", null, x -> IdSpec.parse(x, "on_break.tool", "item", ids)));
        v.finish();
        return b;
    }

    static Rule.After after(JsonElement e, IdCheck ids) {
        if (JsonView.isString(e)) {
            JsonView.oneOf(e.getAsString(), "after", "stay");
            return Rule.After.STAY;
        }
        JsonView v = JsonView.of(e, "after", ids);
        Rule.After a;
        if (v.has("chain")) {
            String c = JsonView.string(v.get("chain"), "after.chain");
            a = new Rule.After("chain", 0, 0, c.equals("any") ? c : Ids.check(c, "after.chain"), false);
        } else {
            v.need("revert");
            a = new Rule.After(
                    "revert",
                    Math.max(1, v.ticks("revert", 600)),
                    Math.max(1, v.ticks("duration", 20)),
                    null,
                    v.bool("repeat", false));
        }
        v.finish();
        return a;
    }
}
