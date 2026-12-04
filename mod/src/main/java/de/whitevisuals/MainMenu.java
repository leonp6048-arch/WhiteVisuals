package de.whitevisuals;

import de.whitevisuals.mixin.GameRendererAccessor;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.input.AbstractInput;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

/** Hauptmenü: Planet rechts, links Begrüßung und eine schmale Spalte Knöpfe. */
public final class MainMenu {
    private static final long STARTED = System.currentTimeMillis();
    private static final PostShader SKY = new PostShader("saturn");
    private static final int BUTTON = 150;

    private MainMenu() {}

    /**
     * Zeichnet Sterne und Saturn sofort über das ganze Bild; alles, was danach gezeichnet wird, liegt darüber.
     * Mitte und Radius des Planeten als Anteil der Bildschirmbreite bzw. -höhe.
     */
    public static void sky(float centreX, float centreY, float radius) {
        MinecraftClient client = MinecraftClient.getInstance();
        double seconds = (System.currentTimeMillis() - STARTED) / 1000.0;
        double mouseX = client.mouse.getX() / Math.max(1, client.getWindow().getWidth());
        double mouseY = client.mouse.getY() / Math.max(1, client.getWindow().getHeight());
        SKY.render(client, ((GameRendererAccessor) client.gameRenderer).whitevisuals$pool(),
            PostShader.share(seconds % 600 / 600), PostShader.share(centreX), PostShader.share(centreY), PostShader.share(radius),
            PostShader.share(mouseX), PostShader.share(mouseY));
    }

    private static int left(int width) {
        return Math.max(12, Math.round(width * 0.08f));
    }

    /** Kopf auf 30 % der Höhe; in kleinen Fenstern höher, damit die letzte Knopfreihe ganz sichtbar bleibt */
    private static int top(int height) {
        return Math.max(26, Math.min(Math.round(height * 0.3f), height - 190));
    }

    public static void render(DrawContext context, int width, int height) {
        sky(0.66f, 0.5f, 0.2f);
        float appear = Math.min(1, (System.currentTimeMillis() - STARTED) / 600f);
        float ease = 1 - (1 - appear) * (1 - appear) * (1 - appear);
        int x = left(width), y = top(height);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((1 - ease) * -10, 0);
        Ui.logo(context, x - 2, y - 3.5f, 16);
        Ui.bold(context, "WhiteVisuals", x + 16, y + 1, 0xF2FFFFFF);
        String name = MinecraftClient.getInstance().getSession().getUsername() + ".";
        matrices.pushMatrix();
        matrices.translate(x, y + 15);
        matrices.scale(1.75f, 1.75f);
        Ui.bold(context, Text.translatable("whitevisuals.menu.welcome").getString(), 0, 0, 0xFFFFFFFF);
        Ui.bold(context, name, 0, 10, 0xFFFFFFFF);
        matrices.popMatrix();
        String subtitle = Text.translatable("whitevisuals.menu.subtitle").getString();
        // Untertitel umbrechen, damit er nicht breiter als die Knöpfe wird
        String line = "";
        float ly = y + 53;
        for (String word : subtitle.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (Ui.width(next) > BUTTON && !line.isEmpty()) {
                Ui.text(context, line, x, ly, 0xFF8A8A94);
                ly += 9;
                next = word;
            }
            line = next;
        }
        Ui.text(context, line, x, ly, 0xFF8A8A94);
        matrices.popMatrix();
        version(context, width, height);
    }

    /** Unten rechts: Glas-Chip mit Logo, Name, Version und Spielversion; oben rechts der Hinweis auf das Modulmenü */
    private static void version(DrawContext context, int width, int height) {
        String name = "WhiteVisuals", own = "v" + UpdateCheck.current(), game = "Minecraft 1.21.11";
        float w = 30 + Ui.boldWidth(name) + Ui.width(own) + 15 + Ui.width(game), h = 17, x = width - 8 - w, y = height - 8 - h;
        Ui.round(context, x, y, w, h, 8.5f, 0x8C0B0B10);
        Ui.outline(context, x, y, w, h, 8.5f, 0x26FFFFFF);
        Ui.logo(context, x + 5, y + 2.5f, 12);
        float cx = x + 21;
        Ui.bold(context, name, cx, y + 4, 0xFFFFFFFF);
        cx += Ui.boldWidth(name) + 4;
        Ui.text(context, own, cx, y + 4, 0xFFB8B8C2);
        cx += Ui.width(own) + 6;
        Ui.round(context, cx, y + 7.5f, 2, 2, 1, 0x66FFFFFF);
        Ui.text(context, game, cx + 7, y + 4, 0xFF8A8A94);
        String newer = UpdateCheck.newer;
        if (newer != null) { // signierte neuere Version gefunden: Hinweis über dem Chip
            String note = Text.translatable("whitevisuals.update.available", "v" + newer).getString();
            float nw = Ui.width(note) + 26, nx = width - 8 - nw, ny = y - h - 4;
            Ui.round(context, nx, ny, nw, h, 8.5f, 0xE6FFFFFF);
            Ui.icon(context, Ui.Icon.GLOBE, nx + 7, ny + 4.5f, 8, 0xFF0B0B10);
            Ui.text(context, note, nx + 19, ny + 4, 0xFF0B0B10);
        }
        String hint = Text.translatable("whitevisuals.menu.hint").getString();
        float hw = Ui.width(hint) + 30, hx = width - 8 - hw, hy = 8; // oben rechts, frei von den Knöpfen
        Ui.round(context, hx, hy, hw, h, 8.5f, 0x8C0B0B10);
        Ui.outline(context, hx, hy, hw, h, 8.5f, 0x26FFFFFF);
        Ui.icon(context, Ui.Icon.SLIDERS, hx + 7, hy + 4.5f, 8, 0xCCFFFFFF);
        Ui.text(context, hint, hx + 20, hy + 4, 0xFFB8B8C2);
    }

    public static List<PressableWidget> buttons(Screen parent) {
        MinecraftClient client = MinecraftClient.getInstance();
        int x = left(parent.width), y = top(parent.height) + 84;
        Button multiplayer = new Button(x, y + 20, BUTTON, Ui.Icon.GLOBE, Text.translatable("menu.multiplayer"), false, () -> client.setScreen(
            client.options.skipMultiplayerWarning ? new MultiplayerScreen(parent) : new MultiplayerWarningScreen(parent)));
        // Gesperrter Mehrspielermodus (Konto oder Jugendschutz) bleibt gesperrt
        multiplayer.active = client.isMultiplayerEnabled();
        int half = (BUTTON - 4) / 2;
        return List.of(
            new Button(x, y, BUTTON, Ui.Icon.PERSON, Text.translatable("menu.singleplayer"), true, () -> client.setScreen(new SelectWorldScreen(parent))),
            multiplayer,
            new Button(x, y + 40, BUTTON, Ui.Icon.SLIDERS, Text.translatable("whitevisuals.menu.modules"), false,
                () -> client.setScreen(new MenuScreen(Visuals.settings, parent))),
            new Button(x, y + 60, BUTTON, Ui.Icon.PENCIL, Text.translatable("whitevisuals.skin.title"), false, () -> client.setScreen(new SkinScreen(parent))),
            new Button(x, y + 80, half, Ui.Icon.GEAR, Text.translatable("menu.options"), false, () -> client.setScreen(new OptionsScreen(parent, client.options))),
            new Button(x + half + 4, y + 80, BUTTON - half - 4, Ui.Icon.POWER, Text.translatable("menu.quit"), false, client::scheduleStop));
    }

    /** Schmaler Knopf: Text links, Icon rechts; der erste ist weiß hinterlegt */
    private static final class Button extends PressableWidget {
        private final Runnable action;
        private final Ui.Icon icon;
        private final boolean primary;
        private float glow;

        Button(int x, int y, int width, Ui.Icon icon, Text label, boolean primary, Runnable action) {
            super(x, y, width, 16, label);
            this.icon = icon;
            this.primary = primary;
            this.action = action;
        }

        @Override
        public void onPress(AbstractInput input) {
            action.run();
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            Sounds.play(true, MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            glow += ((active && isSelected() ? 1 : 0) - glow) * 0.22f;
            float x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int text;
            if (primary) {
                Ui.round(context, x, y, w, h, 6, Ui.alpha(0xFFFFFF, 0.86f + 0.14f * glow));
                text = 0xFF000000;
            } else {
                Ui.round(context, x, y, w, h, 6, Ui.alpha(0x0B0B10, 0.55f));
                Ui.round(context, x, y, w, h, 6, Ui.alpha(0xFFFFFF, 0.03f + 0.08f * glow));
                Ui.outline(context, x, y, w, h, 6, Ui.alpha(0xFFFFFF, 0.12f + 0.45f * glow));
                text = Ui.alpha(0xFFFFFF, active ? 0.82f + 0.18f * glow : 0.3f);
            }
            // Lange Texte (z. B. „Выйти из игры“ im halben Knopf): erst das Icon weglassen, dann den Text schmaler ziehen
            String label = getMessage().getString();
            float textWidth = Ui.width(label), withIcon = w - 28, withoutIcon = w - 14;
            boolean showIcon = textWidth <= withIcon;
            float squeeze = showIcon || textWidth <= withoutIcon ? 1 : withoutIcon / textWidth;
            var matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(x + 7 + 2 * glow * squeeze, y + 4);
            matrices.scale(squeeze, 1);
            Ui.text(context, label, 0, 0, text);
            matrices.popMatrix();
            if (showIcon) Ui.icon(context, icon, x + w - 15, y + 4, 8, primary ? 0xFF000000 : Ui.alpha(0xFFFFFF, active ? 0.6f + 0.4f * glow : 0.25f));
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
