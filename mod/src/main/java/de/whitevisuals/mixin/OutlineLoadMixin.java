package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vor dem Laden des Umriss-Shaders die Werte-Textur anlegen, die er liest */
@Mixin(WorldRenderer.class)
abstract class OutlineLoadMixin {
    @Inject(method = "loadEntityOutlinePostProcessor", at = @At("HEAD"))
    private void whitevisuals$params(CallbackInfo info) {
        Visuals.ensureEntityParams(MinecraftClient.getInstance());
    }
}
