package nl.rickscreations.attunement.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/** Charging blocks live on their chunk, so they save, load and unload with it. */
public final class ChunkData {
    private static final String KEY = "attunement:charges";
    private static final ChunkCharges.Serializer SERIALIZER = new ChunkCharges.Serializer();

    /** Every full chunk is one of these, by a mixin. */
    public interface Holder {
        /** Null when nothing was ever tracked in it. */
        ChunkCharges attunement$charges();

        void attunement$charges(ChunkCharges c);
    }

    private ChunkData() {}

    /** Makes an empty one when there is none. */
    public static ChunkCharges of(ChunkAccess chunk) {
        Holder h = (Holder) (LevelChunk) chunk;
        if (h.attunement$charges() == null) h.attunement$charges(new ChunkCharges());
        return h.attunement$charges();
    }

    /** Null when there is none. */
    static ChunkCharges existing(ChunkAccess chunk) {
        return ((Holder) (LevelChunk) chunk).attunement$charges();
    }

    /** Puts them in what the game is about to write to disk. */
    public static void save(LevelChunk chunk, CompoundTag tag) {
        ChunkCharges c = existing(chunk);
        CompoundTag data = c == null ? null : SERIALIZER.write(c, null);
        if (data != null) tag.put(KEY, data);
    }

    /** Right after the game made the chunk, before anything can ask for it. */
    public static void load(LevelChunk chunk, CompoundTag tag) {
        if (tag.contains(KEY, CompoundTag.TAG_COMPOUND))
            ((Holder) chunk).attunement$charges(SERIALIZER.read(chunk, tag.getCompound(KEY), null));
    }
}
