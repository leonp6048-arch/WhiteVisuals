package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eat Helper: passendes Essen im Inventar leuchtet farbig hinter dem Gegenstand */
@Mixin(HandledScreen.class)
abstract class EatHelperMixin {
    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void whitevisuals$eat(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo info) {
        int color = Visuals.eatHint(slot.getStack());
        if (color != 0) Visuals.eatMark(context, slot.x - 0.5f, slot.y - 0.5f, 17, color);
    }
}
