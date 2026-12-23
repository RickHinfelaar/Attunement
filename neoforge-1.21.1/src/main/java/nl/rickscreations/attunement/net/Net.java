package nl.rickscreations.attunement.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.netty.buffer.ByteBufUtil;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.ClientCharges;
import nl.rickscreations.attunement.client.ClientRules;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.rules.RuleStore;

/** Server to client only. The client never asks for anything, so there is nothing for it to abuse. */
public final class Net {
    public static final int MAX_CHARGES = 2048, MAX_RULES = 4096, MAX_JSON = 60_000, BATCH = 400_000;
    private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z};
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private Net() {}

    /** @param from {@link Dir} ordinal; @param rate progress per tick */
    public record ChargeData(
            BlockPos pos,
            String rule,
            int state,
            int from,
            float progress,
            float total,
            float rate,
            boolean reverting) {
        /** False for values no honest server sends. Such entries are ignored. */
        public boolean sane() {
            return from >= 0
                    && from < 6
                    && total >= 1
                    && progress >= 0
                    && progress <= total * 1.01f
                    && Float.isFinite(total)
                    && Float.isFinite(rate)
                    && net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY.byId(state) != null;
        }

        /** Everything but the place. Blocks that were placed together often share it. */
        private ChargeData kind() {
            return new ChargeData(BlockPos.ZERO, rule, state, from, progress, total, rate, reverting);
        }

        private ChargeData at(BlockPos p) {
            return new ChargeData(p, rule, state, from, progress, total, rate, reverting);
        }
    }

    /** First the kinds, then a place and the number of its kind for every block. */
    private static void write(FriendlyByteBuf b, List<ChargeData> list) {
        Map<String, Integer> rules = new LinkedHashMap<>();
        Map<ChargeData, Integer> kinds = new LinkedHashMap<>();
        for (ChargeData d : list) {
            rules.putIfAbsent(d.rule, rules.size());
            kinds.putIfAbsent(d.kind(), kinds.size());
        }
        b.writeVarInt(rules.size());
        rules.keySet().forEach(r -> b.writeUtf(r, 256));
        b.writeVarInt(kinds.size());
        for (ChargeData d : kinds.keySet()) {
            b.writeVarInt(rules.get(d.rule));
            b.writeVarInt(d.state);
            b.writeByte(d.from | (d.reverting ? 8 : 0));
            b.writeFloat(d.progress);
            b.writeFloat(d.total);
            b.writeFloat(d.rate);
        }
        BlockPos last = BlockPos.ZERO;
        b.writeVarInt(list.size());
        for (ChargeData d : list) {
            b.writeVarInt(kinds.get(d.kind()));
            last = writeStep(b, last, d.pos);
        }
    }

    private static List<ChargeData> readCharges(FriendlyByteBuf b) {
        List<String> rules = new ArrayList<>();
        for (int i = count(b, MAX_CHARGES); i > 0; i--) rules.add(b.readUtf(256));
        List<ChargeData> kinds = new ArrayList<>(), out = new ArrayList<>();
        for (int i = count(b, MAX_CHARGES); i > 0; i--) {
            String rule = pick(rules, b.readVarInt());
            int state = b.readVarInt(), side = b.readByte();
            kinds.add(new ChargeData(
                    BlockPos.ZERO,
                    rule,
                    state,
                    side & 7,
                    b.readFloat(),
                    b.readFloat(),
                    b.readFloat(),
                    (side & 8) != 0));
        }
        BlockPos last = BlockPos.ZERO;
        for (int i = count(b, MAX_CHARGES); i > 0; i--) {
            ChargeData kind = pick(kinds, b.readVarInt());
            last = readStep(b, last);
            out.add(kind.at(last));
        }
        return out;
    }

    private static <T> T pick(List<T> list, int i) {
        if (i < 0 || i >= list.size())
            throw new io.netty.handler.codec.DecoderException("Attunement packet: no entry " + i);
        return list.get(i);
    }

    /** The way from the last position, which is short within a chunk. */
    private static BlockPos writeStep(FriendlyByteBuf b, BlockPos from, BlockPos to) {
        for (Direction.Axis a : AXES) b.writeVarInt(zigZag(to.get(a) - from.get(a)));
        return to;
    }

    private static BlockPos readStep(FriendlyByteBuf b, BlockPos from) {
        return from.offset(unZigZag(b.readVarInt()), unZigZag(b.readVarInt()), unZigZag(b.readVarInt()));
    }

    /** Small numbers stay small, also below zero. */
    private static int zigZag(int n) {
        return n << 1 ^ n >> 31;
    }

    private static int unZigZag(int n) {
        return n >>> 1 ^ -(n & 1);
    }

    private static int count(FriendlyByteBuf b, int max) {
        int n = b.readVarInt();
        if (n < 0 || n > max)
            throw new io.netty.handler.codec.DecoderException(
                    "Attunement packet with " + n + " entries, the limit is " + max);
        return n;
    }

    public record Charges(List<ChargeData> list) implements CustomPacketPayload {
        public static final Type<Charges> TYPE = new Type<>(Attunement.id("charges"));
        public static final StreamCodec<FriendlyByteBuf, Charges> CODEC =
                StreamCodec.of((b, p) -> write(b, p.list), b -> new Charges(readCharges(b)));

        @Override
        public Type<Charges> type() {
            return TYPE;
        }
    }

    /** @param finished the block was replaced by its result, as opposed to broken or stopped */
    public record Removed(List<BlockPos> list, boolean finished) implements CustomPacketPayload {
        public static final Type<Removed> TYPE = new Type<>(Attunement.id("removed"));
        public static final StreamCodec<FriendlyByteBuf, Removed> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeBoolean(p.finished);
                    b.writeVarInt(p.list.size());
                    BlockPos last = BlockPos.ZERO;
                    for (BlockPos to : p.list) last = writeStep(b, last, to);
                },
                b -> {
                    boolean f = b.readBoolean();
                    int n = count(b, MAX_CHARGES);
                    List<BlockPos> l = new ArrayList<>(n);
                    BlockPos last = BlockPos.ZERO;
                    for (int i = 0; i < n; i++) l.add(last = readStep(b, last));
                    return new Removed(l, f);
                });

        @Override
        public Type<Removed> type() {
            return TYPE;
        }
    }

    public record RuleText(String id, String json) {}

    /** The rules as JSON, in one or more parts. */
    public record Rules(boolean first, boolean last, List<RuleText> list) implements CustomPacketPayload {
        public static final Type<Rules> TYPE = new Type<>(Attunement.id("rules"));
        public static final StreamCodec<FriendlyByteBuf, Rules> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeBoolean(p.first);
                    b.writeBoolean(p.last);
                    b.writeVarInt(p.list.size());
                    p.list.forEach(r -> {
                        b.writeUtf(r.id, 256);
                        b.writeUtf(r.json, MAX_JSON);
                    });
                },
                b -> {
                    boolean f = b.readBoolean(), l = b.readBoolean();
                    int n = count(b, MAX_RULES);
                    List<RuleText> list = new ArrayList<>();
                    for (int i = 0; i < n; i++) list.add(new RuleText(b.readUtf(256), b.readUtf(MAX_JSON)));
                    return new Rules(f, l, list);
                });

        @Override
        public Type<Rules> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(Charges.TYPE, Charges.CODEC, (p, c) -> ClientCharges.receive(p));
        r.playToClient(Removed.TYPE, Removed.CODEC, (p, c) -> ClientCharges.receive(p));
        r.playToClient(Rules.TYPE, Rules.CODEC, (p, c) -> ClientRules.receive(p));
    }

    public static void toTracking(LevelChunk chunk, CustomPacketPayload p) {
        // One by one: bots of other mods are players without our channel, and sending to them throws.
        if (chunk.getLevel() instanceof ServerLevel l)
            for (ServerPlayer player : l.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false)) to(player, p);
    }

    public static void to(ServerPlayer player, CustomPacketPayload p) {
        if (player.connection != null && player.connection.hasChannel(p)) PacketDistributor.sendToPlayer(player, p);
    }

    /** Splits a long list so no packet gets too large. */
    public static <T> void inParts(List<T> all, java.util.function.Consumer<List<T>> send) {
        for (int i = 0; i < all.size(); i += MAX_CHARGES)
            send.accept(List.copyOf(all.subList(i, Math.min(all.size(), i + MAX_CHARGES))));
    }

    public static void sendRules(ServerPlayer player) {
        for (Rules r : rulePackets()) to(player, r);
    }

    public static List<Rules> rulePackets() {
        List<RuleText> all = new ArrayList<>();
        RuleStore.book().boosters().forEach(b -> all.add(new RuleText(b.id, GSON.toJson(b.source))));
        RuleStore.book().all().forEach(r -> all.add(new RuleText(r.id, GSON.toJson(r.source))));
        return packets(all);
    }

    /** Splits the rules so no packet gets too large. */
    public static List<Rules> packets(List<RuleText> all) {
        List<List<RuleText>> parts = new ArrayList<>(List.of(new ArrayList<>()));
        int size = 0;
        for (RuleText r : all) {
            String json = r.json;
            if (json.length() > MAX_JSON || r.id.length() > 256) {
                Attunement.LOG.warn("{} is too large to show on clients. It still works, with default effects.", r.id);
                continue;
            }
            // Both texts, and the length in front of each.
            int bytes = ByteBufUtil.utf8Bytes(json) + ByteBufUtil.utf8Bytes(r.id) + 10;
            if (size + bytes > BATCH || parts.get(parts.size() - 1).size() >= MAX_RULES) {
                parts.add(new ArrayList<>());
                size = 0;
            }
            parts.get(parts.size() - 1).add(r);
            size += bytes;
        }
        List<Rules> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) out.add(new Rules(i == 0, i == parts.size() - 1, parts.get(i)));
        return out;
    }
}
