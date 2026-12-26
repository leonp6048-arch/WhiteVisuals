package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullbright: Umgebungslicht der Lichttabelle auf Weiß */
@Mixin(net.minecraft.client.renderer.LightmapRenderStateExtractor.class)
abstract class LightMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void nightclient$bright(net.minecraft.client.renderer.state.LightmapRenderState state, float delta, CallbackInfo info) {
        if (!Lite.INSTANCE.on("fullbright")) return;
        state.ambientColor = net.minecraft.client.renderer.LightmapRenderStateExtractor.WHITE;
        state.brightness = 1;
        state.darknessEffectScale = 0;
    }
}
