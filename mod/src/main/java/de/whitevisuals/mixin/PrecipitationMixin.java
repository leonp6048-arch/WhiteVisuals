package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.WeatherRendering;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wetter-Modul: Schnee oder Regen überall, unabhängig vom Biom (nur Anzeige) */
@Mixin(WeatherRendering.class)
abstract class PrecipitationMixin {
    @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$kind(World world, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> info) {
        int mode = Visuals.weather();
        if (de.whitevisuals.PreviewCam.studio() > 0.5f) info.setReturnValue(Biome.Precipitation.NONE); // kein Regen auf der Bühne
        else if (mode == 3 || mode == 4) info.setReturnValue(Biome.Precipitation.SNOW);
        else if (mode == 1 || mode == 2) info.setReturnValue(Biome.Precipitation.RAIN);
    }
}
