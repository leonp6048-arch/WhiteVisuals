package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire: Das Feuer auf dem Bildschirm sitzt tiefer. */
@Mixin(InGameOverlayRenderer.class)
abstract class OverlayMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private static void whitevisuals$lower(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo info) {
        // Clean Screen: gar kein Feuer (Abbruch hier überspringt auch den RETURN-Teil)
        if (Visuals.noFire()) {
            info.cancel();
            return;
        }
        matrices.push();
        matrices.translate(0f, -Visuals.fireOffset(), 0f);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"))
    private static void whitevisuals$restore(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo info) {
        matrices.pop();
    }
}
