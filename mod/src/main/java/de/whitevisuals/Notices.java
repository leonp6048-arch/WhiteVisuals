package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.text.Text;

/**
 * Eigene Meldungen statt der Kacheln des Spiels: oben rechts, was Freunde und Gruppe tun (Kopf oder Symbol, Name, Text), oben
 * mittig der gesperrte Anarchie-Wechsel mit Countdown-Ring. Ohne Bildschirm Teil des HUD, sonst über dem offenen Bildschirm.
 */
final class Notices {
    private static final long SHOWN = 4500, LOCK_SHOWN = 2600;
    private static final int RED = 0xFF5C66, WHITE = 0xFFFFFFFF, SOFT = 0xFFB4BAC6;

    /** player = Name im Spiel für den Kopf, leer = Symbol */
    private record Notice(String title, String text, String player, Ui.Icon icon, int color, long at) {}

    private static final List<Notice> LIST = new ArrayList<>();
    private static long lockedAt;
    private static long lockTotal = 1;

    private Notices() {}

    /** Meldung aus dem Online-Teil: Textschlüssel und Name (Spiel-Thread) */
    static void online(String key, String name) {
        String whole = Text.translatable(key, name).getString(), title = "Aetheris", text = whole, player = "";
        boolean bad = key.contains(".error.") || key.endsWith(".offline"), group = key.contains(".group.") || key.contains("group_") || key.endsWith("_group");
        if (!name.isEmpty() && whole.startsWith(name + " ")) { // „DADEVIL hat einen Wegpunkt geteilt“: Name oben, Rest darunter
            title = name;
            text = whole.substring(name.length() + 1);
            player = name;
            Online.Group own = OnlineClient.online == null ? null : OnlineClient.online.group;
            if (own != null) for (Online.Member member : own.members()) if (member.name().equals(name) && !member.game().isEmpty()) player = member.game();
        } else if (group) {
            title = Text.translatable("whitevisuals.group.title").getString();
        } else if (key.endsWith(".request") || key.endsWith(".sent")) {
            title = Text.translatable("whitevisuals.module.friends").getString();
        }
        Ui.Icon icon = bad ? Ui.Icon.CLOSE : group ? Ui.Icon.GROUP : key.endsWith(".waypoint") || key.endsWith(".shared") ? Ui.Icon.PIN
            : key.endsWith(".request") || key.endsWith(".sent") ? Ui.Icon.PERSON : Ui.Icon.CHECK;
        String shownTitle = title, shownText = text;
        long now = System.currentTimeMillis();
        LIST.removeIf(n -> n.title().equals(shownTitle) && n.text().equals(shownText)); // dieselbe Meldung nicht stapeln
        LIST.addFirst(new Notice(title, text, player, icon, bad ? RED : Visuals.settings.color("design.accent"), now));
        while (LIST.size() > 4) LIST.removeLast();
    }

    /** Anarchie-Wechsel gerade abgelehnt */
    static void locked() {
        long now = System.currentTimeMillis();
        if (now - lockedAt > LOCK_SHOWN) lockTotal = 1;
        lockedAt = now;
    }

    static void draw(DrawContext context) {
        if (Visuals.settings == null) return;
        long now = System.currentTimeMillis();
        LIST.removeIf(n -> now - n.at() > SHOWN);
        if (LIST.isEmpty() && now - lockedAt > LOCK_SHOWN) return;
        float before = Ui.fade;
        Ui.clean = Visuals.settings.get("design.hudstyle").equals("hudclean");
        Ui.hudText(true);
        Ui.light = Ui.lightOn();
        try {
            float y = 8;
            for (Notice notice : LIST) {
                card(context, notice, y, now, before);
                y += 34;
            }
            lock(context, now, before);
        } finally {
            Ui.fade = before;
            Ui.clean = Ui.light = false;
            Ui.hudText(false);
        }
    }

    /** 0 → 1 beim Erscheinen, am Ende zurück */
    private static float show(long age, long life) {
        float in = Math.min(1, age / 260f), out = Math.min(1, (life - age) / 320f);
        return Math.max(0, (1 - (1 - in) * (1 - in) * (1 - in)) * out);
    }

    private static void card(DrawContext context, Notice n, float y, long now, float fade) {
        long age = now - n.at();
        float show = show(age, SHOWN), room = context.getScaledWindowWidth() * 0.45f;
        String title = Ui.fit(n.title(), room), text = Ui.fit(n.text(), room);
        float w = 42 + Math.max(Ui.boldWidth(title), Ui.width(text)), x = context.getScaledWindowWidth() - 8 - w + (1 - show) * 28;
        Ui.fade = fade * show;
        Ui.card(context, x, y, w, 30, 9, n.color(), 0.95f);
        Ui.round(context, x + 6, y + 6, 18, 18, 5, Ui.alpha(n.color(), 0.14f));
        var client = MinecraftClient.getInstance();
        var entry = n.player().isEmpty() || client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(n.player());
        if (entry != null) PlayerSkinDrawer.draw(context, entry.getSkinTextures(), Math.round(x + 7), Math.round(y + 7), 16, Ui.alpha(0xFFFFFF, Ui.fade));
        else Ui.icon(context, n.icon(), x + 10, y + 10, 10, Ui.alpha(n.color(), 1));
        Ui.bold(context, title, x + 30, y + 5.5f, WHITE);
        Ui.text(context, text, x + 30, y + 15.5f, SOFT);
        // läuft unten mit der Restzeit ab
        float left = Math.max(0, 1 - age / (float) SHOWN);
        Ui.round(context, x + 8, y + 28, (w - 16) * left, 0.8f, 0.4f, Ui.alpha(n.color(), 0.7f));
    }

    private static void lock(DrawContext context, long now, float fade) {
        long age = now - lockedAt, left = PvpGuard.left();
        if (age > LOCK_SHOWN || left <= 0) return;
        lockTotal = Math.max(lockTotal, left);
        float show = show(age, LOCK_SHOWN), shake = age < 300 ? (float) Math.sin(age / 22.0) * (1 - age / 300f) * 2.5f : 0;
        String title = Text.translatable("whitevisuals.pvp.title").getString(), text = Text.translatable("whitevisuals.pvp.text").getString(), seconds = String.valueOf(left);
        float w = 46 + Math.max(Ui.boldWidth(title), Ui.width(text)), x = (context.getScaledWindowWidth() - w) / 2 + shake;
        float y = (MinecraftClient.getInstance().currentScreen == null ? Hud.noticeTop() : 8) - (1 - show) * 10;
        Ui.fade = fade * show;
        Ui.card(context, x, y, w, 34, 10, RED, 0.95f);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x + 19, y + 17);
        WaypointMarks.arc(context, 10.5f, 1, 1.5f, Ui.mix(RED, 0x16171B, 0.75f));
        WaypointMarks.arc(context, 10.5f, left / (float) lockTotal, 1.5f, RED);
        Ui.bold(context, seconds, -Ui.boldWidth(seconds) / 2f, -4.8f, WHITE);
        m.popMatrix();
        Ui.bold(context, title, x + 36, y + 7.5f, WHITE);
        Ui.text(context, text, x + 36, y + 17.5f, SOFT);
    }
}
