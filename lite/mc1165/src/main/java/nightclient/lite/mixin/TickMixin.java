package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.MinecraftClient.class)
abstract class TickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void nightclient$sprint(CallbackInfo info) {
        net.minecraft.client.MinecraftClient client = (net.minecraft.client.MinecraftClient) (Object) this;
        if (client.player != null && client.currentScreen == null && Lite.INSTANCE.on("sprint")) client.options.keySprint.setPressed(true);
        nightclient.lite.Bridge.tick();
    }
}
