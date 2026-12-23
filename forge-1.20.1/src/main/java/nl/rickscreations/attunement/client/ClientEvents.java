package nl.rickscreations.attunement.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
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
        static void tick(TickEvent.ClientTickEvent e) {
            Minecraft m = Minecraft.getInstance();
            if (e.phase == TickEvent.Phase.END && m.level != null && !m.isPaused()) ClientCharges.tick(m.level);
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
            if (e.getLevel() instanceof ClientLevel l) {
                ClientCharges.clear();
                LightMap.clear(l);
            }
        }
    }

    @EventBusSubscriber(modid = Attunement.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Mod {
        /** Adds the settings screen to the mod list. */
        @SubscribeEvent
        static void setup(FMLClientSetupEvent e) {
            ModList.get()
                    .getModContainerById(Attunement.ID)
                    .orElseThrow()
                    .registerExtensionPoint(
                            ConfigScreenHandler.ConfigScreenFactory.class,
                            () -> new ConfigScreenHandler.ConfigScreenFactory((mc, back) -> new SettingsScreen(back)));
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
