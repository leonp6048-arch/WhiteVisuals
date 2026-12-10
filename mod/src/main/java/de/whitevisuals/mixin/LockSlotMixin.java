package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slot-Sperre: gesperrte Plätze der Schnellleiste lassen sich nicht mit Q wegwerfen */
@Mixin(ClientPlayerEntity.class)
abstract class LockSlotMixin {
    @Inject(method = "dropSelectedItem(Z)Z", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$lock(boolean entireStack, CallbackInfoReturnable<Boolean> info) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        if (Visuals.lockedSlot(self.getInventory().getSelectedSlot())) info.setReturnValue(false);
    }
}
