package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.MinecraftClient.class)
abstract class TickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void nightclient$tick(CallbackInfo info) {
        nightclient.lite.Bridge.tick();
    }
}
