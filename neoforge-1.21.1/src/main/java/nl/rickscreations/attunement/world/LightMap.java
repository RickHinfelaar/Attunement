package nl.rickscreations.attunement.world;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

/** Extra light of charging blocks. Read by the light engine, which runs on its own thread. */
public final class LightMap {
    private static final Map<BlockGetter, Map<Long, Integer>> LEVELS = Collections.synchronizedMap(new WeakHashMap<>());

    private static final int UNKNOWN = -1;

    private LightMap() {}

    public static void set(Level level, BlockPos pos, int light) {
        Map<Long, Integer> m = LEVELS.get(level);
        if (m == null) {
            if (light <= 0) return;
            LEVELS.put(level, m = new ConcurrentHashMap<>());
        }
        Integer old = light > 0 ? m.put(pos.asLong(), light) : m.remove(pos.asLong());
        if ((old == null ? 0 : old) != Math.max(0, light))
            level.getChunkSource().getLightEngine().checkBlock(pos);
    }

    /**
     * For a chunk that is going away. Asking the light engine to look again would take all daylight out of the chunk,
     * because by then it cannot find the chunk any more.
     */
    public static void unload(Level level, BlockPos pos) {
        Map<Long, Integer> m = LEVELS.get(level);
        if (m != null) m.remove(pos.asLong());
    }

    /** For a chunk that was saved with this light in it, so that the next {@link #set} always looks again. */
    public static void load(Level level, BlockPos pos) {
        LEVELS.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(pos.asLong(), UNKNOWN);
    }

    public static int get(BlockGetter level, long pos) {
        if (LEVELS.isEmpty()) return 0;
        Map<Long, Integer> m = LEVELS.get(level);
        return m == null ? 0 : m.getOrDefault(pos, 0);
    }

    public static void clear(Level level) {
        LEVELS.remove(level);
    }
}
