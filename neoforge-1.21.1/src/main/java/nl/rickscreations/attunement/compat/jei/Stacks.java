package nl.rickscreations.attunement.compat.jei;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import nl.rickscreations.attunement.client.scene.Looks;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdSpec;

/** Turns blocks, items and tags of a rule into things JEI can show. */
final class Stacks {
    private Stacks() {}

    static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    static List<ItemStack> of(BlockSpec spec) {
        List<ItemStack> all = new ArrayList<>();
        for (BlockSpec.Entry e : spec.entries()) {
            if (!e.tag()) add(all, block(e.id()));
            else Looks.tag(e.id()).forEach(b -> add(all, b));
        }
        return all;
    }

    /** Blocks without an item, like fire, are left out. */
    static void add(List<ItemStack> all, Block block) {
        if (block.asItem() != Items.AIR) all.add(new ItemStack(block));
    }

    static List<ItemStack> items(IdSpec spec, int count) {
        List<ItemStack> all = new ArrayList<>();
        for (String id : spec.entries()) {
            if (id.startsWith("#"))
                BuiltInRegistries.ITEM
                        .getTagOrEmpty(TagKey.create(Registries.ITEM, ResourceLocation.parse(id.substring(1))))
                        .forEach(h -> all.add(new ItemStack(
                                h.value(), Math.min(count, h.value().getDefaultMaxStackSize()))));
            else {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
                stack.setCount(Math.min(count, stack.getMaxStackSize()));
                all.add(stack);
            }
        }
        return all;
    }
}
