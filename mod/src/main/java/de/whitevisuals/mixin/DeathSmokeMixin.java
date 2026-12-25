package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Kill-Effekt zeichnet die Gestalt selbst: die Rauchwolke des Spiels verdeckte sie sonst */
@Mixin(LivingEntity.class)
abstract class DeathSmokeMixin {
    @Inject(method = "addDeathParticles", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$smoke(CallbackInfo info) {
        if (Visuals.fallen((LivingEntity) (Object) this)) info.cancel();
    }
}
