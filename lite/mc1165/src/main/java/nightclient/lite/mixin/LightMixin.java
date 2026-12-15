package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullbright: nur für die Berechnung der Lichttabelle hell, die Einstellung des Spielers bleibt unberührt */
@Mixin(net.minecraft.client.render.LightmapTextureManager.class)
abstract class LightMixin {
    @org.spongepowered.asm.mixin.Unique private double nightclient$gamma = Double.NaN;

    @Inject(method = "update", at = @At("HEAD"))
    private void nightclient$bright(float delta, CallbackInfo info) {
        if (!Lite.INSTANCE.on("fullbright")) return;
        net.minecraft.client.option.GameOptions options = net.minecraft.client.MinecraftClient.getInstance().options;
        nightclient$gamma = options.gamma;
        options.gamma = 16;
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void nightclient$restore(float delta, CallbackInfo info) {
        if (Double.isNaN(nightclient$gamma)) return;
        net.minecraft.client.MinecraftClient.getInstance().options.gamma = nightclient$gamma;
        nightclient$gamma = Double.NaN;
    }
}
