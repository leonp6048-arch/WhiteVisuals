package de.whitevisuals.mixin;

import de.whitevisuals.HitFade;
import de.whitevisuals.Visuals;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Treffer-Farbe mit Übergang: statt „an“ für eine halbe Sekunde blendet die Tönung schnell ein und weich wieder aus.
 * Die Overlay-Textur hat dafür 8 Helligkeitsstufen (Visuals.hitColor), hier wird je Wesen die passende Zeile gewählt.
 */
@Mixin(LivingEntityRenderer.class)
abstract class HitColorMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void whitevisuals$hitFade(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo info) {
        ((HitFade) state).whitevisuals$setHitFade(Visuals.hitFade(entity));
    }

    @Inject(method = "getOverlay", at = @At("RETURN"), cancellable = true)
    private static void whitevisuals$overlay(LivingEntityRenderState state, float whiteOverlayProgress, CallbackInfoReturnable<Integer> info) {
        if (!Visuals.hitFadeOn()) return;
        float fade = ((HitFade) state).whitevisuals$hitFade();
        int row = fade <= 0.02f ? OverlayTexture.getV(false) : Math.max(0, Math.min(7, (int) Math.ceil(fade * 8) - 1));
        info.setReturnValue(OverlayTexture.packUv(OverlayTexture.getU(whiteOverlayProgress), row));
    }
}
