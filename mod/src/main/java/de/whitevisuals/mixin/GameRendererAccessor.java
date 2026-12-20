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

    /** für den Saturn am Himmel: er wird ohne Weltnebel gezeichnet */
    @Accessor("fogRenderer")
    net.minecraft.client.render.fog.FogRenderer whitevisuals$fogRenderer();

    /** Sichtfeld dieses Bilds (mit Sprint und Zoom), für die NameTags im HUD */
    @org.spongepowered.asm.mixin.gen.Invoker("getFov")
    float whitevisuals$fov(net.minecraft.client.render.Camera camera, float tickProgress, boolean changingFov);
}
