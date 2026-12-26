package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.Minecraft.class)
abstract class TickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void nightclient$sprint(CallbackInfo info) {
        var client = (net.minecraft.client.Minecraft) (Object) this;
        if (client.player != null && client.gui.screen() == null && Lite.INSTANCE.on("sprint")) client.options.keySprint.setDown(true);
        nightclient.lite.Bridge.tick();
    }
}
