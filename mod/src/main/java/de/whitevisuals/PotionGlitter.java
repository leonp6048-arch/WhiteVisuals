package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.ItemStack;

/**
 * Tränke funkeln: kleine vierzackige Glitzer in der Trankfarbe und ein heller Glanz, der schräg über die Flasche läuft.
 * Im Inventar und in der Schnellleiste je Feld, in der Hand unten am Bildrand. Nur Darstellung.
 */
public final class PotionGlitter {
    private PotionGlitter() {}

    private static boolean on(String option) {
        return Visuals.settings != null && Visuals.settings.enabled("potionfx") && Visuals.settings.on(option);
    }

    /** Trankfarbe (RGB) oder -1, wenn kein Trank */
    private static int color(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1;
        PotionContentsComponent potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        return potion == null ? -1 : potion.getColor() & 0xFFFFFF;
    }

    /** Über einem 16×16-Feld (aus DrawContext.drawStackOverlay) */
    public static void slot(DrawContext context, ItemStack stack, int x, int y) {
        int rgb = color(stack);
        if (rgb < 0 || !on("potionfx.slots")) return;
        long now = System.currentTimeMillis();
        int seed = x * 31 + y * 17;
        // Glanz: alle drei Sekunden ein schmaler heller Streifen schräg über das Feld
        float sweep = ((now + seed * 41L) % 3000) / 3000f * 2.2f - 0.6f;
        if (sweep > -0.2f && sweep < 1.2f) {
            for (int row = 0; row < 16; row++) {
                int col = Math.round((sweep + row / 32f) * 16) - row / 2;
                if (col < 0 || col > 15) continue;
                context.fill(x + col, y + row, x + Math.min(16, col + 2), y + row + 1, 0x38FFFFFF);
            }
        }
        sparkles(context, x, y, 16, 16, rgb, seed, Math.round(Visuals.settings.number("potionfx.amount") / 100f * 3), now);
    }

    /** In der Hand: Glitzer über dem Bereich, in dem die Flasche gezeigt wird */
    public static void hand(DrawContext context, MinecraftClient client) {
        if (client.player == null || client.currentScreen != null || !client.options.getPerspective().isFirstPerson() || !on("potionfx.hand")) return;
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        int count = Math.round(Visuals.settings.number("potionfx.amount") / 100f * 9);
        boolean leftMain = client.player.getMainArm() == net.minecraft.util.Arm.LEFT;
        int main = color(client.player.getMainHandStack()), off = color(client.player.getOffHandStack());
        int area = Math.round(h * 0.34f);
        if (main >= 0) sparkles(context, leftMain ? Math.round(w * 0.1f) : Math.round(w * 0.62f), h - area, Math.round(w * 0.28f), area, main, 7, count, now);
        if (off >= 0) sparkles(context, leftMain ? Math.round(w * 0.62f) : Math.round(w * 0.1f), h - area, Math.round(w * 0.28f), area, off, 13, count, now);
    }

    /** count Glitzer im Rechteck: jeder lebt 900 ms, wandert ein wenig nach oben, zieht sich als Kreuz zusammen */
    private static void sparkles(DrawContext context, int x, int y, int w, int h, int rgb, int seed, int count, long now) {
        int light = Ui.mix(rgb, 0xFFFFFF, 0.55f);
        for (int i = 0; i < count; i++) {
            long cycle = (now + i * 377L + seed * 97L) / 900;
            float t = ((now + i * 377L + seed * 97L) % 900) / 900f;
            long hash = (cycle * 0x9E3779B97F4A7C15L) ^ (seed * 31L + i);
            hash ^= hash >>> 31;
            hash *= 0xBF58476D1CE4E5B9L;
            float px = ((hash >>> 8) & 1023) / 1023f, py = ((hash >>> 20) & 1023) / 1023f;
            int cx = x + Math.round(px * (w - 1)), cy = y + Math.round(py * (h - 1) - t * 2);
            float k = (float) Math.sin(t * Math.PI);
            int arm = Math.round(k * (w > 16 ? 3 : 1.6f));
            int alpha = Math.round(k * 235);
            if (alpha < 8) continue;
            int core = (alpha << 24) | 0xFFFFFF, tint = (Math.round(alpha * 0.85f) << 24) | light;
            context.fill(cx, cy, cx + 1, cy + 1, core);
            if (arm > 0) {
                context.fill(cx - arm, cy, cx, cy + 1, tint);
                context.fill(cx + 1, cy, cx + 1 + arm, cy + 1, tint);
                context.fill(cx, cy - arm, cx + 1, cy, tint);
                context.fill(cx, cy + 1, cx + 1, cy + 1 + arm, tint);
            }
        }
    }
}
