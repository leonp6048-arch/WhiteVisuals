package de.whitevisuals.mixin;

import de.whitevisuals.HandModel;
import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ich-Ansicht: statt des eckigen Arms die realistische Hand (HandModel) */
@Mixin(PlayerEntityRenderer.class)
abstract class RealHandMixin {
    @Inject(method = "renderArm", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hand(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo info) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!Visuals.realHands() || client.player == null) return;
        PlayerEntityModel model = (PlayerEntityModel) ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
        boolean right = arm == model.rightArm;
        arm.resetTransform();
        arm.roll = right ? 0.1f : -0.1f;
        matrices.push();
        arm.applyTransform(matrices);
        boolean main = (client.player.getMainArm() == Arm.RIGHT) == right;
        boolean grip = !(main ? client.player.getMainHandStack() : client.player.getOffHandStack()).isEmpty();
        boolean slim = client.player.getSkin().model() == net.minecraft.entity.player.PlayerSkinType.SLIM;
        HandModel.render(matrices, queue, light, skin, right, slim, grip);
        matrices.pop();
        info.cancel();
    }
}
