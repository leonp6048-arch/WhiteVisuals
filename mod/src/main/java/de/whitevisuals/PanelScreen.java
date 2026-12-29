package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;

/** Fenster der Menüleiste (Events, Freunde, Gruppe): Kopf mit Linie, darunter Zeilen wie im Modulmenü; hier die gemeinsamen Bausteine */
abstract class PanelScreen extends Screen {
    static final int ROW = 18, HEAD = 18, PAD = 8, WHITE = 0xFFF2F6FA, SOFT = 0xFF9C9CA6, DIM = 0xFFA2A2AE;
    static final int GREEN = 0x4DFF9A, RED = 0xFF5A66;

    /** Klickfläche des letzten Bildes: gezeichnet und getroffen wird immer dieselbe Stelle */
    record Spot(float x, float y, float w, float h, Runnable action) {}

    final Screen parent;
    private final Anim shown = new Anim(240, 0, true);
    private final Anim scroll = new Anim(160, 0, false);
    final List<Spot> spots = new ArrayList<>();
    /** Aktives Textfeld, -1 = keins */
    int focus = -1;
    float scrollGoal;
    int mx, my;

    PanelScreen(String title, Screen parent) {
        super(Text.translatable(title));
        this.parent = parent;
    }

    static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        shown.target(1);
        boolean light = Ui.light;
        Ui.light = Ui.lightOn();
        float outer = Ui.fade, size = Ui.em, appear = shown.value();
        Ui.em = 6; // Schriftgrad der Modulzeilen
        Ui.fade = outer * appear; // im Menü blendet schon dessen Fenster
        try {
            boolean embedded = MenuScreen.embeddedNow(this); // im Menü liegt schon dessen Glas darunter: keine zweite Karte
            float w = embedded ? width : Math.min(330, width - 16), h = embedded ? height : Math.min(height - 20, 260);
            float x = (width - w) / 2, y = (height - h) / 2 + (embedded ? 0 : (1 - appear) * 10);
            mx = mouseX;
            my = mouseY;
            spots.clear();
            if (!embedded) Ui.round(context, x, y, w, h, 8, Ui.alpha(0x0E0F12, 0.9f));
            draw(context, x, y, w, h, System.currentTimeMillis());
        } finally {
            Ui.fade = outer;
            Ui.em = size;
            Ui.light = light;
        }
    }

    abstract void draw(DrawContext context, float x, float y, float w, float h, long now);

    /** Zustand oben rechts mit Punkt, darunter die Linie der Spalten */
    void state(DrawContext context, float x, float y, float w, String state, int dot) {
        float sx = x + w - PAD - Ui.width(state);
        Ui.text(context, state, sx, y + 4.5f, SOFT);
        Ui.round(context, sx - 7, y + 7, 3, 3, 1.5f, dot);
        Ui.round(context, x + PAD, y + HEAD - 2, w - 2 * PAD, 1, 0.5f, 0x21FFFFFF);
    }

    /** Beginnt eine scrollbare Fläche (Aufrufer beendet den Ausschnitt) und liefert den Versatz */
    float scrolled(DrawContext context, float x, float top, float w, float bottom, float content) {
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

    void cell(DrawContext context, float x, float y, float w, float h, boolean on) {
        Ui.round(context, x, y, w, h, 4.5f, Ui.alpha(0xFFFFFF, (on ? 0.11f : 0.03f) + (over(x, y, w, h) ? 0.035f : 0)));
    }

    static float buttonWidth(String label) {
        return Ui.width(label) + 12;
    }

    void button(DrawContext context, float x, float y, String label, boolean main, Runnable action) {
        float w = buttonWidth(label);
        if (main) Ui.round(context, x, y, w, 15, 4.5f, over(x, y, w, 15) ? 0xFFFFFFFF : 0xFF000000 | Ui.ICE);
        else cell(context, x, y, w, 15, false);
        Ui.text(context, label, x + 6, y + 3.4f, main ? 0xFF0A0B0D : over(x, y, w, 15) ? WHITE : SOFT);
        hit(x, y, w, 15, action);
    }

    static float choiceWidth(String label) {
        return Ui.boldWidth(label) + 20;
    }

    /** Annehmen (grün, Haken) und Ablehnen (rot, Kreuz): getönt, beim Darüberfahren voll in der Farbe */
    void choice(DrawContext context, float x, float y, Ui.Icon icon, String label, int rgb, Runnable action) {
        float w = choiceWidth(label);
        boolean over = over(x, y, w, 14);
        Ui.round(context, x, y, w, 14, 4.5f, Ui.alpha(rgb, over ? 1 : 0.15f));
        if (!over) Ui.outline(context, x, y, w, 14, 4.5f, Ui.alpha(rgb, 0.55f));
        int ink = over ? 0xFF0A0B0D : 0xFF000000 | rgb;
        Ui.icon(context, icon, x + 5, y + 4, 6, ink);
        Ui.bold(context, label, x + 14, y + 2.9f, ink);
        hit(x, y, w, 14, action);
    }

    void icon(DrawContext context, Ui.Icon icon, float x, float mid, Runnable action) {
        Ui.icon(context, icon, x, mid - 3, 6, over(x - 3, mid - 7, 12, 14) ? WHITE : DIM);
        hit(x - 3, mid - 7, 12, 14, action);
    }

    void field(DrawContext context, int index, float x, float y, float w, String value, String hint, long now) {
        input(context, x, y, w, value, hint, focus == index, now);
        hit(x, y, w, 15, () -> focus = index);
    }

    static void input(DrawContext context, float x, float y, float w, String value, String hint, boolean active, long now) {
        Ui.round(context, x, y, w, 15, 4.5f, active ? 0x1CFFFFFF : 0x0DFFFFFF);
        if (active) Ui.outline(context, x, y, w, 15, 4.5f, 0x60FFFFFF);
        if (value.isEmpty() && !active) Ui.text(context, Ui.fit(hint, w - 10), x + 5, y + 3.4f, DIM);
        else {
            String tail = value;
            while (Ui.width(tail) > w - 14 && !tail.isEmpty()) tail = tail.substring(1);
            Ui.text(context, tail + (active && now / 500 % 2 == 0 ? "_" : ""), x + 5, y + 3.4f, WHITE);
        }
    }

    /** Kopf des Spielers, wenn er auf demselben Server ist; sonst eine ruhige Kachel mit Anfangsbuchstabe */
    void face(DrawContext context, String player, float x, float y, boolean online) {
        var entry = client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(player);
        if (entry != null) {
            PlayerSkinDrawer.draw(context, entry.getSkinTextures(), Math.round(x), Math.round(y), 10);
            return;
        }
        String letter = player.isEmpty() ? "?" : player.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        Ui.round(context, x, y, 10, 10, 2.5f, online ? 0x30FFFFFF : 0x16FFFFFF);
        Ui.bold(context, letter, x + 5 - Ui.boldWidth(letter) / 2, y + 0.8f, online ? WHITE : DIM);
    }

    void hit(float x, float y, float w, float h, Runnable action) {
        spots.add(new Spot(x, y, w, h, action));
    }

    boolean over(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void sound(boolean good) {
        Sounds.play(good, volume());
    }

    float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
    }

    static String shorter(String value) {
        return value.isEmpty() ? value : value.substring(0, value.length() - 1);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        focus = -1;
        double cx = click.x(), cy = click.y();
        for (Spot s : List.copyOf(spots)) if (cx >= s.x && cx < s.x + s.w && cy >= s.y && cy < s.y + s.h) {
            Sounds.clicked(s.action, volume());
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollGoal = Math.max(0, scrollGoal - (float) vertical * ROW * 2);
        return true;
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
