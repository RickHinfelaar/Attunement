package nl.rickscreations.attunement.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdSpec;

/** What conditions can see from one block. */
public class BlockView implements WorldView {
    public final ServerLevel level;
    public final BlockPos pos;
    protected final Placement placement;

    private long chunkKey = ChunkPos.INVALID_CHUNK_POS;
    private LevelChunk chunk;

    public BlockView(ServerLevel level, BlockPos pos, Placement placement) {
        this.level = level;
        this.pos = pos;
        this.placement = placement;
    }

    @Override
    public int x() {
        return pos.getX();
    }

    @Override
    public int y() {
        return pos.getY();
    }

    @Override
    public int z() {
        return pos.getZ();
    }

    @Override
    public Placement placement() {
        return placement;
    }

    /** Null when that chunk is not loaded. Remembers the last chunk, because the next position is nearly always in it. */
    private LevelChunk chunk(int x, int z) {
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        if (key != chunkKey) {
            chunkKey = key;
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        }
        return chunk;
    }

    /** Null when it is not loaded or outside the world. */
    private BlockState state(int dx, int dy, int dz) {
        int x = pos.getX() + dx, y = pos.getY() + dy, z = pos.getZ() + dz;
        if (level.isOutsideBuildHeight(y)) return null;
        LevelChunk c = chunk(x, z);
        return c == null ? null : c.getSection(c.getSectionIndex(y)).getBlockState(x & 15, y & 15, z & 15);
    }

    @Override
    public BlockRef block(int dx, int dy, int dz) {
        BlockState s = state(dx, dy, dz);
        return s == null ? null : States.ref(s);
    }

    /** Asks each part of a chunk which blocks it has at all. */
    @Override
    public boolean mayHave(BlockSpec blocks, int distance) {
        Predicate<BlockState> wanted = s -> blocks.test(States.ref(s), this);
        int low = Math.max(level.getMinBuildHeight(), pos.getY() - distance),
                high = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + distance);
        for (int x = pos.getX() - distance >> 4; x <= pos.getX() + distance >> 4; x++)
            for (int z = pos.getZ() - distance >> 4; z <= pos.getZ() + distance >> 4; z++) {
                LevelChunk c = chunk(x << 4, z << 4);
                if (c == null) continue;
                for (int y = low >> 4; y <= high >> 4; y++)
                    if (c.getSection(c.getSectionIndexFromSectionY(y)).maybeHas(wanted)) return true;
            }
        return false;
    }

    @Override
    public String fluid(int dx, int dy, int dz) {
        BlockState s = state(dx, dy, dz);
        if (s == null) return "minecraft:empty";
        Fluid f = s.getFluidState().getType();
        // Flowing water should count as water.
        if (f instanceof net.minecraft.world.level.material.FlowingFluid flow) f = flow.getSource();
        return BuiltInRegistries.FLUID.getKey(f).toString();
    }

    @Override
    public boolean fluidSource(int dx, int dy, int dz) {
        BlockState s = state(dx, dy, dz);
        return s != null && s.getFluidState().isSource();
    }

    @Override
    public boolean fluidHasTag(String id, String tag) {
        return BuiltInRegistries.FLUID
                .get(ResourceLocation.parse(id))
                .builtInRegistryHolder()
                .is(Tags.of(Registries.FLUID, tag));
    }

    @Override
    public boolean blockHasTag(String id, String tag) {
        return States.blockHasTag(id, tag);
    }

    @Override
    public String dimension() {
        return level.dimension().location().toString();
    }
    /** Dimension tags live on the dimension type in vanilla. */
    @Override
    public boolean dimensionHasTag(String tag) {
        return level.dimensionTypeRegistration().is(Tags.of(Registries.DIMENSION_TYPE, tag));
    }

    @Override
    public String biome() {
        return level.getBiome(pos).unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
    }

    @Override
    public boolean biomeHasTag(String tag) {
        return level.getBiome(pos).is(Tags.of(Registries.BIOME, tag));
    }

    @Override
    public double temperature() {
        return exact(level.getBiome(pos).value().getBaseTemperature());
    }

    @Override
    public double downfall() {
        return exact(level.getBiome(pos).value().getModifiedClimateSettings().downfall());
    }
    /** The game stores 0.8 as 0.800000012, which would never equal the 0.8 in a rule. */
    private static double exact(float f) {
        return Math.round(f * 10000.0) / 10000.0;
    }

    @Override
    public boolean inStructure(String s) {
        boolean tag = s.startsWith("#");
        String id = tag ? s.substring(1) : s;
        return level.structureManager()
                .getStructureWithPieceAt(
                        pos, h -> tag ? h.is(Tags.of(Registries.STRUCTURE, id)) : h.is(ResourceLocation.parse(id)))
                .isValid();
    }

    @Override
    public int seaLevel() {
        return level.getSeaLevel();
    }

    @Override
    public int minY() {
        return level.getMinBuildHeight();
    }

    @Override
    public int maxY() {
        return level.getMaxBuildHeight();
    }

    @Override
    public int spawnX() {
        return level.getSharedSpawnPos().getX();
    }

    @Override
    public int spawnY() {
        return level.getSharedSpawnPos().getY();
    }

    @Override
    public int spawnZ() {
        return level.getSharedSpawnPos().getZ();
    }

    @Override
    public long dayTime() {
        return level.getDayTime();
    }

    @Override
    public int moonPhase() {
        return level.getMoonPhase();
    }

    @Override
    public boolean raining() {
        return level.isRaining();
    }

    @Override
    public boolean thundering() {
        return level.isThundering();
    }

    @Override
    public String difficulty() {
        return level.getDifficulty().getKey();
    }

    private static final Map<String, GameRules.Key<?>> GAME_RULES = new HashMap<>();

    @Override
    public String gameRule(String name) {
        if (GAME_RULES.isEmpty())
            GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
                @Override
                public <T extends GameRules.Value<T>> void visit(GameRules.Key<T> k, GameRules.Type<T> t) {
                    GAME_RULES.put(k.getId(), k);
                }
            });
        GameRules.Key<?> k = GAME_RULES.get(name);
        return k == null ? null : rule(k);
    }

    private <T extends GameRules.Value<T>> String rule(GameRules.Key<T> k) {
        return level.getGameRules().getRule(k).serialize();
    }

    /** Solid blocks are dark inside, so the brightest side counts. */
    @Override
    public int light(String kind) {
        int best = lightAt(pos, kind);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (var d : net.minecraft.core.Direction.values())
            if (best < 15) best = Math.max(best, lightAt(p.setWithOffset(pos, d), kind));
        return best;
    }

    private int lightAt(BlockPos p, String kind) {
        return switch (kind) {
            case "block" -> level.getBrightness(LightLayer.BLOCK, p);
            case "sky" -> level.getBrightness(LightLayer.SKY, p);
            default -> level.getMaxLocalRawBrightness(p);
        };
    }

    @Override
    public boolean seesSky() {
        return level.canSeeSky(pos.above());
    }

    @Override
    public int redstone() {
        int best = 0;
        for (var d : net.minecraft.core.Direction.values()) {
            BlockPos p = pos.relative(d);
            // Redstone looks one block further. That must not load a chunk.
            if (level.hasChunksAt(p.offset(-1, -1, -1), p.offset(1, 1, 1)))
                best = Math.max(best, level.getSignal(p, d));
        }
        return best;
    }

    @Override
    public int countEntities(IdSpec types, double radius) {
        Vec3 c = Vec3.atCenterOf(pos);
        return level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos).inflate(radius), e -> {
                    if (e.distanceToSqr(c) > radius * radius) return false;
                    if (types == null) return e instanceof LivingEntity && !(e instanceof Player);
                    return types.test(
                            EntityType.getKey(e.getType()).toString(),
                            (id, tag) -> e.getType().is(Tags.of(Registries.ENTITY_TYPE, tag)));
                })
                .size();
    }

    @Override
    public int countPlayers(double radius) {
        int n = 0;
        for (ServerPlayer p : level.players())
            if (!p.isSpectator() && p.distanceToSqr(Vec3.atCenterOf(pos)) <= radius * radius) n++;
        return n;
    }

    @Override
    public boolean modLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    protected ServerPlayer player() {
        return placement.player() == null
                ? null
                : level.getServer().getPlayerList().getPlayer(UUID.fromString(placement.player()));
    }

    @Override
    public PlayerView placer() {
        ServerPlayer p = player();
        return p == null ? null : new PlayerFacts(p);
    }
}
