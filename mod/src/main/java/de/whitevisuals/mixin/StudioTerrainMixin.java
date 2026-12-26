package de.whitevisuals.mixin;

import de.whitevisuals.PreviewCam;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.render.BlockRenderLayerGroup;
import net.minecraft.client.render.SectionRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bühne der Vorschau: Wasser und Glas der Welt nicht davor zeichnen. Vor Sodium, das an derselben Stelle übernimmt */
@Mixin(value = SectionRenderState.class, priority = 500)
abstract class StudioTerrainMixin {
    @Inject(method = "renderSection", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$studio(BlockRenderLayerGroup group, GpuSampler sampler, CallbackInfo info) {
        if (group != BlockRenderLayerGroup.OPAQUE && PreviewCam.studio() > 0.5f) info.cancel();
    }
}
