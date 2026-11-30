package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.Properties.class)
abstract class ClientWorldPropertiesMixin {
    @Inject(method = "getTimeOfDay", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$time(CallbackInfoReturnable<Long> info) {
        info.setReturnValue(Visuals.timeOfDay(info.getReturnValue()));
    }
}
