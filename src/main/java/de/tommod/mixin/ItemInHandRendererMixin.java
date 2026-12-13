package de.tommod.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import de.tommod.CleanerHit;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Cleaner Hit: die Waffe sackt nach dem Schlag nicht nach unten. */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    // Der vierte float-Parameter ist die "Absenk"-Animation.
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float tommod$cleanerHit(float equipProgress,
                                    @Local(argsOnly = true) AbstractClientPlayer player,
                                    @Local(argsOnly = true) InteractionHand hand,
                                    @Local(argsOnly = true) ItemStack stack) {
        // Passt nur zum Item in der Hand, damit das Wegstecken normal aussieht.
        if (CleanerHit.isEnabled() && hand == InteractionHand.MAIN_HAND
                && ItemStack.matches(stack, player.getMainHandItem())) {
            return 0;
        }
        return equipProgress;
    }
}
