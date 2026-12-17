package de.whitevisuals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * Hand-Editor: die Hände direkt im Bild anfassen. Ziehen verschiebt, Umschalt + Ziehen dreht, Mausrad ändert die Größe,
 * Rechtsklick öffnet Lage, Schwung und Leuchten als Regler. Schreibt die Werte von viewmodel, swing und outline.
 */
public final class HandEditorScreen extends Screen {
    private static final String[] MODULES = {"viewmodel", "swing", "outline"};
    private static final String[] BAR = {"main", "off", "both", "swing", "revert", "done"};

    private static final java.util.List<String> TABS = java.util.List.of("pose", "motion", "glow");
    private static final int TOP = 30; // unter der Island

    private final Settings settings;
    private final Screen parent;
    /** Stand beim Öffnen, für „Zurücksetzen“ */
    private final Map<String, String> before = new HashMap<>();
    private final Map<String, Boolean> chosen = new HashMap<>();
    private String mode = "both", tab = "pose";
    private OptionPanel panel;
    private boolean dragging;
    private double startX, startY;
    private final Map<String, Float> start = new HashMap<>();

    /** Für den Spieltest: direkt aus dem Spiel geöffnet */
    public HandEditorScreen(Screen parent) {
        this(Visuals.settings, parent);
    }

    HandEditorScreen(Settings settings, Screen parent) {
        super(Text.translatable("whitevisuals.hands.title"));
        this.settings = settings;
        this.parent = parent;
        for (String module : MODULES) {
            chosen.put(module, settings.chosen(module));
            for (Catalog.Option option : Catalog.MODULES.get(module).options()) before.put(option.key(), settings.get(option.key()));
        }
        if (!settings.chosen("viewmodel")) settings.toggle("viewmodel"); // sonst bewegt sich nichts
    }

    private static String tr(String key) {
        return Text.translatable("whitevisuals.hands." + key).getString();
    }

    private int accent() {
        return settings.color(Catalog.ACCENT.key());
    }

    private boolean mainRight() {
        return client.player == null || client.player.getMainArm() == Arm.RIGHT;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Welt und Hände bleiben klar sichtbar
    }

    /* ---------- Zeichnen ---------- */

    private float barWidth() {
        float w = 6;
        for (String id : BAR) w += Ui.width(tr(id)) + 18;
        return w;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float w = barWidth(), x = (width - w) / 2;
        Ui.round(context, x, TOP, w, 18, 8, 0xD8101015);
        x += 3;
        for (String id : BAR) {
            float bw = Ui.width(tr(id)) + 18;
            boolean active = id.equals(mode), hover = mouseX >= x && mouseX < x + bw && mouseY >= TOP && mouseY < TOP + 18;
            if (active || hover) Ui.round(context, x, TOP + 2.5f, bw, 13, 6, active ? Ui.alpha(accent(), 0.35f) : 0x1FFFFFFF);
            Ui.text(context, tr(id), x + 9, TOP + 5, active || hover ? 0xFFFFFFFF : 0xFFB4B4BE);
            x += bw;
        }
        boolean right = mainRight();
        if (!mode.equals("off")) label(context, tr("main"), right ? 0.78f : 0.22f);
        if (!mode.equals("main")) label(context, tr("off"), right ? 0.22f : 0.78f);
        String hint = client.player != null && client.player.getMainHandStack().isEmpty() ? tr("empty") : tr("hint");
        float hw = Ui.width(hint) + 20;
        Ui.round(context, (width - hw) / 2, height - 46, hw, 16, 7, 0xD8101015);
        Ui.text(context, hint, (width - hw) / 2 + 10, height - 42, 0xFFD6D6DC);
        if (panel != null) panel.draw(context, mouseX, mouseY);
    }

    private void label(DrawContext context, String text, float share) {
        float w = Ui.width(text) + 18, x = width * share - w / 2, y = height * 0.72f;
        Ui.round(context, x, y, w, 13, 6, 0xC8101015);
        Ui.round(context, x + 6, y + 5, 3.5f, 3.5f, 1.7f, 0xFF000000 | accent());
        Ui.text(context, text, x + 13, y + 2.5f, 0xFFFFFFFF);
    }

    /** Fenster links mit drei Seiten: Lage, Schwung, Leuchten */
    private void openPanel() {
        panel = new OptionPanel(settings, tr(mode), 150).tabs(TABS.stream().map(HandEditorScreen::tr).toList(), TABS.indexOf(tab), index -> {
            tab = TABS.get(index);
            openPanel();
        });
        switch (tab) {
            case "pose" -> {
                panel.module("viewmodel");
                for (String axis : mode.equals("off") ? new String[] {"offx", "offy", "offz", "offscale", "offrotx", "offroty", "offrotz"}
                    : new String[] {"x", "y", "z", "scale", "rotx", "roty", "rotz"}) panel.option("viewmodel." + axis);
                if (!mode.equals("off")) panel.button(tr("mirror"), this::mirror);
            }
            case "motion" -> panel.module("swing").option("swing.style").option("swing.pose").option("swing.speed").option("swing.angle").option("swing.tilt").button(tr("swing"), this::swing);
            default -> panel.module("outline").option("outline.mode").option("outline.color").option("outline.color2").option("outline.fill").option("outline.width").option("outline.glow").option("outline.rainbow");
        }
        panel.at(6, TOP + 24, width, height);
    }

    /* ---------- Werte ---------- */

    private void set(String key, float value) {
        Catalog.Option option = Catalog.option("viewmodel." + key);
        settings.set("viewmodel." + key, String.valueOf(Math.round(Math.max(option.min(), Math.min(option.max(), value)))));
    }

    private float at(String key) {
        return start.getOrDefault(key, 0f);
    }

    private void remember() {
        for (Catalog.Option option : Catalog.MODULES.get("viewmodel").options()) {
            if (option.kind() == Catalog.Kind.SLIDER) start.put(option.key().substring("viewmodel.".length()), settings.number(option.key()));
        }
    }

    /** x, y und scale gelten für beide Hände, die Nebenhand hat einen Zuschlag (offx …): bei „Haupthand“ gleicht der Zuschlag die Bewegung aus */
    private void move(float dx, float dy) {
        if (mode.equals("off")) {
            set("offx", at("offx") + dx);
            set("offy", at("offy") + dy);
            return;
        }
        set("x", at("x") + dx);
        set("y", at("y") + dy);
        if (mode.equals("main")) {
            set("offx", at("offx") - (settings.number("viewmodel.x") - at("x")));
            set("offy", at("offy") - (settings.number("viewmodel.y") - at("y")));
        }
    }

    private void turn(float yaw, float pitch) {
        if (!mode.equals("off")) {
            set("roty", wrap(at("roty") + yaw));
            set("rotx", wrap(at("rotx") + pitch));
        }
        if (!mode.equals("main")) {
            set("offroty", wrap(at("offroty") + yaw));
            set("offrotx", wrap(at("offrotx") + pitch));
        }
    }

    private static float wrap(float degrees) {
        return net.minecraft.util.math.MathHelper.wrapDegrees(degrees);
    }

    private void resize(int step) {
        remember();
        if (mode.equals("off")) {
            set("offscale", at("offscale") + step);
            return;
        }
        set("scale", at("scale") + step);
        if (mode.equals("main")) set("offscale", at("offscale") * at("scale") / settings.number("viewmodel.scale"));
    }

    /** Drehung der Haupthand auf die Nebenhand übertragen und deren Zuschläge löschen: beide stehen dann spiegelbildlich */
    private void mirror() {
        for (String axis : new String[] {"x", "y", "z"}) {
            set("off" + axis, 0);
            set("offrot" + axis, settings.number("viewmodel.rot" + axis));
        }
        set("offscale", 100);
    }

    /** Schwung nur zeigen, ohne ihn dem Server zu schicken */
    private void swing() {
        PlayerEntity player = client.player;
        if (player == null) return;
        player.preferredHand = mode.equals("off") ? Hand.OFF_HAND : Hand.MAIN_HAND;
        player.handSwingTicks = -1;
        player.handSwinging = true;
    }

    private void revert() {
        before.forEach(settings::set);
        chosen.forEach((module, on) -> {
            if (settings.chosen(module) != on && !module.equals("viewmodel")) settings.toggle(module);
        });
        panel = null;
    }

    /* ---------- Maus ---------- */

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        if (panel != null && panel.click(mx, my, click.button())) return true;
        float x = (width - barWidth()) / 2 + 3;
        for (String id : BAR) {
            float bw = Ui.width(tr(id)) + 18;
            if (mx >= x && mx < x + bw && my >= TOP && my < TOP + 18) {
                Sounds.play(true, client.options.getSoundVolume(SoundCategory.MASTER));
                switch (id) {
                    case "swing" -> swing();
                    case "revert" -> revert();
                    case "done" -> close();
                    default -> {
                        mode = id;
                        if (panel != null) openPanel();
                    }
                }
                return true;
            }
            x += bw;
        }
        boolean main = mx >= width / 2.0 == mainRight();
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            mode = main ? "main" : "off";
            openPanel();
            return true;
        }
        if (!mode.equals("both")) mode = main ? "main" : "off";
        dragging = true;
        startX = mx;
        startY = my;
        remember();
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (panel != null && panel.drag(click.x())) return true;
        if (!dragging) return false;
        float dx = (float) (click.x() - startX), dy = (float) (click.y() - startY);
        boolean onRight = startX >= width / 2.0;
        float side = onRight ? 1 : -1; // links ist alles gespiegelt
        if (client.isShiftPressed()) turn(side * dx * 0.6f, dy * 0.6f);
        else {
            float unit = 161f / height; // die Hand sitzt 0,72 Blöcke vor dem Auge: dort ist das Bild rund einen Block hoch, 160 Schritte je Block
            move(side * dx * unit, -dy * unit);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = false;
        if (panel != null) panel.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical != 0) resize(vertical > 0 ? 4 : -4);
        return true;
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
