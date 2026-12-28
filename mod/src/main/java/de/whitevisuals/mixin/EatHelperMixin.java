package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eat Helper, Auction Helper und Item Color: Farbe hinter dem Gegenstand im Inventar */
@Mixin(HandledScreen.class)
abstract class EatHelperMixin {
    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void whitevisuals$eat(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo info) {
        Visuals.slotMark(context, slot.getStack(), slot, slot.x, slot.y);
    }
}
