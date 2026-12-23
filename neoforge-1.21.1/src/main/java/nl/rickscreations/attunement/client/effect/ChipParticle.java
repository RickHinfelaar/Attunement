package nl.rickscreations.attunement.client.effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.world.phys.Vec3;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.client.render.BlockMesh;

/** A chip of a block that looks like the outside of it. The game's own chips of a grass block are plain dirt. */
final class ChipParticle extends TerrainParticle {
    private ChipParticle(ClientLevel level, Vec3 at, Vec3 speed, ChargingBlock s, BlockMesh.Chip chip) {
        super(level, at.x, at.y, at.z, speed.x, speed.y, speed.z, s.to, s.pos);
        setSprite(chip.sprite());
        rCol = 0.6f * (chip.color() >> 16 & 255) / 255f;
        gCol = 0.6f * (chip.color() >> 8 & 255) / 255f;
        bCol = 0.6f * (chip.color() & 255) / 255f;
    }

    static void add(ClientLevel level, Vec3 at, Vec3 speed, ChargingBlock s, BlockMesh.Chip chip) {
        Minecraft mc = Minecraft.getInstance();
        // The same as the game does with its own particles.
        ParticleStatus amount = mc.options.particles().get();
        if (amount == ParticleStatus.MINIMAL || amount == ParticleStatus.DECREASED && level.random.nextInt(3) != 0)
            return;
        mc.particleEngine.add(new ChipParticle(level, at, speed, s, chip));
    }
}
