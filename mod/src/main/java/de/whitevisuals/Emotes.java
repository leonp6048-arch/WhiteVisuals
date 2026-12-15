package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Emotes der Website (Tänze und Stimmungen) am eigenen Spieler. Posen wie in js/models.js (EMOTES), umgerechnet ins
 * Spielermodell: Website y oben/vorne +z, Spiel y unten/vorne −z → Neigung (pitch) gleich, Drehung (yaw) und Rollen (roll) negativ.
 * Nur bei dir sichtbar; ein Schritt, Sprung, Schlag oder Schaden beendet den Tanz.
 */
public final class Emotes {
    private static String playing;
    private static long started;
    private static Perspective before;

    private Emotes() {}

    /** Alle Emotes für das Rad: Tänze, dann Stimmungen */
    static List<String> all() {
        List<String> list = new ArrayList<>(Cosmetics.names("dances"));
        list.addAll(Cosmetics.names("moods"));
        list.removeIf(id -> !Owned.has(id));
        return list;
    }

    static String playing() {
        return playing;
    }

    public static void play(MinecraftClient client, String id) {
        if (client.player == null) return;
        playing = id;
        started = System.currentTimeMillis();
        if (OnlineClient.online != null) OnlineClient.online.emote(id);
        if (Visuals.settings.on("emotes.camera") && before == null) {
            before = client.options.getPerspective();
            client.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        }
    }

    public static void stop(MinecraftClient client) {
        if (playing != null && OnlineClient.online != null) OnlineClient.online.emote(null);
        playing = null;
        if (before != null) {
            client.options.setPerspective(before);
            before = null;
        }
    }

    /** Pro Tick: Bewegung, Schlag oder Schaden beendet das Emote */
    static void tick(MinecraftClient client) {
        if (playing == null) return;
        var o = client.options;
        boolean moved = o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed()
            || o.jumpKey.isPressed() || o.sneakKey.isPressed() || o.attackKey.isPressed() || o.useKey.isPressed();
        if (client.player == null || moved || client.player.hurtTime > 0 || !Visuals.settings.enabled("emotes")) stop(client);
    }

    public static boolean active(int entityId) {
        return current(entityId) != null;
    }

    /** Laufendes Emote eines Spielers: eigenes oder das eines anderen WhiteVisuals-Spielers (höchstens 60 s) */
    private static Online.Emote current(int entityId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.getId() == entityId) return playing == null ? null : new Online.Emote(playing, started);
        if (OnlineClient.online == null || client.world == null || OnlineClient.online.emotes.isEmpty()) return null;
        if (!(client.world.getEntityById(entityId) instanceof net.minecraft.entity.player.PlayerEntity player)) return null;
        String account = OnlineClient.account(player).toString();
        if (OnlineClient.look(player) == null && !OnlineClient.online.emotes.containsKey(account)) return null;
        // Sichtbarkeit: alle oder nur Freunde
        if (Visuals.settings.get("emotes.visibility").equals("friends") && !(Visuals.friends != null && Visuals.friends.isFriend(player.getName().getString()))) return null;
        Online.Emote emote = OnlineClient.online.emotes.get(account);
        return emote != null && System.currentTimeMillis() - emote.at() < 60_000 && Visuals.settings.on("online.cosmetics") ? emote : null;
    }

    /* Pose: x, y (Pixel), spin, lean, Kopf (x, y, z), Arm rechts (x, z), Arm links, Bein rechts, Bein links */
    private static final int X = 0, Y = 1, SPIN = 2, LEAN = 3, HX = 4, HY = 5, HZ = 6, ARX = 7, ARZ = 8, ALX = 9, ALZ = 10, LRX = 11, LRZ = 12, LLX = 13, LLZ = 14;

    static float[] pose(String id, float t) {
        double s;
        float[] p = new float[15];
        // Ruhehaltung wie rest(t, false)
        double breathe = Math.sin(t * 1.7) * 0.05;
        p[HX] = (float) (Math.sin(t * 0.9) * 0.035);
        p[HY] = (float) (Math.sin(t * 0.6) * 0.14);
        p[ARZ] = (float) (-0.04 - breathe);
        p[ALZ] = (float) (0.04 + breathe);
        switch (id) {
            case "floss" -> {
                s = Math.sin(t * 8);
                double f = Math.signum(Math.cos(t * 8));
                set(p, X, -s * 1.8, LEAN, s * 0.12, ARX, f * 0.55, ARZ, s * 0.9 - 0.15, ALX, f * 0.55, ALZ, s * 0.9 + 0.15, LRZ, s * 0.12, LLZ, s * 0.12);
            }
            case "dab" -> {
                double k = Math.min(1, Math.abs(Math.sin(t * 2)) * 1.6);
                set(p, LEAN, -0.14 * k, HX, 0.55 * k, HY, -0.5 * k, HZ, 0, ARX, -1.9 * k, ARZ, 1.1 * k, ALX, -0.2 * k, ALZ, 2.1 * k);
            }
            case "wave" -> set(p, ARX, 0, ARZ, -2.6 + Math.sin(t * 9) * 0.45, HX, 0, HY, 0.2, HZ, Math.sin(t * 4.5) * 0.12, LEAN, -0.05);
            case "robot" -> {
                double q = Math.floor(t * 4) / 4, sn = Math.sin(q * 5), c = Math.cos(q * 5);
                set(p, SPIN, sn * 0.35, HX, 0, HY, c * 0.6, HZ, 0, ARX, sn > 0 ? -1.57 : 0, ARZ, -0.1, ALX, c > 0 ? -1.57 : 0, ALZ, 0.1, LRX, c * 0.2, LRZ, 0, LLX, -c * 0.2, LLZ, 0);
            }
            case "spin" -> set(p, SPIN, t * 7, Y, Math.abs(Math.sin(t * 7)) * 0.8, ARX, 0, ARZ, -1.55, ALX, 0, ALZ, 1.55);
            case "flex" -> {
                double q = Math.sin(t * 5) * 0.28;
                set(p, ARX, -0.1, ARZ, -2.15 - q, ALX, -0.1, ALZ, 2.15 + q, LEAN, Math.sin(t * 2.5) * 0.08, LRZ, -0.14, LLZ, 0.14);
            }
            case "clap" -> {
                double c = Math.abs(Math.sin(t * 7));
                set(p, ARX, -1.5, ARZ, 0.45 - c * 0.55, ALX, -1.5, ALZ, -0.45 + c * 0.55, Y, Math.abs(Math.sin(t * 3.5)) * 0.5, HX, -0.1, HY, 0, HZ, 0);
            }
            case "disco" -> {
                boolean up = Math.floor(t * 2) % 2 == 0;
                set(p, X, up ? 1 : -1, SPIN, up ? -0.3 : 0.3, LEAN, up ? 0.1 : -0.1, ARX, 0, ARZ, up ? -2.5 : -0.5, ALX, 0, ALZ, up ? 0.5 : 2.5, LRZ, up ? -0.18 : 0, LLZ, up ? 0 : 0.18);
            }
            case "jacks" -> {
                double k = Math.abs(Math.sin(t * 5));
                set(p, Y, k * 2.6, ARX, 0, ARZ, -0.2 - k * 2.5, ALX, 0, ALZ, 0.2 + k * 2.5, LRZ, -k * 0.42, LLZ, k * 0.42);
            }
            case "kicks" -> {
                s = Math.sin(t * 7);
                set(p, Y, Math.abs(s) * 0.9, ARX, -1.35, ARZ, 0.55, ALX, -1.35, ALZ, -0.55, LRX, -Math.max(0, s) * 1.35, LLX, -Math.max(0, -s) * 1.35, LEAN, s * 0.05);
            }
            case "salute" -> set(p, ARX, -2.55, ARZ, 0.6 + Math.sin(t * 2) * 0.03, ALX, 0, ALZ, 0.05, HX, -0.06, HY, 0, HZ, 0, LEAN, -0.03);
            case "shuffle" -> {
                s = Math.sin(t * 9);
                set(p, Y, Math.abs(s) * 0.5, X, s * 0.6, LEAN, s * 0.04, ARX, -0.6, ARZ, -0.3 + s * 0.2, ALX, -0.6, ALZ, 0.3 + s * 0.2,
                    LRZ, -Math.max(0, s) * 0.5, LLZ, Math.max(0, -s) * 0.5);
            }
            case "headbang" -> {
                s = Math.sin(t * 12);
                set(p, HX, 0.35 + s * 0.35, HY, 0, HZ, 0, LEAN, 0.08 + s * 0.06, ARX, -0.4, ARZ, -0.2, ALX, -0.4, ALZ, 0.2);
            }
            case "zombie" -> {
                s = Math.sin(t * 1.5);
                set(p, X, s * 0.4, SPIN, s * 0.15, HX, 0.15, HY, s * 0.25, HZ, s * 0.1, ARX, -1.57, ARZ, -0.05, ALX, -1.57, ALZ, 0.05,
                    LRX, Math.sin(t * 3) * 0.3, LLX, -Math.sin(t * 3) * 0.3);
            }
            case "airguitar" -> {
                double k = Math.abs(Math.sin(t * 7));
                set(p, Y, k * 0.4, LEAN, 0.12, HX, 0.2 + k * 0.2, HY, 0.2, HZ, 0, ARX, -0.8 + Math.sin(t * 14) * 0.25, ARZ, -0.3, ALX, -1.2, ALZ, 0.9, LRZ, -0.15, LLZ, 0.15);
            }
            case "bow" -> {
                double k = Math.min(1, Math.abs(Math.sin(t * 1.6)) * 1.4);
                set(p, LEAN, 0.5 * k, HX, 0.3 * k, HY, 0, HZ, 0, ARX, 0.3 * k, ARZ, -0.05, ALX, 0.3 * k, ALZ, 0.05);
            }
            case "mood_happy" -> set(p, Y, Math.abs(Math.sin(t * 6)) * 2.2, ARX, 0, ARZ, -2.4 - Math.sin(t * 12) * 0.2, ALX, 0, ALZ, 2.4 + Math.sin(t * 12) * 0.2);
            case "mood_angry" -> set(p, X, Math.sin(t * 34) * 0.35, HX, 0.18, HY, Math.sin(t * 17) * 0.12, HZ, 0, ARX, -0.25, ARZ, -0.38, ALX, -0.25, ALZ, 0.38, LRX, Math.sin(t * 9) * 0.25);
            case "mood_sad" -> set(p, LEAN, Math.sin(t * 1.2) * 0.04, HX, 0.45 + Math.sin(t * 2.4) * 0.05, HY, 0, HZ, 0, ARX, -0.12, ARZ, 0.02, ALX, -0.12, ALZ, -0.02);
            case "mood_love" -> set(p, X, Math.sin(t * 2.2) * 1.4, LEAN, Math.sin(t * 2.2) * 0.14, HX, 0, HY, 0, HZ, Math.sin(t * 2.2) * 0.22, ARX, -1.25, ARZ, 0.5, ALX, -1.25, ALZ, -0.5);
            case "mood_wow" -> set(p, Y, Math.max(0, Math.sin(t * 3 % Math.PI * 2)) * 1.6, HX, -0.25, HY, 0, HZ, 0, ARX, -0.5, ARZ, -1.7, ALX, -0.5, ALZ, 1.7);
            case "mood_cool" -> set(p, HX, -0.08, HY, Math.sin(t * 1.4) * 0.35, HZ, 0.06, ARX, -1.1, ARZ, 0.85, ALX, -0.95, ALZ, -0.85, LEAN, 0.05, LLZ, 0.14);
            default -> { }
        }
        return p;
    }

    private static void set(float[] p, double... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) p[(int) pairs[i]] = (float) pairs[i + 1];
    }

    /** Aus dem Modell-Mixin: Glieder in die Pose; Oberkörper neigt sich um die Hüfte (y = 12) */
    public static void pose(PlayerEntityModel model, int entityId) {
        Online.Emote emote = current(entityId);
        if (emote == null) return;
        float[] p = pose(emote.id(), (System.currentTimeMillis() - emote.at()) / 1000f);
        model.head.pitch = p[HX];
        model.head.yaw = -p[HY];
        model.head.roll = -p[HZ];
        limb(model.rightArm, p[ARX], p[ARZ]);
        limb(model.leftArm, p[ALX], p[ALZ]);
        limb(model.rightLeg, p[LRX], p[LRZ]);
        limb(model.leftLeg, p[LLX], p[LLZ]);
        float lean = -p[LEAN];
        if (lean != 0) {
            for (ModelPart part : new ModelPart[] {model.head, model.body, model.rightArm, model.leftArm}) {
                float dx = part.originX, dy = part.originY - 12;
                part.originX = (float) (dx * Math.cos(lean) - dy * Math.sin(lean));
                part.originY = (float) (dx * Math.sin(lean) + dy * Math.cos(lean)) + 12;
                part.roll += lean;
            }
        }
    }

    private static void limb(ModelPart part, float x, float z) {
        part.pitch = x;
        part.yaw = 0;
        part.roll = -z;
    }

    /** Aus dem Renderer-Mixin: ganzer Körper verschoben (Pixel), gehoben und gedreht */
    public static void transform(MatrixStack matrices, int entityId) {
        Online.Emote emote = current(entityId);
        if (emote == null) return;
        float[] p = pose(emote.id(), (System.currentTimeMillis() - emote.at()) / 1000f);
        matrices.translate(p[X] / 16f, p[Y] / 16f, 0);
        if (p[SPIN] != 0) matrices.multiply(RotationAxis.POSITIVE_Y.rotation(p[SPIN]));
    }
}
