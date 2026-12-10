package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.StyleSpriteSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Eigene Schrift: die Standardschrift des Spiels wird durch die Schrift von WhiteVisuals in gleicher Größe ersetzt */
@Mixin(TextRenderer.class)
abstract class CustomFontMixin {
    @ModifyVariable(method = "getGlyphs", at = @At("HEAD"), argsOnly = true)
    private StyleSpriteSource whitevisuals$font(StyleSpriteSource source) {
        return StyleSpriteSource.DEFAULT.equals(source) ? Visuals.customFont(source) : source;
    }
}
