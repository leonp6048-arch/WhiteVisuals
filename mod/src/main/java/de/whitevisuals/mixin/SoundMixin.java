package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sound Controller: Lautstärke für Explosionen, Treffer und Schritte */
@Mixin(SoundSystem.class)
abstract class SoundMixin {
    @Inject(method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$volume(SoundInstance sound, CallbackInfoReturnable<Float> info) {
        float factor = Visuals.soundFactor(sound.getId().getPath());
        if (factor != 1) info.setReturnValue(info.getReturnValue() * factor);
    }
}
