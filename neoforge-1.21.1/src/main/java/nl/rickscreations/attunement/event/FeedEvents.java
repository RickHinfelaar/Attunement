package nl.rickscreations.attunement.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.ClientCharges;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.ChargeMachine;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.Items;

/** Feeding a charging block by hand. */
@EventBusSubscriber(modid = Attunement.ID)
public final class FeedEvents {
    private FeedEvents() {}

    /** Right-click feeding. Sneak to place a block instead. Comes last, so land claims can refuse it first. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void feed(PlayerInteractEvent.RightClickBlock e) {
        ItemStack held = e.getItemStack();
        if (held.isEmpty()
                || e.getEntity().isSecondaryUseActive()
                || e.getEntity().isSpectator()
                || !e.getEntity().mayBuild()
                || e.getUseBlock().isFalse()
                || e.getUseItem().isFalse()) return;
        if (e.getLevel() instanceof ServerLevel level
                ? feed(level, e, held)
                : ClientCharges.canFeed(e.getPos(), held)) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean feed(ServerLevel level, PlayerInteractEvent.RightClickBlock e, ItemStack held) {
        LevelCharges charges = LevelCharges.of(level);
        Charge c = charges.get(e.getPos());
        Rule r = c == null ? null : RuleStore.book().get(c.rule);
        if (r == null) return false;
        for (int i = 0; i < r.feed.size(); i++) {
            Rule.Feed f = r.feed.get(i);
            int want = f.hand() && Items.matches(held, f.item()) ? ChargeMachine.wants(c, r, i) : 0;
            if (want <= 0) continue;
            int n = Math.min(want, held.getCount());
            ChargeMachine.fed(c, r, i, n);
            charges.wake(e.getPos());
            take(e.getEntity(), held, n);
            level.playSound(null, e.getPos(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS, 0.7F, 1.4F);
            e.getEntity().swing(e.getHand(), true);
            return true;
        }
        return false;
    }

    private static void take(Player player, ItemStack held, int count) {
        if (player.hasInfiniteMaterials()) return;
        ItemStack rest = held.getCraftingRemainingItem();
        held.shrink(count);
        if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest.copyWithCount(count));
    }
}
