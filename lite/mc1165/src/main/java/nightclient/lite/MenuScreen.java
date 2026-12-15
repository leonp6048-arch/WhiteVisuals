package nightclient.lite;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

public final class MenuScreen extends Screen {
    private final Menu menu = new Menu();

    MenuScreen() {
        super(new LiteralText("NightClient Lite"));
    }

    private static double pixels(double value) {
        return value * MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        Game.pixels(() -> menu.render(pixels(mouseX), pixels(mouseY)));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        menu.click(pixels(mouseX), pixels(mouseY), button);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (menu.key(key)) onClose();
        return true;
    }

    @Override
    public boolean charTyped(char letter, int modifiers) {
        menu.type(String.valueOf(letter));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
