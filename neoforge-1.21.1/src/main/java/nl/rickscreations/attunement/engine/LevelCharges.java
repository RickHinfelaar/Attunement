package nl.rickscreations.attunement.engine;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.ChargeMachine;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.LightMap;
import nl.rickscreations.attunement.world.States;

/** All tracked blocks of one dimension. Server thread only. */
public final class LevelCharges {
    private static final Map<ServerLevel, LevelCharges> LEVELS = new IdentityHashMap<>();
    private static final Direction[] SIDES = Direction.values();
    /** Ticks between two times a chunk is written to disk only because time went on. */
    private static final int SAVE_TIME = 1200;

    /** Set by /attunement speed. Not saved. */
    public static double testSpeed = 1;

    public final ServerLevel level;
    final Long2ObjectOpenHashMap<ChunkCharges> chunks = new Long2ObjectOpenHashMap<>();
    private final ChangeWatcher watcher = new ChangeWatcher(this);
    /** Charges whose block was removed this tick, kept until its drops are known. */
    private final Long2ObjectOpenHashMap<Charge> removed = new Long2ObjectOpenHashMap<>();

    private boolean quiet;
    private final Outbox outbox = new Outbox(this);
    /** Below zero until the first tick. */
    private double speed = -1;

    private int turn, sounds;
    private Tally tally;
    private UseCounts uses;
    private final String dimension;
    /** Time spent in the last tick, for /attunement stats. */
    public long lastNanos;

    public int lastSteps;

    private LevelCharges(ServerLevel level) {
        this.level = level;
        this.dimension = level.dimension().location().toString();
    }

    public static LevelCharges of(ServerLevel l) {
        return LEVELS.computeIfAbsent(l, LevelCharges::new);
    }

    public static void forget(ServerLevel l) {
        LEVELS.remove(l);
        LightMap.clear(l);
    }

    public static void forgetAll() {
        LEVELS.clear();
        testSpeed = 1;
    }

    public int size() {
        int n = 0;
        for (ChunkCharges c : chunks.values()) n += c.map.size();
        return n;
    }

    ChunkCharges chunkOf(BlockPos p) {
        return chunks.get(ChunkPos.asLong(p));
    }

    public Charge get(BlockPos p) {
        ChunkCharges c = chunkOf(p);
        return c == null ? null : c.map.get(p.asLong());
    }

    public BlockHost host(BlockPos p, Charge c) {
        return new BlockHost(this, p.immutable(), c == null ? Placement.UNKNOWN : c.placement, c);
    }

    /** Runs a change the engine makes itself, so it is not mistaken for someone else's. */
    public boolean quietly(BooleanSupplier r) {
        boolean q = quiet;
        quiet = true;
        try {
            return r.getAsBoolean();
        } finally {
            quiet = q;
        }
    }

    // ---- uses ----

    UseCounts uses() {
        if (uses == null) uses = UseCounts.get(level.getServer());
        return uses;
    }

    /** A block that is on its way with a limited rule holds one use, until it is done or stops. */
    private void hold(BlockPos pos, Charge c) {
        Rule r = c == null || !c.started || c.phase != Charge.Phase.CHARGING
                ? null
                : RuleStore.book().get(c.rule);
        if (r != null && r.limits.countsUses()) uses().hold(dimension, pos.asLong(), BlockHost.useKey(r, c.placement));
        else uses().release(dimension, pos.asLong());
    }

    // ---- chunks ----

    public void load(LevelChunk chunk) {
        ChunkCharges c = chunk.getExistingData(Attunement.CHARGES).orElse(null);
        uses().check(dimension, chunk.getPos(), p -> c != null && c.map.containsKey(p));
        if (c == null || c.map.isEmpty()) return;
        c.chunk = chunk;
        chunks.put(chunk.getPos().toLong(), c);
        c.map.forEach((p, x) -> {
            hold(BlockPos.of(p), x);
            if (x.started) LightMap.load(level, BlockPos.of(p));
        });
    }

    public void unload(LevelChunk chunk) {
        ChunkCharges c = chunks.remove(chunk.getPos().toLong());
        if (c == null) return;
        chunk.setUnsaved(true);
        for (long p : c.map.keySet()) LightMap.unload(level, BlockPos.of(p));
    }

    /** The server is about to write everything to disk. */
    public void beforeStop() {
        for (ChunkCharges c : chunks.values()) c.chunk.setUnsaved(true);
    }

    void unsaved(BlockPos pos) {
        ChunkCharges c = chunkOf(pos);
        if (c != null) c.chunk.setUnsaved(true);
    }

    // ---- tracking ----

    /** Starts tracking a block when at least one rule could ever apply. */
    public boolean track(BlockPos pos, Placement placement) {
        return track(pos, placement, null, -1);
    }

    boolean track(BlockPos pos, Placement placement, String forced, int generations) {
        if (!CommonConfig.dimensionAllowed(level.dimension().location().toString()) || !level.isLoaded(pos))
            return false;
        BlockRef block = States.ref(level.getBlockState(pos));
        if (RuleStore.book().forBlock(block.id(), States::blockHasTag).isEmpty()) return false;
        BlockHost h = new BlockHost(this, pos.immutable(), placement, null);
        if (!RuleStore.book().select(block, h, forced, h::ruleFailed).possible()) return false;
        long now = level.getGameTime();
        Charge c = new Charge(placement, block.id(), now);
        c.forced = forced;
        c.generations = generations;
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkCharges cc = chunk.getData(Attunement.CHARGES);
        if (cc.map.isEmpty()) cc.lastTick = now;
        cc.chunk = chunk;
        cc.map.put(pos.asLong(), c);
        cc.nextDue = 0;
        chunks.put(chunk.getPos().toLong(), cc);
        chunk.setUnsaved(true);
        return true;
    }

    public void placedBy(BlockPos pos, Placement p) {
        watcher.ignore(pos);
        drop(pos, false);
        track(pos, p);
    }

    /** Someone is about to place a block here in this tick. What stands there now can still be replaced. */
    public void announcedBy(BlockPos pos, Placement p) {
        watcher.announce(pos, p);
    }

    /** Stops tracking without touching the block. */
    public void forget(BlockPos pos) {
        drop(pos, false);
    }

    private void drop(BlockPos pos, boolean keepForDrops) {
        ChunkCharges cc = chunkOf(pos);
        Charge c = cc == null ? null : cc.map.remove(pos.asLong());
        if (c == null) return;
        c.progress = c.progressAt(level.getGameTime(), speed());
        if (keepForDrops) removed.put(pos.asLong(), c);
        end(cc, pos);
    }

    private void end(ChunkCharges cc, BlockPos pos) {
        LightMap.set(level, pos, 0);
        hold(pos, null);
        cc.chunk.setUnsaved(true);
        if (cc.map.isEmpty()) chunks.remove(cc.chunk.getPos().toLong());
        outbox.stopped(pos);
    }

    /** The charge that sat on a block broken this tick. */
    public Charge removedAt(BlockPos p) {
        return removed.get(p.asLong());
    }

    /** Called for every block change in a loaded chunk, whoever made it. Must stay cheap. */
    public void blockChanged(LevelChunk chunk, BlockPos pos, BlockState old, BlockState now) {
        // A booster or a needed neighbour may have come or gone.
        if (!chunks.isEmpty()) wakeAround(pos);
        if (quiet) return;
        ChunkCharges cc = chunks.isEmpty() ? null : chunks.get(chunk.getPos().toLong());
        Charge c = cc == null ? null : cc.map.get(pos.asLong());
        if (c != null && !States.ref(now).id().equals(c.block)) {
            drop(pos.immutable(), true);
            Attunement.debug("{} stopped at {}: the block is gone", c.rule, pos.toShortString());
        }
        watcher.changed(pos, now, !now.is(old.getBlock()));
    }

    // ---- ticking ----

    public void tick() {
        long begin = System.nanoTime();
        watcher.look();
        removed.clear();
        lastSteps = 0;
        sounds = 0;
        tally = null;
        double wanted = CommonConfig.SPEED.get() * testSpeed;
        if (speed >= 0 && wanted != speed) changeSpeed(wanted);
        else {
            speed = wanted;
            if (!chunks.isEmpty()) stepChunks(level.getGameTime(), begin + (long) (CommonConfig.MAX_MS.get() * 1e6));
        }
        lastNanos = System.nanoTime() - begin;
    }

    /** Starts where the last tick ran out of time, so every chunk gets its turn. */
    private void stepChunks(long now, long deadline) {
        ChunkCharges[] list = chunks.values().toArray(new ChunkCharges[0]);
        int first = list.length == 0 ? 0 : turn % list.length;
        boolean outOfTime = false;
        for (int i = 0; i < list.length; i++) {
            int index = (first + i) % list.length;
            ChunkCharges cc = list[index];
            if (!keepTime(cc, now) || outOfTime || cc.nextDue > now) continue;
            if (stepDue(cc, now, deadline)) continue;
            outOfTime = true;
            turn = index;
        }
    }

    /** Returns false when this chunk is not running. */
    private boolean keepTime(ChunkCharges cc, long now) {
        cc.tally = null;
        if (!level.shouldTickBlocksAt(cc.chunk.getPos().toLong())) return false;
        long gap = now - cc.lastTick - 1;
        if (gap > 0) {
            for (Charge c : cc.map.values()) skip(c, gap);
            cc.nextDue = 0;
        }
        cc.lastTick = now;
        // Only the time went on. Real changes, unloading and stopping mark it as well.
        if ((now + cc.chunk.getPos().hashCode()) % SAVE_TIME == 0) cc.chunk.setUnsaved(true);
        return true;
    }

    /** Returns false when time ran out. Blocks that are left keep their place and lose no progress. */
    private boolean stepDue(ChunkCharges cc, long now, long deadline) {
        LongArrayList due = new LongArrayList();
        cc.nextDue = Long.MAX_VALUE;
        for (var e : cc.map.long2ObjectEntrySet()) {
            if (e.getValue().next <= now) due.add(e.getLongKey());
            else cc.nextDue = Math.min(cc.nextDue, e.getValue().next);
        }
        int budget = CommonConfig.STEPS_PER_TICK.getAsInt();
        for (int i = 0; i < due.size(); i++) {
            if (lastSteps >= budget || (lastSteps & 7) == 7 && System.nanoTime() > deadline) {
                cc.nextDue = 0;
                return false;
            }
            step(cc, due.getLong(i), now);
            lastSteps++;
        }
        return true;
    }

    /** Progress between two steps is worked out with the speed of that time, so every block is brought up to date first. */
    private void changeSpeed(double wanted) {
        long now = level.getGameTime();
        for (ChunkCharges cc : new ArrayList<>(chunks.values())) {
            if (!keepTime(cc, now)) continue;
            for (long key : cc.map.keySet().toLongArray()) step(cc, key, now);
            for (Charge c : cc.map.values()) c.next = now + 1;
            cc.nextDue = 0;
        }
        speed = wanted;
        resendAll();
    }

    /** Speed setting that running charges use. */
    public double speed() {
        return speed < 0 ? CommonConfig.SPEED.get() * testSpeed : speed;
    }

    /** Makes the engine look at a block this tick. */
    public void wake(BlockPos pos) {
        wake(pos.getX(), pos.getY(), pos.getZ());
    }

    private void wakeAround(BlockPos pos) {
        for (Direction d : SIDES) wake(pos.getX() + d.getStepX(), pos.getY() + d.getStepY(), pos.getZ() + d.getStepZ());
    }

    private void wake(int x, int y, int z) {
        ChunkCharges cc = chunks.get(ChunkPos.asLong(x >> 4, z >> 4));
        Charge c = cc == null ? null : cc.map.get(BlockPos.asLong(x, y, z));
        if (c == null) return;
        c.next = Math.min(c.next, level.getGameTime());
        c.lookAgain = 0;
        cc.nextDue = 0;
    }

    boolean maySound() {
        return sounds++ < CommonConfig.SOUNDS_PER_TICK.getAsInt();
    }

    Tally tally(ChunkCharges cc) {
        if (cc.tally == null) {
            cc.tally = new Tally();
            cc.tally.addAll(cc);
        }
        return cc.tally;
    }

    Tally tally() {
        if (tally == null) {
            tally = new Tally();
            chunks.values().forEach(tally::addAll);
        }
        return tally;
    }

    /** Time while a chunk was not running does not count, unless the rule says "unloaded": "catch_up". */
    private static void skip(Charge c, long gap) {
        Rule r = RuleStore.book().get(c.rule);
        if (r != null && r.catchUp && c.started) {
            if (c.rate <= 0 && c.progress > 0 || c.phase != Charge.Phase.CHARGING) c.rate = 1;
            c.next = Math.min(c.next, c.last);
        } else {
            c.last += gap;
            c.next += gap;
        }
    }

    private void step(ChunkCharges cc, long key, long now) {
        Charge c = cc.map.get(key);
        if (c == null) return;
        BlockPos pos = BlockPos.of(key);
        BlockHost h = new BlockHost(this, pos, c.placement, c);
        int wait = ChargeMachine.step(c, h, now);
        // An action or a neighbour update may have replaced the charge.
        if (cc.map.get(key) != c) return;
        if (wait == ChargeMachine.REMOVE) {
            cc.map.remove(key);
            light(pos, c, true);
            end(cc, pos);
            return;
        }
        c.next = now + spread(cc, now, wait);
        cc.nextDue = Math.min(cc.nextDue, c.next);
        light(pos, c, false);
        hold(pos, c);
    }

    /** Chunks look around in different ticks, however many blocks were placed at once. Never later than asked. */
    private static int spread(ChunkCharges cc, long now, int wait) {
        int look = CommonConfig.CHECK_INTERVAL.getAsInt();
        if (wait != look && wait != 2 * look) return wait;
        return 1 + Math.floorMod(HashCommon.mix(cc.chunk.getPos().hashCode()) - now, wait);
    }

    /** The light the rule asks for, stronger as it gets further. */
    private void light(BlockPos pos, Charge c, boolean gone) {
        Rule r = gone || !c.started || c.phase != Charge.Phase.CHARGING
                ? null
                : RuleStore.book().get(c.rule);
        double p = r == null ? 0 : r.easing.apply(c.progress / c.total);
        LightMap.set(level, pos, r == null ? 0 : (int) Math.round(r.effectsAt(p).light() * p));
    }

    /** Moves a charge to a share of the way, 1 finishes it. Gives it the items it still needs. For the command. */
    public boolean progress(BlockPos pos, double share) {
        ChunkCharges cc = chunkOf(pos);
        Charge c = get(pos);
        if (c == null || c.rule == null) return false;
        long now = level.getGameTime();
        c.last = now;
        c.progress = c.total * share;
        c.started = true;
        Rule r = RuleStore.book().get(c.rule);
        if (r != null && c.phase == Charge.Phase.CHARGING)
            for (int i = 0; i < c.fed.length && i < r.feed.size(); i++)
                if (r.feed.get(i).required()) c.fed[i] = r.feed.get(i).count();
        step(cc, pos.asLong(), now);
        // The block may be done and gone from the list by now.
        if (get(pos) == c) sync(pos);
        return true;
    }

    /** Puts back the block that was placed and lets it begin again. For the command. */
    public boolean reset(BlockPos pos) {
        Charge c = get(pos);
        if (c == null) return false;
        if (c.original != null
                && !c.original.id().equals(c.block)
                && !host(pos, c).setBlock(c.original)) return false;
        placedBy(pos, c.placement);
        return true;
    }

    // ---- clients ----

    void sync(BlockPos pos) {
        unsaved(pos);
        outbox.changed(pos);
    }

    void syncFinished(BlockPos pos) {
        outbox.finished(pos);
    }

    /** Sends everything that changed since the last call. */
    public void flush() {
        outbox.flush();
    }

    /** Null when clients have nothing to show. */
    Net.ChargeData data(BlockPos pos, Charge c) {
        Rule r = RuleStore.book().get(c.rule);
        if (r == null || c.original == null || c.phase == Charge.Phase.HOLDING) return null;
        BlockState to = States.state(ChargeMachine.target(c, r, States.IDS));
        if (to == null) return null;
        boolean back = c.phase == Charge.Phase.REVERTING;
        Dir from = r.effects.origin(c.placement.contact());
        double speed = speed();
        return new Net.ChargeData(
                pos,
                r.id,
                Block.getId(to),
                (back ? from.opposite() : from).ordinal(),
                (float) c.progressAt(level.getGameTime(), speed),
                (float) c.total,
                (float) (c.rate * speed),
                back);
    }

    public void sendChunk(ServerPlayer player, LevelChunk chunk) {
        ChunkCharges cc = chunks.get(chunk.getPos().toLong());
        if (cc == null) return;
        List<Net.ChargeData> l = new ArrayList<>();
        cc.map.forEach((p, c) -> {
            Net.ChargeData d = data(BlockPos.of(p), c);
            if (d != null) l.add(d);
        });
        Net.inParts(l, part -> Net.to(player, new Net.Charges(part)));
    }

    /** The rules changed: look at everything again now and tell the clients. */
    public void rulesChanged() {
        long now = level.getGameTime();
        for (ChunkCharges cc : chunks.values()) {
            cc.nextDue = 0;
            for (Charge c : cc.map.values()) {
                c.next = now;
                c.lookAgain = 0;
            }
        }
        resendAll();
    }

    public void resendAll() {
        chunks.values()
                .forEach(cc -> cc.map.forEach((p, c) -> {
                    if (c.rule != null) sync(BlockPos.of(p));
                }));
    }
}
