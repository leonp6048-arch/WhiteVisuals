package de.whitevisuals.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.Splash;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Startbildschirm (Mojang Studios) im WhiteVisuals-Stil. Nur Farbe, Logo und Leiste werden ersetzt: Ein-/Ausblenden,
 * Fortschritt und das Ende des Ladens bleiben die des Spiels.
 */
@Mixin(SplashOverlay.class)
abstract class SplashMixin {
    @Shadow private float progress;

    /** Hintergrund (Mojang-Rot oder Schwarz) → fast schwarz */
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
    private int whitevisuals$background(IntSupplier brand) {
        return Splash.BLACK;
    }

    /** Mojang-Logo (zwei Hälften) → Sterne und Saturn-Wortmarke, einmal je Bild */
    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V"))
    private void whitevisuals$logo(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                   int width, int height, int regionWidth, int regionHeight, int textureWidth, int textureHeight, int color) {
        if (v == 0) Splash.logo(context, (color >>> 24) / 255f);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screen/SplashOverlay;renderProgressBar(Lnet/minecraft/client/gui/DrawContext;IIIIF)V"))
    private void whitevisuals$bar(SplashOverlay self, DrawContext context, int minX, int minY, int maxX, int maxY, float opacity) {
        Splash.bar(context, progress, opacity);
    }
}
