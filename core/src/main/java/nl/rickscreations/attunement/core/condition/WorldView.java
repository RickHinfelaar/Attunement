package nl.rickscreations.attunement.core.condition;

import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdSpec;

/** Everything a condition may ask about the position of a charging block. Each Minecraft version implements this once. */
public interface WorldView extends BlockSpec.WorldTags {
    int x();

    int y();

    int z();

    Placement placement();

    /** Offsets are relative to the charging block. Unloaded positions return null. */
    BlockRef block(int dx, int dy, int dz);
    /** False when none of these blocks can be within that distance. A quick guess that saves looking at every position. */
    default boolean mayHave(BlockSpec blocks, int distance) {
        return true;
    }

    /** Fluid id at the offset, or "minecraft:empty". */
    String fluid(int dx, int dy, int dz);

    boolean fluidSource(int dx, int dy, int dz);

    boolean fluidHasTag(String fluidId, String tag);

    String dimension();

    boolean dimensionHasTag(String tag);

    String biome();

    boolean biomeHasTag(String tag);

    double temperature();

    double downfall();

    boolean inStructure(String idOrTag);

    int seaLevel();

    int minY();

    int maxY();

    int spawnX();

    int spawnY();

    int spawnZ();

    long dayTime();

    int moonPhase();

    boolean raining();

    boolean thundering();

    String difficulty();
    /** Null when the rule does not exist. */
    String gameRule(String name);
    /** Kinds: any, block, sky. The brightest value in or directly around the block. */
    int light(String kind);

    boolean seesSky();

    int redstone();

    /** Null counts every living entity. */
    int countEntities(IdSpec types, double radius);

    int countPlayers(double radius);

    boolean modLoaded(String modId);

    /** The player who placed the block, or null when there is none or they are offline. */
    PlayerView placer();

    interface PlayerView {
        boolean hasAdvancement(String id);

        int level();

        boolean holds(IdSpec items);

        boolean wears(IdSpec items);

        boolean hasEffect(String id);
        /** Empty when the player has no team. */
        String team();
        /** Null when there is no such score. */
        Integer score(String objective);

        String gameMode();
    }
}
