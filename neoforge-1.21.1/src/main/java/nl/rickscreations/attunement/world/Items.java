package nl.rickscreations.attunement.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import nl.rickscreations.attunement.core.data.IdSpec;

/** Item checks and drops. */
public final class Items {
    private Items() {}

    public static boolean matches(ItemStack s, IdSpec spec) {
        return !s.isEmpty()
                && spec.test(
                        BuiltInRegistries.ITEM.getKey(s.getItem()).toString(),
                        (id, tag) -> s.is(Tags.of(Registries.ITEM, tag)));
    }

    /** Drops any number of items on top of a block, in stacks of a legal size. */
    public static void drop(ServerLevel level, BlockPos pos, String id, int count) {
        for (ItemStack s : stacks(id, count)) Block.popResource(level, pos.above(), s);
    }

    /** Any number of items, in stacks of a legal size. */
    public static List<ItemStack> stacks(String id, int count) {
        ItemStack item = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        List<ItemStack> out = new ArrayList<>();
        if (item.isEmpty()) return out;
        for (int left = count; left > 0; left -= item.getMaxStackSize())
            out.add(item.copyWithCount(Math.min(left, item.getMaxStackSize())));
        return out;
    }
}
