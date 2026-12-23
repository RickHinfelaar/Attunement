package nl.rickscreations.attunement;

import com.mojang.logging.LogUtils;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.engine.ChunkCharges;
import nl.rickscreations.attunement.net.Net;
import org.slf4j.Logger;

@Mod(Attunement.ID)
public final class Attunement {
    public static final String ID = "attunement";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);

    public static final DeferredBlock<Block> ATTUNED_STONE = BLOCKS.registerSimpleBlock(
            "attuned_stone",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(1.5F, 6)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.AMETHYST));
    public static final DeferredItem<BlockItem> ATTUNED_STONE_ITEM =
            ITEMS.registerSimpleBlockItem(ATTUNED_STONE, new Item.Properties());

    /** Charging blocks live on their chunk, so they save, load and unload with it. */
    public static final Supplier<AttachmentType<ChunkCharges>> CHARGES = ATTACHMENTS.register(
            "charges",
            () -> AttachmentType.builder(ChunkCharges::new)
                    .serialize(new ChunkCharges.Serializer())
                    .build());

    public Attunement(IEventBus bus, ModContainer container) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ATTACHMENTS.register(bus);
        container.registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        bus.addListener(Net::register);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) e.accept(ATTUNED_STONE_ITEM);
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    /** Logs only when the debug setting is on. */
    public static void debug(String message, Object... args) {
        if (CommonConfig.SPEC.isLoaded() && CommonConfig.DEBUG.get()) LOG.info("[debug] " + message, args);
    }
}
