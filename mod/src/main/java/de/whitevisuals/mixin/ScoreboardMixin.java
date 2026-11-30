package de.whitevisuals.mixin;

import de.whitevisuals.Hud;
import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigene Scoreboard-Seitenleiste im Glas-Stil */
@Mixin(InGameHud.class)
abstract class ScoreboardMixin {
    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
        at = @At("HEAD"), cancellable = true)
    private void whitevisuals$sidebar(DrawContext context, ScoreboardObjective objective, CallbackInfo info) {
        if (!Visuals.scoreboard()) return;
        Hud.scoreboard(context, objective);
        info.cancel();
    }
}
