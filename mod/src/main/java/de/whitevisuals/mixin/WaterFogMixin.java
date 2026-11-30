package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.WaterFogModifier;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Klares Wasser: unter Wasser reicht die Sicht bis zur normalen Sichtweite */
@Mixin(WaterFogModifier.class)
abstract class WaterFogMixin {
    @Inject(method = "applyStartEndModifier", at = @At("TAIL"))
    private void whitevisuals$clear(FogData data, Camera camera, ClientWorld world, float viewDistance, RenderTickCounter counter, CallbackInfo info) {
        if (!Visuals.clearWater()) return;
        data.environmentalStart = data.renderDistanceStart;
        data.environmentalEnd = data.renderDistanceEnd;
    }
}
