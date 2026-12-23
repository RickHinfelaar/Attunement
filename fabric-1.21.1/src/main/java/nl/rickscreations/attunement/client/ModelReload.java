package nl.rickscreations.attunement.client;

import java.util.Collection;
import java.util.List;
import net.fabricmc.fabric.api.resource.ResourceReloadListenerKeys;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.effect.ChargeParticles;
import nl.rickscreations.attunement.client.render.ChargeRenderer;
import nl.rickscreations.attunement.client.render.Colors;
import nl.rickscreations.attunement.client.scene.BlockPainter;

/** Textures may have changed. */
final class ModelReload implements SimpleSynchronousResourceReloadListener {
    @Override
    public ResourceLocation getFabricId() {
        return Attunement.id("models");
    }

    @Override
    public Collection<ResourceLocation> getFabricDependencies() {
        return List.of(ResourceReloadListenerKeys.MODELS);
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Colors.clear();
        BlockPainter.clear();
        ChargeRenderer.reset();
        ChargeParticles.clear();
        ClientCharges.all().values().forEach(s -> s.mesh = null);
    }
}
