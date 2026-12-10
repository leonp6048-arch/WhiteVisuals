package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Eigener Mauszeiger in Menüs: Pfeil, Punkt, Ring oder Kreuz in eigener Farbe und Größe; der Systemzeiger wird versteckt */
final class Cursor {
    private static boolean hidden;

    private Cursor() {}

    static void draw(DrawContext context, int mouseX, int mouseY) {
        Settings settings = Visuals.settings;
        long window = MinecraftClient.getInstance().getWindow().getHandle();
        boolean on = settings != null && settings.enabled("cursor");
        if (!on) {
            if (hidden && GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_HIDDEN) GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            hidden = false;
            return;
        }
        // nur ein sichtbarer Zeiger wird versteckt (im Spiel ist er ohnehin gefangen)
        if (GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_NORMAL) GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
        hidden = true;
        String style = settings.get("cursor.style");
        int size = Math.round(settings.number("cursor.size"));
        int color = 0xFF000000 | settings.color("cursor.color");
        // Pfeil: Spitze oben links; die anderen Formen sitzen mittig auf der Maus
        int x = style.equals("arrow") ? mouseX - Math.round(size * 0.05f) : mouseX - size / 2, y = style.equals("arrow") ? mouseY - Math.round(size * 0.05f) : mouseY - size / 2;
        context.createNewRootLayer();
        context.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("whitevisuals", "textures/cursor/" + style + ".png"), x, y, 0, 0, size, size, size, size, color);
    }
}
