package de.whitevisuals.mixin;

import de.whitevisuals.PotionGlitter;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glitzer über Tränken in jedem Feld (Inventar, Truhen, Schnellleiste): nach Anzahl und Haltbarkeitsbalken gezeichnet */
@Mixin(DrawContext.class)
abstract class PotionGlitterMixin {
    @Inject(method = "drawStackOverlay(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
    private void whitevisuals$glitter(TextRenderer font, ItemStack stack, int x, int y, String count, CallbackInfo info) {
        PotionGlitter.slot((DrawContext) (Object) this, stack, x, y);
    }
}
