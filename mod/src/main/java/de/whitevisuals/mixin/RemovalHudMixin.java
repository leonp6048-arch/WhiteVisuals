package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removals: Scoreboard, Vignette und Titel ausblenden (nur Anzeige) */
@Mixin(InGameHud.class)
abstract class RemovalHudMixin {
    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$scoreboard(DrawContext context, RenderTickCounter counter, CallbackInfo info) {
        if (Visuals.removed("scoreboard")) info.cancel();
    }

    @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$vignette(DrawContext context, Entity entity, CallbackInfo info) {
        if (Visuals.removed("vignette")) info.cancel();
    }

    @Inject(method = "renderTitleAndSubtitle", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$title(DrawContext context, RenderTickCounter counter, CallbackInfo info) {
        if (Visuals.removed("titles")) info.cancel();
    }
}
