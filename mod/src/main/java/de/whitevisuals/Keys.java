package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Tasten der Einstellungen: Tastatur-Codes von GLFW (bis 348) oder Maustasten als MOUSE + Knopf (Mitte, Seitentasten …).
 * So passt beides in denselben Wert (0 … 512) und alte Einstellungen bleiben gültig.
 */
public final class Keys {
    public static final int MOUSE = 400;

    private Keys() {}

    /** Code für eine Maustaste (0 = links, 1 = rechts, 2 = Mitte, 3/4 = Seitentasten) */
    public static int mouse(int button) {
        return MOUSE + button;
    }

    public static boolean isMouse(int code) {
        return code >= MOUSE && code < MOUSE + 8;
    }

    /** Ist die Taste gerade gedrückt? 0 = keine Taste */
    public static boolean down(int code) {
        if (code <= 0) return false;
        var window = MinecraftClient.getInstance().getWindow();
        if (isMouse(code)) return GLFW.glfwGetMouseButton(window.getHandle(), code - MOUSE) == GLFW.GLFW_PRESS;
        return InputUtil.isKeyPressed(window, code);
    }

    /** Anzeigename, z. B. „R“ oder „Maustaste 4“ (vom Spiel übersetzt) */
    public static String name(int code) {
        return (isMouse(code) ? InputUtil.Type.MOUSE.createFromCode(code - MOUSE) : InputUtil.Type.KEYSYM.createFromCode(code)).getLocalizedText().getString();
    }
}
