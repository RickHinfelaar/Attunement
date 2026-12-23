package nl.rickscreations.attunement.client.render;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.BlockState;

/** In which layer a block is drawn. A block has one here, whatever its model. */
public final class Models {
    private Models() {}

    public static RenderType layer(BlockState state) {
        return ItemBlockRenderTypes.getChunkRenderType(state);
    }

    /** The same layer for a block that is drawn by itself instead of in a chunk. */
    public static RenderType moving(RenderType layer) {
        return layer == RenderType.translucent() ? RenderType.translucentMovingBlock() : layer;
    }
}
