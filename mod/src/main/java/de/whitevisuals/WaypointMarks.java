package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

/**
 * Schilder der Wegpunkte, scharf im HUD statt als Schrift in der Welt. WorldFx meldet beim Zeichnen der Welt jeden Punkt an,
 * draw() zeichnet ihn im gewählten Stil: beacon, wppin, compact, minimal, wpcrystal, wpring.
 */
final class WaypointMarks {
    private WaypointMarks() {}

    private record Mark(String style, float x, float y, double distance, Ui.Icon icon, String label, float fade) {}

    private static final List<Mark> MARKS = new ArrayList<>();

    static void add(String style, Vec3d at, double distance, Ui.Icon icon, String label, float fade) {
        float[] spot = Tags.project(at);
        if (spot != null && fade > 0.02f && MARKS.size() < 128) MARKS.add(new Mark(style, spot[0], spot[1], distance, icon, label, fade));
    }

    private record Tnt(float x, float y, double distance, int color, double seconds, float left) {}

    private static final List<Tnt> TNT = new ArrayList<>();

    static void tnt(Vec3d at, double distance, int color, double seconds, float left) {
        float[] spot = Tags.project(at);
        if (spot != null && TNT.size() < 24) TNT.add(new Tnt(spot[0], spot[1], distance, color, seconds, left));
    }

    /** Restzeit in einem runden Glas, der Ring darum läuft mit der Zündschnur ab */
    static void drawTnt(DrawContext context) {
        TNT.sort((a, b) -> Double.compare(b.distance(), a.distance()));
        Matrix3x2fStack m = context.getMatrices();
        for (Tnt t : TNT) {
            m.pushMatrix();
            m.translate(t.x() * context.getScaledWindowWidth(), t.y() * context.getScaledWindowHeight());
            float s = (float) Math.max(0.6, Math.min(1.15, 1.25 - t.distance() / 40)), urgent = t.left() < 0.25f ? 1 + 0.06f * (float) Math.sin(t.seconds() * 25) : 1;
            m.scale(s * urgent, s * urgent);
            Ui.round(context, -12, -12, 24, 24, 12, Ui.alpha(0x0B0C10, 0.78f));
            Ui.circle(context, -12, -12, 24, 1.4f, Ui.alpha(0xFFFFFF, 0.12f));
            arc(context, 11.3f, t.left(), 1.5f, t.color());
            String value = String.format(java.util.Locale.ROOT, "%.1f", t.seconds());
            Ui.bold(context, value, -Ui.boldWidth(value) / 2f, -4.6f, Ui.alpha(Ui.mix(t.color(), 0xFFFFFF, 0.45f), 1));
            m.popMatrix();
        }
        TNT.clear();
    }

    /** Kreisbogen von oben im Uhrzeigersinn, share 0…1 */
    static void arc(DrawContext context, float r, float share, float line, int color) {
        int steps = Math.round(r * 8), filled = Math.round(steps * Math.max(0, Math.min(1, share)));
        for (int i = 0; i < filled; i++) {
            double a = -Math.PI / 2 + Math.PI * 2 * i / steps;
            Ui.round(context, (float) Math.cos(a) * r - line / 2, (float) Math.sin(a) * r - line / 2, line, line, line / 2, Ui.alpha(color, 1));
        }
    }

    static void clear() {
        MARKS.clear();
        TNT.clear();
    }

    static void draw(DrawContext context) {
        MARKS.sort((a, b) -> Double.compare(b.distance(), a.distance())); // nahe zuletzt, also obenauf
        Ui.light = Ui.lightOn();
        float before = Ui.fade, width = context.getScaledWindowWidth(), height = context.getScaledWindowHeight();
        Matrix3x2fStack m = context.getMatrices();
        for (Mark mark : MARKS) {
            float cx = width / 2, cy = height / 2, x = mark.x() * width, y = mark.y() * height;
            boolean aimed = Math.hypot(x - cx, y - cy) < 26; // angeschaut: Name erscheint auch in den knappen Stilen
            m.pushMatrix();
            m.translate(x, y);
            float s = (float) Math.max(0.78, Math.min(1, 1.08 - mark.distance() / 500));
            m.scale(s, s);
            Ui.fade = before * mark.fade();
            one(context, mark, aimed);
            m.popMatrix();
        }
        Ui.fade = before;
        Ui.light = false;
        MARKS.clear();
    }

    /** Schwarzes Schild, weiße Schrift; die Farbe des Punkts trägt nur sein Zeichen in der Welt */
    private static void one(DrawContext context, Mark mark, boolean aimed) {
        String meters = distance(mark.distance()), label = mark.label(), both = label == null ? meters : label + "  " + meters;
        switch (mark.style()) {
            case "wppin" -> { // Kartennadel: runder Kopf mit Symbol, Spitze genau auf dem Punkt
                for (int i = 0; i < 6; i++) { // Spitze, nach unten schmaler
                    float w = 6 * (1 - i / 6f);
                    Ui.round(context, -w / 2, -6 + i, w, 1.4f, 0.4f, BLACK);
                }
                Ui.round(context, -8, -21, 16, 16, 8, BLACK);
                Ui.icon(context, mark.icon(), -4, -17, 8, WHITE);
                plate(context, null, aimed ? both : meters, 3);
            }
            case "compact" -> { // nur Symbol im Quadrat, Entfernung klein darunter
                Ui.round(context, -8, -8, 16, 16, 5, BLACK);
                Ui.icon(context, mark.icon(), -4, -4, 8, WHITE);
                plate(context, null, aimed ? both : meters, 10);
            }
            case "minimal" -> plate(context, mark.icon(), aimed ? both : meters, -6.5f); // der Name kommt erst beim Hinsehen
            case "wpcrystal", "wpring" -> plate(context, null, both, -8); // das Zeichen steht in der Welt
            default -> plate(context, mark.icon(), both, -6.5f); // beacon
        }
    }

    private static final int BLACK = 0xD9000000, WHITE = 0xFFFFFFFF;

    /** Eine Zeile mittig auf Schwarz, davor auf Wunsch das Symbol */
    private static void plate(DrawContext context, Ui.Icon icon, String value, float y) {
        float lead = icon == null ? 5 : 15, w = lead + Ui.width(value) + 5, x = -w / 2;
        Ui.round(context, x, y, w, 13, 4.5f, BLACK);
        if (icon != null) Ui.icon(context, icon, x + 5, y + 3, 7, WHITE);
        Ui.text(context, value, x + lead, y + 2.4f, WHITE);
    }

    static String distance(double blocks) {
        return blocks < 1000 ? Math.round(blocks) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", blocks / 1000);
    }
}
