package nl.rickscreations.attunement.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.rules.RuleStore;

/** Protects charging blocks. What they drop is in {@link BlockDrops}. */
@Mod.EventBusSubscriber(modid = Attunement.ID)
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
                        && e.getPlayer().getAbilities().instabuild
                        && !(e.getPlayer() instanceof FakePlayer)) return;
        if (r.protect.equals("all") || e.getPlayer() instanceof FakePlayer) e.setCanceled(true);
    }
}
