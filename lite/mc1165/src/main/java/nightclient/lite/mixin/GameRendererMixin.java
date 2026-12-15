package nightclient.lite.mixin;

import nightclient.lite.Lite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.render.GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void nightclient$zoom(net.minecraft.client.render.Camera camera, float delta, boolean changing, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Double> info) {
        if (changing) info.setReturnValue((double) Lite.INSTANCE.fov(info.getReturnValue().floatValue())); // nur die Welt, nicht die Hand
    }

    @Inject(method = "bobViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void nightclient$calm(net.minecraft.client.util.math.MatrixStack matrices, float delta, CallbackInfo info) {
        if (Lite.INSTANCE.on("nohurtcam")) info.cancel();
    }
}
