package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aspect Ratio (Welt gestreckt wie bei 4:3) und Render Tweaks (kein Wackeln bei Schaden) */
@Mixin(GameRenderer.class)
abstract class ProjectionMixin {
    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
    private void whitevisuals$aspect(float fov, CallbackInfoReturnable<Matrix4f> info) {
        float stretch = Visuals.stretch();
        if (stretch != 1) info.getReturnValue().m00(info.getReturnValue().m00() * stretch);
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hurtCam(MatrixStack matrices, float tickProgress, CallbackInfo info) {
        if (Visuals.hurtStrength() <= 0) info.cancel();
    }

    /** No Overlay: Verzerrung durch Übelkeit (der Trank wirkt weiter, nur das Bild wackelt nicht) */
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderWorld", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;getEffectFadeFactor(Lnet/minecraft/registry/entry/RegistryEntry;F)F"))
    private float whitevisuals$nausea(float fade) {
        return Visuals.noOverlay("nausea") ? 0 : fade;
    }

    /** No Overlay: Verzerrung im Netherportal */
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderWorld", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;nauseaIntensity:F"))
    private float whitevisuals$portalNow(float intensity) {
        return Visuals.noOverlay("portal") ? 0 : intensity;
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderWorld", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;lastNauseaIntensity:F"))
    private float whitevisuals$portalBefore(float intensity) {
        return Visuals.noOverlay("portal") ? 0 : intensity;
    }

    /** No Hurt Cam mit Stärke: alle Drehungen des Wackelns gleich verkleinert (die Hin- und Rückdrehung heben sich weiter auf) */
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "tiltViewWhenHurt", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/math/RotationAxis;rotationDegrees(F)Lorg/joml/Quaternionf;"))
    private float whitevisuals$hurtStrength(float degrees) {
        return degrees * Visuals.hurtStrength();
    }
}
