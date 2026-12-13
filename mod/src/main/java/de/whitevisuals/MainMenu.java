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

    /** Kopf bleibt oberhalb der Knöpfe; bei kleinen Fenstern wandert er nach oben. */
    private static int top(int height) {
        if (height < 240) return Math.max(8, Math.round(height * 0.08f));
        return Math.max(26, Math.min(Math.round(height * 0.3f), height - 212));
    }

    private static int buttonTop(int height) {
        int step = height < 240 ? 16 : 20;
        int stackHeight = step * 5 + 16;
        return Math.max(8, Math.min(top(height) + 84, height - 8 - stackHeight));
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
        if (height >= 190) {
            String name = MinecraftClient.getInstance().getSession().getUsername() + ".";
            matrices.pushMatrix();
            matrices.translate(x, y + 15);
            matrices.scale(1.75f, 1.75f);
            Ui.bold(context, Text.translatable("whitevisuals.menu.welcome").getString(), 0, 0, 0xFFFFFFFF);
            Ui.bold(context, name, 0, 10, 0xFFFFFFFF);
            matrices.popMatrix();
            if (height >= 205) {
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
            }
        }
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
        int x = left(parent.width), y = buttonTop(parent.height);
        int step = parent.height < 240 ? 16 : 20;
        Button multiplayer = new Button(x, y + step, BUTTON, Ui.Icon.GLOBE, Text.translatable("menu.multiplayer"), false, () -> client.setScreen(
            client.options.skipMultiplayerWarning ? new MultiplayerScreen(parent) : new MultiplayerWarningScreen(parent)));
        // Gesperrter Mehrspielermodus (Konto oder Jugendschutz) bleibt gesperrt
        multiplayer.active = client.isMultiplayerEnabled();
        int half = (BUTTON - 4) / 2;
        List<PressableWidget> all = new java.util.ArrayList<>(List.of(
            new Button(x, y, BUTTON, Ui.Icon.PERSON, Text.translatable("menu.singleplayer"), true, () -> client.setScreen(new SelectWorldScreen(parent))),
            multiplayer,
            new Button(x, y + 2 * step, BUTTON, Ui.Icon.SLIDERS, Text.translatable("whitevisuals.menu.modules"), false,
                () -> client.setScreen(new MenuScreen(Visuals.settings, parent))),
            new Button(x, y + 3 * step, BUTTON, Ui.Icon.PERSON, Text.translatable("whitevisuals.accounts.title"), false,
                () -> client.setScreen(new OfflineAccountsScreen(parent))),
            new Button(x, y + 4 * step, BUTTON, Ui.Icon.PENCIL, Text.translatable("whitevisuals.skin.title"), false, () -> client.setScreen(new SkinScreen(parent))),
            new Button(x, y + 5 * step, half, Ui.Icon.GEAR, Text.translatable("menu.options"), false, () -> client.setScreen(new OptionsScreen(parent, client.options))),
            new Button(x + half + 4, y + 5 * step, BUTTON - half - 4, Ui.Icon.POWER, Text.translatable("menu.quit"), false, client::scheduleStop)));
        // Sprache direkt im Hauptmenü: oben links, die aktive weiß
        for (int i = 0; i < LANGUAGES.length; i++) all.add(new Language(x + i * 28, 8, LANGUAGES[i][0], LANGUAGES[i][1])); // oben links: frei von den Knöpfen
        return all;
    }

    /** Spielsprache und Kürzel wie auf der Website */
    private static final String[][] LANGUAGES = {{"en_us", "EN"}, {"de_de", "DE"}, {"uk_ua", "UA"}, {"ru_ru", "RU"}};

    /** Kleine Pille für eine Sprache; ein Klick stellt das Spiel um und lädt die Texte neu */
    private static final class Language extends PressableWidget {
        private final String code;

        Language(int x, int y, String code, String label) {
            super(x, y, 24, 15, Text.literal(label));
            this.code = code;
        }

        private boolean current() {
            return MinecraftClient.getInstance().getLanguageManager().getLanguage().equals(code);
        }

        @Override
        public void onPress(AbstractInput input) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (current()) return;
            client.options.language = code;
            client.getLanguageManager().setLanguage(code);
            client.options.write();
            client.reloadResources();
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            Sounds.play(true, MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            float x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean on = current(), hover = isSelected();
            if (on) Ui.round(context, x, y, w, h, 7.5f, 0xF2FFFFFF);
            else {
                Ui.round(context, x, y, w, h, 7.5f, Ui.alpha(0x0B0B10, 0.55f));
                Ui.outline(context, x, y, w, h, 7.5f, Ui.alpha(0xFFFFFF, hover ? 0.6f : 0.14f));
            }
            String label = getMessage().getString();
            Ui.bold(context, label, x + (w - Ui.boldWidth(label)) / 2f, y + 3.5f, on ? 0xFF0B0B10 : Ui.alpha(0xFFFFFF, hover ? 1 : 0.7f));
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    /* ---------- Esc-Menü ---------- */

    /** Icons der Knöpfe des Pause-Menüs nach ihrem Sprachschlüssel */
    private static final java.util.Map<String, Ui.Icon> PAUSE_ICONS = java.util.Map.ofEntries(
        java.util.Map.entry("menu.returnToGame", Ui.Icon.SPARK), java.util.Map.entry("gui.advancements", Ui.Icon.SHIELD),
        java.util.Map.entry("gui.stats", Ui.Icon.GAUGE), java.util.Map.entry("menu.sendFeedback", Ui.Icon.QUESTION),
        java.util.Map.entry("menu.reportBugs", Ui.Icon.QUESTION), java.util.Map.entry("menu.feedback", Ui.Icon.QUESTION),
        java.util.Map.entry("menu.options", Ui.Icon.GEAR), java.util.Map.entry("menu.shareToLan", Ui.Icon.GLOBE),
        java.util.Map.entry("menu.playerReporting", Ui.Icon.PERSON), java.util.Map.entry("menu.returnToMenu", Ui.Icon.POWER),
        java.util.Map.entry("menu.disconnect", Ui.Icon.POWER), java.util.Map.entry("menu.server_links", Ui.Icon.GLOBE),
        java.util.Map.entry("whitevisuals.reconnect", Ui.Icon.CLOUD));

    /**
     * Ein Knopf des Spiels im WhiteVisuals-Stil: gleiche Stelle, Größe, Text und Wirkung (drückt den Originalknopf).
     * „Zurück zum Spiel“ ist weiß hinterlegt.
     */
    public static PressableWidget restyle(net.minecraft.client.gui.widget.ButtonWidget original) {
        String key = original.getMessage().getContent() instanceof net.minecraft.text.TranslatableTextContent content ? content.getKey() : "";
        Button button = new Button(original.getX(), original.getY(), original.getWidth(), original.getHeight(), PAUSE_ICONS.getOrDefault(key, Ui.Icon.DOTS),
            original.getMessage(), key.equals("menu.returnToGame"), original::onPress);
        button.active = original.active;
        button.visible = original.visible;
        return button;
    }

    /**
     * Kopf über den Knöpfen: Logo, Name, darunter Chips mit Ort (Server oder Welt), Spielern und Ping.
     * bottom = Unterkante des Kopfes (Oberkante der Knöpfe minus Abstand).
     */
    public static void pauseHeader(DrawContext context, int width, int bottom) {
        MinecraftClient client = MinecraftClient.getInstance();
        float appear = Math.min(1, (System.currentTimeMillis() - pauseOpened) / 260f), ease = 1 - (1 - appear) * (1 - appear);
        int top = Math.max(6, bottom - 40);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, (1 - ease) * -6);
        String brand = "WhiteVisuals";
        float bw = 16 + 4 + Ui.boldWidth(brand), bx = (width - bw) / 2f;
        Ui.logo(context, bx, top - 2, 14);
        Ui.bold(context, brand, bx + 20, top + 1, Ui.alpha(0xFFFFFF, ease));
        // Ort und Werte als Chips in einer Reihe
        java.util.List<Object[]> chips = new java.util.ArrayList<>();
        var server = client.getCurrentServerEntry();
        if (client.isInSingleplayer() && client.getServer() != null) {
            chips.add(new Object[] {Ui.Icon.PERSON, Text.translatable("menu.singleplayer").getString()});
            chips.add(new Object[] {Ui.Icon.PLANET, client.getServer().getSaveProperties().getLevelName()});
        } else if (server != null) {
            chips.add(new Object[] {Ui.Icon.GLOBE, server.isRealm() ? "Realms" : server.address});
            if (client.getNetworkHandler() != null) chips.add(new Object[] {Ui.Icon.PERSON, client.getNetworkHandler().getPlayerList().size() + " " + Text.translatable("whitevisuals.pause.online").getString()});
            var entry = client.getNetworkHandler() == null || client.player == null ? null : client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) chips.add(new Object[] {Ui.Icon.SIGNAL, entry.getLatency() + " ms"});
        }
        if (client.player != null) chips.add(new Object[] {Ui.Icon.PIN, client.player.getBlockX() + " " + client.player.getBlockY() + " " + client.player.getBlockZ()});
        float total = -6;
        for (Object[] chip : chips) total += Ui.width((String) chip[1]) + 26 + 6;
        float cx = (width - total) / 2f, cy = top + 17;
        for (Object[] chip : chips) {
            String text = (String) chip[1];
            float w = Ui.width(text) + 26;
            Ui.round(context, cx, cy, w, 15, 7.5f, Ui.alpha(0x0B0B10, 0.55f * ease));
            Ui.outline(context, cx, cy, w, 15, 7.5f, Ui.alpha(0xFFFFFF, 0.14f * ease));
            Ui.icon(context, (Ui.Icon) chip[0], cx + 7, cy + 3.5f, 8, Ui.alpha(0xFFFFFF, 0.7f * ease));
            Ui.text(context, text, cx + 19, cy + 3.5f, Ui.alpha(0xE8E8EE, ease));
            cx += w + 6;
        }
        matrices.popMatrix();
    }

    private static long pauseOpened;

    /** Beim Öffnen des Esc-Menüs: Einblenden beginnt neu */
    public static void pauseOpened() {
        pauseOpened = System.currentTimeMillis();
    }

    /** Hintergrund des Esc-Menüs: Welt bleibt erkennbar, kühl abgedunkelt, unten etwas dunkler */
    public static void pauseBackground(DrawContext context, int width, int height) {
        context.fillGradient(0, 0, width, height, 0x66070B1A, 0x9907101E);
    }

    /** Schmaler Knopf: Text links, Icon rechts; der erste ist weiß hinterlegt */
    private static final class Button extends PressableWidget {
        private final java.util.function.Consumer<AbstractInput> action;
        private final Ui.Icon icon;
        private final boolean primary;
        private float glow;

        Button(int x, int y, int width, Ui.Icon icon, Text label, boolean primary, Runnable action) {
            this(x, y, width, 16, icon, label, primary, input -> action.run());
        }

        Button(int x, int y, int width, int height, Ui.Icon icon, Text label, boolean primary, java.util.function.Consumer<AbstractInput> action) {
            super(x, y, width, height, label);
            this.icon = icon;
            this.primary = primary;
            this.action = action;
        }

        @Override
        public void onPress(AbstractInput input) {
            action.accept(input);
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
            float middle = y + (h - 9) / 2f + 0.5f;
            matrices.translate(x + 7 + 2 * glow * squeeze, middle);
            matrices.scale(squeeze, 1);
            Ui.text(context, label, 0, 0, text);
            matrices.popMatrix();
            if (showIcon) Ui.icon(context, icon, x + w - 15, y + (h - 8) / 2f, 8, primary ? 0xFF000000 : Ui.alpha(0xFFFFFF, active ? 0.6f + 0.4f * glow : 0.25f));
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
