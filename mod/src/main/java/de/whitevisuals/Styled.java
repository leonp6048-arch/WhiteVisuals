package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.joml.Matrix3x2fStack;

/**
 * Knöpfe und Regler der Einstellungen des Spiels im WhiteVisuals-Stil: dunkles Glas, feiner Rand, weißer Text.
 * Gezeichnet statt der Bilder des Spiels; Verhalten, Größe und Stelle bleiben die des Spiels.
 */
public final class Styled {
    private Styled() {}

    /** Gilt für das Einstellungsmenü mit Unterseiten, Ladebildschirme, Server- und Weltenliste und alle Menüs ohne Welt */
    public static boolean active() {
        Screen screen = MinecraftClient.getInstance().currentScreen;
        // Auch der Abbrechen-Knopf auf den eigenen Ladebildschirmen (Verbinden, Welt betreten) sowie Server- und Weltenliste im Glas-Stil
        // Außerhalb einer Welt jedes Menü (Direkt verbinden, Server hinzufügen, Getrennt, Bestätigen …): keine grauen Knöpfe mehr
        return Visuals.mainMenu() && (MinecraftClient.getInstance().world == null || screen instanceof OptionsScreen || screen instanceof GameOptionsScreen || Loading.handles(screen)
            || screen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen
            || screen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen);
    }

    public static void button(DrawContext context, ClickableWidget widget) {
        float x = widget.getX(), y = widget.getY(), w = widget.getWidth(), h = widget.getHeight();
        boolean hover = widget.active && widget.isSelected();
        glass(context, x, y, w, h, hover);
        label(context, widget, x, y, w, h, widget.active ? (hover ? 1f : 0.86f) : 0.32f);
    }

    /** Regler: Glasfläche, gefüllter Teil bis zum Wert, schmaler weißer Griff */
    public static void slider(DrawContext context, ClickableWidget widget, double value) {
        float x = widget.getX(), y = widget.getY(), w = widget.getWidth(), h = widget.getHeight();
        boolean hover = widget.active && widget.isSelected();
        glass(context, x, y, w, h, hover);
        float knob = x + 3 + (float) value * (w - 10);
        Ui.round(context, x + 2, y + 2, Math.max(0, knob - x - 2), h - 4, 5, Ui.alpha(0xFFFFFF, hover ? 0.14f : 0.09f));
        Ui.round(context, knob + 1, y + 3, 2, h - 6, 1, Ui.alpha(0xFFFFFF, widget.active ? 0.75f : 0.3f)); // schmal: verdeckt den Text nicht
        label(context, widget, x, y, w, h, widget.active ? 1f : 0.32f);
    }

    private static void glass(DrawContext context, float x, float y, float w, float h, boolean hover) {
        Ui.round(context, x, y, w, h, 6, Ui.alpha(Ui.base(), 0.72f));
        Ui.round(context, x, y, w, h, 6, Ui.alpha(0xFFFFFF, hover ? 0.1f : 0.03f));
        Ui.outline(context, x, y, w, h, 6, Ui.alpha(0xFFFFFF, hover ? 0.55f : 0.13f));
    }

    /** Mittig, zu lange Texte werden schmaler gezogen statt abgeschnitten */
    private static void label(DrawContext context, ClickableWidget widget, float x, float y, float w, float h, float alpha) {
        String text = widget.getMessage().getString();
        float width = Ui.width(text), room = w - 12, squeeze = width > room ? room / width : 1;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + w / 2 - width * squeeze / 2, y + (h - 9) / 2f + 0.5f);
        matrices.scale(squeeze, 1);
        Ui.text(context, text, 0, 0, Ui.alpha(0xFFFFFF, alpha));
        matrices.popMatrix();
    }
}
