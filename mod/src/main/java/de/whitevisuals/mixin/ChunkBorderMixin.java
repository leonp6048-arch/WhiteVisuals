package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.ChunkBorderDebugRenderer;
import net.minecraft.world.debug.DebugDataStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigene Chunk-Grenzen: wenn F3 + G an ist, zeichnet WorldFx sie im WhiteVisuals-Stil statt der Spiel-Linien */
@Mixin(ChunkBorderDebugRenderer.class)
abstract class ChunkBorderMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$chunks(double x, double y, double z, DebugDataStore store, Frustum frustum, float delta, CallbackInfo info) {
        if (!Visuals.customChunks()) return;
        Visuals.chunkFrame = System.currentTimeMillis();
        info.cancel();
    }
}
