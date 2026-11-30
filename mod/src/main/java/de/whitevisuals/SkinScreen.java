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
    private static final int W = 240, H = 150, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6;
    private final Screen parent;
    private String notice = "";
    private long noticeAt;
    private final long opened = System.currentTimeMillis();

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
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 220f);
        float x = left(), y = top() + (1 - appear) * 8;
        Settings settings = Visuals.settings;
        int accent = settings.color(Catalog.ACCENT.key());
        Hud.glow(context, x, y, W, H, 12, accent, 0.3f * appear);
        Ui.card(context, x, y, W, H, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PERSON, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, Text.translatable("whitevisuals.skin.title").getString(), x + 25, y + 12, WHITE);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);
        // Vorschau: Gesicht mit Hutschicht, groß und pixelgenau
        float px = x + 16, py = y + 40;
        Ui.round(context, px - 4, py - 4, 56, 56, 8, 0x40000000);
        if (Skins.asset() != null) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, Skins.ID, Math.round(px), Math.round(py), 8, 8, 48, 48, 8, 8, 64, 64);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, Skins.ID, Math.round(px), Math.round(py), 40, 8, 48, 48, 8, 8, 64, 64);
        } else {
            Ui.icon(context, Ui.Icon.PERSON, px + 12, py + 12, 24, 0x66FFFFFF);
        }
        float bx = x + 84, bw = W - 96;
        button(context, mouseX, mouseY, bx, y + 38, bw, tr("whitevisuals.skin.choose"), true);
        String model = settings.get("skin.model").equals("slim") ? tr("whitevisuals.skin.slim") : tr("whitevisuals.skin.classic");
        button(context, mouseX, mouseY, bx, y + 58, bw, tr("whitevisuals.skin.model") + ": " + model, false);
        button(context, mouseX, mouseY, bx, y + 78, bw, tr("whitevisuals.skin.reset"), false);
        String state = Skins.asset() != null ? tr("whitevisuals.skin.active") : tr("whitevisuals.skin.none");
        Ui.text(context, state, x + 16, y + 102, Skins.asset() != null ? WHITE : SOFT);
        Ui.text(context, tr("whitevisuals.skin.only"), x + 16, y + 116, 0xFF6C6C76);
        if (System.currentTimeMillis() - noticeAt < 3000) Ui.text(context, notice, x + 16, y + 130, 0xFFFF8A8A);
        else Ui.text(context, tr("whitevisuals.skin.esc"), x + 16, y + 130, 0xFF6C6C76);
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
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
                Visuals.settings.set("skin.model", Visuals.settings.get("skin.model").equals("slim") ? "classic" : "slim");
                Visuals.settings.save();
                Sounds.play(true, volume());
            } else if (my >= y + 78 && my < y + 94) {
                Skins.reset();
                OnlineClient.uploadSkin(true);
                if (Visuals.settings.enabled("skin")) Visuals.settings.toggle("skin");
                Visuals.settings.save();
                Sounds.play(false, volume());
            }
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
            if (!Visuals.settings.enabled("skin")) Visuals.settings.toggle("skin");
            Visuals.settings.save();
            OnlineClient.uploadSkin(false);
            Sounds.play(true, volume());
        } else {
            notice = tr(error);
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
