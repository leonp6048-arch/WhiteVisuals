package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Events-Menü (aus dem Modulmenü): Ereignisse aller Anarchien als Karten in drei Reitern
 * (Текущие = läuft, Предстоящие = kommt noch, Шахты), dazu Suche, eigene Timer und Löschen.
 * Der Knopf rechts legt „/an&lt;Nummer&gt;“ in die Chatzeile; abschicken musst du selbst. Nichts geht von allein an den Server.
 */
public final class EventsScreen extends Screen {
    private static final int W = 300, ROW = 32, GAP = 4, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private static final String[] TABS = {"whitevisuals.events.tab.current", "whitevisuals.events.tab.upcoming", "whitevisuals.events.tab.mines"};
    private final Screen parent;
    private final Anim shown = new Anim(240, 0, true);
    private final Anim scroll = new Anim(160, 0, false);
    private int tab;
    /** 0 Suche, 1 Name, 2 Minuten; -1 nichts */
    private int focus = -1;
    private String search = "", name = "", minutes = "10";
    private float scrollGoal;

    public EventsScreen(Screen parent) {
        super(Text.translatable("whitevisuals.events.title"));
        this.parent = parent;
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float height() {
        return Math.min(height - 20, 260);
    }

    private float top() {
        return (height - height()) / 2f;
    }

    /** Einträge des Reiters, gefiltert nach der Suche (Name oder Anarchie-Nummer) */
    private List<FtHelper.Entry> rows(long now) {
        String needle = search.toLowerCase(Locale.ROOT).trim();
        List<FtHelper.Entry> list = new ArrayList<>();
        for (FtHelper.Entry e : FtHelper.all(true, now)) {
            boolean inTab = switch (tab) {
                case 0 -> !e.mine() && e.running(now);
                case 1 -> !e.mine() && !e.running(now);
                default -> e.mine();
            };
            if (inTab && (needle.isEmpty() || e.name().toLowerCase(Locale.ROOT).contains(needle) || e.anarchy().contains(needle))) list.add(e);
        }
        return list;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        shown.target(1);
        float appear = shown.value();
        Ui.fade = appear;
        try {
            draw(context, mouseX, mouseY, appear);
        } finally {
            Ui.fade = 1;
        }
    }

    private void draw(DrawContext context, int mouseX, int mouseY, float appear) {
        long now = System.currentTimeMillis();
        float x = left(), h = height(), y = top() + (1 - appear) * 10;
        int accent = Visuals.settings.color("fthelper.color");
        if (!MenuScreen.embeddedNow(this)) { // im Menü liegt schon dessen Glas darunter: keine zweite Karte
            Hud.glow(context, x, y, W, h, 14, accent, 0.25f * appear);
            Ui.card(context, x, y, W, h, 14, 0xFFFFFF, 0.95f);
        }

        // Reiter: Текущие / Предстоящие / Шахты
        float tx = x + 16;
        for (int i = 0; i < TABS.length; i++) {
            String label = tr(TABS[i]);
            boolean on = tab == i, over = over(mouseX, mouseY, tx - 2, y + 10, Ui.boldWidth(label) + 4, 14);
            if (on) Ui.bold(context, label, tx, y + 13, WHITE);
            else Ui.text(context, label, tx, y + 13, over ? SOFT : DIM);
            tx += (on ? Ui.boldWidth(label) : Ui.width(label)) + 8;
            if (i < TABS.length - 1) {
                Ui.text(context, "/", tx, y + 13, 0xFF3C3C44);
                tx += Ui.width("/") + 8;
            }
        }
        // Suche rechts
        float sw = 96, sx = x + W - 16 - sw;
        Ui.round(context, sx, y + 9, sw, 16, 8, focus == 0 ? 0x1FFFFFFF : 0x0DFFFFFF);
        if (focus == 0) Ui.outline(context, sx, y + 9, sw, 16, 8, 0x80FFFFFF);
        Ui.icon(context, Ui.Icon.SEARCH, sx + 7, y + 13, 8, DIM);
        String shownSearch = search.isEmpty() && focus != 0 ? tr("whitevisuals.events.search") : search + (focus == 0 && now / 500 % 2 == 0 ? "_" : "");
        Ui.text(context, shownSearch, sx + 19, y + 13, search.isEmpty() ? DIM : WHITE);
        context.fill(Math.round(x + 16), Math.round(y + 32), Math.round(x + W - 16), Math.round(y + 33), 0x14FFFFFF);

        // Karten, scrollbar
        List<FtHelper.Entry> rows = rows(now);
        float listTop = y + 40, listBottom = y + h - 32, view = listBottom - listTop;
        float content = rows.size() * (ROW + GAP) - GAP;
        scrollGoal = Math.max(0, Math.min(scrollGoal, content - view));
        scroll.target(scrollGoal);
        float offset = scroll.value();
        context.enableScissor(Math.round(x + 10), Math.round(listTop), Math.round(x + W - 10), Math.round(listBottom));
        if (rows.isEmpty()) Ui.text(context, tr("whitevisuals.ft.empty"), x + 16, listTop + 6, DIM);
        float ry = listTop - offset;
        for (FtHelper.Entry e : rows) {
            if (ry + ROW >= listTop && ry <= listBottom) card(context, mouseX, mouseY, e, x + 16, ry, W - 32, now, accent, mouseY >= listTop && mouseY < listBottom);
            ry += ROW + GAP;
        }
        context.disableScissor();
        if (content > view) { // schmale Bildlaufleiste
            float bar = Math.max(16, view * view / content), by = listTop + (view - bar) * (offset / (content - view));
            Ui.round(context, x + W - 9, by, 2, bar, 1, 0x40FFFFFF);
        }

        // Fuß: eigener Timer (Name, Minuten, Hinzufügen) und eigene löschen
        float fy = y + h - 24;
        field(context, x + 16, fy, 116, name, tr("whitevisuals.events.name"), focus == 1, now);
        field(context, x + 136, fy, 36, minutes, tr("whitevisuals.events.minutes"), focus == 2, now);
        String add = tr("whitevisuals.waypoint.add");
        float aw = Ui.boldWidth(add) + 18;
        Ui.round(context, x + 176, fy, aw, 16, 8, over(mouseX, mouseY, x + 176, fy, aw, 16) ? 0xFFFFFFFF : 0xE6FFFFFF);
        Ui.bold(context, add, x + 185, fy + 4, 0xFF000000);
        String clear = tr("whitevisuals.events.clearshort");
        float cw = Ui.width(clear) + 16, cx = x + W - 16 - cw;
        boolean overClear = over(mouseX, mouseY, cx, fy, cw, 16);
        Ui.round(context, cx, fy, cw, 16, 8, overClear ? 0x2EFFFFFF : 0x0DFFFFFF);
        Ui.text(context, clear, cx + 8, fy + 4, overClear ? WHITE : SOFT);
    }

    /** Karte: „Анархия / 202“ klein, Name groß, Zeit und Knopf rechts; beim Darüberfahren ✕ zum Entfernen */
    private void card(DrawContext context, int mx, int my, FtHelper.Entry e, float x, float y, float w, long now, int accent, boolean inList) {
        boolean over = inList && over(mx, my, x, y, w, ROW);
        Ui.round(context, x, y, w, ROW, 8, over ? 0x14FFFFFF : 0x0AFFFFFF);
        Ui.outline(context, x, y, w, ROW, 8, over ? 0x33FFFFFF : 0x14FFFFFF);
        Ui.text(context, tr("whitevisuals.events.anarchy") + " / " + e.anarchy(), x + 12, y + 5, SOFT);
        Ui.text(context, e.name(), x + 12, y + 17, e.own() ? SOFT : WHITE);
        // Knopf: legt den Wechselbefehl in die Chatzeile
        float bx = x + w - 28, by = y + 6;
        boolean overButton = over && over(mx, my, bx, by, 20, 20);
        Ui.round(context, bx, by, 20, 20, 6, overButton ? 0x33FFFFFF : 0x0FFFFFFF);
        Ui.icon(context, Ui.Icon.PLAY, bx + 7, by + 6, 8, overButton ? WHITE : SOFT);
        String time = FtHelper.countdown(e, now);
        String right = time == null ? tr("whitevisuals.ft.running") : time;
        float tw = Ui.width(right);
        Ui.text(context, right, bx - 8 - tw, y + 12, time == null ? 0xFF4DFF88 : e.start() - now < 60_000 ? 0xFFFFC34D : SOFT);
        if (over) Ui.icon(context, Ui.Icon.CLOSE, bx - 22 - tw, y + 12, 7, over(mx, my, bx - 26 - tw, y + 6, 16, 20) ? WHITE : DIM);
        if (e.at() != null && client.player != null) {
            double dx = e.at()[0] - client.player.getX(), dz = e.at()[2] - client.player.getZ();
            String where = e.at()[0] + " " + e.at()[1] + " " + e.at()[2] + " · " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " m";
            Ui.text(context, where, x + 12 + Ui.width(tr("whitevisuals.events.anarchy") + " / " + e.anarchy()) + 10, y + 5, DIM);
        }
    }

    private static void field(DrawContext context, float x, float y, float w, String value, String hint, boolean active, long now) {
        Ui.round(context, x, y, w, 16, 8, active ? 0x1FFFFFFF : 0x0DFFFFFF);
        if (active) Ui.outline(context, x, y, w, 16, 8, 0x80FFFFFF);
        if (value.isEmpty() && !active) Ui.text(context, hint, x + 8, y + 4, DIM);
        else Ui.text(context, value + (active && now / 500 % 2 == 0 ? "_" : ""), x + 8, y + 4, WHITE);
    }

    private static boolean over(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        long now = System.currentTimeMillis();
        float x = left(), y = top(), h = height(), mx = (float) click.x(), my = (float) click.y();
        // Reiter
        float tx = x + 16;
        for (int i = 0; i < TABS.length; i++) {
            float lw = (tab == i ? Ui.boldWidth(tr(TABS[i])) : Ui.width(tr(TABS[i])));
            if (over(mx, my, tx - 2, y + 10, lw + 4, 14)) {
                tab = i;
                scrollGoal = 0;
                return true;
            }
            tx += lw + 16 + Ui.width("/");
        }
        focus = over(mx, my, x + W - 112, y + 9, 96, 16) ? 0 : over(mx, my, x + 16, y + h - 24, 116, 16) ? 1 : over(mx, my, x + 136, y + h - 24, 36, 16) ? 2 : -1;
        if (focus >= 0) return true;
        float fy = y + h - 24;
        if (over(mx, my, x + 176, fy, Ui.boldWidth(tr("whitevisuals.waypoint.add")) + 18, 16)) {
            add();
            return true;
        }
        float cw = Ui.width(tr("whitevisuals.events.clearshort")) + 16;
        if (over(mx, my, x + W - 16 - cw, fy, cw, 16)) {
            FtHelper.clearOwn();
            Sounds.play(false, volume());
            return true;
        }
        // Karten
        float listTop = y + 40, listBottom = y + h - 32;
        if (my >= listTop && my < listBottom) {
            float ry = listTop - scroll.value(), cardW = W - 32;
            for (FtHelper.Entry e : rows(now)) {
                if (over(mx, my, x + 16, ry, cardW, ROW)) {
                    float bx = x + 16 + cardW - 28;
                    String time = FtHelper.countdown(e, now);
                    float tw = Ui.width(time == null ? tr("whitevisuals.ft.running") : time);
                    if (over(mx, my, bx, ry + 6, 20, 20)) {
                        client.setScreen(new ChatScreen("/an" + e.anarchy(), false)); // nur vorbereiten, Enter drückst du
                    } else if (over(mx, my, bx - 26 - tw, ry + 6, 16, 20)) {
                        FtHelper.remove(e);
                        Sounds.play(false, volume());
                    }
                    return true;
                }
                ry += ROW + GAP;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollGoal = Math.max(0, scrollGoal - (float) vertical * (ROW + GAP));
        return true;
    }

    private void add() {
        String clean = name.trim();
        boolean ok = !clean.isEmpty() && minutes.matches("\\d{1,4}") && Integer.parseInt(minutes) > 0;
        if (ok) {
            FtHelper.add(FtHelper.anarchy, clean, Integer.parseInt(minutes));
            name = "";
            tab = 1; // neuer Timer liegt in „Предстоящие“
        }
        Sounds.play(ok, volume());
    }

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (focus >= 0) focus = -1;
            else close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) focus = (focus + 1) % 3;
        else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && focus >= 1) add();
        else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (focus == 0 && !search.isEmpty()) search = search.substring(0, search.length() - 1);
            if (focus == 1 && !name.isEmpty()) name = name.substring(0, name.length() - 1);
            if (focus == 2 && !minutes.isEmpty()) minutes = minutes.substring(0, minutes.length() - 1);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        if (focus == 0 && search.length() < 16 && input.isValidChar()) {
            search += c;
            scrollGoal = 0;
        } else if (focus == 1 && name.length() < 24 && input.isValidChar() && !(c.isBlank() && name.isEmpty())) name += c;
        else if (focus == 2 && minutes.length() < 4 && c.matches("\\d")) minutes += c;
        return true;
    }

    /** Für den Spieltest */
    public void testTab(int index, String query) {
        tab = index;
        search = query;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
