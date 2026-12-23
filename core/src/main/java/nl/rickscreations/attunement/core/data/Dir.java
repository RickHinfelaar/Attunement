package nl.rickscreations.attunement.core.data;

import com.google.gson.JsonElement;
import java.util.*;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

public enum Dir {
    DOWN(0, -1, 0),
    UP(0, 1, 0),
    NORTH(0, 0, -1),
    SOUTH(0, 0, 1),
    WEST(-1, 0, 0),
    EAST(1, 0, 0);
    public final int dx, dy, dz;

    Dir(int dx, int dy, int dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Dir opposite() {
        return values()[ordinal() ^ 1];
    }

    public boolean horizontal() {
        return dy == 0;
    }

    public static Dir byId(String s) {
        for (Dir d : values()) if (d.id().equals(s)) return d;
        return null;
    }

    /** The sides as written, for a text. */
    public static List<String> names(JsonElement e) {
        return JsonView.list(e).stream().map(JsonElement::getAsString).toList();
    }

    /** A side, a group of sides (any, horizontal, vertical), or a list of those. Every side is there once, however often it is named. */
    public static List<Dir> sides(JsonElement e, String path) {
        Set<Dir> out = new LinkedHashSet<>();
        for (JsonElement x : JsonView.list(e)) {
            String s = JsonView.string(x, path);
            switch (s) {
                case "any" -> out.addAll(List.of(Dir.values()));
                case "horizontal" -> out.addAll(List.of(Dir.NORTH, Dir.SOUTH, Dir.WEST, Dir.EAST));
                case "vertical" -> out.addAll(List.of(Dir.DOWN, Dir.UP));
                default -> {
                    Dir d = Dir.byId(s);
                    if (d == null)
                        JsonView.oneOf(
                                s,
                                path,
                                "any",
                                "horizontal",
                                "vertical",
                                "down",
                                "up",
                                "north",
                                "south",
                                "west",
                                "east");
                    out.add(d);
                }
            }
        }
        if (out.isEmpty()) throw new RuleException(path, "needs at least one side");
        // Not List.copyOf: that one cannot be asked about a side that is not known.
        return new ArrayList<>(out);
    }
}
