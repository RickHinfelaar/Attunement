package nl.rickscreations.attunement.core.scene;

import java.util.List;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.IdSpec;

/** What a condition asks for around the block, so it can be shown and not only described. */
public sealed interface Need {
    /**
     * So many of a thing on any of these spots.
     *
     * @param complete false when a picture does not say everything, such as a maximum or a radius. The text then stays
     */
    record Around(Thing thing, List<Spot> spots, int count, boolean complete) implements Need {}

    /** The block it was placed against. Where that is depends on {@link Face}. */
    record Against(BlockSpec spec) implements Need {}

    /** The side of the other block that was clicked. */
    record Face(List<Dir> sides) implements Need {}

    /** @param type null for any mob */
    record Mobs(IdSpec type, int count) implements Need {}
}
