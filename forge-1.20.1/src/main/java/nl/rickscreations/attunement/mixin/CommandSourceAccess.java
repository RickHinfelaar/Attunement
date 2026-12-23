package nl.rickscreations.attunement.mixin;

import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Tells whether a command runs without answers, which is how functions run. */
@Mixin(CommandSourceStack.class)
public interface CommandSourceAccess {
    @Accessor("silent")
    boolean attunement$silent();
}
