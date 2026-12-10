package de.whitevisuals.mixin;

import de.whitevisuals.Anim;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TAB-Spielerliste weich ein- und ausblenden: sie rollt von oben auf (Vorhang) und gleitet leicht nach unten,
 * beim Loslassen rollt sie wieder ein. Ruhend wird sie unverändert gezeichnet, der Text bleibt scharf.
 */
@Mixin(InGameHud.class)
abstract class TabListMixin {
    @Unique private static final Anim whitevisuals$tab = new Anim(240, 0, false);
    @Unique private boolean whitevisuals$clipped;

    /** Gedrückt hält sie offen; nach dem Loslassen bleibt sie sichtbar, bis das Einrollen fertig ist */
    @Redirect(method = "renderPlayerList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;isPressed()Z"))
    private boolean whitevisuals$held(KeyBinding key) {
        boolean pressed = key.isPressed();
        if (!de.whitevisuals.Visuals.tabAnimation()) return pressed; // Animationen: Tab-Liste ausgeschaltet
        whitevisuals$tab.target(pressed ? 1 : 0);
        return pressed || whitevisuals$tab.value() > 0.01f;
    }

    @Inject(method = "renderPlayerList", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/hud/PlayerListHud;render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V"))
    private void whitevisuals$before(DrawContext context, RenderTickCounter ticks, CallbackInfo info) {
        float offset = de.whitevisuals.Visuals.listOffset();
        float k = de.whitevisuals.Visuals.tabAnimation() ? whitevisuals$tab.value() : 1;
        whitevisuals$clipped = k < 0.999f || offset != 0;
        if (!whitevisuals$clipped) return;
        if (k >= 0.999f) { // nur verschoben
            context.enableScissor(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight());
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0, offset);
            return;
        }
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        context.enableScissor(0, 0, w, Math.max(1, Math.round(k * h * 0.8f)));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(0, -(1 - k) * 18 + offset);
    }

    @Inject(method = "renderPlayerList", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/gui/hud/PlayerListHud;render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V"))
    private void whitevisuals$after(DrawContext context, RenderTickCounter ticks, CallbackInfo info) {
        if (!whitevisuals$clipped) return;
        context.getMatrices().popMatrix();
        context.disableScissor();
    }
}
