package de.whitevisuals.mixin;

import net.minecraft.client.render.chunk.ChunkBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Zeitpunkt (Util.getMeasuringTimeMs), zu dem die Section zum ersten Mal hochgeladen wurde; 0 = noch nie oder entladen */
@Mixin(ChunkBuilder.BuiltChunk.class)
public interface BuiltChunkAccessor {
    @Accessor("field_64231")
    long whitevisuals$loaded();
}
