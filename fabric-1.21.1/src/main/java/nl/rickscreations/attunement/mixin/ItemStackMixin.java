package nl.rickscreations.attunement.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import nl.rickscreations.attunement.event.ItemUse;
import org.spongepowered.asm.mixin.Mixin;

/** Tells which blocks an item placed or changed, and who did it. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult attunement$use(UseOnContext context, Operation<InteractionResult> original) {
        return ItemUse.watch(context, () -> original.call(context));
    }
}
