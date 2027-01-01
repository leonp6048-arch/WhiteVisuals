package de.whitevisuals.test;

import de.whitevisuals.MenuScreen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.Perspective;
import org.lwjgl.glfw.GLFW;

/** Startet echtes Minecraft, erzeugt eine Welt und fotografiert die Module:  gradle runClientGameTest */
public final class HudGameTest implements FabricClientGameTest {
    private static final String HUD = "\"island\",\"targethud\",\"targetfx\",\"outline\"";
    private long writes;
    private final double[] cursor = new double[2];
    private final String[] name = new String[1];

    @Override
    public void runTest(ClientGameTestContext context) {
        if (Boolean.getBoolean("wv.nocturne")) { nocturne(context); return; }
        if (System.getProperty("wv.list") != null) { listShots(context, Path.of(System.getProperty("wv.list"))); return; }
        if (Boolean.getBoolean("wv.compat")) {
            compat(context);
            return;
        }
        if (Boolean.getBoolean("wv.all")) {
            sweep(context);
            return;
        }
        if (System.getProperty("wv.bench") != null) {
            bench(context, Path.of(System.getProperty("wv.bench")));
            return;
        }
        if (System.getProperty("wv.perf") != null) {
            perf(context, Path.of(System.getProperty("wv.perf")));
            return;
        }
        if (Boolean.getBoolean("wv.scenes")) {
            sceneShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v35")) {
            v35Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v34")) {
            v34Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v33")) {
            v33Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v31")) {
            v31Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v29")) {
            v29Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v28")) {
            v28Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.modcheck")) {
            modCheck(context);
            return;
        }
        if (Boolean.getBoolean("wv.v27")) {
            fireShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v26")) {
            v26Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v25")) {
            v25Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.saturn")) {
            saturnShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v24")) {
            v24Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v23")) {
            v23Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v22")) {
            v22Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.v21")) {
            v21Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.motion")) {
            motionShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.chunks")) {
            chunkShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.render0910")) {
            render0910(context);
            return;
        }
        if (Boolean.getBoolean("wv.render099")) {
            render099(context);
            return;
        }
        if (Boolean.getBoolean("wv.render097")) {
            render097(context);
            return;
        }
        if (Boolean.getBoolean("wv.fx3")) {
            fx3Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.fx2")) {
            fx2Shots(context);
            return;
        }
        if (Boolean.getBoolean("wv.shaderfx")) {
            shaderFxShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.nova")) {
            novaShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.opt")) {
            optShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.winter")) {
            winterShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.shots")) {
            websiteShots(context);
            return;
        }
        if (Boolean.getBoolean("wv.prev")) {
            previews(context);
            return;
        }
        if (Boolean.getBoolean("wv.refs")) {
            refs(context);
            return;
        }
        if (Boolean.getBoolean("wv.menu")) {
            menu(context);
            return;
        }
        if (Boolean.getBoolean("wv.quick")) {
            quick(context);
            return;
        }
        if (Boolean.getBoolean("wv.v20")) {
            v20(context);
            return;
        }
        if (Boolean.getBoolean("wv.v19")) {
            v19(context);
            return;
        }
        if (Boolean.getBoolean("wv.v18")) {
            v18(context);
            return;
        }
        if (Boolean.getBoolean("wv.features")) {
            features(context);
            return;
        }
        // Eigenes Hauptmenü und das Modulmenü daraus
        context.waitTicks(20);
        context.takeScreenshot("title");
        // Echter Mausklick auf „Module & Configs“ (dritter Knopf)
        context.getInput().setCursorPos(218, 364); // dritter Knopf: Kopf bei 50, Knöpfe ab 134, je 20
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitForScreen(MenuScreen.class);
        context.waitTicks(10);
        context.takeScreenshot("title-modules");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.waitTicks(30);
        context.takeScreenshot("hd-title");
        context.getInput().resizeWindow(854, 480);
        context.waitTicks(20);
        config(HUD + ",\"watermark\",\"keystrokes\",\"potions\",\"armorwarn\",\"crosshair\"", "");
        // Ohne VSync hängt der Test nicht, wenn das Spielfenster verdeckt ist
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            String[] setup = {
                "gamemode survival @a",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone",
                "execute at @p run fill ~-8 ~ ~-8 ~8 ~6 ~8 minecraft:air",
                "tp @a ~ ~ ~ 0 0",
                "execute as @p at @s run summon minecraft:villager ^ ^ ^2.8 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}",
                "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                "item replace entity @a armor.head with minecraft:iron_helmet[damage=160]",
                "effect give @a minecraft:speed 900 0 true",
                "effect give @a minecraft:resistance 900 4 true",
                "tp @a ~ ~ ~ 0 12"
            };
            for (String command : setup) {
                world.getServer().runCommand(command);
                context.waitTicks(4);
            }
            context.waitTicks(80);
            context.takeScreenshot("hud-all");

            for (String mode : new String[] {"orbits", "ghosts", "pointers", "ring", "marker", "contour", "crystals", "cube"}) {
                config(HUD, "\"targetfx.mode\":\"" + mode + "\"");
                context.waitTicks(40);
                context.takeScreenshot("target-" + mode);
            }

            // Treffer: rote Farbe, Partikel, sinkender Lebensbalken
            config(HUD + ",\"particles\"", "\"targetfx.mode\":\"ghosts\",\"particles.color\":\"#4fe3ff\"");
            context.waitTicks(40);
            context.getInput().pressKey(options -> options.attackKey);
            context.waitTicks(4);
            context.takeScreenshot("target-hit");

            // Feuer-Aura um das Ziel und an der Hand, dann Kristall-Auren
            config(HUD + ",\"fireaura\"", "\"targetfx.mode\":\"orbits\"");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.attackKey);
            context.waitTicks(3);
            context.takeScreenshot("fire-aura-hit");
            context.waitTicks(30);
            config("\"fireaura\"", "");
            context.waitTicks(30);
            context.takeScreenshot("fire-aura");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:end_crystal ^2 ^ ^4 {ShowBottom:0b}");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:end_crystal ^-2 ^ ^4 {ShowBottom:0b}");
            for (String style : new String[] {"halo", "prism", "pulse"}) {
                config("\"crystalaura\"", "\"crystalaura.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.takeScreenshot("crystal-" + style);
            }
            world.getServer().runCommand("kill @e[type=minecraft:end_crystal]");
            context.waitTicks(8);
            context.takeScreenshot("crystal-burst");
            context.runOnClient(client -> MenuScreen.testShow("waypoints"));
            context.waitTicks(10);
            context.takeScreenshot("waypoint-screen");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            // Freunde: sich selbst als Freund eintragen, dann Esc-Menü mit Leiste
            config("\"friends\"", "");
            context.waitTicks(30);
            context.runOnClient(client -> MenuScreen.testShow("group"));
            context.waitTicks(5);
            context.runOnClient(client -> name[0] = client.getSession().getUsername());
            context.runOnClient(client -> de.whitevisuals.Visuals.testFriend(name[0]));
            context.waitTicks(5);
            context.takeScreenshot("friends-screen");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(10);
            context.takeScreenshot("friends-esc");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);

            // Flugbahn: Enderperle in der Hand, leicht nach oben gezielt
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:ender_pearl 16");
            world.getServer().runCommand("tp @a ~ ~ ~ 20 8");
            config("\"trajectories\"", "");
            context.waitTicks(30);
            context.takeScreenshot("trajectory-pearl");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 12");

            // Neue HUD-Teile, Scoreboard, Bossleiste, Umhang, Item Physics, Breadcrumbs
            config("\"island\",\"cps\",\"streak\",\"totems\",\"speed\",\"compass\",\"scoreboard\",\"bossbar\",\"paperdoll\",\"cape\",\"itemphysics\",\"breadcrumbs\",\"hitmarker\"", "");
            world.getServer().runCommand("give @a minecraft:totem_of_undying 3");
            world.getServer().runCommand("scoreboard objectives add wv dummy {\"text\":\"WhiteVisuals\"}");
            world.getServer().runCommand("scoreboard objectives setdisplay sidebar wv");
            world.getServer().runCommand("scoreboard players set Kills wv 12");
            world.getServer().runCommand("scoreboard players set Coins wv 340");
            world.getServer().runCommand("bossbar add wv {\"text\":\"Event: Crystal PvP\"}");
            world.getServer().runCommand("bossbar set wv players @a");
            world.getServer().runCommand("bossbar set wv value 60");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:item ^ ^ ^2 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:32767}");
            context.waitTicks(40);
            context.takeScreenshot("new-hud");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            context.getInput().holdKey(options -> options.leftKey);
            context.waitTicks(20);
            context.getInput().releaseKey(options -> options.leftKey);
            context.waitTicks(5);
            context.takeScreenshot("cape-breadcrumbs");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            world.getServer().runCommand("scoreboard objectives remove wv");
            world.getServer().runCommand("bossbar remove wv");
            world.getServer().runCommand("kill @e[type=minecraft:item]");

            // Totem-Pop: Totem in die zweite Hand, tödlicher Schaden
            config("\"totempop\"", "");
            world.getServer().runCommand("effect clear @a minecraft:resistance");
            world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
            context.waitTicks(30);
            world.getServer().runCommand("damage @p 100 minecraft:generic");
            context.waitTicks(8);
            context.takeScreenshot("totem-pop");
            context.waitTicks(40);
            world.getServer().runCommand("effect give @a minecraft:resistance 900 4 true");
            world.getServer().runCommand("effect give @a minecraft:instant_health 1 5 true");

            // Todes-Effekt Geist und Sprung-Formen
            config("\"killfx\"", "\"killfx.who\":\"all\"");
            context.waitTicks(30);
            world.getServer().runCommand("execute as @p at @s run summon minecraft:zombie ^ ^ ^3 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
            context.waitTicks(10);
            world.getServer().runCommand("kill @e[type=minecraft:zombie]");
            context.waitTicks(14);
            context.takeScreenshot("death-ghost");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            world.getServer().runCommand("tp @a ~ ~ ~ 0 40");
            for (String style : new String[] {"star", "cube", "hexagon"}) {
                config("\"jump\"", "\"jump.style\":\"" + style + "\",\"jump.radius\":\"28\"");
                context.waitTicks(30);
                context.getInput().holdKey(options -> options.jumpKey);
                context.waitTicks(5);
                context.takeScreenshot("jump-" + style);
                context.getInput().releaseKey(options -> options.jumpKey);
                context.waitTicks(20);
            }
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            world.getServer().runCommand("tp @a ~ ~ ~ 0 12");

            // TNT-Zeit als Zahl, Klammern, Wegpunkt, Block-Animation
            config("\"tnttimer\",\"waypoints\",\"blockanim\",\"targetfx\"", "\"targetfx.mode\":\"marker\",\"blockanim.duration\":\"1000\"");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:tnt ^1.5 ^ ^4 {fuse:200}");
            context.waitTicks(30);
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
            context.waitTicks(10);
            context.takeScreenshot("tnt-marker-waypoint");
            world.getServer().runCommand("kill @e[type=minecraft:tnt]");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:stone 16");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 50");
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.useKey);
            context.waitTicks(2);
            context.takeScreenshot("block-anim");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 12");

            for (String mode : new String[] {"flow", "outline"}) {
                config(HUD, "\"outline.mode\":\"" + mode + "\",\"outline.color\":\"#ffffff\",\"outline.color2\":\"#8f7bff\"");
                context.waitTicks(40);
                context.takeScreenshot("hand-" + mode);
            }
            config(HUD + ",\"viewmodel\"", "\"viewmodel.x\":\"-35\",\"viewmodel.y\":\"20\",\"viewmodel.rotz\":\"-30\",\"viewmodel.scale\":\"140\"");
            context.waitTicks(40);
            context.takeScreenshot("hand-moved");

            config("\"island\",\"sky\",\"fog\",\"blockoverlay\",\"jump\"", "\"island.color\":\"#4fe3ff\",\"fog.fogdistance\":\"60\",\"fog.fog\":\"#ff74d4\",\"jump.color\":\"#ffd23f\",\"blockoverlay.color\":\"#4dff88\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 180 25");
            context.waitTicks(40);
            context.takeScreenshot("block-overlay");
            world.getServer().runCommand("tp @a ~ ~ ~ 180 55");
            context.waitTicks(10);
            context.getInput().holdKey(options -> options.jumpKey);
            context.waitTicks(6);
            context.takeScreenshot("jump-ring");
            context.getInput().releaseKey(options -> options.jumpKey);
            world.getServer().runCommand("tp @a ~ ~ ~ 180 -12");
            context.waitTicks(30);
            context.takeScreenshot("sky-fog");

            config("\"island\",\"trails\",\"hat\",\"bright\"", "\"hat.color\":\"#ff74d4\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 20");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            context.waitTicks(40);
            context.getInput().holdKey(options -> options.leftKey);
            context.waitTicks(12);
            context.takeScreenshot("trail-hat");
            context.getInput().releaseKey(options -> options.leftKey);
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));

            // Rechte Umschalttaste öffnet und schließt das Menü
            config(HUD + ",\"sky\"", "");
            context.waitTicks(40);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitForScreen(MenuScreen.class);
            context.waitTicks(10);
            context.takeScreenshot("menu");
            for (String module : new String[] {"outline", "targetfx", "viewmodel"}) {
                context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit(module));
                context.waitTicks(5);
                context.takeScreenshot("menu-" + module);
            }
            // Config speichern: Namen tippen, Eingabetaste
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).showConfigs());
            context.waitTicks(5);
            context.getInput().typeChars("Nacht PvP");
            context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
            context.waitTicks(5);
            context.takeScreenshot("menu-configs");
            if (!Files.isRegularFile(FabricLoader.getInstance().getGameDir().resolve("whitevisuals/configs/cfg-Nacht PvP.json"))) {
                throw new AssertionError("Config wurde nicht gespeichert");
            }
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitForScreen(null);

            // Welt-Shader in allen Stilen
            for (String mode : new String[] {"bloom", "cinema", "mono", "vivid"}) {
                config("\"island\",\"shader\"", "\"shader.mode\":\"" + mode + "\",\"shader.strength\":\"100\"");
                context.waitTicks(40);
                context.takeScreenshot("shader-" + mode);
            }
            // Volle Auflösung (GUI-Skala 4): Schrift, Leisten und Menü müssen scharf bleiben
            context.getInput().resizeWindow(1920, 1080);
            config(HUD + ",\"watermark\",\"keystrokes\",\"potions\"", "");
            context.waitTicks(60);
            context.takeScreenshot("hd-hud");
            config(HUD + ",\"armorhud\",\"inventory\",\"hitcounter\",\"lowhp\",\"worldparticles\",\"effectnotify\"",
                "\"lowhp.threshold\":\"14\"");
            world.getServer().runCommand("effect clear @a minecraft:speed");
            world.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
            world.getServer().runCommand("give @a minecraft:ender_pearl 16");
            world.getServer().runCommand("damage @p 6");
            context.waitTicks(40);
            context.takeScreenshot("hd-new-modules");
            // Hotbar, Wegpunkt, TNT-Timer, Seitenverhältnis
            config(HUD + ",\"waypoints\",\"tnttimer\",\"aspect\",\"chathelper\"", "");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 20");
            context.waitTicks(30);
            context.getInput().pressKey(GLFW.GLFW_KEY_B);
            world.getServer().runCommand("execute as @p at @s run summon minecraft:tnt ^ ^ ^5 {fuse:200}");
            world.getServer().runCommand("say WhiteVisuals");
            world.getServer().runCommand("tp @a ~ ~ ~-6 0 15");
            context.waitTicks(40);
            context.takeScreenshot("hd-extras");
            // Schadenszahlen, HUD-Editor und die kompakten Einstellungen
            config(HUD + ",\"damagenumbers\",\"watermark\",\"keystrokes\"", "\"layout.island.y\":\"820\",\"layout.keystrokes.x\":\"20\"");
            world.getServer().runCommand("tp @a ~ ~ ~6 0 12");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:zombie ^ ^ ^3 {NoAI:1b,Silent:1b}");
            context.waitTicks(30); // Einstellungen werden jede Sekunde neu gelesen
            world.getServer().runCommand("damage @e[type=minecraft:zombie,limit=1,sort=nearest] 7");
            context.waitTicks(6);
            context.takeScreenshot("hd-damage-layout");
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ChatScreen("", false)));
            context.waitTicks(10);
            context.takeScreenshot("hd-editor");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitForScreen(MenuScreen.class);
            context.waitTicks(20);
            context.takeScreenshot("hd-menu");
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit("targetfx"));
            context.waitTicks(10);
            context.takeScreenshot("hd-options");
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit("rendertweaks"));
            context.waitTicks(10);
            context.takeScreenshot("hd-options-toggles");
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit("trails"));
            context.waitTicks(4);
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).openColor("trails.color"));
            context.waitTicks(10);
            context.takeScreenshot("hd-options-color");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
            context.getInput().resizeWindow(854, 480);
            context.waitTicks(20);

            // Mini-Items und Low Fire, brennend fotografiert
            config("\"miniitems\",\"lowfire\"", "");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            world.getServer().runCommand("effect give @a minecraft:fire_resistance 60 0 true");
            world.getServer().runCommand("execute at @p run setblock ~ ~ ~ minecraft:fire");
            context.waitTicks(40);
            context.takeScreenshot("lowfire-miniitems");
            config("", "");
            context.waitTicks(40);
            context.takeScreenshot("fire-vanilla");

            // Atmosphäre: Glaswürfel am Himmel, Hand-Aura, Schwung-Stile, Spieler-Leuchten, Hitzeflimmern
            world.getServer().runCommand("execute at @p run setblock ~ ~ ~ minecraft:air");
            config("\"worldparticles\",\"sky\"", "\"sky.time\":\"night\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 -25");
            context.waitTicks(120);
            context.takeScreenshot("world-cubes");
            config("\"outline\"", "\"outline.mode\":\"aura\",\"outline.color\":\"#9cc8ff\",\"outline.color2\":\"#ffffff\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            context.waitTicks(40);
            context.takeScreenshot("hand-aura");
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = 0.35f);
            for (String style : new String[] {"smooth", "oldblock", "spin", "bonk"}) {
                config("\"swing\"", "\"swing.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.takeScreenshot("swing-" + style);
            }
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = -1);
            config("\"playerglow\"", "\"playerglow.scope\":\"self\"");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            context.waitTicks(40);
            context.takeScreenshot("player-glow");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            config("\"heathaze\"", "\"heathaze.strength\":\"100\"");
            world.getServer().runCommand("execute as @p at @s run setblock ^ ^-1 ^3 minecraft:lava");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 30");
            context.waitTicks(60);
            context.takeScreenshot("heat-haze");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 -15"); // Blick leicht nach oben: Würfel hinter dem Menü
            // Menü-Wellen hinter dem Menü
            config("\"menuwaves\"", "\"menuwaves.opacity\":\"70\"");
            context.waitTicks(30);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitForScreen(MenuScreen.class);
            context.waitTicks(120);
            context.takeScreenshot("menu-waves");
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit("menuwaves"));
            context.waitTicks(10);
            context.takeScreenshot("menu-waves-edit");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);

            // Treffer-Partikel in mehreren Formen an einem unverwundbaren Zombie
            world.getServer().runCommand("execute at @p run fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 minecraft:smooth_stone");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            world.getServer().runCommand("execute as @p at @s run summon minecraft:zombie ^ ^ ^2.2 {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[180f,0f]}");
            for (String shape : new String[] {"shards", "arcs", "stars", "mix"}) {
                config("\"particles\"", "\"particles.shape\":\"" + shape + "\",\"particles.amount\":\"40\",\"particles.color\":\"#9cc8ff\",\"particles.gravity\":\"20\"");
                context.waitTicks(30);
                context.getInput().pressKey(options -> options.attackKey);
                context.waitTicks(5);
                context.takeScreenshot("hit-" + shape);
            }
            world.getServer().runCommand("kill @e[type=minecraft:zombie]");
            // Free Look: Alt halten, Maus bewegen, loslassen
            config("\"freelook\"", "");
            context.waitTicks(30);
            context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
            context.waitTicks(3);
            context.runOnClient(client -> de.whitevisuals.FreeLook.look(900, -120)); // Mausbewegung kommt im Test nicht an
            context.waitTicks(10);
            context.takeScreenshot("freelook");
            context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
            context.waitTicks(40);
            context.takeScreenshot("freelook-back");
            // Zoom mit Mausrad
            config("\"zoom\"", "");
            context.waitTicks(30);
            context.getInput().holdKey(GLFW.GLFW_KEY_C);
            context.waitTicks(15);
            context.getInput().scroll(3);
            context.waitTicks(15);
            context.takeScreenshot("zoom-scroll");
            context.getInput().releaseKey(GLFW.GLFW_KEY_C);
            context.waitTicks(20);
            // Himmel-Presets
            for (String preset : new String[] {"saturn", "aurora", "space", "dusk", "nebula"}) {
                config("\"sky\"", "\"sky.preset\":\"" + preset + "\",\"sky.time\":\"night\"");
                world.getServer().runCommand("tp @a ~ ~ ~ " + (preset.equals("space") || preset.equals("saturn") ? 30 : preset.equals("dusk") ? 90 : preset.equals("aurora") ? 180 : 130) + " -25");
                context.waitTicks(60);
                context.takeScreenshot("sky-" + preset);
            }
            // Jahreszeiten
            world.getServer().runCommand("tp @a ~ ~ ~ 0 10");
            for (String season : new String[] {"winter", "spring", "summer", "autumn"}) {
                config("\"atmosphere\"", "\"atmosphere.season\":\"" + season + "\"");
                context.waitTicks(90);
                context.takeScreenshot("season-" + season);
            }
            // Glas-Shader mit Kantenglättung
            config("\"shader\",\"worldparticles\"", "\"shader.mode\":\"glass\",\"shader.strength\":\"80\"");
            context.waitTicks(60);
            context.takeScreenshot("shader-glass");
            // Cosmetics der Website am eigenen Spieler, von vorn und von hinten
            world.getServer().runCommand("kill @e[type=!player]");
            world.getServer().runCommand("execute at @p run fill ~-4 ~ ~-4 ~4 ~3 ~4 minecraft:air");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:air");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 10");
            config("\"wings\",\"headwear\",\"backpack\",\"mood\",\"cape\",\"helditem\",\"aura\",\"emotes\"",
                "\"wings.design\":\"glacier\",\"headwear.design\":\"frogking\",\"backpack.design\":\"pack_moon\",\"mood.design\":\"mood_cool\",\"cape.design\":\"orbit\"");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            context.waitTicks(40);
            context.takeScreenshot("cosmetics-front");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            context.waitTicks(10);
            context.takeScreenshot("cosmetics-back");
            config("\"wings\",\"headwear\",\"backpack\",\"cape\",\"aura\",\"emotes\"",
                "\"wings.design\":\"sunstrike\",\"headwear.design\":\"chicken\",\"backpack.design\":\"pack_flame\",\"cape.design\":\"cape_night\",\"aura.style\":\"snow\"");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            context.waitTicks(40);
            context.takeScreenshot("cosmetics-front-2");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            // Krit-Zeichen in der Mitte der Hitbox
            world.getServer().runCommand("execute as @p at @s run summon minecraft:husk ^ ^ ^2.6 {NoAI:1b,Silent:1b,Invulnerable:1b,Tags:[\"crit\"]}");
            for (String style : new String[] {"star", "claws", "slash", "burst"}) {
                config("\"critfx\",\"particles\"", "\"critfx.style\":\"" + style + "\"");
                context.waitTicks(15);
                context.runOnClient(client -> client.world.getEntities().forEach(entity -> {
                    if (entity instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testCrit(entity); // Tags kennt nur der Server
                }));
                context.waitTicks(3);
                context.takeScreenshot("crit-" + style);
            }
            world.getServer().runCommand("kill @e[tag=crit]");
            // Scoreboard verkleinert
            world.getServer().runCommand("scoreboard objectives add wvtest dummy \"Test board\"");
            world.getServer().runCommand("scoreboard objectives setdisplay sidebar wvtest");
            world.getServer().runCommand("scoreboard players set Balance wvtest 25");
            world.getServer().runCommand("scoreboard players set Ping wvtest 193");
            config("\"scoreboard\"", "\"scoreboard.size\":\"70\"");
            context.waitTicks(30);
            context.takeScreenshot("scoreboard-small");
            world.getServer().runCommand("scoreboard objectives remove wvtest");
            // Echte Hände mit Gegenstand in beiden Händen
            world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
            config("\"holdmyitems\"", "");
            context.waitTicks(30);
            context.takeScreenshot("real-hands");
            // Shulker-Vorschau: Box in der Schnellleiste, Inventar öffnen, Shift über der Box
            world.getServer().runCommand("item replace entity @a hotbar.2 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:12}},"
                + "{slot:4,item:{id:\"minecraft:golden_apple\",count:3}},{slot:13,item:{id:\"minecraft:ender_pearl\",count:16}},{slot:26,item:{id:\"minecraft:totem_of_undying\",count:1}}]]");
            world.getServer().runCommand("give @a minecraft:golden_apple 2");
            world.getServer().runCommand("give @a minecraft:bread 5");
            world.getServer().runCommand("effect give @a minecraft:hunger 3 50 true");
            world.getServer().runCommand("damage @p 10");
            config("\"shulker\",\"eathelper\"", "");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.inventoryKey);
            context.waitTicks(10);
            context.runOnClient(client -> { // Mitte von Schnellleisten-Fach 3 in Fensterpixeln
                var screen = client.currentScreen;
                double scale = client.getWindow().getScaleFactor();
                cursor[0] = ((screen.width - 176) / 2 + 8 + 2 * 18 + 8) * scale;
                cursor[1] = ((screen.height - 166) / 2 + 142 + 8) * scale;
            });
            context.getInput().setCursorPos(cursor[0], cursor[1]);
            context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
            context.waitTicks(5);
            context.takeScreenshot("shulker-preview");
            context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
        }
    }

    /** v0.2.0: FT Helper, Item Scroller, ViewModel (leere Hand, Essen), Freunde-Leuchten vor Feuer, Bilder für die Website */
    private void v20(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode creative @a", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                "execute at @p run fill ~-16 ~-1 ~-16 ~16 ~-1 ~16 minecraft:smooth_stone", "execute at @p run fill ~-16 ~ ~-16 ~16 ~12 ~16 minecraft:air",
                "tp @a ~ ~ ~ 0 0", "item replace entity @a weapon.mainhand with minecraft:air"}) {
                world.getServer().runCommand(command);
                context.waitTicks(2);
            }
            int[] home = new int[3];
            context.runOnClient(client -> {
                home[0] = (int) Math.floor(client.player.getX());
                home[1] = (int) client.player.getY();
                home[2] = (int) Math.floor(client.player.getZ());
            });
            String at = home[0] + ".5 " + home[1] + " " + home[2] + ".5";
            // v0.3.6: Kistenansicht in drei Stilen
            String chestAt = home[0] + " " + home[1] + " " + (home[2] + 2);
            world.getServer().runCommand("setblock " + chestAt + " minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:12},{Slot:4b,id:\"minecraft:ender_pearl\",count:16}]}");
            world.getServer().runCommand("tp @a " + at + " 0 30");
            for (String look : new String[] {"dark", "light", "carbon"}) {
                config("\"chestview\"", "\"chestview.style\":\"" + look + "\",\"chestview.sideview\":\"off\"");
                context.waitTicks(20);
                context.getInput().pressKey(options -> options.useKey);
                context.waitTicks(15);
                context.takeScreenshot("v36-chest-" + look);
                context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
                context.waitTicks(5);
            }
            world.getServer().runCommand("setblock " + chestAt + " minecraft:air");
            // Hitboxen: jeder Stil an einem stillen Zombie, Ziel in eigener Farbe
            world.getServer().runCommand("summon minecraft:zombie " + home[0] + ".5 " + home[1] + " " + (home[2] + 3) + ".5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
            world.getServer().runCommand("summon minecraft:zombie " + (home[0] + 2) + ".5 " + home[1] + " " + (home[2] + 4) + ".5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
            world.getServer().runCommand("tp @a " + at + " 0 10");
            for (String style : new String[] {"lines", "softglow", "neon", "scan", "corners", "dashed", "hologram", "rainbow", "gradient"}) {
                config("\"hitboxes\"", "\"hitboxes.style\":\"" + style + "\",\"hitboxes.show\":\"always\",\"hitboxes.thickness\":\"6\"");
                context.waitTicks(15);
                context.takeScreenshot("v36-hitbox-" + style);
            }
            world.getServer().runCommand("kill @e[type=minecraft:zombie]");
            // Welt-Partikel vor Wolken: hoch fliegen, Blick in den Himmel
            config("\"worldparticles\"", "\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"300\"");
            context.runOnClient(client -> client.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.FANCY));
            world.getServer().runCommand("tp @a " + home[0] + " 170 " + home[2] + " 0 -25");
            context.waitTicks(80);
            context.takeScreenshot("v36-motes-clouds");
            world.getServer().runCommand("tp @a " + at + " 0 0");
            context.waitTicks(20);
            // FT Helper: Ankündigungen wie im Chat, eigener Timer, Wechsel der Anarchie
            de.whitevisuals.FtHelper.testServer = true;
            config("\"fthelper\"", "");
            context.waitTicks(30);
            context.runOnClient(client -> {
                var chat = client.inGameHud.getChatHud();
                chat.addMessage(net.minecraft.text.Text.literal("[Анархия-212] Мистический сундук появится через 4 минуты"));
                chat.addMessage(net.minecraft.text.Text.literal("[Анархия-212] Вулкан начнётся через 0:45 на координатах 120 64 -340"));
                chat.addMessage(net.minecraft.text.Text.literal("[Анархия-212] Маяк-убийца появился! x: 15 y: 70 z: -900"));
                de.whitevisuals.FtHelper.command("fth add 12 Мой сундук");
            });
            context.waitTicks(10);
            context.takeScreenshot("v20-fthelper");
            context.runOnClient(client -> {
                de.whitevisuals.FtHelper.command("an305");
                client.inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal("Аирдроп через 9 минут"));
            });
            context.waitTicks(30);
            context.takeScreenshot("v20-fthelper-all");
            // Countdown nur in einer Bossleiste (nicht im Chat): landet ebenfalls in der Liste
            world.getServer().runCommand("bossbar add wv:event \"[Анархия-404] Метеорит через 06:30\"");
            world.getServer().runCommand("bossbar set wv:event players @a");
            context.waitTicks(30);
            context.runOnClient(client -> {
                if (!de.whitevisuals.FtHelper.testHas("Метеорит", "404")) throw new AssertionError("Bossleiste nicht gelesen");
            });
            world.getServer().runCommand("bossbar remove wv:event");
            // Events-Menü aus dem Modulmenü; mit Menü-Wellen, einmal mitten im Aufgehen
            config("\"fthelper\",\"menuwaves\"", "");
            context.waitTicks(30);
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(2);
            context.takeScreenshot("v20-menu-opening");
            context.waitTicks(23);
            context.takeScreenshot("v20-menu-events-pill");
            context.runOnClient(client -> {
                var chat = client.inGameHud.getChatHud();
                for (String line : new String[] {"[Анархия-202] Элитный аирдроп через 4 минуты", "[Анархия-201] Элитный аирдроп через 7 минут",
                    "[Анархия-201] Элитный аирдроп через 6 минут", "[Анархия-203] Элитный аирдроп появился", "[Анархия-305] Шахта откроется через 10 минут",
                    "[Анархия-118] Шахта открыта! 400 30 -120"}) chat.addMessage(net.minecraft.text.Text.literal(line));
            });
            de.whitevisuals.EventsScreen[] eventsScreen = new de.whitevisuals.EventsScreen[1];
            context.runOnClient(client -> client.setScreen(eventsScreen[0] = new de.whitevisuals.EventsScreen(null)));
            context.waitTicks(15);
            context.takeScreenshot("v20-events-current");
            context.runOnClient(client -> eventsScreen[0].testTab(1, ""));
            context.waitTicks(3);
            context.takeScreenshot("v20-events-upcoming");
            context.runOnClient(client -> eventsScreen[0].testTab(2, ""));
            context.waitTicks(3);
            context.takeScreenshot("v20-events-mines");
            context.runOnClient(client -> eventsScreen[0].testTab(1, "201"));
            context.waitTicks(3);
            context.takeScreenshot("v20-events-search");
            context.runOnClient(client -> client.setScreen(null));
            // ClickGUI: mitten im Ausblenden
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(20);
            context.runOnClient(client -> client.currentScreen.close());
            context.waitTicks(2);
            context.takeScreenshot("v20-menu-closing");
            context.waitTicks(10);
            context.runOnClient(client -> { if (client.currentScreen != null) throw new AssertionError("ClickGUI nicht geschlossen"); });
            // Startbildschirm: beim Neuladen der Ressourcen erscheint er wie beim Spielstart
            context.runOnClient(client -> client.reloadResources());
            context.waitTicks(14); // nach dem Einblenden (500 ms)
            context.takeScreenshot("v20-splash");
            context.waitFor(client -> client.getOverlay() == null);
            context.waitTicks(10);
            // TAB-Liste (mit Punkte-Anzeige auch allein sichtbar): mitten im Aufrollen und offen
            world.getServer().runCommand("scoreboard objectives add wvtab dummy");
            world.getServer().runCommand("scoreboard objectives setdisplay list wvtab");
            context.getInput().holdKey(options -> options.playerListKey);
            context.waitTicks(1);
            context.takeScreenshot("v20-tab-opening");
            context.waitTicks(10);
            context.takeScreenshot("v20-tab-open");
            context.getInput().releaseKey(options -> options.playerListKey);
            context.waitTicks(2);
            context.takeScreenshot("v20-tab-closing");
            world.getServer().runCommand("scoreboard objectives remove wvtab");
            de.whitevisuals.FtHelper.testServer = false;
            config("\"fthelper\"", "");
            context.waitTicks(30);
            context.takeScreenshot("v20-fthelper-offserver");
            // Rüstungs-Effekte (dritte Person) und Vorschau mit Aura und Hut
            for (String slot : new String[] {"head with minecraft:iron_helmet", "chest with minecraft:iron_chestplate", "legs with minecraft:iron_leggings", "feet with minecraft:iron_boots"}) {
                world.getServer().runCommand("item replace entity @a armor." + slot);
            }
            context.runOnClient(client -> {
                client.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
                client.inGameHud.getChatHud().clear(false);
            });
            for (String style : new String[] {"energy", "heartbeat", "rainbow", "ember"}) {
                config("\"armorfx\",\"aura\",\"hat\"", "\"armorfx.style\":\"" + style + "\",\"armorfx.color\":\"#ff4fd8\",\"armorfx.color2\":\"#8f7bff\",\"armorfx.tint\":\"#8f7bff\",\"armorfx.tintstrength\":\"40\",\"aura.style\":\"orbit\"");
                context.waitTicks(30);
                context.takeScreenshot("v20-armorfx-" + style);
            }
            // dasselbe ohne Shaderpack
            shaders(context, false);
            context.waitTicks(20);
            context.takeScreenshot("v20-armorfx-shimmer-vanilla");
            shaders(context, true);
            context.waitTicks(20);
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            MenuScreen[] cosmetics = new MenuScreen[1];
            context.runOnClient(client -> client.setScreen(cosmetics[0] = MenuScreen.testOpen(null)));
            context.runOnClient(client -> cosmetics[0].testEdit("aura"));
            context.waitTicks(25);
            context.takeScreenshot("v20-preview-aura");
            // v0.2.6: Vorschau mit vielen Cosmetics (passt ganz ins Fenster), Haltung des Gegenstands
            config("\"pet\",\"aura\",\"hat\",\"wings\",\"cape\",\"helditem\"", "\"pet.type\":\"dragon\",\"aura.style\":\"petals\",\"helditem.design\":\"item_katana\"");
            context.runOnClient(client -> client.setScreen(null));
            context.waitTicks(30);
            context.runOnClient(client -> client.setScreen(cosmetics[0] = MenuScreen.testOpen(null)));
            context.runOnClient(client -> cosmetics[0].testEdit("helditem"));
            context.waitTicks(25);
            context.takeScreenshot("v26-preview-full");
            context.runOnClient(client -> client.setScreen(null));
            // Statusleisten, Verzauberungen, Netherite-Schwert im Design
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_sword[enchantments={sharpness:5,unbreaking:2,fire_aspect:2}]");
            world.getServer().runCommand("effect give @a minecraft:absorption 60 0");
            String[] bars = {"bar", "pill", "segments", "numeric", "icons"};
            for (int i = 0; i < bars.length; i++) {
                config("\"statusbars\",\"enchants\",\"swords\"", "\"statusbars.health\":\"" + bars[i] + "\",\"statusbars.food\":\"" + bars[i]
                    + "\",\"statusbars.armor\":\"" + bars[i] + "\",\"swords.design\":\"storm\"");
                context.waitTicks(30);
                context.takeScreenshot("v26-bars-" + bars[i]);
            }
            // Werkzeuge im Design, FPS mit Verlauf und Farbe, Block-Overlay „scan“
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_pickaxe");
            world.getServer().runCommand("item replace entity @a hotbar.1 with minecraft:diamond_axe");
            world.getServer().runCommand("item replace entity @a hotbar.2 with minecraft:iron_shovel");
            world.getServer().runCommand("execute at @p run setblock ~ ~ ~3 minecraft:stone");
            config("\"swords\",\"blockoverlay\",\"holdmyitems\"", "\"swords.design\":\"solar\",\"fps.graph\":\"on\",\"fps.colorcode\":\"on\",\"blockoverlay.style\":\"scan\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 40");
            context.waitTicks(40);
            context.takeScreenshot("v34-tools-fps-overlay");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            // Totem-Pop-Stile, von vorn
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            for (String style : new String[] {"halo", "wings", "spiral"}) {
                config("\"totempop\"", "\"totempop.style\":\"" + style + "\"");
                world.getServer().runCommand("effect clear @a minecraft:resistance");
                world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
                context.waitTicks(30);
                world.getServer().runCommand("damage @p 100 minecraft:generic");
                context.waitTicks(10);
                context.takeScreenshot("v34-totem-" + style);
                world.getServer().runCommand("effect give @a minecraft:instant_health 1 5");
                context.waitTicks(30);
            }
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            world.getServer().runCommand("gamemode creative @a");
            // Wegpunkte: lange (Arten) und ein schneller, Pfeile am Fadenkreuz
            config("\"waypoints\",\"crosshair\"", "");
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testWaypoint(new net.minecraft.util.math.BlockPos(home[0] + 12, home[1], home[2] + 4));
                de.whitevisuals.Visuals.testQuick(new net.minecraft.util.math.Vec3d(home[0] - 9.5, home[1] + 2.3, home[2] + 6.2));
            });
            context.waitTicks(30);
            context.takeScreenshot("v26-waypoints");
            // Flugspuren: Pfeile, Dreizack, Enderperle fliegen quer durchs Bild (dritte Person)
            config("\"flighttrails\"", "\"flighttrails.style\":\"glimmer\"");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            context.waitTicks(25);
            for (String entity : new String[] {"arrow", "trident", "ender_pearl", "wind_charge", "snowball", "spectral_arrow", "experience_bottle", "egg"}) {
                world.getServer().runCommand("execute at @p run summon minecraft:" + entity + " ~-6 ~3 ~5 {Motion:[0.9d,0.25d,0.1d]}");
                context.waitTicks(1);
            }
            context.waitTicks(7);
            context.takeScreenshot("v26-flighttrails");
            config("\"flighttrails\"", "\"flighttrails.style\":\"pixels\"");
            context.waitTicks(25);
            for (String entity : new String[] {"wind_charge", "snowball", "arrow"}) {
                world.getServer().runCommand("execute at @p run summon minecraft:" + entity + " ~-6 ~2.5 ~5 {Motion:[0.9d,0.2d,0.1d]}");
                context.waitTicks(1);
            }
            context.waitTicks(7);
            context.takeScreenshot("v28-flighttrails-pixels");
            // Pixel-Art-Modus: beim Gehen zerfällt die Figur in Würfel (dritte Person von hinten)
            config("\"pixelart\"", "");
            context.waitTicks(25);
            context.getInput().holdKey(options -> options.forwardKey);
            context.waitTicks(16);
            context.takeScreenshot("v28-pixelart-walk");
            context.getInput().releaseKey(options -> options.forwardKey);
            context.waitTicks(40);
            context.takeScreenshot("v28-pixelart-still");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            // Welt-Partikel (Glaswürfel) vor den Wolken, Blick schräg nach oben; ohne und mit Shaderpack
            config("\"worldparticles\"", "\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"120\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 -25");
            shaders(context, false);
            context.waitTicks(80);
            context.takeScreenshot("v35-world-cubes-vanilla");
            shaders(context, true);
            context.waitTicks(40);
            context.takeScreenshot("v35-world-cubes-shader");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            // Himmel mit mehrfarbigem Verlauf, Blick nach oben
            config("\"sky\"", "\"sky.preset\":\"sunsetfade\",\"sky.time\":\"night\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 -35");
            context.waitTicks(40);
            context.takeScreenshot("v26-sky-gradient");
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            // Island mit taumelndem Planeten, zwei Bilder versetzt
            config("\"island\"", "");
            context.waitTicks(25);
            context.takeScreenshot("v30-island-a");
            context.waitTicks(30);
            context.takeScreenshot("v30-island-b");
            // ClickGUI: vier Spalten sichtbar, dann waagerecht weitergescrollt
            config("\"pet\",\"zoom\",\"sky\",\"swing\",\"pixelart\"", "");
            context.waitTicks(25);
            MenuScreen[] board = new MenuScreen[1];
            context.runOnClient(client -> client.setScreen(board[0] = MenuScreen.testOpen(null)));
            context.waitTicks(25);
            context.takeScreenshot("v26-menu");
            // Seitenleiste: Fenster fährt rechts heraus (mitten in der Animation und offen), Events und Configs
            context.runOnClient(client -> board[0].testRail("events"));
            context.waitTicks(2);
            context.takeScreenshot("v32-rail-opening");
            context.waitTicks(15);
            context.takeScreenshot("v32-rail-events");
            context.runOnClient(client -> board[0].testRail("configs"));
            context.waitTicks(15);
            context.takeScreenshot("v32-rail-configs");
            context.runOnClient(client -> board[0].testRail("configs")); // erneut: schließt
            context.waitTicks(15);
            context.runOnClient(client -> board[0].mouseScrolled(client.getWindow().getScaledWidth() / 2.0, client.getWindow().getScaledHeight() / 2.0, -2, 0));
            context.waitTicks(20);
            context.takeScreenshot("v26-menu-scrolled");
            context.runOnClient(client -> client.setScreen(null));
            // Elytra Swap: Brustpanzer an, Elytra im Inventar; ein Tausch und zurück
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("item replace entity @a inventory.5 with minecraft:elytra");
            context.waitTicks(5);
            context.runOnClient(client -> de.whitevisuals.Swaps.testElytra(client));
            context.waitTicks(5);
            context.runOnClient(client -> {
                if (!client.player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isOf(net.minecraft.item.Items.ELYTRA)) throw new AssertionError("Elytra nicht angelegt");
                de.whitevisuals.Swaps.testElytra(client);
            });
            context.waitTicks(5);
            context.runOnClient(client -> {
                if (!client.player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isOf(net.minecraft.item.Items.IRON_CHESTPLATE)) throw new AssertionError("Brustpanzer nicht zurück");
            });
            // Fast Swap: Streitkolben aus dem Inventar ins gewählte Fach, Totem in die Zweithand
            world.getServer().runCommand("item replace entity @a inventory.12 with minecraft:mace");
            world.getServer().runCommand("item replace entity @a inventory.14 with minecraft:totem_of_undying");
            context.waitTicks(5);
            context.runOnClient(client -> {
                for (String item : de.whitevisuals.Swaps.ITEMS.keySet()) { // jede Fast-Swap-Taste hat ihre Einstellung im Menü
                    if (de.whitevisuals.Catalog.MODULES.get("fastswap").options().stream().noneMatch(o -> o.key().equals("fastswap." + item))) throw new AssertionError("Fast Swap ohne Taste: " + item);
                }
                de.whitevisuals.Swaps.testBring(client, "mace");
                de.whitevisuals.Swaps.testBring(client, "totem");
            });
            context.waitTicks(5);
            context.runOnClient(client -> {
                if (!client.player.getMainHandStack().isOf(net.minecraft.item.Items.MACE)) throw new AssertionError("Fast Swap: Streitkolben nicht in der Hand");
                if (!client.player.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) throw new AssertionError("Fast Swap: Totem nicht in der Zweithand");
            });
            world.getServer().runCommand("gamemode creative @a");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            world.getServer().runCommand("item replace entity @a armor.head with minecraft:air");
            world.getServer().runCommand("item replace entity @a armor.chest with minecraft:air");
            world.getServer().runCommand("item replace entity @a armor.legs with minecraft:air");
            world.getServer().runCommand("item replace entity @a armor.feet with minecraft:air");
            // Item Scroller: Shift gedrückt über fünf Inventarfächer ziehen, alle landen in der Hotbar
            world.getServer().runCommand("gamemode survival @a"); // Überlebens-Inventar statt Kreativ-Tabs
            for (int i = 0; i < 5; i++) world.getServer().runCommand("item replace entity @a inventory." + i + " with minecraft:oak_log 16");
            config("\"itemscroller\"", "");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.inventoryKey);
            context.waitTicks(10);
            context.runOnClient(client -> {
                var screen = (net.minecraft.client.gui.screen.ingame.HandledScreen<?>) client.currentScreen;
                var box = (de.whitevisuals.mixin.HandledScreenAccessor) screen;
                java.util.function.IntFunction<net.minecraft.client.gui.Click> over = id -> {
                    var slot = screen.getScreenHandler().getSlot(id);
                    return new net.minecraft.client.gui.Click(box.whitevisuals$x() + slot.x + 8, box.whitevisuals$y() + slot.y + 8,
                        new net.minecraft.client.input.MouseInput(0, GLFW.GLFW_MOD_SHIFT));
                };
                screen.mouseClicked(over.apply(9), false);
                for (int id = 9; id <= 13; id++) screen.mouseDragged(over.apply(id), 0, 0);
                screen.mouseReleased(over.apply(13));
            });
            context.waitTicks(10);
            context.takeScreenshot("v20-itemscroller");
            context.runOnClient(client -> {
                int moved = 0; // 5 × 16 Stämme stapeln sich in der Hotbar
                for (int i = 0; i < 9; i++) if (client.player.getInventory().getStack(i).isOf(net.minecraft.item.Items.OAK_LOG)) moved += client.player.getInventory().getStack(i).getCount();
                if (moved != 80) throw new AssertionError("Item Scroller: " + moved + " von 80 in der Hotbar");
            });
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            // Inventar-HUD mit Stapel-Zahlen (Pfeile, Enderperlen, Erfahrungsfläschchen)
            for (String command : new String[] {"item replace entity @a inventory.5 with minecraft:arrow 37", "item replace entity @a inventory.6 with minecraft:ender_pearl 16",
                "item replace entity @a inventory.7 with minecraft:experience_bottle 64", "item replace entity @a inventory.8 with minecraft:golden_apple 3"}) world.getServer().runCommand(command);
            config("\"inventory\"", "");
            context.waitTicks(30);
            context.takeScreenshot("v20-inventory-counts");
            world.getServer().runCommand("clear @a");
            world.getServer().runCommand("gamemode creative @a");
            // ViewModel: stark verschoben; leere Hand bleibt wie im Spiel, mit Schwert verschoben, beim Essen zurück zum Mund
            world.getServer().runCommand("tp @a " + at + " 0 10");
            config("\"viewmodel\"", "\"viewmodel.x\":\"-60\",\"viewmodel.y\":\"30\",\"viewmodel.rotz\":\"35\",\"viewmodel.scale\":\"140\"");
            context.waitTicks(30);
            context.takeScreenshot("v20-viewmodel-empty");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            context.waitTicks(20);
            context.takeScreenshot("v20-viewmodel-sword");
            for (String command : new String[] {"gamemode survival @a", "effect give @a minecraft:hunger 3 255", "item replace entity @a weapon.mainhand with minecraft:cooked_beef 8"}) {
                world.getServer().runCommand(command);
            }
            context.waitTicks(70);
            context.takeScreenshot("v20-viewmodel-beef");
            context.getInput().holdKey(options -> options.useKey);
            context.waitTicks(16);
            context.takeScreenshot("v20-viewmodel-eat");
            context.getInput().releaseKey(options -> options.useKey);
            world.getServer().runCommand("gamemode creative @a");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            // Freund mit Feuer-Leuchten auf allen Spielern: Freunde-Leuchten bleibt sichtbar
            world.getServer().runCommand("tp @a " + at + " 0 15");
            context.runOnClient(client -> de.whitevisuals.Visuals.testFriend("Dummy"));
            config("\"dummy\",\"friendglow\",\"fireaura\"", "\"friendglow.style\":\"shine\",\"friendglow.color\":\"#4dff88\",\"fireaura.who\":\"players\"");
            context.waitTicks(40);
            context.takeScreenshot("v20-friend-over-fire");
            config("\"dummy\",\"fireaura\"", "\"fireaura.who\":\"players\"");
            context.waitTicks(30);
            context.takeScreenshot("v20-fire-only");
            world.getServer().runCommand("kill @e[type=!player]");
            // Bilder für die Website (groß, Dämmerung, Säulen für Tiefe): Figur mit Flügeln und Aura, Glühwürmchen-Weg, HUD
            context.getInput().resizeWindow(1920, 1080);
            world.getServer().runCommand("time set 13000");
            for (int i = -3; i <= 3; i++) {
                if (i == 0) continue;
                world.getServer().runCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:polished_deepslate",
                    home[0] + i * 3, home[1], home[2] + 7, home[0] + i * 3, home[1] + 2 + Math.abs(i), home[2] + 7));
            }
            world.getServer().runCommand("tp @a " + at + " 180 5");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            config("\"wings\",\"aura\",\"worldparticles\"", "\"wings.design\":\"seraph\",\"aura.style\":\"galaxy\",\"worldparticles.style\":\"fireflies\"");
            context.waitTicks(80);
            context.takeScreenshot("site-visuals");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            world.getServer().runCommand("tp @a " + at + " 0 8");
            config("\"worldparticles\",\"breadcrumbs\"", "\"worldparticles.style\":\"starfield\"");
            context.waitTicks(80);
            context.takeScreenshot("site-smooth");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            config("\"island\",\"keystrokes\",\"potions\",\"compass\",\"armorhud\",\"worldparticles\"", "\"worldparticles.style\":\"fireflies\"");
            world.getServer().runCommand("effect give @a minecraft:speed 600 1");
            world.getServer().runCommand("effect give @a minecraft:night_vision 600 0");
            context.waitTicks(40);
            context.takeScreenshot("site-hud");
            config("\"mainmenu\"", ""); // Einstellungen lädt das HUD neu: vor dem Verlassen der Welt setzen
            context.waitTicks(30);
        }
        // Verbinden mit einem Server, der nicht antwortet: Ladebildschirm mit Abbrechen-Knopf im Glas-Stil
        context.getInput().resizeWindow(854, 480);
        context.waitTicks(10);
        context.runOnClient(client -> net.minecraft.client.gui.screen.multiplayer.ConnectScreen.connect(new net.minecraft.client.gui.screen.TitleScreen(), client,
            net.minecraft.client.network.ServerAddress.parse("10.255.255.1"), new net.minecraft.client.network.ServerInfo("Test", "10.255.255.1", net.minecraft.client.network.ServerInfo.ServerType.OTHER), false, null));
        context.waitTicks(20);
        context.takeScreenshot("v20-connect-cancel");
        // Server- und Weltenliste: Knöpfe im Glas-Stil, Spielen-Symbol der Einträge
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen(new net.minecraft.client.gui.screen.TitleScreen())));
        context.waitTicks(20);
        context.takeScreenshot("v20-server-list");
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.world.SelectWorldScreen(new net.minecraft.client.gui.screen.TitleScreen())));
        context.waitTicks(20);
        context.getInput().setCursorPos(190, 140); // über dem Bild des ersten Eintrags
        context.waitTicks(5);
        context.takeScreenshot("v20-world-list");
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.TitleScreen()));
        context.waitTicks(10);
    }

    /** v0.1.9: Nebel, Mini-Würfel, Block-Rahmen-Stile, Schwerter, Flügel, Einfärbung, Mob-Hüte, Freunde-Leuchten, Orbit-Kristalle, Menü mit Icons und Thema, Gruppe */
    private void v19(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode creative @a", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                "execute at @p run fill ~-16 ~-1 ~-16 ~16 ~-1 ~16 minecraft:smooth_stone", "execute at @p run fill ~-16 ~ ~-16 ~16 ~12 ~16 minecraft:air",
                "tp @a ~ ~ ~ 0 0", "item replace entity @a weapon.mainhand with minecraft:diamond_sword"}) {
                world.getServer().runCommand(command);
                context.waitTicks(2);
            }
            int[] home = new int[3];
            context.runOnClient(client -> {
                home[0] = (int) Math.floor(client.player.getX());
                home[1] = (int) client.player.getY();
                home[2] = (int) Math.floor(client.player.getZ());
            });
            String at = home[0] + ".5 " + home[1] + " " + home[2] + ".5";
            // Nebel-Distanz: nah (Ende 20 %) gegen aus
            world.getServer().runCommand("tp @a " + at + " 0 5");
            config("", "");
            context.waitTicks(30);
            context.takeScreenshot("v19-fog-off");
            config("\"fogdistance\"", "\"fogdistance.start\":\"0\",\"fogdistance.end\":\"20\"");
            context.waitTicks(30);
            context.takeScreenshot("v19-fog-near");
            // Schwerter in der Hand
            for (String design : new String[] {"inferno", "frostbite", "voidblade", "royal", "laser", "jade"}) {
                config("\"swords\"", "\"swords.design\":\"" + design + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v19-sword-" + design);
            }
            config("\"swords\"", "\"swords.design\":\"laser\"");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.inventoryKey);
            context.waitTicks(10);
            context.takeScreenshot("v19-sword-inventory");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            // Block-Rahmen-Stile an einer Treppe
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:oak_stairs", home[0], home[1], home[2] + 2));
            world.getServer().runCommand("tp @a " + at + " 0 35");
            for (String style : new String[] {"energy", "neon", "dashed", "corners", "breathe", "rainbow"}) {
                config("\"blockoutline\"", "\"blockoutline.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v19-outline-" + style);
            }
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:air", home[0], home[1], home[2] + 2));
            // Mini-Würfel und Sternenhimmel
            world.getServer().runCommand("tp @a " + at + " 0 -30");
            for (String style : new String[] {"minicubes", "starfield"}) {
                config("\"worldparticles\"", "\"worldparticles.style\":\"" + style + "\"");
                context.waitTicks(80);
                context.takeScreenshot("v19-world-" + style);
            }
            // Mob-Hüte: benanntes Schwein, Zombie, Kuh
            world.getServer().runCommand("tp @a " + at + " 0 15");
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:pig %d.5 %d %d.5 {NoAI:1b,CustomName:\"Bacon\",Rotation:[180f,0f]}", home[0] - 1, home[1], home[2] + 3));
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:zombie %d.5 %d %d.5 {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[180f,0f]}", home[0] + 1, home[1], home[2] + 4));
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:cow %d.5 %d %d.5 {NoAI:1b,Rotation:[160f,0f]}", home[0] + 3, home[1], home[2] + 3));
            config("\"mobcosmetics\"", "\"mobcosmetics.mobs\":\"all\",\"mobcosmetics.hat\":\"crown\"");
            context.waitTicks(30);
            context.takeScreenshot("v19-mob-crowns");
            config("\"mobcosmetics\"", "\"mobcosmetics.mobs\":\"named\",\"mobcosmetics.hat\":\"wizard\",\"mobcosmetics.tintstrength\":\"80\",\"mobcosmetics.tint\":\"#4dff88\"");
            context.waitTicks(30);
            context.takeScreenshot("v19-mob-named-tint");
            world.getServer().runCommand("kill @e[type=!player]");
            // Übungs-Puppe als Freund: Freunde-Leuchten, Spieler-Leuchten Regenbogen, Orbit-Kristalle
            context.runOnClient(client -> de.whitevisuals.Visuals.testFriend("Dummy"));
            config("\"dummy\",\"friendglow\"", "\"friendglow.style\":\"shine\"");
            context.waitTicks(40);
            context.takeScreenshot("v19-friendglow");
            config("\"dummy\",\"targetfx\"", "\"targetfx.mode\":\"orbitcrystals\",\"targetfx.color\":\"#8fd8ff\",\"targetfx.color2\":\"#ffffff\"");
            context.waitTicks(20);
            context.runOnClient(client -> client.world.getPlayers().forEach(p -> { if (p != client.player) de.whitevisuals.Visuals.testTarget(p); }));
            context.waitTicks(10);
            context.takeScreenshot("v19-orbitcrystals");
            config("\"dummy\",\"playerglow\"", "\"playerglow.scope\":\"players\",\"playerglow.colormode\":\"rainbow\",\"playerglow.style\":\"glow\"");
            context.waitTicks(30);
            context.takeScreenshot("v19-playerglow-rainbow");
            // Flügel neu, eingefärbt; von hinten
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            for (String wing : new String[] {"wing_dragon", "wing_phoenix", "wing_butterfly", "wing_mecha"}) {
                config("\"wings\"", "\"wings.design\":\"" + wing + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v19-" + wing);
            }
            config("\"wings\"", "\"wings.design\":\"seraph\",\"wings.tint\":\"#ff3b50\",\"wings.tintstrength\":\"85\"");
            context.waitTicks(30);
            context.takeScreenshot("v19-wing-tint");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            // Modulmenü mit Icons und eigenem Thema; Gruppen-Menü
            config("\"mainmenu\"", "\"design.glasscolor\":\"#4fe3ff\",\"design.accent\":\"#4dff88\"");
            context.waitTicks(20);
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(25);
            context.takeScreenshot("v19-menu-icons-theme");
            context.runOnClient(client -> client.setScreen(new de.whitevisuals.GroupScreen(null)));
            context.waitTicks(15);
            context.takeScreenshot("v19-group-screen");
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    /** v0.1.8: Breadcrumbs-Stile, Auren, Block-Rahmen, Block-Animationen, Chest View, Gegenstände, Wegpunkt-Schrift, Hold My Items, Name Protect */
    private void v18(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode creative @a", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                "execute at @p run fill ~-16 ~-1 ~-16 ~16 ~-1 ~16 minecraft:smooth_stone", "execute at @p run fill ~-16 ~ ~-16 ~16 ~12 ~16 minecraft:air",
                "tp @a ~ ~ ~ 0 0", "item replace entity @a weapon.mainhand with minecraft:air"}) {
                world.getServer().runCommand(command);
                context.waitTicks(2);
            }
            double[] home = new double[3];
            context.runOnClient(client -> {
                home[0] = client.player.getX();
                home[1] = client.player.getY();
                home[2] = client.player.getZ();
            });
            String at = String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f", home[0], home[1], home[2]);
            // Breadcrumbs: Weg als Bogen ablaufen (Teleport in kleinen Schritten), dann von oben schräg ansehen
            for (String style : new String[] {"line", "ribbon", "dots", "arrows", "dashes", "footsteps", "wave", "sparkle"}) {
                config("\"breadcrumbs\"", "\"breadcrumbs.style\":\"" + style + "\"");
                context.waitTicks(30);
                for (int i = 0; i <= 40; i++) {
                    double a = Math.PI * i / 40;
                    world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", home[0] + Math.cos(a) * 5, home[1], home[2] + 4 + Math.sin(a) * 5));
                    context.waitTicks(1);
                }
                world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 45", home[0], home[1] + 3, home[2] - 2));
                context.waitTicks(8);
                context.takeScreenshot("v18-crumbs-" + style);
                config("", "");
                context.waitTicks(30);
            }
            world.getServer().runCommand("tp @a " + at + " 0 10");
            // Auren von vorn
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            for (String style : new String[] {"orbit", "embers", "runes", "hearts", "galaxy", "bubbles"}) {
                config("\"aura\"", "\"aura.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v18-aura-" + style);
            }
            // Gegenstände in der Hand (leere Hand)
            for (String item : new String[] {"item_lantern", "item_staff", "item_katana", "item_torch", "item_rose", "item_wand"}) {
                config("\"helditem\"", "\"helditem.design\":\"" + item + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v18-held-" + item);
            }
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            // Block-Rahmen an einer Treppe (Form aus zwei Kästen)
            world.getServer().runCommand("tp @a " + at + " 0 35");
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:oak_stairs", (int) Math.floor(home[0]), (int) home[1], (int) Math.floor(home[2]) + 2));
            config("\"blockoutline\"", "");
            context.waitTicks(30);
            context.takeScreenshot("v18-outline-stairs");
            config("", "");
            context.waitTicks(30);
            context.takeScreenshot("v18-outline-vanilla");
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:air", (int) Math.floor(home[0]), (int) home[1], (int) Math.floor(home[2]) + 2));
            // Block-Effekte: Abbau- und Setz-Stile mitten in der Animation
            net.minecraft.util.math.BlockPos block = new net.minecraft.util.math.BlockPos((int) Math.floor(home[0]), (int) home[1], (int) Math.floor(home[2]) + 3);
            world.getServer().runCommand("tp @a " + at + " 0 20");
            for (String style : new String[] {"shatter", "implode", "rings", "dust"}) {
                config("\"blockfx\"", "\"blockfx.breakstyle\":\"" + style + "\"");
                context.waitTicks(30);
                context.runOnClient(client -> de.whitevisuals.Visuals.testBurst(block, true));
                context.waitTicks(5);
                context.takeScreenshot("v18-break-" + style);
            }
            for (String style : new String[] {"fall", "ripple", "flash", "scan"}) {
                config("\"blockfx\"", "\"blockfx.placestyle\":\"" + style + "\"");
                context.waitTicks(30);
                world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:stone", block.getX(), block.getY(), block.getZ()));
                context.runOnClient(client -> de.whitevisuals.Visuals.testBurst(block, false));
                context.waitTicks(5);
                context.takeScreenshot("v18-place-" + style);
                world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:air", block.getX(), block.getY(), block.getZ()));
            }
            // Wegpunkt mit Name und Entfernung
            config("\"waypoints\"", "");
            context.runOnClient(client -> de.whitevisuals.Visuals.testWaypoint(block.add(2, 0, 8)));
            world.getServer().runCommand("tp @a " + at + " 0 0");
            context.waitTicks(20);
            context.takeScreenshot("v18-waypoint-label");
            // Chest View: Truhe vor dir öffnen, alle Looks
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "setblock %d %d %d minecraft:chest", block.getX(), block.getY(), block.getZ()));
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "data merge block %d %d %d {Items:[{Slot:0b,id:\"minecraft:diamond\",count:12},{Slot:5b,id:\"minecraft:ender_pearl\",count:16},{Slot:13b,id:\"minecraft:golden_apple\",count:3}]}", block.getX(), block.getY(), block.getZ()));
            world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %d.5 %d %d.5 0 30", block.getX(), block.getY(), block.getZ() - 2));
            for (String style : new String[] {"frost", "glass", "smoke", "outline"}) {
                config("\"chestview\"", "\"chestview.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.getInput().pressKey(options -> options.useKey);
                context.waitTicks(15);
                context.takeScreenshot("v18-chest-" + style);
                context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
                context.waitTicks(5);
            }
            // Kamerafahrt: mitten in der Fahrt, Seitenansicht, beim Zurückgleiten
            config("\"chestview\"", "");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.useKey);
            context.waitTicks(4);
            context.takeScreenshot("v18-chest-anim-mid");
            context.waitTicks(20);
            context.takeScreenshot("v18-chest-side");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(3);
            context.takeScreenshot("v18-chest-closing");
            context.waitTicks(20);
            context.takeScreenshot("v18-chest-closed");
            config("\"chestview\"", "\"chestview.side\":\"center\"");
            context.waitTicks(30);
            context.getInput().pressKey(options -> options.useKey);
            context.waitTicks(15);
            context.takeScreenshot("v18-chest-center");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            // Name Protect an, „Auch im Chat“ aus: eigener Name bleibt im Chat
            config("\"nameprotect\"", "");
            context.waitTicks(30);
            world.getServer().runCommand("say hello @p, welcome back");
            context.waitTicks(10);
            context.takeScreenshot("v18-chat-name");
            System.out.println("WVCHAT " + context.computeOnClient(client -> client.inGameHud.getChatHud().getMessageHistory().size()));
            // Hold My Items: Paket folgt dem Modul
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            config("\"holdmyitems\"", "");
            context.waitTicks(60);
            context.waitFor(client -> client.getOverlay() == null); // Paket umschalten lädt die Ressourcen neu
            context.waitTicks(40);
            context.takeScreenshot("v18-hmi-on");
            System.out.println("WVHMI loaded=" + net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("holdmyitems") + " packs="
                + context.computeOnClient(client -> client.getResourcePackManager().getEnabledIds().toString()) + " all="
                + context.computeOnClient(client -> client.getResourcePackManager().getIds().stream().filter(id -> id.contains("hold")).toList().toString()));
            config("", "");
            context.waitTicks(60);
            context.waitFor(client -> client.getOverlay() == null); // Paket umschalten lädt die Ressourcen neu
            context.waitTicks(40);
            context.takeScreenshot("v18-hmi-off");
            System.out.println("WVHMI off packs=" + context.computeOnClient(client -> client.getResourcePackManager().getEnabledIds().toString()));
        }
    }

    /** Kurzer Lauf: Hauptmenü, Hand (leer, mit Schwert, mit Hand-Shader und Feuer), Dreizack, Paperdoll, Würfel, Weltenliste */
    /** Neue Funktionen einzeln: Partikel-Farbmodi, Noten und Schriftzeichen, Himmel, Vögel, Off-Hand, Pause-Menü, Auto-Respawn, Fullbright */
    /** v0.1.6: Esc-Menü, Ladebildschirme, skalierbares HUD, Übungs-Puppe, Headsets, Farben, Unsichtbare ohne Umriss */
    private void features(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        // Hauptmenü mit Sprachwahl unten links; Einstellungen im eigenen Stil (auch von hier aus)
        config("\"mainmenu\",\"vanillaplus\"", "");
        context.waitTicks(30);
        context.takeScreenshot("i-title-languages");
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(client.currentScreen, client.options)));
        context.waitTicks(15);
        context.takeScreenshot("i-options-title");
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.option.VideoOptionsScreen(client.currentScreen, client, client.options)));
        context.waitTicks(15);
        context.takeScreenshot("i-options-video");
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.TitleScreen()));
        context.waitTicks(5);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 1000", "weather clear", "gamerule doDaylightCycle false",
                "execute at @p run fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 minecraft:smooth_stone", "execute at @p run fill ~-12 ~ ~-12 ~12 ~12 ~12 minecraft:air",
                "effect give @a minecraft:resistance 900 1 true", "effect give @a minecraft:speed 900 0 true", "tp @a ~ ~ ~ 0 0",
                "item replace entity @a weapon.mainhand with minecraft:diamond_sword"}) {
                world.getServer().runCommand(command);
                context.waitTicks(2);
            }
            // Vanilla Plus (kein Shaderpack im Test): Vergleich aus und an
            world.getServer().runCommand("tp @a ~ ~ ~ 30 2");
            config("\"mainmenu\"", "");
            context.waitTicks(30);
            context.takeScreenshot("i-plus-off");
            config("\"mainmenu\",\"vanillaplus\"", "");
            context.waitTicks(40);
            context.takeScreenshot("i-plus-on");
            System.out.println("WVPLUS " + context.computeOnClient(client -> de.whitevisuals.Visuals.plus()));
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(null, client.options)));
            context.waitTicks(15);
            context.takeScreenshot("i-options-world");
            context.runOnClient(client -> client.setScreen(null));
            world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
            // Esc-Menü im eigenen Stil
            config("\"mainmenu\"", "");
            context.waitTicks(10);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(net.minecraft.client.gui.screen.GameMenuScreen.class);
            context.waitTicks(15);
            context.takeScreenshot("h-pause");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            // Ladebildschirme: Fortschritt und Meldung
            context.runOnClient(client -> {
                var screen = new net.minecraft.client.gui.screen.ProgressScreen(false);
                screen.setTitle(net.minecraft.text.Text.translatable("menu.loadingLevel"));
                screen.progressStagePercentage(62);
                client.setScreen(screen);
            });
            context.waitTicks(30);
            context.takeScreenshot("h-loading-progress");
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.MessageScreen(net.minecraft.text.Text.translatable("menu.savingLevel"))));
            context.waitTicks(20);
            context.takeScreenshot("h-loading-message");
            context.runOnClient(client -> client.setScreen(null));
            context.waitTicks(5);
            // HUD: vergrößert, Paperdoll verschoben, Tastenanzeige ohne Überlappung
            String hud = "\"island\",\"keystrokes\",\"paperdoll\",\"potions\",\"watermark\",\"mainmenu\"";
            config(hud, "\"layout.keystrokes.scale\":\"150\",\"layout.island.scale\":\"125\",\"layout.paperdoll.scale\":\"130\","
                + "\"layout.paperdoll.x\":\"780\",\"layout.paperdoll.y\":\"120\",\"layout.column.scale\":\"80\"");
            context.waitTicks(25);
            context.getInput().holdKeyFor(options -> options.forwardKey, 4);
            context.takeScreenshot("h-hud-scaled");
            config(hud, "\"keystrokes.cps\":\"off\"");
            context.waitTicks(20);
            context.takeScreenshot("h-hud-keys-nocps");
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ChatScreen("", false)));
            context.waitTicks(15);
            context.takeScreenshot("h-hud-editor");
            context.runOnClient(client -> client.setScreen(null));
            // Übungs-Puppe mit Umriss und Feuer-Aura in eigenen Farben; Schläge bis zum Kill-Effekt
            world.getServer().runCommand("tp @a 0.5 ~ 0.5 0 5");
            config("\"dummy\",\"playerglow\",\"fireaura\",\"targethud\",\"damagenumbers\",\"killfx\",\"mainmenu\"",
                "\"dummy.armor\":\"on\",\"playerglow.scope\":\"players\",\"playerglow.color\":\"#4dff88\",\"fireaura.who\":\"players\","
                + "\"fireaura.color\":\"#ff3bd0\",\"fireaura.color2\":\"#ffe14d\",\"killfx.style\":\"ghost\"");
            context.waitTicks(30);
            boolean spawned = context.computeOnClient(client -> client.world.getEntityById(-0x5EED0) != null);
            if (!spawned) throw new AssertionError("Übungs-Puppe fehlt");
            context.takeScreenshot("h-dummy-glow");
            for (int i = 0; i < 3; i++) {
                context.getInput().pressKey(options -> options.attackKey);
                context.waitTicks(14);
            }
            context.takeScreenshot("h-dummy-hit");
            for (int i = 0; i < 3; i++) {
                context.getInput().pressKey(options -> options.attackKey);
                context.waitTicks(14);
            }
            context.waitTicks(4);
            context.takeScreenshot("h-dummy-kill");
            // Unsichtbar = nie ein Umriss, auch nicht als Ziel
            world.getServer().runCommand("execute as @p at @s run summon minecraft:zombie ^2 ^ ^3 {NoAI:1b,Silent:1b,active_effects:[{id:\"minecraft:invisibility\",duration:6000,show_particles:0b}]}");
            config("\"fireaura\",\"playerglow\"", "\"fireaura.who\":\"target\",\"playerglow.scope\":\"target\"");
            context.waitTicks(20);
            context.runOnClient(client -> client.world.getEntities().forEach(e -> {
                if (e instanceof net.minecraft.entity.mob.ZombieEntity z) de.whitevisuals.Visuals.testTarget(z);
            }));
            context.waitTicks(3);
            boolean outlined = context.computeOnClient(client -> {
                for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity z && de.whitevisuals.Visuals.outlineColor(z) != 0) return true;
                return false;
            });
            if (outlined) throw new AssertionError("Unsichtbares Ziel hat einen Umriss");
            world.getServer().runCommand("kill @e[type=!player]");
            // Headsets mit Leuchtringen und Noten; Aura in eigenen Farben
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            for (String design : new String[] {"headset_neon", "headset_gamer", "headset_mono"}) {
                config("\"headwear\"", "\"headwear.design\":\"" + design + "\",\"headwear.color\":\"#ffffff\"");
                context.waitTicks(30);
                context.takeScreenshot("h-" + design);
            }
            config("\"aura\"", "\"aura.color\":\"#4fe3ff\",\"aura.color2\":\"#ffffff\"");
            context.waitTicks(30);
            context.takeScreenshot("h-aura-colours");
            // Hände mit Trägheit, Modulmenü mit feineren Wellen und schärferer Schrift
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            config("\"holdmyitems\",\"menuwaves\"", "");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            context.waitTicks(20);
            world.getServer().runCommand("tp @a ~ ~ ~ 40 5");
            context.waitTicks(2);
            context.takeScreenshot("h-hands-sway");
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitTicks(30);
            context.takeScreenshot("h-menu-waves");
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    private void nocturne(ClientGameTestContext context) {
        configRoot = "\"hands2\":true,\"anim2\":true,\"plus\":true,\"guard\":true,\"fog2\":true,";
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280,720);
        context.runOnClient(c -> {
            c.options.getViewDistance().setValue(11);
            c.options.getSimulationDistance().setValue(5);
            c.options.getFov().setValue(63);
            c.options.getEnableVsync().setValue(false);
        });
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
                .adjustSettings(creator -> creator.setSeed("nightclient")).create()) {
            context.waitTicks(90);
            for(String cmd:new String[]{"gamerule send_command_feedback false","gamerule advance_time false","gamerule advance_weather false","gamerule spawn_mobs false","difficulty peaceful","weather clear","gamemode spectator @a"})
                world.getServer().runCommand(cmd);
            int k=0;
            for (var key : java.util.List.of(net.minecraft.world.biome.BiomeKeys.JAGGED_PEAKS,
                    net.minecraft.world.biome.BiomeKeys.CHERRY_GROVE, net.minecraft.world.biome.BiomeKeys.WARM_OCEAN)) {
                int[] spot = new int[2];
                world.getServer().runOnServer(server -> {
                    var found = server.getOverworld().locateBiome(b -> b.matchesKey(key), server.getOverworld().getSpawnPoint().getPos(), 9600,32,64);
                    if (found != null) { spot[0]=found.getFirst().getX();spot[1]=found.getFirst().getZ(); }
                });
                k++;
                world.getServer().runCommand("tp @a "+spot[0]+" 220 "+spot[1]);
                context.waitTicks(85);
                int[] height = new int[1];
                world.getServer().runOnServer(server -> height[0]=server.getOverworld().getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING,spot[0],spot[1]));
                int y=Math.max(63,height[0])+(k==1?12:5);
                String at = spot[0]+" "+y+" "+spot[1];
                world.getServer().runCommand("tp @a "+at);
                context.waitTicks(95);
                for(String scene: (k==1?new String[]{"ice","polar","phoenix","eclipse"}:k==2?new String[]{"bloom","dusk","wings","petals"}:new String[]{"reef","sunset","galaxy","storm"})) {
                    boolean avatar=scene.equals("phoenix") || scene.equals("wings");
                    String sky=switch(scene){case "polar","phoenix"->"aurora"; case "eclipse"->"eclipse";case "galaxy"->"galaxy";case "storm"->"magnetstorm";case "wings"->"nebula";default->"none";};
                    String season=switch(scene){case "ice"->"winter";case "petals","bloom"->"spring";case "dusk"->"autumn";default->"summer";};
                    String fx=switch(scene){case "polar","ice"->"snow";case "phoenix","eclipse"->"embers";case "bloom","petals"->"petals";case "galaxy","storm"->"minicubes";default->"fireflies";};
                    boolean day=sky.equals("none");
                    int clock=scene.equals("sunset") || scene.equals("dusk") ? 11900 : day?1700:17500;
                    int dir=switch(scene){case "polar","phoenix"->165;case "eclipse","sunset","dusk"->51;case "galaxy"->-20;case "ice","petals"->-92;default->-7;};
                    int pitch=switch(scene){case "polar","eclipse","galaxy","storm"->-25;case "phoenix","wings"->-12;case "reef"->26;case "petals"->-12;case "bloom"->17;default->4;};
                    int span=avatar?30:scene.equals("reef")?72:46;
                    world.getServer().runCommand("time set "+clock);
                    world.getServer().runCommand("tp @a "+at+" "+(dir-span/2)+" "+pitch);
                    if(avatar){
                        world.getServer().runCommand("setblock "+spot[0]+" "+(y-1)+" "+spot[1]+" minecraft:obsidian");
                        world.getServer().runCommand("gamemode creative @a");
                    }
                    context.runOnClient(c->c.options.setPerspective(avatar ? Perspective.THIRD_PERSON_BACK:Perspective.FIRST_PERSON));
                    String modules="\"worldparticles\",\"colorgrade\","+(day?"\"atmosphere\"":"\"sky\",\"bright\",\"fog\"")+(avatar?",\"wings\",\"aura\"":"")+(scene.equals("petals")?",\"butterflies\"":"");
                    String settings="\"sky.preset\":\""+sky+"\",\"sky.time\":\"night\",\"sky.size\":\"135\",\"sky.color\":\"#100f29\",\"sky.stars\":\"135\",\"bright.strength\":\"57\",\"fog.fog\":\"#383361\",\"atmosphere.season\":\""+season+"\",\"atmosphere.lensflare\":\"38\",\"atmosphere.bokeh\":\"28\",\"atmosphere.sunglow\":\"24\",\"atmosphere.horizon\":\"15\",\"atmosphere.rays\":\"28\",\"seasons."+season+"fog\":\"14\",\"seasons."+season+"particles\":\"23\",\"worldparticles.style\":\""+fx+"\",\"worldparticles.amount\":\"175\",\"worldparticles.size\":\"72\",\"worldparticles.color\":\""+(fx.equals("embers")?"#ff9761":k==2?"#ffd1f2":"#b3edff")+"\",\"colorgrade.contrast\":\"105\",\"wings.design\":\""+(k==1?"wing_phoenix":"wing_butterfly")+"\",\"aura.style\":\""+(k==1?"embers":"constellation")+"\",\"butterflies.density\":\"42\"";
                    config(modules,settings);
                    context.waitTicks(40);
                    if(!avatar)context.getInput().holdKey(o->o.forwardKey);
                    for(int i=0;i<76;i++){
                        double f=i/75.0;
                        float az=(float)(dir+span*(f-.5));
                        float el=(float)(pitch+ (avatar?3:8)*Math.cos(Math.PI*f));
                        context.runOnClient(c->{c.player.setYaw(az);c.player.setPitch(el);});
                        context.waitTicks(1);
                        context.takeScreenshot("cut-"+scene+"-"+i);
                        if(i==32&&!avatar)context.getInput().releaseKey(o->o.forwardKey);
                    }
                    if(avatar){
                        world.getServer().runCommand("gamemode spectator @a");
                        world.getServer().runCommand("setblock "+spot[0]+" "+(y-1)+" "+spot[1]+" air");
                    }
                }
            }
        }
    }

    private void quick(ClientGameTestContext context) {
        context.waitTicks(20);
        context.takeScreenshot("q-title");
        context.getInput().resizeWindow(1920, 1080);
        context.waitTicks(20);
        context.takeScreenshot("q-title-hd");
        context.getInput().resizeWindow(854, 480);
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 1000", "weather clear",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone", "execute at @p run fill ~-8 ~ ~-8 ~8 ~6 ~8 minecraft:air",
                "effect give @a minecraft:resistance 900 4 true", "tp @a ~ ~ ~ 0 20", "item replace entity @a weapon.mainhand with minecraft:air"}) {
                world.getServer().runCommand(command);
            }
            if (Boolean.getBoolean("wv.film")) {
                context.getInput().resizeWindow(1280,720);
                for (String command : new String[]{"difficulty peaceful", "gamerule advance_time false",
                        "fill -10 -61 -8 42 -61 8 minecraft:grass_block",
                        "fill -10 -61 -2 42 -61 2 minecraft:spruce_planks",
                        "fill -10 -61 -3 42 -61 -3 minecraft:polished_andesite",
                        "fill -10 -61 3 42 -61 3 minecraft:polished_andesite"}) world.getServer().runCommand(command);
                for (int x=-6;x<=40;x+=5) for (int sign : new int[]{-1,1}) {
                    int z = sign * 3;
                    world.getServer().runCommand("setblock "+x+" -60 "+z+" spruce_fence");
                    world.getServer().runCommand("setblock "+x+" -59 "+z+" lantern");
                    for(int i=0;i<3;i++) {
                        int offset = sign * (6 + i*5 + Math.floorMod(x,3));
                        String tree = i==0 && sign==1 ? "cherry" : "spruce";
                        world.getServer().runCommand("place feature minecraft:"+tree+" "+(x+i*2)+" -60 "+offset);
                    }
                }
                world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_sword");
                world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
                if (Boolean.getBoolean("wv.cinema")) {
                    world.getServer().runCommand("gamemode creative @a");
                    world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
                    world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:air");
                    for(String scene : new String[]{"seraph","phoenix","cosmos","dawn","petals"}) {
                        boolean wings = scene.equals("seraph") || scene.equals("phoenix");
                        boolean cosmos = scene.equals("cosmos");
                        context.runOnClient(client -> {
                            client.options.hudHidden = false;
                            client.options.setPerspective(wings ? Perspective.THIRD_PERSON_BACK : Perspective.FIRST_PERSON);
                        });
                        world.getServer().runCommand("time set "+(wings || cosmos ? 16000 : 1000));
                        world.getServer().runCommand(wings || cosmos ? "tp @a 67.5 -60 0.5 26 -20" : "tp @a 0.5 -60 0.5 -90 -10");
                        if (wings) config("\"bright\",\"wings\",\"aura\",\"worldparticles\",\"sky\"",
                            "\"wings.design\":\""+(scene.equals("seraph") ? "seraph" : "wing_phoenix")+"\",\"aura.style\":\"galaxy\",\"worldparticles.style\":\"fireflies\",\"sky.preset\":\"saturn\",\"sky.time\":\"night\",\"sky.custom\":\"on\",\"sky.primary\":\"#8fc4ff\"");
                        else if (cosmos) config("\"bright\",\"sky\",\"worldparticles\"", "\"sky.preset\":\"saturn\",\"sky.time\":\"night\",\"sky.custom\":\"on\",\"sky.primary\":\"#8fc4ff\",\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"170\"");
                        else config("\"atmosphere\",\"butterflies\"", "\"atmosphere.season\":\""+(scene.equals("petals") ? "spring" : "summer")+"\",\"butterflies.density\":\"64\",\"butterflies.size\":\"145\"");
                        context.waitTicks(45);
                        for (int i=0;i<84;i++) {
                            double f=i/83.0;
                            float yaw = (float)(wings ? 16+28*f : cosmos ? 0+55*f : scene.equals("petals") ? -79+39*f : -106+28*f);
                            float pitch = (float)(wings ? -10-11*f : cosmos ? -40+18*f : scene.equals("petals") ? -5-36*f : -24+24*f);
                            context.runOnClient(client -> { client.player.setYaw(yaw);client.player.setPitch(pitch); });
                            context.waitTicks(1);
                            context.takeScreenshot("film-"+scene+"-"+i);
                        }
                    }
                    return;
                }
                for(String scene : new String[]{"summer","spring","autumn","winter","halloween","saturn","aurora"}) {
                    boolean space = scene.equals("saturn") || scene.equals("aurora");
                    boolean dark = space || scene.equals("winter");
                    world.getServer().runCommand("time set "+(dark ? 13800 : 1000));
                    world.getServer().runCommand("tp @a 0.5 -60 0.5 -90 -10");
                    if(space) config("\"sky\",\"fireaura\"", "\"sky.preset\":\""+scene+"\",\"sky.time\":\"night\",\"sky.custom\":\"on\",\"sky.primary\":\"#8fc4ff\",\"fireaura.style\":\"opalflow\"");
                    else config("\"atmosphere\",\"fireaura\"", "\"atmosphere.season\":\""+scene+"\",\"fireaura.style\":\"opalflow\",\"fireaura.sway\":\"90\"");
                    context.waitTicks(34);
                    if(!space) context.getInput().holdKey(options -> options.forwardKey);
                    for(int i=0;i<88;i++){
                        double f=i/87.0;
                        float yaw=(float)(space ? 3+54*f : -90+(scene.equals("autumn")?32:17)*Math.sin(f*6.28));
                        float pitch=(float)(space ? -11-25*Math.sin(f*2.7) : -22+28*Math.sin(f*3.14));
                        context.runOnClient(client -> {client.player.setYaw(yaw);client.player.setPitch(pitch);});
                        context.waitTicks(1);
                        context.takeScreenshot("film-"+scene+"-"+i);
                    }
                    if(!space) context.getInput().releaseKey(options -> options.forwardKey);
                }
                return;
            }
            if (Boolean.getBoolean("wv.ftShots")) {
                de.whitevisuals.FtHelper.testServer = true;
                config("\"fthelper\"","");
                context.waitTicks(24);
                context.runOnClient(c -> {
                    var chat = c.inGameHud.getChatHud();
                    for (String line : new String[]{"Вы подключились к анархии 201",
                        "Анархия #201: Вулкан появился! 18 70 -90 До конца 05:12",
                        "Анархия #1001: Скоро событие через 3 минуты",
                        "Анархия #312: Мистический сундук через 1 минуту"})
                        chat.addMessage(net.minecraft.text.Text.literal(line));
                    if (!de.whitevisuals.FtHelper.testHas("Вулкан","201") || !de.whitevisuals.FtHelper.testHas("Скоро","1001"))
                        throw new AssertionError("FT chat bridge");
                });
                context.waitTicks(10);
                context.takeScreenshot("ft-hud");
                var screen = context.computeOnClient(c -> new de.whitevisuals.EventsScreen(null));
                context.runOnClient(c -> c.setScreen(screen));
                context.waitTicks(12);
                context.takeScreenshot("ft-list");
                context.runOnClient(c -> screen.testFilters());
                context.waitTicks(5);
                context.takeScreenshot("ft-filters");
                context.getInput().resizeWindow(1920, 1080);
                config("\"fthelper\",\"island\",\"hotkeys\",\"keystrokes\",\"coordspill\"", "\"island.isname\":\"true\"");
                context.runOnClient(c -> {
                    for (String line : new String[]{"Анархия #201: Маяк-убийца появился! 340 71 120 До конца 01:45",
                        "Анархия #101: Мистический сундук через 40 секунд", "Анархия #305: Аирдроп через 7 минут"})
                        c.inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal(line));
                    c.setScreen(null);
                });
                context.waitTicks(25);
                context.takeScreenshot("ft-hd-hud");
                for (String cards : new String[]{"mlcolumns", "mlcards"}) {
                    config("\"fthelper\",\"island\"", "\"design.menulayout\":\"" + cards + "\"");
                    context.runOnClient(c -> MenuScreen.testShow(""));
                    context.waitTicks(15);
                    context.takeScreenshot("ft-hd-menu-" + cards);
                    context.runOnClient(c -> MenuScreen.testShow("events"));
                    context.waitTicks(15);
                    context.takeScreenshot("ft-hd-events-" + cards);
                    if (cards.equals("mlcards")) continue;
                    int step = 0;
                    for (int[] at : new int[][]{{625, 285}, {1314, 285}, {700, 540}, {600, 236}, {900, 333}}) { // Reiter „läuft“, Filter, einen Wert, zurück, Zeile
                        context.getInput().setCursorPos(at[0], at[1]);
                        context.waitTicks(3);
                        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                        context.waitTicks(6);
                        context.takeScreenshot("ft-click-" + step++);
                    }
                }
                return;
            }
            if (Boolean.getBoolean("wv.tagShots")) {
                config("\"nametags\",\"island\",\"hotkeys\"", "\"island.isname\":\"true\"");
                world.getServer().runCommand("tp @a 0 -60 0 0 0");
                context.waitTicks(10);
                context.runOnClient(c -> {
                    var p = new net.minecraft.client.network.OtherClientPlayerEntity(c.world,
                            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Aetheris"));
                    p.setId(1000001);
                    p.refreshPositionAndAngles(0, -60, 5, 180, 0);
                    c.world.addEntity(p);
                });
                context.waitTicks(22);
                context.takeScreenshot("tag-center");
                for (int yaw : new int[]{24, -24, 180}) {
                    world.getServer().runCommand("tp @a 0 -60 0 " + yaw + " 0");
                    context.waitTicks(10);
                    context.takeScreenshot("tag-yaw-" + yaw);
                }
                return;
            }
            if (Boolean.getBoolean("wv.seasonShots")) {
                context.getInput().resizeWindow(1280, 720);
                // kleine Landschaft: Stufen, Weg, Wasser, Bäume, Platten
                for (String command : new String[] {"gamemode creative @a", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "fill -30 -61 -30 40 -61 30 minecraft:grass_block",
                    "fill 8 -60 -12 22 -60 -5 minecraft:grass_block", "fill 11 -59 -12 20 -59 -7 minecraft:grass_block", "fill -10 -61 3 30 -61 4 minecraft:dirt_path",
                    "fill 6 -61 7 12 -61 11 minecraft:water", "fill 4 -60 -3 6 -60 -3 minecraft:stone_slab", "fill 12 -60 0 12 -58 2 minecraft:stone_bricks", "setblock 3 -60 2 minecraft:short_grass", "setblock 4 -60 1 minecraft:poppy",
                    "setblock 7 -60 1 minecraft:lantern", "place feature minecraft:cherry 16 -58 -9", "place feature minecraft:spruce 14 -60 7", "place feature minecraft:oak 9 -60 6", "place feature minecraft:spruce 22 -60 -1",
                    "tp @a 0 -60 0 -90 8"}) world.getServer().runCommand(command);
                context.waitTicks(40);
                config("\"auctionhelper\"", "");
                context.waitTicks(20);
                for (int page = 1; page <= 2; page++) { // Auktion: zwei Seiten derselben Suche, auf der zweiten liegt das billigste je Stück
                    int number = page;
                    context.runOnClient(client -> {
                        var handler = net.minecraft.screen.GenericContainerScreenHandler.createGeneric9x6(77, client.player.getInventory());
                        for (int i = 0; i < 40; i++) {
                            var stack = new net.minecraft.item.ItemStack(net.minecraft.item.Items.NETHERITE_INGOT, i % 3 == 0 ? 1 : 1 + i * 7 % 64);
                            long price = (number == 2 ? 90_000L : 100_000L) * stack.getCount() + (i * 7919L) % 50_000;
                            stack.set(net.minecraft.component.DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(java.util.List.of(net.minecraft.text.Text.literal("Цена за 1 шт: $5"), net.minecraft.text.Text.literal("Продавец: Spieler" + i), net.minecraft.text.Text.literal(String.format(java.util.Locale.ROOT, "$ Ценa: $%,d", price)), net.minecraft.text.Text.literal("Истекает: 1" + i + " мин"))));
                            handler.getSlot(i).setStackNoCallbacks(stack);
                        }
                        client.setScreen(new net.minecraft.client.gui.screen.ingame.GenericContainerScreen(handler, client.player.getInventory(), net.minecraft.text.Text.literal("Поиск: слиток [" + number + "/2]")));
                    });
                    context.waitTicks(12);
                    context.takeScreenshot("season-auction" + page);
                }
                context.runOnClient(client -> client.setScreen(null));
                for (String preset : new String[]{"winter", "spring", "summer", "autumn", "halloween"}) {
                    world.getServer().runCommand("tp @a 0 -60 0 -90 8");
                    config("\"atmosphere\"", "\"atmosphere.season\":\"" + preset + "\"");
                    context.waitTicks(45);
                    context.takeScreenshot("season-" + preset);
                    world.getServer().runCommand("tp @a 0 -60 0 -90 35");
                    context.getInput().holdKeyFor(options -> options.forwardKey, 14);
                    world.getServer().runCommand("execute at @p run tp @p ~ ~ ~ 90 35");
                    context.waitTicks(6);
                    context.takeScreenshot("season-" + preset + "-steps");
                    context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
                    context.waitTicks(4);
                    context.takeScreenshot("season-" + preset + "-third");
                    context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
                    world.getServer().runCommand("time set 14000");
                    world.getServer().runCommand("tp @a 0 -60 0 -90 8");
                    context.waitTicks(45);
                    context.takeScreenshot("season-" + preset + "-night");
                    world.getServer().runCommand("time set 1000");
                }
                context.runOnClient(client -> client.options.getMaxFps().setValue(260));
                config("\"atmosphere\"", "\"atmosphere.season\":\"winter\",\"seasons.quality\":\"high\"");
                context.waitTicks(60);
                int[] frames = new int[1];
                context.runOnClient(client -> frames[0] = client.getCurrentFps());
                config("\"atmosphere\"", "\"atmosphere.season\":\"winter\",\"seasons.quality\":\"high\",\"seasons.winterground\":\"0\"");
                context.waitTicks(60);
                context.runOnClient(client -> System.out.println("SEASON FPS winter/high " + frames[0] + " ohne Schnee am Boden " + client.getCurrentFps()));
                config("\"atmosphere\"", "\"atmosphere.season\":\"winter\"");
                context.waitTicks(45);
                world.getServer().runCommand("execute at @p run fill ~4 ~-1 ~-6 ~4 ~9 ~6 minecraft:stone");
                context.waitTicks(22);
                context.takeScreenshot("season-occluded");
                return;
            }
            ghostsAndGlass(context, world);
            rigShots(context, world);
            config("\"holdmyitems\"", "");
            context.waitTicks(40);
            context.takeScreenshot("q-hand-empty");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            context.waitTicks(20);
            context.takeScreenshot("q-hand-sword");
            config("\"holdmyitems\",\"outline\",\"fireaura\"", "\"outline.mode\":\"glass\",\"fireaura.hand\":\"on\"");
            context.waitTicks(30);
            context.takeScreenshot("q-hand-shader-fire");
            config("\"mainmenu\",\"helditem\",\"paperdoll\",\"aura\",\"worldparticles\",\"playerglow\"", "\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"60\"");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            context.waitTicks(120);
            context.takeScreenshot("q-trident-paperdoll-cubes");
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            features(context, world);
            styles(context, world);
        }
        context.waitForScreen(TitleScreen.class);
        // Configs mit Datei-Knöpfen, Freunde-Menü ohne Server
        config("\"hitboxes\",\"online\"", "");
        context.waitTicks(30);
        context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(new TitleScreen())));
        context.waitTicks(15);
        context.takeScreenshot("q-menu-guard");
        context.runOnClient(client -> ((MenuScreen) client.currentScreen).testEdit("hitboxes"));
        context.waitTicks(10);
        context.takeScreenshot("q-menu-hitboxes");
        context.runOnClient(client -> ((MenuScreen) client.currentScreen).showConfigs());
        context.waitTicks(10);
        context.takeScreenshot("q-menu-configs");
        context.runOnClient(client -> client.setScreen(new TitleScreen()));
        context.waitForScreen(TitleScreen.class);
        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.world.SelectWorldScreen(client.currentScreen)));
        context.waitTicks(30);
        context.takeScreenshot("q-worlds");
        context.getInput().resizeWindow(1920, 1080);
        context.waitTicks(20);
        context.takeScreenshot("q-worlds-hd");
        context.getInput().resizeWindow(854, 480);
        context.runOnClient(client -> client.setScreen(new TitleScreen()));
        context.waitTicks(10);
    }

    /** Module, die in das Weltbild eingreifen: je ein Bild ohne und mit dem Modul bei stehender Kamera */
    private void compat(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamerule advance_time false", "gamerule advance_weather false", "weather clear",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone", "execute at @p run fill ~-8 ~ ~-8 ~8 ~6 ~8 minecraft:air",
                "execute at @p run fill ~-6 ~ ~6 ~6 ~3 ~6 minecraft:bricks", "tp @a ~ ~ ~ 0 -5", "item replace entity @a weapon.mainhand with minecraft:diamond_sword"}) {
                world.getServer().runCommand(command);
            }
            // Modul, Werte, Tageszeit
            String[][] cases = {
                {"bright", "", "18000"}, {"fogdistance", "fogdistance.start=0,fogdistance.end=10", "6000"}, {"sky", "sky.time=server", "6000"}, {"fog", "fog.fogdistance=25", "6000"},
                {"timechanger", "timechanger.time=midnight", "6000"}, {"weather", "weather.mode=rain", "6000"}, {"atmosphere", "atmosphere.season=winter", "6000"},
                {"aspect", "aspect.ratio=r11", "6000"}, {"shader", "shader.mode=mono,shader.strength=100", "6000"}, {"zoom", "", "6000"},
                {"outline", "outline.mode=outline", "6000"}, {"fireaura", "", "6000"}, {"holdmyitems", "", "6000"}, {"miniitems", "", "6000"},
                {"viewmodel", "viewmodel.x=-60", "6000"}, {"lowfire", "", "6000"}, {"worldparticles", "worldparticles.amount=400", "18000"},
                {"blockoverlay", "blockoverlay.opacity=70", "6000"}, {"hitcolor", "", "6000"}};
            for (String[] one : cases) {
                if (one[0].equals("zoom") || one[0].equals("hitcolor") || one[0].equals("lowfire")) continue; // brauchen Taste, Treffer oder Feuer
                world.getServer().runCommand("time set " + one[2]);
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(), java.util.Map.of()));
                context.waitTicks(40);
                context.takeScreenshot("c-" + one[0] + "-off");
                java.util.Map<String, String> values = new java.util.HashMap<>();
                for (String pair : one[1].split(",")) if (pair.contains("=")) values.put(pair.split("=")[0], pair.split("=")[1]);
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(one[0]), values));
                context.waitTicks(one[0].equals("weather") || one[0].equals("atmosphere") ? 120 : 40);
                context.takeScreenshot("c-" + one[0] + "-on");
            }
        }
    }

    /**
     * Verträglichkeit: jedes Modul und jede Auswahl einzeln in einer belebten Szene, danach alle zusammen,
     * in erster und dritter Person und mit den Spielfenstern. Abgefangene Fehler lassen den Test scheitern.
     */
    private void sweep(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 6000",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone", "execute at @p run fill ~-8 ~ ~-8 ~8 ~6 ~8 minecraft:air",
                "tp @a ~ ~ ~ 0 8", "effect give @a minecraft:resistance 2000 4 true", "effect give @a minecraft:speed 2000 0",
                "effect give @a minecraft:poison 2000 0", "item replace entity @a weapon.mainhand with minecraft:ender_pearl 16",
                "item replace entity @a weapon.offhand with minecraft:totem_of_undying", "item replace entity @a armor.head with minecraft:iron_helmet[damage=150]",
                "item replace entity @a armor.chest with minecraft:diamond_chestplate", "give @a minecraft:cooked_beef 8", "give @a minecraft:diamond_sword",
                "execute as @p at @s run summon minecraft:villager ^ ^ ^3.2 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}",
                "execute as @p at @s run summon minecraft:husk ^3 ^ ^4 {NoAI:1b,Silent:1b}",
                "execute as @p at @s run summon minecraft:end_crystal ^-3 ^ ^4 {ShowBottom:0b}",
                "execute as @p at @s run summon minecraft:tnt ^-2 ^ ^6 {fuse:20000}",
                "execute as @p at @s run summon minecraft:item ^1 ^ ^2 {Item:{id:\"minecraft:diamond\",count:3},PickupDelay:32767}",
                "scoreboard objectives add wv dummy \"Board\"", "scoreboard objectives setdisplay sidebar wv", "scoreboard players set Line wv 3",
                "bossbar add wv:bar \"Boss\"", "bossbar set wv:bar players @a", "say hello"}) {
                world.getServer().runCommand(command);
            }
            context.waitTicks(40);
            java.util.List<String[]> cases = de.whitevisuals.Visuals.testCases();
            System.out.println("WVSWEEP cases=" + cases.size());
            String last = "";
            for (String[] one : cases) {
                String module = one[0];
                if (module.equals("discord")) continue; // würde den echten Discord-Status des Rechners ändern
                java.util.Map<String, String> values = one[1].isEmpty() ? java.util.Map.of() : java.util.Map.of(one[1], one[2]);
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(module), values));
                if (!module.equals(last)) System.out.println("WVSWEEP " + module);
                context.waitTicks(3);
                context.runOnClient(client -> poke(client));
                context.waitTicks(5);
                if (!module.equals(last)) context.takeScreenshot("m-" + module);
                last = module;
                context.runOnClient(client -> {
                    if (de.whitevisuals.Visuals.errors > 0) throw new AssertionError("Fehler bei " + String.join(" ", one));
                });
            }
            // Alle Module zusammen, in beiden Ansichten und mit Fenstern
            java.util.List<String> all = cases.stream().map(c -> c[0]).distinct().filter(m -> !m.equals("discord")).toList();
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(all, java.util.Map.of()));
            for (Perspective view : new Perspective[] {Perspective.FIRST_PERSON, Perspective.THIRD_PERSON_BACK, Perspective.THIRD_PERSON_FRONT}) {
                context.runOnClient(client -> client.options.setPerspective(view));
                context.waitTicks(30);
                context.runOnClient(client -> poke(client));
                context.waitTicks(8);
                context.takeScreenshot("all-" + view.name().toLowerCase(java.util.Locale.ROOT));
            }
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            world.getServer().runCommand("weather rain");
            context.getInput().holdKey(options -> options.forwardKey);
            context.waitTicks(20);
            context.getInput().releaseKey(options -> options.forwardKey);
            context.getInput().pressKey(options -> options.inventoryKey);
            context.waitTicks(10);
            context.takeScreenshot("all-inventory");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            world.getServer().runCommand("gamemode creative @a");
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.inventoryKey);
            context.waitTicks(10);
            context.takeScreenshot("all-creative");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(10);
            context.takeScreenshot("all-pause");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitTicks(10);
            context.takeScreenshot("all-menu");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(5);
            context.runOnClient(client -> {
                if (de.whitevisuals.Visuals.errors > 0) throw new AssertionError("abgefangene Fehler: " + de.whitevisuals.Visuals.errors);
                System.out.println("WVSWEEP done errors=0 fps=" + client.getCurrentFps() + " online=" + de.whitevisuals.Visuals.testState());
            });
        }
    }

    /** Ereignisse auslösen, auf die Effekte warten: Treffer, Krit, Tod, Sprung, Totem, Blockabbau, Schwung */
    private static void poke(net.minecraft.client.MinecraftClient client) {
        client.world.getEntities().forEach(entity -> {
            if (entity instanceof net.minecraft.entity.mob.HuskEntity husk) {
                de.whitevisuals.Visuals.testTarget(husk);
                de.whitevisuals.Visuals.testCrit(husk);
                de.whitevisuals.Visuals.testKill(husk);
            }
        });
        de.whitevisuals.Visuals.testJump(client.player.getEntityPos().add(0, 0, 2));
        de.whitevisuals.Visuals.totemPop(client.player);
        de.whitevisuals.Visuals.blockBroken(client.player.getBlockPos().add(1, -1, 2));
        client.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        client.player.jump();
    }

    /** Neue Module: HUD-Erweiterungen, Lebensbalken, Heilung, Block-Effekt, Haustier, Ohren, Nebel, Zeit, Wurf-Info, Totem-Leuchten */
    private void features(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("kill @e[type=!player]");
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("tp @a ~ ~ ~ 0 10");
        world.getServer().runCommand("execute as @p at @s run summon minecraft:villager ^ ^ ^3 {NoAI:1b,Silent:1b,Rotation:[180f,0f],Health:8f,HandItems:[{id:\"minecraft:totem_of_undying\",count:1},{}]}");
        world.getServer().runCommand("effect give @a minecraft:speed 300 1 true");
        world.getServer().runCommand("effect give @a minecraft:weakness 300 0 true");
        world.getServer().runCommand("effect give @a minecraft:regeneration 300 0 true");
        world.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet[damage=150]");
        world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:ender_pearl[max_stack_size=16]");
        config("\"targethud\",\"potions\",\"armorwarn\",\"keystrokes\",\"healthbar\",\"damagenumbers\",\"trajectories\",\"timechanger\",\"fogdistance\",\"blockfx\",\"totempop\"",
            "\"timechanger.time\":\"sunset\",\"fogdistance.start\":\"10\",\"fogdistance.end\":\"40\"");
        context.waitTicks(30);
        context.runOnClient(client -> client.world.getEntities().forEach(e -> {
            if (e instanceof net.minecraft.entity.passive.VillagerEntity h) de.whitevisuals.Visuals.testTarget(h);
        }));
        world.getServer().runCommand("effect give @e[type=villager] minecraft:instant_health 1 0 true");
        context.waitTicks(4);
        context.runOnClient(client -> de.whitevisuals.Visuals.blockBroken(client.player.getBlockPos().add(1, -1, 2)));
        context.waitTicks(4);
        context.takeScreenshot("f-hud-world");
        context.runOnClient(client -> de.whitevisuals.Visuals.popFlash = System.currentTimeMillis());
        context.waitTicks(3);
        context.takeScreenshot("f-totemflash");
        world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
        world.getServer().runCommand("kill @e[type=!player]");
        config("\"pet\",\"headwear\",\"trails\"", "\"headwear.design\":\"foxears\",\"pet.type\":\"fox\"");
        context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
        context.waitTicks(30);
        context.takeScreenshot("f-pet-fox-ears");
        config("\"pet\",\"headwear\"", "\"headwear.design\":\"catears\",\"pet.type\":\"bee\",\"pet.spot\":\"float\"");
        context.waitTicks(30);
        context.takeScreenshot("f-pet-bee-cat");
        config("\"pet\",\"headwear\"", "\"headwear.design\":\"bandana\",\"pet.type\":\"spirit\"");
        world.getServer().runCommand("item replace entity @a armor.head with minecraft:air");
        context.waitTicks(30);
        context.takeScreenshot("f-pet-spirit-bandana");
        context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
        world.getServer().runCommand("effect clear @a");
    }

    /** Neue Stile: Kill, Ziel, Sprung, Krit, Welt-Partikel, Treffer-Partikel; Creative-Inventar mit eigenem Design */
    private void styles(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("kill @e[type=!player]");
        world.getServer().runCommand("tp @a ~ ~ ~ 0 15");
        world.getServer().runCommand("execute as @p at @s run summon minecraft:husk ^ ^ ^3.2 {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[180f,0f]}");
        context.waitTicks(10);
        java.util.function.Consumer<java.util.function.Consumer<net.minecraft.entity.LivingEntity>> husk = action -> context.runOnClient(client ->
            client.world.getEntities().forEach(e -> { if (e instanceof net.minecraft.entity.mob.HuskEntity h) action.accept(h); }));
        for (String style : new String[] {"vortex", "lightning", "nova", "soul", "risingrings", "dissolve"}) {
            config("\"killfx\"", "\"killfx.style\":\"" + style + "\"");
            context.waitTicks(25);
            husk.accept(de.whitevisuals.Visuals::testKill);
            context.waitTicks(style.equals("lightning") ? 4 : 12);
            context.takeScreenshot("s-kill-" + style);
        }
        for (String style : new String[] {"halo", "spiral", "brackets"}) {
            config("\"targetfx\"", "\"targetfx.mode\":\"" + style + "\"");
            context.waitTicks(25);
            husk.accept(de.whitevisuals.Visuals::testTarget);
            context.waitTicks(10);
            context.takeScreenshot("s-target-" + style);
        }
        for (String style : new String[] {"cross", "bolt", "shards", "flare", "spiral", "comic"}) {
            config("\"critfx\"", "\"critfx.style\":\"" + style + "\"");
            context.waitTicks(25);
            husk.accept(de.whitevisuals.Visuals::testCrit);
            context.waitTicks(4);
            context.takeScreenshot("s-crit-" + style);
        }
        world.getServer().runCommand("tp @a ~ ~ ~ 0 60");
        for (String style : new String[] {"wavy", "fountain", "flower", "grid"}) {
            config("\"jump\"", "\"jump.style\":\"" + style + "\"");
            context.waitTicks(25);
            context.runOnClient(client -> de.whitevisuals.Visuals.testJump(client.player.getEntityPos().add(0, 0, 2)));
            context.waitTicks(8);
            context.takeScreenshot("s-jump-" + style);
        }
        world.getServer().runCommand("tp @a ~ ~ ~ 0 0");
        for (String style : new String[] {"snow", "fireflies", "embers", "bubbles", "leaves", "petals", "sparkles", "dust"}) {
            config("\"worldparticles\"", "\"worldparticles.style\":\"" + style + "\",\"worldparticles.amount\":\"300\"");
            context.waitTicks(80);
            context.takeScreenshot("s-world-" + style);
        }
        world.getServer().runCommand("gamemode creative @a");
    }

    /** Leistung: echte Konfiguration, ein paar Wesen, 40 s laufen lassen und Bilder pro Sekunde ausgeben */
    private void perf(ClientGameTestContext context, Path config) {
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        context.runOnClient(client -> client.options.getMaxFps().setValue(260));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 1000", "effect give @a minecraft:resistance 900 4 true",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone", "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                "execute at @p run summon minecraft:villager ~3 ~ ~3 {NoAI:1b}", "execute at @p run summon minecraft:husk ~-3 ~ ~3 {NoAI:1b}",
                "execute at @p run summon minecraft:end_crystal ~4 ~ ~-2", "tp @a ~ ~ ~ 30 5"}) {
                world.getServer().runCommand(command);
            }
            try {
                Path target = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("config.json");
                Files.createDirectories(target.getParent());
                Files.copy(config, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.setLastModifiedTime(target, FileTime.fromMillis(System.currentTimeMillis() + 5000));
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
            for (int second = 0; second < 40; second++) {
                context.waitTicks(20);
                if (second % 5 == 4) context.runOnClient(client -> System.out.println("WVPERF fps=" + client.getCurrentFps()));
            }
            context.takeScreenshot("perf");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 -30"); // Blick zum Saturn am Himmel
            context.waitTicks(20);
            context.takeScreenshot("perf-saturn");
        }
    }

    /**
     * Kampf-Messung mit einer echten Konfiguration in 1920×1080: Bilder je Sekunde mit allem und ohne einzelne
     * Bildschirm-Effekte, danach Vergleichsbilder bei stehender Zeit:  -Pbench=<config.json>
     */
    private void bench(ClientGameTestContext context, Path source) {
        String full;
        try {
            full = Files.readString(source);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        // Ohne zweiten Spieler: Leuchtrand auf das angegriffene Wesen statt auf Spieler
        full = full.replaceAll("\"playerglow.scope\"\\s*:\\s*\"players\"", "\"playerglow.scope\":\"target\"");
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getEnableVsync().setValue(false);
            client.options.getMaxFps().setValue(260);
        });
        // -Pbenchterrain: normale Landschaft mit 16 Chunks statt der flachen Testwelt
        boolean terrain = Boolean.getBoolean("wv.benchterrain");
        var builder = context.worldBuilder();
        if (terrain) builder.setUseConsistentSettings(false).adjustSettings(creator -> {
            creator.setSeed("aetheris");
            creator.setCheatsEnabled(true);
        });
        try (TestSingleplayerContext world = builder.create()) {
            if (terrain) context.runOnClient(client -> client.options.getViewDistance().setValue(16));
            if (terrain) context.waitTicks(1200); // 16 Chunks brauchen länger, als waitForChunksRender wartet
            else world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 1000", "weather clear", "effect give @a minecraft:resistance 900 4 true",
                "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone", "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                "tp @a ~ ~ ~ 0 12", "execute at @p run summon minecraft:husk ~ ~ ~2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],Health:900f,attributes:[{id:\"minecraft:max_health\",base:900}]}",
                "execute at @p run summon minecraft:villager ~3 ~ ~5 {NoAI:1b,Silent:1b}", "execute at @p run summon minecraft:zombie ~-3 ~ ~5 {NoAI:1b,Silent:1b}",
                "execute at @p run summon minecraft:end_crystal ~5 ~ ~7"}) {
                world.getServer().runCommand(command);
            }
            String[][] variants = {{"alles", ""}, {"ohne-shader", "shader"}, {"ohne-hand", "outline"}, {"ohne-feuer", "fireaura"},
                {"ohne-rand", "playerglow"}, {"mod-aus", "*"}, {"alles-2", ""}};
            // eigene Gruppen: -Pbenchoff="welt:sky+seasons;hud:island+hotbar" (Name, dann die Module, die wegfallen)
            String groups = System.getProperty("wv.benchoff");
            if (groups != null) variants = java.util.Arrays.stream(("alles:;" + groups + ";mod-aus:*").split(";")).map(group -> group.split(":", 2)).toArray(String[][]::new);
            if (!Boolean.getBoolean("wv.compare")) for (String[] variant : variants) {
                String text = full;
                if (variant[1].equals("*")) text = "{\"modules\":[]}";
                else for (String module : variant[1].split("\\+")) if (module.contains("=")) { // schluessel=wert statt Modul: Einstellung ändern
                    String[] pair = module.split("=", 2);
                    text = text.replaceAll("\"" + java.util.regex.Pattern.quote(pair[0]) + "\"\\s*:\\s*\"[^\"]*\"\\s*,?", "").replaceFirst("\"settings\"\\s*:\\s*\\{", "\"settings\":{\"" + pair[0] + "\":\"" + pair[1] + "\",");
                } else if (!module.isEmpty()) text = text.replaceAll("\"" + module + "\"\\s*,?", "");
                text = text.replaceAll(",\\s*]", "]");
                write(text);
                fight(context, 6);
                int[] sum = {0};
                for (int second = 0; second < 12; second++) {
                    fight(context, 1);
                    context.runOnClient(client -> sum[0] += client.getCurrentFps());
                }
                System.out.println("WVBENCH " + variant[0] + " fps=" + Math.round(sum[0] / 12f * 10) / 10f);
                if (variant[0].equals("alles")) context.takeScreenshot("bench-kampf");
            }
            // Vergleichsbilder: nur die Bildschirm-Effekte, Welt angehalten
            // Feste Welt-Koordinaten, damit zwei Läufe Bild für Bild vergleichbar sind
            write("{\"modules\":[]}");
            for (String command : new String[] {"kill @e[type=!minecraft:player]", "tp @a 200.5 -60 200.5 0 12",
                "fill 188 -61 188 212 -61 212 minecraft:smooth_stone",
                "summon minecraft:husk 200.5 -60 203.0 {NoAI:1b,Silent:1b,Rotation:[180f,0f],PersistenceRequired:1b}"}) {
                world.getServer().runCommand(command);
            }
            context.runOnClient(client -> client.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.OFF));
            context.waitTicks(200);
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("kill @e[type=minecraft:item]");
            world.getServer().runCommand("tick freeze");
            context.waitTicks(10);
            for (String mode : new String[] {"glass", "bloom"}) {
                write("{\"modules\":[\"shader\",\"outline\",\"fireaura\"],\"settings\":{\"shader.mode\":\"" + mode + "\",\"shader.strength\":\"60\",\"outline.mode\":\"glass\",\"fireaura.hand\":\"on\"}}");
                context.waitTicks(30);
                context.takeScreenshot("cmp-hand-" + mode);
            }
            for (String hand : new String[] {"flow", "outline"}) {
                write("{\"modules\":[\"outline\"],\"settings\":{\"outline.mode\":\"" + hand + "\"}}");
                context.waitTicks(30);
                context.takeScreenshot("cmp-hand-" + hand);
            }
            // Hand-Shader und Feuer in einer Kette, dazu Nebel, Atmosphäre und Himmel
            for (String fire : new String[] {"opalflow", "flames", "faclean", "lights"}) {
                write("{\"modules\":[\"outline\",\"fireaura\",\"fogglow\",\"atmosphere\",\"seasons\",\"sky\"],\"settings\":{\"outline.mode\":\"nebula\",\"outline.glow\":\"60\",\"fireaura.hand\":\"on\",\"fireaura.who\":\"off\",\"fireaura.sway\":\"0\",\"fireaura.style\":\""
                    + fire + "\",\"sky.preset\":\"nebula\",\"fogglow.start\":\"5\"}}");
                context.waitTicks(30);
                context.takeScreenshot("cmp-both-" + fire);
            }
            write("{\"modules\":[\"fireaura\"],\"settings\":{\"fireaura.who\":\"target\",\"fireaura.hand\":\"off\",\"fireaura.size\":\"140\"}}");
            context.waitTicks(30);
            context.takeScreenshot("cmp-fire-target");
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            write("{\"modules\":[\"playerglow\"],\"settings\":{\"playerglow.scope\":\"self\",\"playerglow.width\":\"14\"}}");
            context.waitTicks(30);
            context.takeScreenshot("cmp-glow");
        }
    }

    /** Blockmodelle mit Textur im Spiel: einige Hüte von vorne, Rucksäcke von hinten */
    private void rigShots(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("tp @a ~ ~ ~ 0 10");
        context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
        for (String hat : new String[] {"crown", "wizard", "chicken", "astronaut"}) {
            config("\"headwear\"", "\"headwear.design\":\"" + hat + "\"");
            context.waitTicks(15);
            context.takeScreenshot("q-rig-" + hat);
        }
        context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
        for (String pack : new String[] {"pack_saturn", "pack_flame"}) {
            config("\"backpack\"", "\"backpack.design\":\"" + pack + "\"");
            context.waitTicks(15);
            context.takeScreenshot("q-rig-" + pack);
        }
        context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
        config("", "");
    }

    /** Kill-Effekt „Geist“ mit der echten Gestalt verschiedener Mobs, dann die durchsichtige Glas-Hand */
    private void ghostsAndGlass(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("tp @a ~ ~ ~ 0 8");
        config("\"killfx\"", "\"killfx.who\":\"all\",\"killfx.style\":\"ghost\"");
        context.waitTicks(20);
        String[] mobs = {"pig", "creeper", "spider", "chicken", "cow", "slime"};
        for (int i = 0; i < mobs.length; i++) {
            double x = (i - 2.5) * 2.2;
            world.getServer().runCommand("execute as @p at @s run summon minecraft:" + mobs[i] + " ^" + x + " ^ ^7 {NoAI:1b,Silent:1b,Rotation:[180f,0f]"
                + (mobs[i].equals("slime") ? ",Size:1" : "") + "}");
        }
        context.waitTicks(20);
        world.getServer().runCommand("kill @e[type=!minecraft:player]");
        context.waitTicks(16);
        context.takeScreenshot("q-ghost-mobs");
        context.waitTicks(80);
        // Glas-Hand vor einer bunten Wand: dahinter muss die Wand zu sehen sein
        for (String command : new String[] {"execute at @p run fill ^-3 ^-1 ^2 ^3 ^3 ^2 minecraft:red_wool", "execute at @p run fill ^ ^-1 ^2 ^3 ^3 ^2 minecraft:lime_wool",
            "item replace entity @a weapon.mainhand with minecraft:air"}) {
            world.getServer().runCommand(command);
        }
        config("\"outline\"", "\"outline.mode\":\"glass\"");
        context.waitTicks(30);
        context.takeScreenshot("q-glass-hand");
        world.getServer().runCommand("execute at @p run fill ^-3 ^-1 ^2 ^3 ^3 ^2 minecraft:air");
        config("", "");
    }

    /** n Sekunden angreifen: alle halbe Sekunde ein Schlag */
    private void fight(ClientGameTestContext context, int seconds) {
        for (int i = 0; i < seconds * 2; i++) {
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitTicks(10);
        }
    }

    private void write(String text) {
        Path folder = FabricLoader.getInstance().getGameDir().resolve("whitevisuals");
        try {
            Files.createDirectories(folder);
            Path file = folder.resolve("config.json");
            Files.writeString(file, text);
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + ++writes));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Iris-Shaderpack an oder aus (öffentliche Iris-API, per Reflexion) */
    private static void shaders(ClientGameTestContext context, boolean on) {
        context.runOnClient(client -> {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object config = api.getMethod("getConfig").invoke(api.getMethod("getInstance").invoke(null));
                config.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, on);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
    }

    /** Nur Modul-Einstellungen: jede Seite einmal, für den Blick auf das Aussehen ( -Pmenu ) */
    private void menu(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        config("\"hitboxes\",\"worldparticles\",\"crosshair\"", "");
        context.waitTicks(30);
        context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(new TitleScreen())));
        context.waitTicks(15);
        context.takeScreenshot("menu-main");
        config("\"cursor\"", "\"cursor.style\":\"arrow\"");
        for (String module : new String[] {"worldparticles", "hiteffect", "colorgrade", "atmosphere", "camera", "nooverlay"}) {
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).testEdit(module));
            context.waitTicks(10);
            context.takeScreenshot("menu-" + module);
        }
        context.runOnClient(client -> client.setScreen(new TitleScreen()));
        // Neue Module im Spiel: Chunk-Grenzen in jedem Stil, Item-Zähler mit Perlen und mit Bogen
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode creative @a", "time set 6000", "weather clear", "tp @a ~ ~ ~ 30 20",
                "item replace entity @a weapon.mainhand with minecraft:ender_pearl 16", "give @a minecraft:ender_pearl 32"}) {
                world.getServer().runCommand(command);
            }
            context.waitTicks(20);
            // Würfel vor den Wolken (mit Shaderpack): nach oben schauen
            world.getServer().runCommand("time set 6000");
            config("\"worldparticles\"", "\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"400\"");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 -55");
            context.waitTicks(160);
            context.takeScreenshot("cubes-clouds");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 20");
            // Schmetterlinge beim Laufen: zwei Bilder kurz nacheinander an verschiedenen Stellen
            config("\"butterflies\"", "\"butterflies.density\":\"60\",\"butterflies.size\":\"180\"");
            context.waitTicks(60);
            context.takeScreenshot("butterflies-a");
            world.getServer().runCommand("tp @a ~3 ~ ~ 30 20");
            context.waitTicks(10);
            context.takeScreenshot("butterflies-b");
            // Weltpartikel mit großer Reichweite
            config("\"worldparticles\"", "\"worldparticles.reach\":\"160\"");
            context.waitTicks(120);
            context.takeScreenshot("world-particles-far");
            // Neue Umgebungs-Module einzeln, dazu Debug-Panel
            for (String module : new String[] {"cubefield", "fireflies", "butterflies"}) {
                config("\"" + module + "\",\"debuginfo\"", "");
                context.waitTicks(module.equals("fireflies") ? 80 : 30);
                context.takeScreenshot("world-" + module);
            }
            // Pfeile am Fadenkreuz: Wegpunkte links, rechts und hinten
            config("\"waypoints\",\"crosshair\"", "");
            context.runOnClient(client -> {
                var p = client.player.getEntityPos();
                de.whitevisuals.Visuals.testWaypoint(p.add(40, 0, 10));
                de.whitevisuals.Visuals.testWaypoint(p.add(-60, 0, 30));
                de.whitevisuals.Visuals.testWaypoint(p.add(5, 0, -120));
            });
            context.waitTicks(20);
            context.takeScreenshot("world-arrows");
            // Treffer-Welle und TNT-Druckwelle
            world.getServer().runCommand("execute at @p run summon minecraft:husk ^ ^ ^4 {NoAI:1b,Silent:1b}");
            config("\"hitwave\",\"tntwave\"", "");
            context.waitTicks(10);
            context.runOnClient(client -> {
                for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e);
            });
            context.waitTicks(16);
            context.takeScreenshot("world-hitwave");
            world.getServer().runCommand("execute at @p run summon minecraft:tnt ^ ^3 ^10 {fuse:20}");
            context.waitTicks(24);
            context.takeScreenshot("world-tntwave");
            // Bildschirm-Shader einzeln, ohne Shaderpack (Tiefen-Effekte wirken nur ohne Pack)
            irisShaders(context, false);
            for (String[] fx : new String[][] {{"colorgrade", "\"colorgrade.saturation\":\"170\",\"colorgrade.vignette\":\"60\",\"colorgrade.temperature\":\"140\""},
                {"fogglow", "\"fogglow.start\":\"10\",\"fogglow.distance\":\"40\""}, {"atmosphere", "\"atmosphere.density\":\"80\""}}) {
                config("\"" + fx[0] + "\"", fx[1]);
                context.waitTicks(40);
                context.takeScreenshot("fx-" + fx[0]);
            }
            world.getServer().runCommand("weather rain");
            config("\"wetworld\"", "\"wetworld.reflection\":\"100\"");
            context.waitTicks(60);
            context.takeScreenshot("fx-wetworld");
            world.getServer().runCommand("weather clear");
            irisShaders(context, true);
            // Himmel und Wetter
            world.getServer().runCommand("tp @a ~ ~ ~ 30 -35");
            for (String preset : new String[] {"storm", "rift", "pulsar"}) {
                config("\"sky\"", "\"sky.preset\":\"" + preset + "\",\"sky.fade\":\"0\"");
                context.waitTicks(40);
                context.takeScreenshot("sky-" + preset);
            }
            world.getServer().runCommand("tp @a ~ ~ ~ 30 20");
            config("\"weather\"", "\"weather.mode\":\"blizzard\"");
            context.waitTicks(40);
            context.takeScreenshot("weather-blizzard");
            // Treffer-Effekte, Todesmarke, Kill-Spray
            world.getServer().runCommand("kill @e[type=!minecraft:player]");
            world.getServer().runCommand("execute at @p run summon minecraft:husk ^ ^ ^4 {NoAI:1b,Silent:1b}");
            for (String mode : new String[] {"sphere", "marker", "fracture", "shader"}) {
                config("\"hiteffect\"", "\"hiteffect.mode\":\"" + mode + "\",\"hiteffect.duration\":\"1500\",\"hiteffect.shaderduration\":\"1500\"");
                context.waitTicks(40);
                context.runOnClient(client -> {
                    for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e);
                });
                context.waitTicks(8);
                context.takeScreenshot("hit-" + mode);
            }
            // HUD: Debug, Kit-Warnung, Spielzeit, Hotkeys, Benachrichtigung, Fadenkreuz
            config("\"debuginfo\",\"kithelper\",\"playtime\",\"hotkeys\",\"notifications\",\"crosshair\",\"hitmarker\"", "\"zoom.key\":\"67\",\"crosshair.dynamic\":\"on\"");
            context.waitTicks(10);
            context.runOnClient(client -> de.whitevisuals.Visuals.testToggle("zoom", true));
            context.waitTicks(5);
            context.takeScreenshot("hud-new");
            // dritte Person: Bild über dem Kopf, Hut mit Verlauf
            config("\"picture\",\"hat\",\"camera\"", "\"picture.image\":\"crown\",\"hat.mode\":\"gradient\",\"camera.distance\":\"6\"");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            context.waitTicks(20);
            context.takeScreenshot("third-picture");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            // v0.3.8: neue Unterpunkte
            config("\"jump\"", "\"jump.style\":\"wave\",\"jump.duration\":\"2500\"");
            context.waitTicks(30);
            context.runOnClient(client -> de.whitevisuals.Visuals.testJump(client.player.getEntityPos().add(0, 0, 3)));
            context.waitTicks(8);
            context.takeScreenshot("v38-jump-wave");
            config("\"jump\"", "\"jump.style\":\"leeches\",\"jump.duration\":\"2500\"");
            context.waitTicks(30);
            context.runOnClient(client -> de.whitevisuals.Visuals.testJump(client.player.getEntityPos().add(0, 0, 3)));
            context.waitTicks(8);
            context.takeScreenshot("v38-jump-leeches");
            world.getServer().runCommand("kill @e[type=!minecraft:player]");
            world.getServer().runCommand("execute at @p run summon minecraft:husk ^ ^ ^4 {NoAI:1b,Silent:1b}");
            for (String mode : new String[] {"crescent", "claws"}) {
                config("\"hiteffect\"", "\"hiteffect.mode\":\"" + mode + "\",\"hiteffect.display\":\"1200\",\"hiteffect.slash\":\"on\",\"hiteffect.ring\":\"on\",\"hiteffect.ringtime\":\"1400\",\"hiteffect.slashtime\":\"800\"");
                context.waitTicks(40);
                context.runOnClient(client -> {
                    for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e);
                });
                context.waitTicks(5);
                context.takeScreenshot("v38-hit-" + mode);
            }
            config("\"killfx\"", "\"killfx.style\":\"frag\"");
            context.waitTicks(40);
            context.runOnClient(client -> {
                for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity husk) de.whitevisuals.Visuals.testKill(husk);
            });
            context.waitTicks(6);
            context.takeScreenshot("v38-kill-frag");
            world.getServer().runCommand("kill @e[type=!minecraft:player]");
            config("\"weather\",\"crosshair\",\"hitmarker\"", "\"weather.mode\":\"snow\",\"weather.custom\":\"on\",\"weather.lightning\":\"on\",\"weather.lightningspeed\":\"400\",\"weather.clouds\":\"on\",\"handtrail.always\":\"on\"");
            context.waitTicks(80);
            context.takeScreenshot("v38-weather-snow");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 -35");
            for (String preset : new String[] {"pearl", "moonlit", "origin", "cloudnebula"}) {
                config("\"sky\"", "\"sky.preset\":\"" + preset + "\",\"sky.fade\":\"0\"");
                context.waitTicks(40);
                context.takeScreenshot("v38-sky-" + preset);
            }
            world.getServer().runCommand("tp @a ~ ~ ~ 30 20");
            config("\"outline\"", "\"outline.mode\":\"space\"");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            context.waitTicks(40);
            context.takeScreenshot("v38-hand-space");
            config("\"outline\"", "\"outline.mode\":\"nebula\"");
            context.waitTicks(40);
            context.takeScreenshot("v38-hand-nebula");
            // Auswahlrad mit Tränken
            world.getServer().runCommand("give @a minecraft:splash_potion[minecraft:potion_contents={potion:\"minecraft:healing\"}] 3");
            world.getServer().runCommand("give @a minecraft:potion[minecraft:potion_contents={potion:\"minecraft:swiftness\"}] 2");
            context.waitTicks(5);
            context.runOnClient(client -> de.whitevisuals.Visuals.testWheel());
            context.waitTicks(5);
            context.takeScreenshot("swapwheel");
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    /** Schmetterlings-Aura, Partikel Funkeln/Schwerter, Fire-Glow, Treffer-Farbe mit Übergang, Treffer-Welle mit Rand */
    private void fx2Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            for (String command : new String[] {"time set 13500", "weather clear", "tp @a 0 -60 0 0 0",
                "summon minecraft:zombie 0 -60 3.2 {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],attributes:[{id:\"minecraft:max_health\",base:1000}],Health:1000f}"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            config("\"butterflies\"", "\"butterflies.style\":\"aura\",\"butterflies.color\":\"#7fc8ff\",\"butterflies.density\":\"40\"");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            context.waitTicks(30);
            context.takeScreenshot("fx2-butterflyaura");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            for (String style : new String[] {"twinkles", "swords"}) {
                config("\"worldparticles\"", "\"worldparticles.style\":\"" + style + "\",\"worldparticles.color\":\"#7fc8ff\",\"worldparticles.amount\":\"300\"");
                context.waitTicks(100);
                context.takeScreenshot("fx2-particles-" + style);
            }
            config("\"fireaura\",\"hitcolor\",\"hiteffect\"", "\"fireaura.style\":\"glow\",\"fireaura.color\":\"#ff6fa8\",\"fireaura.who\":\"target\","
                + "\"hitcolor.color\":\"#ff6fa8\",\"hitcolor.duration\":\"2000\",\"hiteffect.shaderduration\":\"1500\",\"hiteffect.shaderradius\":\"60\",\"hiteffect.mode\":\"shader\",\"hiteffect.shaderstyle\":\"liquid\",\"hiteffect.color\":\"#ff6fa8\"");
            context.waitTicks(5);
            context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT); // echter Klick: löst die Treffer-Effekte aus wie im Spiel
            long hitAt = System.currentTimeMillis();
            context.waitTicks(1);
            context.takeScreenshot("fx2-hit-early");
            System.out.println("WVFX2 early " + (System.currentTimeMillis() - hitAt));
            context.waitTicks(4);
            context.takeScreenshot("fx2-hit-late");
            System.out.println("WVFX2 late " + (System.currentTimeMillis() - hitAt));
        }
    }

    /** 0.4.17: Saturn, Glas-Aurora, Glas-Overlays, Rauch-Aura, Kristall-Treffer, Sternenstaub, Glasfalter, Clean-HUD, Glas-Spalten */
    private void saturnShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 18000", "weather clear", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 30 -30"}) world.getServer().runCommand(command);
            for (String sky : new String[] {"night\",\"sky.color\":\"#000000", "day", "night\",\"sky.custom\":\"on\",\"sky.primary\":\"#8fc4ff"}) {
                config("\"sky\"", "\"sky.preset\":\"saturn\",\"sky.time\":\"" + sky + "\"");
                context.waitTicks(120);
                context.takeScreenshot("saturn-" + sky.replaceAll("[^a-z]+", "-"));
            }
            // Rollende Bildrate in der Island, beide HUD-Stile
            for (String style : new String[] {"hudclean", "hudclassic"}) {
                config("\"island\"", "\"design.accent\":\"#8fc4ff\",\"design.hudstyle\":\"" + style + "\"");
                context.waitTicks(40);
                for (int i = 0; i < 24; i++) {
                    context.waitTicks(1);
                    context.takeScreenshot("roll-" + style + "-" + i);
                }
            }
        }
    }

    /** Aufnahmen für die Hintergründe des Hauptmenüs: eigene Welt mit Shaderpack, je Jahreszeit mehrere Blickwinkel (-Pscenes -PshaderTest=…) */
    private void sceneShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getViewDistance().setValue(20);
            client.options.getSimulationDistance().setValue(5);
            client.options.getFov().setValue(70);
        });
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(creator -> creator.setSeed("aetheris")).create()) {
            context.waitTicks(300); // mit Iris wird „alle Chunks gezeichnet“ nie gemeldet
            for (String command : new String[] {"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
                "difficulty peaceful", "weather clear", "gamemode creative @a"}) world.getServer().runCommand(command);
            context.runOnClient(client -> client.options.hudHidden = true);
            for (Object[] scene : java.util.List.<Object[]>of(new Object[] {"dusk", net.minecraft.world.biome.BiomeKeys.JUNGLE, 12500},
                new Object[] {"dusk2", net.minecraft.world.biome.BiomeKeys.WINDSWEPT_SAVANNA, 12700},
                new Object[] {"dusk3", net.minecraft.world.biome.BiomeKeys.WINDSWEPT_HILLS, 12600},
                new Object[] {"dusk4", net.minecraft.world.biome.BiomeKeys.STONY_PEAKS, 12400},
                new Object[] {"spring", net.minecraft.world.biome.BiomeKeys.CHERRY_GROVE, 12300},
                new Object[] {"spring2", net.minecraft.world.biome.BiomeKeys.CHERRY_GROVE, 23500},
                new Object[] {"summer", net.minecraft.world.biome.BiomeKeys.MANGROVE_SWAMP, 12000},
                new Object[] {"summer2", net.minecraft.world.biome.BiomeKeys.FLOWER_FOREST, 23400},
                new Object[] {"autumn", net.minecraft.world.biome.BiomeKeys.OLD_GROWTH_PINE_TAIGA, 12400},
                new Object[] {"autumn2", net.minecraft.world.biome.BiomeKeys.DARK_FOREST, 12400},
                new Object[] {"winter", net.minecraft.world.biome.BiomeKeys.GROVE, 12300},
                new Object[] {"winter2", net.minecraft.world.biome.BiomeKeys.FROZEN_PEAKS, 23300},
                new Object[] {"winter3", net.minecraft.world.biome.BiomeKeys.SNOWY_TAIGA, 12500},
                new Object[] {"aurora", net.minecraft.world.biome.BiomeKeys.SNOWY_TAIGA, 17000},
                new Object[] {"aurora2", net.minecraft.world.biome.BiomeKeys.JAGGED_PEAKS, 16500})) {
                @SuppressWarnings("unchecked") var key = (net.minecraft.registry.RegistryKey<net.minecraft.world.biome.Biome>) scene[1];
                int[] spot = new int[3];
                world.getServer().runOnServer(server -> {
                    var found = server.getOverworld().locateBiome(b -> b.matchesKey(key), server.getOverworld().getSpawnPoint().getPos(), 9600, 32, 64);
                    if (found == null) return;
                    spot[0] = found.getFirst().getX();
                    spot[1] = found.getFirst().getZ();
                    spot[2] = 1;
                });
                if (spot[2] == 0) continue;
                String name = (String) scene[0];
                config(name.startsWith("aurora") ? "\"sky\"" : "", name.startsWith("aurora") ? "\"sky.preset\":\"aurora\",\"sky.time\":\"night\"" : "");
                world.getServer().runCommand("time set " + scene[2]);
                world.getServer().runCommand("spreadplayers " + spot[0] + " " + spot[1] + " 0 24 false @a");
                context.waitTicks(40);
                world.getServer().runCommand("execute as @p at @p run tp @p ~ ~" + (name.equals("autumn2") ? 30 : 22) + " ~ 0 4");
                context.waitTicks(10);
                context.runOnClient(client -> client.player.getAbilities().flying = true);
                world.getServer().runCommand("gamemode spectator @a");
                context.waitTicks(260);
                for (int yaw = 0; yaw < 360; yaw += 45) {
                    world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ " + yaw + " 4");
                    context.waitTicks(45);
                    context.takeScreenshot("scene-" + name + "-" + yaw);
                }
                world.getServer().runCommand("gamemode creative @a");
            }
        }
    }

    /** 0.5.4: Aetheris-Zeichen, runde Pfeile, größere HUD-Schrift, Menü mit Umrandung statt Schaltern */
    /** Neue Auren (Aetheris-Stern, Sternenkrone, Kometen, Sternbild) in der Außenansicht und das Modulmenü mit Wellen im Spiel */
    /** 0.7.4: Hände mit Feuer, Ansehen, Trefferblitz an einer Kuh, neue Flügel und Rucksäcke, Lichtströme-Spur */
    private void v29Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 18000", "gamerule advance_time false", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 0 0",
                "item replace entity @a weapon.mainhand with diamond_sword", "item replace entity @a weapon.offhand with totem_of_undying",
                "summon cow 0.5 -60 3.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Invulnerable:0b}"}) world.getServer().runCommand(command);
            context.waitTicks(30);
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("holdmyitems", "fireaura"),
                java.util.Map.of("fireaura.hand", "on", "fireaura.color", "#b49cff", "fireaura.color2", "#ffffff", "fireaura.who", "off")));
            context.waitTicks(30);
            context.takeScreenshot("v29-hands-fire");
            if (Boolean.getBoolean("wv.v29hands")) return;
            context.waitTicks(40);
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("wardenflash"), java.util.Map.of("wardenflash.color", "#b49cff")));
            context.runOnClient(client -> {
                for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.passive.CowEntity) de.whitevisuals.Visuals.testTarget(e);
            });
            world.getServer().runCommand("damage @e[type=cow,limit=1] 1 minecraft:player_attack");
            context.waitTicks(3);
            context.takeScreenshot("v29-hitflash-cow");
            world.getServer().runCommand("kill @e[type=cow]");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            String[][] looks = {{"angelwing", "pack_aetheris"}, {"aetherwing", "pack_galaxy"}, {"aurorawing", "pack_crystal"}, {"voidwing", "pack_neon"}, {"sakurawing", "pack_sakura"}, {"stormwing", "pack_ember"}};
            for (String[] look : looks) {
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("wings", "backpack"), java.util.Map.of("wings.design", look[0], "backpack.design", look[1])));
                context.waitTicks(20);
                context.takeScreenshot("v29-wings-" + look[0]);
            }
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("trails", "wings"),
                java.util.Map.of("trails.style", "aether", "trails.color", "#7fb6ff", "trails.color2", "#c9a8ff", "wings.design", "angelwing")));
            for (int i = 0; i < 40; i++) {
                world.getServer().runCommand("tp @a " + (0.5 + i * 0.15) + " -60 " + (0.5 - i * 0.1) + " 0 0");
                context.waitTick();
            }
            context.takeScreenshot("v29-trail-aether");
        }
    }

    /** 0.7.7: Menü, Einstellungen eines Moduls, Design-Fenster; Armor-HUD geteilt; Umriss um Mobs; Blockrahmen an Pflanzen */
    private void v35Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(10);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 18000", "gamerule advance_time false", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 0 -10",
                "item replace entity @a weapon.mainhand with netherite_sword"}) world.getServer().runCommand(command);
            context.waitTicks(20);
            // Menü: Rechtsklick klappt die Einstellungen unter dem Modul auf
            context.runOnClient(client -> de.whitevisuals.MenuScreen.testExpand("worldparticles"));
            context.waitTicks(20);
            context.takeScreenshot("v35-menu-expanded");
            context.runOnClient(client -> client.setScreen(null));
            // Welt-Partikel: Würfel mit klaren Kanten
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("worldparticles"), java.util.Map.of("worldparticles.style", "cubes", "worldparticles.amount", "400", "worldparticles.reach", "40")));
            context.waitTicks(120);
            context.takeScreenshot("v35-cubes");
            world.getServer().runCommand("time set 6000");
            context.waitTicks(20);
            context.takeScreenshot("v35-cubes-day");
            world.getServer().runCommand("time set 18000");
            // Hände (Hold My Items): Standard, dann größer, weiter außen und geneigt
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("holdmyitems"), java.util.Map.of()));
            context.waitTicks(160);
            context.takeScreenshot("v35-hands-default");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("holdmyitems"), java.util.Map.of("holdmyitems.size", "140", "holdmyitems.x", "60", "holdmyitems.z", "-40", "holdmyitems.tilt", "15")));
            context.waitTicks(10);
            context.takeScreenshot("v35-hands-custom");
            // Maustaste als Taste: Seitentaste 4 für Zoom, im Tasten-HUD mit Namen
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("hotkeys", "zoom"), java.util.Map.of("zoom.key", String.valueOf(de.whitevisuals.Keys.mouse(3)))));
            context.waitTicks(10);
            context.runOnClient(client -> { if (de.whitevisuals.Keys.down(de.whitevisuals.Keys.mouse(3))) throw new AssertionError("Maustaste gilt als gedrückt"); });
            context.takeScreenshot("v35-mousekey");
        }
    }

    private void v34Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(40);
        context.takeScreenshot("v34-title");
        context.runOnClient(client -> client.setScreen(new TitleScreen()));
        context.waitTicks(5);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "gamerule advance_time false", "tp @a 0.5 -60 0.5 0 10",
                "item replace entity @a weapon.mainhand with netherite_sword"}) world.getServer().runCommand(command);
            context.waitTicks(20);
            // Echte Hände mit Hold My Items an, dann aus: ohne Neustart müssen die Hände weg sein; NEA an/aus ohne Fehler
            for (String state : new String[] {"on", "off"}) {
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(state.equals("on") ? java.util.List.of("holdmyitems", "nea") : java.util.List.of(), java.util.Map.of()));
                context.waitTicks(160); // HMI an/aus lädt die Ressourcen neu
                context.takeScreenshot("v34-hands-" + state);
            }
            float[][] poses = {{-15, 70, -23, 95, 10, 30, -100}, {-15, 70, -23, 95, 30, 0, -100}, {-15, 70, -23, 95, 0, -55, -100}, {-15, 70, -23, 95, -35, 0, -100}};
            for (int i = 0; i < poses.length; i++) {
                float[] pose = poses[i];
                context.runOnClient(client -> {
                    System.arraycopy(pose, 0, de.whitevisuals.Visuals.FLAT, 0, 7);
                    de.whitevisuals.Visuals.testSwing = -1;
                    de.whitevisuals.Visuals.testApply(java.util.List.of("swing"), java.util.Map.of("swing.style", "pvpslash", "swing.pose", "poseflat"));
                });
                context.waitTicks(4);
                context.takeScreenshot("v34-flat-" + i);
                context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = 0.22f);
                context.waitTicks(3);
                context.takeScreenshot("v34-flat-" + i + "-hit");
            }
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = -1);
            world.getServer().runCommand("item replace entity @a weapon.mainhand with air");
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testApply(java.util.List.of("helditem"), java.util.Map.of("helditem.design", "item_scythe"));
                client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            });
            world.getServer().runCommand("tp @a 0.5 -60 0.5 90 10");
            context.waitTicks(20);
            context.takeScreenshot("v34-held-side");
        }
    }

    /** Bilder nach einer Schrittliste (Textdatei, eine Anweisung je Zeile): neue Ansichten prüfen, ohne den Test umzuschreiben */
    private void listShots(ClientGameTestContext context, Path steps) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(40);
        context.takeScreenshot("list-title");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String line : Files.readAllLines(steps)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] part = line.strip().split(" ", 2);
                String rest = part.length > 1 ? part[1] : "";
                switch (part[0]) {
                    case "cmd" -> world.getServer().runCommand(rest);
                    case "wait" -> context.waitTicks(Integer.parseInt(rest));
                    case "shot" -> context.takeScreenshot("list-" + rest);
                    case "film" -> { // Name, Bilder: jedes Bild trägt seine Zeit in ms, damit das Video richtig schnell läuft
                        String[] film = rest.split(" ");
                        java.nio.file.Path folder = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("screenshots");
                        long from = System.currentTimeMillis();
                        for (int i = 0; i < Integer.parseInt(film[1]); i++) {
                            context.runOnClient(client -> net.minecraft.client.util.ScreenshotRecorder.takeScreenshot(client.getFramebuffer(), image -> {
                                String name = "film-" + film[0] + "-" + String.format("%06d", System.currentTimeMillis() - from) + ".png";
                                net.minecraft.util.Util.getIoWorkerExecutor().execute(() -> {
                                    try (image) {
                                        image.writeTo(folder.resolve(name));
                                    } catch (IOException error) {
                                        throw new UncheckedIOException(error);
                                    }
                                });
                            }));
                            context.waitTick();
                        }
                    }
                    case "size" -> { // Breite, Höhe, GUI-Größe
                        String[] size = rest.split(" ");
                        context.getInput().resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
                        context.runOnClient(client -> {
                            client.options.getGuiScale().setValue(Integer.parseInt(size[2]));
                            client.onResolutionChanged();
                        });
                    }
                    case "apply" -> {
                        String[] both = rest.split("\\|", 2);
                        java.util.Map<String, String> values = new java.util.HashMap<>();
                        if (both.length > 1 && !both[1].isBlank()) for (String pair : both[1].split(",")) values.put(pair.split("=", 2)[0].strip(), pair.split("=", 2)[1].strip());
                        context.runOnClient(client -> de.whitevisuals.Visuals.testApply(both[0].isBlank() ? java.util.List.of() : java.util.List.of(both[0].strip().split("[ ,]+")), values));
                    }
                    case "fov" -> context.runOnClient(client -> client.options.getFov().setValue(Integer.parseInt(rest)));
                    case "view" -> context.runOnClient(client -> client.options.setPerspective(Perspective.valueOf(rest)));
                    case "swing" -> context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = Float.parseFloat(rest));
                    case "target" -> context.runOnClient(client -> {
                        for (var entity : client.world.getEntities()) if (entity instanceof net.minecraft.entity.LivingEntity && entity != client.player) de.whitevisuals.Visuals.testTarget(entity);
                    });
                    case "totem" -> context.runOnClient(client -> client.gameRenderer.showFloatingItem(new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING)));
                    case "status" -> context.runOnClient(client -> de.whitevisuals.Visuals.totemPop(client.player));
                    case "online" -> context.runOnClient(client -> de.whitevisuals.Visuals.testOnline()); // nach write backend.txt und session.json
                    case "friend" -> context.runOnClient(client -> de.whitevisuals.Visuals.testFriend(rest.isEmpty() ? client.player.getGameProfile().name() : rest));
                    case "hold" -> context.getInput().holdKey(options -> rest.equals("use") ? options.useKey : rest.equals("left") ? options.leftKey : rest.equals("right") ? options.rightKey : options.attackKey);
                    case "release" -> context.getInput().releaseKey(options -> rest.equals("use") ? options.useKey : rest.equals("left") ? options.leftKey : rest.equals("right") ? options.rightKey : options.attackKey);
                    case "key" -> context.getInput().holdKeyFor(Integer.parseInt(rest), 3); // GLFW-Code
                    case "keydown" -> context.getInput().holdKey(Integer.parseInt(rest)); // GLFW-Code
                    case "keyup" -> context.getInput().releaseKey(Integer.parseInt(rest));
                    case "press" -> context.getInput().pressKey(options -> rest.equals("use") ? options.useKey : rest.equals("inventory") ? options.inventoryKey : options.attackKey);
                    case "waypoint" -> context.runOnClient(client -> de.whitevisuals.Visuals.testWaypoint(client.player.getBlockPos().add(0, 0, Integer.parseInt(rest))));
                    case "loading" -> context.runOnClient(client -> { // Ladebildschirm mit Fortschritt
                        var screen = new net.minecraft.client.gui.screen.ProgressScreen(false);
                        screen.setTitle(net.minecraft.text.Text.translatable("menu.loadingLevel"));
                        screen.progressStagePercentage(62);
                        client.setScreen(screen);
                    });
                    case "splash" -> { // Startbild: Ressourcen neu laden zeigt dieselbe Überlagerung wie beim Start
                        context.runOnClient(net.minecraft.client.MinecraftClient::reloadResources);
                        context.waitTicks(16);
                        context.takeScreenshot("list-splash-" + rest);
                        context.waitFor(client -> client.getOverlay() == null, 1200);
                    }
                    case "menu" -> context.runOnClient(client -> de.whitevisuals.MenuScreen.testShow(rest));
                    case "drop" -> context.runOnClient(client -> client.currentScreen.onFilesDropped(java.util.List.of(java.nio.file.Path.of(rest)))); // Datei ins offene Fenster gezogen
                    case "wheel" -> context.runOnClient(client -> de.whitevisuals.Visuals.testWheel());
                    case "expand" -> context.runOnClient(client -> de.whitevisuals.MenuScreen.testExpand(rest)); // Spalten, Modul aufgeklappt
                    case "cards" -> context.runOnClient(client -> de.whitevisuals.MenuScreen.testCards(rest)); // Karten-Ansicht mit Abschnitt
                    case "mouse" -> context.getInput().setCursorPos(Double.parseDouble(rest.split(" ")[0]), Double.parseDouble(rest.split(" ")[1]));
                    case "click" -> { // Klick an der Stelle des Zeigers
                        context.getInput().setCursorPos(Double.parseDouble(rest.split(" ")[0]), Double.parseDouble(rest.split(" ")[1]));
                        context.waitTicks(3);
                        context.getInput().pressMouse(0);
                    }
                    case "doubleclick" -> {
                        context.getInput().setCursorPos(Double.parseDouble(rest.split(" ")[0]), Double.parseDouble(rest.split(" ")[1]));
                        context.waitTicks(3);
                        context.getInput().pressMouse(0);
                        context.getInput().pressMouse(0);
                    }
                    case "notice" -> context.runOnClient(client -> de.whitevisuals.Visuals.testNotice(rest.split(" ")[0], rest.contains(" ") ? rest.split(" ")[1] : ""));
                    case "shared" -> { // Wegpunkt der Gruppe: x y z [Server]
                        String[] p = rest.split(" ");
                        context.runOnClient(client -> de.whitevisuals.Visuals.testShared(new net.minecraft.util.math.BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])), p.length > 3 ? p[3] : ""));
                    }
                    case "send" -> context.runOnClient(client -> client.getNetworkHandler().sendChatCommand(rest));
                    case "write" -> { // Datei im Ordner whitevisuals ablegen: write <Pfad> <Inhalt>
                        try {
                            java.nio.file.Files.writeString(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve(rest.split(" ", 2)[0]), rest.split(" ", 2)[1]);
                        } catch (java.io.IOException error) {
                            throw new AssertionError(error);
                        }
                    }
                    case "avatar" -> { // Profilbild wie vom Launcher: avatar <Pfad einer PNG-Datei>
                        try {
                            java.nio.file.Files.copy(java.nio.file.Path.of(rest), net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("avatar.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        } catch (java.io.IOException error) {
                            throw new AssertionError(error);
                        }
                    }
                    case "duel" -> context.runOnClient(client -> de.whitevisuals.Visuals.testDuel()); // danach die Kiste mit dem Menü öffnen
                    case "find" -> context.runOnClient(client -> client.currentScreen.keyPressed(new net.minecraft.client.input.KeyInput(GLFW.GLFW_KEY_F, 0, GLFW.GLFW_MOD_CONTROL))); // Strg + F
                    case "type" -> context.getInput().typeChars(rest);
                    case "enter" -> context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
                    case "pick" -> context.runOnClient(client -> { // Inventarplatz wie im Auswahlrad gewählt
                        var stack = client.player.getInventory().getStack(Integer.parseInt(rest)).copy();
                        de.whitevisuals.Visuals.testPick(stack);
                    });
                    case "items" -> context.runOnClient(client -> { // Inventar ins Protokoll
                        StringBuilder all = new StringBuilder("ITEMS " + rest + ": selected=" + client.player.getInventory().getSelectedSlot());
                        for (int i = 0; i < client.player.getInventory().size(); i++) {
                            var stack = client.player.getInventory().getStack(i);
                            if (!stack.isEmpty()) all.append(" ").append(i).append("=").append(stack.getCount()).append("x").append(stack.getName().getString());
                        }
                        long thrown = 0;
                        for (var entity : client.world.getEntities()) if (entity instanceof net.minecraft.entity.projectile.thrown.PotionEntity) thrown++;
                        System.out.println(all + " thrown=" + thrown);
                    });
                    case "player" -> context.runOnClient(client -> { // Name und Abstand nach vorn
                        String[] who = rest.split(" ");
                        var p = new net.minecraft.client.network.OtherClientPlayerEntity(client.world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), who[0]));
                        p.setId(1000000 + who[0].hashCode() % 1000);
                        p.refreshPositionAndAngles(client.player.getX() + Double.parseDouble(who[2]), client.player.getY(), client.player.getZ() + Double.parseDouble(who[1]), 180, 0);
                        client.world.addEntity(p);
                    });
                    case "ft" -> context.runOnClient(client -> { // Ansage eines FunTime-Ereignisses im Chat
                        de.whitevisuals.FtHelper.testServer = true;
                        if (rest.startsWith("/")) de.whitevisuals.FtHelper.command(rest.substring(1));
                        else client.inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal(rest));
                    });
                    case "popup" -> { // Chat offen, Rechtsklick auf ein HUD-Element
                        context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ChatScreen("", false)));
                        context.waitTicks(5);
                        double[] at = context.computeOnClient(client -> de.whitevisuals.Visuals.testBox(rest));
                        double gui = context.computeOnClient(client -> (double) client.getWindow().getScaleFactor());
                        context.getInput().setCursorPos(at[0] * gui, at[1] * gui);
                        context.waitTick();
                        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    }
                    case "say" -> context.runOnClient(client -> client.getNetworkHandler().sendChatMessage(rest));
                    case "hit" -> context.runOnClient(client -> { // Name und hurtTime: Schlag auf einen „player“, 0 = kein Schaden wie in der Safe Zone
                        String[] who = rest.split(" ");
                        for (var p : client.world.getPlayers()) if (p.getGameProfile().name().equals(who[0])) {
                            client.interactionManager.attackEntity(client.player, p);
                            p.hurtTime = Integer.parseInt(who[1]);
                        }
                    });
                    case "command" -> context.runOnClient(client -> client.getNetworkHandler().sendChatCommand(rest));
                    case "ftoff" -> de.whitevisuals.FtHelper.testServer = false;
                    case "jump" -> context.getInput().holdKeyFor(options -> options.jumpKey, 3);
                    case "scroll" -> context.runOnClient(client -> { // Item Scroller: mit Shift über Inventarfächer ziehen (scroll <von> <bis>)
                        var screen = (net.minecraft.client.gui.screen.ingame.HandledScreen<?>) client.currentScreen;
                        var box = (de.whitevisuals.mixin.HandledScreenAccessor) screen;
                        java.util.function.IntFunction<net.minecraft.client.gui.Click> over = id -> {
                            var slot = screen.getScreenHandler().getSlot(id);
                            return new net.minecraft.client.gui.Click(box.whitevisuals$x() + slot.x + 8, box.whitevisuals$y() + slot.y + 8,
                                new net.minecraft.client.input.MouseInput(0, GLFW.GLFW_MOD_SHIFT));
                        };
                        int from = Integer.parseInt(rest.split(" ")[0]), to = Integer.parseInt(rest.split(" ")[1]);
                        screen.mouseClicked(over.apply(from), false);
                        for (int id = from; id <= to; id++) screen.mouseDragged(over.apply(id), 0, 0);
                        screen.mouseReleased(over.apply(to));
                    });
                    case "inventory" -> context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(client.player)));
                    case "chat" -> context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ChatScreen("", false)));
                    case "rightclick" -> context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    case "roll" -> context.getInput().scroll(Double.parseDouble(rest)); // Mausrad
                    case "pause" -> context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.GameMenuScreen(true)));
                    case "title" -> context.runOnClient(client -> client.setScreen(new TitleScreen()));
                    case "close" -> context.runOnClient(client -> client.setScreen(null));
                    default -> throw new IllegalArgumentException(line);
                }
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void v33Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(10);
        context.takeScreenshot("v33-title");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "gamerule advance_time false", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 0 15",
                "item replace entity @a weapon.mainhand with netherite_sword"}) world.getServer().runCommand(command);
            context.waitTicks(30);
            // Schwung: Größe 78 % bleibt beim Schlag gleich (vorher schrumpfte das Schwert kurz)
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("swing"), java.util.Map.of("swing.style", "oldblock", "swing.itemsize", "78", "swing.pose", "poseclean")));
            context.waitTicks(10);
            context.takeScreenshot("v33-swing-idle");
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = 0.5f);
            context.waitTicks(3);
            context.takeScreenshot("v33-swing-mid");
            // PvP: waagrechte Haltung, Hieb in der Mitte
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testSwing = -1;
                de.whitevisuals.Visuals.testApply(java.util.List.of("swing"), java.util.Map.of("swing.style", "pvpslash", "swing.pose", "poseflat"));
            });
            context.waitTicks(5);
            context.takeScreenshot("v33-pvp-idle");
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = 0.22f);
            context.waitTicks(3);
            context.takeScreenshot("v33-pvp-hit");
            context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = -1);
            // Totem-Designs in der Hand und beim Pop (vorher kam mitten in der Animation das normale Totem)
            world.getServer().runCommand("item replace entity @a weapon.mainhand with totem_of_undying");
            for (String design : new String[] {"royal", "neon", "crystal"}) {
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("totemskin", "totempop"), java.util.Map.of("totemskin.design", design)));
                context.waitTicks(8);
                context.takeScreenshot("v33-totem-" + design);
            }
            context.runOnClient(client -> client.gameRenderer.showFloatingItem(new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING)));
            for (int i = 0; i < 3; i++) {
                context.waitTicks(i == 0 ? 6 : 10);
                context.takeScreenshot("v33-totempop-" + i);
            }
            // Bogen: Ring um das Fadenkreuz beim Spannen, eingerastet, Loslassen
            world.getServer().runCommand("item replace entity @a weapon.mainhand with bow");
            world.getServer().runCommand("give @a arrow 16");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("bowcharge"), java.util.Map.of()));
            context.waitTicks(5);
            context.getInput().holdKey(options -> options.useKey);
            context.waitTicks(9);
            context.takeScreenshot("v33-bow-half");
            context.waitTicks(16);
            context.takeScreenshot("v33-bow-full");
            context.getInput().releaseKey(options -> options.useKey);
            context.waitTicks(4);
            context.takeScreenshot("v33-bow-release");
            // Farbauswahl
            world.getServer().runCommand("item replace entity @a weapon.mainhand with netherite_sword");
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testApply(java.util.List.of("hotkeys"), java.util.Map.of());
                de.whitevisuals.MenuScreen.testShow("hotkeys");
                ((de.whitevisuals.MenuScreen) client.currentScreen).openColor("hotkeys.color");
            });
            context.waitTicks(20);
            context.takeScreenshot("v33-colorpicker");
            context.runOnClient(client -> client.setScreen(null));
            // Würfelhimmel
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("cubefield"), java.util.Map.of()));
            world.getServer().runCommand("tp @p 0.5 -60 0.5 0 -15");
            context.waitTicks(120);
            context.takeScreenshot("v33-cubesky");
            // Motion Blur: während einer Drehung, danach wieder scharf
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("motionblur"), java.util.Map.of("motionblur.strength", "45")));
            context.waitTicks(5);
            for (int i = 0; i < 6; i++) {
                context.runOnClient(client -> client.player.setYaw(client.player.getYaw() + 7));
                context.waitTicks(1);
            }
            context.takeScreenshot("v33-motion-turn");
            context.waitTicks(30);
            context.takeScreenshot("v33-motion-still");
            // Gegenstand in der Hand (dritte Person, von vorn)
            world.getServer().runCommand("item replace entity @a weapon.mainhand with air");
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testApply(java.util.List.of("helditem"), java.util.Map.of("helditem.design", "item_scythe"));
                client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
            });
            context.waitTicks(30);
            context.takeScreenshot("v33-helditem-scythe");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("helditem"), java.util.Map.of("helditem.design", "item_blossom")));
            context.waitTicks(20);
            context.takeScreenshot("v33-helditem-blossom");
        }
    }

    private void v31Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "gamerule advance_time false", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 0 20",
                "item replace entity @a armor.head with netherite_helmet", "item replace entity @a armor.chest with netherite_chestplate",
                "item replace entity @a armor.legs with netherite_leggings", "item replace entity @a armor.feet with netherite_boots",
                "item replace entity @a weapon.mainhand with netherite_sword", "give @a totem_of_undying 3",
                "summon husk 0.5 -60 4.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}", "setblock 2 -60 3 poppy", "setblock -1 -60 3 short_grass"}) world.getServer().runCommand(command);
            context.waitTicks(30);
            for (String what : Boolean.getBoolean("wv.v32") ? new String[] {"blockoverlay", "fireaura", "events"} : new String[] {"", "armorhud", "design", "keystrokes", "blockoverlay"}) {
                context.runOnClient(client -> de.whitevisuals.MenuScreen.testShow(what));
                context.waitTicks(30);
                context.takeScreenshot("v31-menu-" + (what.isEmpty() ? "main" : what));
                context.runOnClient(client -> client.setScreen(null));
            }
            if (Boolean.getBoolean("wv.v32")) {
                for (String category : new String[] {"all", "effects"}) {
                    context.runOnClient(client -> {
                        de.whitevisuals.Visuals.testApply(java.util.List.of("fireaura", "armorhud", "keystrokes"), java.util.Map.of("design.menulayout", "mlcards", "fireaura.style", "faclean"));
                        de.whitevisuals.MenuScreen.testCards(category);
                    });
                    context.waitTicks(40);
                    context.takeScreenshot("v32-cards-" + category);
                    context.runOnClient(client -> client.setScreen(null));
                }
                context.waitTicks(20);
                context.takeScreenshot("v32-fireaura-clean");
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(), java.util.Map.of("design.menulayout", "mlcolumns")));
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("armorhud"), java.util.Map.of("armorhud.layout", "islandbar", "armorhud.armorsplit", "on")));
                context.waitTicks(40);
                context.takeScreenshot("v32-armor-toggle-split");
                context.runOnClient(client -> de.whitevisuals.MenuScreen.testShow("armorhud"));
                context.waitTicks(30);
                context.takeScreenshot("v32-menu-armorhud");
                return;
            }
            for (String layout : new String[] {"islandbar", "islandsplit"}) {
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("armorhud"), java.util.Map.of("armorhud.layout", layout)));
                context.waitTicks(30);
                context.takeScreenshot("v31-armor-" + layout);
            }
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("playerglow"), java.util.Map.of("playerglow.scope", "plmobs")));
            context.waitTicks(20);
            context.takeScreenshot("v31-mob-outline");
            for (String look : new String[] {"-33.7 20", "18.4 22.5"}) { // Blick auf Mohn, dann auf Gras
                world.getServer().runCommand("tp @p 0.5 -60 0.5 " + look);
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("blockoverlay"), java.util.Map.of("blockoverlay.style", "glass")));
                context.waitTicks(15);
                context.takeScreenshot("v31-overlay-" + (look.startsWith("-") ? "poppy" : "grass"));
            }
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("armorfx"), java.util.Map.of("armorfx.style", "energy")));
            context.waitTicks(20);
            context.takeScreenshot("v31-armorfx");
        }
    }

    private void v28Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 18000", "gamerule advance_time false", "gamerule spawn_mobs false", "tp @a 0.5 -60 0.5 0 0"}) world.getServer().runCommand(command);
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            for (String style : Boolean.getBoolean("wv.v30") ? new String[] {"halolight", "vortex", "wisps", "feathers", "pulse"} : new String[] {"aetheris", "starcrown", "comets", "constellation"}) {
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("aura"), java.util.Map.of("aura.style", style, "aura.color", "#b49cff", "aura.color2", "#ffffff")));
                context.waitTicks(30);
                context.takeScreenshot("v28-aura-" + style);
            }
            if (Boolean.getBoolean("wv.v30")) { // neue Welt-Partikel
                context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
                world.getServer().runCommand("tp @a 0.5 -60 0.5 0 -25");
                for (String style : new String[] {"souls", "lanterns", "meteors"}) {
                    context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("worldparticles"), java.util.Map.of("worldparticles.style", style)));
                    context.waitTicks(80);
                    context.takeScreenshot("v30-particles-" + style);
                }
                return;
            }
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("menuwaves"), java.util.Map.of()));
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
            context.waitForScreen(MenuScreen.class);
            context.waitTicks(30);
            context.takeScreenshot("v28-menu-waves");
        }
    }

    /**
     * Wirkt jedes Modul? Je Modul ein Bild aus und an (Cosmetics in der Außenansicht), dazu ein zweites „aus“ als Rauschen.
     * Ausgabe: MODCHECK <id> <geändert> <Rauschen>; geändert = Anteil Pixel mit deutlicher Abweichung.
     */
    private void modCheck(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(960, 540);
        context.runOnClient(client -> client.options.getEnableVsync().setValue(false));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamemode survival @a", "time set 6000", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
                "tp @a 0.5 -60 0.5 0 5", "fill -8 -60 -8 8 -55 8 air", "fill -6 -60 6 6 -57 6 bricks",
                "item replace entity @a weapon.mainhand with diamond_sword", "item replace entity @a weapon.offhand with totem_of_undying",
                "item replace entity @a armor.chest with diamond_chestplate", "effect give @a speed 2000 0 true",
                "summon husk 0.5 -60 3.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}", "summon item 2 -60 2 {Item:{id:\"minecraft:diamond\",count:3},PickupDelay:32767}"})
                world.getServer().runCommand(command);
            context.waitTicks(40);
            context.runOnClient(client -> {
                for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testTarget(e);
            });
            java.util.List<String> ids = context.computeOnClient(client -> de.whitevisuals.Visuals.testCases().stream().filter(c -> c[1].isEmpty()).map(c -> c[0]).toList());
            for (String id : ids) {
                if (id.equals("layout")) continue;
                boolean third = context.computeOnClient(client -> "cosmetics".equals(de.whitevisuals.Visuals.testHome(id)));
                context.runOnClient(client -> client.options.setPerspective(third ? net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT : net.minecraft.client.option.Perspective.FIRST_PERSON));
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(), java.util.Map.of()));
                context.waitTicks(12);
                java.nio.file.Path off1 = context.takeScreenshot("m-" + id + "-a");
                context.waitTicks(3);
                java.nio.file.Path off2 = context.takeScreenshot("m-" + id + "-b");
                context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of(id), java.util.Map.of()));
                context.waitTicks(25);
                java.nio.file.Path on = context.takeScreenshot("m-" + id + "-on");
                System.out.println(String.format(java.util.Locale.ROOT, "MODCHECK %s %.4f %.4f", id, changed(off1, on), changed(off1, off2)));
                try {
                    java.nio.file.Files.deleteIfExists(off2);
                } catch (java.io.IOException ignored) {
                }
            }
        }
    }

    /** Anteil der Pixel, die sich deutlich unterscheiden (Summe RGB-Abstand über 60) */
    private static double changed(java.nio.file.Path a, java.nio.file.Path b) {
        try {
            java.awt.image.BufferedImage x = javax.imageio.ImageIO.read(a.toFile()), y = javax.imageio.ImageIO.read(b.toFile());
            int w = Math.min(x.getWidth(), y.getWidth()), h = Math.min(x.getHeight(), y.getHeight()), diff = 0;
            for (int j = 0; j < h; j += 2) for (int i = 0; i < w; i += 2) {
                int p = x.getRGB(i, j), q = y.getRGB(i, j);
                int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
                if (d > 60) diff++;
            }
            return diff / (double) ((w / 2) * (h / 2));
        } catch (Exception error) {
            return -1;
        }
    }

    /** Feuer-Aura der Hand: still, beim Drehen nach rechts und links, hoch eingestellt */
    private void fireShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"gamerule spawn_mobs false", "gamerule advance_time false", "item replace entity @a weapon.offhand with shield",
                "item replace entity @a hotbar.0 with netherite_sword", "tp @a 0.5 -60 0.5 0 -5"}) world.getServer().runCommand(command);
            for (String[] look : new String[][] {{"18000", "#ff7a2a\",\"fireaura.color2\":\"#ffd27a", "55"}, {"18000", "#8fc4ff\",\"fireaura.color2\":\"#ffffff", "55"},
                {"6000", "#ff7a2a\",\"fireaura.color2\":\"#ffd27a", "55"}, {"18000", "#ff7a2a\",\"fireaura.color2\":\"#ffd27a", "100"}}) {
                world.getServer().runCommand("time set " + look[0]);
                config("\"fireaura\"", "\"fireaura.color\":\"" + look[1] + "\",\"fireaura.height\":\"" + look[2] + "\"");
                context.waitTicks(40);
                context.takeScreenshot("v27-fire-" + look[0] + "-" + look[1].substring(1, 4) + "-" + look[2]);
            }
            for (int dir : new int[] {1, -1}) { // Kamera dreht schnell: die Flammen bleiben zurück
                for (int i = 0; i < 6; i++) {
                    context.runOnClient(client -> client.player.setYaw(client.player.getYaw() + dir * 9));
                    context.waitTick();
                }
                context.takeScreenshot("v27-fire-turn" + (dir > 0 ? "right" : "left"));
                context.waitTicks(30);
            }
        }
    }

    /** Hand-Editor und Rechtsklick-Fenster im HUD-Editor */
    private void v26Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getGuiScale().setValue(3);
            client.onResolutionChanged();
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 13500", "gamerule spawn_mobs false", "gamerule advance_time false", "item replace entity @a weapon.offhand with shield", "item replace entity @a hotbar.0 with netherite_sword",
                "effect give @a speed 900 1", "tp @a 0.5 -60 0.5 0 0"}) world.getServer().runCommand(command);
            config("\"island\",\"watermark\",\"targethud\",\"potions\",\"keystrokes\",\"outline\"", "\"design.accent\":\"#8fc4ff\",\"design.menufps\":\"60\"");
            context.waitTicks(40);
            // aus dem Chat: Rechtsklick auf die linke Spalte
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ChatScreen("", false)));
            context.waitTicks(5);
            double[] at = context.computeOnClient(client -> de.whitevisuals.Visuals.testBox("column"));
            context.getInput().setCursorPos(at[0] * 3, at[1] * 3);
            context.waitTick();
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            context.waitTicks(10);
            context.takeScreenshot("v26-chat-popup");
            int fps = context.computeOnClient(client -> de.whitevisuals.Visuals.menuFps());
            if (fps != 60) throw new AssertionError("FPS-Grenze " + fps);
            context.getInput().setCursorPos(1000, 800);
            context.waitTick();
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitTicks(2);
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            context.waitTicks(10);
            context.takeScreenshot("v26-all");
            // Ziehen im offenen Chat verschiebt die Anzeige, der Chat bleibt offen
            context.getInput().setCursorPos(1000, 800);
            context.waitTick();
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitTicks(2);
            double[] grab = context.computeOnClient(client -> de.whitevisuals.Visuals.testBox("keystrokes"));
            drag(context, grab[0] * 3, grab[1] * 3, grab[0] * 3 - 150, grab[1] * 3 - 90);
            context.waitTicks(3);
            double[] moved = context.computeOnClient(client -> de.whitevisuals.Visuals.testBox("keystrokes"));
            if (grab[0] - moved[0] < 40 || grab[1] - moved[1] < 20) throw new AssertionError("Chat: Ziehen verschiebt die Anzeige nicht: " + moved[0] + " " + moved[1]);
            if (!context.computeOnClient(client -> client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)) throw new AssertionError("Chat ist nach dem Ziehen zu");
            context.runOnClient(client -> client.currentScreen.close());
            config("\"island\",\"watermark\",\"potions\",\"keystrokes\"", "\"layout.column.backdrop\":\"off\",\"layout.keystrokes.backdrop\":\"off\"");
            context.waitTicks(40);
            context.takeScreenshot("v26-bare");
        }
    }

    private static void drag(ClientGameTestContext context, double fromX, double fromY, double toX, double toY) {
        context.getInput().setCursorPos(fromX, fromY);
        context.waitTick();
        context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTick();
        for (int i = 1; i <= 5; i++) {
            context.getInput().setCursorPos(fromX + (toX - fromX) * i / 5, fromY + (toY - fromY) * i / 5);
            context.waitTick();
        }
        context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(8);
    }

    private void v25Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.waitTicks(30);
        context.takeScreenshot("v25-title");
        int place = 1508; // Symbole oben rechts, bei GUI-Größe 4 am Startbildschirm
        context.runOnClient(client -> {
            client.options.getGuiScale().setValue(3);
            client.onResolutionChanged();
        });
        context.waitTicks(10);
        for (String scene : new String[] {"mbspring", "mbsummer", "mbautumn", "mbwinter", "mbaurora"}) {
            context.getInput().setCursorPos(1612 + (place - 1508) * 3 / 4, 57);
            context.waitTicks(3);
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitTicks(60);
            context.takeScreenshot("v25-title-" + scene);
            place += 80;
        }
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "gamemode survival @a", "gamerule spawn_mobs false", "kill @e[type=!player]", "tp @a 0.5 -60 0.5 0 12",
                "effect give @a minecraft:speed 900 1", "effect give @a minecraft:poison 900 0", "effect give @a minecraft:resistance 900 4 true",
                "item replace entity @a weapon.offhand with minecraft:totem_of_undying", "item replace entity @a hotbar.0 with minecraft:netherite_sword[enchantments={sharpness:5,looting:3}]", "item replace entity @a armor.head with minecraft:netherite_helmet[damage=100]",
                "summon minecraft:zombie 0.5 -60 3.6 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],equipment:{head:{id:\"minecraft:iron_helmet\",count:1},mainhand:{id:\"minecraft:iron_sword\",count:1}}}"}) world.getServer().runCommand(command);
            context.runOnClient(client -> {
                for (int[] at : new int[][] {{-14, 12}, {15, 9}, {-9, -16}, {22, -30}}) de.whitevisuals.Visuals.testWaypoint(new net.minecraft.util.math.Vec3d(at[0], -60, at[1]));
            });
            // Aura in der Hand, Glaswürfel und Nacht
            world.getServer().runCommand("tp @a 0.5 -60 0.5 180 -8");
            for (String time : new String[] {"6000", "18000"}) {
                world.getServer().runCommand("time set " + time);
                for (String style : new String[] {"#8fc4ff\",\"fireaura.color2\":\"#ffffff", "#ff7a2a\",\"fireaura.color2\":\"#ffd27a"}) {
                    config("\"fireaura\"", "\"fireaura.color\":\"#ff0000\"");
                    context.waitTicks(40); // ein Speichern aus dem Hauptmenü abwarten
                    config("\"fireaura\",\"worldparticles\",\"cubefield\"", "\"fireaura.color\":\"" + style + "\",\"worldparticles.style\":\"cubes\"");
                    context.waitTicks(style.startsWith("#8f") ? 160 : 40);
                    context.takeScreenshot("v25-aura-" + time + "-" + style.substring(1, 4));
                }
            }
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 0 12");
            for (int gui : Boolean.getBoolean("wv.onlymenu") ? new int[] {3} : new int[] {1, 2, 3}) {
                context.runOnClient(client -> {
                    client.options.getGuiScale().setValue(gui);
                    client.onResolutionChanged();
                });
                for (String style : new String[] {"hudclean", "hudclassic"}) {
                    config("\"island\",\"watermark\",\"waypoints\",\"targethud\",\"armorhud\",\"potions\",\"totems\",\"enchants\",\"playtime\",\"hotkeys\",\"notifications\",\"cps\",\"keystrokes\"", "\"design.accent\":\"#8fc4ff\",\"zoom.key\":\"67\",\"design.hudstyle\":\"" + style + "\"");
                    context.waitTicks(30);
                    context.runOnClient(client -> {
                        for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity) de.whitevisuals.Visuals.testTarget(e);
                        de.whitevisuals.Visuals.testToggle("sky", true);
                        de.whitevisuals.Visuals.testToggle("zoom", false);
                    });
                    context.waitTicks(12);
                    context.takeScreenshot("v25-" + style + "-" + gui);
                }
                for (String layout : new String[] {"columns"}) {
                    config("\"menuwaves\",\"island\",\"blockoverlay\",\"hiteffect\",\"targethud\",\"zoom\",\"capes\"", "\"design.accent\":\"#8fc4ff\"");
                    context.waitTicks(25);
                    context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
                    context.waitForScreen(MenuScreen.class);
                    context.getInput().setCursorPos(700, 478);
                    context.waitTicks(25);
                    context.takeScreenshot("v25-menu-" + layout + "-" + gui);
                    if (gui == 3) for (int[] at : new int[][] {{1304, 0}, {621, 1}, {661, 2}}) { // Zahnrad, Configs, Design
                        context.getInput().setCursorPos(at[0], 883);
                        context.waitTicks(3);
                        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                        context.waitTicks(20);
                        context.takeScreenshot("v25-dock-" + at[1]);
                        context.getInput().setCursorPos(at[1] == 0 ? 1304 : 960, at[1] == 0 ? 883 : 60);
                        context.waitTicks(3);
                        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                        context.waitTicks(15);
                    }
                    context.getInput().setCursorPos(700, 478);
                    context.waitTicks(5);
                    if (layout.equals("columns")) {
                        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                        context.waitTicks(20);
                        context.takeScreenshot("v25-detail-" + gui);
                    }
                    context.runOnClient(client -> client.setScreen(null));
                    context.waitTicks(8);
                }
            }
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.GameMenuScreen(true)));
            context.waitTicks(20);
            context.takeScreenshot("v25-pause");
            context.runOnClient(client -> client.setScreen(null));
        }
        context.getInput().resizeWindow(854, 480);
    }

    private void v24Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getGuiScale().setValue(3);
            client.options.getEnableVsync().setValue(false);
            client.onResolutionChanged();
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "gamemode survival @a", "effect give @a minecraft:resistance 900 4 true", "gamerule spawn_mobs false", "kill @e[type=!player]",
                "fill -9 -61 -9 9 -61 12 minecraft:stone", "setblock 0 -60 3 minecraft:stone", "tp @a 0.5 -60 0.5 0 25",
                "item replace entity @a weapon.offhand with minecraft:totem_of_undying", "item replace entity @a hotbar.0 with minecraft:netherite_sword",
                "item replace entity @a armor.head with minecraft:netherite_helmet[damage=100]", "item replace entity @a armor.chest with minecraft:netherite_chestplate[damage=300]",
                "item replace entity @a armor.legs with minecraft:netherite_leggings", "item replace entity @a armor.feet with minecraft:netherite_boots[damage=350]"}) world.getServer().runCommand(command);
            context.waitTicks(60);
            for (String style : new String[] {"boaurora", "boveins", "bostripes", "bogrid", "bofill"}) {
                config("\"blockoverlay\"", "\"design.accent\":\"#8fc4ff\",\"blockoverlay.style\":\"" + style + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v24-block-" + style);
            }
            config("\"outline\"", "\"outline.mode\":\"hasmoke\",\"outline.color\":\"#7fb0ff\",\"outline.color2\":\"#d8e8ff\",\"outline.width\":\"2\",\"outline.glow\":\"85\"");
            for (int i = 0; i < 3; i++) {
                context.waitTicks(17);
                context.takeScreenshot("v24-smoke-" + i);
            }
            // HUDs: beide Stile, dazu Ziel und Schilder
            world.getServer().runCommand("setblock 0 -60 3 minecraft:air");
            world.getServer().runCommand("summon minecraft:zombie 0.5 -60 3.6 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],equipment:{head:{id:\"minecraft:iron_helmet\",count:1},mainhand:{id:\"minecraft:iron_sword\",count:1}}}");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 0 12");
            context.waitTicks(30);
            for (String style : new String[] {"hudclean", "hudclassic"}) {
                config("\"island\",\"targethud\",\"armorhud\",\"hotkeys\",\"notifications\",\"cps\",\"keystrokes\",\"crosshair\"", "\"design.accent\":\"#8fc4ff\",\"armorhud.layout\":\"ahclean\",\"design.hudstyle\":\"" + style + "\"");
                context.waitTicks(20);
                context.runOnClient(client -> {
                    for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity) de.whitevisuals.Visuals.testTarget(e);
                });
                context.waitTicks(12);
                context.takeScreenshot("v24-hud-" + style);
            }
            config("\"hiteffect\"", "\"hiteffect.color\":\"#8fc4ff\"");
            context.waitTicks(30);
            context.runOnClient(client -> {
                for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity) de.whitevisuals.Visuals.testHit(e);
            });
            for (int i = 0; i < 5; i++) {
                context.waitTicks(i == 0 ? 2 : 4);
                context.takeScreenshot("v24-hit-" + i);
            }
            world.getServer().runCommand("kill @e[type=zombie]");
            // Sternenstaub beim Gehen, Glasfalter, Frost
            config("\"stardust\"", "\"design.accent\":\"#8fc4ff\",\"stardust.amount\":\"30\"");
            world.getServer().runCommand("tp @a 0.5 -60 -7 0 35");
            context.waitTicks(5);
            context.getInput().holdKey(options -> options.backKey);
            context.waitTicks(40);
            context.takeScreenshot("v24-dust");
            context.getInput().releaseKey(options -> options.backKey);
            config("\"butterflies\",\"worldparticles\"", "\"butterflies.style\":\"bfglass\",\"butterflies.color\":\"#9fdcff\",\"butterflies.density\":\"45\",\"butterflies.radius\":\"8\",\"worldparticles.style\":\"wpfrost\",\"worldparticles.color\":\"#8fb8ff\"");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 0 5");
            context.waitTicks(140);
            context.takeScreenshot("v24-butterflies");
            // Himmel: Saturn liegt bei Azimut 120, Höhe 30 (Blick: Yaw 30, Pitch −30)
            world.getServer().runCommand("tp @a 0.5 -60 0.5 30 -30");
            for (String sky : new String[] {"saturn\",\"sky.time\":\"night", "saturn\",\"sky.time\":\"day", "skglass\",\"sky.time\":\"day", "skglass\",\"sky.time\":\"night"}) {
                config("\"sky\"", "\"sky.preset\":\"" + sky + "\"");
                context.waitTicks(60);
                context.takeScreenshot("v24-sky-" + sky.replaceAll("[^a-z]+", "-"));
            }
            // Config „Kristall“ als Ganzes, dazu die Bildrate ohne und mit ihr
            context.runOnClient(client -> client.options.getMaxFps().setValue(260));
            world.getServer().runCommand("summon minecraft:zombie 0.5 -60 3.6 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]}");
            world.getServer().runCommand("setblock -1 -60 3 minecraft:stone");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 28 18");
            configRoot = "\"fog2\":true,\"plus\":true,\"guard\":true,";
            for (boolean full : new boolean[] {false, true, false, true}) {
                if (full) try {
                    Path folder = FabricLoader.getInstance().getGameDir().resolve("whitevisuals");
                    Files.writeString(folder.resolve("config.json"), Files.readString(folder.resolve("configs/cfg-Kristall.json")));
                    Files.setLastModifiedTime(folder.resolve("config.json"), FileTime.fromMillis(System.currentTimeMillis() + ++writes));
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                } else config("", "");
                context.waitTicks(130);
                context.runOnClient(client -> System.out.println("WVFPS " + (full ? "Kristall " : "leer ") + client.getCurrentFps()));
            }
            context.runOnClient(client -> {
                for (net.minecraft.entity.Entity e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity) {
                    de.whitevisuals.Visuals.testTarget(e);
                    de.whitevisuals.Visuals.testHit(e);
                }
            });
            context.waitTicks(4);
            context.takeScreenshot("v24-kristall");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 0 -12");
            context.waitTicks(30);
            context.takeScreenshot("v24-kristall-sky");
            world.getServer().runCommand("tp @a 0.5 -60 0.5 0 8");
            for (String wave : new String[] {"mwarcs", "mwsilk", "mwboth"}) {
                config("\"menuwaves\",\"island\",\"blockoverlay\",\"hiteffect\"", "\"design.accent\":\"#8fc4ff\",\"menuwaves.wavestyle\":\"" + wave + "\",\"design.layout\":\"" + (wave.equals("mwsilk") ? "classic" : "panels") + "\"");
                context.waitTicks(15);
                context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
                context.waitForScreen(MenuScreen.class);
                context.getInput().setCursorPos(845, 478);
                context.waitTicks(20);
                context.takeScreenshot("v24-menu-" + wave);
                context.runOnClient(client -> client.setScreen(null));
                context.waitTicks(8);
            }
        }
        context.getInput().resizeWindow(854, 480);
    }

    /** Nachladen am Fadenkreuz, neue Schwert-Designs, neue Wurf-Spuren, Partikel an der Handspur */
    /** 0.4.16: Better Minecraft, Verzauberungs-Symbole, Hand-Aura, Block-Muster, Elytra-Spuren, RW Helper, Menügröße */
    private void v23Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getGuiScale().setValue(3);
            client.onResolutionChanged();
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "gamemode creative @a", "fill -6 -60 6 6 -55 6 minecraft:oak_planks", "fill -3 -60 5 3 -58 5 minecraft:cherry_log",
                "setblock -2 -60 3 minecraft:grass_block", "setblock 0 -60 3 minecraft:stone", "setblock 3 -60 4 minecraft:blue_wool", "tp @a 0.5 -60 0.5 0 22",
                "item replace entity @a weapon.offhand with minecraft:totem_of_undying",
                "item replace entity @a hotbar.0 with minecraft:diamond_pickaxe[custom_name='\"Mags Number 1\"',enchantments={silk_touch:1,efficiency:5,unbreaking:3,mending:1}]",
                "item replace entity @a hotbar.1 with minecraft:netherite_sword[enchantments={sharpness:5,fire_aspect:2,looting:3,sweeping_edge:3,knockback:1,vanishing_curse:1}]"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            configRoot = "\"fog2\":true,\"plus\":true,";
            for (String look : new String[] {"off", "natural", "bmrich", "bmwarm", "bmcold", "cinema"}) {
                config(look.equals("off") ? "" : "\"betterminecraft\"", look.equals("off") ? "" : "\"betterminecraft.bmlook\":\"" + look + "\"");
                context.waitTicks(30);
                context.takeScreenshot("v23-better-" + look);
            }
            for (String style : new String[] {"bowaves", "boripple", "boplasma", "boliquid", "bohex", "borunes", "bogalaxy"}) {
                config("\"blockoverlay\"", "\"blockoverlay.style\":\"" + style + "\",\"blockoverlay.color\":\"#4d7bff\",\"blockoverlay.color2\":\"#ff9ad5\",\"blockoverlay.opacity\":\"45\"");
                context.waitTicks(35);
                context.takeScreenshot("v23-block-" + style);
            }
            config("\"enchants\",\"handaura\"", "\"handaura.amount\":\"18\"");
            context.waitTicks(25);
            for (int slot : new int[] {1, 0}) {
                context.runOnClient(client -> client.player.getInventory().setSelectedSlot(slot));
                context.waitTicks(15);
                context.takeScreenshot("v23-enchant-" + slot);
            }
            for (String style : new String[] {"stars", "hearts", "embers", "orbit"}) {
                config("\"handaura\"", "\"handaura.which\":\"haboth\",\"handaura.color\":\"#ff9ad5\",\"handaura.color2\":\"#8fc4ff\",\"handaura.style\":\"" + style + "\"");
                context.waitTicks(35);
                context.takeScreenshot("v23-aura-" + style);
            }
            // Elytra: seitlich hinter dem Flieger
            for (String command : new String[] {"gamemode survival @a", "effect give @a minecraft:resistance 600 4 true", "item replace entity @a armor.chest with minecraft:elytra"}) world.getServer().runCommand(command);
            context.runOnClient(client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            for (String style : new String[] {"fxrunes", "fxpetals", "fxfeathers", "fxbubbles", "fxnebula"}) {
                config("\"flighttrails\"", "\"flighttrails.elytrastyle\":\"" + style + "\",\"flighttrails.length\":\"40\"");
                world.getServer().runCommand("tp @a 0.5 60 0.5 0 8");
                context.waitTicks(22);
                context.runOnClient(client -> {
                    if (client.player.isGliding()) return; // gleitet noch vom vorigen Bild: ein zweiter Befehl würde es beenden
                    client.player.startGliding();
                    client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(client.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.START_FALL_FLYING));
                    client.player.setVelocity(0, 0.1, 1.1);
                });
                context.waitTicks(24);
                context.takeScreenshot("v23-elytra-" + style);
            }
            context.runOnClient(client -> client.options.setPerspective(Perspective.FIRST_PERSON));
            for (String size : new String[] {"80", "140"}) {
                config("\"menuwaves\"", "\"design.accent\":\"#8fc4ff\",\"design.menusize\":\"" + size + "\"");
                context.waitTicks(25);
                context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
                context.waitForScreen(MenuScreen.class);
                context.runOnClient(client -> ((MenuScreen) client.currentScreen).showDock());
                context.waitTicks(15);
                context.takeScreenshot("v23-menu-" + size);
                context.runOnClient(client -> client.setScreen(null));
                context.waitTicks(8);
            }
        }
        context.getInput().resizeWindow(854, 480);
    }

    /** 0.4.15: Account Manager und Himmel mit den Einstellungen eines Spielers (Russisch, GUI 3, Full HD), Menü-Leiste, Haltung der Waffe */
    private void v22Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.getGuiScale().setValue(3);
            client.onResolutionChanged();
            client.options.language = "ru_ru";
            client.getLanguageManager().setLanguage("ru_ru");
            client.reloadResources();
        });
        context.waitTicks(80);
        context.runOnClient(client -> client.setScreen(new de.whitevisuals.OfflineAccountsScreen(client.currentScreen)));
        context.waitTicks(30);
        context.takeScreenshot("v22-accounts");
        context.getInput().pressKey(GLFW.GLFW_KEY_LEFT);
        context.waitTicks(15);
        context.takeScreenshot("v22-accounts-add");
        context.runOnClient(client -> client.setScreen(new TitleScreen()));
        context.waitTicks(5);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "tp @a 0 -60 0 60 -8"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            for (String[] sky : new String[][] {{"black", "\"sky.color\":\"#000000\",\"sky.time\":\"server\""}, {"default", ""},
                {"day", "\"sky.color\":\"#3a7bd5\",\"sky.time\":\"day\",\"sky.preset\":\"none\""}, {"aurora", "\"sky.preset\":\"aurora\""}}) {
                configRoot = "\"fog2\":true,"; // neue Datei: Himmel ohne Nebel-Modul
                config("\"sky\"", sky[1]);
                context.waitTicks(70);
                context.takeScreenshot("v22-sky-" + sky[0]);
            }
            for (String command : new String[] {"time set 6000", "tp @a 0 -60 0 60 5", "item replace entity @a weapon.mainhand with minecraft:netherite_sword"}) world.getServer().runCommand(command);
            for (String pose : new String[] {"posegame", "poseclean", "poselow", "poseclose", "poseside", "posetilt"}) {
                config("\"swing\"", "\"swing.style\":\"cleancut\",\"swing.pose\":\"" + pose + "\"");
                context.waitTicks(35);
                context.takeScreenshot("v22-" + pose);
            }
            for (String[] look : new String[][] {{"#8fc4ff", "off"}, {"#ff9ccf", "on"}}) {
                config("\"menuwaves\",\"swing\",\"sky\",\"hat\",\"zoom\"", "\"design.accent\":\"" + look[0] + "\",\"design.glassmode\":\"" + look[1] + "\"");
                context.waitTicks(25);
                context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
                context.waitForScreen(MenuScreen.class);
                context.waitTicks(15);
                context.takeScreenshot("v22-menu-" + look[1]);
                context.runOnClient(client -> ((MenuScreen) client.currentScreen).showDock());
                context.waitTicks(8);
                context.takeScreenshot("v22-dock-" + look[1]);
                context.runOnClient(client -> ((MenuScreen) client.currentScreen).edit("swing"));
                context.waitTicks(10);
                context.takeScreenshot("v22-options-" + look[1]);
                context.runOnClient(client -> client.setScreen(null));
                context.waitTicks(10);
            }
        }
        context.getInput().resizeWindow(854, 480);
    }

    /** 0.4.15: Island in einer Zeile, Tränke, An/Aus, Rüstung als Island, Verzauberungs-Zeichen, Ping, neue Emotes, Menü in Glas */
    private void v21Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "tp @a 0 -60 0 0 10",
                "item replace entity @a armor.head with minecraft:diamond_helmet", "item replace entity @a armor.chest with minecraft:netherite_chestplate",
                "item replace entity @a armor.legs with minecraft:iron_leggings", "item replace entity @a armor.feet with minecraft:golden_boots",
                "give @a minecraft:totem_of_undying 3", "effect give @a minecraft:speed 120 1", "effect give @a minecraft:strength 40 0", "effect give @a minecraft:poison 20 0",
                "item replace entity @a weapon.mainhand with minecraft:diamond_sword[enchantments={sharpness:5,unbreaking:3,looting:2,fire_aspect:2}]"}) world.getServer().runCommand(command);
            context.waitTicks(30);
            String hud = "\"island\",\"potions\",\"armorhud\",\"enchants\",\"notifications\",\"waypoints\"";
            config(hud, "\"island.rows\":\"onerow\",\"island.istps\":\"off\",\"armorhud.layout\":\"islandbar\",\"enchants.mode\":\"ensigns\"");
            context.waitTicks(25);
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(1));
            context.waitTicks(3);
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0)); // Wechsel aufs Schwert: Zeichen erscheinen
            context.waitTicks(8);
            context.runOnClient(client -> {
                de.whitevisuals.Hud.toggled("zoom", true);
                de.whitevisuals.Hud.toggled("fullbright", false);
            });
            context.waitTicks(12);
            context.takeScreenshot("v21-hud");
            world.getServer().runCommand("effect clear @a"); // Trank-Partikel vor der Kamera und Giftschaden (bricht Emotes ab) stören die Bilder
            config("\"waypoints\"", "");
            context.waitTicks(25);
            context.takeScreenshot("v21-before-ping");
            context.runOnClient(client -> de.whitevisuals.Visuals.testQuick(client.player.getEyePos().add(client.player.getRotationVec(1f).multiply(6)).add(0, -1.2, 0)));
            context.waitTicks(10);
            context.takeScreenshot("v21-ping");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            context.waitTicks(5);
            context.takeScreenshot("v21-ping-third");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            context.waitTicks(130); // Ping abgelaufen
            for (String[] look : new String[][] {{"on", "groups", "#4fe3ff", "#062a3a"}, {"off", "classic", "#ff9ccf", "#2a0a1c"}}) {
                config("\"menuwaves\"", "\"design.glassmode\":\"" + look[0] + "\",\"design.layout\":\"" + look[1] + "\",\"design.accent\":\"" + look[2]
                    + "\",\"design.glasscolor\":\"" + look[3] + "\"");
                context.waitTicks(25);
                context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
                context.waitForScreen(MenuScreen.class);
                context.waitTicks(15);
                context.takeScreenshot("v21-menu-" + look[1]);
                context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
                context.waitTicks(10);
            }
        }
    }

    /** Motion Blur: Kamera gleichmäßig drehen, fotografieren und die Bildrate mit und ohne vergleichen */
    private void motionShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "tp @a 0 -55 0 0 10",
                "fill 3 -60 -8 -3 -54 -8 minecraft:white_wool", "fill -1 -59 -8 1 -55 -8 minecraft:black_wool"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            for (String mode : new String[] {"off", "30", "60", "90"}) {
                config(mode.equals("off") ? "" : "\"motionblur\"", mode.equals("off") ? "" : "\"motionblur.strength\":\"" + mode + "\"");
                context.waitTicks(25);
                int[] fps = new int[1];
                for (int i = 0; i < 40; i++) {
                    context.runOnClient(client -> client.player.setYaw(client.player.getYaw() + 2.5f));
                    context.waitTick();
                    if (i == 30) context.takeScreenshot("motion-" + mode);
                    if (i == 39) context.runOnClient(client -> fps[0] = client.getCurrentFps());
                }
                System.out.println("WV-MOTION " + mode + " fps=" + fps[0]);
                context.runOnClient(client -> client.player.setYaw(0));
                context.waitTicks(10);
            }
        }
    }

    /** Chunk-Animation: alle Chunks neu laden, dann mitten im Einfahren und danach fotografieren */
    private void chunkShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : new String[] {"time set 6000", "weather clear", "tp @a 0 -55 0 45 20"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            context.takeScreenshot("chunks-before");
            for (String style : new String[] {"fromtop", "frombottom", "mixed"}) {
                config("\"chunkanim\"", "\"chunkanim.style\":\"" + style + "\",\"chunkanim.duration\":\"3000\",\"chunkanim.height\":\"40\"");
                context.waitTicks(25);
                context.runOnClient(client -> client.worldRenderer.reload());
                context.waitTicks(12);
                context.takeScreenshot("chunks-" + style + "-mid");
                context.waitTicks(70);
                context.takeScreenshot("chunks-" + style + "-end");
            }
        }
    }

    private void render0910(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : java.util.List.of("gamerule spawn_mobs false", "time set 6000", "weather clear",
                    "tp @a 0.5 -60 0.5 0 3", "fill -16 -62 -16 16 -61 16 smooth_stone",
                    "fill 3 -60 13 9 -55 14 stone", "fill -10 -60 11 -4 -56 12 andesite",
                    "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                    "item replace entity @a weapon.offhand with minecraft:totem_of_undying")) world.getServer().runCommand(command);
            context.waitTicks(16);
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("holdmyitems"), java.util.Map.of()));
            context.waitTicks(8);
            context.takeScreenshot("render0910-baseline");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("holdmyitems", "fireaura"), java.util.Map.of(
                    "fireaura.style", "fireveil", "fireaura.color", "#70baff")));
            context.waitTicks(15);
            context.takeScreenshot("render0910-idle");
            context.getInput().holdKey(options -> options.forwardKey);
            context.getInput().holdKey(options -> options.rightKey);
            context.waitTicks(10);
            context.takeScreenshot("render0910-strafe");
            for (int step = 0; step < 3; step++) {
                context.runOnClient(client -> client.player.setYaw(client.player.getYaw() - 13));
                context.waitTick();
            }
            context.takeScreenshot("render0910-turn");
            context.getInput().releaseKey(options -> options.forwardKey);
            context.getInput().releaseKey(options -> options.rightKey);
            context.waitTicks(9);
            context.takeScreenshot("render0910-recover");
        }
    }

    private void render099(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : java.util.List.of("gamerule spawn_mobs false", "time set 14000",
                    "weather clear", "tp @a 0.5 -60 0.5 0 -7", "fill -16 -62 -16 16 -61 16 deepslate_tiles",
                    "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                    "item replace entity @a weapon.offhand with minecraft:totem_of_undying")) world.getServer().runCommand(command);
            context.waitTicks(16);
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("sky","worldparticles","holdmyitems","fireaura"), java.util.Map.of(
                    "sky.preset", "magnetstorm", "sky.fade", "0", "worldparticles.style", "polardrift",
                    "worldparticles.amount", "100", "worldparticles.size", "165",
                    "fireaura.style", "fireveil")));
            context.waitTicks(65);
            context.runOnClient(client -> {
                if (!"fluidslash".equals(de.whitevisuals.Visuals.swingStyle())) throw new IllegalStateException("Flow did not select the fluid strike");
            });
            context.takeScreenshot("render099-idle");
            context.getInput().holdKey(options -> options.forwardKey);
            context.waitTicks(9);
            context.takeScreenshot("render099-walk");
            context.runOnClient(client -> client.player.setYaw(client.player.getYaw() - 24));
            context.waitTicks(2);
            context.takeScreenshot("render099-turn");
            context.getInput().releaseKey(options -> options.forwardKey);
            try {
                for (float swing : new float[] {0.15f, 0.24f, 0.45f, 0.72f}) {
                    context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = swing);
                    context.takeScreenshot("render099-swing-" + Math.round(swing * 100));
                }
            } finally {
                context.runOnClient(client -> de.whitevisuals.Visuals.testSwing = -1);
            }
        }
    }

    private void render097(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String command : java.util.List.of("gamerule spawn_mobs false", "time set 12900",
                    "weather clear", "tp @a 0.5 -60 0.5 0 0", "fill -16 -62 -16 16 -61 16 deepslate_tiles",
                    "summon husk 0.5 -60 4 {NoAI:1b,PersistenceRequired:1b}")) world.getServer().runCommand(command);
            context.waitTicks(16);
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testApply(java.util.List.of("targetfx"), java.util.Map.of("targetfx.mode", "crystalrelay"));
                for (var entity : client.world.getEntities()) if (entity instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testTarget(entity);
            });
            context.waitTicks(6);
            context.takeScreenshot("render097-crystalrelay");
            context.runOnClient(client -> {
                de.whitevisuals.Visuals.testApply(java.util.List.of("hiteffect"), java.util.Map.of("hiteffect.mode", "impactnova", "hiteffect.display", "650"));
                for (var entity : client.world.getEntities()) if (entity instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(entity);
            });
            context.waitTicks(4);
            context.takeScreenshot("render097-impactnova");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("worldparticles"), java.util.Map.of(
                    "worldparticles.style", "lineglyphs", "worldparticles.amount", "100", "worldparticles.size", "180")));
            context.waitTicks(68);
            context.takeScreenshot("render097-lineglyphs");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("butterflies"), java.util.Map.of(
                    "butterflies.style", "bfprismatic", "butterflies.density", "52", "butterflies.size", "180")));
            context.waitTicks(75);
            context.takeScreenshot("render097-prismatic");
            context.runOnClient(client -> de.whitevisuals.Visuals.testApply(java.util.List.of("weather"), java.util.Map.of(
                    "weather.mode", "rain", "weather.custom", "on", "weather.rainlook", "raincomet")));
            world.getServer().runCommand("weather rain");
            context.waitTicks(50);
            context.takeScreenshot("render097-cometrain");
        }
    }

    private void fx3Shots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            for (String command : new String[] {"time set 13500", "weather clear", "tp @a 0 -60 0 0 0", "item replace entity @a weapon.mainhand with minecraft:diamond_sword",
                "item replace entity @a hotbar.1 with minecraft:netherite_axe", "item replace entity @a hotbar.2 with minecraft:diamond_pickaxe",
                "item replace entity @a hotbar.3 with minecraft:iron_shovel", "item replace entity @a hotbar.4 with minecraft:golden_hoe"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            for (String style : new String[] {"ring", "bar", "sides", "dots"}) {
                config("\"crosshair\"", "\"crosshair.reloadstyle\":\"" + style + "\",\"crosshair.reloadsize\":\"14\"");
                context.waitTicks(15);
                context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT); // Schlag ins Leere: Abklingzeit startet
                context.waitTicks(5);
                context.takeScreenshot("fx3-reload-" + style);
            }
            world.getServer().runCommand("time set 6000");
            for (String design : new String[] {"onyx", "venom", "cosmos", "dusk", "synth", "rainbow", "ruby", "azure", "midas", "ivory"}) {
                config("\"swords\"", "\"swords.design\":\"" + design + "\"");
                context.waitTicks(25);
                context.takeScreenshot("fx3-sword-" + design);
            }
            world.getServer().runCommand("time set 13500");
            for (String style : new String[] {"fairy", "flames", "electric", "blizzard", "cosmos", "hearts"}) {
                config("\"flighttrails\"", "\"flighttrails.style\":\"" + style + "\",\"flighttrails.color\":\"#8fc4ff\",\"flighttrails.color2\":\"#ff6fa8\",\"flighttrails.length\":\"40\"");
                context.waitTicks(25);
                for (int y = 0; y < 3; y++) world.getServer().runCommand("summon minecraft:arrow -7 " + (-58.5 + y * 1.2) + " " + (7 + y) + " {Motion:[0.9d,0.25d,0d],pickup:0b}");
                context.waitTicks(9);
                context.takeScreenshot("fx3-trail-" + style);
                world.getServer().runCommand("kill @e[type=arrow]");
                context.waitTicks(20);
            }
            config("\"waypoints\",\"crosshair\"", "");
            context.runOnClient(client -> de.whitevisuals.Visuals.testWaypoint(new net.minecraft.util.math.BlockPos(30, -60, 10)));
            context.waitTicks(30);
            context.takeScreenshot("fx3-waypoint-arrows");
        }
    }

    /** Tiefen-Effekte mit Shaderpack: jeweils ohne und mit Wet World, Fog Glow, Atmosphere */
    private void shaderFxShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, true);
            for (String command : new String[] {"time set 1000", "weather rain", "tp @a 0 -60 0 -60 5"}) world.getServer().runCommand(command);
            context.waitTicks(120);
            String[][] shots = {{"none", ""}, {"wetworld", ""}, {"fogglow", ""}, {"atmosphere", ""}};
            for (String[] shot : shots) {
                config(shot[0].equals("none") ? "" : "\"" + shot[0] + "\"", "\"wetworld.rainonly\":\"off\"");
                context.waitTicks(30);
                context.takeScreenshot("shaderfx-" + shot[0]);
            }
            irisShaders(context, false); // Gegenprobe ohne Shaderpack
            for (String[] shot : shots) {
                config(shot[0].equals("none") ? "" : "\"" + shot[0] + "\"", "\"wetworld.rainonly\":\"off\"");
                context.waitTicks(30);
                context.takeScreenshot("vanillafx-" + shot[0]);
            }
        }
    }

    /** Zieleffekt „Nova“: Kristall-Schwarm in vier Stilen, Wirbel, Lava-Flimmern */
    private void novaShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            for (String command : new String[] {"time set 13500", "weather clear", "tp @a 0 -60 0 0 0",
                "summon minecraft:zombie 0 -60 3.2 {NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Rotation:[180f,0f]}"}) world.getServer().runCommand(command);
            context.waitTicks(40);
            for (String style : new String[] {"neon", "glass", "solid", "shards"}) {
                config("\"targetfx\"", "\"targetfx.mode\":\"nova\",\"targetfx.crystalstyle\":\"" + style + "\"");
                context.waitTicks(5);
                context.runOnClient(client -> client.world.getEntities().forEach(entity -> {
                    if (entity instanceof net.minecraft.entity.mob.ZombieEntity) client.interactionManager.attackEntity(client.player, entity);
                }));
                context.waitTicks(30);
                context.takeScreenshot("nova-" + style);
            }
            // Wirbel nur beim Schlag: rot, größer; kurz nach dem Schlag sichtbar, 2 s später weg
            config("\"targetfx\"", "\"targetfx.mode\":\"nova\",\"targetfx.whirl\":\"onhit\",\"targetfx.whirlcolor\":\"#ff3050\",\"targetfx.whirlsize\":\"180\",\"targetfx.crystals\":\"12\"");
            context.waitTicks(5);
            context.runOnClient(client -> client.world.getEntities().forEach(entity -> {
                if (entity instanceof net.minecraft.entity.mob.ZombieEntity) client.interactionManager.attackEntity(client.player, entity);
            }));
            context.waitTicks(3);
            context.takeScreenshot("nova-whirl-hit");
            context.waitTicks(40);
            context.takeScreenshot("nova-whirl-later");
        }
    }

    /** Prüfbilder: Leben sofort nach Schaden, HUD-Kärtchen, Cube Field und Neon-Linien, Flügel, Menü-Namen, ferne Würfel */
    private void optShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            for (String command : new String[] {"gamemode survival @a", "time set 6000", "weather clear", "difficulty easy", "tp @a ~ ~ ~ 30 10",
                "give @a minecraft:totem_of_undying 1", "item replace entity @a weapon.mainhand with minecraft:ender_pearl 16",
                "effect give @a minecraft:absorption 60 1 true"}) world.getServer().runCommand(command);
            config("\"statusbars\",\"totems\",\"itemcounter\",\"watermark\"", "\"statusbars.health\":\"pixel\",\"statusbars.food\":\"pixel\",\"statusbars.emptycolor\":\"#1a2a40\",\"statusbars.absorbcolor\":\"#8fc4ff\"");
            context.waitTicks(60);
            world.getServer().runCommand("damage @p 7 minecraft:generic");
            context.waitTicks(2);
            context.takeScreenshot("opt-hud-after-damage");
            config("\"cubefield\",\"lineglyphs\",\"wings\",\"backpack\"", "\"wings.design\":\"raven\",\"backpack.design\":\"pack_silver\"");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            context.waitTicks(40);
            context.takeScreenshot("opt-cubefield-wings");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            winterConfig("", "\"worldparticles.amount\":\"400\"");
            world.getServer().runCommand("time set 13000");
            context.waitTicks(160);
            context.takeScreenshot("opt-far-cubes");
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(20);
            context.takeScreenshot("opt-menu");
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    /** Config des Spielers für die Website (src/gametest/resources/website-winter-config.json), mit Zusätzen je Bild */
    private void winterConfig(String extraModules, String extraSettings) {
        try (var in = HudGameTest.class.getResourceAsStream("/website-winter-config.json")) {
            var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            StringBuilder modules = new StringBuilder(extraModules);
            for (var m : json.getAsJsonArray("modules")) modules.append(modules.isEmpty() ? "" : ",").append('"').append(m.getAsString()).append('"');
            StringBuilder settings = new StringBuilder(extraSettings);
            for (var e : json.getAsJsonObject("settings").entrySet()) {
                if (extraSettings.contains("\"" + e.getKey() + "\"")) continue; // Zusatz gewinnt
                settings.append(settings.isEmpty() ? "" : ",").append('"').append(e.getKey()).append("\":\"").append(e.getValue().getAsString()).append('"');
            }
            config(modules.toString(), settings.toString());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Website im Winter: Eisstachel-Biom bei Nacht, mit der Config des Spielers; Hero, Menü, Kampf in vier Bildern, Filmstreifen */
    private void winterShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(creator -> creator.setSeed("whitevisuals")).create()) {
            world.getClientWorld().waitForChunksRender();
            int[] spot = new int[2];
            world.getServer().runOnServer(server -> {
                var found = server.getOverworld().locateBiome(b -> b.matchesKey(net.minecraft.world.biome.BiomeKeys.ICE_SPIKES),
                    server.getOverworld().getSpawnPoint().getPos(), 12800, 32, 64);
                if (found != null) {
                    spot[0] = found.getFirst().getX();
                    spot[1] = found.getFirst().getZ();
                }
            });
            for (String command : new String[] {"gamerule announceAdvancements false", "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false",
                "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "difficulty peaceful", "weather clear", "gamemode survival @a", "time set 18000",
                "spreadplayers " + spot[0] + " " + spot[1] + " 0 1 false @a", "effect give @a minecraft:resistance infinite 255 true",
                "effect give @a minecraft:saturation infinite 0 true", "xp add @a 43 levels",
                "item replace entity @a armor.head with minecraft:netherite_helmet[minecraft:enchantments={\"minecraft:protection\":4}]",
                "item replace entity @a armor.chest with minecraft:netherite_chestplate[minecraft:enchantments={\"minecraft:protection\":4}]",
                "item replace entity @a armor.legs with minecraft:netherite_leggings[minecraft:enchantments={\"minecraft:protection\":4}]",
                "item replace entity @a armor.feet with minecraft:netherite_boots[minecraft:enchantments={\"minecraft:protection\":4}]",
                "item replace entity @a weapon.mainhand with minecraft:netherite_sword[minecraft:enchantments={\"minecraft:sharpness\":5}]",
                "item replace entity @a weapon.offhand with minecraft:totem_of_undying",
                "item replace entity @a hotbar.1 with minecraft:netherite_pickaxe", "item replace entity @a hotbar.2 with minecraft:ender_pearl 16",
                "item replace entity @a hotbar.3 with minecraft:golden_apple 24", "item replace entity @a hotbar.4 with minecraft:enchanted_golden_apple 3",
                "item replace entity @a hotbar.5 with minecraft:firework_rocket 64", "item replace entity @a hotbar.6 with minecraft:experience_bottle 64",
                "item replace entity @a hotbar.7 with minecraft:packed_ice 64", "give @a minecraft:totem_of_undying 6"}) world.getServer().runCommand(command);
            context.getInput().resizeWindow(1920, 1080);
            winterConfig("", "");
            context.waitTicks(260);
            // Hero: Blick über die Eisstacheln
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 200 -4");
            context.waitTicks(60);
            context.takeScreenshot("winter-hero");
            // ruhiges Hero-Bild: dieselbe Landschaft ohne HUD und ohne Hand
            context.runOnClient(client -> client.options.hudHidden = true);
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 200 -14");
            context.waitTicks(40);
            context.takeScreenshot("winter-hero-clean");
            context.runOnClient(client -> client.options.hudHidden = false);
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 200 -4");
            // Menü über der Welt
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(30);
            context.takeScreenshot("winter-menu");
            context.runOnClient(client -> client.setScreen(null));
            // Kampf: Zielen, Treffer, Kill
            world.getServer().runCommand("difficulty easy");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
            world.getServer().runCommand("execute at @p run summon minecraft:husk ^ ^ ^3 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]}");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 12");
            context.waitTicks(40);
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e); });
            context.waitTicks(30);
            context.takeScreenshot("winter-story-1-aim");
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e); });
            context.waitTicks(3);
            context.takeScreenshot("winter-story-2-hit");
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity husk) de.whitevisuals.Visuals.testKill(husk); });
            world.getServer().runCommand("kill @e[type=husk]");
            world.getServer().runCommand("difficulty peaceful");
            context.waitTicks(8);
            context.takeScreenshot("winter-story-3-kill");
            context.waitTicks(80);
            // Danach: die eigene Figur von vorn mit Flügeln, Aura, Hut und Rucksack
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 200 10");
            context.waitTicks(80);
            context.takeScreenshot("winter-story-4-after");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            // Filmstreifen
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(client.player)));
            context.waitTicks(30);
            context.takeScreenshot("winter-film-inventory");
            context.runOnClient(client -> client.setScreen(null));
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 120 60");
            context.waitTicks(40);
            context.takeScreenshot("winter-film-outline");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 60 -12");
            winterConfig("\"butterflies\"", "\"butterflies.style\":\"void\",\"butterflies.density\":\"80\",\"butterflies.size\":\"150\",\"butterflies.radius\":\"8\"");
            context.waitTicks(160);
            context.takeScreenshot("winter-film-butterflies");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 300 -20");
            winterConfig("", "\"worldparticles.amount\":\"500\"");
            context.waitTicks(160);
            context.takeScreenshot("winter-film-cubes");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 160 5");
            winterConfig("\"handskin\"", "\"handskin.style\":\"ice\"");
            context.waitTicks(60);
            context.takeScreenshot("winter-film-hand");
            // Vorher / nachher: derselbe Blick mit Config und Shadern, dann ohne Module und ohne Shader
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_sword[minecraft:enchantments={\"minecraft:sharpness\":5}]");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 200 -2");
            winterConfig("", "");
            context.waitTicks(80);
            context.takeScreenshot("winter-compare-wv");
            config("", "");
            irisShaders(context, false);
            world.getServer().runCommand("time set 18000");
            context.waitTicks(80);
            context.takeScreenshot("winter-compare-vanilla");
            context.getInput().resizeWindow(854, 480);
        }
    }

    /** Website-Bilder in 1920 × 1080: echte Landschaft (Kirschhain), Shaderpack an; eine Kampf-Geschichte und ein Filmstreifen */
    private void websiteShots(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(creator -> creator.setSeed("whitevisuals")).create()) {
            world.getClientWorld().waitForChunksRender();
            int[] spot = new int[2];
            world.getServer().runOnServer(server -> {
                var found = server.getOverworld().locateBiome(b -> b.matchesKey(net.minecraft.world.biome.BiomeKeys.MEADOW),
                    server.getOverworld().getSpawnPoint().getPos(), 6400, 32, 64);
                if (found != null) {
                    spot[0] = found.getFirst().getX();
                    spot[1] = found.getFirst().getZ();
                }
            });
            for (String command : new String[] {"gamerule announceAdvancements false", "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false",
                "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "weather clear", "gamemode survival @a",
                "spreadplayers " + spot[0] + " " + spot[1] + " 0 1 false @a", "effect give @a minecraft:resistance infinite 255 true",
                "effect give @a minecraft:saturation infinite 0 true", "xp add @a 43 levels",
                "item replace entity @a armor.head with minecraft:netherite_helmet", "item replace entity @a armor.chest with minecraft:netherite_chestplate",
                "item replace entity @a armor.legs with minecraft:netherite_leggings", "item replace entity @a armor.feet with minecraft:netherite_boots",
                "item replace entity @a weapon.mainhand with minecraft:netherite_sword", "item replace entity @a weapon.offhand with minecraft:totem_of_undying",
                "item replace entity @a hotbar.1 with minecraft:netherite_pickaxe", "item replace entity @a hotbar.2 with minecraft:netherite_axe",
                "item replace entity @a hotbar.3 with minecraft:ender_pearl 16", "item replace entity @a hotbar.4 with minecraft:golden_apple 12",
                "item replace entity @a hotbar.5 with minecraft:firework_rocket 32", "item replace entity @a hotbar.6 with minecraft:cherry_log 64",
                "give @a minecraft:totem_of_undying 5", "time set 11800"}) world.getServer().runCommand(command);
            context.getInput().resizeWindow(1920, 1080);
            context.waitTicks(200);
            String hud = "\"statusbars\",\"crosshair\",\"hitboxes\",\"swords\",\"totemskin\",\"blockoutline\"";
            String hudSet = "\"statusbars.health\":\"pixel\",\"statusbars.food\":\"pixel\",\"statusbars.foodicon\":\"mushroom\",\"statusbars.foodcolor\":\"#e8283a\","
                + "\"statusbars.armor\":\"pixel\",\"statusbars.xp\":\"gradient\",\"hitboxes.style\":\"neon\",\"hitboxes.show\":\"always\",\"swords.design\":\"amethyst\",\"totemskin.design\":\"shades\"";
            // 1 Zielen: Gegner vor dir, Rahmen und Ziel-Effekt
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 8");
            world.getServer().runCommand("execute at @p positioned ~ ~ ~3 run summon minecraft:husk ~ ~ ~ {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]}");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 14");
            config(hud + ",\"targetfx\"", hudSet + ",\"targetfx.mode\":\"orbitcrystals\"");
            context.waitTicks(60);
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e); });
            context.waitTicks(30);
            context.takeScreenshot("web-story-1-aim");
            // 2 Treffer: weißes Aufblühen
            config(hud + ",\"hiteffect\",\"critfx\"", hudSet + ",\"hiteffect.mode\":\"bloom\",\"hiteffect.display\":\"1200\"");
            context.waitTicks(40);
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e); });
            context.waitTicks(5);
            context.takeScreenshot("web-story-2-hit");
            world.getServer().runCommand("kill @e[type=husk]");
            context.waitTicks(140);
            // 4 Danach: Abendlicht über dem Kirschhain, Schmetterlinge
            world.getServer().runCommand("time set 12300");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 250 -8");
            config("\"butterflies\",\"fireflies\",\"nosky\"", "\"butterflies.style\":\"void\",\"butterflies.density\":\"60\",\"butterflies.size\":\"130\"");
            context.waitTicks(160);
            context.takeScreenshot("web-story-4-after");
            // Filmstreifen
            world.getServer().runCommand("time set 18000");
            config("\"butterflies\",\"worldparticles\"", "\"butterflies.style\":\"void\",\"butterflies.density\":\"80\",\"butterflies.size\":\"150\",\"worldparticles.style\":\"fireflies\"");
            context.waitTicks(160);
            context.takeScreenshot("web-film-butterflies");
            world.getServer().runCommand("time set 4000");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            config("\"handskin\",\"totemskin\",\"statusbars\"", "\"handskin.style\":\"candy\",\"totemskin.design\":\"shades\","
                + "\"statusbars.health\":\"pixel\",\"statusbars.food\":\"pixel\",\"statusbars.foodicon\":\"moon\",\"statusbars.foodcolor\":\"#ffd23f\",\"statusbars.xp\":\"vine\"");
            context.waitTicks(60);
            context.takeScreenshot("web-film-hand");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_sword");
            config("\"outline\",\"swords\",\"armorhud\",\"widgets\",\"statusbars\"", "\"outline.mode\":\"aura\",\"swords.design\":\"laser\",\"armorhud.layout\":\"split\","
                + "\"statusbars.health\":\"pixel\",\"statusbars.healthcolor\":\"#6ad8ff\",\"statusbars.xp\":\"rainbow\",\"widgets.source\":\"durability\"");
            context.waitTicks(60);
            context.takeScreenshot("web-film-hud");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ ~ 60");
            config("\"blockoverlay\"", "\"blockoverlay.style\":\"lightning\",\"blockoverlay.color\":\"#9fd8ff\"");
            context.waitTicks(40);
            context.takeScreenshot("web-film-lightning");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ ~ -10");
            config("\"wings\",\"pet\",\"aura\",\"headwear\"", "\"wings.design\":\"seraph\",\"pet.type\":\"dragon\",\"aura.style\":\"stars\",\"headwear.design\":\"halo\"");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            context.waitTicks(80);
            context.takeScreenshot("web-film-cosmetics");
            context.runOnClient(client -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            world.getServer().runCommand("time set 12600");
            config("\"worldparticles\",\"cubefield\"", "\"worldparticles.style\":\"cubes\",\"worldparticles.amount\":\"500\"");
            context.waitTicks(160);
            context.takeScreenshot("web-film-cubes");
            world.getServer().runCommand("time set 4000");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 8");
            world.getServer().runCommand("execute at @p positioned ~ ~ ~4 run summon minecraft:husk ~ ~ ~ {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]}");
            world.getServer().runCommand("execute as @p at @p run tp @p ~ ~ ~ facing entity @e[type=husk,limit=1] eyes");
            config("\"killfx\"", "\"killfx.style\":\"frag\"");
            context.waitTicks(40);
            context.runOnClient(client -> { for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity husk) de.whitevisuals.Visuals.testKill(husk); });
            context.waitTicks(6);
            context.takeScreenshot("web-film-killfx");
            context.getInput().resizeWindow(854, 480);
        }
    }

    /** Menü-Vorschau: Statusleisten in zwei Stilen, dann jedes Cosmetic, während das Modul selbst aus ist */
    private void previews(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            world.getServer().runCommand("time set 6000");
            config("\"statusbars\"", "\"statusbars.health\":\"pixel\",\"statusbars.food\":\"pixel\",\"statusbars.foodicon\":\"mushroom\",\"statusbars.foodcolor\":\"#e8283a\",\"statusbars.armor\":\"pixel\",\"statusbars.xp\":\"rainbow\"");
            context.waitTicks(40);
            context.runOnClient(client -> client.setScreen(MenuScreen.testOpen(null)));
            context.waitTicks(10);
            context.runOnClient(client -> ((MenuScreen) client.currentScreen).testEdit("statusbars"));
            context.waitTicks(15);
            context.takeScreenshot("prev-statusbars-pixel");
            config("\"statusbars\"", "\"statusbars.health\":\"vanilla\",\"statusbars.food\":\"vanilla\",\"statusbars.armor\":\"vanilla\",\"statusbars.xp\":\"vanilla\"");
            context.waitTicks(40);
            context.takeScreenshot("prev-statusbars-vanilla");
            config("", "");
            context.waitTicks(40);
            for (String module : new String[] {"cape", "picture", "wings", "headwear", "backpack", "mood", "helditem", "mobcosmetics", "aura", "armorfx", "trails", "hat"}) {
                context.runOnClient(client -> ((MenuScreen) client.currentScreen).testEdit(module));
                context.waitTicks(15);
                context.takeScreenshot("prev-" + module);
            }
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    /** Neue Stile aus den Vorlagen: Schnellleiste, Leben/Hunger/Erfahrung, Rüstung, Widgets, Block-Rahmen, Hand, Totem, Haustier, Skin-Wechsel */
    private void refs(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            irisShaders(context, false);
            for (String command : new String[] {"gamemode survival @a", "time set 6000", "weather clear", "tp @a ~ ~ ~ 30 35", "xp add @a 43 levels", "xp add @a 40 points",
                "effect give @a minecraft:resistance infinite 255 true", "effect give @a minecraft:saturation 1 0 true",
                "item replace entity @a armor.head with minecraft:diamond_helmet[minecraft:damage=120]", "item replace entity @a armor.chest with minecraft:elytra[minecraft:damage=40]",
                "item replace entity @a armor.legs with minecraft:netherite_leggings", "item replace entity @a armor.feet with minecraft:diamond_boots[minecraft:damage=300]",
                "item replace entity @a weapon.mainhand with minecraft:diamond_pickaxe[minecraft:damage=500]", "item replace entity @a weapon.offhand with minecraft:totem_of_undying",
                "item replace entity @a hotbar.1 with minecraft:netherite_sword", "item replace entity @a hotbar.2 with minecraft:diamond_axe", "item replace entity @a hotbar.3 with minecraft:diamond_shovel",
                "item replace entity @a hotbar.4 with minecraft:golden_carrot 25", "item replace entity @a hotbar.5 with minecraft:cobblestone 52", "item replace entity @a hotbar.6 with minecraft:firework_rocket 27",
                "give @a minecraft:totem_of_undying 3", "effect give @a minecraft:hunger 4 40 true"}) world.getServer().runCommand(command);
            context.waitTicks(80);
            String hud = "\"statusbars\",\"armorhud\",\"widgets\"";
            config(hud, "\"statusbars.health\":\"pixel\",\"statusbars.healthcolor\":\"#6ad8ff\",\"statusbars.food\":\"pixel\",\"statusbars.foodicon\":\"mushroom\",\"statusbars.foodcolor\":\"#e8283a\","
                + "\"statusbars.armor\":\"pixel\",\"statusbars.xp\":\"rainbow\",\"armorhud.layout\":\"split\",\"widgets.source\":\"durability\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-dark-pixel");
            config(hud, "\"statusbars.health\":\"pixel\",\"statusbars.food\":\"pixel\",\"statusbars.foodicon\":\"moon\","
                + "\"statusbars.foodcolor\":\"#ffd23f\",\"statusbars.xp\":\"vine\",\"statusbars.level\":\"outline\",\"armorhud.layout\":\"column\",\"armorhud.value\":\"number\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-pixel-vine");
            config(hud, "\"statusbars.health\":\"minimal\",\"statusbars.food\":\"minimal\",\"statusbars.xp\":\"striped\",\"statusbars.xpcolor\":\"#ff7ac8\","
                + "\"armorhud.layout\":\"row\",\"armorhud.value\":\"bar\",\"widgets.source\":\"day\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-vine-minimal");
            // Block-Rahmen: nur die angesehene Seite, Pastell, leicht getönt
            world.getServer().runCommand("tp @a ~ ~ ~ 30 70");
            config("\"blockoutline\"", "\"blockoutline.style\":\"pastel\",\"blockoutline.target\":\"face\",\"blockoutline.tint\":\"14\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-outline-face");
            config("\"blockoutline\"", "\"blockoutline.style\":\"gradient\",\"blockoutline.color\":\"#ffd23f\",\"blockoutline.color2\":\"#ff4fb0\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-outline-gradient");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 10");
            // Hand-Look, Totem-Design, neue Schwerter
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_sword");
            config("\"totemskin\",\"swords\"", "\"totemskin.design\":\"shades\",\"swords.design\":\"bubblegum\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-totem-sword");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            for (String[] look : new String[][] {{"gloves", "neon", "amethyst"}, {"armored", "crystal", "aqua"}, {"candy", "royal", "aqua"}}) {
                config("\"handskin\",\"totemskin\",\"swords\"", "\"handskin.style\":\"" + look[0] + "\",\"totemskin.design\":\"" + look[1] + "\",\"swords.design\":\"" + look[2] + "\"");
                context.waitTicks(40);
                context.takeScreenshot("refs-hand-" + look[0]);
            }
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
            config("\"handskin\"", "\"handskin.style\":\"sleeve\"");
            context.waitTicks(40);
            context.takeScreenshot("refs-hand-sleeve");
            // Aus dem Video: No Sky (Abend, Blick nach Westen), Blitz-Overlay, Leere-Falter, weißes Aufblühen beim Treffer
            world.getServer().runCommand("time set 12600");
            world.getServer().runCommand("tp @a ~ ~ ~ 90 -25");
            context.waitTicks(40);
            context.takeScreenshot("video-sky-before");
            config("\"nosky\"", "\"nosky.nosun\":\"on\",\"nosky.nostars\":\"on\",\"nosky.nosunset\":\"on\"");
            context.waitTicks(40);
            context.takeScreenshot("video-nosky");
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 70");
            config("\"blockoverlay\"", "\"blockoverlay.style\":\"lightning\",\"blockoverlay.color\":\"#9fd8ff\"");
            context.waitTicks(30);
            context.takeScreenshot("video-overlay-lightning");
            world.getServer().runCommand("time set 18000");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 15");
            config("\"butterflies\"", "\"butterflies.style\":\"void\",\"butterflies.density\":\"70\",\"butterflies.size\":\"140\",\"butterflies.radius\":\"6\"");
            context.waitTicks(120);
            context.takeScreenshot("video-butterflies-void");
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("execute at @p run summon minecraft:husk ^ ^ ^4 {NoAI:1b,Silent:1b}");
            config("\"hiteffect\"", "\"hiteffect.mode\":\"bloom\",\"hiteffect.display\":\"1200\"");
            context.waitTicks(40);
            context.runOnClient(client -> {
                for (var e : client.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity) de.whitevisuals.Visuals.testHit(e);
            });
            context.waitTicks(6);
            context.takeScreenshot("video-hit-bloom");
            // No Sky mit Shaderpack: Complementary-Wolken vorher und nachher (Blick nach oben)
            world.getServer().runCommand("kill @e[type=minecraft:husk]");
            config("", "");
            irisShaders(context, true);
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("tp @a ~ ~ ~ 30 -40");
            context.waitTicks(120);
            context.takeScreenshot("shader-clouds-on");
            config("\"nosky\"", "");
            context.waitTicks(200);
            context.takeScreenshot("shader-clouds-off");
            config("", "");
            context.waitTicks(200);
            context.takeScreenshot("shader-clouds-back");
        }
    }

    /** Iris-Shader an oder aus (über die öffentliche Iris-API, per Reflexion), danach kurz warten */
    private static void irisShaders(ClientGameTestContext context, boolean on) {
        context.runOnClient(client -> {
            try {
                Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
                Object config = api.getClass().getMethod("getConfig").invoke(api);
                config.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, on);
            } catch (ReflectiveOperationException error) {
                System.out.println("WVTEST Iris nicht schaltbar: " + error);
            }
        });
        context.waitTicks(40);
    }

    /** Zusätze ganz oben in der Config-Datei */
    private String configRoot = "";

    private void config(String modules, String settings) {
        Path folder = FabricLoader.getInstance().getGameDir().resolve("whitevisuals");
        try {
            Files.createDirectories(folder);
            Path file = folder.resolve("config.json");
            Files.writeString(file, "{" + configRoot + "\"modules\":[" + modules + "],\"settings\":{" + settings + "}}");
            // Eindeutiger Zeitstempel, damit jede Änderung sicher neu gelesen wird
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + ++writes));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
