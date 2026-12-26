package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clean Screen und No Overlay: Kürbis, Fernrohr, Netherportal, Übelkeit, Pulverschnee */
@Mixin(InGameHud.class)
abstract class InGameHudMixin {
    /** Eigene Ladebildschirme decken alles ab: kein HUD (Leben, Schnellleiste, Gegenstandsname) darüber */
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$loading(DrawContext context, net.minecraft.client.render.RenderTickCounter counter, CallbackInfo info) {
        var screen = net.minecraft.client.MinecraftClient.getInstance().currentScreen;
        if (screen != null && de.whitevisuals.Loading.handles(screen) || de.whitevisuals.PreviewCam.studio() > 0.5f) info.cancel(); // Bühne der Vorschau ohne Hotbar
    }

    /** Verzauberungs-Anzeige mit eigenem Namen: der des Spiels stünde mitten darin */
    @Inject(method = "renderHeldItemTooltip", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$itemName(DrawContext context, CallbackInfo info) {
        if (de.whitevisuals.Hud.enchantTitle()) info.cancel();
    }

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$effects(DrawContext context, net.minecraft.client.render.RenderTickCounter counter, CallbackInfo info) {
        if (de.whitevisuals.Hud.ownEffects()) info.cancel();
    }

    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$pumpkin(DrawContext context, Identifier texture, float opacity, CallbackInfo info) {
        if (texture.getPath().contains("powder_snow") && Visuals.noOverlay("powdersnow")) info.cancel();
    }

    @Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$spyglass(DrawContext context, float scale, CallbackInfo info) {
        if (Visuals.noOverlay("spyglass")) info.cancel();
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$portal(DrawContext context, float strength, CallbackInfo info) {
        if (Visuals.noOverlay("portal")) info.cancel();
    }

    @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$nausea(DrawContext context, float strength, CallbackInfo info) {
        if (Visuals.noOverlay("nausea")) info.cancel();
    }
}
