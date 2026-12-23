package nl.rickscreations.attunement;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.net.Channel;
import nl.rickscreations.attunement.net.Net;
import org.slf4j.Logger;

@Mod(Attunement.ID)
public final class Attunement {
    public static final String ID = "attunement";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    public static final RegistryObject<Block> ATTUNED_STONE = BLOCKS.register(
            "attuned_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(1.5F, 6)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.AMETHYST)));
    public static final RegistryObject<BlockItem> ATTUNED_STONE_ITEM =
            ITEMS.register("attuned_stone", () -> new BlockItem(ATTUNED_STONE.get(), new Item.Properties()));

    /** Not the constructor with a context: Forge only has that since 47.3.10. */
    public Attunement() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        Net.register(new Channel());
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) e.accept(ATTUNED_STONE_ITEM);
        });
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }

    /** Logs only when the debug setting is on. */
    public static void debug(String message, Object... args) {
        if (CommonConfig.SPEC.isLoaded() && CommonConfig.DEBUG.get()) LOG.info("[debug] " + message, args);
    }
}
