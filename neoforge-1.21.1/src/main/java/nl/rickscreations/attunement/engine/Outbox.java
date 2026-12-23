package nl.rickscreations.attunement.engine;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.net.Net;

/** Collects what changed during a tick, so clients get one packet per chunk and not one per block. */
final class Outbox {
    private static final class ChunkNews {
        final LongOpenHashSet finished = new LongOpenHashSet(),
                stopped = new LongOpenHashSet(),
                changed = new LongOpenHashSet();
    }

    private final LevelCharges charges;
    private final Long2ObjectOpenHashMap<ChunkNews> chunks = new Long2ObjectOpenHashMap<>();

    Outbox(LevelCharges charges) {
        this.charges = charges;
    }

    void changed(BlockPos pos) {
        news(pos).changed.add(pos.asLong());
    }

    void finished(BlockPos pos) {
        news(pos).finished.add(pos.asLong());
    }

    void stopped(BlockPos pos) {
        news(pos).stopped.add(pos.asLong());
    }

    private ChunkNews news(BlockPos pos) {
        return chunks.computeIfAbsent(ChunkPos.asLong(pos), k -> new ChunkNews());
    }

    void flush() {
        if (chunks.isEmpty()) return;
        chunks.forEach((key, news) -> {
            LevelChunk chunk = charges.level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk != null) send(chunk, news);
        });
        chunks.clear();
    }

    /** The order matters: a chain finishes and starts again in the same tick. */
    private void send(LevelChunk chunk, ChunkNews news) {
        List<Net.ChargeData> now = new ArrayList<>();
        for (long key : news.changed) {
            BlockPos pos = BlockPos.of(key);
            Charge c = charges.get(pos);
            if (c == null) continue;
            Net.ChargeData data = charges.data(pos, c);
            if (data != null) now.add(data);
            else news.stopped.add(key);
        }
        sendRemoved(chunk, news.finished, true);
        sendRemoved(chunk, news.stopped, false);
        Net.inParts(now, part -> Net.toTracking(chunk, new Net.Charges(part)));
    }

    private static void sendRemoved(LevelChunk chunk, LongOpenHashSet keys, boolean finished) {
        List<BlockPos> list = keys.longStream().mapToObj(BlockPos::of).toList();
        Net.inParts(list, part -> Net.toTracking(chunk, new Net.Removed(part, finished)));
    }
}
