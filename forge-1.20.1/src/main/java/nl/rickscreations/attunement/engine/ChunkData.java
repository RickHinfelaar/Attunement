package nl.rickscreations.attunement.engine;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.rickscreations.attunement.Attunement;

/** Charging blocks live on their chunk, so they save, load and unload with it. */
@Mod.EventBusSubscriber(modid = Attunement.ID)
public final class ChunkData {
    private static final Capability<ChunkCharges> CHARGES = CapabilityManager.get(new CapabilityToken<>() {});
    private static final ChunkCharges.Serializer SERIALIZER = new ChunkCharges.Serializer();

    private ChunkData() {}

    /** Every full chunk has one, most of them empty. */
    public static ChunkCharges of(ChunkAccess chunk) {
        return ((LevelChunk) chunk).getCapability(CHARGES).orElseThrow(IllegalStateException::new);
    }

    @SubscribeEvent
    static void attach(AttachCapabilitiesEvent<LevelChunk> e) {
        if (!e.getObject().getLevel().isClientSide)
            e.addCapability(Attunement.id("charges"), new Holder(e.getObject()));
    }

    @Mod.EventBusSubscriber(modid = Attunement.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Registration {
        @SubscribeEvent
        static void register(RegisterCapabilitiesEvent e) {
            e.register(ChunkCharges.class);
        }
    }

    private static final class Holder implements ICapabilitySerializable<CompoundTag> {
        private final LevelChunk chunk;
        private ChunkCharges charges = new ChunkCharges();
        private final LazyOptional<ChunkCharges> lazy = LazyOptional.of(() -> charges);

        Holder(LevelChunk chunk) {
            this.chunk = chunk;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> wanted, Direction side) {
            return CHARGES.orEmpty(wanted, lazy);
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = SERIALIZER.write(charges, null);
            return tag == null ? new CompoundTag() : tag;
        }

        /** The game does this right after it made the chunk, before anything can ask for it. */
        @Override
        public void deserializeNBT(CompoundTag tag) {
            if (!tag.isEmpty()) charges = SERIALIZER.read(chunk, tag, null);
        }
    }
}
