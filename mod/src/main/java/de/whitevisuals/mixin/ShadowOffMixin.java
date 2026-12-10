package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimizations Mittel/Ultra: keine runden Schatten unter Wesen */
@Mixin(EntityRenderer.class)
abstract class ShadowOffMixin {
    @Inject(method = "getShadowRadius", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$shadow(CallbackInfoReturnable<Float> info) {
        if (Visuals.optimizeLevel() >= 2 || Visuals.removed("shadows")) info.setReturnValue(0f);
    }
}
