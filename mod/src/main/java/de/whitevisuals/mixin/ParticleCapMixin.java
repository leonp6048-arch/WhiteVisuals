package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optimizations Mittel/Ultra: nur ein Teil der Spiel-Partikel wird erzeugt (Hälfte bzw. Viertel) */
@Mixin(ParticleManager.class)
abstract class ParticleCapMixin {
    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$cap(Particle particle, CallbackInfo info) {
        if (Visuals.dropParticle()) info.cancel();
        // Removals: Abbau-Partikel und Rauch
        else if (particle instanceof net.minecraft.client.particle.BlockDustParticle && Visuals.removed("breakparticles")) info.cancel();
        else if ((particle instanceof net.minecraft.client.particle.FireSmokeParticle || particle instanceof net.minecraft.client.particle.CampfireSmokeParticle
            || particle instanceof net.minecraft.client.particle.WhiteSmokeParticle || particle instanceof net.minecraft.client.particle.ExplosionSmokeParticle)
            && Visuals.removed("smoke")) info.cancel();
    }
}
