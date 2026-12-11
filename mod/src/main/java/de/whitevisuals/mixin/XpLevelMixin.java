package de.whitevisuals.mixin;

import de.whitevisuals.StatusBars;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.hud.bar.Bar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Stufe über der Erfahrungsleiste: klar, mit Rand oder ausgeblendet (Modul „statusbars“, Einstellung „level“) */
@Mixin(InGameHud.class)
abstract class XpLevelMixin {
    @Redirect(method = "renderMainHud", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/hud/bar/Bar;drawExperienceLevel(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;I)V"))
    private void whitevisuals$level(DrawContext context, TextRenderer font, int level) {
        if (!StatusBars.level(context, level)) Bar.drawExperienceLevel(context, font, level);
    }
}
