package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Himmelsfarbe (Modul „sky“) und „No Sky“: Sonne, Mond, Sterne und Abendrot einzeln aus */
@Mixin(SkyRendering.class)
abstract class SkyRenderingMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void whitevisuals$sky(ClientWorld world, float tickProgress, Camera camera, SkyRenderState state, CallbackInfo info) {
        Visuals.updateSun(state.sunAngle);
        state.skyColor = Visuals.sky(state.skyColor);
        if (Visuals.noSky("sunset")) state.sunriseAndSunsetColor = 0;
    }

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$sun(float alpha, MatrixStack matrices, CallbackInfo info) {
        if (Visuals.noSky("sun")) info.cancel();
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$moon(MoonPhase phase, float alpha, MatrixStack matrices, CallbackInfo info) {
        if (Visuals.noSky("moon")) info.cancel();
    }

    @Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$stars(float brightness, MatrixStack matrices, CallbackInfo info) {
        if (Visuals.noSky("stars")) info.cancel();
    }

    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$glow(MatrixStack matrices, float angle, int color, CallbackInfo info) {
        if (Visuals.noSky("sunset")) info.cancel();
    }
}
