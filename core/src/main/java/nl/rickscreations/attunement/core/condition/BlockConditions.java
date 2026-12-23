package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.ConditionParts.*;
import static nl.rickscreations.attunement.core.condition.Conditions.register;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.condition.Condition.Changes;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.scene.*;

/** What is around the block. */
final class BlockConditions {
    private static final List<String> ANY = List.of("any");

    private BlockConditions() {}

    static void registerAll() {
        register("against", (e, p, ids) -> {
            BlockSpec s = BlockSpec.parse(e, p, ids);
            return Condition.around(
                    Changes.NEVER,
                    t("against", s.names()),
                    List.of(new Need.Against(s)),
                    w -> w.placement().against() != null && s.test(w.placement().against(), w));
        });
        register("face", (e, p, ids) -> {
            List<Dir> d = Dir.sides(e, p);
            return Condition.around(
                    Changes.NEVER,
                    t("face", new Names("side", Dir.names(e))),
                    List.of(new Need.Face(d)),
                    w -> d.contains(w.placement().face()));
        });
        register("neighbors", (e, p, ids) -> {
            if (!e.isJsonArray()) return neighbor(e, p, ids);
            List<Condition> l = new ArrayList<>();
            for (int i = 0; i < e.getAsJsonArray().size(); i++)
                l.add(neighbor(e.getAsJsonArray().get(i), p + "[" + i + "]", ids));
            return new Conditions.All(l);
        });
        register("above", (e, p, ids) -> {
            BlockSpec s = BlockSpec.parse(e, p, ids);
            return Condition.around(
                    Changes.WITH_NEIGHBORS, t("above", s.names()), at(s, Dir.UP), w -> matches(w, s, 0, 1, 0));
        });
        register("below", (e, p, ids) -> {
            BlockSpec s = BlockSpec.parse(e, p, ids);
            return Condition.around(
                    Changes.WITH_NEIGHBORS, t("below", s.names()), at(s, Dir.DOWN), w -> matches(w, s, 0, -1, 0));
        });
        register("near_block", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            BlockSpec s = BlockSpec.parse(v.need("block"), v.at("block"), ids);
            int r = v.integer("distance", 4, 1, 8);
            Range count = v.read("count", Range.AT_LEAST_ONE, x -> Range.atLeast(x, v.at("count"), ids));
            v.finish();
            return Condition.around(
                    r == 1 ? Changes.WITH_NEIGHBORS : Changes.ANY_TIME,
                    around(t("near_block", s.names(), r), count, ANY),
                    need(new Thing.Blocks(s), Spot.within(r), count, false),
                    w -> {
                        if (!w.mayHave(s, r)) return count.test(0);
                        int n = 0;
                        for (int x = -r; x <= r; x++)
                            for (int y = -r; y <= r; y++)
                                for (int z = -r; z <= r; z++) {
                                    if ((x | y | z) == 0 || x * x + y * y + z * z > r * r || !matches(w, s, x, y, z))
                                        continue;
                                    // Stop as soon as the answer is known.
                                    if (++n > count.max()) return false;
                                    if (n >= count.min() && Double.isInfinite(count.max())) return true;
                                }
                        return count.test(n);
                    });
        });
        register("pattern", PatternCondition::parse);
        register("fluid", BlockConditions::fluid);
    }

    private static List<Need> at(BlockSpec s, Dir side) {
        return List.of(new Need.Around(new Thing.Blocks(s), List.of(Spot.of(side)), 1, true));
    }

    /** Nothing to show when none is fine too. */
    private static List<Need> need(Thing thing, List<Spot> spots, Range count, boolean complete) {
        if (count.min() < 1) return List.of();
        int least = (int) Math.min(1000, Math.ceil(count.min()));
        return List.of(new Need.Around(thing, spots, least, complete && Double.isInfinite(count.max())));
    }

    private static Condition neighbor(JsonElement e, String p, IdCheck ids) {
        BlockSpec s;
        List<Dir> sides;
        Range count;
        List<String> side;
        if (e.isJsonObject()
                && !e.getAsJsonObject().has("state")
                && !e.getAsJsonObject().has("tag")) {
            JsonView v = JsonView.of(e, p, ids);
            s = BlockSpec.parse(v.need("block"), v.at("block"), ids);
            side = sideName(v);
            sides = v.read("side", List.of(Dir.values()), x -> Dir.sides(x, v.at("side")));
            count = v.read("count", Range.AT_LEAST_ONE, x -> Range.atLeast(x, v.at("count"), ids));
            v.finish();
            checkCount(count, sides, v);
        } else {
            s = BlockSpec.parse(e, p, ids);
            side = ANY;
            sides = List.of(Dir.values());
            count = Range.AT_LEAST_ONE;
        }
        return Condition.around(
                Changes.WITH_NEIGHBORS,
                around(t("neighbors", s.names()), count, side),
                need(new Thing.Blocks(s), Spot.sides(sides), count, true),
                w -> {
                    int n = 0;
                    for (Dir d : sides) if (matches(w, s, d.dx, d.dy, d.dz)) n++;
                    return count.test(n);
                });
    }

    private static Condition fluid(JsonElement e, String p, IdCheck ids) {
        if (!e.isJsonArray() || !e.getAsJsonArray().get(0).isJsonObject()) return oneFluid(e, p, ids);
        List<Condition> parts = new ArrayList<>();
        for (int i = 0; i < e.getAsJsonArray().size(); i++)
            parts.add(oneFluid(e.getAsJsonArray().get(i), p + "[" + i + "]", ids));
        return new Conditions.All(parts);
    }

    private static Condition oneFluid(JsonElement e, String p, IdCheck ids) {
        if (!e.isJsonObject())
            return touching(IdSpec.parse(e, p, "fluid", ids), List.of(Dir.values()), ANY, Range.AT_LEAST_ONE, false);
        JsonView v = JsonView.of(e, p, ids);
        IdSpec fluid = IdSpec.parse(v.need("fluid"), v.at("fluid"), "fluid", ids);
        String mode = v.choice("mode", "touching", "touching", "submerged");
        boolean source = v.bool("source", false);
        if (mode.equals("submerged")) {
            v.finish();
            return submerged(fluid, source);
        }
        List<Dir> sides = v.read("side", List.of(Dir.values()), x -> Dir.sides(x, v.at("side")));
        Range count = v.read("count", Range.AT_LEAST_ONE, x -> Range.atLeast(x, v.at("count"), ids));
        List<String> side = sideName(v);
        v.finish();
        checkCount(count, sides, v);
        return touching(fluid, sides, side, count, source);
    }

    private static Condition touching(IdSpec fluid, List<Dir> sides, List<String> side, Range count, boolean source) {
        Text text = around(t(source ? "fluid.source" : "fluid.touching", fluid.names("fluid")), count, side);
        return Condition.around(
                Changes.WITH_NEIGHBORS, text, need(new Thing.Fluid(fluid), Spot.sides(sides), count, true), w -> {
                    int n = 0;
                    for (Dir d : sides) if (isFluid(w, fluid, d, source)) n++;
                    return count.test(n);
                });
    }

    private static Condition submerged(IdSpec fluid, boolean source) {
        List<Dir> covered =
                Arrays.stream(Dir.values()).filter(d -> d != Dir.DOWN).toList();
        return Condition.around(
                Changes.WITH_NEIGHBORS,
                t("fluid.submerged", fluid.names("fluid")),
                List.of(new Need.Around(new Thing.Fluid(fluid), Spot.sides(covered), covered.size(), true)),
                w -> {
                    for (Dir d : Dir.values()) if (d != Dir.DOWN && !isFluid(w, fluid, d, source)) return false;
                    return true;
                });
    }

    private static boolean isFluid(WorldView w, IdSpec fluid, Dir d, boolean source) {
        return fluid.test(w.fluid(d.dx, d.dy, d.dz), w::fluidHasTag) && (!source || w.fluidSource(d.dx, d.dy, d.dz));
    }

    private static List<String> sideName(JsonView v) {
        return v.has("side") ? Dir.names(v.json.get("side")) : ANY;
    }

    private static void checkCount(Range count, List<Dir> sides, JsonView v) {
        if (count.min() > sides.size())
            throw new RuleException(
                    v.at("count"),
                    "asks for " + JsonView.trim(count.min()) + " but only " + sides.size() + " side(s) are checked");
    }
}
