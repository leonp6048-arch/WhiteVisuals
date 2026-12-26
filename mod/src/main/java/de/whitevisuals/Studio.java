package de.whitevisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import de.whitevisuals.mixin.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector4f;

/**
 * Bühne der Vorschau (post/studio.fsh): malt nach dem Gelände und vor den Figuren Ringplanet und Magiekreis über die Welt.
 * Danach steht die Tiefe überall ein paar Blöcke hinter dem Spieler: Figur und Effekte liegen davor, Wasser, Wolken und Wetter dahinter.
 */
final class Studio {
    private static final PostShader SHADER = new PostShader("studio");
    private static final double WALL = 9;

    private Studio() {}

    static void render() {
        float fade = PreviewCam.studio();
        MinecraftClient client = MinecraftClient.getInstance();
        if (fade <= 0 || client.player == null) return;
        var camera = client.gameRenderer.getCamera();
        Vec3d feet = client.player.getLerpedPos(client.getRenderTickCounter().getTickProgress(false)).subtract(camera.getCameraPos());
        float[] values = PostShader.view(22);
        values[16] = (float) feet.x;
        values[17] = (float) feet.y;
        values[18] = (float) feet.z;
        values[19] = PostShader.seconds();
        values[20] = fade;
        values[21] = PreviewCam.middle();
        SHADER.render(client, ((GameRendererAccessor) client.gameRenderer).whitevisuals$pool(), PostShader.exact(values));
        if (fade < 0.5f) return;
        Vec3d wall = Vec3d.fromPolar(camera.getPitch(), camera.getYaw()).multiply(WALL);
        Vector4f clip = Tags.clip(wall);
        RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(client.getFramebuffer().getDepthAttachment(), Math.clamp(clip.z / clip.w * 0.5 + 0.5, 0, 1));
    }
}
