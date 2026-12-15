package nightclient.lite;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class MenuScreen extends Screen {
    private final Menu menu = new Menu();

    MenuScreen() {
        super(Component.literal("NightClient Lite"));
    }

    private static double pixels(double value) {
        return value * Minecraft.getInstance().getWindow().getGuiScale();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Welt bleibt klar, nur die Karten sind dunkel
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Game.pixels(graphics, () -> menu.render(pixels(mouseX), pixels(mouseY)));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        menu.click(pixels(event.x()), pixels(event.y()), event.button());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (menu.key(InputConstants.getKey(event).getValue())) onClose();
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        menu.type(event.codepointAsString());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
