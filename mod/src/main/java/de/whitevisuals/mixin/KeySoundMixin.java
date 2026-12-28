package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tastenklänge: jeder Tastendruck klingt wie eine mechanische Tastatur (nur Klang, ändert nichts) */
@Mixin(Keyboard.class)
abstract class KeySoundMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$key(long window, int action, KeyInput input, CallbackInfo info) {
        if (action == 1) Visuals.keySound(false, input.key());
        if (action == 1 && de.whitevisuals.Swaps.openWheel(input.key())) info.cancel();
    }
}
