package nl.rickscreations.attunement.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * How often a rule finished and when, and which blocks are on their way, for max_uses and cooldown. Counts for the whole
 * server. A block that is charging keeps its use when its chunk unloads.
 */
public final class UseCounts extends SavedData {
    private final Map<String, Integer> uses = new HashMap<>();
    private final Map<String, Long> last = new HashMap<>();
    /** Every block on its way, with what it counts for. */
    private final Map<Place, String> held = new HashMap<>();
    /** The same, added up. */
    private final Map<String, Integer> running = new HashMap<>();

    private record Place(String dimension, long pos) {}

    public static UseCounts get(MinecraftServer s) {
        return s.overworld()
                .getDataStorage()
                .computeIfAbsent(new Factory<>(UseCounts::new, UseCounts::load), "attunement_uses");
    }

    private static UseCounts load(CompoundTag tag, HolderLookup.Provider p) {
        UseCounts u = new UseCounts();
        CompoundTag n = tag.getCompound("uses"), t = tag.getCompound("last");
        for (String k : n.getAllKeys()) u.uses.put(k, n.getInt(k));
        for (String k : t.getAllKeys()) u.last.put(k, t.getLong(k));
        for (Tag e : tag.getList("held", Tag.TAG_COMPOUND))
            if (e instanceof CompoundTag c) u.hold(c.getString("d"), c.getLong("p"), c.getString("k"));
        return u;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
        CompoundTag n = new CompoundTag(), t = new CompoundTag();
        uses.forEach(n::putInt);
        last.forEach(t::putLong);
        tag.put("uses", n);
        tag.put("last", t);
        ListTag h = new ListTag();
        held.forEach((place, key) -> {
            CompoundTag c = new CompoundTag();
            c.putString("d", place.dimension);
            c.putLong("p", place.pos);
            c.putString("k", key);
            h.add(c);
        });
        tag.put("held", h);
        return tag;
    }

    public int uses(String key) {
        return uses.getOrDefault(key, 0);
    }

    public long last(String key) {
        return last.getOrDefault(key, Long.MIN_VALUE / 2);
    }

    public void use(String key, long now) {
        uses.merge(key, 1, Integer::sum);
        last.put(key, now);
        setDirty();
    }

    /** Blocks that have started and are not done, wherever they are. */
    public int running(String key) {
        return running.getOrDefault(key, 0);
    }

    void hold(String dimension, long pos, String key) {
        String before = held.put(new Place(dimension, pos), key);
        if (key.equals(before)) return;
        if (before != null) less(before);
        running.merge(key, 1, Integer::sum);
        setDirty();
    }

    void release(String dimension, long pos) {
        if (held.isEmpty()) return;
        String before = held.remove(new Place(dimension, pos));
        if (before == null) return;
        less(before);
        setDirty();
    }

    private void less(String key) {
        running.computeIfPresent(key, (k, n) -> n > 1 ? n - 1 : null);
    }

    /** After a crash the chunk and this list may not agree. The chunk is right. */
    void check(String dimension, ChunkPos chunk, LongPredicate stillThere) {
        if (held.isEmpty()) return;
        for (Place p : List.copyOf(held.keySet()))
            if (p.dimension.equals(dimension)
                    && chunk.equals(new ChunkPos(BlockPos.of(p.pos)))
                    && !stillThere.test(p.pos)) release(dimension, p.pos);
    }

    /** Forgets one rule, also what each player did. */
    public void clear(String rule) {
        uses.keySet().removeIf(k -> k.equals(rule) || k.startsWith(rule + "|"));
        last.keySet().removeIf(k -> k.equals(rule) || k.startsWith(rule + "|"));
        held.values().removeIf(k -> k.equals(rule) || k.startsWith(rule + "|"));
        running.keySet().removeIf(k -> k.equals(rule) || k.startsWith(rule + "|"));
        setDirty();
    }

    public void clear() {
        uses.clear();
        last.clear();
        held.clear();
        running.clear();
        setDirty();
    }
}
