package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.gui.hud.InGameHud.class)
abstract class HudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void nightclient$hud(net.minecraft.client.util.math.MatrixStack matrices, float delta, CallbackInfo info) {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.options.hudHidden || client.options.debugEnabled || client.player == null) return;
        nightclient.lite.Bridge.pixels(Lite.INSTANCE::hud);
    }
}
