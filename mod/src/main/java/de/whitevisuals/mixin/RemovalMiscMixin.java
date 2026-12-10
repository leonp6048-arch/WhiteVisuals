package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removals: das große Totem, das beim Pop durchs Bild fliegt */
@Mixin(GameRenderer.class)
abstract class RemovalMiscMixin {
    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$totem(ItemStack stack, CallbackInfo info) {
        if (stack.isOf(Items.TOTEM_OF_UNDYING) && Visuals.removed("totem")) info.cancel();
    }
}
