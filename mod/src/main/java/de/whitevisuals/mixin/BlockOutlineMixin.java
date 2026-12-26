package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mit „Block-Rahmen“ zeichnet WorldFx den Rahmen; der schwarze des Spiels entfällt */
@Mixin(WorldRenderer.class)
abstract class BlockOutlineMixin {
    @Inject(method = "renderTargetBlockOutline", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$outline(VertexConsumerProvider.Immediate consumers, MatrixStack matrices, boolean translucent, WorldRenderState state, CallbackInfo info) {
        if (Visuals.blockOutline() || de.whitevisuals.PreviewCam.studio() > 0.5f) info.cancel();
    }
}
