package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nur die eigenen Effekte: Explosions-, Totem- und Treffer-Partikel des Spiels weglassen, wenn WhiteVisuals sie ersetzt */
@Mixin(ParticleManager.class)
abstract class ParticleHideMixin {
    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hide(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> info) {
        if (Visuals.hideParticle(effect.getType())) info.setReturnValue(null);
    }

    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;I)V", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hideEmitter(Entity entity, ParticleEffect effect, int ticks, CallbackInfo info) {
        if (Visuals.hideParticle(effect.getType())) info.cancel();
    }

    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;)V", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hideEmitterShort(Entity entity, ParticleEffect effect, CallbackInfo info) {
        if (Visuals.hideParticle(effect.getType())) info.cancel();
    }
}
