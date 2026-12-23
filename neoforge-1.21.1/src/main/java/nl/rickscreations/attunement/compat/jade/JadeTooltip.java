package nl.rickscreations.attunement.compat.jade;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.client.ClientCharges;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Shows what a block is turning into and how far it is. Only loaded when Jade is installed. */
@WailaPlugin
public final class JadeTooltip implements IWailaPlugin, IBlockComponentProvider {
    @Override
    public void registerClient(IWailaClientRegistration r) {
        r.registerBlockComponent(this, Block.class);
    }

    @Override
    public ResourceLocation getUid() {
        return Attunement.id("progress");
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor block, IPluginConfig config) {
        ClientCharges.Status s = ClientCharges.status(block.getPosition());
        if (s == null) return;
        String key = s.reverting() ? "reverting" : s.paused() ? "paused" : "changing";
        tooltip.add(Component.translatable(
                "attunement.jade." + key,
                s.to().getBlock().getName(),
                Math.round(s.progress() * 100),
                Texts.time(Math.max(0, s.ticksLeft()) / 20 * 20)));
    }
}
