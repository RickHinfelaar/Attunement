package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.ConditionParts.*;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.scene.*;

/**
 * A shape of blocks. Layers go from bottom to top, rows from north to south, characters from west to east.
 * '@' is the charging block, a space is anything.
 */
final class PatternCondition {
    /** All of these are looked at again and again. */
    private static final int MAX_CELLS = 512;

    private PatternCondition() {}

    static Condition parse(JsonElement e, String p, IdCheck ids) {
        JsonView v = JsonView.of(e, p, ids);
        JsonElement layers = v.need("layers"), key = v.need("key");
        boolean rotate = v.bool("rotate", true);
        v.finish();
        if (!layers.isJsonArray() || !key.isJsonObject())
            throw new RuleException(p, "needs \"layers\": [[\"AAA\", ...], ...] and \"key\": {\"A\": block}");
        Map<Character, BlockSpec> specs = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> k : key.getAsJsonObject().entrySet()) {
            if (k.getKey().length() != 1 || "@ ".contains(k.getKey()))
                throw new RuleException(
                        v.at("key") + "." + k.getKey(), "keys are one character, and not '@' or a space");
            specs.put(k.getKey().charAt(0), BlockSpec.parse(k.getValue(), v.at("key") + "." + k.getKey(), ids));
        }
        record Cell(int x, int y, int z, BlockSpec spec) {}
        List<Cell> cells = new ArrayList<>();
        int[] centre = null;
        for (int y = 0; y < layers.getAsJsonArray().size(); y++) {
            String lp = v.at("layers") + "[" + y + "]";
            int z = 0;
            for (JsonElement row : JsonView.list(layers.getAsJsonArray().get(y))) {
                String s = JsonView.string(row, lp);
                for (int x = 0; x < s.length(); x++) {
                    char c = s.charAt(x);
                    if (c == ' ') continue;
                    if (c == '@') {
                        if (centre != null) throw new RuleException(lp, "has more than one '@'");
                        centre = new int[] {x, y, z};
                        continue;
                    }
                    if (!specs.containsKey(c)) throw new RuleException(lp, "'" + c + "' is not in key");
                    if (cells.size() >= MAX_CELLS)
                        throw new RuleException(lp, "has more than " + MAX_CELLS + " blocks");
                    cells.add(new Cell(x, y, z, specs.get(c)));
                }
                z++;
            }
        }
        if (centre == null) throw new RuleException(v.at("layers"), "needs one '@' to mark the charging block");
        int cx = centre[0], cy = centre[1], cz = centre[2];
        for (Cell c : cells)
            if (Math.abs(c.x - cx) > 16 || Math.abs(c.y - cy) > 16 || Math.abs(c.z - cz) > 16)
                throw new RuleException(v.at("layers"), "may reach at most 16 blocks from '@'");
        List<Need> needs = cells.stream()
                .<Need>map(c -> new Need.Around(
                        new Thing.Blocks(c.spec), List.of(new Spot(c.x - cx, c.y - cy, c.z - cz)), 1, true))
                .toList();
        return Condition.around(Condition.Changes.ANY_TIME, t("pattern", cells.size()), needs, w -> {
            for (int r = 0; r < (rotate ? 4 : 1); r++) {
                boolean ok = true;
                for (Cell c : cells) {
                    int x = c.x - cx, z = c.z - cz;
                    for (int i = 0; i < r; i++) {
                        int o = x;
                        x = -z;
                        z = o;
                    }
                    if (!matches(w, c.spec, x, c.y - cy, z)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) return true;
            }
            return false;
        });
    }
}
