package nl.rickscreations.attunement.core.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.Text;

/** Works out how to set up a rule from its conditions. Every way of an "any_of" gets a scene of its own. */
public final class SceneBuilder {
    /** More ways than this are not shown. */
    static final int MAX_SCENES = 12;

    static final int MAX_CELLS = 512, MAX_MOBS = 4;
    private static final List<Spot> MOB_SPOTS =
            List.of(new Spot(2, 0, 1), new Spot(-2, 0, 1), new Spot(1, 0, 2), new Spot(-1, 0, -2));

    private final Map<Spot, Scene.Cell> cells = new LinkedHashMap<>();
    private final List<Scene.Mob> mobs = new ArrayList<>();
    private final List<Text> notes = new ArrayList<>();

    private SceneBuilder() {}

    /** @param why a line of text about it, or null */
    public record Wish(Need.Around need, Text why) {}

    /** @param extra things to show besides the conditions, such as a booster */
    public static List<Scene> of(Condition when, List<Wish> extra) {
        return ways(when).stream()
                .map(way -> new SceneBuilder().build(way, extra))
                .toList();
    }

    public static List<Scene> of(Condition when) {
        return of(when, List.of());
    }

    /** All combinations of choices. Each is a list of conditions that must hold together. */
    private static List<List<Condition>> ways(Condition c) {
        if (c instanceof Conditions.All all) {
            List<List<Condition>> ways = List.of(List.of());
            for (Condition part : all.parts()) ways = combine(ways, ways(part));
            return ways;
        }
        // A choice between things nobody can see, like day or rain, is one line of text and not two equal pictures.
        if (c instanceof Conditions.Any any && !c.needs().isEmpty())
            return any.parts().stream()
                    .flatMap(p -> ways(p).stream())
                    .limit(MAX_SCENES)
                    .toList();
        return List.of(List.of(c));
    }

    private static List<List<Condition>> combine(List<List<Condition>> left, List<List<Condition>> right) {
        List<List<Condition>> out = new ArrayList<>();
        for (List<Condition> a : left)
            for (List<Condition> b : right) {
                if (out.size() == MAX_SCENES) return out;
                List<Condition> both = new ArrayList<>(a);
                both.addAll(b);
                out.add(both);
            }
        return out;
    }

    private Scene build(List<Condition> way, List<Wish> extra) {
        List<Wish> wishes = new ArrayList<>();
        wishes.addAll(extra);
        Dir face = null;
        List<Condition> against = new ArrayList<>();
        for (Condition c : way) {
            if (c.needs().isEmpty()) notes.add(c.describe());
            for (Need need : c.needs()) {
                if (need instanceof Need.Around around) wishes.add(new Wish(around, c.describe()));
                else if (need instanceof Need.Against) against.add(c);
                else if (need instanceof Need.Mobs mobs) mobs(mobs, c.describe());
                else if (need instanceof Need.Face f) {
                    if (face == null) face = f.sides().get(0);
                    if (f.sides().size() > 1) note(c.describe());
                }
            }
        }
        // First what can only be in one place, then the pickiest.
        wishes.sort(Comparator.comparingInt((Wish w) -> w.need.spots().size() > 1 ? 1 : 0)
                .thenComparingInt(w -> w.need.thing().options().size())
                .thenComparingInt(w -> w.need.spots().size() - w.need.count()));
        Spot support = Spot.of((face == null ? Dir.UP : face).opposite());
        for (Condition c : against)
            for (Need need : c.needs())
                if (need instanceof Need.Against a)
                    wishes.add(
                            0,
                            new Wish(
                                    new Need.Around(new Thing.Blocks(a.spec()), List.of(support), 1, true),
                                    c.describe()));
        wishes.forEach(this::place);
        if (face != null) cells.putIfAbsent(support, new Scene.Cell(new Thing.AnyBlock(), null));
        return new Scene(Map.copyOf(cells), List.copyOf(mobs), List.copyOf(notes));
    }

    private void note(Text text) {
        if (text != null && !notes.contains(text)) notes.add(text);
    }

    private void place(Wish wish) {
        Need.Around need = wish.need;
        int left = need.count();
        for (Spot s : need.spots())
            if (cells.containsKey(s) && cells.get(s).thing().fits(need.thing())) left--;
        for (Spot s : need.spots()) {
            if (left <= 0 || cells.size() >= MAX_CELLS) break;
            if (s.equals(Spot.CENTRE) || cells.containsKey(s)) continue;
            cells.put(s, new Scene.Cell(need.thing(), wish.why));
            left--;
        }
        // Two conditions want the same spot, or there are too many to draw: then the words have to do.
        if (left > 0 || !need.complete()) note(wish.why);
    }

    private void mobs(Need.Mobs what, Text why) {
        for (int i = 0; i < Math.min(what.count(), MAX_MOBS) && mobs.size() < MOB_SPOTS.size(); i++)
            mobs.add(new Scene.Mob(what, MOB_SPOTS.get(mobs.size()), why));
        note(why);
    }
}
