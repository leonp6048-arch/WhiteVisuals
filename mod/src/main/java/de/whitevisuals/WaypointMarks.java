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

    private record Mark(float x, float y, double distance, int color, Ui.Icon icon, String label, float fade) {}

    private static final List<Mark> MARKS = new ArrayList<>();

    static void add(Vec3d at, double distance, int color, Ui.Icon icon, String label, float fade) {
        float[] spot = Tags.project(at);
        if (spot != null && fade > 0.02f && MARKS.size() < 64) MARKS.add(new Mark(spot[0], spot[1], distance, color, icon, label, fade));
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

    static void draw(DrawContext context, String style) {
        MARKS.sort((a, b) -> Double.compare(b.distance(), a.distance())); // nahe zuletzt, also obenauf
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
            one(context, style, mark, aimed);
            m.popMatrix();
        }
        Ui.fade = before;
        MARKS.clear();
    }

    private static void one(DrawContext context, String style, Mark mark, boolean aimed) {
        int color = mark.color(), white = Ui.alpha(0xF4F5F8, 1), soft = Ui.alpha(0xB9BEC9, 1);
        String meters = distance(mark.distance()), label = mark.label();
        switch (style) {
            case "wppin" -> { // Kartennadel: runder Kopf mit Symbol, Spitze genau auf dem Punkt
                Ui.round(context, -4, -2.2f, 8, 3, 1.5f, Ui.alpha(0x000000, 0.28f));
                for (int i = 0; i < 9; i++) { // Spitze, nach unten schmaler
                    float w = 9.5f * (1 - i / 9f);
                    Ui.round(context, -w / 2, -10 + i, w, 1.6f, 0.4f, Ui.alpha(color, 1));
                }
                Ui.round(context, -9, -25, 18, 18, 9, Ui.alpha(color, 1));
                Ui.round(context, -7, -23, 14, 14, 7, Ui.alpha(0x0D0E12, 0.92f));
                Ui.icon(context, mark.icon(), -4.5f, -20.5f, 9, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.55f), 1));
                centred(context, meters, 5, white, true);
                if (label != null && aimed) centred(context, label, 14, soft, false);
            }
            case "compact" -> { // Plakette: nur Symbol im Glasquadrat, Entfernung klein darunter
                Ui.round(context, -9, -9, 18, 18, 6, Ui.alpha(0x0D0E12, 0.74f));
                Ui.outline(context, -9, -9, 18, 18, 6, Ui.alpha(color, 0.75f));
                Ui.icon(context, mark.icon(), -5, -5, 10, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.35f), 1));
                centred(context, label != null && aimed ? label + "  " + meters : meters, 11, white, false);
            }
            case "minimal" -> { // ein Punkt mit Ring, daneben die Entfernung
                Ui.circle(context, -4, -4, 8, 1, Ui.alpha(color, 0.55f));
                Ui.round(context, -1.8f, -1.8f, 3.6f, 3.6f, 1.8f, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.3f), 1));
                Ui.text(context, label != null && aimed ? label + "  " + meters : meters, 7, -4.5f, white);
            }
            case "wpcrystal", "wpring" -> { // das Zeichen steht in der Welt, hier nur eine ruhige Zeile
                if (label != null) centred(context, label, -12, white, true);
                centred(context, meters, label == null ? -8 : -3, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.35f), 1), false);
            }
            default -> { // beacon: Schild mit Symbol, Name und Entfernung
                float name = label == null ? 0 : Ui.boldWidth(label) + 6, w = 19 + name + Ui.width(meters) + 6, x = -w / 2;
                Ui.round(context, x, -8.5f, w, 17, 6, Ui.alpha(0x0D0E12, 0.74f));
                Ui.outline(context, x, -8.5f, w, 17, 6, Ui.alpha(0xFFFFFF, 0.10f));
                Ui.round(context, x + 3, -5.5f, 11, 11, 3.5f, Ui.alpha(color, 0.22f));
                Ui.icon(context, mark.icon(), x + 5, -3.5f, 7, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.3f), 1));
                if (label != null) Ui.bold(context, label, x + 18, -4.6f, white);
                Ui.text(context, meters, x + 18 + name, -4.6f, soft);
            }
        }
    }

    private static void centred(DrawContext context, String value, float y, int argb, boolean bold) {
        float w = bold ? Ui.boldWidth(value) : Ui.width(value);
        Ui.round(context, -w / 2 - 3, y - 0.5f, w + 6, 10, 4, Ui.alpha(0x0D0E12, 0.5f));
        if (bold) Ui.bold(context, value, -w / 2, y, argb);
        else Ui.text(context, value, -w / 2, y, argb);
    }

    static String distance(double blocks) {
        return blocks < 1000 ? Math.round(blocks) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", blocks / 1000);
    }
}
