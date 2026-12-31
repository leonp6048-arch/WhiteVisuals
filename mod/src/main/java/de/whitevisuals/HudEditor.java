package de.whitevisuals;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * HUD anpassen, solange der Chat offen ist: Anzeigen ziehen, Mausrad ändert die Größe, Rechtsklick öffnet ihre Einstellungen,
 * Rechtsklick ins Leere die Liste aller Anzeigen. Alles daneben gehört weiter dem Chat. Gespeichert wird beim Schließen.
 */
final class HudEditor {
    /** Unterste Zeile: das Eingabefeld des Chats */
    private static final int INPUT = 14;

    private final Settings settings = Visuals.settings;
    private final Screen chat;
    private Hud.Box dragging;
    private float grabX, grabY;
    /** Fenster nach einem Rechtsklick */
    private OptionPanel panel;
    private boolean changed;

    private HudEditor(Screen chat) {
        this.chat = chat;
    }

    static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof ChatScreen) || Visuals.hud == null || client.player == null) return;
            HudEditor editor = new HudEditor(screen);
            ScreenEvents.afterRender(screen).register((shown, context, mouseX, mouseY, delta) -> editor.draw(context, mouseX, mouseY));
            ScreenMouseEvents.allowMouseClick(screen).register((shown, click) -> !editor.click(click));
            ScreenMouseEvents.allowMouseDrag(screen).register((shown, click, dx, dy) -> !editor.drag(click));
            ScreenMouseEvents.allowMouseRelease(screen).register((shown, click) -> !editor.release());
            ScreenMouseEvents.allowMouseScroll(screen).register((shown, x, y, dx, dy) -> !editor.scroll(x, y, dy));
            ScreenEvents.remove(screen).register(shown -> {
                if (editor.changed) editor.settings.save();
            });
        });
    }

    /** Der Chat ist offen: Anzeigen ohne Inhalt zeigen ein Beispiel, damit man sie greifen kann */
    static boolean active() {
        return MinecraftClient.getInstance().currentScreen instanceof ChatScreen;
    }

    private static Hud hud() {
        return Visuals.hud;
    }

    /** Oberste Anzeige unter der Maus (zuletzt gezeichnet liegt oben); null = keine, auch über dem Eingabefeld */
    private Hud.Box at(double x, double y) {
        if (MinecraftClient.getInstance().options.hudHidden || y >= chat.height - INPUT) return null;
        for (int i = hud().boxes().size() - 1; i >= 0; i--) if (contains(hud().boxes().get(i), x, y)) return hud().boxes().get(i);
        return null;
    }

    private void draw(DrawContext context, int mouseX, int mouseY) {
        Hud.Box over = dragging == null ? panel == null ? at(mouseX, mouseY) : null : hud().boxes().stream().filter(box -> box.id().equals(dragging.id())).findFirst().orElse(null);
        Ui.light = Ui.lightOn();
        if (over != null) {
            Ui.round(context, over.x() - 2, over.y() - 2, over.width() + 4, over.height() + 4, 5, 0x14FFFFFF);
            Ui.outline(context, over.x() - 2, over.y() - 2, over.width() + 4, over.height() + 4, 5, 0xB0FFFFFF);
            if (dragging != null && Math.abs(over.x() + over.width() / 2 - chat.width / 2f) < 1) context.fill(chat.width / 2, 0, chat.width / 2 + 1, chat.height, Ui.tone(0x50FFFFFF));
        }
        Ui.light = false;
        if (panel != null) panel.draw(context, mouseX, mouseY);
    }

    /** Module, die in einem Element stecken: die linke Spalte und die Widgets sammeln mehrere */
    private static java.util.List<String> modules(String id) {
        return switch (id) {
            case "column" -> java.util.List.of("watermark", "hitcounter", "cps", "streak", "totems", "speed", "cooldowns");
            case "speedpill" -> java.util.List.of("speed");
            case "eventarrow" -> java.util.List.of("events");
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
        panel.at((float) x, (float) y, chat.width, chat.height);
    }

    /** Alle Anzeigen zum An- und Ausschalten */
    private void all(double x, double y) {
        panel = new OptionPanel(settings, OptionPanel.tr("whitevisuals.editor.all"), 140).option("design.light").option("design.hudstyle").option("design.glassmode");
        for (String module : new String[] {"island", "targethud", "watermark", "speed", "cps", "potions", "inventory", "keystrokes", "hotkeys", 
            "enchants", "itemcounter", "playtime", "compass", "armorhud", "notifications", "coords", "lookat", "date", "countdown", "jumps", "fpsgraph", "speeddial", "macehelper"}) if (Catalog.MODULES.containsKey(module)) panel.module(module);
        panel.button(OptionPanel.tr("whitevisuals.editor.reset"), () -> settings.reset(Catalog.MODULES.get("layout")));
        panel.at((float) x, (float) y, chat.width, chat.height);
    }

    private static boolean contains(Hud.Box box, double x, double y) {
        return x >= box.x() - 2 && x < box.x() + box.width() + 2 && y >= box.y() - 2 && y < box.y() + box.height() + 2;
    }

    private boolean click(Click click) {
        if (panel != null && panel.click(click.x(), click.y(), click.button())) return changed = true;
        boolean closed = panel != null;
        panel = null;
        Hud.Box box = at(click.x(), click.y());
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (click.y() >= chat.height - INPUT) return false;
            if (box != null) open(box.id(), click.x(), click.y());
            else all(click.x(), click.y());
            return true;
        }
        if (box == null || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return closed;
        dragging = box;
        grabX = (float) click.x() - box.x();
        grabY = (float) click.y() - box.y();
        return true;
    }

    private boolean drag(Click click) {
        if (panel != null && panel.drag(click.x())) return changed = true;
        if (dragging == null) return false;
        // Gespeichert wird die linke obere Ecke in Promille, eingerastet an der Bildmitte
        float x = Math.max(0, Math.min(chat.width - dragging.width(), (float) click.x() - grabX));
        float y = Math.max(0, Math.min(chat.height - dragging.height(), (float) click.y() - grabY));
        if (Math.abs(x + dragging.width() / 2 - chat.width / 2f) < 4) x = chat.width / 2f - dragging.width() / 2;
        settings.set("layout." + dragging.id() + ".x", String.valueOf(Math.round(x / chat.width * 1000)));
        settings.set("layout." + dragging.id() + ".y", String.valueOf(Math.round(y / chat.height * 1000)));
        return changed = true;
    }

    /** Mausrad über einem Element: Größe in 5-%-Schritten (50 … 200 %) */
    private boolean scroll(double mouseX, double mouseY, double vertical) {
        if (panel != null) {
            panel.scroll(vertical, chat.height);
            return true;
        }
        Hud.Box box = at(mouseX, mouseY);
        if (box == null || vertical == 0) return false;
        String key = "layout." + box.id() + ".scale";
        settings.set(key, String.valueOf(Math.max(50, Math.min(200, Math.round(settings.number(key) / 5f) * 5 + (vertical > 0 ? 5 : -5)))));
        return changed = true;
    }

    private boolean release() {
        boolean held = dragging != null;
        dragging = null;
        if (panel != null) panel.release();
        return held;
    }
}
