package nl.rickscreations.attunement.event;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.ChargeMachine;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.Items;
import nl.rickscreations.attunement.world.States;

/** Protects charging blocks and decides what they drop. */
@EventBusSubscriber(modid = Attunement.ID)
public final class BreakEvents {
    private BreakEvents() {}

    /** Keeps block breakers from taking a block before it is done. */
    @SubscribeEvent
    static void breaking(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        Charge c = LevelCharges.of(level).get(e.getPos());
        Rule r = c == null || !c.started || c.phase != Charge.Phase.CHARGING
                ? null
                : RuleStore.book().get(c.rule);
        if (r == null
                || r.protect.equals("none")
                || e.getPlayer() != null
                        && e.getPlayer().hasInfiniteMaterials()
                        && !(e.getPlayer() instanceof FakePlayer)) return;
        if (r.protect.equals("all") || e.getPlayer() instanceof FakePlayer) e.setCanceled(true);
    }

    @SubscribeEvent
    static void drops(BlockDropsEvent e) {
        LevelCharges charges = LevelCharges.of(e.getLevel());
        Charge c = charges.removedAt(e.getPos());
        if (c == null) c = charges.get(e.getPos());
        Rule r = c == null ? null : RuleStore.book().get(c.rule);
        if (r == null || c.original == null) return;
        ItemStack tool = e.getTool();
        boolean silk = tool.getEnchantmentLevel(e.getLevel()
                        .registryAccess()
                        .registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getHolderOrThrow(Enchantments.SILK_TOUCH))
                > 0;
        List<Rule.Drop> d = ChargeMachine.breakDrops(c, r, States.IDS, silk, spec -> Items.matches(tool, spec));
        if (d == null) return;
        List<ItemStack> normal = e.getDrops().stream().map(ItemEntity::getItem).toList();
        e.getDrops().clear();
        for (ItemStack s : replace(normal, d, e.getBlockEntity())) {
            ItemEntity i = new ItemEntity(
                    e.getLevel(),
                    e.getPos().getX() + 0.5,
                    e.getPos().getY() + 0.4,
                    e.getPos().getZ() + 0.5,
                    s);
            i.setDefaultPickUpDelay();
            e.getDrops().add(i);
        }
    }

    /**
     * What drops in place of the normal drops. An item that would have dropped anyway is used as it is, with its name and
     * contents. Contents of an item that does not drop come out loose.
     */
    private static List<ItemStack> replace(List<ItemStack> normal, List<Rule.Drop> wanted, BlockEntity block) {
        List<ItemStack> out = new ArrayList<>(), rest = new ArrayList<>(normal);
        for (Rule.Drop x : wanted) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(x.item()));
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
        for (ItemStack s : rest)
            s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                    .nonEmptyItemsCopy()
                    .forEach(out::add);
        return out;
    }

    /** Only what cannot have dropped by itself as well. */
    private static void keepLook(BlockEntity from, ItemStack to) {
        DataComponentMap all = from.collectComponents();
        to.set(DataComponents.CUSTOM_NAME, all.get(DataComponents.CUSTOM_NAME));
        if (all.has(DataComponents.POT_DECORATIONS))
            to.set(DataComponents.POT_DECORATIONS, all.get(DataComponents.POT_DECORATIONS));
    }
}
