package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nach jedem Schlag ins Leere oder auf ein Wesen senkt Minecraft den Gegenstand ab (Abklingzeit) und hebt ihn wieder.
 * Zusammen mit einem eigenen Schwung-Stil wirkt das schief; beim Abbauen gibt es diese Senke nicht, darum sah es dort gut aus.
 * Mit Swing-Animationen bleibt der Gegenstand oben. Das Wechseln von Gegenständen animiert weiter normal.
 */
@Mixin(HeldItemRenderer.class)
abstract class EquipDipMixin {
    @Redirect(method = "updateHeldItems", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;getHandEquippingProgress(F)F"))
    private float whitevisuals$noDip(ClientPlayerEntity player, float tickProgress) {
        return Visuals.swingStyle() != null || Visuals.itemSwap() ? 1f : player.getHandEquippingProgress(tickProgress);
    }

    /** Blöcke setzen: mit View Model oder eigenem Schwung nur der Schwung, nicht zusätzlich das Absenken der Hand */
    @Inject(method = "resetEquipProgress", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$placeSwing(Hand hand, CallbackInfo info) {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (player != null && player.getStackInHand(hand).getItem() instanceof net.minecraft.item.BlockItem
            && (Visuals.viewmodel() != null || Visuals.swingStyle() != null)) info.cancel();
    }
}
