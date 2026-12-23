package nl.rickscreations.attunement.core.scene;

import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.data.Text;

/**
 * One way to set up a rule: what goes where around the charging block. Says nothing about how to draw it.
 *
 * @param cells everything except the charging block itself
 * @param notes conditions that a picture cannot show, or not completely
 */
public record Scene(Map<Spot, Cell> cells, List<Mob> mobs, List<Text> notes) {
    /** @param why the condition it comes from, or null */
    public record Cell(Thing thing, Text why) {}

    public record Mob(Need.Mobs what, Spot spot, Text why) {}
}
