package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.MathHelper;

/**
 * Free Look: Taste halten = Kamera dreht sich frei in der Ansicht von hinten; Blick- und Laufrichtung der Figur bleiben.
 * Beim Loslassen gleitet die Kamera zurück und die vorige Ansicht kehrt wieder.
 */
public final class FreeLook {
    private static boolean active, returning;
    private static float yaw, pitch;
    private static Perspective before;
    private static long frame;

    private FreeLook() {}

    /** Pro Tick: Taste abfragen */
    static void tick(MinecraftClient client, Settings settings) {
        boolean held = settings.enabled("freelook") && client.player != null && client.currentScreen == null
            && InputUtil.isKeyPressed(client.getWindow(), Math.max(1, Math.round(settings.number("freelook.hold"))));
        if (held && (!active || returning)) {
            if (!active) {
                yaw = client.player.getYaw();
                pitch = client.player.getPitch();
                before = client.options.getPerspective();
                if (before.isFirstPerson()) client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            }
            active = true;
            returning = false;
        } else if (!held && active && !returning) {
            returning = true;
        }
        if (client.player == null) active = returning = false;
    }

    /** Mausbewegung: true = von Free Look verbraucht, die Figur dreht sich nicht */
    public static boolean look(double dx, double dy) {
        if (!active || returning) return false;
        yaw += (float) dx * 0.15f;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90, 90);
        return true;
    }

    public static float yaw(float original) {
        return active ? yaw : original;
    }

    /** Pro Bild aus der Kamera: beim Zurückkehren weich auf die Blickrichtung der Figur gleiten */
    public static float pitch(float original, float playerYaw) {
        if (!active) return original;
        if (returning) {
            long now = System.nanoTime();
            float seconds = frame == 0 ? 0.016f : Math.min(0.1f, (now - frame) / 1e9f);
            frame = now;
            float speed = Visuals.settings == null ? 1 : Visuals.settings.number("freelook.return") / 100f;
            float k = 1 - (float) Math.exp(-seconds * 10 * speed);
            yaw += MathHelper.wrapDegrees(playerYaw - yaw) * k;
            pitch += (original - pitch) * k;
            if (Math.abs(MathHelper.wrapDegrees(playerYaw - yaw)) < 0.4f && Math.abs(original - pitch) < 0.4f) {
                active = returning = false;
                frame = 0;
                MinecraftClient client = MinecraftClient.getInstance();
                if (before != null) client.options.setPerspective(before);
                return original;
            }
        } else {
            frame = 0;
        }
        return pitch;
    }

    public static boolean active() {
        return active;
    }
}
