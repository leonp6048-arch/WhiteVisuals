package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.minecraft.util.math.BlockPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Chunk-Animation: jede Section fährt nach dem Laden von oben oder unten an ihren Platz.
 * Vanilla gibt jeder Section eine eigene Matrix mit; die wird nur verschoben. Mit Sodium läuft dieser Weg nicht (require = 0).
 */
@Mixin(WorldRenderer.class)
abstract class ChunkAnimMixin {
    @Unique private static long whitevisuals$loaded;
    @Unique private static int whitevisuals$x, whitevisuals$z;

    @Redirect(method = "renderBlockLayers", require = 0,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/chunk/ChunkBuilder$BuiltChunk;getOrigin()Lnet/minecraft/util/math/BlockPos;"))
    private BlockPos whitevisuals$section(ChunkBuilder.BuiltChunk chunk) {
        BlockPos origin = chunk.getOrigin();
        whitevisuals$loaded = ((BuiltChunkAccessor) chunk).whitevisuals$loaded();
        whitevisuals$x = origin.getX();
        whitevisuals$z = origin.getZ();
        return origin;
    }

    @ModifyArg(method = "renderBlockLayers", require = 0, index = 0,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/DynamicUniforms$ChunkSectionsValue;<init>(Lorg/joml/Matrix4fc;IIIFII)V"))
    private Matrix4fc whitevisuals$slide(Matrix4fc view) {
        // Vanilla übergibt hier für jede Section eine eigene Kopie: verschieben ist sicher
        return view instanceof Matrix4f own ? Visuals.chunkSlide(own, whitevisuals$loaded, whitevisuals$x, whitevisuals$z) : view;
    }
}
