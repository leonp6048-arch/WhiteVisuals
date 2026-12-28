package de.whitevisuals.mixin;

import de.whitevisuals.Stats;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CPS: Mausklicks im Spiel zählen (nur zählen, nichts verändern) */
@Mixin(Mouse.class)
abstract class MouseClickMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$click(long window, MouseInput input, int action, CallbackInfo info) {
        if (action == 1 && MinecraftClient.getInstance().currentScreen == null) Stats.click(input.button());
        if (action == 1) de.whitevisuals.Visuals.keySound(true, input.button());
        if (action == 1 && de.whitevisuals.Swaps.openWheel(de.whitevisuals.Keys.mouse(input.button()))) info.cancel();
    }
}
