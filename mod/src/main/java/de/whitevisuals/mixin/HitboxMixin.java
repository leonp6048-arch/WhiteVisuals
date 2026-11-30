package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.debug.DebugDataStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigene Hitboxen: wenn F3 + B an ist, zeichnet WorldFx sie im WhiteVisuals-Stil statt der Spiel-Linien */
@Mixin(EntityHitboxDebugRenderer.class)
abstract class HitboxMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hitboxes(double x, double y, double z, DebugDataStore store, Frustum frustum, float delta, CallbackInfo info) {
        if (!Visuals.customHitboxes()) return;
        Visuals.hitboxFrame = System.currentTimeMillis();
        info.cancel();
    }
}
