package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Events-Menü, gebaut wie eine Spalte des Modulmenüs: Kopf mit Linie, darunter eine Zeile je Ereignis.
 * Doppelklick auf eine Zeile schickt „/an&lt;Nummer&gt;“ und wechselt so auf die Anarchie (nur auf FunTime). Nichts geht von allein an den Server.
 */
public final class EventsScreen extends PanelScreen {
    private static final String[] TABS = {"whitevisuals.events.tab.current", "whitevisuals.events.tab.upcoming", "whitevisuals.events.tab.mines"};

    private int tab = 1, group;
    private boolean filters, numbersFocused, doubled;
    /** Anarchie des vorigen Klicks: beide Klicks müssen dieselbe Zeile treffen */
    private String picked = "";
    private String search = "", name = "", minutes = "10";

    public EventsScreen(Screen parent) {
        super("whitevisuals.events.title", parent);
        FtFilters.load();
    }

    private static boolean inTab(FtHelper.Entry e, int tab, long now) {
        return tab == 2 ? e.mine() : !e.mine() && e.running(now) == (tab == 0);
    }

    /** Textfelder: 0 Suche, 1 Name, 2 Minuten */
    @Override
    void draw(DrawContext context, float x, float y, float w, float h, long now) {
        FtFeed.tick(client, now); // das Menü lädt selbst: auf jedem Server, auch wenn das HUD aus ist
        List<FtHelper.Entry> all = FtFilters.rows(now);
        long running = all.stream().filter(e -> e.running(now)).count();

        // Kopf wie bei den Spalten: Symbol, Titel, Linie (heller Teil = Anteil der laufenden Events)
        if (filters) {
            hit(x + 4, y + 2, 60, 14, this::leaveOptions);
            Ui.text(context, "‹", x + PAD + 1, y + 4.5f, WHITE);
        } else Ui.icon(context, Ui.Icon.CLOCK, x + PAD, y + 5, 7, WHITE);
        Ui.bold(context, filters ? FtFilters.label("filters") : tr("whitevisuals.events.title"), x + PAD + 11, y + 4.5f, WHITE);
        boolean live = FtFeed.live(now);
        state(context, x, y, w, FtFilters.label(live ? "live" : "local"), live ? 0xFF000000 | Ui.AURORA : DIM);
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
                hit(x, y, w, ROW, () -> join(e.anarchy()));
            }
        }
        String label = (e.unknown() ? FtFilters.label("soon") : e.name()) + FtFilters.suffix(e), info = FtFilters.label(e.phase(now));
        if (e.at() != null) {
            info = e.at()[0] + " " + e.at()[1] + " " + e.at()[2];
            if (here && client.player != null) info += " · " + Math.round(Math.hypot(e.at()[0] - client.player.getX(), e.at()[2] - client.player.getZ())) + " m";
        }
        boolean hint = hover && !here && !e.anarchy().equals("?");
        if (hint) info = !FtHelper.onFuntime() ? tr("whitevisuals.events.onlyft") : PvpGuard.left() > 0 ? PvpGuard.message(PvpGuard.left()).getString() : tr("whitevisuals.events.join");
        float room = right - 16 - (x + 37), infoW = Ui.width(info) * 0.8f;
        boolean fits = (hint || !e.unknown()) && infoW + 60 < room;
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
        toggle(context, left + half + 3, y + 22, half, FtFilters.label("sort") + ": " + (FtFilters.byNumber ? "#" : "00:00"), null, () -> FtFilters.byNumber = !FtFilters.byNumber);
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

    /** Zeile mit Kästchen; on = null: Umschalter zwischen zwei Werten, ohne Kästchen */
    private void toggle(DrawContext context, float x, float y, float w, String label, Boolean on, Runnable action) {
        cell(context, x, y + 1, w, ROW - 2, false);
        if (on != null) Ui.check(context, x + 4, y + (ROW - 9) / 2f, on ? 1 : 0, 1);
        float left = on == null ? 5 : 17;
        Ui.text(context, Ui.fit(label, w - left - 4), x + left, y + ROW / 2f - 4.3f, on == null || on ? WHITE : DIM);
        hit(x, y, w, ROW, () -> {
            action.run();
            FtFilters.save();
            Sounds.play(on == null || !on, volume());
        });
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        numbersFocused = false;
        this.doubled = doubled;
        return super.mouseClicked(click, doubled);
    }

    private void join(String number) {
        boolean go = doubled && number.equals(picked);
        picked = number;
        if (!go) return;
        if (PvpGuard.stop()) return; // Fenster bleibt offen, die Zeile zeigt die Restzeit
        boolean ok = number.matches("\\d+") && FtHelper.onFuntime() && client.getNetworkHandler() != null;
        Sounds.play(ok, volume());
        if (!ok) return;
        client.setScreen(null);
        client.getNetworkHandler().sendChatCommand("an" + number);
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
        super.close();
    }
}
