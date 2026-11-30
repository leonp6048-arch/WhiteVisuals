package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Item Physics: Gegenstände liegen flach auf dem Boden, in zufälliger Drehung, statt zu schweben und zu kreisen */
@Mixin(ItemEntityRenderer.class)
abstract class ItemPhysicsMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;"
        + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
        + "Lnet/minecraft/client/render/state/CameraRenderState;)V";

    @Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V"))
    private void whitevisuals$lie(MatrixStack matrices, float x, float y, float z,
            ItemEntityRenderState state, MatrixStack same, OrderedRenderCommandQueue queue, CameraRenderState camera) {
        matrices.translate(x, Visuals.itemPhysics() ? 0.03f : y, z);
    }

    @Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;multiply(Lorg/joml/Quaternionfc;)V"))
    private void whitevisuals$flat(MatrixStack matrices, Quaternionfc rotation,
            ItemEntityRenderState state, MatrixStack same, OrderedRenderCommandQueue queue, CameraRenderState camera) {
        if (!Visuals.itemPhysics()) {
            matrices.multiply(rotation);
            return;
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(state.uniqueOffset * 6.2831855f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
    }
}
