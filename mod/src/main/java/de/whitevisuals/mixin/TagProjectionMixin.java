package de.whitevisuals.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import de.whitevisuals.Tags;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
abstract class TagProjectionMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void whitevisuals$capture(ObjectAllocator pool, RenderTickCounter ticks, boolean blockOutline,
            Camera camera, Matrix4f view, Matrix4f projection, Matrix4f culling, GpuBufferSlice fog,
            Vector4f fogColor, boolean sky, CallbackInfo ci) {
        Tags.beginFrame(view, projection);
    }
}
