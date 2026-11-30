package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shift über einer Shulker-Box: Vorschau aller Fächer statt des normalen Tooltips */
@Mixin(HandledScreen.class)
abstract class ShulkerPreviewMixin {
    @Shadow protected Slot focusedSlot;

    @Inject(method = "drawMouseoverTooltip", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$shulker(DrawContext context, int mouseX, int mouseY, CallbackInfo info) {
        if (focusedSlot != null && focusedSlot.hasStack() && Visuals.shulkerPreview(context, focusedSlot.getStack(), mouseX, mouseY)) info.cancel();
    }
}
