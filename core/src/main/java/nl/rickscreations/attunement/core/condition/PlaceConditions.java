package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.ConditionParts.*;
import static nl.rickscreations.attunement.core.condition.Conditions.register;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;

/** Where the block is. */
final class PlaceConditions {
    private PlaceConditions() {}

    static void registerAll() {
        register("dimension", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "dimension", ids);
            return Condition.of(
                    true,
                    t("dimension", s.names("dimension")),
                    w -> s.test(w.dimension(), (id, tag) -> w.dimensionHasTag(tag)));
        });
        register("biome", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "biome", ids);
            return Condition.of(
                    false, t("biome", s.names("biome")), w -> s.test(w.biome(), (id, tag) -> w.biomeHasTag(tag)));
        });
        number("temperature", false, false, WorldView::temperature);
        number("downfall", false, false, WorldView::downfall);
        number("x", true, false, WorldView::x);
        number("y", true, false, WorldView::y);
        number("z", true, false, WorldView::z);
        register("height", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            String from = v.choice("from", "sea_level", "sea_level", "bottom", "top");
            Range r = minMax(v);
            v.finish();
            return Condition.of(
                    true,
                    t("height." + from, r.text()),
                    w -> r.test(w.y()
                            - switch (from) {
                                case "bottom" -> w.minY();
                                case "top" -> w.maxY();
                                default -> w.seaLevel();
                            }));
        });
        register("distance", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            double[] to = v.read("to", null, x -> {
                if (JsonView.isString(x)) {
                    JsonView.oneOf(x.getAsString(), v.at("to"), "spawn");
                    return null;
                }
                if (!x.isJsonArray() || x.getAsJsonArray().size() != 3)
                    throw new RuleException(v.at("to"), "expected \"spawn\" or [x, y, z] but got " + x);
                double[] a = new double[3];
                for (int i = 0; i < 3; i++)
                    a[i] = JsonView.number(x.getAsJsonArray().get(i), v.at("to") + "[" + i + "]");
                return a;
            });
            boolean flat = v.bool("horizontal", false);
            Range r = minMax(v);
            v.finish();
            Object target = to == null
                    ? Text.of("attunement.spawn")
                    : JsonView.trim(to[0]) + " " + JsonView.trim(to[1]) + " " + JsonView.trim(to[2]);
            return Condition.of(to != null, t("distance", target, r.text()), w -> {
                double dx = w.x() - (to == null ? w.spawnX() : to[0]),
                        dy = flat ? 0 : w.y() - (to == null ? w.spawnY() : to[1]),
                        dz = w.z() - (to == null ? w.spawnZ() : to[2]);
                return r.test(Math.sqrt(dx * dx + dy * dy + dz * dz));
            });
        });
        register("every", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            int x = v.integer("x", 1, 1, 30_000_000),
                    y = v.integer("y", 1, 1, 30_000_000),
                    z = v.integer("z", 1, 1, 30_000_000),
                    o = v.integer("offset", 0, 0, 30_000_000);
            v.finish();
            return Condition.of(
                    true,
                    t("every", x, y, z),
                    w -> Math.floorMod(w.x() - o, x) == 0
                            && Math.floorMod(w.y() - (y == 1 ? 0 : o), y) == 0
                            && Math.floorMod(w.z() - o, z) == 0);
        });
        register("chunk_position", (e, p, ids) -> {
            JsonView v = JsonView.of(e, p, ids);
            Range all = new Range(0, 15);
            Range x = v.read("x", all, a -> Range.parse(a, v.at("x"), ids)),
                    z = v.read("z", all, a -> Range.parse(a, v.at("z"), ids));
            v.finish();
            return Condition.of(
                    true, t("chunk_position", x.text(), z.text()), w -> x.test(w.x() & 15) && z.test(w.z() & 15));
        });
        register("structure", (e, p, ids) -> {
            IdSpec s = IdSpec.parse(e, p, "structure", ids);
            return Condition.of(true, t("structure", s.names("structure")), w -> {
                for (String id : s.entries()) if (w.inStructure(id)) return true;
                return false;
            });
        });
    }
}
