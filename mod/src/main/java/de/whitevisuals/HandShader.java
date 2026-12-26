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
    /** Hand-Shader und Feuer in einer Kette: eine Maske, ein Rückkopieren ins Bild statt zwei (liest beide Werte-Texturen) */
    private final PostShader both = new PostShader("hand_both");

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
        lean(client, settings.number("fireaura.sway") / 100f);
        int fireStyle = fireStyle(settings);
        boolean opal = fireStyle == 3;
        int fireTilt = packedWind(opal ? veilRootX : fireX, opal ? veilRootY : fireY);
        int fireWake = packedWind(veilTipX, veilTipY) | PostShader.byteOf(veilPace);
        int depth = irisDepth ? 0xFF0000 : 0;
        int tilt = (PostShader.byteOf(0.5f + leanX * 0.5f) << 16) | (PostShader.byteOf(0.5f + leanY * 0.5f) << 8);
        // Erst der Hand-Shader, dann das Feuer darüber: beide zusammen (zwei Durchgänge über dieselbe Hand)
        if (outline) {
            int mode = switch (settings.get("outline.mode")) {
                case "flow" -> 1;
                case "outline" -> 2;
                case "aura" -> 3;
                case "space" -> 4;
                case "nebula" -> 5;
                case "gradient" -> 6;
                case "hasmoke" -> 7;
                case "hahologram" -> 8;
                case "haaurora" -> 9;
                case "hacrystal" -> 10;
                case "hachrome" -> 11;
                case "haember" -> 12;
                case "haprism" -> 13;
                case "haplasma" -> 14;
                case "hastardust" -> 15;
                case "hamarble" -> 16;
                case "hasilk" -> 17;
                case "hacaustic" -> 18;
                case "haveins" -> 19;
                default -> 0;
            };
            int setup = (mode << 16) | (PostShader.byteOf(settings.number("outline.fill") / 100f) << 8) | PostShader.byteOf(settings.number("outline.glow") / 100f);
            int width = PostShader.byteOf(settings.number("outline.width") / 10f);
            int first = settings.color("outline.color"), second = settings.color("outline.color2");
            if (settings.on("outline.rainbow")) { // Regenbogen: beide Farben wandern um den Farbkreis
                float hue = (System.currentTimeMillis() % 100_000L) / 1000f * settings.number("outline.rainbowspeed") / 100f * 0.2f;
                first = java.awt.Color.HSBtoRGB(hue % 1f, 0.65f, 1f) & 0xFFFFFF;
                second = java.awt.Color.HSBtoRGB((hue + 0.33f) % 1f, 0.65f, 1f) & 0xFFFFFF;
            }
            if (!shader.params(client, first, second, setup, time | width, depth, tilt, (PostShader.byteOf(0.5f) << 16) | (PostShader.byteOf(0.4f) << 8) | 1)) outline = false;
        }
        if (fire) { // Feuer-Aura: nach einem Treffer weich in die Trefferfarbe und zurück
            int first = Ui.mix(settings.color("fireaura.color"), settings.color("fireaura.hit"), Stats.hitFade());
            int setup = (3 << 16) | (PostShader.byteOf(0.12f) << 8) | PostShader.byteOf(settings.number("fireaura.intensity") / 100f);
            int width = PostShader.byteOf(settings.number("fireaura.size") / 100f * 0.35f);
            int tune = (PostShader.byteOf(settings.number("fireaura.height") / 100f) << 16) | (PostShader.byteOf(settings.number("fireaura.speed") / 100f) << 8)
                | fireStyle;
            if (!flame.params(client, first, settings.color("fireaura.color2"), setup, time | width, depth, fireTilt, tune, fireWake)) fire = false;
        }
        if (outline && fire && both.run(client, pool)) return; // sonst (Kette fehlt oder abgeschaltet) beide einzeln
        if (outline) shader.run(client, pool);
        if (fire) flame.run(client, pool);
    }

    private static float leanX, leanY, fireX, fireY, lastYaw = Float.NaN, lastPitch;
    private static long leanFrame;
    private static net.minecraft.client.network.ClientPlayerEntity leanPlayer;
    private static float veilRootX, veilRootY, veilTipX, veilTipY, veilPace; // nur Opal

    /** Nummer des Stils in aura.glsl */
    static int fireStyle(Settings settings) {
        return switch (settings.get("fireaura.style")) {
            case "flames" -> 1;
            case "faclean" -> 2;
            case "opalflow" -> 3;
            case "fireveil" -> 4;
            case "fasilk" -> 6;
            default -> 0; // Lichter
        };
    }

    static int packedWind(float x, float y) {
        return (PostShader.byteOf(0.5f + x * 0.5f) << 16) | (PostShader.byteOf(0.5f + y * 0.5f) << 8);
    }

    /**
     * Flammen neigen sich gegen die Bewegung: seitlich nach rechts laufen = Flammen wehen nach links; vorwärts = flacher.
     * Das Feuer folgt zusätzlich der Kamera: nach rechts drehen = Flammen bleiben links zurück, nach oben sehen = flacher.
     * sway (0…1, „Mitschwingen“) bestimmt, wie stark; der Rand-Shader behält die ruhige Neigung ohne Kamera.
     */
    private static void lean(MinecraftClient client, float sway) {
        long now = System.nanoTime();
        boolean reset = client.player != leanPlayer || leanFrame == 0 || now - leanFrame > 350_000_000L;
        float seconds = reset ? 0.016f : Math.clamp((now - leanFrame) / 1e9f, 0.001f, 0.1f);
        if (reset) {
            leanPlayer = client.player;
            lastYaw = Float.NaN;
            leanX = leanY = fireX = fireY = veilRootX = veilRootY = veilTipX = veilTipY = veilPace = 0;
        }
        leanFrame = now;
        var velocity = client.player.getVelocity();
        double yaw = Math.toRadians(client.player.getYaw());
        double sideways = velocity.x * -Math.cos(yaw) + velocity.z * -Math.sin(yaw); // nach rechts positiv
        double forward = velocity.x * -Math.sin(yaw) + velocity.z * Math.cos(yaw);
        float goalX = (float) Math.max(-1, Math.min(1, sideways * 5)), goalY = (float) Math.max(-1, Math.min(1, forward * 4));
        float k = 1 - (float) Math.exp(-seconds * 6); // weich, wie Feuer im Luftzug
        leanX += (goalX - leanX) * k;
        leanY += (goalY - leanY) * k;
        float yaw2 = client.player.getYaw(), pitch2 = client.player.getPitch();
        float turn = Float.isNaN(lastYaw) ? 0 : net.minecraft.util.math.MathHelper.wrapDegrees(yaw2 - lastYaw) / seconds; // Grad je Sekunde
        float nod = Float.isNaN(lastYaw) ? 0 : (pitch2 - lastPitch) / seconds;
        lastYaw = yaw2;
        lastPitch = pitch2;
        float camX = Math.max(-1, Math.min(1, turn / 260f)), camY = Math.max(-1, Math.min(1, -nod / 260f));
        float fireGoalX = Math.max(-1, Math.min(1, goalX * (0.4f + sway) + camX * sway * 1.4f)), fireGoalY = Math.max(-1, Math.min(1, goalY * (0.4f + sway) + camY * sway));
        float quick = 1 - (float) Math.exp(-seconds * 12); // Feuer folgt schneller, schwingt beim Anhalten nach
        float breath = (float) Math.sin(System.nanoTime() * 4.8e-9);
        fireGoalX = Math.clamp(fireGoalX + breath * 0.055f * sway, -1f, 1f);
        fireGoalY = Math.clamp(fireGoalY - (float) velocity.y * 0.7f * sway, -1f, 1f);
        fireX += (fireGoalX - fireX) * quick;
        fireY += (fireGoalY - fireY) * quick;

        // The contour follows this frame. The root and tip keep separate momentum in screen space.
        float lateral = (float) Math.clamp(-sideways * 2.8 - turn / 220.0, -1.6, 1.6) * sway;
        float vertical = (float) Math.clamp(-forward * 1.5 - velocity.y * 1.5 + nod / 280.0, -1, 1) * sway;
        float root = 1 - (float) Math.exp(-seconds * 16);
        float tip = 1 - (float) Math.exp(-seconds * 4.8);
        veilRootX += (Math.clamp(lateral, -1, 1) - veilRootX) * root;
        veilRootY += (vertical - veilRootY) * root;
        veilTipX += (veilRootX - veilTipX) * tip;
        veilTipY += (veilRootY - veilTipY) * tip;
        veilPace += ((float) Math.min(1, velocity.horizontalLength() * 3.2) - veilPace) * tip;
    }

    /** Luftzug an einer brennenden Gestalt: wie an der Hand, nur aus ihrer eigenen Bewegung (Blöcke je Tick) */
    static final class Wind {
        float rootX, rootY, tipX, tipY, pace;
        private long frame;

        void move(double x, double y, double z, float cameraYaw, float sway, boolean reset) {
            long now = System.nanoTime();
            if (reset || now - frame > 350_000_000L) rootX = rootY = tipX = tipY = pace = 0;
            float seconds = Math.clamp((now - frame) / 1e9f, 0.001f, 0.1f);
            frame = now;
            double yaw = Math.toRadians(cameraYaw), sideways = x * -Math.cos(yaw) + z * -Math.sin(yaw);
            boolean opal = fireStyle(Visuals.settings) == 3; // Opal zählt die Richtung andersherum (siehe lean)
            float goalX = (float) Math.clamp(sideways * (opal ? -2.8 * sway : 5 * (0.4 + sway)) + (opal ? 0 : Math.sin(now * 4.8e-9) * 0.055 * sway), -1, 1);
            float goalY = (float) Math.clamp(-y * (opal ? 1.5 : 0.7) * sway, -1, 1);
            float root = 1 - (float) Math.exp(-seconds * 12), tip = 1 - (float) Math.exp(-seconds * 4.8);
            rootX += (goalX - rootX) * root;
            rootY += (goalY - rootY) * root;
            tipX += (rootX - tipX) * tip;
            tipY += (rootY - tipY) * tip;
            pace += ((float) Math.min(1, Math.hypot(x, z) * 3.2) - pace) * tip;
        }
    }

    private static Method instance, inUse;
    private static long packChecked = Long.MIN_VALUE / 2;
    private static boolean packInUse;
    private static boolean missing;

    /** Läuft gerade ein Iris-Shaderpack? Über die öffentliche Iris-API, per Reflexion (Iris ist kein Compile-Abhängigkeit) */
    static boolean irisPack() {
        if (missing) return false;
        // viele Aufrufe je Bild: das Ergebnis höchstens 0,25 s alt (Reflexion kostet und erzeugt Müll)
        long now = System.nanoTime();
        if (now - packChecked < 250_000_000L) return packInUse;
        packChecked = now;
        try {
            if (instance == null) {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                instance = api.getMethod("getInstance");
                inUse = api.getMethod("isShaderPackInUse");
            }
            return packInUse = (Boolean) inUse.invoke(instance.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            missing = true; // kein Iris: immer der normale Weg
            return false;
        }
    }
}
