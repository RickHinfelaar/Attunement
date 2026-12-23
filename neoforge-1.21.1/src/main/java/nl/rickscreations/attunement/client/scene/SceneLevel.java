package nl.rickscreations.attunement.client.scene;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/** A tiny world of a few blocks in full light. Never touches the real one, except for biome colours. */
final class SceneLevel implements BlockAndTintGetter {
    final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private final ClientLevel level;

    SceneLevel(ClientLevel level) {
        this.level = level;
    }

    /** Joins fences, panes and walls, and gives doors and tall plants their other half. */
    void settle() {
        for (Map.Entry<BlockPos, BlockState> e : Map.copyOf(blocks).entrySet()) {
            BlockPos pos = e.getKey();
            BlockState state = e.getValue();
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER)
                blocks.putIfAbsent(
                        pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            for (Direction d : Direction.Plane.HORIZONTAL) state = join(pos, state, d);
            blocks.put(pos, state);
        }
    }

    private BlockState join(BlockPos pos, BlockState state, Direction d) {
        BlockState next = getBlockState(pos.relative(d));
        if (next.isAir()) return state;
        boolean sturdy =
                !Block.isExceptionForConnection(next) && next.isFaceSturdy(this, pos.relative(d), d.getOpposite());
        if (state.getBlock() instanceof FenceBlock f)
            return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), f.connectsTo(next, sturdy, d.getOpposite()));
        if (state.getBlock() instanceof IronBarsBlock b)
            return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), b.attachsTo(next, sturdy));
        if (state.getBlock() instanceof WallBlock && (sturdy || next.getBlock() instanceof WallBlock))
            return state.setValue(
                    switch (d) {
                        case NORTH -> WallBlock.NORTH_WALL;
                        case SOUTH -> WallBlock.SOUTH_WALL;
                        case WEST -> WallBlock.WEST_WALL;
                        default -> WallBlock.EAST_WALL;
                    },
                    WallSide.LOW);
        return state;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public float getShade(Direction d, boolean shade) {
        return level.getShade(d, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBrightness(LightLayer type, BlockPos pos) {
        return 15;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darker) {
        return 15;
    }

    /** As it would look where the player stands. */
    @Override
    public int getBlockTint(BlockPos pos, ColorResolver color) {
        var player = Minecraft.getInstance().player;
        return player == null ? -1 : level.getBlockTint(player.blockPosition(), color);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
