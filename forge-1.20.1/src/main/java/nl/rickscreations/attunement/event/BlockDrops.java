package nl.rickscreations.attunement.event;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.ChargeMachine;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.Items;
import nl.rickscreations.attunement.world.States;

/** Decides what a charging block drops. */
public final class BlockDrops {
    private BlockDrops() {}

    /** The normal drops, or what the rule says in their place. */
    public static List<ItemStack> of(
            List<ItemStack> normal, ServerLevel level, BlockPos pos, BlockEntity block, ItemStack tool) {
        LevelCharges charges = LevelCharges.of(level);
        Charge c = charges.removedAt(pos);
        if (c == null) c = charges.get(pos);
        Rule r = c == null ? null : RuleStore.book().get(c.rule);
        if (r == null || c.original == null) return normal;
        boolean silk = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0;
        List<Rule.Drop> d = ChargeMachine.breakDrops(c, r, States.IDS, silk, spec -> Items.matches(tool, spec));
        return d == null ? normal : replace(normal, d, block);
    }

    /**
     * What drops in place of the normal drops. An item that would have dropped anyway is used as it is, with its name and
     * contents. Contents of an item that does not drop come out loose.
     */
    private static List<ItemStack> replace(List<ItemStack> normal, List<Rule.Drop> wanted, BlockEntity block) {
        List<ItemStack> out = new ArrayList<>(), rest = new ArrayList<>(normal);
        for (Rule.Drop x : wanted) {
            Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(x.item()));
            int left = x.count();
            for (var all = rest.iterator(); all.hasNext() && left > 0; ) {
                ItemStack s = all.next();
                if (!s.is(item)) continue;
                all.remove();
                int n = Math.min(left, s.getCount());
                out.add(s.copyWithCount(n));
                left -= n;
            }
            for (ItemStack s : Items.stacks(x.item(), left)) {
                if (block != null && block.getBlockState().is(Block.byItem(item))) keepLook(block, s);
                out.add(s);
            }
        }
        for (ItemStack s : rest) {
            CompoundTag inside = s.getTagElement("BlockEntityTag");
            if (inside == null) continue;
            for (Tag i : inside.getList("Items", Tag.TAG_COMPOUND)) {
                ItemStack loose = ItemStack.of((CompoundTag) i);
                if (!loose.isEmpty()) out.add(loose);
            }
        }
        return out;
    }

    /** Only what cannot have dropped by itself as well. */
    private static void keepLook(BlockEntity from, ItemStack to) {
        if (from instanceof Nameable n && n.hasCustomName()) to.setHoverName(n.getCustomName());
        if (from instanceof DecoratedPotBlockEntity pot
                && !pot.getDecorations().equals(DecoratedPotBlockEntity.Decorations.EMPTY))
            pot.getDecorations().save(to.getOrCreateTagElement("BlockEntityTag"));
    }
}
