package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WeatherRendering;
import net.minecraft.client.render.state.WeatherRenderState;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removals: Regen und Schnee nicht zeichnen (Geräusche bleiben, das Wetter selbst auch) */
@Mixin(WeatherRendering.class)
abstract class RemovalWorldMixin {
    @Inject(method = "renderPrecipitation", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$rain(VertexConsumerProvider consumers, Vec3d camera, WeatherRenderState state, CallbackInfo info) {
        if (Visuals.removed("rain") || Visuals.customWeather()) info.cancel(); // eigenes Wetter ersetzt den Niederschlag des Spiels
    }
}
