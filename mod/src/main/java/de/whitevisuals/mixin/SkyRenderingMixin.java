package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRendering.class)
abstract class SkyRenderingMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void whitevisuals$sky(ClientWorld world, float tickProgress, Camera camera, SkyRenderState state, CallbackInfo info) {
        state.skyColor = Visuals.sky(state.skyColor);
    }
}
