package de.whitevisuals.mixin;

import de.whitevisuals.StatusBars;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leben, Hunger und Rüstung in eigenen Stilen (Modul „statusbars“); „vanilla“ lässt das Spiel zeichnen */
@Mixin(InGameHud.class)
abstract class StatusBarsMixin {
    @Inject(method = "renderHealthBar", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$health(DrawContext context, PlayerEntity player, int x, int y, int lines, int regenerating, float maxHealth,
                                     int lastHealth, int health, int absorption, boolean blinking, CallbackInfo info) {
        if (StatusBars.health(context, player, x, y, maxHealth, health, absorption)) info.cancel();
    }

    @Inject(method = "renderFood", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$food(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo info) {
        if (StatusBars.food(context, player, top, right)) info.cancel();
    }

    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private static void whitevisuals$armor(DrawContext context, PlayerEntity player, int i, int j, int k, int x, CallbackInfo info) {
        // gleiche Höhe wie im Spiel: über allen Herz-Reihen
        if (StatusBars.armor(context, player, i - (j - 1) * k - 10, x)) info.cancel();
    }
}
