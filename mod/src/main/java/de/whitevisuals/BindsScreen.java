package de.whitevisuals;

import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

/** Command Binds: je Zeile ein Text und daneben die Taste; die letzte, leere Zeile legt einen neuen Eintrag an */
public final class BindsScreen extends PanelScreen {
    private static final int TALL = 20, KEY_W = 62;
    /** Diese Zeile wartet gerade auf eine Taste */
    private Binds.Bind waiting;
    /** Neuer Eintrag: kommt in die Liste, sobald er Text oder Taste hat */
    private Binds.Bind fresh = new Binds.Bind("", 0);

    public BindsScreen(Screen parent) {
        super("whitevisuals.module.cmdbinds", parent);
        focus = Binds.all().size();
    }

    boolean waiting() {
        return waiting != null;
    }

    private Binds.Bind at(int index) {
        List<Binds.Bind> binds = Binds.all();
        return index < 0 ? null : index < binds.size() ? binds.get(index) : fresh;
    }

    private void keep(Binds.Bind bind) {
        if (bind != fresh || Binds.all().size() >= Binds.LIMIT) return;
        Binds.all().add(bind);
        fresh = new Binds.Bind("", 0);
    }

    @Override
    void draw(DrawContext context, float x, float y, float w, float h, long now) {
        boolean on = Visuals.settings.enabled("cmdbinds");
        float left = x + PAD, right = x + w - PAD, top = y + HEAD + 4, bottom = y + h - 16;
        Ui.icon(context, Ui.Icon.KEYBOARD, left, y + 5, 7, WHITE);
        Ui.bold(context, title.getString(), left + 11, y + 4.5f, WHITE);
        state(context, x, y, w, tr(on ? "whitevisuals.binds.on" : "whitevisuals.binds.off"), on ? 0xFF000000 | GREEN : DIM);
        hit(right - 40, y, 40, HEAD - 3, () -> {
            Visuals.settings.toggle("cmdbinds");
            sound(!on);
        });

        int rows = Binds.all().size() + (Binds.all().size() < Binds.LIMIT ? 1 : 0);
        float offset = scrolled(context, x, top, w, bottom, rows * TALL);
        for (int i = 0; i < rows; i++) {
            float ry = top + i * TALL - offset;
            if (ry + TALL <= top || ry >= bottom) continue;
            int from = spots.size();
            Binds.Bind bind = at(i);
            boolean empty = bind == fresh;
            float kx = right - KEY_W - 14;
            field(context, i, left, ry + 2, kx - 5 - left, bind.text, tr("whitevisuals.binds.hint"), now);
            boolean active = bind == waiting;
            cell(context, kx, ry + 2, KEY_W, 15, active || bind.key != 0);
            if (active) Ui.outline(context, kx, ry + 2, KEY_W, 15, 4.5f, 0x90FFFFFF);
            String label = Ui.fit(active ? "..." : bind.key == 0 ? tr("whitevisuals.binds.key") : Keys.name(bind.key), KEY_W - 8);
            Ui.text(context, label, kx + (KEY_W - Ui.width(label)) / 2, ry + 5.4f, active || bind.key != 0 ? WHITE : DIM);
            hit(kx, ry + 2, KEY_W, 15, () -> waiting = active ? null : bind);
            if (!empty) icon(context, Ui.Icon.CLOSE, right - 8, ry + 9.5f, () -> {
                Binds.all().remove(bind);
                Binds.save();
                sound(false);
            });
            if (my < top || my >= bottom) while (spots.size() > from) spots.removeLast();
        }
        context.disableScissor();
        Ui.text(context, Ui.fit(tr(waiting != null ? "whitevisuals.binds.press" : "whitevisuals.binds.help"), w - 2 * PAD), left, y + h - 12, waiting != null ? WHITE : DIM);
    }

    private void bound(int key) {
        Binds.Bind bind = waiting;
        waiting = null;
        if (key != 0) keep(bind);
        Binds.bind(bind, key);
        if (key != 0 && !Visuals.settings.enabled("cmdbinds")) Visuals.settings.toggle("cmdbinds"); // wer eine Taste vergibt, will sie auch benutzen
        sound(key != 0);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (waiting != null && click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            bound(Keys.mouse(click.button()));
            return true;
        }
        boolean hadKey = waiting != null;
        Binds.Bind before = waiting;
        boolean done = super.mouseClicked(click, doubled);
        if (hadKey && waiting == before) waiting = null; // Klick daneben bricht ab
        return done;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (waiting != null) { // Esc und Rücktaste: keine Taste
            bound(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? 0 : key);
            typedKey = true;
            return true;
        }
        typedKey = false;
        Binds.Bind bind = at(focus);
        if (key == GLFW.GLFW_KEY_ESCAPE) close();
        else if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) focus = Math.min(Binds.all().size(), focus + 1);
        else if (bind != null && input.isPaste()) write(bind, bind.text + client.keyboard.getClipboard());
        else if (bind != null && key == GLFW.GLFW_KEY_BACKSPACE) write(bind, input.hasCtrlOrCmd() ? "" : shorter(bind.text));
        return true;
    }

    /** Das Zeichen der eben gebundenen Taste gehört nicht ins Textfeld */
    private boolean typedKey;

    @Override
    public boolean charTyped(CharInput input) {
        Binds.Bind bind = at(focus);
        if (bind != null && waiting == null && !typedKey && input.isValidChar()) write(bind, bind.text + input.asString());
        typedKey = false;
        return true;
    }

    private void write(Binds.Bind bind, String text) {
        bind.text = Binds.clean(text);
        if (!bind.text.isEmpty()) keep(bind);
        Binds.save();
    }
}
