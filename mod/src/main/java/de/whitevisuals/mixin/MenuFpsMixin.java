package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.option.InactivityFpsLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Design „FPS in Menüs“: offene Menüs brauchen keine 400 Bilder, das schont die Grafikkarte; im Spiel gilt weiter die Grenze von Minecraft */
@Mixin(InactivityFpsLimiter.class)
abstract class MenuFpsMixin {
    @Inject(method = "update", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$menuFps(CallbackInfoReturnable<Integer> info) {
        int limit = Visuals.menuFps();
        if (limit > 0 && limit < info.getReturnValueI()) info.setReturnValue(limit);
    }
}
