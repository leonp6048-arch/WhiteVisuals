package de.whitevisuals.mixin;

import de.whitevisuals.FreeLook;
import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mausbewegung der eigenen Figur: beim Zoomen ruhiger, bei Free Look nur für die Kamera */
@Mixin(Entity.class)
abstract class LookMixin {
    @ModifyVariable(method = "changeLookDirection", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private double whitevisuals$zoomX(double dx) {
        return (Object) this == MinecraftClient.getInstance().player ? dx * Visuals.lookFactor() : dx;
    }

    @ModifyVariable(method = "changeLookDirection", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double whitevisuals$zoomY(double dy) {
        return (Object) this == MinecraftClient.getInstance().player ? dy * Visuals.lookFactor() : dy;
    }

    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$freeLook(double dx, double dy, CallbackInfo info) {
        if ((Object) this == MinecraftClient.getInstance().player && FreeLook.look(dx, dy)) info.cancel();
    }
}
