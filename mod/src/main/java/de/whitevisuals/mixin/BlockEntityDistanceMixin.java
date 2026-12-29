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
    @Shadow private java.util.Map<net.minecraft.block.entity.BlockEntityType<?>, net.minecraft.client.render.block.entity.BlockEntityRenderer<?, ?>> renderers;

    private net.minecraft.client.render.block.entity.BlockEntityRenderer<?, ?> renderer(BlockEntity entity) {
        return renderers.get(entity.getType());
    }

    @Inject(method = "getRenderState", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$distance(BlockEntity entity, float tickProgress, ModelCommandRenderer.CrumblingOverlayCommand crumbling, CallbackInfoReturnable<Object> info) {
        if (de.whitevisuals.PreviewCam.studio() > 0.5f || Visuals.optimizeLevel() >= 3 && cameraPos != null && entity.getPos().getSquaredDistance(cameraPos) > 32 * 32) info.setReturnValue(null);
        else if (cameraPos != null && !(renderer(entity) instanceof net.minecraft.client.render.block.entity.BlockEntityRenderer<?, ?> renderer && renderer.rendersOutsideBoundingBox())
            && de.whitevisuals.Occlusion.hides(entity, cameraPos)) info.setReturnValue(null);
    }
}
