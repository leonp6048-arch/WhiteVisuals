package de.whitevisuals;

import de.whitevisuals.mixin.GameRendererAccessor;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import org.joml.Vector3f;

/** Berechneter Neon-Himmel (post/neonsky.fsh). Er füllt nur, wo keine Welt steht; Wolken, Partikel und Effekte liegen davor. */
final class NeonSky {
    /** Reihenfolge = Modus im Shader; „saturn“ heißt im Menü Black Hole (der alte Name bleibt, damit gespeicherte Configs passen) */
    private static final List<String> MODES = List.of("saturn", "aurora", "nebula", "galaxy", "dusk", "lava", "space", "halloween", Visuals.DAY, "skthunder", "skcrimson", "sksakura", "skjade");
    /** Horizont der ziehenden Himmel ab „skthunder“, wie in neonsky.glsl (flow): der Nebel nimmt dieselbe Farbe */
    private static final int[] HORIZON = {0x121823, 0x1F0A0D, 0x4A2A3D, 0x0A1F1C};
    private static final PostShader SHADER = new PostShader("neonsky");

    private NeonSky() {}

    static boolean is(String preset) {
        return MODES.contains(preset);
    }

    static int horizon(Settings settings) {
        int flow = MODES.indexOf(settings.get("sky.preset")) - MODES.indexOf("skthunder");
        return flow < 0 ? 0 : settings.on("sky.custom") ? Ui.mix(0, settings.color("sky.secondary"), 0.12f) : HORIZON[flow];
    }

    static void render(Settings settings, float fade) {
        MinecraftClient client = MinecraftClient.getInstance();
        // Der Blick reist als drei Vektoren: Bildmitte und die Wege zum rechten und oberen Rand
        Vector3f middle = Tags.ray(0, 0), across = Tags.ray(1, 0).sub(middle), upward = Tags.ray(0, 1).sub(middle);
        float length = middle.length();
        if (!(length > 0) || !Float.isFinite(length)) return;
        float[] view = {middle.x, middle.y, middle.z, across.x, across.y, across.z, upward.x, upward.y, upward.z};
        int[] extra = {MODES.indexOf(settings.get("sky.preset")), percent(settings, "sky.brightness", 1.25f), percent(settings, "sky.contrast", 1), percent(settings, "sky.size", 1),
            percent(settings, "sky.stars", 1), percent(settings, "sky.starsize", 1), percent(settings, "sky.saturation", 1), percent(settings, "sky.tintstrength", 1),
            (settings.on("sky.custom") ? 1 : 0) | (HandShader.irisPack() ? 2 : 0) | (settings.on("sky.sklightning") ? 4 : 0)};
        String look = "sky.";
        if (Visuals.skyPreset().equals(Visuals.DAY)) { // eigenes Modul mit eigenen Farben; Sonne und Mond weichen
            look = "auroraday.";
            extra = new int[] {MODES.indexOf(Visuals.DAY), percent(settings, "auroraday.brightness", 1), 50, percent(settings, "auroraday.size", 1), percent(settings, "auroraday.stars", 1.2f), 170, 100, 0, 2};
        }
        int[] values = new int[14];
        for (int i = 0; i < 9; i++) values[i] = PostShader.share(view[i] / length / 8 + 0.5) | extra[i];
        double seconds = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * settings.number(look + "speed") / 100.0;
        values[9] = (int) Math.round(seconds / 10_800 * 0xFFFFFF);
        values[10] = settings.color(look + (look.equals("sky.") ? "primary" : "color")) & 0xFFFFFF;
        values[11] = settings.color(look + (look.equals("sky.") ? "secondary" : "color2")) & 0xFFFFFF;
        values[12] = settings.color("sky.tint") & 0xFFFFFF;
        values[13] = PostShader.byteOf(fade) << 16;
        SHADER.render(client, ((GameRendererAccessor) client.gameRenderer).whitevisuals$pool(), values);
    }

    private static int percent(Settings settings, String key, float scale) {
        return Math.min(255, Math.round(settings.number(key) * scale));
    }
}
