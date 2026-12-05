package de.whitevisuals;

import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Events-Menü (aus dem Modulmenü): FunTime-Ereignisse und eigene Timer ansehen, anlegen und entfernen.
 * Eingabe: Name, Minuten, Anarchie. Liste: diese Anarchie oder alle. Reine Anzeige, nichts geht an den Server.
 */
public final class EventsScreen extends Screen {
    private static final int W = 280, ROW = 22, MAX_ROWS = 8, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private static final float[] FIELD_W = {118, 40, 40};
    private final Screen parent;
    private final String[] fields = {"", "10", ""};
    private int focus;
    private boolean every;
    private final long opened = System.currentTimeMillis();

    public EventsScreen(Screen parent) {
        super(Text.translatable("whitevisuals.events.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (fields[2].isEmpty()) fields[2] = FtHelper.anarchy.equals("?") ? "" : FtHelper.anarchy;
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float top() {
        return Math.max(10, height / 2f - 110);
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private List<FtHelper.Entry> list(long now) {
        List<FtHelper.Entry> all = FtHelper.all(every, now);
        return all.size() > MAX_ROWS ? all.subList(0, MAX_ROWS) : all;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float appear = Math.min(1, (now - opened) / 220f);
        float x = left(), y = top() + (1 - appear) * 8;
        List<FtHelper.Entry> entries = list(now);
        float h = 128 + Math.max(1, entries.size()) * ROW;
        int accent = Visuals.settings.color("fthelper.color");
        Hud.glow(context, x, y, W, h, 12, accent, 0.35f * appear);
        Ui.card(context, x, y, W, h, 12, 0xFFFFFF, 0.95f * appear);

        // Kopf: Titel, aktuelle Anarchie, Hinweis wenn nicht auf FunTime
        Ui.icon(context, Ui.Icon.CLOCK, x + 12, y + 11, 9, 0xFF000000 | accent);
        Ui.bold(context, tr("whitevisuals.events.title"), x + 25, y + 12, WHITE);
        String where = tr("whitevisuals.ft.anarchy", FtHelper.anarchy);
        Ui.text(context, where, x + W - 12 - Ui.width(where), y + 12, SOFT);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);
        if (!FtHelper.active()) Ui.text(context, tr("whitevisuals.events.offline"), x + 12, y + 32, 0xFFFFC34D);

        // Eingabe: Name, Minuten, Anarchie, Hinzufügen
        String[] labels = {tr("whitevisuals.events.name"), tr("whitevisuals.events.minutes"), "#"};
        float fx = x + 12, fy = y + 46;
        for (int i = 0; i < 3; i++) {
            boolean active = focus == i;
            Ui.round(context, fx, fy, FIELD_W[i], 16, 6, active ? 0x22FFFFFF : 0x12FFFFFF);
            Ui.outline(context, fx, fy, FIELD_W[i], 16, 6, active ? 0xB3FFFFFF : 0x26FFFFFF);
            if (fields[i].isEmpty() && !active) Ui.text(context, labels[i], fx + 6, fy + 4, DIM);
            else Ui.text(context, fields[i] + (active && now / 500 % 2 == 0 ? "_" : ""), fx + 6, fy + 4, WHITE);
            fx += FIELD_W[i] + 4;
        }
        float bw = x + W - 12 - fx;
        Ui.round(context, fx, fy, bw, 16, 6, over(mouseX, mouseY, fx, fy, bw, 16) ? 0xFFFFFFFF : 0xE6FFFFFF);
        String add = tr("whitevisuals.waypoint.add");
        Ui.bold(context, add, fx + (bw - Ui.boldWidth(add)) / 2, fy + 4, 0xFF000000);

        // Umschalter: diese Anarchie / alle
        float ty = y + 70;
        tab(context, mouseX, mouseY, x + 12, ty, tr("whitevisuals.events.current"), !every);
        tab(context, mouseX, mouseY, x + 12 + tabW(tr("whitevisuals.events.current")) + 4, ty, tr("whitevisuals.events.all"), every);

        // Liste
        float ly = y + 92;
        if (entries.isEmpty()) Ui.text(context, tr("whitevisuals.ft.empty"), x + 12, ly + 6, DIM);
        for (FtHelper.Entry e : entries) {
            boolean over = over(mouseX, mouseY, x + 8, ly, W - 16, ROW - 2);
            Ui.round(context, x + 8, ly, W - 16, ROW - 2, 6, over ? 0x1AFFFFFF : 0x0DFFFFFF);
            String time = FtHelper.countdown(e, now);
            boolean soon = time != null && e.start() - now < 60_000;
            Ui.round(context, x + 14, ly + 8, 4, 4, 2, time == null ? 0xFF4DFF88 : soon ? 0xFFFFC34D : 0xFF000000 | accent);
            Ui.text(context, "#" + e.anarchy() + "  " + e.name(), x + 23, ly + 3, e.own() ? SOFT : WHITE);
            String sub = e.at() == null ? tr(e.own() ? "whitevisuals.events.own" : "whitevisuals.events.chat")
                : e.at()[0] + " " + e.at()[1] + " " + e.at()[2] + (client.player == null ? "" : "  ·  " + distance(e.at()) + " m");
            Ui.text(context, sub, x + 23, ly + 11, DIM);
            String right = time == null ? tr("whitevisuals.ft.running") : time;
            Ui.bold(context, right, x + W - 32 - Ui.boldWidth(right), ly + 7, time == null ? 0xFF4DFF88 : WHITE);
            Ui.icon(context, Ui.Icon.CLOSE, x + W - 24, ly + 6, 8, over ? WHITE : SOFT);
            ly += ROW;
        }

        // Fuß: eigene Timer löschen, Befehls-Hinweis
        float foot = y + h - 22;
        String clear = tr("whitevisuals.events.clear");
        float cw = Ui.width(clear) + 20;
        boolean overClear = over(mouseX, mouseY, x + 12, foot, cw, 14);
        Ui.round(context, x + 12, foot, cw, 14, 7, overClear ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, x + 12, foot, cw, 14, 7, overClear ? 0x99FFFFFF : 0x26FFFFFF);
        Ui.text(context, clear, x + 22, foot + 3, WHITE);
        String hint = "/fth add <min> <name>";
        Ui.text(context, hint, x + W - 12 - Ui.width(hint), foot + 3, DIM);
    }

    private static float tabW(String label) {
        return Ui.width(label) + 20;
    }

    private static void tab(DrawContext context, int mx, int my, float x, float y, String label, boolean on) {
        float w = tabW(label);
        Ui.round(context, x, y, w, 14, 7, on ? 0xE6FFFFFF : over(mx, my, x, y, w, 14) ? 0x2EFFFFFF : 0x14FFFFFF);
        if (!on) Ui.outline(context, x, y, w, 14, 7, 0x26FFFFFF);
        Ui.text(context, label, x + 10, y + 3, on ? 0xFF000000 : WHITE);
    }

    private long distance(int[] at) {
        double dx = at[0] - client.player.getX(), dz = at[2] - client.player.getZ();
        return Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    private static boolean over(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        long now = System.currentTimeMillis();
        float x = left(), y = top(), mx = (float) click.x(), my = (float) click.y();
        float fx = x + 12, fy = y + 46;
        for (int i = 0; i < 3; i++) {
            if (over(mx, my, fx, fy, FIELD_W[i], 16)) {
                focus = i;
                return true;
            }
            fx += FIELD_W[i] + 4;
        }
        if (over(mx, my, fx, fy, x + W - 12 - fx, 16)) {
            add();
            return true;
        }
        float tw = tabW(tr("whitevisuals.events.current"));
        if (over(mx, my, x + 12, y + 70, tw, 14)) every = false;
        else if (over(mx, my, x + 16 + tw, y + 70, tabW(tr("whitevisuals.events.all")), 14)) every = true;
        List<FtHelper.Entry> entries = list(now);
        float ly = y + 92;
        for (FtHelper.Entry e : entries) {
            if (over(mx, my, x + W - 30, ly, 22, ROW - 2)) {
                FtHelper.remove(e);
                Sounds.play(false, volume());
                return true;
            }
            ly += ROW;
        }
        float h = 128 + Math.max(1, entries.size()) * ROW;
        if (over(mx, my, x + 12, y + h - 22, Ui.width(tr("whitevisuals.events.clear")) + 20, 14)) {
            FtHelper.clearOwn();
            Sounds.play(false, volume());
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    private void add() {
        String name = fields[0].trim();
        boolean ok = !name.isEmpty() && fields[1].matches("\\d{1,4}") && Integer.parseInt(fields[1]) > 0;
        if (ok) {
            FtHelper.add(fields[2].isEmpty() ? FtHelper.anarchy : fields[2], name, Integer.parseInt(fields[1]));
            fields[0] = "";
            focus = 0;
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
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) focus = (focus + 1) % 3;
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) add();
        else if (key == GLFW.GLFW_KEY_BACKSPACE && !fields[focus].isEmpty()) fields[focus] = fields[focus].substring(0, fields[focus].length() - 1);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        // Name: bis 24 Zeichen; Minuten und Anarchie: nur Ziffern, höchstens 4
        if (focus == 0 ? fields[0].length() < 24 && !c.isBlank() || c.equals(" ") && !fields[0].isEmpty() : fields[focus].length() < 4 && c.matches("\\d")) {
            fields[focus] += c;
        }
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
