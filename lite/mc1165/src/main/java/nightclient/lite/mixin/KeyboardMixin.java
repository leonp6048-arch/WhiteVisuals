package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.Keyboard.class)
abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void nightclient$key(long window, int key, int scan, int action, int modifiers, CallbackInfo info) {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (action == 1 && client.currentScreen == null && client.player != null && Lite.INSTANCE.key(key)) info.cancel();
    }
}
