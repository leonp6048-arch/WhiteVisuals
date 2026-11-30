package de.whitevisuals;

import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Emote-Rad: Tänze und Stimmungen im Kreis, Maus zeigt, Klick spielt. Glas wie das Hauptmenü. */
public final class EmoteScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6;
    private final List<String> emotes = Emotes.all();
    private final long opened = System.currentTimeMillis();

    public EmoteScreen() {
        super(Text.translatable("whitevisuals.module.emotes"));
    }

    private float radius() {
        return Math.min(width, height) * 0.36f;
    }

    /** Feld unter der Maus oder −1 in der Mitte */
    private int hovered(double mouseX, double mouseY) {
        double dx = mouseX - width / 2.0, dy = mouseY - height / 2.0;
        if (dx * dx + dy * dy < Math.pow(radius() * 0.42, 2) || emotes.isEmpty()) return -1;
        double angle = Math.atan2(dy, dx) + Math.PI / 2;
        if (angle < 0) angle += Math.PI * 2;
        return (int) Math.round(angle / (Math.PI * 2) * emotes.size()) % emotes.size();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 200f);
        float cx = width / 2f, cy = height / 2f, r = radius() * (0.9f + 0.1f * appear);
        int accent = Visuals.settings.color("emotes.color");
        int over = hovered(mouseX, mouseY);
        // Mitte: Name des gewählten Emotes
        float core = r * 0.4f;
        Ui.card(context, cx - core, cy - core, core * 2, core * 2, core, accent, 0.9f * appear);
        String title = over < 0 ? Text.translatable("whitevisuals.emotes.pick").getString() : Text.translatable("whitevisuals.emote." + emotes.get(over)).getString();
        Ui.bold(context, title, cx - Ui.boldWidth(title) / 2, cy - 4, over < 0 ? SOFT : WHITE);
        for (int i = 0; i < emotes.size(); i++) {
            double a = Math.PI * 2 * i / emotes.size() - Math.PI / 2;
            boolean mood = emotes.get(i).startsWith("mood_");
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            String name = Text.translatable("whitevisuals.emote." + emotes.get(i)).getString();
            float w = Math.max(44, Ui.width(name) + 14), h = 18;
            boolean active = i == over;
            if (active) Hud.glow(context, x - w / 2, y - h / 2, w, h, 9, accent, 0.5f * appear);
            Ui.card(context, x - w / 2, y - h / 2, w, h, 9, active ? accent : 0xFFFFFF, (active ? 1f : 0.8f) * appear);
            if (mood) Ui.round(context, x - w / 2 + 5, y - 1.5f, 3, 3, 1.5f, 0xFF000000 | accent);
            Ui.text(context, name, x - Ui.width(name) / 2f + (mood ? 2 : 0), y - 4, active ? WHITE : 0xFFD8D8DE);
        }
        String hint = Text.translatable("whitevisuals.emotes.hint").getString();
        Ui.text(context, hint, cx - Ui.width(hint) / 2f, cy + r + 18, 0xFF6C6C76);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int index = hovered(click.x(), click.y());
        if (index >= 0) {
            Sounds.play(true, client.options.getSoundVolume(SoundCategory.MASTER));
            close();
            Emotes.play(client, emotes.get(index));
        } else if (Emotes.playing() != null) {
            close();
            Emotes.stop(client);
        }
        return true;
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
    public boolean shouldPause() {
        return false;
    }
}
