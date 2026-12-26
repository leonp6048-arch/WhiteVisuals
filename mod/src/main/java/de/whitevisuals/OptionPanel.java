package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Kleines Fenster mit Einstellungen, für HUD-Editor (Rechtsklick auf ein Element) und Hand-Editor: Schalter, Regler, Auswahl, Farben, Knöpfe */
final class OptionPanel {
    private static final int ROW = 15;
    private static final String[] COLORS = {"accent", "#ffffff", "#8fc4ff", "#4fe3ff", "#4dff88", "#ffd23f", "#ff9a3d", "#ff4d5e", "#ff74d4", "#8f7bff"};

    /** option = aus Catalog (null: Schalter oder Knopf mit eigener Aktion) */
    private record Row(String label, Catalog.Option option, BooleanSupplier on, Runnable action) {}

    private final Settings settings;
    private final String title;
    private final List<Row> rows = new ArrayList<>();
    private final float width;
    private float x, y;
    private Row sliding;
    /** Seiten unter dem Titel (leer = keine), die offene und was beim Wechsel passiert */
    private List<String> tabs = List.of();
    private int tab;
    private java.util.function.IntConsumer pick;

    OptionPanel(Settings settings, String title, float width) {
        this.settings = settings;
        this.title = title;
        this.width = width;
    }

    static String tr(String key) {
        return Text.translatable(key).getString();
    }

    OptionPanel option(String key) {
        Catalog.Option option = Catalog.option(key);
        rows.add(new Row(tr("whitevisuals.option." + key.substring(key.lastIndexOf('.') + 1)), option, null, null));
        return this;
    }

    OptionPanel module(String id) {
        rows.add(new Row(tr("whitevisuals.module." + id), null, () -> settings.chosen(id), () -> settings.toggle(id)));
        return this;
    }

    OptionPanel button(String label, Runnable action) {
        rows.add(new Row(label, null, null, action));
        return this;
    }

    OptionPanel tabs(List<String> names, int open, java.util.function.IntConsumer chosen) {
        tabs = names;
        tab = open;
        pick = chosen;
        return this;
    }

    private float top() {
        return tabs.isEmpty() ? 20 : 37;
    }

    float height() {
        return top() + rows.size() * ROW + 4;
    }

    /** Neben den Punkt legen, aber ganz im Bild */
    OptionPanel at(float px, float py, int screenWidth, int screenHeight) {
        x = Math.max(4, Math.min(screenWidth - width - 4, px));
        y = Math.max(4, Math.min(screenHeight - height() - 4, py));
        return this;
    }

    /** Mausrad: höher als der Bildschirm lässt sich das Fenster hoch und runter schieben */
    void scroll(double amount, int screenHeight) {
        y = Math.max(Math.min(4, screenHeight - height() - 4), Math.min(Math.max(4, y), y + (float) amount * ROW * 2));
    }

    boolean contains(double px, double py) {
        return px >= x && px < x + width && py >= y && py < y + height();
    }

    void draw(DrawContext context, int mouseX, int mouseY) {
        int accent = settings.color(Catalog.ACCENT.key());
        Ui.round(context, x, y, width, height(), 8, Ui.alpha(Ui.matte(), 0.95f));
        Ui.bold(context, Ui.fit(title, width - 16), x + 8, y + 6, 0xFFFFFFFF);
        for (int i = 0; i < tabs.size(); i++) {
            float w = (width - 12) / tabs.size(), tx = x + 6 + i * w;
            boolean open = i == tab, hover = mouseX >= tx && mouseX < tx + w && mouseY >= y + 19 && mouseY < y + 33;
            Ui.round(context, tx + 1, y + 19, w - 2, 14, 5, open ? Ui.alpha(accent, 0.35f) : hover ? 0x26FFFFFF : 0x12FFFFFF);
            String name = Ui.fit(tabs.get(i), w - 6);
            Ui.text(context, name, tx + w / 2 - Ui.width(name) / 2f, y + 22, open ? 0xFFFFFFFF : 0xFFB4B4BE);
        }
        float ry = y + top();
        for (Row row : rows) {
            boolean hover = mouseX >= x && mouseX < x + width && mouseY >= ry && mouseY < ry + ROW;
            if (hover || row == sliding) Ui.round(context, x + 3, ry, width - 6, ROW - 1, 4, 0x14FFFFFF);
            Catalog.Option option = row.option();
            String value = "";
            boolean toggle = option == null ? row.on() != null : option.kind() == Catalog.Kind.TOGGLE;
            if (toggle) {
                boolean on = option == null ? row.on().getAsBoolean() : settings.on(option.key());
                Ui.round(context, x + width - 24, ry + 3, 15, 8, 4, on ? 0xFF000000 | accent : 0x33FFFFFF);
                Ui.round(context, x + width - 24 + (on ? 8 : 1), ry + 4, 6, 6, 3, on && Ui.luminance(accent) > 0.8f ? 0xFF101015 : 0xFFFFFFFF);
            } else if (option != null && option.kind() == Catalog.Kind.SLIDER) {
                value = String.valueOf(Math.round(settings.number(option.key())));
                float track = width - 16, share = (settings.number(option.key()) - option.min()) / (option.max() - option.min());
                Ui.round(context, x + 8, ry + ROW - 3, track, 1.5f, 0.7f, 0x33FFFFFF);
                Ui.round(context, x + 8, ry + ROW - 3, Math.max(1.5f, track * share), 1.5f, 0.7f, 0xFF000000 | accent);
                Ui.round(context, x + 8 + track * share - 2, ry + ROW - 4.2f, 4, 4, 2, 0xFFFFFFFF);
            } else if (option != null && option.kind() == Catalog.Kind.COLOR) {
                Ui.round(context, x + width - 20, ry + 2.5f, 12, 9, 3, 0xFF000000 | settings.color(option.key()));
            } else if (option != null) value = tr("whitevisuals.choice." + settings.get(option.key()));
            value = Ui.fit(value, width / 2);
            if (!value.isEmpty()) Ui.text(context, value, x + width - 8 - Ui.width(value), ry + 3, 0xFF000000 | Ui.mix(accent, 0xFFFFFF, 0.3f));
            float room = width - 18 - (toggle || option != null && option.kind() == Catalog.Kind.COLOR ? 20 : Ui.width(value));
            Ui.text(context, Ui.fit(row.label(), room), x + 8, ry + 3, row.action() != null && row.on() == null ? 0xFFFFFFFF : 0xFFD6D6DC);
            ry += ROW;
        }
    }

    /** true = der Klick galt dem Fenster */
    boolean click(double px, double py, int button) {
        if (!contains(px, py)) return false;
        if (!tabs.isEmpty() && py >= y + 19 && py < y + 33) {
            pick.accept(Math.max(0, Math.min(tabs.size() - 1, (int) ((px - x - 6) / ((width - 12) / tabs.size())))));
            return true;
        }
        int index = (int) Math.floor((py - y - top()) / ROW);
        if (index < 0 || index >= rows.size()) return true;
        Row row = rows.get(index);
        Catalog.Option option = row.option();
        if (option == null) row.action().run();
        else {
            int step = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? -1 : 1;
            switch (option.kind()) {
                case TOGGLE -> settings.set(option.key(), settings.on(option.key()) ? "off" : "on");
                case CHOICE -> settings.set(option.key(), next(Owned.visible(option.key(), option.choices()), settings.get(option.key()), step));
                case COLOR -> settings.set(option.key(), next(List.of(COLORS), settings.get(option.key()), step));
                case SLIDER -> {
                    if (step < 0) settings.set(option.key(), option.fallback()); // Rechtsklick: Vorgabe
                    else {
                        sliding = row;
                        drag(px);
                    }
                }
                default -> { }
            }
        }
        return true;
    }

    private static String next(List<String> choices, String current, int step) {
        return choices.isEmpty() ? current : choices.get(Math.floorMod(Math.max(0, choices.indexOf(current)) + step, choices.size()));
    }

    /** true = es wird gerade ein Regler gezogen */
    boolean drag(double px) {
        if (sliding == null) return false;
        Catalog.Option option = sliding.option();
        double share = Math.max(0, Math.min(1, (px - x - 8) / (width - 16)));
        settings.set(option.key(), String.valueOf(Math.round(option.min() + share * (option.max() - option.min()))));
        return true;
    }

    void release() {
        sliding = null;
    }
}
