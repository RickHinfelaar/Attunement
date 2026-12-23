package nl.rickscreations.attunement.client;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.effect.BoosterStream;
import nl.rickscreations.attunement.client.effect.ChargeParticles;
import nl.rickscreations.attunement.client.effect.ChargeSounds;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.world.Items;
import nl.rickscreations.attunement.world.LightMap;

/** The charging blocks this client knows about. Chunk building threads read it too. */
public final class ClientCharges {
    /** Ticks the finished look stays up, so there is no gap before the real block shows. */
    public static final int LINGER = 14;

    private static final int UNHIDE = 5;
    /** No honest server gets near this. */
    private static final int MAX_BLOCKS = 200_000;

    private static final Map<Long, ChargingBlock> MAP = new ConcurrentHashMap<>();

    private ClientCharges() {}

    public static Map<Long, ChargingBlock> all() {
        return MAP;
    }

    public static ChargingBlock get(BlockPos p) {
        return MAP.get(p.asLong());
    }

    public static void receive(Net.Charges p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        int bad = 0;
        for (Net.ChargeData d : p.list()) {
            if (!d.sane() || !level.hasChunkAt(d.pos())) {
                bad++;
                continue;
            }
            ChargingBlock was = MAP.get(d.pos().asLong());
            if (was == null && MAP.size() >= MAX_BLOCKS) {
                bad++;
                continue;
            }
            BlockState old = level.getBlockState(d.pos());
            // A chain restarts before the block change arrives: the previous result is what is there now.
            // The same goes for the next stage of one charge.
            if (was != null && old == was.old && (was.finished >= 0 || was.shown(level.getGameTime()) > 0.9f))
                old = was.to;
            ChargingBlock s = new ChargingBlock(d, old, level.getGameTime());
            s.hidden = shouldHide(s, level);
            MAP.put(d.pos().asLong(), s);
            if (s.hidden != (was != null && was.hidden)) redraw(level, d.pos());
        }
        if (bad > 0) Attunement.debug("Ignored {} charging blocks from the server that this client cannot show", bad);
    }

    public static void receive(Net.Removed p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) for (BlockPos pos : p.list()) removed(level, pos, p.finished());
    }

    private static void removed(ClientLevel level, BlockPos pos, boolean finished) {
        ChargingBlock s = MAP.get(pos.asLong());
        if (s == null) return;
        if (finished) {
            s.finished = level.getGameTime();
            ChargeParticles.burst(level, s);
            ChargeSounds.finish(level, s);
            return;
        }
        // The engine reports the end of tracking right after the finish. Keep the ending.
        if (s.finished < 0) drop(level, s);
    }

    private static void drop(ClientLevel level, ChargingBlock s) {
        MAP.remove(s.pos.asLong(), s);
        LightMap.set(level, s.pos, 0);
        if (s.hidden) {
            s.hidden = false;
            redraw(level, s.pos);
        }
    }

    public static void tick(ClientLevel level) {
        long now = level.getGameTime();
        ChargeSounds.newTick();
        ChargeParticles.newTick();
        for (Iterator<ChargingBlock> i = MAP.values().iterator(); i.hasNext(); ) {
            ChargingBlock s = i.next();
            if (!level.hasChunkAt(s.pos)) {
                i.remove();
                LightMap.set(level, s.pos, 0);
                continue;
            }
            if (s.finished < 0) {
                Effects e = s.effects(now);
                LightMap.set(level, s.pos, s.reverting ? 0 : (int) Math.round(e.light() * s.eased(now)));
                if (e.showProgress()) {
                    ChargeParticles.tick(level, s, e, now);
                    ChargeSounds.tick(level, s, e, now);
                    BoosterStream.tick(level, s, now);
                }
                continue;
            }
            LightMap.set(level, s.pos, 0);
            if (s.hidden && now - s.finished >= UNHIDE) {
                s.hidden = false;
                redraw(level, s.pos);
            }
            if (now - s.finished >= LINGER) i.remove();
        }
    }

    public static void clear() {
        MAP.clear();
    }

    /** Plants, slabs, glass and the like cannot be covered by a layer on top, so both halves are drawn by us. */
    private static boolean shouldHide(ChargingBlock s, ClientLevel level) {
        if (ClientConfig.quality() == ClientConfig.Quality.OFF
                || !s.effects(level.getGameTime()).showProgress()
                || s.effects(level.getGameTime()).style().equals("none")) return false;
        return s.old.getRenderShape() == RenderShape.MODEL && !s.old.isSolidRender(level, s.pos);
    }

    /** Settings changed, so which blocks we draw ourselves may have changed too. */
    public static void refresh() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (ChargingBlock s : MAP.values()) {
            s.mesh = null;
            boolean hide = s.finished < 0 && shouldHide(s, level);
            if (hide == s.hidden) continue;
            s.hidden = hide;
            redraw(level, s.pos);
        }
    }

    private static void redraw(ClientLevel level, BlockPos p) {
        level.setSectionDirtyWithNeighbors(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4);
    }

    /** Called from chunk building threads. */
    public static boolean isHidden(long pos) {
        if (MAP.isEmpty()) return false;
        ChargingBlock s = MAP.get(pos);
        return s != null && s.hidden;
    }

    /** For tooltips. Null when this block is not changing. */
    public record Status(BlockState to, float progress, int ticksLeft, boolean paused, boolean reverting) {}

    public static Status status(BlockPos p) {
        ChargingBlock s = MAP.get(p.asLong());
        ClientLevel level = Minecraft.getInstance().level;
        if (s == null || level == null || s.finished >= 0) return null;
        float raw = s.raw(level.getGameTime());
        return new Status(
                s.to, raw, s.rate > 0 ? Math.round((1 - raw) * s.total / s.rate) : -1, s.rate <= 0, s.reverting);
    }

    /** A guess, so the hand swings at once. The server decides. */
    public static boolean canFeed(BlockPos p, ItemStack held) {
        ChargingBlock s = MAP.get(p.asLong());
        return s != null
                && s.finished < 0
                && !s.reverting
                && s.rule != null
                && s.rule.feed.stream().anyMatch(f -> f.hand() && Items.matches(held, f.item()));
    }
}
