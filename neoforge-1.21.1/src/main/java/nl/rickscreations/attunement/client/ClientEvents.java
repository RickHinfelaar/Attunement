package nl.rickscreations.attunement.client;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.event.level.LevelEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.effect.ChargeParticles;
import nl.rickscreations.attunement.client.render.ChargeRenderer;
import nl.rickscreations.attunement.client.render.Colors;
import nl.rickscreations.attunement.client.scene.BlockPainter;
import nl.rickscreations.attunement.command.ConfigCommand;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.config.Settings;
import nl.rickscreations.attunement.world.LightMap;

public final class ClientEvents {
    private ClientEvents() {}

    @EventBusSubscriber(modid = Attunement.ID, value = Dist.CLIENT)
    static final class Game {
        @SubscribeEvent
        static void render(RenderLevelStageEvent e) {
            ChargeRenderer.render(e);
        }

        /** The looks belong to each player, so this command works everywhere and for everyone. */
        @SubscribeEvent
        static void commands(RegisterClientCommandsEvent e) {
            var root = Commands.literal("attunement_client");
            new ConfigCommand("attunement_client", Settings.CLIENT, s -> true, c -> ClientCharges.refresh())
                    .addTo(root);
            e.getDispatcher().register(root);
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Post e) {
            Minecraft m = Minecraft.getInstance();
            if (m.level != null && !m.isPaused()) ClientCharges.tick(m.level);
        }

        @SubscribeEvent
        static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
            // Block entities of a scene hold on to their world.
            BlockPainter.clear();
            ClientCharges.clear();
            ClientRules.clear();
        }

        @SubscribeEvent
        static void unload(LevelEvent.Unload e) {
            if (e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel l) {
                ClientCharges.clear();
                LightMap.clear(l);
            }
        }
    }

    @EventBusSubscriber(modid = Attunement.ID, value = Dist.CLIENT)
    static final class Mod {
        /** Adds the settings screen to the mod list. */
        @SubscribeEvent
        static void setup(FMLClientSetupEvent e) {
            ModList.get()
                    .getModContainerById(Attunement.ID)
                    .orElseThrow()
                    .registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        }

        /** Comes from the thread that watches the file, or from a screen. */
        @SubscribeEvent
        static void config(ModConfigEvent.Reloading e) {
            if (e.getConfig().getSpec() == ClientConfig.SPEC)
                Minecraft.getInstance().execute(ClientCharges::refresh);
        }

        /** Textures may have changed. */
        @SubscribeEvent
        static void models(ModelEvent.BakingCompleted e) {
            Colors.clear();
            BlockPainter.clear();
            ChargeRenderer.reset();
            ChargeParticles.clear();
            ClientCharges.all().values().forEach(s -> s.mesh = null);
        }
    }
}
