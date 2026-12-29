package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimizations: ferne Tiere, Gegenstände und Objekte werden nicht gezeichnet (Spieler immer) */
@Mixin(EntityRenderManager.class)
abstract class CullMixin {
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$cull(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> info) {
        if (de.whitevisuals.PreviewCam.hides(entity) || Visuals.fallen(entity)) { // Kill-Effekt zeichnet die Gestalt selbst (in Stücken)
            info.setReturnValue(false);
            return;
        }
        // Removals „Karten“: Rahmen mit Karten nicht zeichnen (spart viel bei Kartenwänden)
        if (entity instanceof net.minecraft.entity.decoration.ItemFrameEntity frame && frame.getHeldItemStack().isOf(net.minecraft.item.Items.FILLED_MAP) && Visuals.removed("maps")) {
            info.setReturnValue(false);
            return;
        }
        float limit = Visuals.entityDistance();
        if (limit > 0 && info.getReturnValue() && !(entity instanceof PlayerEntity) && entity.squaredDistanceTo(x, y, z) > limit * limit
            || info.getReturnValue() && de.whitevisuals.Occlusion.hides(entity, x, y, z)) {
            info.setReturnValue(false);
        }
    }
}
