package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;

/**
 * Free Look: Taste halten (oder umschalten) = Kamera fährt weich hinaus und dreht sich frei um die Figur; Blick- und Laufrichtung
 * bleiben. Das Mausrad ändert die Entfernung. Beim Loslassen gleitet die Kamera zurück und die vorige Ansicht kehrt wieder.
 */
public final class FreeLook {
    /** So nah am Auge beginnt und endet die Fahrt aus der Ich-Sicht */
    private static final float EYE = 0.3f;

    private static boolean active, returning, wanted, wasDown;
    private static float yaw, pitch, goalYaw, goalPitch; // gezeigte Richtung und wohin die Maus will
    private static float far, wheel; // gezeigte Entfernung; Mausrad-Wunsch bis zum Loslassen, 0 = Einstellung
    private static Perspective before;
    private static long frame;

    private FreeLook() {}

    /** Pro Tick: Taste abfragen */
    static void tick(MinecraftClient client, Settings settings) {
        if (client.player == null) active = returning = wanted = false;
        boolean ready = settings.enabled("freelook") && client.player != null;
        boolean down = ready && client.currentScreen == null && Keys.down(Math.max(1, Math.round(settings.number("freelook.hold"))));
        if (!settings.get("freelook.flmode").equals("fltoggle")) wanted = down;
        else if (!ready) wanted = false;
        else if (down && !wasDown) wanted = !wanted;
        wasDown = down;
        if (wanted && (!active || returning)) {
            if (!active) {
                yaw = client.player.getYaw();
                pitch = client.player.getPitch();
                before = client.options.getPerspective();
                far = home();
                frame = 0;
                if (before.isFirstPerson()) client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            }
            goalYaw = yaw;
            goalPitch = pitch;
            wheel = 0;
            active = true;
            returning = false;
        } else if (!wanted && active) {
            returning = true;
        }
    }

    /** Entfernung der Ansicht, aus der Free Look kam */
    private static float home() {
        return fromEye() ? EYE : Visuals.on("camera") ? Visuals.settings.number("camera.distance") : 4;
    }

    static boolean fromEye() {
        return active && before != null && before.isFirstPerson() || !active && MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
    }

    /** Mausbewegung: true = von Free Look verbraucht, die Figur dreht sich nicht */
    public static boolean look(double dx, double dy) {
        if (!active || returning) return false;
        goalYaw += (float) dx * 0.15f;
        goalPitch = MathHelper.clamp(goalPitch + (float) dy * 0.15f, -90, 90);
        return true;
    }

    /** Mausrad: näher heran oder weiter weg statt Schnellleiste wechseln */
    static boolean scroll(double amount) {
        if (!active || returning || amount == 0 || !Visuals.settings.on("freelook.flscroll")) return false;
        wheel = MathHelper.clamp((wheel > 0 ? wheel : Visuals.settings.number("freelook.fldistance")) * (amount > 0 ? 1 / 1.15f : 1.15f), 1, 16);
        return true;
    }

    public static float yaw(float original) {
        return active ? yaw : original;
    }

    /** Pro Bild aus der Kamera: Richtung und Entfernung weich nachführen, beim Zurückkehren bis auf den Blick der Figur */
    public static float pitch(float original, float playerYaw) {
        if (!active) return original;
        long now = System.nanoTime();
        float seconds = frame == 0 ? 0.016f : Math.min(0.1f, (now - frame) / 1e9f);
        frame = now;
        Settings settings = Visuals.settings;
        if (returning) {
            float k = follow(seconds, settings.number("freelook.return") / 10f);
            yaw += MathHelper.wrapDegrees(playerYaw - yaw) * k;
            pitch += (original - pitch) * k;
            far += (home() - far) * k;
            if (Math.abs(MathHelper.wrapDegrees(playerYaw - yaw)) < 0.4f && Math.abs(original - pitch) < 0.4f && Math.abs(home() - far) < 0.08f) {
                active = returning = false;
                if (before != null) MinecraftClient.getInstance().options.setPerspective(before);
                return original;
            }
            return pitch;
        }
        float smooth = settings.number("freelook.flsmooth"), k = smooth <= 0 ? 1 : follow(seconds, 60 - 0.52f * smooth);
        yaw += (goalYaw - yaw) * k;
        pitch += (goalPitch - pitch) * k;
        far += ((wheel > 0 ? wheel : settings.number("freelook.fldistance")) - far) * follow(seconds, 9);
        return pitch;
    }

    /** Weg, den eine weiche Bewegung in dieser Zeit schafft: gleich schnell bei jeder Bildrate */
    private static float follow(float seconds, float speed) {
        return 1 - (float) Math.exp(-seconds * speed);
    }

    static float distance() {
        return far;
    }

    public static boolean active() {
        return active;
    }
}
