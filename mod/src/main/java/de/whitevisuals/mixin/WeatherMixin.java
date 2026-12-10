package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wetter nur in der eigenen Anzeige; der Server behält sein Wetter */
@Mixin(World.class)
abstract class WeatherMixin {
    @Inject(method = "getRainGradient", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$rain(float delta, CallbackInfoReturnable<Float> info) {
        int mode = Visuals.weather();
        if (mode >= 0 && (Object) this instanceof ClientWorld) info.setReturnValue(mode >= 1 ? Visuals.weatherIntensity() : 0f);
    }

    @Inject(method = "getThunderGradient", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$thunder(float delta, CallbackInfoReturnable<Float> info) {
        int mode = Visuals.weather();
        if (mode >= 0 && (Object) this instanceof ClientWorld) info.setReturnValue(mode == 2 ? 1f : 0f);
    }
}
