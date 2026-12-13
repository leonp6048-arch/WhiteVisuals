package de.whitevisuals;

import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.client.gl.RenderPipelines;
import org.lwjgl.glfw.GLFW;

/** Fixed-layout local profile carousel, styled to match WhiteVisuals. */
public final class OfflineAccountsScreen extends Screen {
    private static final long FOCUS_MS = 280;
    private final Screen parent;
    private TextFieldWidget nameField;
    private List<String> profiles = List.of();
    private static final int STEP = 80;
    private int selectedIndex, previousSelected;
    private boolean optionsOpen, addHovered;
    private int hoveredIndex = -1, previousHovered = -1;
    private List<ServerHistory.Entry> servers = List.of();
    private long opened = System.currentTimeMillis(), focusAt, hoverAt;
    private int lastClickedIndex = -1;
    private long lastProfileClick;
    private String error = "";

    public OfflineAccountsScreen(Screen parent) {
        super(Text.translatable("whitevisuals.accounts.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clearChildren();
        profiles = OfflineAccounts.list().stream().limit(8).toList();
        profiles.forEach(SkinAvatars::load);
        String current = client.getSession().getUsername();
        selectedIndex = profiles.isEmpty() ? -1 : 0;
        for (int i = 0; i < profiles.size(); i++) if (profiles.get(i).equalsIgnoreCase(current)) selectedIndex = i;
        servers = ServerHistory.list();
        previousSelected = selectedIndex;
        optionsOpen = false;
        focusAt = System.currentTimeMillis();

        int fieldX = formX(), fieldWidth = formFieldWidth();
        nameField = addDrawableChild(new TextFieldWidget(textRenderer, fieldX + 10, formInputY() + 7, fieldWidth - 20, 12, Text.empty()));
        nameField.setMaxLength(16);
        nameField.setDrawsBackground(false);
        nameField.visible = adding();
        nameField.active = adding();
        if (adding()) setFocused(nameField);
    }

    private int panelWidth() { return Math.min(260, width - 48); }
    private int formX() { return (width - panelWidth()) / 2; }
    private int formFieldWidth() { return panelWidth() - generateWidth() - 6; }
    private int generateWidth() { return Ui.width(Text.translatable("whitevisuals.accounts.random").getString()) + 16; }
    private int generateX() { return formX() + formFieldWidth() + 6; }
    private int continueY() { return formInputY() + 28; }
    private int carouselY() { return Math.min(height / 2, height - 158); }
    /** Platz -1 (links außen) ist "Hinzufügen": dort gewählt erscheint das Formular. */
    private boolean adding() { return selectedIndex < 0; }
    /** Gewähltes Profil steht immer in der Mitte; Platz 0 ist "Hinzufügen", Profil i liegt auf Platz i + 1. */
    private float slotX(int slot, float focusT) {
        return width / 2f + (slot - 1 - (previousSelected + (selectedIndex - previousSelected) * focusT)) * STEP;
    }
    private void select(int index) {
        if (index < -1 || index >= profiles.size() || index == selectedIndex) return;
        previousSelected = selectedIndex;
        selectedIndex = index;
        optionsOpen = false;
        focusAt = System.currentTimeMillis();
        error = "";
        nameField.visible = adding();
        nameField.active = adding();
        if (!adding()) nameField.setText("");
        setFocused(adding() ? nameField : null);
    }
    private int formInputY() { return carouselY() + 84; }

    @Override
    public void tick() {
        super.tick();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MainMenu.sky(0.66f, 0.5f, 0.2f);
        context.fillGradient(0, 0, width, height, 0x66070B1A, 0x9907101E);
        long now = System.currentTimeMillis();
        float intro = ease(now - opened, 420), focusT = ease(now - focusAt, FOCUS_MS);

        positionAddControls(focusT);
        drawModeToggle(context, focusT);
        Ui.bold(context, "WhiteVisuals", 12, 16, 0xFF8FB4DC);
        var today = java.time.LocalDateTime.now();
        var locale = java.util.Locale.forLanguageTag(client.getLanguageManager().getLanguage().replace('_', '-'));
        String time = today.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        String date = today.format(java.time.format.DateTimeFormatter.ofPattern("EE, d MMMM", locale));
        float timeX = width - 12 - Ui.boldWidth(time);
        Ui.bold(context, time, timeX, 16, 0xFFFFFFFF);
        if (width >= 420) Ui.text(context, date, timeX - 8 - Ui.width(date), 16, 0xFF9AA1AF);
        int titleY = height < 400 ? 48 : 60;
        String title = Text.translatable("whitevisuals.accounts.brandGreeting").getString();
        int brand = title.indexOf("WhiteVisuals");
        String head = brand < 0 ? title : title.substring(0, brand), tail = brand < 0 ? "" : title.substring(brand);
        float scale = Math.min(1.8f, (width - 16) / Ui.boldWidth(title));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(width / 2f, titleY);
        context.getMatrices().scale(scale, scale);
        float left = -Ui.boldWidth(title, scale) / 2;
        Ui.bold(context, head, left, 0, Ui.alpha(0xFFFFFF, intro));
        Ui.bold(context, tail, left + Ui.boldWidth(head, scale), 0, Ui.alpha(0x8FB4DC, intro));
        context.getMatrices().popMatrix();
        String subtitle = Text.translatable("whitevisuals.accounts.subtitle").getString();
        if (height >= 300) Ui.text(context, subtitle, (width - Ui.width(subtitle)) / 2f, titleY + 24, 0xFFB6BBC7);

        updateHovered(mouseX, mouseY, now);
        drawCarousel(context, now, focusT);
        drawAddPanel(context, focusT, mouseX, mouseY);
        drawHistory(context, mouseX, mouseY);
        drawHints(context);
        if (!error.isEmpty()) {
            String message = Text.translatable(error).getString();
            Ui.text(context, message, (width - Ui.width(message)) / 2f, continueY() + 27, 0xFFFF7777);
        }
        super.render(context, mouseX, mouseY, delta);
        Ui.fade = 1;
    }

    private void drawModeToggle(DrawContext context, float t) {
        int x = width / 2 - 72, y = 16;
        float from = previousSelected < 0 ? 74 : 4, to = adding() ? 74 : 4;
        Ui.round(context, x + from + (to - from) * t, y + 3, 66, 18, 6, 0x33FFFFFF);
        String old = Text.translatable("whitevisuals.accounts.old").getString();
        String fresh = Text.translatable("whitevisuals.accounts.new").getString();
        Ui.text(context, old, x + 37 - Ui.width(old) / 2f, y + 8, adding() ? 0xFF8A93A3 : 0xFFFFFFFF);
        Ui.text(context, fresh, x + 107 - Ui.width(fresh) / 2f, y + 8, adding() ? 0xFFFFFFFF : 0xFF8A93A3);
    }

    private void drawCarousel(DrawContext context, long now, float focusT) {
        int y = carouselY();
        for (int slot = 0; slot <= profiles.size(); slot++) {
            float x = slotX(slot, focusT);
            if (x < -STEP || x > width + STEP) continue;
            if (slot == 0) {
                boolean over = adding() || addHovered;
                float oldSize = previousSelected < 0 ? 56 : 40, newSize = adding() ? 56 : 40;
                float size = oldSize + (newSize - oldSize) * focusT + (addHovered && !adding() ? 6 : 0);
                Ui.fade = over ? 1 : .85f;
                Ui.circle(context, x - size / 2, y - size / 2, size, 0, 0xB20E1420);
                Ui.circle(context, x - size / 2, y - size / 2, size, over ? 1.5f : .75f, over ? 0xAADDE5F1 : 0x5589A6CA);
                centered(context, "+", x, y - 4, 0xFFF0F4FA);
                centered(context, Text.translatable("whitevisuals.accounts.add").getString(), x, y + 37, 0xFFD8DEE8);
                if (over) centered(context, Text.translatable("whitevisuals.accounts.addHint").getString(), x, y + 51, 0xFF9AA1AF);
                continue;
            }
            int index = slot - 1;
            String profile = profiles.get(index);
            boolean selected = index == selectedIndex;
            boolean current = profile.equalsIgnoreCase(client.getSession().getUsername());
            float oldSize = index == previousSelected ? 56 : 38, newSize = selected ? 56 : 38;
            float hover = hoverFactor(index, now);
            float size = oldSize + (newSize - oldSize) * focusT + 4 * hover;
            Ui.fade = selected ? 1 : .7f + .3f * hover;
            drawAvatar(context, profile, x, y, size, selected);
            if (current) {
                float dot = x + size * .34f, dotY = y + size * .34f;
                Ui.round(context, dot - 5, dotY - 5, 10, 10, 5, 0xFF0D111A);
                Ui.round(context, dot - 3.5f, dotY - 3.5f, 7, 7, 3.5f, 0xFF6EDC9A);
            }
            if (!selected) {
                centered(context, Ui.fit(profile, STEP - 4), x, y + 37, hover > .5f ? 0xFFFFFFFF : 0xFF9AA1AF);
                continue;
            }
            centered(context, Ui.fit(profile, 110), x, y + 37, 0xFFFFFFFF);
            if (adding()) continue;
            String offline = Text.translatable("whitevisuals.accounts.offline").getString();
            String active = Text.translatable("whitevisuals.accounts.active").getString();
            float first = Ui.width(offline) + 10, second = current ? Ui.width(active) + 10 : 0;
            float badgeX = x - (first + (current ? second + 4 : 0)) / 2;
            badge(context, offline, badgeX, y + 50, first, 0xB23A4252, 0xFFE0E6F0);
            if (current) badge(context, active, badgeX + first + 4, y + 50, second, 0xB2226E5B, 0xFFE0FFF5);
            String date = OfflineAccounts.addedOn(profile);
            if (!date.isEmpty()) centered(context, Text.translatable("whitevisuals.accounts.added", date).getString(), x, y + 68, 0xFF9AA1AF);
            if (!optionsOpen) centered(context, Text.translatable("whitevisuals.accounts.options").getString(), x, y + 82, 0xFFD8DEE8);
            else {
                String left = current ? "whitevisuals.accounts.copy" : "whitevisuals.accounts.use";
                centered(context, Text.translatable(left).getString(), profiles.size() > 1 ? x - 40 : x, y + 82, 0xFFD8DEE8);
                if (profiles.size() > 1) centered(context, Text.translatable("whitevisuals.accounts.remove").getString(), x + 40, y + 82, 0xFFFF7777);
            }
        }
        Ui.fade = 1;
    }

    private float historyX(int i) { return width / 2f - (servers.size() * 116 - 6) / 2f + i * 116; }
    private boolean historyShown() { return !adding() && client.world == null && !servers.isEmpty() && carouselY() + 132 < height - 20; }

    private void drawHistory(DrawContext context, int mouseX, int mouseY) {
        if (!historyShown()) return;
        int y = carouselY() + 98;
        Ui.text(context, Text.translatable("whitevisuals.accounts.history").getString(), historyX(0), y, 0xFF9AA1AF);
        for (int i = 0; i < servers.size(); i++) {
            float x = historyX(i);
            boolean over = mouseX >= x && mouseX < x + 110 && mouseY >= y + 10 && mouseY < y + 34;
            Ui.round(context, x, y + 10, 110, 24, 7, Ui.alpha(0xFFFFFF, over ? .13f : .055f));
            Ui.text(context, Ui.fit(servers.get(i).name(), 98), x + 6, y + 13, 0xFFFFFFFF);
            Ui.text(context, Ui.fit(servers.get(i).address(), 98), x + 6, y + 23, 0xFF9AA1AF);
        }
    }

    private void drawHints(DrawContext context) {
        String[] parts = {adding() ? "" : (selectedIndex + 1) + " / " + profiles.size(), "",
            hintText("wheelKey"), hintText("select"), "Enter", hintText("enter"), "Esc", hintText("back")};
        if (adding()) parts[0] = Text.translatable("whitevisuals.accounts.addLabel").getString();
        float total = -10;
        for (int i = 0; i < parts.length; i += 2)
            total += Ui.width(parts[i]) + (parts[i + 1].isEmpty() ? 0 : 3 + Ui.width(parts[i + 1])) + 10;
        float x = (width - total) / 2;
        for (int i = 0; i < parts.length; i += 2) {
            Ui.text(context, parts[i], x, height - 14, 0xFFE0E6F0);
            x += Ui.width(parts[i]) + 3;
            Ui.text(context, parts[i + 1], x, height - 14, 0xFF8A93A3);
            x += (parts[i + 1].isEmpty() ? -3 : Ui.width(parts[i + 1])) + 10;
        }
    }

    private static String hintText(String key) { return Text.translatable("whitevisuals.accounts.hint." + key).getString(); }

    private static void centered(DrawContext context, String text, float x, float y, int color) {
        Ui.text(context, text, x - Ui.width(text) / 2f, y, color);
    }

    private static void badge(DrawContext context, String text, float x, float y, float w, int back, int color) {
        Ui.round(context, x, y, w, 13, 4, back);
        Ui.text(context, text, x + 5, y + 2.5f, color);
    }

    private void positionAddControls(float modeT) {
        if (!adding() || nameField == null) return;
        int y = formInputY() + 7 + Math.round((1 - modeT) * 7);
        nameField.setPosition(nameField.getX(), y);
    }

    private void drawAddPanel(DrawContext context, float modeT, int mouseX, int mouseY) {
        if (!adding()) return;
        int offset = Math.round((1 - modeT) * 7), y = formInputY() + offset, w = panelWidth();
        Ui.fade = modeT;
        Ui.bold(context, Text.translatable("whitevisuals.accounts.addLabel").getString(), formX(), y - 14, 0xFFE8EDF5);
        Ui.round(context, formX(), y, formFieldWidth(), 22, 7, 0x66101828);
        Ui.outline(context, formX(), y, formFieldWidth(), 22, 7, nameField.isFocused() ? 0xCC5C83AB : 0x42FFFFFF);
        String generate = Text.translatable("whitevisuals.accounts.random").getString();
        drawAction(context, generateX(), y, generateWidth(), 22, generate, false,
            hit(mouseX, mouseY, generateX(), formInputY(), generateWidth(), 22));
        String typed = nameField.getText().trim();
        // eigener Platzhalter: der des Spiels verschwindet, sobald das Feld den Fokus hat
        if (nameField.getText().isEmpty())
            Ui.text(context, Text.translatable("whitevisuals.accounts.nameHint").getString(), formX() + 14, y + 7, 0xFF6F7889);
        String label = Text.translatable("whitevisuals.accounts.continue", typed.isEmpty() ? client.getSession().getUsername() : typed).getString();
        drawAction(context, formX(), continueY() + offset, w, 22, Ui.fit(label, w - 24), true,
            hit(mouseX, mouseY, formX(), continueY(), w, 22));
        Ui.fade = 1;
    }

    private static boolean hit(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    private void drawAction(DrawContext context, int x, int y, int w, int h, String label, boolean primary, boolean hovered) {
        if (primary) Ui.round(context, x, y, w, h, 9, hovered ? 0xFF6E93B8 : 0xFF5C83AB);
        else {
            Ui.round(context, x, y, w, h, 9, Ui.alpha(0xFFFFFF, hovered ? .11f : .045f));
            Ui.outline(context, x, y, w, h, 9, Ui.alpha(0xFFFFFF, hovered ? .28f : .12f));
        }
        Ui.text(context, label, x + (w - Ui.width(label)) / 2f, y + (h - 9) / 2f + 1, 0xFFFFFFFF);
    }

    private void drawAvatar(DrawContext context, String name, float centerX, float centerY, float size, boolean selected) {
        float x = centerX - size / 2, y = centerY - size / 2;
        Ui.circle(context, x - 3, y - 3, size + 6, 0, 0xC60D111A);
        var skin = SkinAvatars.get(name);
        if (skin == null) Ui.circle(context, x, y, size, 0, 0xFFFFFFFF, (px, py, w, d, argb) -> drawFallbackSpan(context, name, px, py, w, d, argb));
        else {
            var texture = skin.body().texturePath();
            // Texturmaß 8 * d: ein Schritt ist genau ein Bildschirmpixel. Erst das Gesicht (u = 8), dann der Hut (u = 40)
            for (int layer : new int[] {1, 5})
                Ui.circle(context, x, y, size, 0, 0xFFFFFFFF, (px, py, w, d, argb) -> context.drawTexture(RenderPipelines.GUI_TEXTURED,
                    texture, px, py, layer * d + px, d + py, w, 1, w, 1, 8 * d, 8 * d, argb));
        }
        Ui.circle(context, x - 3, y - 3, size + 6, .75f, selected ? 0x8CA9D9FF : 0x2AFFFFFF);
    }

    private void updateHovered(int mouseX, int mouseY, long now) {
        addHovered = Math.abs(mouseX - slotX(0, 1)) <= 34 && Math.abs(mouseY - carouselY()) <= 34;
        int next = -1;
        for (int i = 0; i < profiles.size(); i++)
            if (Math.abs(mouseX - slotX(i + 1, 1)) <= 34 && Math.abs(mouseY - carouselY()) <= 34) { next = i; break; }
        if (next != hoveredIndex) {
            previousHovered = hoveredIndex;
            hoveredIndex = next;
            hoverAt = now;
        }
    }

    private float hoverFactor(int index, long now) {
        float t = ease(now - hoverAt, 150);
        return (previousHovered == index ? 1 - t : 0) + (hoveredIndex == index ? t : 0);
    }

    private static void drawFallbackSpan(DrawContext context, String name, int px, int py, int width, int size, int argb) {
        int hue = java.awt.Color.HSBtoRGB((name.hashCode() & 0xFFFF) / 65535f, .42f, .78f) & 0xFFFFFF;
        int hair = Ui.mix(hue, 0x11131A, .66f), face = Ui.mix(hue, 0xE9B795, .72f);
        int row = py * 8 / size;
        for (int col = px * 8 / size; col < 8; col++) {
            int color = face;
            if (row <= 1 || row == 2 && (col < 2 || col > 5) || row == 3 && (col == 0 || col == 7)) color = hair;
            if (row == 4 && (col == 2 || col == 5)) color = 0x20232A;
            if (row == 4 && (col == 1 || col == 6)) color = 0xFFFFFF;
            if (row == 6 && (col == 3 || col == 4)) color = Ui.mix(face, 0x7E5147, .35f);
            int x1 = Math.max(col * size / 8, px), x2 = Math.min((col + 1) * size / 8, px + width);
            if (x1 < x2) context.fill(x1, py, x2, py + 1, argb & 0xFF000000 | color & 0xFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int tx = width / 2 - 72;
        if (my >= 16 && my <= 40 && mx >= tx && mx < tx + 144) {
            if (mx >= tx + 72) select(-1);
            else if (adding()) select(currentIndex());
            return true;
        }
        int y = carouselY();
        if (adding()) {
            if (hit((int) mx, (int) my, generateX(), formInputY(), generateWidth(), 22)) {
                nameField.setText("Player" + (1000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(9000)));
                setFocused(nameField);
                return true;
            }
            if (hit((int) mx, (int) my, formX(), continueY(), panelWidth(), 22)) {
                continueAsProfile();
                return true;
            }
        }
        if (my >= y - 34 && my <= y + 46) {
            for (int slot = 0; slot <= profiles.size(); slot++) {
                if (Math.abs(mx - slotX(slot, 1)) >= 34) continue;
                if (slot == 0) {
                    select(-1);
                    return true;
                }
                int index = slot - 1;
                long now = System.currentTimeMillis();
                if (index == lastClickedIndex && now - lastProfileClick <= 900) activateProfile(index);
                lastClickedIndex = index;
                lastProfileClick = now;
                select(index);
                return true;
            }
        }
        double offset = mx - width / 2.0;
        if (!adding() && !profiles.isEmpty() && my >= y + 79 && my <= y + 93 && Math.abs(offset) <= 80) {
            String profile = profiles.get(selectedIndex);
            if (!optionsOpen) optionsOpen = true;
            else if (profiles.size() > 1 && offset > 0) {
                // das laufende Konto steht immer in der Liste: erst auf ein anderes wechseln, dann löschen
                if (profile.equalsIgnoreCase(client.getSession().getUsername()))
                    OfflineAccounts.activate(profiles.get(selectedIndex == 0 ? 1 : 0));
                OfflineAccounts.remove(profile);
                clearAndInit();
            } else if (profile.equalsIgnoreCase(client.getSession().getUsername())) {
                client.keyboard.setClipboard(profile);
                optionsOpen = false;
            } else activateProfile(selectedIndex);
            return true;
        }
        if (historyShown()) for (int i = 0; i < servers.size(); i++) {
            float x = historyX(i);
            if (mx >= x && mx < x + 110 && my >= carouselY() + 108 && my < carouselY() + 132) {
                var server = servers.get(i);
                ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), client, ServerAddress.parse(server.address()),
                    new ServerInfo(server.name(), server.address(), ServerInfo.ServerType.OTHER), false, null);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        select(selectedIndex + (vertical < 0 ? 1 : -1));
        return true;
    }

    private int currentIndex() {
        for (int i = 0; i < profiles.size(); i++) if (profiles.get(i).equalsIgnoreCase(client.getSession().getUsername())) return i;
        return 0;
    }

    private void continueAsProfile() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) { close(); return; }
        if (!OfflineAccounts.valid(name)) { error = "whitevisuals.accounts.invalid"; return; }
        boolean exists = profiles.stream().anyMatch(profile -> profile.equalsIgnoreCase(name));
        if (!exists && profiles.size() >= 8) { error = "whitevisuals.accounts.limit"; return; }
        if (!exists) OfflineAccounts.add(name);
        profiles = OfflineAccounts.list().stream().limit(8).toList();
        profiles.forEach(SkinAvatars::load);
        selectedIndex = 0;
        for (int i = 0; i < profiles.size(); i++) if (profiles.get(i).equalsIgnoreCase(name)) selectedIndex = i;
        activateProfile(selectedIndex);
    }

    private void activateProfile(int index) {
        if (index < 0 || index >= profiles.size()) return;
        // das laufende Konto: nur zurück, sonst trennte Enter im Spiel die Verbindung
        if (profiles.get(index).equalsIgnoreCase(client.getSession().getUsername())) { close(); return; }
        OfflineAccounts.activate(profiles.get(index));
        if (client.world != null) client.disconnect(new TitleScreen(), false, false);
        else client.setScreen(new TitleScreen());
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
            if (adding()) continueAsProfile();
            else activateProfile(selectedIndex);
            return true;
        }
        // Pfeile blättern, außer im Feld steht Text (dort bewegen sie den Cursor)
        int step = input.key() == GLFW.GLFW_KEY_RIGHT ? 1 : input.key() == GLFW.GLFW_KEY_LEFT ? -1 : 0;
        if (step != 0 && (!adding() || nameField.getText().isEmpty())) {
            select(selectedIndex + step);
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private static float ease(long elapsed, long duration) {
        float x = Math.max(0, Math.min(1, elapsed / (float) duration));
        return x * x * (3 - 2 * x);
    }
}
