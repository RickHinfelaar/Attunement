package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import nl.rickscreations.attunement.Attunement;

/** A soft colour over what is there. Not added up like light: brown on green would turn yellow. */
public final class GlowType {
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Attunement.id("pipeline/glow"))
            .withCull(false)
            .build();

    static final RenderType GLOW = RenderType.create(
            "attunement_glow", RenderSetup.builder(PIPELINE).sortOnUpload().createRenderSetup());

    private GlowType() {}
}
