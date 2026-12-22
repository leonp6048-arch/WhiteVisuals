package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Farbe im Umriss-Bild: eigene Farbe; ungerader Rot-Wert bedeutet Feuer (entity_fx.fsh) */
@Mixin(Entity.class)
abstract class TeamColorMixin {
    @Inject(method = "getTeamColorValue", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$color(CallbackInfoReturnable<Integer> info) {
        int color = Visuals.outlineColor((Entity) (Object) this);
        // Leuchten des Spiels: die beiden Merkbits des Shaders freihalten
        info.setReturnValue(color != 0 ? color & 0xFFFFFF : info.getReturnValue() & 0xFCFFFF);
    }
}
