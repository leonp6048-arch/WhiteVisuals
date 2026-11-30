package de.whitevisuals.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.memory.ObjectPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Der Framebuffer-Vorrat des Spiels, damit der Menü-Shader nicht jedes Bild neu anlegt */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Accessor("pool")
    ObjectPool whitevisuals$pool();
}
