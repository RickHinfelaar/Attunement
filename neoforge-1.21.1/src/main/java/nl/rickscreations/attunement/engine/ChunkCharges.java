package nl.rickscreations.attunement.engine;

import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.charge.Charge;

/** Every tracked block in one chunk. */
public final class ChunkCharges {
    static final int VERSION = 1;

    public final Long2ObjectOpenHashMap<Charge> map = new Long2ObjectOpenHashMap<>();
    /** Game time this chunk last ran. A gap means it was unloaded. */
    long lastTick;
    /** Nothing in this chunk needs a step before this time. */
    transient long nextDue;
    /** Running charges, counted at most once per tick. */
    transient Tally tally;

    transient LevelChunk chunk;

    public static final class Serializer implements IAttachmentSerializer<CompoundTag, ChunkCharges> {
        /** Never throws: a chunk must always load. Unusable entries are dropped with one log line per chunk. */
        @Override
        public ChunkCharges read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            ChunkCharges c = new ChunkCharges();
            int bad = 0;
            String reason = null;
            try {
                if (tag.getInt("v") > VERSION) {
                    bad = 1;
                    reason = "saved by a newer version of the mod";
                } else {
                    c.lastTick = tag.getLong("time");
                    ListTag list = tag.getList("charges", Tag.TAG_COMPOUND);
                    for (int i = 0; i < list.size(); i++)
                        try {
                            CompoundTag e = list.getCompound(i);
                            if (!e.contains("p", Tag.TAG_LONG)) throw new IllegalArgumentException("no position");
                            long p = e.getLong("p");
                            if (holder instanceof ChunkAccess chunk
                                    && !chunk.getPos().equals(new ChunkPos(BlockPos.of(p))))
                                throw new IllegalArgumentException("a position outside the chunk");
                            c.map.put(p, Charge.load(JsonParser.parseString(e.getString("d")), c.lastTick));
                        } catch (RuntimeException x) {
                            bad++;
                            reason = x.getMessage();
                        }
                }
            } catch (RuntimeException x) {
                bad++;
                reason = String.valueOf(x);
            }
            if (bad > 0)
                Attunement.LOG.warn(
                        "Dropped {} unusable charging block(s) while loading {}: {}. The blocks themselves are untouched.",
                        bad,
                        holder instanceof ChunkAccess a ? "chunk " + a.getPos() : "a chunk",
                        reason);
            return c;
        }

        @Override
        public CompoundTag write(ChunkCharges c, HolderLookup.Provider provider) {
            if (c.map.isEmpty()) return null;
            CompoundTag tag = new CompoundTag();
            tag.putInt("v", VERSION);
            tag.putLong("time", c.lastTick);
            ListTag list = new ListTag();
            c.map.forEach((p, x) -> {
                CompoundTag e = new CompoundTag();
                e.putLong("p", p);
                e.putString("d", x.save(c.lastTick).toString());
                list.add(e);
            });
            tag.put("charges", list);
            return tag;
        }
    }

    static BlockPos pos(long l) {
        return BlockPos.of(l);
    }
}
