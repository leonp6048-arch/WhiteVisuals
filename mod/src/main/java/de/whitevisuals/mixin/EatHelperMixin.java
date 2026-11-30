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
        if (color == 0 || de.whitevisuals.InvStyle.eatHint(context, slot.x, slot.y, color)) return;
        float pulse = 0.55f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 220.0);
        context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (Math.round(pulse * 160) << 24) | color);
        context.fill(slot.x, slot.y + 15, slot.x + 16, slot.y + 16, 0xFF000000 | color);
    }
}
