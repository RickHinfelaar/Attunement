package nl.rickscreations.attunement.client.scene;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdSpec;
import nl.rickscreations.attunement.core.scene.Thing;
import nl.rickscreations.attunement.world.States;

/** Everything a thing in a rule can look like. A tag gives all of its blocks. */
public final class Looks {
    /** More than this nobody waits for. */
    private static final int MOST = 200;

    private Looks() {}

    public static List<BlockState> of(Thing thing) {
        if (thing instanceof Thing.Blocks b) return of(b.spec());
        if (thing instanceof Thing.Fluid f)
            return fluids(f.spec()).stream()
                    .map(x -> x.defaultFluidState().createLegacyBlock())
                    .toList();
        return List.of(Blocks.SMOOTH_STONE.defaultBlockState());
    }

    public static List<BlockState> of(BlockSpec spec) {
        Set<BlockState> all = new LinkedHashSet<>();
        for (BlockSpec.Entry e : spec.entries()) {
            if (!e.tag()) add(all, new BlockRef(e.id(), e.props()));
            else
                for (Block b : tag(e.id()))
                    add(all, new BlockRef(BuiltInRegistries.BLOCK.getKey(b).toString(), e.props()));
        }
        return all.stream().limit(MOST).toList();
    }

    private static void add(Set<BlockState> all, BlockRef block) {
        BlockState state = States.state(block);
        if (state != null) all.add(state);
    }

    public static List<Block> tag(String id) {
        List<Block> all = new ArrayList<>();
        BuiltInRegistries.BLOCK
                .getTagOrEmpty(TagKey.create(Registries.BLOCK, ResourceLocation.parse(id)))
                .forEach(h -> all.add(h.value()));
        return all;
    }

    /** Only sources, the flowing kind is the same thing to a player. */
    public static List<Fluid> fluids(IdSpec spec) {
        List<Fluid> all = new ArrayList<>();
        for (String id : spec.entries()) {
            if (id.startsWith("#"))
                BuiltInRegistries.FLUID
                        .getTagOrEmpty(TagKey.create(Registries.FLUID, ResourceLocation.parse(id.substring(1))))
                        .forEach(h -> all.add(h.value()));
            else all.add(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)));
        }
        all.removeIf(f -> f == Fluids.EMPTY || !f.isSource(f.defaultFluidState()));
        return all;
    }

    /** A pig stands in for "any mob". */
    static List<EntityType<?>> mobs(IdSpec spec) {
        if (spec == null) return List.of(EntityType.PIG);
        List<EntityType<?>> all = new ArrayList<>();
        for (String id : spec.entries()) {
            if (id.startsWith("#"))
                BuiltInRegistries.ENTITY_TYPE
                        .getTagOrEmpty(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(id.substring(1))))
                        .forEach(h -> all.add(h.value()));
            else all.add(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)));
        }
        return all;
    }

    static Component name(BlockState state) {
        return state.getBlock().getName();
    }
}
