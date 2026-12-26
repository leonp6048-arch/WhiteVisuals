package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimizations Ultra: Kisten, Schilder, Banner usw. nur bis 32 Blöcke zeichnen */
@Mixin(BlockEntityRenderManager.class)
abstract class BlockEntityDistanceMixin {
    @Shadow private Vec3d cameraPos;

    @Inject(method = "getRenderState", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$distance(BlockEntity entity, float tickProgress, ModelCommandRenderer.CrumblingOverlayCommand crumbling, CallbackInfoReturnable<Object> info) {
        if (de.whitevisuals.PreviewCam.studio() > 0.5f || Visuals.optimizeLevel() >= 3 && cameraPos != null && entity.getPos().getSquaredDistance(cameraPos) > 32 * 32) info.setReturnValue(null);
    }
}
