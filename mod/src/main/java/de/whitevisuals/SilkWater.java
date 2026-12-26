package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.math.Vec3d;

/** Seidenwasser (post/silkwater.fsh): malt ruhende Wasserflächen im fertigen Bild neu */
final class SilkWater {
    private static final PostShader SHADER = new PostShader("silkwater");

    private SilkWater() {}

    static void render(Settings settings, MinecraftClient client, ObjectAllocator pool) {
        if (!settings.enabled("silkwater") || client.world == null || PreviewCam.studio() > 0) return;
        Vec3d eye = client.gameRenderer.getCamera().getCameraPos();
        float[] v = PostShader.view(31);
        v[16] = (float) (eye.x % 8192);
        v[17] = (float) (eye.y - Math.floor(eye.y));
        v[18] = (float) (eye.z % 8192);
        v[19] = PostShader.seconds() * settings.number("silkwater.speed") / 100f;
        v[20] = settings.number("silkwater.size") / 100f;
        v[21] = settings.number("silkwater.strength") / 100f;
        v[22] = settings.number("silkwater.reflection") / 100f;
        v[23] = settings.number("silkwater.swglitter") / 100f;
        v[24] = client.options.getClampedViewDistance() * 16;
        PostShader.color(v, 25, settings.color("silkwater.color"));
        PostShader.color(v, 28, settings.color("silkwater.color2"));
        SHADER.render(client, pool, PostShader.exact(v));
    }
}
