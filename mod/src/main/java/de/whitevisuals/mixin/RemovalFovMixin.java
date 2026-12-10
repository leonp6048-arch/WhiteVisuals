package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Removals: kein dynamisches Sichtfeld (Sprinten, Tempo, Bogen ändern das Sichtfeld nicht) */
@Mixin(AbstractClientPlayerEntity.class)
abstract class RemovalFovMixin {
    @Inject(method = "getFovMultiplier", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$fov(boolean firstPerson, float effectScale, CallbackInfoReturnable<Float> info) {
        if (Visuals.removed("dynamicfov")) info.setReturnValue(1f);
    }
}
