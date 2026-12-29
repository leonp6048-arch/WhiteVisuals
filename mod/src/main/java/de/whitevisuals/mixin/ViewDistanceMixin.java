package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimizations „Sichtweite höchstens“: gezeichnet werden nur so viele Chunks; die Einstellung von Minecraft bleibt unverändert */
@Mixin(GameOptions.class)
abstract class ViewDistanceMixin {
    @Inject(method = "getClampedViewDistance", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$view(CallbackInfoReturnable<Integer> info) {
        int limit = Visuals.viewLimit();
        if (limit > 0 && limit < info.getReturnValueI()) info.setReturnValue(limit);
    }
}
