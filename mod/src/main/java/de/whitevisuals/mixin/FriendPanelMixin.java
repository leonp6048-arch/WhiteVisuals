package de.whitevisuals.mixin;

import de.whitevisuals.Hud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Esc-Menü: rechts die Freunde mit Rüstung, Haupt- und Zweithand */
@Mixin(GameMenuScreen.class)
abstract class FriendPanelMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void whitevisuals$friends(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        Hud.friendsPanel(context);
    }
}
