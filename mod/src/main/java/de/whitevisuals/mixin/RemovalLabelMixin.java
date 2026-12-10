package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Removals: Hologramme (Namen unsichtbarer Rüstungsständer, wie Server sie für schwebende Texte nutzen) */
@Mixin(EntityRenderer.class)
abstract class RemovalLabelMixin {
    @Inject(method = "hasLabel", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$hologram(Entity entity, double distance, CallbackInfoReturnable<Boolean> info) {
        if (entity instanceof ArmorStandEntity && entity.isInvisible() && Visuals.removed("holograms")) info.setReturnValue(false);
    }
}
