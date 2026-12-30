package nl.rickscreations.attunement.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Adds the mixins for other mods, only when those are installed. */
public final class MixinPlugin implements IMixinConfigPlugin {
    @Override
    public List<String> getMixins() {
        List<String> found = new ArrayList<>();
        if (isLoaded("sodium")) found.add("SodiumMeshingMixin");
        if (isLoaded("oritech")) found.add("OritechPlacerMixin");
        return found;
    }

    private static boolean isLoaded(String mod) {
        return LoadingModList.get().getModFileById(mod) != null;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {}

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
