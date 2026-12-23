package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.ConditionParts.*;
import static nl.rickscreations.attunement.core.condition.Conditions.register;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;

/** Time, weather, light and other things that change by themselves. */
final class WorldConditions {
    private WorldConditions() {}

    static void registerAll() {
        register("time", (e, p, ids) -> {
            long a, b;
            Object name;
            if (JsonView.isString(e)) {
                String s = e.getAsString();
                JsonView.oneOf(s, p, "day", "night", "sunrise", "noon", "sunset", "midnight");
                long[] r = switch (s) {
                    case "day" -> new long[] {0, 12999};
                    case "night" -> new long[] {13000, 23999};
                    case "sunrise" -> new long[] {23000, 1000};
                    case "noon" -> new long[] {5000, 7000};
                    case "sunset" -> new long[] {11500, 13500};
                    default -> new long[] {17000, 19000};
                };
                a = r[0];
                b = r[1];
                name = Text.of("attunement.time." + s);
            } else {
                if (!e.isJsonArray() || e.getAsJsonArray().size() != 2)
                    throw new RuleException(
                            p,
                            "expected day, night, sunrise, noon, sunset, midnight or [from, to] in ticks but got " + e);
                a = (long) JsonView.number(e.getAsJsonArray().get(0), p + "[0]");
                b = (long) JsonView.number(e.getAsJsonArray().get(1), p + "[1]");
                if (a < 0 || a > 24000 || b < 0 || b > 24000)
                    throw new RuleException(p, "times must be between 0 and 24000 but got " + e);
                name = a + " - " + b;
            }
            // from may be later than to: the range then runs past midnight.
            return Condition.of(false, t("time", name), w -> {
                long d = Math.floorMod(w.dayTime(), 24000L);
                return a <= b ? d >= a && d <= b : d >= a || d <= b;
            });
        });
        number("day", false, true, w -> Math.floorDiv(w.dayTime(), 24000L));
        number("moon_phase", false, false, WorldView::moonPhase);
        register("weather", (e, p, ids) -> {
            List<String> l = new ArrayList<>();
            for (JsonElement x : JsonView.list(e)) {
                String s = JsonView.string(x, p);
                JsonView.oneOf(s, p, "clear", "rain", "thunder");
                l.add(s);
            }
            // Thunder counts as rain too.
            return Condition.of(
                    false,
                    t("weather", new Names("weather", l)),
                    w -> l.contains("thunder") && w.thundering()
                            || l.contains("rain") && w.raining()
                            || l.contains("clear") && !w.raining());
        });
        register("difficulty", (e, p, ids) -> {
            List<String> l = new ArrayList<>();
            for (JsonElement x : JsonView.list(e)) {
                String s = JsonView.string(x, p);
                JsonView.oneOf(s, p, "peaceful", "easy", "normal", "hard");
                l.add(s);
            }
            return Condition.of(false, t("difficulty", new Names("difficulty", l)), w -> l.contains(w.difficulty()));
        });
        register("game_rule", (e, p, ids) -> {
            Map<String, String> m = BlockSpec.state(e, p);
            return Condition.of(
                    false,
                    t(
                            "game_rule",
                            new Names(
                                    "game_rule",
                                    m.entrySet().stream().map(Object::toString).toList())),
                    w -> {
                        for (Map.Entry<String, String> x : m.entrySet())
                            if (!x.getValue().equals(w.gameRule(x.getKey()))) return false;
                        return true;
                    });
        });
        number("light", false, false, w -> w.light("any"));
        number("block_light", false, false, w -> w.light("block"));
        number("sky_light", false, false, w -> w.light("sky"));
        flag("sky", false, WorldView::seesSky);
        register("redstone", (e, p, ids) -> {
            if (JsonView.isBool(e)) {
                boolean on = e.getAsBoolean();
                return Condition.of(
                        false,
                        t(on ? "redstone" : "redstone.not", Text.of("attunement.range.min", "1")),
                        w -> w.redstone() > 0 == on);
            }
            Range r = Range.atLeast(e, p, ids);
            return Condition.of(false, t("redstone", r.text()), w -> r.test(w.redstone()));
        });
        register("mod_loaded", (e, p, ids) -> {
            List<String> l = new ArrayList<>();
            for (JsonElement x : JsonView.list(e)) l.add(JsonView.string(x, p));
            return Condition.of(true, t("mod_loaded", new Names("mod", l)), w -> {
                for (String m : l) if (!w.modLoaded(m)) return false;
                return true;
            });
        });
    }
}
