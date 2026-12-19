package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hold My Items leitet den Aufruf von renderFirstPersonItem in renderItem auf seine eigene Darstellung um (@Redirect) und
 * zeichnet dann immer seine Hände. Ist das Modul aus, rufen wir hier die Methode des Spiels direkt auf: HMI ist sofort aus,
 * ohne Neustart. WrapOperation legt sich um die Umleitung (MixinExtras), ohne HMI ist es ein gewöhnlicher Aufruf.
 */
@Mixin(HeldItemRenderer.class)
abstract class HmiSwitchMixin {
    @Invoker("renderFirstPersonItem")
    abstract void whitevisuals$vanilla(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing,
        ItemStack item, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light);

    @WrapOperation(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V"))
    private void whitevisuals$hmi(HeldItemRenderer self, AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing,
            ItemStack item, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Operation<Void> original) {
        if (de.whitevisuals.Visuals.hmiOff()) whitevisuals$vanilla(player, tickProgress, pitch, hand, swing, item, equip, matrices, queue, light);
        else { // Hände von Hold My Items: eigene Lage und Größe aus Realistic Hands
            matrices.push();
            net.minecraft.util.Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            de.whitevisuals.Visuals.handPose(matrices, arm == net.minecraft.util.Arm.RIGHT ? 1 : -1);
            original.call(self, player, tickProgress, pitch, hand, swing, item, equip, matrices, queue, light);
            matrices.pop();
        }
    }
}
