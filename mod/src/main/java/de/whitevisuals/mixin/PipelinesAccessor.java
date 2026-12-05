package de.whitevisuals.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Grundbaustein der Spiel-Shader (Matrizen, Projektion, Nebel) für eigene Pipelines (ArmorFx) */
@Mixin(RenderPipelines.class)
public interface PipelinesAccessor {
    @Accessor("TRANSFORMS_PROJECTION_FOG_SNIPPET")
    static RenderPipeline.Snippet whitevisuals$fogSnippet() {
        throw new AssertionError();
    }
}
