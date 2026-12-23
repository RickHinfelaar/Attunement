package nl.rickscreations.attunement.client.effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.SoundType;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.core.look.Effects;

/** A soft crunch while a block changes. Made on the client, so it costs no network traffic. */
public final class ChargeSounds {
    /** With many blocks around, only a few may start a sound in the same tick. */
    private static final int PER_TICK = 2;

    private static int left;

    private ChargeSounds() {}

    public static void newTick() {
        left = PER_TICK;
    }

    public static void tick(ClientLevel level, ChargingBlock s, Effects e, long now) {
        Effects.Sound sound = e.progress();
        if (sound == null || s.rate <= 0 || now < s.nextSound || left <= 0) return;
        double far = ClientConfig.SOUND_DISTANCE.get(), loud = ClientConfig.PROGRESS_VOLUME.get();
        if (loud <= 0) return;
        if (s.pos.distToCenterSqr(
                        Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())
                > far * far) return;
        SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(sound.id()));
        if (event == null) return;
        left--;
        float p = s.shown(now);
        // A little faster and higher towards the end.
        s.nextSound = now + 7 + level.random.nextInt(6) - (int) (p * 3);
        level.playLocalSound(
                s.pos,
                event,
                SoundSource.BLOCKS,
                (float) (sound.volume() * loud * (0.75 + 0.5 * p)),
                (float) (sound.pitch() * (0.9 + 0.35 * p + level.random.nextFloat() * 0.15)),
                false);
    }

    /** The new block lands with its own sound. The rest of the finish comes from the server. */
    public static void finish(ClientLevel level, ChargingBlock s) {
        if (left-- <= 0
                || s.to.isAir()
                || s.rule != null && s.rule.effects.finish().isEmpty()) return;
        SoundType t = s.to.getSoundType(level, s.pos, null);
        level.playLocalSound(
                s.pos, t.getPlaceSound(), SoundSource.BLOCKS, (t.getVolume() + 1) / 2, t.getPitch() * 0.8f, false);
    }
}
