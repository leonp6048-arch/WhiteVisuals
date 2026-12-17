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
    /** Fenster nach einem Rechtsklick, und für welches Element (null = Liste aller Widgets) */
    private OptionPanel panel;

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
            if (active) { // Größe als kleines Schild an der oberen Kante
                String size = Math.round(settings.number("layout." + box.id() + ".scale")) + " %";
                float sw = Ui.width(size) + 10, sx = Math.max(2, Math.min(width - sw - 2, box.x() + box.width() / 2 - sw / 2));
                float sy = box.y() > 18 ? box.y() - 17 : box.y() + box.height() + 4;
                Ui.round(context, sx, sy, sw, 12, 6, 0xE6FFFFFF);
                Ui.text(context, size, sx + 5, sy + 2, 0xFF0B0B10);
            }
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
        if (panel != null) panel.draw(context, mouseX, mouseY);
    }

    /** Aus dem Chat: gleich mit dem Fenster des angeklickten Elements öffnen; null = keins getroffen */
    static HudEditorScreen fromChat(double x, double y) {
        for (int i = hud().boxes().size() - 1; i >= 0; i--) {
            Hud.Box box = hud().boxes().get(i);
            if (!contains(box, x, y)) continue;
            HudEditorScreen screen = new HudEditorScreen(Visuals.settings, null);
            screen.openAt = new double[] {x, y};
            screen.openFor = box.id();
            return screen;
        }
        return null;
    }

    private double[] openAt;
    private String openFor;

    @Override
    protected void init() {
        if (openFor != null) open(openFor, openAt[0], openAt[1]);
        openFor = null;
    }

    /** Module, die in einem Element stecken: die linke Spalte und die Widgets sammeln mehrere */
    private static java.util.List<String> modules(String id) {
        return switch (id) {
            case "column" -> java.util.List.of("watermark", "fps", "coords", "saturation", "hitcounter", "cps", "streak", "totems", "speed", "cooldowns");
            case "coordspill" -> java.util.List.of("coords");
            case "speedpill" -> java.util.List.of("speed");
            case "gauge", "badges" -> java.util.List.of("widgets");
            default -> java.util.List.of(id);
        };
    }

    /** Rechtsklick-Fenster: Animation, Hintergrund, Größe und was im Element steht */
    private void open(String id, double x, double y) {
        java.util.List<String> modules = modules(id);
        String name = id.equals("column") ? OptionPanel.tr("whitevisuals.editor.column") : OptionPanel.tr("whitevisuals.module." + modules.get(0));
        panel = new OptionPanel(settings, name, 140).option("layout." + id + ".haanim").option("layout." + id + ".backdrop").option("layout." + id + ".scale");
        for (String module : modules) if (Catalog.MODULES.containsKey(module)) panel.module(module);
        if (modules.size() == 1 && Catalog.MODULES.containsKey(modules.get(0))) {
            int room = 9; // lange Listen (etwa Tastenbelegungen) stehen im Menü
            for (Catalog.Option option : Catalog.MODULES.get(modules.get(0)).options()) {
                if (option.kind() != Catalog.Kind.KEY && room-- > 0) panel.option(option.key());
            }
        }
        panel.button(OptionPanel.tr("whitevisuals.editor.again"), () -> hud().replay(id));
        panel.button(OptionPanel.tr("whitevisuals.reset"), () -> {
            for (String part : new String[] {"x", "y"}) settings.set("layout." + id + "." + part, "-1");
            settings.set("layout." + id + ".scale", "100");
            settings.set("layout." + id + ".haanim", "hapop");
            settings.set("layout." + id + ".backdrop", "on");
        });
        panel.button(OptionPanel.tr("whitevisuals.editor.all"), () -> all(x, y));
        panel.at((float) x, (float) y, width, height);
    }

    /** Alle Anzeigen zum An- und Ausschalten */
    private void all(double x, double y) {
        panel = new OptionPanel(settings, OptionPanel.tr("whitevisuals.editor.all"), 140).option("design.hudstyle").option("design.glassmode");
        for (String module : new String[] {"island", "targethud", "watermark", "fps", "coords", "speed", "cps", "potions", "inventory", "keystrokes", "hotkeys", "arraylist",
            "enchants", "itemcounter", "playtime", "compass", "armorhud", "notifications", "killcards", "widgets"}) if (Catalog.MODULES.containsKey(module)) panel.module(module);
        panel.at((float) x, (float) y, width, height);
    }

    private static boolean contains(Hud.Box box, double x, double y) {
        return x >= box.x() - 2 && x < box.x() + box.width() + 2 && y >= box.y() - 2 && y < box.y() + box.height() + 2;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (panel != null && panel.click(click.x(), click.y(), click.button())) return true;
        panel = null;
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
                open(box.id(), click.x(), click.y());
                return true;
            }
            dragging = box;
            grabX = (float) click.x() - box.x();
            grabY = (float) click.y() - box.y();
            return true;
        }
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) all(click.x(), click.y());
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (panel != null && panel.drag(click.x())) return true;
        if (dragging == null) return false;
        // Gespeichert wird die linke obere Ecke in Promille, eingerastet an der Bildmitte
        float x = Math.max(0, Math.min(width - dragging.width(), (float) click.x() - grabX));
        float y = Math.max(0, Math.min(height - dragging.height(), (float) click.y() - grabY));
        if (Math.abs(x + dragging.width() / 2 - width / 2f) < 4) x = width / 2f - dragging.width() / 2;
        settings.set("layout." + dragging.id() + ".x", String.valueOf(Math.round(x / width * 1000)));
        settings.set("layout." + dragging.id() + ".y", String.valueOf(Math.round(y / height * 1000)));
        return true;
    }

    /** Mausrad über einem Element: Größe in 5-%-Schritten (50 … 200 %) */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        for (int i = hud().boxes().size() - 1; i >= 0; i--) {
            Hud.Box box = hud().boxes().get(i);
            if (!contains(box, mouseX, mouseY) || vertical == 0) continue;
            String key = "layout." + box.id() + ".scale";
            int next = Math.max(50, Math.min(200, Math.round(settings.number(key) / 5f) * 5 + (vertical > 0 ? 5 : -5)));
            settings.set(key, String.valueOf(next));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        if (panel != null) panel.release();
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
