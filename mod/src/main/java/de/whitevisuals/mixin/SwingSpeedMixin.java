package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swing Speed: nur wie schnell der eigene Arm schwingt; Angriffe und Abklingzeit laufen unverändert */
@Mixin(LivingEntity.class)
abstract class SwingSpeedMixin {
    @Inject(method = "getHandSwingDuration", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$speed(CallbackInfoReturnable<Integer> info) {
        if ((Object) this == MinecraftClient.getInstance().player) info.setReturnValue(Visuals.swingDuration(info.getReturnValue()));
    }
}
