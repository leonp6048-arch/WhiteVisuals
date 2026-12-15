package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.gui.Hud.class)
abstract class HudMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void nightclient$hud(net.minecraft.client.gui.GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker delta, CallbackInfo info) {
        var hud = (net.minecraft.client.gui.Hud) (Object) this;
        if (hud.isHidden() || hud.getDebugOverlay().showDebugScreen() || net.minecraft.client.Minecraft.getInstance().player == null) return;
        nightclient.lite.Bridge.pixels(graphics, Lite.INSTANCE::hud);
    }
}
