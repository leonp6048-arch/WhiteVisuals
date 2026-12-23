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

/** Hauptmenü: wählbarer bewegter Hintergrund, links Begrüßung und eine schmale Spalte Knöpfe. */
public final class MainMenu {
    private static final long STARTED = System.currentTimeMillis();
    private static final PostShader SKY = new PostShader("saturn");
    private static final int BUTTON = 152;
    /** Name der Ausgabe, steht neben der Versionsnummer */
    static final String EDITION = "Nova";

    /** Akzent passend zum Menü-Hintergrund, dieselben Farben wie im Launcher (launcher/ui/launcher.js, SCENE_ACCENT) */
    private static final java.util.Map<String, Integer> SCENE_ACCENT = java.util.Map.of("mbsaturn", Ui.ICE, "mbspring", 0xFF9CCF,
        "mbsummer", 0xFFC46B, "mbautumn", 0xFF8A6B, "mbwinter", 0xBFE3F7, "mbaurora", Ui.AURORA);

    static int accent() {
        return Visuals.settings == null ? 0x8FC4FF : SCENE_ACCENT.getOrDefault(Visuals.settings.get("mainmenu.background"), 0x8FC4FF);
    }

    /** Hellere Fassung des Akzents für Schrift (vorher fest 0xA9CDFF) */
    static int accentLight() {
        return Ui.mix(accent(), 0xFFFFFF, 0.3f);
    }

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
        if (Scenery.draw(client, ((GameRendererAccessor) client.gameRenderer).whitevisuals$pool(), seconds, mouseX, mouseY)) return;
        SKY.render(client, ((GameRendererAccessor) client.gameRenderer).whitevisuals$pool(),
            PostShader.share(seconds % 600 / 600), PostShader.share(centreX), PostShader.share(centreY), PostShader.share(radius),
            PostShader.share(mouseX), PostShader.share(mouseY));
    }

    private static int left(int width) {
        return Math.max(12, Math.round(width * 0.08f));
    }

    /** Kopf unter der Sprachzeile und oberhalb der Knöpfe; bei kleinen Fenstern wandert er nach oben. */
    private static int top(int height) {
        return Math.max(34, Math.min(Math.round(height * 0.3f), height - 192));
    }

    private static int step(int height) {
        return height < 240 ? 17 : 21;
    }

    private static int buttonTop(int height) {
        return Math.max(8, Math.min(top(height) + 78, height - 24 - step(height) * 3 - 26));
    }

    private static long entered;

    /** Titelbildschirm neu aufgebaut: Schrift und Knöpfe laufen gestaffelt ein */
    public static void entered() {
        entered = System.currentTimeMillis();
    }

    /** Einlauf des n-ten Teils, 0 … 1 (weich auslaufend) */
    static float arrive(int order) {
        float t = Math.max(0, Math.min(1, (System.currentTimeMillis() - entered - order * 55L) / 480f));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public static void render(DrawContext context, int width, int height) {
        sky(0.66f, 0.5f, 0.2f);
        context.fillGradient(0, 0, width, height, 0x19081124, 0x7510182D);
        int x = left(width), y = top(height);
        Matrix3x2fStack matrices = context.getMatrices();
        float head = arrive(0), name = arrive(1), under = arrive(2);
        Ui.wordmark(context, x - 2 - (1 - head) * 12, y - 7, 21, Ui.alpha(0xFFFFFF, head));
        if (height >= 190) {
            matrices.pushMatrix();
            matrices.translate(x - (1 - name) * 14, y + 17);
            float heading = Math.min(1.75f, (width - x - 18f) / Math.max(1, Ui.boldWidth(MinecraftClient.getInstance().getSession().getUsername())));
            matrices.scale(heading, heading);
            Ui.bold(context, Text.translatable("whitevisuals.menu.welcome").getString(), 0, 0, Ui.alpha(0xFFFFFF, name));
            Ui.bold(context, MinecraftClient.getInstance().getSession().getUsername(), 0, 10, Ui.alpha(0xFFFFFF, name));
            matrices.popMatrix();
            if (height >= 205) Ui.text(context, Text.translatable("whitevisuals.menu.tagline").getString(), x - (1 - under) * 14, y + 58, Ui.alpha(0xC4CBDA, 0.85f * under));
        }
        version(context, width, height);
    }

    /** Unten rechts: Name, Version mit Ausgabe und Spielversion in einer ruhigen Zeile; darüber der Hinweis auf eine neuere Fassung */
    private static void version(DrawContext context, int width, int height) {
        float in = arrive(7), y = height - 19 + (1 - in) * 6, x = width - 12;
        String game = "Minecraft 1.21.11", own = UpdateCheck.current() + " " + EDITION, hint = Text.translatable("whitevisuals.menu.hint").getString();
        for (String part : new String[] {game, own, hint}) { // von rechts nach links, ohne Kästen
            boolean bold = part.equals(own);
            x -= bold ? Ui.boldWidth(part) : Ui.width(part);
            if (bold) Ui.bold(context, part, x, y, Ui.alpha(0xFFFFFF, in));
            else Ui.text(context, part, x, y, Ui.alpha(0xFFFFFF, 0.6f * in));
            x -= 14;
        }
        String newer = UpdateCheck.newer;
        if (newer != null) { // signierte neuere Version gefunden
            String note = Text.translatable("whitevisuals.update.available", newer).getString();
            float nw = Ui.width(note) + 28, h = 18, nx = width - 10 - nw, ny = y - h - 8;
            Ui.round(context, nx, ny, nw, h, 3, Ui.alpha(0xFFFFFF, 0.92f * in));
            Ui.icon(context, Ui.Icon.EXPORT, nx + 8, ny + 5, 8, 0xFF0B0B10);
            Ui.text(context, note, nx + 20, ny + 4.8f, 0xFF0B0B10);
        }
    }

    /** Drei große Worte, darunter eine Zeile kleiner: ohne Kästen, Rahmen und Symbole */
    public static List<PressableWidget> buttons(Screen parent) {
        MinecraftClient client = MinecraftClient.getInstance();
        int x = left(parent.width), y = buttonTop(parent.height), step = step(parent.height);
        entered();
        Button multiplayer = new Button(x, y + step, BUTTON, step, Style.LARGE, Text.translatable("menu.multiplayer"), input -> client.setScreen(
            client.options.skipMultiplayerWarning ? new MultiplayerScreen(parent) : new MultiplayerWarningScreen(parent)));
        // Gesperrter Mehrspielermodus (Konto oder Jugendschutz) bleibt gesperrt
        multiplayer.active = client.isMultiplayerEnabled();
        List<PressableWidget> all = new java.util.ArrayList<>(List.of(
            new Button(x, y, BUTTON, step, Style.LARGE, Text.translatable("menu.singleplayer"), input -> client.setScreen(new SelectWorldScreen(parent))),
            multiplayer,
            new Button(x, y + 2 * step, BUTTON, step, Style.LARGE, Text.translatable("whitevisuals.menu.modules"), input -> client.setScreen(new MenuScreen(Visuals.settings, parent)))));
        int sx = x, sy = y + 3 * step + 8;
        java.util.Map<Text, Runnable> small = new java.util.LinkedHashMap<>();
        small.put(Text.translatable("whitevisuals.accounts.title"), () -> client.setScreen(new OfflineAccountsScreen(parent)));
        small.put(Text.translatable("whitevisuals.skin.title"), () -> client.setScreen(new SkinScreen(parent)));
        small.put(Text.translatable("menu.options"), () -> client.setScreen(new OptionsScreen(parent, client.options)));
        small.put(Text.translatable("menu.quit"), client::scheduleStop);
        for (var entry : small.entrySet()) {
            int w = Ui.width(entry.getKey().getString());
            all.add(new Button(sx, sy, w, 15, Style.SMALL, entry.getKey(), input -> entry.getValue().run()));
            sx += w + 14;
        }
        for (int i = 0; i < all.size(); i++) ((Button) all.get(i)).order = 3 + Math.min(i, 5);
        // Oben rechts: Hintergrund, oben links: Sprache
        int count = Scenery.NAMES.size();
        for (int i = 0; i < count; i++) all.add(new Scene(parent.width - 8 - (count - i) * 20, 10, Scenery.NAMES.get(i)));
        for (int i = 0; i < LANGUAGES.length; i++) all.add(new Language(x - 5 + i * 24, 10, LANGUAGES[i][0], LANGUAGES[i][1]));
        return all;
    }

    /** Strich unter dem gewählten oder überfahrenen Eintrag, wächst aus der Mitte */
    private static void underline(DrawContext context, float middle, float y, float width, float grown, float alpha) {
        if (grown > 0.02f) Ui.round(context, middle - width * grown / 2, y, width * grown, 1, 0, Ui.alpha(0xFFFFFF, alpha));
    }

    /** Spielsprache und Kürzel wie auf der Website */
    private static final String[][] LANGUAGES = {{"en_us", "EN"}, {"de_de", "DE"}, {"uk_ua", "UA"}, {"ru_ru", "RU"}};

    /** Ein Hintergrund in der Leiste oben rechts: Symbol, der gewählte hell unterlegt; beim Überfahren steht der Name darunter */
    private static final class Scene extends PressableWidget {
        private final String scene;
        private float glow, lit;

        Scene(int x, int y, String scene) {
            super(x, y, 20, 18, Text.translatable("whitevisuals.choice." + scene));
            this.scene = scene;
        }

        @Override
        public void onPress(AbstractInput input) {
            Visuals.settings.set("mainmenu.background", scene);
            Visuals.settings.save(); // sonst speichert erst das Modulmenü beim Schließen
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            Sounds.play(true, MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            float in = arrive(4), x = getX(), y = getY() - (1 - in) * 6;
            glow += ((isSelected() ? 1 : 0) - glow) * 0.22f;
            lit += ((Scenery.chosen().equals(scene) ? 1 : 0) - lit) * 0.18f;
            Ui.icon(context, Scenery.ICONS.get(scene), x + 5.5f, y + 4, 9, Ui.alpha(0xFFFFFF, (0.5f + 0.5f * Math.max(glow, lit)) * in));
            underline(context, x + 10, y + 16, 9, lit, in);
            if (glow > 0.05f) {
                String name = getMessage().getString();
                float right = getX() + 10 + Ui.width(name) / 2f, limit = MinecraftClient.getInstance().getWindow().getScaledWidth() - 10;
                Ui.text(context, name, Math.min(right, limit) - Ui.width(name), y + 22, Ui.alpha(0xFFFFFF, glow));
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    /** Eine Sprache in der Leiste oben links; ein Klick stellt das Spiel um und lädt die Texte neu */
    private static final class Language extends PressableWidget {
        private final String code;
        private float glow;

        Language(int x, int y, String code, String label) {
            super(x, y, 24, 18, Text.literal(label));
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
            float in = arrive(4), x = getX(), y = getY() - (1 - in) * 6, w = getWidth();
            boolean on = current();
            glow += ((isSelected() ? 1 : 0) - glow) * 0.22f;
            String label = getMessage().getString();
Ui.bold(context, label, x + (w - Ui.boldWidth(label)) / 2f, y + 4.3f, Ui.alpha(0xFFFFFF, (on ? 1 : 0.5f + 0.5f * glow) * in));
            underline(context, x + w / 2f, y + 16, Ui.boldWidth(label), on ? 1 : 0, in);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    /* ---------- Esc-Menü ---------- */

    /**
     * Ein Knopf des Spiels im WhiteVisuals-Stil: gleiche Stelle, Größe, Text und Wirkung (drückt den Originalknopf).
     * „Zurück zum Spiel“ ist weiß hinterlegt.
     */
    public static PressableWidget restyle(net.minecraft.client.gui.widget.ButtonWidget original) {
        String key = original.getMessage().getContent() instanceof net.minecraft.text.TranslatableTextContent content ? content.getKey() : "";
        Button button = new Button(original.getX(), original.getY(), original.getWidth(), original.getHeight(),
            key.equals("menu.returnToGame") ? Style.STRONG : Style.TILE, original.getMessage(), original::onPress);
        button.active = original.active;
        button.visible = original.visible;
        return button;
    }

    /**
     * Kopf über den Knöpfen: Logo, darunter in einer Zeile Ort (Server oder Welt), Spielern und Ping.
     * bottom = Unterkante des Kopfes (Oberkante der Knöpfe minus Abstand).
     */
    public static void pauseHeader(DrawContext context, int width, int bottom) {
        MinecraftClient client = MinecraftClient.getInstance();
        float appear = Math.min(1, (System.currentTimeMillis() - pauseOpened) / 260f), ease = 1 - (1 - appear) * (1 - appear);
        int top = Math.max(6, bottom - 40);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, (1 - ease) * -6);
        float wh = 19;
        Ui.wordmark(context, (width - wh * Ui.WORDMARK_ASPECT) / 2f, top - 4, wh, Ui.alpha(0xFFFFFF, ease));
        // Ort und Werte in einer Zeile
        java.util.List<String> parts = new java.util.ArrayList<>();
        var server = client.getCurrentServerEntry();
        if (client.isInSingleplayer() && client.getServer() != null) {
            parts.add(Text.translatable("menu.singleplayer").getString());
            parts.add(client.getServer().getSaveProperties().getLevelName());
        } else if (server != null) {
            parts.add(server.isRealm() ? "Realms" : server.address);
            if (client.getNetworkHandler() != null) parts.add(client.getNetworkHandler().getPlayerList().size() + " " + Text.translatable("whitevisuals.pause.online").getString());
            var entry = client.getNetworkHandler() == null || client.player == null ? null : client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) parts.add(entry.getLatency() + " ms");
        }
        if (client.player != null) parts.add(client.player.getBlockX() + " " + client.player.getBlockY() + " " + client.player.getBlockZ());
        float total = -14;
        for (String part : parts) total += Ui.width(part) + 14;
        float cx = (width - total) / 2f;
        for (int i = 0; i < parts.size(); i++) {
            Ui.text(context, parts.get(i), cx, top + 20, Ui.alpha(0xFFFFFF, (i == 0 ? 0.95f : 0.65f) * ease));
            cx += Ui.width(parts.get(i)) + 14;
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

    /** LARGE und SMALL: nur das Wort (Hauptmenü); TILE und STRONG: ruhige Fläche (Pause-Menü), STRONG ist weiß */
    private enum Style { LARGE, SMALL, TILE, STRONG }

    /** Knopf aus Schrift: im Hauptmenü rückt das Wort hinter einen wachsenden Strich, im Pause-Menü füllt sich die Fläche weiß */
    private static final class Button extends PressableWidget {
        private static final float BIG = 1.4f;
        private final java.util.function.Consumer<AbstractInput> action;
        private final Style style;
        private float glow;
        /** Reihenfolge beim Einlaufen im Hauptmenü, -1 = ohne (Pause-Menü) */
        private int order = -1;

        Button(int x, int y, int width, int height, Style style, Text label, java.util.function.Consumer<AbstractInput> action) {
            super(x, y, width, height, label);
            this.style = style;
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
            glow += ((active && isSelected() ? 1 : 0) - glow) * 0.24f;
            float in = order < 0 ? 1 : arrive(order), x = getX() - (1 - in) * 16, y = getY(), w = getWidth(), h = getHeight();
            String label = getMessage().getString();
            var matrices = context.getMatrices();
            switch (style) {
                case LARGE -> {
                    float line = 14 * glow;
                    if (glow > 0.02f) Ui.round(context, x, y + h / 2f - 0.5f, line, 1.2f, 0, Ui.alpha(0xFFFFFF, glow * in));
                    matrices.pushMatrix();
                    matrices.translate(x + line + 6 * glow, y + h / 2f - 4.3f * BIG);
                    matrices.scale(BIG, BIG);
                    Ui.text(context, label, 0, 0, Ui.alpha(0xFFFFFF, (active ? 0.78f + 0.22f * glow : 0.3f) * in));
                    matrices.popMatrix();
                }
                case SMALL -> {
                    Ui.text(context, label, x, y + 3, Ui.alpha(0xFFFFFF, (0.6f + 0.4f * glow) * in));
                    underline(context, x + w / 2, y + 13.5f, w, glow, in);
                }
                default -> {
                    float white = style == Style.STRONG ? 1 - 0.12f * (1 - glow) : glow;
                    Ui.round(context, x, y, w, h, 3, Ui.alpha(Ui.mix(0x090B10, 0xFFFFFF, white), (active ? 0.58f + 0.38f * white : 0.32f)));
                    // zu lange Texte im halben Knopf werden schmaler gesetzt
                    float wide = Ui.width(label), squeeze = Math.min(1, (w - 14) / Math.max(1, wide));
                    matrices.pushMatrix();
                    matrices.translate(x + (w - wide * squeeze) / 2, y + (h - 9) / 2f + 0.4f);
                    matrices.scale(squeeze, 1);
                    Ui.text(context, label, 0, 0, Ui.alpha(white > 0.5f ? 0x0B0E16 : 0xFFFFFF, active ? 0.95f : 0.35f));
                    matrices.popMatrix();
                }
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
