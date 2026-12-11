package de.whitevisuals.mixin;

import de.whitevisuals.StatusBars;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.bar.ExperienceBar;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Erfahrungsleiste in eigenen Stilen (Modul „statusbars“, Einstellung „xp“) */
@Mixin(ExperienceBar.class)
abstract class XpBarMixin {
    @Inject(method = "renderBar", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$xp(DrawContext context, RenderTickCounter ticks, CallbackInfo info) {
        var player = MinecraftClient.getInstance().player;
        if (player != null && StatusBars.xp(context, player)) info.cancel();
    }
}
