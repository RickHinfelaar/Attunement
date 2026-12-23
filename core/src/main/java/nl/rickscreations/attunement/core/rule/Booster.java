package nl.rickscreations.attunement.core.rule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.ParseLog;
import nl.rickscreations.attunement.core.json.RuleException;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.scene.*;

/** Blocks that make charging blocks around them faster or slower. Parsed from JSON, either a file of its own or inside a rule. Immutable. */
public final class Booster {
    public static final int MAX_DISTANCE = 5;
    private static final Effects.Particles DEFAULT_PARTICLES =
            new Effects.Particles(Effects.Particles.type("minecraft:enchant"), 1, 0, 0, null, 1, 1);

    public final String id;
    public final JsonObject source;
    public final BlockSpec block;
    /** Speed of one block. 2 is twice as fast, 0.5 half as fast. */
    public final double speed;
    /** More blocks than this do not help. */
    public final int max, distance;

    public final List<Dir> sides;
    public final List<String> sideNames;
    public final String stacking;
    /** Rule ids, a trailing * matches everything that starts like that. */
    public final List<String> rules;

    public final Condition when;
    public final Effects.Particles particles;

    Booster(String id, JsonView v, boolean file) {
        this.id = id;
        source = v.json;
        v.has("id");
        block = BlockSpec.parse(v.need("block"), v.at("block"), v.ids);
        v.need("speed");
        speed = v.number("speed", 1, 0, 100);
        if (speed == 1 && v.ids instanceof ParseLog l) l.warn(v.at("speed"), "is 1, so this does nothing");
        max = v.integer("max", 6, 1, 1000);
        distance = v.integer("distance", 1, 1, MAX_DISTANCE);
        sideNames = v.read("side", List.of("any"), Dir::names);
        sides = v.read("side", List.of(Dir.values()), x -> List.copyOf(Dir.sides(x, v.at("side"))));
        if (v.has("side") && distance > 1) throw new RuleException(v.at("side"), "only works with distance 1");
        stacking = v.choice("stacking", "add", "add", "multiply", "once");
        when = v.read("when", Conditions.ALWAYS, e -> Conditions.parse(e, v.at("when"), v.ids));
        particles = v.read(
                "particles",
                DEFAULT_PARTICLES,
                e -> Effects.Particles.parse(e, v.at("particles"), v.ids, DEFAULT_PARTICLES));
        if (!file) {
            rules = List.of();
            return;
        }
        rules = v.read("rules", List.of("*"), e -> {
            List<String> l = new ArrayList<>();
            for (JsonElement x : JsonView.list(e)) {
                String s = JsonView.string(x, "rules");
                l.add(
                        s.equals("*")
                                ? s
                                : s.endsWith("*") ? (s.contains(":") ? s : "minecraft:" + s) : Ids.check(s, "rules"));
            }
            return List.copyOf(l);
        });
    }

    static boolean matches(String pattern, String rule) {
        return pattern.endsWith("*")
                ? rule.startsWith(pattern.substring(0, pattern.length() - 1))
                : pattern.equals(rule);
    }

    public boolean appliesTo(Rule r) {
        for (String p : rules) if (matches(p, r.id)) return true;
        return false;
    }

    /** Where one of these can stand. */
    public Need.Around need() {
        return new Need.Around(
                new Thing.Blocks(block), distance > 1 ? Spot.within(distance) : Spot.sides(sides), 1, true);
    }

    /** What n of these blocks do together. */
    public double total(int n) {
        n = Math.min(n, max);
        if (n <= 0) return 1;
        return switch (stacking) {
            case "multiply" -> Math.pow(speed, n);
            case "once" -> speed;
            default -> Math.max(0, 1 + (speed - 1) * n);
        };
    }

    public boolean reaches(int dx, int dy, int dz) {
        int d = dx * dx + dy * dy + dz * dz;
        if (d == 0 || d > distance * distance) return false;
        if (distance > 1) return true;
        for (Dir s : sides) if (s.dx == dx && s.dy == dy && s.dz == dz) return true;
        return false;
    }

    /** Speed from everything around the block. Looks at every position once, however many boosters there are. */
    public static double speed(List<Booster> list, WorldView w) {
        int far = 1, n = list.size();
        int[] found = new int[n];
        boolean[] on = new boolean[n];
        boolean any = false;
        for (int i = 0; i < n; i++)
            if (on[i] = (list.get(i).distance == 1 || w.mayHave(list.get(i).block, list.get(i).distance))
                    && list.get(i).when.test(w)) {
                far = Math.max(far, list.get(i).distance);
                any = true;
            }
        if (!any) return 1;
        for (int x = -far; x <= far; x++)
            for (int y = -far; y <= far; y++)
                for (int z = -far; z <= far; z++) {
                    int d = x * x + y * y + z * z;
                    if (d == 0 || d > far * far) continue;
                    BlockRef b = w.block(x, y, z);
                    if (b == null || b.id().equals("minecraft:air")) continue;
                    for (int i = 0; i < n; i++)
                        if (on[i]
                                && found[i] < list.get(i).max
                                && list.get(i).reaches(x, y, z)
                                && list.get(i).block.test(b, w)) found[i]++;
                }
        double s = 1;
        for (int i = 0; i < n; i++) s *= list.get(i).total(found[i]);
        return s;
    }

    /** Ticks between two looks around. Large areas are looked at less often, so the cost per tick stays about the same. */
    public static int interval(List<Booster> list) {
        int far = 1;
        for (Booster b : list) far = Math.max(far, b.distance);
        return switch (far) {
            // A block next to it that comes or goes is seen at once.
            case 1 -> 100;
            case 2 -> 20;
            case 3 -> 40;
            case 4 -> 80;
            default -> 100;
        };
    }

    /** False when conditions of one of them can change at any time. */
    static boolean calm(List<Booster> list) {
        for (Booster b : list) if (b.when.changes() == Condition.Changes.ANY_TIME) return false;
        return true;
    }

    @Override
    public String toString() {
        return id;
    }
}
