package de.whitevisuals;

import java.lang.reflect.Method;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.memory.ObjectAllocator;

/** Shader über Hand und Gegenstand */
final class HandShader {
    private final Settings settings;
    private final PostShader shader = new PostShader("hand");
    /** zweiter Durchgang mit eigenen Werten (eigene Werte-Textur, gleiches Programm) */
    private final PostShader flame = new PostShader("hand_fire");

    HandShader(Settings settings) {
        this.settings = settings;
    }

    /**
     * irisDepth = false: direkt nach dem Zeichnen der Hand, nur dort liegt jetzt etwas im Tiefenpuffer.
     * irisDepth = true: mit Iris-Shaderpack, bevor die Tiefe geleert wird; Iris zeichnet die Hand in einen eigenen Bereich
     * (gemessen 0,5…0,6), Gelände liegt fast immer über 0,95.
     */
    /** Glas-Hand sichtbar: braucht das Bild hinter der Hand */
    boolean wantsBehind(MinecraftClient client) {
        return settings.enabled("outline") && settings.get("outline.mode").equals("glass") && client.player != null
            && client.options.getPerspective().isFirstPerson() && !client.options.hudHidden;
    }

    void render(MinecraftClient client, ObjectAllocator pool, boolean irisDepth) {
        BehindHand.ensure(client); // der Shader liest die Textur, sie muss vor dem ersten Laden da sein
        boolean outline = settings.enabled("outline");
        boolean fire = settings.enabled("fireaura") && settings.on("fireaura.hand");
        if ((!outline && !fire) || client.player == null || !client.options.getPerspective().isFirstPerson() || client.options.hudHidden) return;
        // Zeit in 16 Bit (Schleife nach 60 s); im selben Pixel liegt die Randbreite
        int time = PostShader.clock();
        lean(client);
        int depth = irisDepth ? 0xFF0000 : 0;
        int tilt = (PostShader.byteOf(0.5f + leanX * 0.5f) << 16) | (PostShader.byteOf(0.5f + leanY * 0.5f) << 8);
        // Erst der Hand-Shader, dann das Feuer darüber: beide zusammen (zwei Durchgänge über dieselbe Hand)
        if (outline) {
            int mode = switch (settings.get("outline.mode")) {
                case "flow" -> 1;
                case "outline" -> 2;
                case "aura" -> 3;
                default -> 0;
            };
            int setup = (mode << 16) | (PostShader.byteOf(settings.number("outline.fill") / 100f) << 8) | PostShader.byteOf(settings.number("outline.glow") / 100f);
            int width = PostShader.byteOf(settings.number("outline.width") / 10f);
            shader.render(client, pool, settings.color("outline.color"), settings.color("outline.color2"), setup, time | width, depth, tilt);
        }
        if (fire) { // Feuer-Aura: nach einem Treffer weich in die Trefferfarbe und zurück
            int first = Ui.mix(settings.color("fireaura.color"), settings.color("fireaura.hit"), Stats.hitFade());
            int setup = (3 << 16) | (PostShader.byteOf(0.12f) << 8) | PostShader.byteOf(settings.number("fireaura.intensity") / 100f);
            int width = PostShader.byteOf(settings.number("fireaura.size") / 100f * 0.35f);
            flame.render(client, pool, first, settings.color("fireaura.color2"), setup, time | width, depth, tilt | 255);
        }
    }

    private static float leanX, leanY;
    private static long leanFrame;

    /** Flammen neigen sich gegen die Bewegung: seitlich nach rechts laufen = Flammen wehen nach links; vorwärts = flacher */
    private static void lean(MinecraftClient client) {
        long now = System.nanoTime();
        float seconds = leanFrame == 0 ? 0.016f : Math.min(0.1f, (now - leanFrame) / 1e9f);
        leanFrame = now;
        var velocity = client.player.getVelocity();
        double yaw = Math.toRadians(client.player.getYaw());
        double sideways = velocity.x * -Math.cos(yaw) + velocity.z * -Math.sin(yaw); // nach rechts positiv
        double forward = velocity.x * -Math.sin(yaw) + velocity.z * Math.cos(yaw);
        float goalX = (float) Math.max(-1, Math.min(1, sideways * 5)), goalY = (float) Math.max(-1, Math.min(1, forward * 4));
        float k = 1 - (float) Math.exp(-seconds * 6); // weich, wie Feuer im Luftzug
        leanX += (goalX - leanX) * k;
        leanY += (goalY - leanY) * k;
    }

    private static Method instance, inUse;
    private static boolean missing;

    /** Läuft gerade ein Iris-Shaderpack? Über die öffentliche Iris-API, per Reflexion (Iris ist kein Compile-Abhängigkeit) */
    static boolean irisPack() {
        if (missing) return false;
        try {
            if (instance == null) {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                instance = api.getMethod("getInstance");
                inUse = api.getMethod("isShaderPackInUse");
            }
            return (Boolean) inUse.invoke(instance.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            missing = true; // kein Iris: immer der normale Weg
            return false;
        }
    }
}
