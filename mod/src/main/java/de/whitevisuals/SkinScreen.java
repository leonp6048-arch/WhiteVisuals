package de.whitevisuals;

import java.nio.file.Path;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** Skin wechseln: PNG wählen, Modell klassisch/schmal, zurücksetzen. Glaskarte wie die anderen Menüs. */
public final class SkinScreen extends Screen {
    private static final int W = 240, H = 172, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6;
    private final Screen parent;
    private String notice = "";
    private boolean noticeGood, uploading;
    private long noticeAt;
    private final long opened = System.currentTimeMillis();
    /** Modellwechsel: Zeitpunkt für die Dreh-Blende der Figur, gleitende Markierung im Umschalter (0 = klassisch, 1 = schmal) */
    private long switched;
    private float knob = -1, yaw = 200;
    private long lastFrame;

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
        int accent = Visuals.settings.color(Catalog.ACCENT.key());
        Hud.glow(context, x, y, W, H, 12, accent, 0.3f * appear);
        Ui.card(context, x, y, W, H, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PERSON, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, Text.translatable("whitevisuals.skin.title").getString(), x + 25, y + 12, WHITE);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), Ui.tone(0x14FFFFFF));
        // Vorschau: die eigene Figur in 3D, dreht sich ruhig; beim Modellwechsel eine weiche Drehung mit kurzem Einfedern
        float px = x + 12, py = y + 34;
        Ui.round(context, px, py, 64, 64, 8, 0x40000000);
        Ui.round(context, px + 14, py + 58, 36, 2, 1, 0x1AFFFFFF); // Boden
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        yaw += dt * 22;
        if (client.player != null) figure(context, px, py, appear, now);
        else if (Skins.asset() != null) { // im Hauptmenü ohne Spieler: Gesicht weich vergrößert
            context.drawTexture(RenderPipelines.GUI_TEXTURED, Skins.ID, Math.round(px + 12), Math.round(py + 10), 8, 8, 40, 40, 8, 8, 64, 64);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, Skins.ID, Math.round(px + 12), Math.round(py + 10), 40, 8, 40, 40, 8, 8, 64, 64);
        } else Ui.icon(context, Ui.Icon.PERSON, px + 20, py + 18, 24, 0x66FFFFFF);
        float bx = x + 84, bw = W - 96;
        button(context, mouseX, mouseY, bx, y + 38, bw, tr("whitevisuals.skin.choose"), true);
        modelSwitch(context, mouseX, mouseY, bx, y + 58, bw, Skins.slim());
        button(context, mouseX, mouseY, bx, y + 78, bw, tr("whitevisuals.skin.reset"), false);
        // Für alle: ins Minecraft-Konto übernehmen (nur mit Microsoft-Konto möglich)
        boolean can = Skins.asset() != null && Skins.account() && !uploading;
        String upload = uploading ? tr("whitevisuals.skin.uploading") : tr("whitevisuals.skin.everyone");
        if (can) button(context, mouseX, mouseY, x + 12, y + 102, W - 24, upload, true);
        else {
            Ui.round(context, x + 12, y + 102, W - 24, 16, 6, 0x0FFFFFFF);
            Ui.text(context, upload, x + 20, y + 106, 0xFF6C6C76);
        }
        String state = Skins.asset() != null ? tr("whitevisuals.skin.active") : tr("whitevisuals.skin.none");
        Ui.text(context, state, x + 16, y + 124, Skins.asset() != null ? WHITE : SOFT);
        Ui.text(context, Ui.fit(tr(Skins.account() ? "whitevisuals.skin.only" : "whitevisuals.skin.offlinehint"), W - 28), x + 16, y + 138, 0xFF6C6C76);
        if (System.currentTimeMillis() - noticeAt < 4000) Ui.text(context, Ui.fit(notice, W - 28), x + 16, y + 152, noticeGood ? 0xFF8AFFB0 : 0xFFFF8A8A);
        else Ui.text(context, tr("whitevisuals.skin.esc"), x + 16, y + 152, 0xFF6C6C76);
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    /** Die eigene Figur; nach einem Modellwechsel eine volle Drehung (weich ein- und auslaufend) und leichtes Einfedern */
    private void figure(DrawContext context, float px, float py, float appear, long now) {
        var player = client.player;
        float t = switched == 0 ? 1 : Math.min(1, (now - switched) / 520f);
        float ease = t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
        float pop = 1 - 0.08f * (float) Math.sin(Math.PI * t);
        var state = client.getEntityRenderDispatcher().getAndUpdateRenderState(player, 1f);
        if (state instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState living) {
            living.bodyYaw = yaw + 360 * ease;
            living.relativeHeadYaw = 0;
            living.pitch = 0;
            living.displayName = null;
            living.invisible = false;
        }
        int x1 = Math.round(px + 4), y1 = Math.round(py + 2), x2 = Math.round(px + 60), y2 = Math.round(py + 60);
        float size = (y2 - y1) / 2.3f * pop * (0.9f + 0.1f * appear);
        context.addEntity(state, size / player.getScale(), new org.joml.Vector3f(0, player.getHeight() / 2 + 0.0625f, 0),
            new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8)),
            new org.joml.Quaternionf().rotateX((float) Math.toRadians(8)), x1, y1, x2, y2);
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

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        float x = left(), y = top(), bx = x + 84, bw = W - 96;
        double mx = click.x(), my = click.y();
        if (mx >= bx && mx < bx + bw) {
            if (my >= y + 38 && my < y + 54) choose();
            else if (my >= y + 58 && my < y + 74) {
                String pick = mx < bx + bw / 2 ? "classic" : "slim";
                if (pick.equals("slim") == Skins.slim()) return true;
                Skins.slim(pick.equals("slim"));
                switched = System.currentTimeMillis();
                OnlineClient.uploadSkin(false);
                Sounds.play(true, volume());
            } else if (my >= y + 78 && my < y + 94) {
                Skins.reset();
                OnlineClient.uploadSkin(true);
                Sounds.play(false, volume());
            }
            return true;
        }
        if (mx >= x + 12 && mx < x + W - 12 && my >= y + 102 && my < y + 118 && Skins.asset() != null && Skins.account() && !uploading) {
            uploading = true;
            Skins.upload(error -> {
                uploading = false;
                noticeGood = error == null;
                notice = tr(error == null ? "whitevisuals.skin.uploaded" : error);
                noticeAt = System.currentTimeMillis();
                Sounds.play(error == null, volume());
            });
            return true;
        }
        return super.mouseClicked(click, doubled);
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
        if (error == null) {
            OnlineClient.uploadSkin(false);
            Sounds.play(true, volume());
        } else {
            notice = tr(error);
            noticeGood = false;
            noticeAt = System.currentTimeMillis();
            Sounds.play(false, volume());
        }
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
