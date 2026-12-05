package de.whitevisuals.mixin;

import de.whitevisuals.NamedState;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class NamedStateUpdateMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void whitevisuals$named(Entity entity, EntityRenderState state, float tickProgress, CallbackInfo info) {
        ((NamedState) state).whitevisuals$setNamed(entity.hasCustomName());
    }
}
