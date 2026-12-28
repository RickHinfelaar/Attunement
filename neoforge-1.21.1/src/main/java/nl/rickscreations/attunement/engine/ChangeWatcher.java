package nl.rickscreations.attunement.engine;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.States;

/** Finds blocks that machines, commands or nature put in the world. Looks at each changed position once, at the end of the tick. */
final class ChangeWatcher {
    private static final byte UNKNOWN = -1, PLACED = 1, NATURAL = 2;

    private final LevelCharges charges;
    private LongOpenHashSet touched = new LongOpenHashSet(), placed = new LongOpenHashSet();
    private final LongOpenHashSet ignored = new LongOpenHashSet();

    /** Announced while the spot was still empty: building tools ask first and place after that. Only counts within one server tick. */
    private final Long2ObjectOpenHashMap<Placement> announced = new Long2ObjectOpenHashMap<>();

    private int announcedAt;

    /** The block that came after such an announcement. It starts at the end of the tick, when it is still there. */
    private Long2ObjectOpenHashMap<Arrived> arrived = new Long2ObjectOpenHashMap<>();

    private record Arrived(Placement by, Block block) {}

    /** What the rules want with a kind of block, so most changes cost one lookup. */
    private final Reference2ByteOpenHashMap<Block> wanted = new Reference2ByteOpenHashMap<>();

    private int wantedBy = -1;
    private boolean asPlayers;

    ChangeWatcher(LevelCharges charges) {
        this.charges = charges;
        wanted.defaultReturnValue(UNKNOWN);
    }

    /** @param other false when only the state of the same block changed, such as a furnace that lights up */
    void changed(BlockPos pos, BlockState now, boolean other) {
        if (other || !announced.isEmpty()) arrive(pos.asLong(), now, other);
        RuleBook book = RuleStore.book();
        boolean players = CommonConfig.MACHINES_ARE_PLAYERS.get();
        if (!book.anyNatural && !book.anyMachine && !players) return;
        if (other && (wants(now, players) & PLACED) != 0) placed.add(pos.asLong());
        // This block or one next to it may be a natural one.
        if (book.anyNatural) touched.add(pos.asLong());
    }

    /** @param other false for one more layer of snow and the like. That can be what was announced, too. */
    private void arrive(long pos, BlockState now, boolean other) {
        // Something else took its place. That was not the player.
        if (other && !arrived.isEmpty() && arrived.remove(pos) != null) ignored.remove(pos);
        if (announced.isEmpty()) return;
        forgetOldAnnouncements();
        Placement by = announced.remove(pos);
        if (by != null && !now.isAir()) arrived.put(pos, new Arrived(by, now.getBlock()));
    }

    /** By the clock of the server, which also runs while the game is frozen. */
    private void forgetOldAnnouncements() {
        int tick = charges.level.getServer().getTickCount();
        if (tick != announcedAt) announced.clear();
        announcedAt = tick;
    }

    private byte wants(BlockState state, boolean players) {
        if (wantedBy != RuleStore.version() || players != asPlayers) {
            wantedBy = RuleStore.version();
            asPlayers = players;
            wanted.clear();
        }
        byte known = wanted.getByte(state.getBlock());
        if (known != UNKNOWN) return known;
        byte w = 0;
        for (Rule r : RuleStore.book().forBlock(States.ref(state).id(), States::blockHasTag)) {
            if (players || r.accepts(Placement.Source.MACHINE)) w |= PLACED;
            if (r.accepts(Placement.Source.NATURAL)) w |= NATURAL;
        }
        wanted.put(state.getBlock(), w);
        return w;
    }

    /** This one was placed by a player or fake player and is already known. */
    void ignore(BlockPos pos) {
        ignored.add(pos.asLong());
        announced.remove(pos.asLong());
        arrived.remove(pos.asLong());
    }

    /** A player or fake player is about to place something here, later in this tick. */
    void announce(BlockPos pos, Placement by) {
        ignored.add(pos.asLong());
        forgetOldAnnouncements();
        announced.put(pos.asLong(), by);
    }

    void look() {
        announced.clear();
        if (!arrived.isEmpty()) {
            Long2ObjectOpenHashMap<Arrived> now = arrived;
            arrived = new Long2ObjectOpenHashMap<>();
            now.forEach((p, a) -> {
                BlockPos pos = BlockPos.of(p);
                if (charges.level.isLoaded(pos)
                        && charges.level.getBlockState(pos).is(a.block())
                        && charges.get(pos) == null) charges.track(pos, a.by());
            });
        }
        if (!placed.isEmpty() || !touched.isEmpty()) {
            LongOpenHashSet isNew = placed, all = touched;
            // Starting one may change others. Those wait for the next tick.
            placed = new LongOpenHashSet();
            touched = new LongOpenHashSet();
            for (long p : isNew) {
                BlockPos pos = BlockPos.of(p);
                if (!ignored.contains(p) && charges.level.isLoaded(pos) && charges.get(pos) == null)
                    charges.track(pos, placedByMachine());
            }
            for (long p : all) {
                BlockPos pos = BlockPos.of(p);
                if (!isNew.contains(p)) wakeNatural(pos, null, null);
                for (Direction side : Direction.values()) wakeNatural(pos.relative(side), side, pos);
            }
        }
        ignored.clear();
    }

    private static Placement placedByMachine() {
        Placement.Source source =
                CommonConfig.MACHINES_ARE_PLAYERS.get() ? Placement.Source.PLAYER : Placement.Source.MACHINE;
        return new Placement(source, null, null, null, false);
    }

    /** A natural block starts when it or something next to it changes. */
    private void wakeNatural(BlockPos pos, Direction side, BlockPos cause) {
        ServerLevel level = charges.level;
        if (!level.isLoaded(pos)
                || (wants(level.getBlockState(pos), CommonConfig.MACHINES_ARE_PLAYERS.get()) & NATURAL) == 0
                || charges.get(pos) != null) return;
        charges.track(
                pos,
                new Placement(
                        Placement.Source.NATURAL,
                        side == null ? null : Dir.byId(side.getName()),
                        cause == null ? null : States.ref(level.getBlockState(cause)),
                        null,
                        false));
    }
}
