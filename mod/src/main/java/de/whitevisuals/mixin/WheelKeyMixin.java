package de.whitevisuals.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swap Wheel: seine Taste öffnet das Rad sofort, noch vor dem Spiel */
@Mixin(Keyboard.class)
abstract class WheelKeyMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$key(long window, int action, KeyInput input, CallbackInfo info) {
        if (action == 1 && de.whitevisuals.Swaps.openWheel(input.key())) info.cancel();
    }
}
