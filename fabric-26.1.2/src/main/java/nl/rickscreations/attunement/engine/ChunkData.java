package nl.rickscreations.attunement.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Charging blocks live on their chunk, so they save, load and unload with it. */
public final class ChunkData {
    public static final String KEY = "attunement:charges";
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

    /** What the game should write to disk with this chunk, or null. */
    public static CompoundTag save(LevelChunk chunk, ServerLevel level) {
        ChunkCharges c = existing(chunk);
        if (c == null) return null;
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        return SERIALIZER.write(c, out) ? out.buildResult() : null;
    }

    /** Right after the game made the chunk, before anything can ask for it. */
    public static void load(LevelChunk chunk, CompoundTag data, ServerLevel level) {
        ((Holder) chunk)
                .attunement$charges(SERIALIZER.read(
                        chunk, TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data)));
    }
}
