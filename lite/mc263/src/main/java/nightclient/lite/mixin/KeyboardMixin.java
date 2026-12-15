package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void nightclient$key(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo info) {
        var client = net.minecraft.client.Minecraft.getInstance();
        if (action == 1 && client.gui.screen() == null && client.player != null && Lite.INSTANCE.key(com.mojang.blaze3d.platform.InputConstants.getKey(event).getValue())) info.cancel();
    }
}
