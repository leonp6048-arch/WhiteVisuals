package nightclient.lite;

import java.util.ArrayList;
import java.util.List;

/** Modulmenü: drei Karten wie im großen Client, unten eine Leiste mit Suche und Farben. Linksklick schaltet, Rechtsklick belegt eine Taste. */
public final class Menu {
    private static final float COLUMN = 124, GAP = 8, ROW = 20, HEAD = 26;
    private static final int ROWS = 6;
    private static final String[][] TITLES = {{"Anzeige", "Interface", "Інтерфейс", "Интерфейс"}, {"Welt", "World", "Світ", "Мир"}, {"Spieler", "Player", "Гравець", "Игрок"}};
    private static final String[] SEARCH = {"Suchen …", "Search …", "Пошук …", "Поиск …"}, PRESS = {"Taste drücken, Esc löscht", "Press a key, Esc clears", "Натисни клавішу, Esc — скинути", "Нажми клавишу, Esc — сбросить"};
    private final Lite lite = Lite.INSTANCE;
    private final long opened = System.nanoTime();
    private String search = "";
    private Module binding;

    private float left(Draw d) {
        return (d.screenWidth() - (3 * COLUMN + 2 * GAP)) / 2;
    }

    private float top(Draw d) {
        return (lite.platform.height() / d.unit - (HEAD + ROWS * ROW + 5 + 30)) / 2;
    }

    private List<Module> rows(String column) {
        List<Module> out = new ArrayList<>();
        for (Module module : lite.modules.values()) {
            if (module.column.equals(column) && lite.name(module).toLowerCase(java.util.Locale.ROOT).contains(search.toLowerCase(java.util.Locale.ROOT))) out.add(module);
        }
        return out;
    }

    /** Modul unter dem Punkt (Einheiten) oder null */
    private Module at(Draw d, float x, float y) {
        for (int c = 0; c < 3; c++) {
            float cx = left(d) + c * (COLUMN + GAP);
            int row = (int) Math.floor((y - top(d) - HEAD) / ROW);
            List<Module> rows = rows(Lite.COLUMNS[c]);
            if (x >= cx + 5 && x < cx + COLUMN - 5 && row >= 0 && row < rows.size()) return rows.get(row);
        }
        return null;
    }

    /** mouseX, mouseY in Bildschirmpixeln */
    public void render(double mouseX, double mouseY) {
        Platform p = lite.platform;
        Draw d = new Draw(p);
        float t = Math.min(1, (System.nanoTime() - opened) / 2.2e8f), mx = (float) mouseX / d.unit, my = (float) mouseY / d.unit;
        d.fade = 1 - (1 - t) * (1 - t) * (1 - t);
        d.offsetY = (1 - d.fade) * 10;
        Module hover = at(d, mx, my);
        int lang = lite.language();
        float top = top(d), height = HEAD + ROWS * ROW + 5;
        String about = binding != null ? PRESS[lang] : hover == null ? "" : lite.text(hover);
        if (!about.isEmpty()) d.text(about, (d.screenWidth() - d.width(about, 1.1f, false)) / 2, top - 12, 0xF2F2F6, 1.1f, false);
        for (int c = 0; c < 3; c++) {
            float x = left(d) + c * (COLUMN + GAP);
            d.round(x - 1, top, COLUMN + 2, height + 2, 9, 0x2E000000);
            d.round(x, top, COLUMN, height, 8, 0xD816171F);
            String title = TITLES[c][lang];
            d.text(title, x + (COLUMN - d.width(title, 1.05f, true)) / 2, top + 13, 0xF2F2F6, 1.05f, true);
            float y = top + HEAD;
            for (Module module : rows(Lite.COLUMNS[c])) {
                module.shown += ((module.on ? 1 : 0) - module.shown) * 0.25f;
                boolean over = module == hover;
                d.round(x + 5, y + 1, COLUMN - 10, ROW - 2, 5, Draw.alpha(module == binding ? lite.accent : 0xFFFFFF, module == binding ? 0.4f : 0.03f + 0.13f * module.shown + (over ? 0.05f : 0)));
                float tx = x + 12;
                if (module.key != 0) {
                    String key = p.keyName(module.key);
                    float w = d.width(key, 0.82f, true) + 8;
                    d.round(tx, y + 4.5f, w, 11, 3.5f, 0x30FFFFFF);
                    d.text(key, tx + 4, y + 10, 0xE8EAF0, 0.82f, true);
                    tx += w + 5;
                }
                d.text(lite.name(module), tx, y + 10, 0xFFFFFF, over ? 1 : 0.7f + 0.28f * module.shown, 1, false);
                if (module.shown > 0.02f) d.round(x + COLUMN - 15, y + 8, 4, 4, 2, Draw.alpha(lite.accent, module.shown));
                y += ROW;
            }
        }
        // Leiste: Suche links, Farben rechts
        float x = left(d), w = 3 * COLUMN + 2 * GAP, y = top + height + 9;
        d.round(x - 1, y, w + 2, 22, 9, 0x2E000000);
        d.round(x, y, w, 20, 8, 0xD816171F);
        d.text(search.isEmpty() ? SEARCH[lang] : search + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : ""), x + 12, y + 10, 0xFFFFFF, search.isEmpty() ? 0.5f : 1, 1, false);
        for (int i = 0; i < Lite.ACCENTS.length; i++) {
            float cx = x + w - 12 - (Lite.ACCENTS.length - i) * 13;
            if (lite.accent == Lite.ACCENTS[i]) d.round(cx + 0.5f, y + 4, 12, 12, 6, 0x50FFFFFF);
            d.round(cx + 3, y + 6.5f, 7, 7, 3.5f, 0xFF000000 | Lite.ACCENTS[i]);
        }
        String version = "NightClient Lite " + Lite.VERSION;
        d.text(version, (d.screenWidth() - d.width(version, 0.9f, false)) / 2, y + 32, 0xFFFFFF, 0.5f, 0.9f, false);
    }

    public void click(double mouseX, double mouseY, int button) {
        Draw d = new Draw(lite.platform);
        float x = (float) mouseX / d.unit, y = (float) mouseY / d.unit;
        Module module = at(d, x, y);
        if (binding != null) {
            binding = null;
            return;
        }
        if (module != null) {
            if (button == 0) lite.toggle(module);
            else binding = module;
            return;
        }
        float by = top(d) + HEAD + ROWS * ROW + 5 + 9, end = left(d) + 3 * COLUMN + 2 * GAP - 12;
        int index = Lite.ACCENTS.length - 1 - (int) Math.floor((end - x) / 13);
        if (y >= by && y < by + 20 && x < end && index >= 0) {
            lite.accent = Lite.ACCENTS[index];
            lite.save();
        }
    }

    /** true = Menü schließen */
    public boolean key(int code) {
        int[] known = lite.platform.keys();
        if (binding != null) {
            binding.key = code == known[1] || code == known[2] ? 0 : code;
            binding = null;
            lite.save();
            return false;
        }
        if (code == known[2] && !search.isEmpty()) search = search.substring(0, search.length() - 1);
        return code == known[0] || code == known[1];
    }

    public void type(String text) {
        if (binding == null && search.length() < 18 && !text.isEmpty() && text.charAt(0) >= ' ') search += text;
    }
}
