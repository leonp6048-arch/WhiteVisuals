package nightclient.lite;

import net.minecraft.client.MinecraftClient;

/** Öffentliche Zugänge für die Mixins */
public final class Bridge {
    private static int ticks;

    private Bridge() {}

    public static void pixels(Runnable draw) {
        Game.pixels(draw);
    }

    /** Starttest (-Dnightclient.shots=true): Welt laden, HUD und Menü fotografieren, beenden */
    public static void tick() {
        if (!Boolean.getBoolean("nightclient.shots")) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            if (client.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen && ++ticks == 40) {
                net.minecraft.util.registry.DynamicRegistryManager.Impl registries = net.minecraft.util.registry.DynamicRegistryManager.create();
                client.createWorld("lite-" + System.currentTimeMillis(), new net.minecraft.world.level.LevelInfo("lite", net.minecraft.world.GameMode.CREATIVE, false, net.minecraft.world.Difficulty.PEACEFUL, true,
                    new net.minecraft.world.GameRules(), net.minecraft.resource.DataPackSettings.SAFE_MODE), registries, net.minecraft.world.gen.GeneratorOptions.getDefaultOptions(registries.get(net.minecraft.util.registry.Registry.DIMENSION_TYPE_KEY),
                    registries.get(net.minecraft.util.registry.Registry.BIOME_KEY), registries.get(net.minecraft.util.registry.Registry.NOISE_SETTINGS_WORLDGEN)));
                ticks = 100;
            }
            return;
        }
        ticks++;
        if (ticks == 110) for (Module module : Lite.INSTANCE.modules.values()) module.on = true;
        if (ticks == 110) {
            client.player.sendChatMessage("/give @s diamond_sword");
            client.player.sendChatMessage("/replaceitem entity @s armor.head diamond_helmet{Damage:100}");
        }
        if (ticks == 300) shot(client, "hud");
        if (ticks == 310) client.openScreen(new MenuScreen());
        if (ticks == 350) shot(client, "menu");
        if (ticks == 380) client.scheduleStop();
    }

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotUtils.saveScreenshot(client.runDirectory, "lite-" + name + ".png", client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight(), client.getFramebuffer(), text -> System.out.println("SHOT " + name));
    }
}
