package nl.rickscreations.attunement.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.IdSpec;

/** What conditions can ask about the player who placed a block. */
record PlayerFacts(ServerPlayer p) implements WorldView.PlayerView {
    @Override
    public boolean hasAdvancement(String id) {
        var a = p.server.getAdvancements().get(ResourceLocation.parse(id));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }

    @Override
    public int level() {
        return p.experienceLevel;
    }

    @Override
    public boolean holds(IdSpec i) {
        return Items.matches(p.getMainHandItem(), i) || Items.matches(p.getOffhandItem(), i);
    }

    @Override
    public boolean wears(IdSpec i) {
        for (ItemStack s : p.getArmorSlots()) if (Items.matches(s, i)) return true;
        return false;
    }

    @Override
    public boolean hasEffect(String id) {
        boolean tag = id.startsWith("#");
        ResourceLocation name = ResourceLocation.parse(tag ? id.substring(1) : id);
        return p.getActiveEffects().stream()
                .map(MobEffectInstance::getEffect)
                .anyMatch(e -> tag ? e.is(TagKey.create(Registries.MOB_EFFECT, name)) : e.is(name));
    }

    @Override
    public String team() {
        return p.getTeam() == null ? "" : p.getTeam().getName();
    }

    @Override
    public Integer score(String o) {
        Objective x = p.getScoreboard().getObjective(o);
        ReadOnlyScoreInfo s = x == null ? null : p.getScoreboard().getPlayerScoreInfo(p, x);
        return s == null ? null : s.value();
    }

    @Override
    public String gameMode() {
        return p.gameMode.getGameModeForPlayer().getName();
    }
}
