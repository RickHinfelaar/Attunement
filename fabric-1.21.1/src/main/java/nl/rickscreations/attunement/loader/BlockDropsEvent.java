package nl.rickscreations.attunement.loader;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The items of a broken block, before they are in the world. */
public final class BlockDropsEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockEntity entity;
    private final ItemStack tool;
    private final List<ItemEntity> drops;

    public BlockDropsEvent(
            ServerLevel level, BlockPos pos, BlockEntity entity, ItemStack tool, List<ItemEntity> drops) {
        this.level = level;
        this.pos = pos;
        this.entity = entity;
        this.tool = tool;
        this.drops = drops;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockEntity getBlockEntity() {
        return entity;
    }

    public ItemStack getTool() {
        return tool;
    }

    public List<ItemEntity> getDrops() {
        return drops;
    }
}
