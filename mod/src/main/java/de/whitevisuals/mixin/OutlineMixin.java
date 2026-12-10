package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player glow und Fire aura nutzen das Umriss-Bild des Spiels: nur für sichtbare Ziele (siehe Visuals.tickOutlines) */
@Mixin(MinecraftClient.class)
abstract class OutlineMixin {
    @Inject(method = "hasOutline", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$outline(Entity entity, CallbackInfoReturnable<Boolean> info) {
        if (Visuals.outlineColor(entity) != 0) info.setReturnValue(true);
        // Removals „Leuchten“: der Leucht-Effekt des Servers (Spektral-Pfeil, Glowing) wird nicht gezeigt, eigene Umrisse bleiben
        else if (info.getReturnValue() && Visuals.removed("glowing")) info.setReturnValue(false);
    }
}
