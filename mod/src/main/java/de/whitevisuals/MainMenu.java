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
    private static final int BUTTON_WIDTH = 174;

    private static int buttonWidth(int width) {
        return Math.min(BUTTON_WIDTH, Math.max(48, width - left(width) - 12));
    }

    private static int rowHeight(int screenHeight) {
        return screenHeight < 195 ? 14 : screenHeight < 240 ? 17 : 20;
    }

    private static int rowStep(int screenHeight) {
        return rowHeight(screenHeight) + 4;
    }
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

    /** Kopf bleibt oberhalb der Knöpfe; bei kleinen Fenstern wandert er nach oben. */
    private static int top(int height) {
        return Math.max(36, Math.min(Math.round(height * 0.3f), height - 212)); // 36: unter der Sprachleiste
    }

    private static int buttonTop(int height) {
        int stackHeight = 5 * rowStep(height) + rowHeight(height);
        return Math.max(28, Math.min(top(height) + 78, height - 8 - stackHeight));
    }

    /** Titelbildschirm neu geöffnet: Wortmarke von vorn schreiben */
    public static void write() {
        Wordmark.write();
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
        int available = buttonTop(height) - y;
        // Große geschriebene Wortmarke rechts, über dem Planeten; ist dort kein Platz, bleibt die kleine links
        float side = x + buttonWidth(width), room = width - side - 24;
        int logo = Math.round(Math.min(height * 0.17f, room / Wordmark.ASPECT));
        if (MinecraftClient.getInstance().getOverlay() != null) Wordmark.write(); // erst nach dem Ladebild schreiben
        else if (logo >= 34) Wordmark.draw(context, Math.max(side + 12 + logo * Wordmark.ASPECT / 2, Math.min(width * 0.66f, width - 12 - logo * Wordmark.ASPECT / 2)), 28 + Math.max(0, (height * 0.3f - 28 - logo) / 2), logo, accentLight());
        else if (available >= 18) Ui.wordmark(context, x - 2 - (1 - head) * 12, y - 7, 21, Ui.alpha(0xFFFFFF, head));
        if (available >= 51) {
            matrices.pushMatrix();
            matrices.translate(x - (1 - name) * 14, y + 17);
            float heading = Math.min(1.75f, (width - x - 18f) / Math.max(1, Ui.boldWidth(MinecraftClient.getInstance().getSession().getUsername())));
            matrices.scale(heading, heading);
            Ui.bold(context, Text.translatable("whitevisuals.menu.welcome").getString(), 0, 0, Ui.alpha(0xFFFFFF, name));
            Ui.bold(context, MinecraftClient.getInstance().getSession().getUsername(), 0, 10, Ui.alpha(0xFFFFFF, name));
            matrices.popMatrix();
            if (available >= 72) Ui.text(context, Text.translatable("whitevisuals.menu.tagline").getString(), x - (1 - under) * 14, y + 58, Ui.alpha(0xC4CBDA, 0.85f * under));
        }
        version(context, width, height);
    }

    /** Unten rechts: Name, Version mit Ausgabe und Spielversion in einer ruhigen Zeile; darüber der Hinweis auf eine neuere Fassung */
    private static void version(DrawContext context, int width, int height) {
        float in = arrive(7);
        String own = UpdateCheck.current(), game = "Minecraft 1.21.11";
        float w = 36 + Ui.boldWidth(own) + Ui.width(EDITION) + Ui.width(game) + 14, h = 18, x = width - 10 - w, y = height - 10 - h + (1 - in) * 6;
        if (x < left(width) + buttonWidth(width) + 8) return;
        glass(context, x, y, w, h, 7, 0, in);
        Ui.logo(context, x + 6, y + 3, 12);
        float cx = x + 23;
        Ui.bold(context, own, cx, y + 4.8f, Ui.alpha(0xFFFFFF, in));
        cx += Ui.boldWidth(own) + 4;
        Ui.text(context, EDITION, cx, y + 4.8f, Ui.alpha(accentLight(), in));
        cx += Ui.width(EDITION) + 7;
        Ui.round(context, cx, y + 5, 0.7f, 8, 0, Ui.alpha(0xFFFFFF, 0.2f * in));
        Ui.text(context, game, cx + 7, y + 4.8f, Ui.alpha(0xFFFFFF, 0.6f * in));
        String hint = Text.translatable("whitevisuals.menu.hint").getString();
        float hw = Ui.width(hint) + 18;
        if (x - 6 - hw > left(width) + buttonWidth(width) + 6) { // sonst läge der Hinweis auf „Spiel beenden“
            glass(context, x - 6 - hw, y, hw, h, 7, 0, in);
            Ui.text(context, hint, x + 3 - hw, y + 4.8f, Ui.alpha(0xFFFFFF, 0.7f * in));
        }
        String newer = UpdateCheck.newer;
        if (newer != null) { // signierte neuere Version gefunden
            String note = Text.translatable("whitevisuals.update.available", newer).getString();
            float nw = Ui.width(note) + 28, nx = width - 10 - nw, ny = y - h - 4;
            Ui.round(context, nx, ny, nw, h, 7, Ui.alpha(0xFFFFFF, 0.92f * in));
            Ui.icon(context, Ui.Icon.EXPORT, nx + 8, ny + 5, 8, 0xFF0B0B10);
            Ui.text(context, note, nx + 20, ny + 4.8f, 0xFF0B0B10);
        }
    }

    /** Dunkles, klares Glas: gleiche Fläche für alle Knöpfe und Leisten der Menüs; glow 0…1 = überfahren */
    static void glass(DrawContext context, float x, float y, float w, float h, float radius, float glow, float alpha) {
        Ui.round(context, x - 0.5f, y + 1, w + 1, h + 0.5f, radius, Ui.alpha(0x000000, 0.18f * alpha));
        Ui.round(context, x, y, w, h, radius, Ui.alpha(Ui.mix(Ui.mix(0x0C0F18, accent(), 0.08f), Ui.mix(0x1A2030, accent(), 0.45f), glow * 0.55f), (0.52f + 0.1f * glow) * alpha));
        Ui.outline(context, x, y, w, h, radius, Ui.alpha(Ui.mix(Ui.mix(0xFFFFFF, accent(), 0.25f), accentLight(), glow), (0.1f + 0.35f * glow) * alpha));
    }

    public static List<PressableWidget> buttons(Screen parent) {
        MinecraftClient client = MinecraftClient.getInstance();
        int x = left(parent.width), y = buttonTop(parent.height);
        entered();
        int step = rowStep(parent.height);
        int height = rowHeight(parent.height);
        int buttonWidth = buttonWidth(parent.width);
        Button multiplayer = new Button(x, y + step, buttonWidth, height, Ui.Icon.GLOBE, Text.translatable("menu.multiplayer"), false, () -> client.setScreen(
            client.options.skipMultiplayerWarning ? new MultiplayerScreen(parent) : new MultiplayerWarningScreen(parent)));
        // Gesperrter Mehrspielermodus (Konto oder Jugendschutz) bleibt gesperrt
        multiplayer.active = client.isMultiplayerEnabled();
        int half = (buttonWidth - 4) / 2;
        List<PressableWidget> all = new java.util.ArrayList<>(List.of(
            new Button(x, y, buttonWidth, height, Ui.Icon.PERSON, Text.translatable("menu.singleplayer"), true, () -> client.setScreen(new SelectWorldScreen(parent))),
            multiplayer,
            new Button(x, y + 2 * step, buttonWidth, height, Ui.Icon.SLIDERS, Text.translatable("whitevisuals.menu.modules"), false,
                () -> client.setScreen(new MenuScreen(Visuals.settings, parent))),
            new Button(x, y + 3 * step, buttonWidth, height, Ui.Icon.KEY, Text.translatable("whitevisuals.accounts.title"), false,
                () -> client.setScreen(new OfflineAccountsScreen(parent))),
            new Button(x, y + 4 * step, buttonWidth, height, Ui.Icon.PENCIL, Text.translatable("whitevisuals.skin.title"), false, () -> client.setScreen(new SkinScreen(parent))),
            new Button(x, y + 5 * step, half, height, Ui.Icon.GEAR, Text.translatable("menu.options"), false, () -> client.setScreen(new OptionsScreen(parent, client.options))),
            new Button(x + half + 4, y + 5 * step, buttonWidth - half - 4, height, Ui.Icon.POWER, Text.translatable("menu.quit"), false, client::scheduleStop)));
        for (int i = 0; i < all.size(); i++) ((Button) all.get(i)).order = 3 + Math.min(i, 5);
        // Oben rechts: Hintergrund, oben links: Sprache
        int count = Scenery.NAMES.size();
        for (int i = 0; i < count; i++) all.add(new Scene(parent.width - 10 - (count - i) * 20 - 3, 10, Scenery.NAMES.get(i), i == 0, i == count - 1));
        for (int i = 0; i < LANGUAGES.length; i++) all.add(new Language(x + 3 + i * 24, 10, LANGUAGES[i][0], LANGUAGES[i][1], i == 0));
        return all;
    }

    /** Spielsprache und Kürzel wie auf der Website */
    private static final String[][] LANGUAGES = {{"en_us", "EN"}, {"de_de", "DE"}, {"uk_ua", "UA"}, {"ru_ru", "RU"}};

    /** Ein Hintergrund in der Leiste oben rechts: Symbol, der gewählte hell unterlegt; beim Überfahren steht der Name darunter */
    private static final class Scene extends PressableWidget {
        private final String scene;
        private final boolean first, last;
        private float glow, lit;

        Scene(int x, int y, String scene, boolean first, boolean last) {
            super(x, y, 20, 18, Text.translatable("whitevisuals.choice." + scene));
            this.scene = scene;
            this.first = first;
            this.last = last;
        }

        @Override
        public void onPress(AbstractInput input) {
            Visuals.settings.set("mainmenu.background", scene);
            Visuals.settings.save(); // sonst speichert erst das Modulmenü beim Schließen
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            Sounds.menuButton(MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            float in = arrive(4), x = getX(), y = getY() - (1 - in) * 6;
            if (first) glass(context, x - 3, y, Scenery.NAMES.size() * 20 + 6, 18, 7, 0, in); // gemeinsame Leiste
            glow += ((isSelected() ? 1 : 0) - glow) * 0.22f;
            lit += ((Scenery.chosen().equals(scene) ? 1 : 0) - lit) * 0.18f;
            if (lit > 0.02f) Ui.round(context, x + 1, y + 2.5f, 18, 13, 5, Ui.alpha(0xFFFFFF, 0.94f * lit * in));
            else if (glow > 0.02f) Ui.round(context, x + 1, y + 2.5f, 18, 13, 5, Ui.alpha(0xFFFFFF, 0.12f * glow * in));
            Ui.icon(context, Scenery.ICONS.get(scene), x + 5.5f, y + 4.5f, 9, Ui.alpha(Ui.mix(0xFFFFFF, 0x0B0E16, lit), (0.65f + 0.35f * Math.max(glow, lit)) * in));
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
        private final boolean first;
        private float glow;

        Language(int x, int y, String code, String label, boolean first) {
            super(x, y, 24, 18, Text.literal(label));
            this.code = code;
            this.first = first;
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
            Sounds.menuButton(MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            float in = arrive(4), x = getX(), y = getY() - (1 - in) * 6, w = getWidth();
            boolean on = current();
            if (first) glass(context, x - 3, y, LANGUAGES.length * 24 + 6, 18, 7, 0, in);
            glow += ((isSelected() ? 1 : 0) - glow) * 0.22f;
            if (on) Ui.round(context, x + 1, y + 2.5f, w - 2, 13, 5, Ui.alpha(0xFFFFFF, 0.94f * in));
            else if (glow > 0.02f) Ui.round(context, x + 1, y + 2.5f, w - 2, 13, 5, Ui.alpha(0xFFFFFF, 0.12f * glow * in));
            String label = getMessage().getString();
            Ui.bold(context, label, x + (w - Ui.boldWidth(label)) / 2f, y + 4.8f, Ui.alpha(on ? 0x0B0E16 : 0xFFFFFF, (on ? 1 : 0.65f + 0.35f * glow) * in));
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
        float wh = 19;
        Ui.wordmark(context, (width - wh * Ui.WORDMARK_ASPECT) / 2f, top - 4, wh, Ui.alpha(0xFFFFFF, ease));
        // Ort und Werte als Chips in einer Reihe
        java.util.List<Object[]> chips = new java.util.ArrayList<>();
        var server = client.getCurrentServerEntry();
        if (client.isInSingleplayer() && client.getServer() != null) {
            chips.add(new Object[] {Ui.Icon.PERSON, Text.translatable("menu.singleplayer").getString()});
            chips.add(new Object[] {Ui.Icon.GLOBE, client.getServer().getSaveProperties().getLevelName()});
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
            glass(context, cx, cy, w, 15, 6, 0, ease);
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

    /** Menüknopf mit fester Textposition und separater Markierung für Tastaturfokus. */
    private static final class Button extends PressableWidget {
        private final java.util.function.Consumer<AbstractInput> action;
        private final Ui.Icon icon;
        private final boolean primary;
        private float glow;
        /** Reihenfolge beim Einlaufen im Hauptmenü, -1 = ohne (Pause-Menü) */
        private int order = -1;

        Button(int x, int y, int width, int height, Ui.Icon icon, Text label, boolean primary, Runnable action) {
            this(x, y, width, height, icon, label, primary, input -> action.run());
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
            Sounds.menuButton(MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
            float target = active && isSelected() ? 1 : 0;
            glow += (target - glow) * Math.min(1, Math.max(0, delta) * 0.42f);
            float alpha = order < 0 ? 1 : arrive(order);
            float x = getX(), y = getY(), w = getWidth(), h = getHeight();
            float radius = Math.min(6, h / 3);
            int fill = primary && active
                ? Ui.mix(Ui.mix(0xFFFFFF, accent(), 0.22f), 0xFFFFFF, glow * 0.72f)
                : Ui.mix(0x101521, Ui.mix(0x202B40, accent(), 0.25f), glow);
            int labelColor = primary && active ? 0x121927 : active ? 0xF5F7FF : 0xBCC6DA;
            int edge = primary && active ? 0xFFFFFF : Ui.mix(0xA6B6D1, accentLight(), glow);

            Ui.round(context, x, y + 1, w, h, radius, Ui.alpha(0x000000, 0.28f * alpha));
            Ui.round(context, x, y, w, h, radius, Ui.alpha(fill, (active ? 0.97f : 0.72f) * alpha));
            Ui.outline(context, x, y, w, h, radius,
                Ui.alpha(edge, (active ? 0.22f + 0.4f * glow : 0.13f) * alpha));
            if (isFocused() && active) {
                Ui.outline(context, x - 1, y - 1, w + 2, h + 2, radius + 1, Ui.alpha(accentLight(), alpha));
            }

            boolean chevron = w >= 115 && active;
            float iconSize = h >= 18 ? 9 : 8;
            float textX = x + 23;
            float textY = y + (h - 9) / 2f + 0.4f;
            int iconColor = primary || !active ? labelColor : accentLight();
            Ui.icon(context, icon, x + 8, y + (h - iconSize) / 2, iconSize, Ui.alpha(iconColor, alpha));
            float room = Math.max(1, w - 30 - (chevron ? 12 : 0));
            String label = Ui.fit(getMessage().getString(), room / 0.88f);
            var matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(textX, textY);
            matrices.scale(Math.min(1, room / Math.max(1, Ui.width(label))), 1);
            Ui.text(context, label, 0, 0, Ui.alpha(labelColor, alpha));
            matrices.popMatrix();
            if (chevron) {
                Ui.icon(context, Ui.Icon.PLAY, x + w - 14 + glow * 2, y + (h - 7) / 2, 7,
                    Ui.alpha(labelColor, (0.34f + 0.66f * glow) * alpha));
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
