package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Vorschau in der Welt: beim Öffnen der Einstellungen fährt die Kamera aus der Ich-Sicht um den eigenen Spieler herum nach vorn, er steht
 * im freien Teil des Bildes neben dem Fenster und der Effekt läuft echt an ihm (WorldFx zeichnet stage). Beim Schließen geht es zurück.
 */
public final class PreviewCam {
    private PreviewCam() {}

    /** Effekt, der gerade in einer Schleife am Spieler läuft (null = keiner), und der Beginn der Schleife */
    static String stage;
    static long since;
    private static long arrived;
    /** Die Figur kommt aus dem Menü (Flug-Vorschau): der Spieler in der Welt bleibt weg */
    static boolean empty;
    /** Von Hand gedreht (Grad) */
    static float turn;

    private static boolean on;
    /** Fortschritt der Fahrt 0..1; wo der Spieler im Bild steht: -1 linker Rand, 1 rechter Rand */
    private static float way, middle;
    private static long frame;
    private static Perspective before;

    public static Vec3d pos;
    public static float yaw, pitch;

    /** Jedes Bild aus dem Menü, solange die Vorschau offen ist */
    static void show(String effect, long start, float centre) {
        if (before == null) {
            MinecraftClient client = MinecraftClient.getInstance();
            before = client.options.getPerspective();
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK); // Figur, Cosmetics und Effekte zeigen sich nur in der dritten Person
            middle = centre;
        }
        on = true;
        if (way < 0.8f) arrived = System.currentTimeMillis();
        stage = way < 0.8f ? null : effect; // der Effekt beginnt, wenn die Kamera vor dem Spieler steht
        since = Math.max(start, arrived);
        middle += (centre - middle) * 0.2f;
    }

    /** Bühne statt Welt, 0 bis 1. Mit Shaderpack bleibt die Welt: dort zeichnet Iris in eigene Bilder */
    public static float studio() {
        return before == null || HandShader.irisPack() ? 0 : MathHelper.clamp(way * 2.2f - 0.7f, 0, 1);
    }

    /** Auf der Bühne steht nur der eigene Spieler */
    public static boolean hides(Entity entity) {
        return studio() > 0.5f && entity != MinecraftClient.getInstance().player;
    }

    static float middle() {
        return middle;
    }

    static void hide() {
        on = false;
        stage = null;
    }

    /** Pro Bild aus der Kamera; false = Kamera bleibt, wie sie ist */
    public static boolean move(Entity player, Vec3d eye, float tickProgress) {
        if (before == null) return false;
        long now = System.nanoTime();
        float dt = frame == 0 ? 0 : Math.min(0.1f, (now - frame) / 1e9f);
        frame = now;
        way = MathHelper.clamp(way + (on ? dt / 0.9f : -dt / 0.6f), 0, 1);
        MinecraftClient client = MinecraftClient.getInstance();
        if (!on && way == 0) {
            client.options.setPerspective(before);
            before = null;
            frame = 0;
            turn = 0;
            empty = false;
            return false;
        }
        float k = way * way * way * (way * (way * 6 - 15) + 10);
        boolean first = before.isFirstPerson(), front = before.isFrontView();
        double half = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2), ratio = client.getWindow().getFramebufferWidth() / (double) client.getWindow().getFramebufferHeight();
        double far = MathHelper.lerp(k, first ? 0 : 4, Math.max(2.6, player.getHeight() * 1.05 / half)); // Figur füllt knapp die halbe Bildhöhe
        yaw = player.getYaw(tickProgress) + MathHelper.lerp(k, front ? 180 : 0, 160 + turn);
        pitch = MathHelper.lerp(k, player.getPitch(tickProgress) * (front ? -1 : 1), 7);
        Vec3d pivot = eye.lerp(player.getLerpedPos(tickProgress).add(0, player.getHeight() * 0.52, 0), k);
        Vec3d right = new Vec3d(-Math.cos(Math.toRadians(yaw)), 0, -Math.sin(Math.toRadians(yaw)));
        Vec3d wanted = pivot.subtract(Vec3d.fromPolar(pitch, yaw).multiply(far)).add(right.multiply(-middle * far * half * ratio * k));
        if (studio() > 0.5f) { // die Bühne hat keine Wände
            pos = wanted;
            return true;
        }
        // nie durch Wände; auf derselben Geraden bleibt der Spieler an seiner Stelle im Bild
        var hit = player.getEntityWorld().raycast(new net.minecraft.world.RaycastContext(pivot, wanted, net.minecraft.world.RaycastContext.ShapeType.VISUAL,
            net.minecraft.world.RaycastContext.FluidHandling.NONE, player));
        pos = hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS ? wanted : pivot.lerp(hit.getPos(), 0.9);
        return true;
    }

    /** Eigene Figur erst zeichnen, wenn die Kamera aus dem Kopf heraus ist */
    public static boolean outside(Vec3d eye) {
        return !before.isFirstPerson() || pos.squaredDistanceTo(eye) > 0.5;
    }
}
