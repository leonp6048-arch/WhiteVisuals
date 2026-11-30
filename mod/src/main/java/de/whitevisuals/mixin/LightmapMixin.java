package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LightmapTextureManager.class)
abstract class LightmapMixin {
    // Zweiter Double.floatValue()-Aufruf in update(): der Helligkeitsregler
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", ordinal = 1))
    private float whitevisuals$gamma(Double value) {
        return Visuals.gamma(value.floatValue());
    }
}
