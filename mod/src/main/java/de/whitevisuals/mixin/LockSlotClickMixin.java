package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Slot-Sperre im Inventar: Q über einem gesperrten Platz der Schnellleiste wirft nichts weg; im PvP kein Klick auf eine Anarchie im Server-Menü */
@Mixin(ClientPlayerInteractionManager.class)
abstract class LockSlotClickMixin {
    @Inject(method = "clickSlot(IIILnet/minecraft/screen/slot/SlotActionType;Lnet/minecraft/entity/player/PlayerEntity;)V", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$lock(int syncId, int slotId, int button, SlotActionType action, PlayerEntity player, CallbackInfo info) {
        if (slotId < 0 || slotId >= player.currentScreenHandler.slots.size()) return;
        Slot slot = player.currentScreenHandler.slots.get(slotId);
        if (!(slot.inventory instanceof PlayerInventory) && de.whitevisuals.PvpGuard.blocks(slot.getStack())) {
            info.cancel();
            return;
        }
        if (action != SlotActionType.THROW) return;
        if (slot.inventory instanceof PlayerInventory && slot.getIndex() < 9 && Visuals.lockedSlot(slot.getIndex())) info.cancel();
    }
}
