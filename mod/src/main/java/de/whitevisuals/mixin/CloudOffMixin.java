package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimizations Ultra: keine Wolken (die Einstellung des Spielers bleibt gespeichert) */
@Mixin(GameOptions.class)
abstract class CloudOffMixin {
    @Inject(method = "getCloudRenderModeValue", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$clouds(CallbackInfoReturnable<CloudRenderMode> info) {
        if (Visuals.optimizeLevel() >= 3 || Visuals.cloudsRemoved()) info.setReturnValue(CloudRenderMode.OFF);
    }
}
