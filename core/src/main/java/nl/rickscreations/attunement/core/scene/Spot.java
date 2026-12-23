package nl.rickscreations.attunement.core.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import nl.rickscreations.attunement.core.data.Dir;

/** A place, counted from the charging block. */
public record Spot(int x, int y, int z) {
    public static final Spot CENTRE = new Spot(0, 0, 0);
    /** Left and right get filled first, so a picture stays open at the front. */
    private static final List<Dir> ORDER = List.of(Dir.WEST, Dir.EAST, Dir.NORTH, Dir.SOUTH, Dir.DOWN, Dir.UP);

    public static Spot of(Dir side) {
        return new Spot(side.dx, side.dy, side.dz);
    }

    public static List<Spot> sides(List<Dir> sides) {
        return ORDER.stream().filter(sides::contains).map(Spot::of).toList();
    }

    /** Close by, but not touching when there is room, so it does not look like a neighbour. */
    public static List<Spot> within(int radius) {
        List<Spot> all = new ArrayList<>();
        int far = Math.min(radius, 4), best = radius > 1 ? 4 : 1;
        for (int x = -far; x <= far; x++)
            for (int y = -far; y <= far; y++)
                for (int z = -far; z <= far; z++) {
                    int d = x * x + y * y + z * z;
                    if (d > 0 && d <= radius * radius) all.add(new Spot(x, y, z));
                }
        all.sort(Comparator.comparingInt((Spot s) -> Math.abs(s.y))
                .thenComparingInt(s -> Math.abs(s.x * s.x + s.z * s.z - best)));
        return List.copyOf(all);
    }
}
