package de.whitevisuals;

import java.nio.file.Path;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** Skin wechseln: PNG wählen, Modell klassisch/schmal, zurücksetzen. Glaskarte wie die anderen Menüs. */
public final class SkinScreen extends Screen {
    private static final int W = 316, H = 190, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, PANEL = 88, FIGURE = 130;
    private final Screen parent;
    private String notice = "";
    private boolean noticeGood, uploading, dragging;
    private long noticeAt;
    private final long opened = System.currentTimeMillis();
    /** Modellwechsel: Zeitpunkt für die Dreh-Blende der Figur, gleitende Markierung im Umschalter (0 = klassisch, 1 = schmal) */
    private long switched;
    private float knob = -1, yaw = 25;
    private long lastFrame;
    private PlayerEntityModel wide, thin;

    public SkinScreen(Screen parent) {
        super(Text.translatable("whitevisuals.skin.title"));
        this.parent = parent;
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float top() {
        return (height - H) / 2f;
    }

    @Override
    protected void init() {
        wide = new PlayerEntityModel(client.getLoadedEntityModels().getModelPart(EntityModelLayers.PLAYER), false);
        thin = new PlayerEntityModel(client.getLoadedEntityModels().getModelPart(new EntityModelLayer(Identifier.ofVanilla("player_slim"), "main")), true); // EntityModelLayers.PLAYER_SLIM gibt es doppelt
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        MainMenu.sky(0.66f, 0.5f, 0.2f);
        context.fillGradient(0, 0, width, height, 0x66070B1A, 0x9907101E);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        boolean light = Ui.light;
        Ui.light = Ui.lightOn();
        try {
            card(context, mouseX, mouseY);
        } finally {
            Ui.light = light;
        }
    }

    private void card(DrawContext context, int mouseX, int mouseY) {
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 220f);
        float x = left(), y = top() + (1 - appear) * 8;
        Hud.glow(context, x, y, W, H, 12, Visuals.settings.color(Catalog.ACCENT.key()), 0.3f * appear);
        Ui.card(context, x, y, W, H, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PERSON, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, tr("whitevisuals.skin.title"), x + 25, y + 12, WHITE);
        String esc = tr("whitevisuals.skin.esc");
        Ui.text(context, esc, x + W - 12 - Ui.width(esc), y + 12, SOFT);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), Ui.tone(0x14FFFFFF));
        Ui.round(context, x + 12, y + 34, PANEL, FIGURE, 8, 0x40000000);
        figure(context, x + 12, y + 34, appear);
        float bx = x + 112, bw = W - 124;
        boolean own = Skins.asset() != null;
        Ui.text(context, tr(own ? "whitevisuals.skin.active" : "whitevisuals.skin.none"), bx, y + 37, own ? WHITE : SOFT);
        button(context, mouseX, mouseY, bx, y + 52, bw, tr("whitevisuals.skin.choose"), true);
        float fade = Ui.fade;
        if (!own) { // ohne eigenen Skin blass und ohne Wirkung
            Ui.fade = fade * 0.4f;
            mouseX = -1;
        }
        modelSwitch(context, mouseX, mouseY, bx, y + 74, bw, Skins.slim());
        button(context, mouseX, mouseY, bx, y + 96, bw, tr("whitevisuals.skin.reset"), false);
        // Für alle: ins Minecraft-Konto übernehmen (nur mit Microsoft-Konto möglich)
        if (!Skins.account()) {
            Ui.fade = fade * 0.4f;
            mouseX = -1;
        }
        button(context, mouseX, mouseY, bx, y + 118, bw, Ui.fit(tr(uploading ? "whitevisuals.skin.uploading" : "whitevisuals.skin.everyone"), bw - 16), false);
        Ui.fade = fade;
        boolean told = System.currentTimeMillis() - noticeAt < 4000;
        Ui.text(context, Ui.fit(told ? notice : tr(Skins.account() ? "whitevisuals.skin.only" : "whitevisuals.skin.offlinehint"), W - 24), x + 12, y + 172,
            told ? noticeGood ? 0xFF8AFFB0 : 0xFFFF8A8A : SOFT);
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    /** Die eigene Figur (eigener Skin, sonst der des Kontos), dreht sich ruhig und lässt sich ziehen; nach einem Modellwechsel eine volle Drehung */
    private void figure(DrawContext context, float px, float py, float appear) {
        long now = System.currentTimeMillis();
        if (!dragging && lastFrame != 0) yaw += Math.min(0.1f, (now - lastFrame) / 1000f) * 22;
        lastFrame = now;
        float t = switched == 0 ? 1 : Math.min(1, (now - switched) / 520f);
        float ease = t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
        SkinTextures account = client.getSkinProvider().supplySkinTextures(client.getGameProfile(), false).get();
        boolean own = Skins.asset() != null, slim = (own ? Skins.model() : account.model()) == PlayerSkinType.SLIM;
        context.addPlayerSkin(slim ? thin : wide, own ? Skins.ID : account.body().texturePath(), 0.9f * FIGURE / 2.125f * (0.9f + 0.1f * appear) * (1 - 0.08f * (float) Math.sin(Math.PI * t)),
            -5, yaw + 360 * ease, -1.0625f, Math.round(px), Math.round(py), Math.round(px + PANEL), Math.round(py + FIGURE));
    }

    /** Umschalter klassisch | schmal: weiße Markierung gleitet weich zur gewählten Hälfte */
    private void modelSwitch(DrawContext context, int mouseX, int mouseY, float x, float y, float w, boolean slim) {
        float target = slim ? 1 : 0;
        knob = knob < 0 ? target : knob + (target - knob) * 0.22f;
        if (Math.abs(target - knob) < 0.002f) knob = target;
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
        Ui.round(context, x, y, w, 16, 6, over ? 0x24FFFFFF : 0x14FFFFFF);
        Ui.outline(context, x, y, w, 16, 6, over ? 0x66FFFFFF : 0x26FFFFFF);
        float half = (w - 4) / 2;
        Ui.round(context, x + 2 + half * knob, y + 2, half, 12, 4.5f, 0xE6FFFFFF);
        String[] labels = {tr("whitevisuals.skin.classic"), tr("whitevisuals.skin.slim")};
        for (int i = 0; i < 2; i++) {
            float lit = 1 - Math.abs(knob - i); // Schrift wechselt mit der Markierung von Weiß zu Schwarz
            int c = Ui.mix(Ui.light ? 0xAF5271 : 0xFFFFFF, 0x000000, lit);
            Ui.text(context, labels[i], x + 2 + half * i + (half - Ui.width(labels[i])) / 2f, y + 4, 0xFF000000 | c);
        }
    }

    private void button(DrawContext context, int mouseX, int mouseY, float x, float y, float w, String label, boolean primary) {
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
        if (primary) Ui.round(context, x, y, w, 16, 6, over ? 0xFFFFFFFF : 0xE6FFFFFF);
        else {
            Ui.round(context, x, y, w, 16, 6, over ? 0x2EFFFFFF : 0x14FFFFFF);
            Ui.outline(context, x, y, w, 16, 6, over ? 0x80FFFFFF : 0x26FFFFFF);
        }
        Ui.text(context, label, x + 8, y + 4, primary ? 0xFF000000 : WHITE);
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        float x = left(), y = top(), bx = x + 112, bw = W - 124;
        double mx = click.x(), my = click.y();
        boolean own = Skins.asset() != null;
        if (in(mx, my, x + 12, y + 34, PANEL, FIGURE)) dragging = true;
        else if (in(mx, my, bx, y + 52, bw, 16)) choose();
        else if (own && in(mx, my, bx, y + 74, bw, 16)) {
            boolean slim = mx >= bx + bw / 2;
            if (slim == Skins.slim()) return true;
            Skins.slim(slim);
            switched = System.currentTimeMillis();
            Sounds.play(true, volume());
        } else if (own && in(mx, my, bx, y + 96, bw, 16)) {
            Skins.reset();
            Sounds.play(false, volume());
        } else if (own && Skins.account() && !uploading && in(mx, my, bx, y + 118, bw, 16)) {
            uploading = true;
            Skins.upload(error -> {
                uploading = false;
                tell(error == null ? "whitevisuals.skin.uploaded" : error, error == null);
            });
        } else return super.mouseClicked(click, doubled);
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging) yaw -= (float) dx * 2;
        return dragging || super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = false;
        return super.mouseReleased(click);
    }

    private void tell(String key, boolean good) {
        notice = tr(key);
        noticeGood = good;
        noticeAt = System.currentTimeMillis();
        Sounds.play(good, volume());
    }

    /** Dateiauswahl des Systems (blockiert kurz, wie jeder Datei-Dialog) */
    private void choose() {
        String path;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.png"));
            filters.flip();
            path = TinyFileDialogs.tinyfd_openFileDialog(tr("whitevisuals.skin.choose"), "", filters, "PNG (64×64)", false);
        }
        if (path == null) return;
        String error = Skins.importFile(Path.of(path));
        if (error == null) Sounds.play(true, volume());
        else tell(error, false);
    }

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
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
        client.setScreen(parent);
    }
}
