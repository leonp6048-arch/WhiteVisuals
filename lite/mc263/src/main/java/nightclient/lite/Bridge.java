package nightclient.lite;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Öffentliche Zugänge für die Mixins */
public final class Bridge {
    private static int ticks;

    private Bridge() {}

    public static void pixels(GuiGraphicsExtractor graphics, Runnable draw) {
        Game.pixels(graphics, draw);
    }

    /** Starttest (-Dnightclient.shots=true): Welt laden, HUD und Menü fotografieren, beenden */
    public static void tick() {
        if (!Boolean.getBoolean("nightclient.shots")) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            if (ticks < 100 && client.gui.overlay() == null && ++ticks == 60) {
                client.createWorldOpenFlows().createFreshLevel("lite-" + System.currentTimeMillis(),
                    new LevelSettings("lite", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                    WorldOptions.defaultWithRandomSeed(), WorldPresets::createNormalWorldDimensions, new TitleScreen());
                ticks = 100;
            }
            return;
        }
        ticks++;
        if (ticks == 110) {
            for (Module module : Lite.INSTANCE.modules.values()) module.on = true;
            client.getConnection().sendCommand("give @s diamond_sword");
            client.getConnection().sendCommand("item replace entity @s armor.head with diamond_helmet[damage=100]");
        }
        if (ticks == 300) shot(client, "hud");
        if (ticks == 310) client.gui.setScreen(new MenuScreen());
        if (ticks == 350) shot(client, "menu");
        if (ticks == 380) client.stop();
    }

    private static void shot(Minecraft client, String name) {
        net.minecraft.client.Screenshot.grab(client.gameDirectory, "lite-" + name + ".png", client.gameRenderer.mainRenderTarget(), 1, text -> System.out.println("SHOT " + name));
    }
}
