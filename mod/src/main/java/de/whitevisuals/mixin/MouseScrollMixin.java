package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mausrad während des Zooms: Zoomstufe statt Schnellleiste */
@Mixin(Mouse.class)
abstract class MouseScrollMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$zoomScroll(long window, double horizontal, double vertical, CallbackInfo info) {
        if (MinecraftClient.getInstance().currentScreen == null && Visuals.scrollZoom(vertical)) info.cancel();
    }
}
