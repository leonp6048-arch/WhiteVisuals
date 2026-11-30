package de.whitevisuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** HUD-Editor: Elemente mit der Maus verschieben. Gespeichert wird beim Schließen. */
public final class HudEditorScreen extends Screen {
    private final Settings settings;
    private final Screen parent;
    private Hud.Box dragging;
    private float grabX, grabY;

    /** Für den Spieltest: direkt aus dem Spiel geöffnet */
    public HudEditorScreen(Screen parent) {
        this(Visuals.settings, parent);
    }

    HudEditorScreen(Settings settings, Screen parent) {
        super(Text.translatable("whitevisuals.module.layout"));
        this.settings = settings;
        this.parent = parent;
    }

    private static Hud hud() {
        return Visuals.hud;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x33000000);
        // Feines Raster als Orientierung
        for (int x = width / 2 % 20; x < width; x += 20) context.fill(x, 0, x + 1, height, x == width / 2 ? 0x30FFFFFF : 0x0CFFFFFF);
        for (int y = height / 2 % 20; y < height; y += 20) context.fill(0, y, width, y + 1, y == height / 2 ? 0x30FFFFFF : 0x0CFFFFFF);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        for (Hud.Box box : hud().boxes()) {
            boolean active = dragging != null && dragging.id().equals(box.id()) || contains(box, mouseX, mouseY);
            Ui.round(context, box.x() - 2, box.y() - 2, box.width() + 4, box.height() + 4, 6, active ? 0x1FFFFFFF : 0x0AFFFFFF);
            Ui.outline(context, box.x() - 2, box.y() - 2, box.width() + 4, box.height() + 4, 6, active ? 0xE6FFFFFF : 0x59FFFFFF);
        }
        String hint = Text.translatable("whitevisuals.editor.hint").getString();
        float w = Ui.width(hint) + 20, x = (width - w) / 2, y = height - 46;
        Ui.card(context, x, y, w, 16, 8, 0xFFFFFF, 0.9f);
        Ui.text(context, hint, x + 10, y + 4, 0xFFD6D6DC);
        String reset = Text.translatable("whitevisuals.editor.reset").getString();
        float rw = Ui.width(reset) + 20, rx = (width - rw) / 2, ry = height - 26;
        boolean overReset = mouseX >= rx && mouseX < rx + rw && mouseY >= ry && mouseY < ry + 16;
        Ui.card(context, rx, ry, rw, 16, 8, 0xFFFFFF, 0.9f);
        if (overReset) Ui.outline(context, rx, ry, rw, 16, 8, 0xCCFFFFFF);
        Ui.text(context, reset, rx + 10, ry + 4, 0xFFFFFFFF);
    }

    private static boolean contains(Hud.Box box, double x, double y) {
        return x >= box.x() - 2 && x < box.x() + box.width() + 2 && y >= box.y() - 2 && y < box.y() + box.height() + 2;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        String reset = Text.translatable("whitevisuals.editor.reset").getString();
        float rw = Ui.width(reset) + 20, rx = (width - rw) / 2, ry = height - 26;
        if (click.x() >= rx && click.x() < rx + rw && click.y() >= ry && click.y() < ry + 16) {
            settings.reset(Catalog.MODULES.get("layout"));
            Sounds.play(false, client.options.getSoundVolume(SoundCategory.MASTER));
            return true;
        }
        // Zuletzt gezeichnet liegt oben
        for (int i = hud().boxes().size() - 1; i >= 0; i--) {
            Hud.Box box = hud().boxes().get(i);
            if (!contains(box, click.x(), click.y())) continue;
            if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                settings.set("layout." + box.id() + ".x", "-1");
                settings.set("layout." + box.id() + ".y", "-1");
                return true;
            }
            dragging = box;
            grabX = (float) click.x() - box.x();
            grabY = (float) click.y() - box.y();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging == null) return false;
        // Gespeichert wird die linke obere Ecke in Promille, eingerastet an der Bildmitte
        float x = Math.max(0, Math.min(width - dragging.width(), (float) click.x() - grabX));
        float y = Math.max(0, Math.min(height - dragging.height(), (float) click.y() - grabY));
        if (Math.abs(x + dragging.width() / 2 - width / 2f) < 4) x = width / 2f - dragging.width() / 2;
        settings.set("layout." + dragging.id() + ".x", String.valueOf(Math.round(x / width * 1000)));
        settings.set("layout." + dragging.id() + ".y", String.valueOf(Math.round(y / height * 1000)));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        settings.save();
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
