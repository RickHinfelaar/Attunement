package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.ConditionParts.*;
import static nl.rickscreations.attunement.core.condition.Conditions.register;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.condition.Condition.Changes;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.scene.Need;

/** The player who placed the block, and who is nearby. */
final class PlacerConditions {
    private PlacerConditions() {}

    static void registerAll() {
        register("placer_advancement", (e, p, ids) -> {
            String s = Ids.check(JsonView.string(e, p), p);
            return placer(t("placer_advancement", Names.of("advancement", s)), x -> x.hasAdvancement(s));
        });
        register("placer_level", (e, p, ids) -> {
            Range r = Range.atLeast(e, p, ids);
            return placer(t("placer_level", r.text()), x -> r.test(x.level()));
        });
        register("placer_holds", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "item", ids);
            return placer(t("placer_holds", s.names("item")), x -> x.holds(s));
        });
        register("placer_wears", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "item", ids);
            return placer(t("placer_wears", s.names("item")), x -> x.wears(s));
        });
        register("placer_effect", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "effect", ids);
            return placer(t("placer_effect", s.names("effect")), x -> {
                for (String id : s.entries()) if (x.hasEffect(id)) return true;
                return false;
            });
        });
        register("placer_team", (e, p, ids) -> {
            String s = JsonView.string(e, p);
            return placer(t("placer_team", s), x -> x.team().equals(s));
        });
        register("placer_score", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            String o = JsonView.string(v.need("objective"), v.at("objective"));
            Range r = Range.atLeast(v.need("value"), v.at("value"), ids);
            v.finish();
            return placer(t("placer_score", o, r.text()), x -> {
                Integer n = x.score(o);
                return n != null && r.test(n);
            });
        });
        register("placer_game_mode", (e, p, ids) -> {
            String s = JsonView.string(e, p);
            JsonView.oneOf(s, p, "survival", "creative", "adventure", "spectator");
            return placer(
                    t("placer_game_mode", Names.of("game_mode", s)),
                    x -> x.gameMode().equals(s));
        });
        flag("placer_sneaking", true, w -> w.placement().sneaking());
        register("player_nearby", (e, p, ids) -> {
            if (JsonView.isNumber(e)) {
                double r = JsonView.number(e, p);
                if (r < 0.5 || r > 64)
                    throw new RuleException(p, "must be between 0.5 and 64 but is " + JsonView.trim(r));
                return Condition.of(
                        false,
                        t("player_nearby", Range.AT_LEAST_ONE.text(), JsonView.trim(r)),
                        w -> w.countPlayers(r) > 0);
            }
            JsonView v = JsonView.of(e, p, ids);
            double r = v.number("distance", 8, 0.5, 64);
            Range c = v.read("count", Range.AT_LEAST_ONE, x -> Range.atLeast(x, v.at("count"), ids));
            v.finish();
            return Condition.of(false, t("player_nearby", c.text(), JsonView.trim(r)), w -> c.test(w.countPlayers(r)));
        });
        register("entities", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            IdSpec s = v.read("type", null, x -> IdSpec.parse(x, v.at("type"), "entity", ids));
            double r = v.number("distance", 5, 0.5, 32);
            Range c = v.read("count", Range.AT_LEAST_ONE, x -> Range.atLeast(x, v.at("count"), ids));
            v.finish();
            return Condition.around(
                    Changes.ANY_TIME,
                    around(
                            t(
                                    "entities",
                                    s == null ? Text.of("attunement.any_mob") : s.names("entity"),
                                    JsonView.trim(r)),
                            c,
                            List.of("any")),
                    c.min() < 1 ? List.of() : List.of(new Need.Mobs(s, (int) Math.min(64, Math.ceil(c.min())))),
                    w -> c.test(w.countEntities(s, r)));
        });
    }

    private interface PlayerTest {
        boolean get(WorldView.PlayerView p);
    }

    /** An offline player never matches, so the charge waits for them. */
    private static Condition placer(Text text, PlayerTest test) {
        return Condition.of(false, text, w -> {
            WorldView.PlayerView p = w.placer();
            return p != null && test.get(p);
        });
    }
}
