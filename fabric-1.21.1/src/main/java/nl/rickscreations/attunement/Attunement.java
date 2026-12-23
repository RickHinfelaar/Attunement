package nl.rickscreations.attunement;

import com.mojang.logging.LogUtils;
import java.util.function.Supplier;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.event.LifecycleEvents;
import nl.rickscreations.attunement.loader.Mods;
import nl.rickscreations.attunement.net.Channel;
import nl.rickscreations.attunement.net.Net;
import org.slf4j.Logger;

public final class Attunement implements ModInitializer {
    public static final String ID = "attunement";
    public static final Logger LOG = LogUtils.getLogger();

    private static final Block STONE = new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN)
            .strength(1.5F, 6)
            .requiresCorrectToolForDrops()
            .sound(SoundType.AMETHYST));
    private static final BlockItem STONE_ITEM = new BlockItem(STONE, new Item.Properties());

    public static final Supplier<Block> ATTUNED_STONE = () -> STONE;
    public static final Supplier<BlockItem> ATTUNED_STONE_ITEM = () -> STONE_ITEM;

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, id("attuned_stone"), STONE);
        Registry.register(BuiltInRegistries.ITEM, id("attuned_stone"), STONE_ITEM);
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(e -> e.accept(STONE_ITEM));
        CommonConfig.SPEC.load(Mods.configFolder().resolve("attunement-common.toml"));
        Net.register(new Channel());
        LifecycleEvents.register();
    }

    /** The looks belong to the client, so a server does not get that file. */
    public static void loadClientConfig() {
        ClientConfig.SPEC.load(Mods.configFolder().resolve("attunement-client.toml"));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    /** Logs only when the debug setting is on. */
    public static void debug(String message, Object... args) {
        if (CommonConfig.SPEC.isLoaded() && CommonConfig.DEBUG.get()) LOG.info("[debug] " + message, args);
    }
}
