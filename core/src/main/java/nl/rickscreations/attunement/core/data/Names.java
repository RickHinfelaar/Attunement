package nl.rickscreations.attunement.core.data;

import java.util.List;

/**
 * Ids inside a {@link Text} that a player should see by name.
 *
 * @param kind what the ids are: block, item, fluid, entity, effect, biome, dimension, side and so on
 */
public record Names(String kind, List<String> ids) {
    public static Names of(String kind, String id) {
        return new Names(kind, List.of(id));
    }

    @Override
    public String toString() {
        return String.join(" / ", ids);
    }
}
