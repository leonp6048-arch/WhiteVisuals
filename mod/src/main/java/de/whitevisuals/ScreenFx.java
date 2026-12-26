package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.memory.ObjectAllocator;

/** Bild-Effekte über dem ganzen Bild (post/screenfx.fsh); das HUD liegt darüber */
final class ScreenFx {
    private static final PostShader SHADER = new PostShader("screenfx");
    private static final String[] PARTS = {"sfvignette", "sfbars", "sfedges", "sfspeed", "sfheart", "sftv", "sfrain"};
    private static long last;
    private static double pulse;
    private static float rush;

    private ScreenFx() {}

    /** Doppelschlag eines Herzens, phase = Anteil eines Schlags */
    static float beat(double phase) {
        double p = phase - Math.floor(phase);
        return (float) Math.min(1, Math.exp(-Math.pow((p - 0.12) / 0.06, 2)) + 0.65 * Math.exp(-Math.pow((p - 0.34) / 0.07, 2)));
    }

    static void render(Settings settings, MinecraftClient client, ObjectAllocator pool) {
        if (!settings.enabled("screenfx") || client.player == null || PreviewCam.studio() > 0) return;
        int flags = 0;
        for (int i = 0; i < PARTS.length; i++) if (settings.on("screenfx." + PARTS[i])) flags |= 1 << i;
        if (flags == 0) return;
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - last) / 1e9);
        last = now;
        float life = Math.clamp(client.player.getHealth() / Math.max(1, client.player.getMaxHealth()), 0, 1);
        pulse = (pulse + dt * (1.1 + 1.3 * (1 - life))) % 1; // wenig Leben: das Herz schlägt schneller
        rush += (Math.clamp((Stats.bps() - 5.2f) / 14, 0, 1) - rush) * (float) Math.min(1, dt * 6); // ab Sprinttempo
        float[] v = {flags, PostShader.seconds(), settings.number("screenfx.strength") / 100f, rush, beat(pulse) * (1.15f - 0.6f * life), 0, 0, 0};
        PostShader.color(v, 5, settings.color("screenfx.color"));
        SHADER.render(client, pool, PostShader.exact(v));
    }
}
