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
 * Events-Menü, gebaut wie eine Spalte des Modulmenüs: Kopf mit Linie, darunter eine Zeile je Ereignis.
 * Der Pfeil rechts legt „/an&lt;Nummer&gt;“ in die Chatzeile; abschicken musst du selbst. Nichts geht von allein an den Server.
 */
public final class EventsScreen extends Screen {
    private static final int ROW = 18, HEAD = 18, PAD = 8, WHITE = 0xFFF2F6FA, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private static final String[] TABS = {"whitevisuals.events.tab.current", "whitevisuals.events.tab.upcoming", "whitevisuals.events.tab.mines"};

    /** Klickfläche des letzten Bildes: gezeichnet und getroffen wird immer dieselbe Stelle */
    private record Spot(float x, float y, float w, float h, Runnable action) {}

    private final Screen parent;
    private final Anim shown = new Anim(240, 0, true);
    private final Anim scroll = new Anim(160, 0, false);
    private final List<Spot> spots = new ArrayList<>();
    private int tab = 1, group;
    private boolean filters, numbersFocused;
    /** 0 Suche, 1 Name, 2 Minuten; -1 nichts */
    private int focus = -1;
    private String search = "", name = "", minutes = "10";
    private float scrollGoal;
    private int mx, my;

    public EventsScreen(Screen parent) {
        super(Text.translatable("whitevisuals.events.title"));
        this.parent = parent;
        FtFilters.load();
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private static boolean inTab(FtHelper.Entry e, int tab, long now) {
        return tab == 2 ? e.mine() : !e.mine() && e.running(now) == (tab == 0);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        shown.target(1);
        float outer = Ui.fade, size = Ui.em, appear = shown.value();
        Ui.em = 6; // Schriftgrad der Modulzeilen
        Ui.fade = outer * appear; // im Menü blendet schon dessen Fenster
        try {
            draw(context, mouseX, mouseY, appear);
        } finally {
            Ui.fade = outer;
            Ui.em = size;
        }
    }

    private void draw(DrawContext context, int mouseX, int mouseY, float appear) {
        long now = System.currentTimeMillis();
        boolean embedded = MenuScreen.embeddedNow(this); // im Menü liegt schon dessen Glas darunter: keine zweite Karte
        float w = embedded ? width : Math.min(330, width - 16), h = embedded ? height : Math.min(height - 20, 260);
        float x = (width - w) / 2, y = (height - h) / 2 + (embedded ? 0 : (1 - appear) * 10);
        mx = mouseX;
        my = mouseY;
        spots.clear();
        if (!embedded) Ui.round(context, x, y, w, h, 8, Ui.alpha(0x0E0F12, 0.9f));
        List<FtHelper.Entry> all = FtFilters.rows(now);
        long running = all.stream().filter(e -> e.running(now)).count();

        // Kopf wie bei den Spalten: Symbol, Titel, Linie (heller Teil = Anteil der laufenden Events)
        if (filters) {
            hit(x + 4, y + 2, 60, 14, this::leaveOptions);
            Ui.text(context, "‹", x + PAD + 1, y + 4.5f, WHITE);
        } else Ui.icon(context, Ui.Icon.CLOCK, x + PAD, y + 5, 7, WHITE);
        Ui.bold(context, filters ? FtFilters.label("filters") : tr("whitevisuals.events.title"), x + PAD + 11, y + 4.5f, WHITE);
        boolean live = FtFeed.live(now);
        String state = FtFilters.label(!Visuals.on("fthelper") ? "off" : live ? "live" : "local");
        float sx = x + w - PAD - Ui.width(state);
        Ui.text(context, state, sx, y + 4.5f, SOFT);
        Ui.round(context, sx - 7, y + 7, 3, 3, 1.5f, live ? 0xFF000000 | Ui.AURORA : DIM);
        Ui.round(context, x + PAD, y + HEAD - 2, w - 2 * PAD, 1, 0.5f, 0x21FFFFFF);
        if (running > 0) Ui.round(context, x + PAD, y + HEAD - 2, (w - 2 * PAD) * running / all.size(), 1, 0.5f, 0xEBFFFFFF);

        if (filters) options(context, x, y + HEAD, w, h - HEAD, now);
        else list(context, x, y + HEAD, w, h - HEAD, all, now);
    }

    private void list(DrawContext context, float x, float y, float w, float h, List<FtHelper.Entry> all, long now) {
        float left = x + PAD, right = x + w - PAD;
        // Reiter mit Anzahl; rechts Filter, Aktualisieren und Suche
        float tx = left;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            String label = tr(TABS[i]), count = String.valueOf(all.stream().filter(e -> inTab(e, index, now)).count());
            float tw = Ui.width(label) + Ui.width(count) * 0.8f + 15;
            cell(context, tx, y + 4, tw, 15, tab == i);
            Ui.text(context, label, tx + 5, y + 7.5f, tab == i ? WHITE : SOFT);
            MenuScreen.sized(context, count, tx + 9 + Ui.width(label), y + 11.8f, 0.8f, tab == i ? SOFT : DIM);
            hit(tx, y + 4, tw, 15, () -> {
                tab = index;
                scrollGoal = 0;
                Sounds.play(true, volume());
            });
            tx += tw + 3;
        }
        float ix = right - 15;
        cell(context, ix, y + 4, 15, 15, false);
        Ui.icon(context, Ui.Icon.SLIDERS, ix + 4, y + 8, 7, over(ix, y + 4, 15, 15) ? WHITE : SOFT);
        hit(ix, y + 4, 15, 15, () -> {
            filters = true;
            focus = -1;
            scrollGoal = 0;
            Sounds.play(true, volume());
        });
        float searchW = Math.min(80, ix - 3 - tx);
        field(context, 0, ix - 3 - searchW, y + 4, searchW, search, tr("whitevisuals.events.search"), now);

        List<FtHelper.Entry> rows = new ArrayList<>();
        String needle = search.toLowerCase(Locale.ROOT).trim();
        for (FtHelper.Entry e : all)
            if (inTab(e, tab, now) && (needle.isEmpty() || e.name().toLowerCase(Locale.ROOT).contains(needle) || e.anarchy().contains(needle))) rows.add(e);
        float top = y + 23, bottom = y + h - 22;
        float offset = scrolled(context, x, top, w, bottom, rows.size() * ROW);
        for (int i = 0; i < rows.size(); i++) {
            float ry = top + i * ROW - offset;
            if (ry + ROW > top && ry < bottom) event(context, rows.get(i), left, ry, right - left, now, my >= top && my < bottom);
        }
        context.disableScissor();
        if (rows.isEmpty()) Ui.text(context, FtFilters.label("emptylist"), x + (w - Ui.width(FtFilters.label("emptylist"))) / 2, (top + bottom) / 2 - 4, DIM);

        // Fuß: eigener Timer, eigene löschen, Aktualisieren
        float fy = y + h - 19;
        field(context, 1, left, fy, 92, name, tr("whitevisuals.events.name"), now);
        field(context, 2, left + 95, fy, 30, minutes, tr("whitevisuals.events.minutes"), now);
        button(context, left + 128, fy, tr("whitevisuals.waypoint.add"), true, this::add);
        String refresh = FtFilters.label("refresh"), clear = tr("whitevisuals.events.clearshort");
        float rx = right - Ui.width(refresh) - 12;
        button(context, rx, fy, refresh, false, () -> {
            FtFeed.refresh(client, System.currentTimeMillis());
            Sounds.play(true, volume());
        });
        if (all.stream().anyMatch(FtHelper.Entry::own)) button(context, rx - Ui.width(clear) - 15, fy, clear, false, () -> {
            FtHelper.clearOwn();
            Sounds.play(false, volume());
        });
    }

    /** Eine Zeile wie im Modulmenü: Nummer als Taste, Name, Ort, rechts die Zeit und der Pfeil; laufende Events liegen heller */
    private void event(DrawContext context, FtHelper.Entry e, float x, float y, float w, long now, boolean inList) {
        boolean running = e.running(now), hover = inList && over(x, y, w, ROW), here = e.anarchy().equals(FtHelper.anarchy) && !e.anarchy().equals("?");
        float mid = y + ROW / 2f, text = mid - 4.3f;
        Ui.round(context, x, y + 1, w, ROW - 2, 4.5f, Ui.alpha(0xFFFFFF, (running ? 0.085f : 0.03f) + (hover ? 0.035f : 0)));
        String number = e.own() && !here ? "–" : e.anarchy();
        Ui.outline(context, x + 5, mid - 4.5f, 26, 9, 3.2f, here ? 0xB0FFFFFF : 0x30FFFFFF);
        MenuScreen.sized(context, number, x + 18 - Ui.width(number) * 0.38f, mid, 0.76f, here ? WHITE : SOFT);

        float right = x + w - 16;
        String time = e.timer(now);
        right -= Ui.boldWidth(time);
        boolean soon = !running && e.start() - now < 60_000;
        Ui.bold(context, time, right, text, running ? 0xFF000000 | Ui.AURORA : soon ? WHITE : SOFT);
        // beim Darüberfahren: Eintrag entfernen
        if (hover) {
            float cx = right - 13;
            Ui.icon(context, Ui.Icon.CLOSE, cx + 2, mid - 3, 6, over(cx, y, 11, ROW) ? WHITE : DIM);
            hit(cx, y, 11, ROW, () -> {
                FtHelper.remove(e);
                Sounds.play(false, volume());
            });
            if (!e.anarchy().equals("?")) {
                Ui.text(context, "›", x + w - 10, text, WHITE);
                hit(x, y, w, ROW, () -> client.setScreen(new ChatScreen("/an" + e.anarchy(), false))); // nur vorbereiten, Enter drückst du
            }
        }
        String label = (e.unknown() ? FtFilters.label("soon") : e.name()) + FtFilters.suffix(e), info = FtFilters.label(e.phase(now));
        if (e.at() != null) {
            info = e.at()[0] + " " + e.at()[1] + " " + e.at()[2];
            if (here && client.player != null) info += " · " + Math.round(Math.hypot(e.at()[0] - client.player.getX(), e.at()[2] - client.player.getZ())) + " m";
        }
        float room = right - 16 - (x + 37), infoW = Ui.width(info) * 0.8f;
        boolean fits = !e.unknown() && infoW + 60 < room;
        label = Ui.fit(label, fits ? room - infoW - 8 : room);
        Ui.text(context, label, x + 37, text, e.unknown() ? SOFT : WHITE);
        if (fits) MenuScreen.sized(context, info, right - 16 - infoW, mid, 0.8f, DIM);
    }

    /** Filter: oben vier Schalter, dann die Gruppe wählen, darunter ihre Werte; helle Zeile = an, wie im Modulmenü */
    private void options(DrawContext context, float x, float y, float w, float h, long now) {
        float left = x + PAD, wide = w - 2 * PAD, half = (wide - 3) / 2, quarter = (wide - 9) / 4;
        toggle(context, left, y + 4, half, "FT Events HUD", Visuals.settings.chosen("fthelper"), () -> {
            Visuals.settings.toggle("fthelper");
            Visuals.settings.save();
        });
        toggle(context, left + half + 3, y + 4, half, FtFilters.label("marks"), FtFilters.marks, () -> FtFilters.marks = !FtFilters.marks);
        toggle(context, left, y + 22, half, FtFilters.label("group"), FtFilters.groupSame, () -> FtFilters.groupSame = !FtFilters.groupSame);
        toggle(context, left + half + 3, y + 22, half, FtFilters.label("sort") + ": " + (FtFilters.byNumber ? "#" : "00:00"), true, () -> FtFilters.byNumber = !FtFilters.byNumber);
        for (int i = 0; i < 4; i++) {
            int index = i;
            float tx = left + i * (quarter + 3);
            String label = Ui.fit(FtFilters.label(FtFilters.titles[i]), quarter - 6);
            Ui.text(context, label, tx + (quarter - Ui.width(label)) / 2, y + 47, i == group ? WHITE : over(tx, y + 43, quarter, 15) ? SOFT : DIM);
            Ui.round(context, tx, y + 58, quarter, 1, 0.5f, i == group ? 0xEBFFFFFF : 0x21FFFFFF);
            hit(tx, y + 43, quarter, 16, () -> {
                group = index;
                scrollGoal = 0;
                Sounds.play(true, volume());
            });
        }
        List<String> values = FtFilters.groups.get(group);
        float top = y + 63, bottom = y + h - 22, offset = scrolled(context, x, top, w, bottom, (values.size() + 1) / 2 * ROW);
        boolean inside = my >= top && my < bottom;
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            float vy = top + i / 2 * ROW - offset;
            if (vy + ROW <= top || vy >= bottom) continue;
            int from = spots.size();
            toggle(context, left + i % 2 * (half + 3), vy, half, FtFilters.label(value), FtFilters.selected(group, value), () -> FtFilters.toggle(group, value));
            if (!inside) while (spots.size() > from) spots.removeLast();
        }
        context.disableScissor();
        String exact = FtFilters.exact, hint = FtFilters.label("exact");
        while (Ui.width(exact) > wide - 14 && !exact.isEmpty()) exact = exact.substring(1);
        input(context, left, y + h - 19, wide, exact, hint, numbersFocused, now);
        hit(left, y + h - 19, wide, 15, () -> numbersFocused = true);
    }

    /* ---------- Bausteine ---------- */

    /** Beginnt eine scrollbare Fläche (Aufrufer beendet den Ausschnitt) und liefert den Versatz */
    private float scrolled(DrawContext context, float x, float top, float w, float bottom, float content) {
        float view = bottom - top;
        scrollGoal = Math.max(0, Math.min(scrollGoal, content - view));
        scroll.target(scrollGoal);
        float offset = Math.max(0, Math.min(scroll.value(), Math.max(0, content - view)));
        if (content > view) {
            float bar = Math.max(12, view * view / content);
            Ui.round(context, x + w - 4, top + (view - bar) * offset / (content - view), 1.2f, bar, 0.6f, 0x40FFFFFF);
        }
        context.enableScissor(Math.round(x + PAD - 2), Math.round(top), Math.round(x + w - PAD + 2), Math.round(bottom));
        return offset;
    }

    private void cell(DrawContext context, float x, float y, float w, float h, boolean on) {
        Ui.round(context, x, y, w, h, 4.5f, Ui.alpha(0xFFFFFF, (on ? 0.11f : 0.03f) + (over(x, y, w, h) ? 0.035f : 0)));
    }

    private void toggle(DrawContext context, float x, float y, float w, String label, boolean on, Runnable action) {
        cell(context, x, y + 1, w, ROW - 2, on);
        Ui.text(context, Ui.fit(label, w - 10), x + 5, y + ROW / 2f - 4.3f, on ? WHITE : DIM);
        hit(x, y, w, ROW, () -> {
            action.run();
            FtFilters.save();
            Sounds.play(!on, volume());
        });
    }

    private void button(DrawContext context, float x, float y, String label, boolean main, Runnable action) {
        float w = Ui.width(label) + 12;
        if (main) Ui.round(context, x, y, w, 15, 4.5f, over(x, y, w, 15) ? 0xFFFFFFFF : 0xFF000000 | Ui.ICE);
        else cell(context, x, y, w, 15, false);
        Ui.text(context, label, x + 6, y + 3.4f, main ? 0xFF0A0B0D : over(x, y, w, 15) ? WHITE : SOFT);
        hit(x, y, w, 15, action);
    }

    private void field(DrawContext context, int index, float x, float y, float w, String value, String hint, long now) {
        input(context, x, y, w, value, hint, focus == index, now);
        hit(x, y, w, 15, () -> focus = index);
    }

    private static void input(DrawContext context, float x, float y, float w, String value, String hint, boolean active, long now) {
        Ui.round(context, x, y, w, 15, 4.5f, active ? 0x1CFFFFFF : 0x0DFFFFFF);
        if (active) Ui.outline(context, x, y, w, 15, 4.5f, 0x60FFFFFF);
        if (value.isEmpty() && !active) Ui.text(context, Ui.fit(hint, w - 10), x + 5, y + 3.4f, DIM);
        else {
            String tail = value;
            while (Ui.width(tail) > w - 14 && !tail.isEmpty()) tail = tail.substring(1);
            Ui.text(context, tail + (active && now / 500 % 2 == 0 ? "_" : ""), x + 5, y + 3.4f, WHITE);
        }
    }

    private void hit(float x, float y, float w, float h, Runnable action) {
        spots.add(new Spot(x, y, w, h, action));
    }

    private boolean over(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        focus = -1;
        numbersFocused = false;
        double cx = click.x(), cy = click.y();
        for (Spot s : List.copyOf(spots)) if (cx >= s.x && cx < s.x + s.w && cy >= s.y && cy < s.y + s.h) {
            s.action.run();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollGoal = Math.max(0, scrollGoal - (float) vertical * ROW * 2);
        return true;
    }

    private void leaveOptions() {
        FtFilters.save();
        filters = numbersFocused = false;
        scrollGoal = 0;
        Sounds.play(false, volume());
    }

    private void add() {
        String clean = name.trim();
        boolean ok = !clean.isEmpty() && minutes.matches("\\d{1,4}") && Integer.parseInt(minutes) > 0;
        if (ok) {
            FtHelper.add(FtHelper.anarchy, clean, Integer.parseInt(minutes));
            name = "";
            tab = 1; // der neue Timer liegt unter „kommt noch“
        }
        Sounds.play(ok, volume());
    }

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
    }

    private static String shorter(String value) {
        return value.isEmpty() ? value : value.substring(0, value.length() - 1);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (filters) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) leaveOptions();
            else if (numbersFocused && key == GLFW.GLFW_KEY_BACKSPACE) FtFilters.setNumbers(shorter(FtFilters.exact));
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (focus >= 0) focus = -1;
            else close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) focus = (focus + 1) % 3;
        else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && focus >= 1) add();
        else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (focus == 0) search = shorter(search);
            if (focus == 1) name = shorter(name);
            if (focus == 2) minutes = shorter(minutes);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        if (filters) {
            if (numbersFocused && c.matches("[0-9, ]") && FtFilters.exact.length() < 48) FtFilters.setNumbers(FtFilters.exact + c);
            return true;
        }
        if (focus == 0 && search.length() < 16 && input.isValidChar()) {
            search += c;
            scrollGoal = 0;
        } else if (focus == 1 && name.length() < 24 && input.isValidChar() && !(c.isBlank() && name.isEmpty())) name += c;
        else if (focus == 2 && minutes.length() < 4 && c.matches("\\d")) minutes += c;
        return true;
    }

    /** Für den Spieltest */
    public void testFilters() {
        filters = true;
    }

    /** Für den Spieltest */
    public void testTab(int index, String query) {
        tab = index;
        search = query;
    }

    @Override
    public void close() {
        if (filters) leaveOptions();
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
