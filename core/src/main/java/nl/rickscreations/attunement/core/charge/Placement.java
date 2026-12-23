package nl.rickscreations.attunement.core.charge;

import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;

/**
 * How the block got there. Never changes afterwards.
 *
 * @param face     the clicked face, so UP means "standing on something". Null when unknown (pistons, commands).
 * @param against  the block it was placed against at that moment. Null when unknown.
 * @param player   uuid of the player, or null
 */
public record Placement(Source source, Dir face, BlockRef against, String player, boolean sneaking) {
    public enum Source {
        PLAYER,
        FAKE_PLAYER,
        MACHINE,
        NATURAL
    }

    public static final Placement UNKNOWN = new Placement(Source.NATURAL, null, null, null, false);

    /** The side of the block that touches what it was placed against. */
    public Dir contact() {
        return face == null ? Dir.DOWN : face.opposite();
    }
}
