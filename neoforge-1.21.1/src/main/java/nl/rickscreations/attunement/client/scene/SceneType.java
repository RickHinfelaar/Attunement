package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** Glass, water and see-through blocks on a screen. The game's own type draws into a part of the world picture. */
final class SceneType extends RenderType {
    static final RenderType GLASS = create(
            "attunement_scene",
            DefaultVertexFormat.BLOCK,
            VertexFormat.Mode.QUADS,
            SMALL_BUFFER_SIZE,
            false,
            true,
            CompositeState.builder()
                    .setLightmapState(LIGHTMAP)
                    .setShaderState(RENDERTYPE_TRANSLUCENT_SHADER)
                    .setTextureState(BLOCK_SHEET_MIPPED)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .createCompositeState(false));

    private SceneType() {
        super("", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
    }
}
