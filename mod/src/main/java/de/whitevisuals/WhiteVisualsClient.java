package de.whitevisuals;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class WhiteVisualsClient implements ClientModInitializer {
    /** Befehle, die viel kaputt machen können: erst beim zweiten Senden ausgeführt */
    private static final Set<String> LEAVE = Set.of("hub", "lobby", "l", "leave", "spawn", "an", "anarchy", "limbo", "server", "home");
    private static final Set<String> RISKY = Set.of("kill", "clear", "stop", "ban", "ban-ip", "kick", "op", "deop", "pardon", "whitelist",
        "reload", "fill", "clone", "delhome", "delwarp", "unclaim", "abandonclaim", "abandonallclaims");
    private String confirmed;
    private long confirmedAt;

    private final Set<String> held = new java.util.HashSet<>();
    private static long lastError;

    private static String guardPlace;
    private static java.util.List<String> strictOwn = java.util.List.of();

    /** Server-Schutz: riskante Module sperren; beim Betreten eines Servers einmal Bescheid sagen */
    private static void guard(MinecraftClient client, Settings settings) {
        var entry = client.isIntegratedServerRunning() || client.world == null ? null : client.getCurrentServerEntry();
        String address = entry == null ? null : entry.address;
        boolean entered = address != null && !address.equals(guardPlace);
        if (entered) {
            try {
                var file = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("strict-servers.txt");
                strictOwn = java.nio.file.Files.isRegularFile(file) ? Safety.parseList(java.nio.file.Files.readString(file)) : java.util.List.of();
            } catch (java.io.IOException error) {
                strictOwn = java.util.List.of();
            }
        }
        guardPlace = address;
        settings.block(Safety.blocked(settings.chosen("serverguard"), settings.get("serverguard.guardscope"), address, strictOwn));
        if (!entered) return;
        // Hinweis nur, wenn der Server-Schutz hier wirklich etwas sperrt; keine allgemeine Warnung mehr
        long locked = Safety.RISKS.keySet().stream().filter(m -> settings.chosen(m) && settings.blocked(m)).count();
        if (locked == 0) return;
        net.minecraft.client.toast.SystemToast.add(client.getToastManager(), net.minecraft.client.toast.SystemToast.Type.PERIODIC_NOTIFICATION,
            net.minecraft.text.Text.translatable("whitevisuals.guard.title"), net.minecraft.text.Text.translatable("whitevisuals.guard.locked", locked));
    }

    /** Autosprint: beim Vorwärtslaufen sprinten, wie gedrückt gehaltene Sprinttaste; das Spiel beendet den Sprint selbst, wenn er nicht erlaubt ist */
    private static void autoSprint(MinecraftClient client, Settings settings) {
        var player = client.player;
        if (!settings.enabled("autosprint") || player == null || client.currentScreen != null || player.isSprinting()) return;
        boolean food = player.getHungerManager().getFoodLevel() > 6 || player.getAbilities().allowFlying;
        if (client.options.forwardKey.isPressed() && !client.options.backKey.isPressed() && !player.isSneaking() && !player.isUsingItem() && food
            && !player.horizontalCollision && !player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS)) {
            player.setSprinting(true);
        }
    }

    /** Todesbildschirm überspringen: sofort wiederbeleben (nicht im Hardcore-Modus, dort gibt es keine Wiederbelebung) */
    private static void autoRespawn(MinecraftClient client, Settings settings) {
        if (!settings.enabled("autorespawn") || !(client.currentScreen instanceof net.minecraft.client.gui.screen.DeathScreen) || client.player == null
            || client.world == null || client.world.getLevelProperties().isHardcore()) return;
        client.player.requestRespawn();
        client.setScreen(null);
    }

    /** Eigene Tasten der Module: einmal drücken schaltet um */
    private void moduleKeys(MinecraftClient client, Settings settings) {
        for (Catalog.Module module : Catalog.MODULES.values()) {
            String key = module.id() + ".key";
            if (!Catalog.MODULES.get(module.id()).options().stream().anyMatch(o -> o.key().equals(key))) continue;
            int code = Math.round(settings.number(key));
            // Umschalt, Strg, Alt und Super sind Spieltasten (Schleichen, Sprinten): nie als Modul-Schalter
            if (code >= GLFW.GLFW_KEY_LEFT_SHIFT && code <= GLFW.GLFW_KEY_RIGHT_SUPER) code = 0;
            boolean down = code > 0 && client.currentScreen == null && InputUtil.isKeyPressed(client.getWindow(), code);
            if (down && held.add(module.id())) {
                boolean now = settings.toggle(module.id());
                Sounds.play(now, client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
                Hud.toggled(module.id(), now);
                settings.save();
            } else if (!down) {
                held.remove(module.id());
            }
        }
    }

    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
            (handler, sender, client) -> ServerHistory.add(client.getCurrentServerEntry()));
        // Optionales Addon (eigene Jar): meldet seine Module an, bevor die Einstellungen laden
        try {
            Class.forName("de.whitevisuals.Addon").getMethod("init").invoke(null);
        } catch (ClassNotFoundException none) {
            // normale Mod: kein Addon
        } catch (ReflectiveOperationException e) {
            System.err.println("[WhiteVisuals] Addon konnte nicht starten: " + e);
        }
        Settings settings = new Settings(FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("config.json"));
        settings.reload();
        BuiltinConfigs.seed(FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("configs"));
        Visuals.settings = settings;
        Visuals.handShader = new HandShader(settings);
        Waypoints waypoints = new Waypoints(FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("waypoints.json"));

        Hud hud = new Hud(settings, waypoints);
        Owned.init(FabricLoader.getInstance().getGameDir().resolve("whitevisuals"));
        OnlineClient.init(settings);
        UpdateCheck.start();
        Visuals.hud = hud;
        HudElementRegistry.addLast(Identifier.of("whitevisuals", "hud"), (context, tickCounter) -> hud.render(context));
        // Eigenes Fadenkreuz und eigene Schnellleiste ersetzen die normalen
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (context, tickCounter) -> {
            if (!Visuals.replaceCrosshair()) vanilla.render(context, tickCounter);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, vanilla -> (context, tickCounter) -> {
            if (!hud.hotbar(context)) vanilla.render(context, tickCounter);
        });

        WorldFx effects = new WorldFx(settings, waypoints);
        Visuals.effects = effects;
        Visuals.waypoints = waypoints;
        Visuals.friends = new Friends(FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("friends.json"));
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            // Ein Fehler in einem Effekt darf das Spiel nie beenden: melden und weiterspielen
            try {
                effects.render(context);
            } catch (RuntimeException error) {
                Visuals.error("effects", error);
                if (System.currentTimeMillis() - lastError > 10_000) System.err.println("WhiteVisuals: Effekt-Fehler übersprungen: " + error);
                lastError = System.currentTimeMillis();
            }
        });
        // Cosmetics am eigenen Spieler (Flügel, Hut, Rucksack, Gesicht, Gegenstand)
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof net.minecraft.client.render.entity.PlayerEntityRenderer<?> player) helper.register(new Cosmetics.Feature(player));
            else MobCosmetics.register(renderer, helper); // Kopf wird beim Zeichnen gesucht (Teil „head“)
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            // Nur beobachten: Der Angriff läuft unverändert weiter
            if (world.isClient() && !player.isSpectator()) {
                Stats.attacked(entity);
                // Nur Klang: dieselben Bedingungen, unter denen das Spiel selbst einen Krit zeigt
                boolean crit = entity instanceof net.minecraft.entity.LivingEntity && player.getAttackCooldownProgress(0.5f) > 0.9f
                    && player.fallDistance > 0 && !player.isOnGround() && !player.isClimbing() && !player.isTouchingWater()
                    && !player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS) && !player.hasVehicle() && !player.isSprinting();
                Stats.lastCrit = crit;
                effects.hit(entity, crit);
                float master = MinecraftClient.getInstance().options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER);
                if (crit) effects.crit(entity);
                // Krit-Effekt mit eigenem Klang ersetzt den Krit-Klang der eigenen Sounds
                if (crit && settings.enabled("critfx") && !settings.get("critfx.sound").equals("off")) Sounds.crit(master);
                else Sounds.event(crit ? "crit" : "hit", master);
                // Übungs-Puppe gibt es nur hier: Schlag bleibt im eigenen Spiel, nichts geht an den Server
                // (FAIL bricht ab, ohne zu senden; Fabric sendet bei SUCCESS den Angriff doch)
                if (Dummy.is(entity)) Dummy.hit(crit);
            }
            if (Dummy.is(entity)) return ActionResult.FAIL;
            return ActionResult.PASS;
        });

        // Block-Animation: Zielstelle merken, WorldFx prüft im nächsten Tick, ob dort wirklich ein Block steht
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            // Nur mit einem Block in der Hand; WorldFx prüft danach, ob dort wirklich genau dieser Block entstanden ist
            if (world.isClient() && (settings.enabled("blockanim") || settings.enabled("blockfx"))
                && player.getStackInHand(hand).getItem() instanceof net.minecraft.item.BlockItem item) {
                var pos = world.getBlockState(hit.getBlockPos()).isReplaceable() ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getSide());
                effects.placing(pos, world.getBlockState(pos), item);
            }
            return ActionResult.PASS;
        });

        // Commands Safe
        // Gruppen-Chat: Nachrichten mit # vorne gehen nur an die eigene Gruppe, nie an den Server
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> !OnlineClient.sendGroupChat(net.minecraft.client.MinecraftClient.getInstance(), message));
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            if (FtHelper.command(command)) return false; // /fth bleibt im Spiel, /an<Nummer> merkt sich die Anarchie
            String name = command.split(" ", 2)[0].toLowerCase(java.util.Locale.ROOT);
            if (name.contains(":")) name = name.substring(name.indexOf(':') + 1);
            // Im Kampf (Treffer in den letzten 15 s): Server verlassen nur nach Bestätigung (commandsafe.pvp)
            boolean leaving = settings.enabled("commandsafe") && settings.on("commandsafe.pvp") && LEAVE.contains(name) && System.currentTimeMillis() - Stats.lastHitTime() < 15_000;
            if (!leaving && (!settings.enabled("commandsafe") || !RISKY.contains(name))) return true;
            if (command.equals(confirmed) && System.currentTimeMillis() - confirmedAt < 5000) {
                confirmed = null;
                return true;
            }
            confirmed = command;
            confirmedAt = System.currentTimeMillis();
            MinecraftClient.getInstance().inGameHud.getChatHud()
                .addMessage(Text.translatable("whitevisuals.confirm", "/" + command).formatted(Formatting.GRAY));
            return false;
        });

        // Eigener Mauszeiger über jedem Menü
        // Rechtsklick im offenen Chat auf eine Anzeige: HUD-Editor mit ihrem Fenster
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof net.minecraft.client.gui.screen.ChatScreen)) return;
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((chat, click) -> {
                if (click.button() != org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT || Visuals.hud == null) return true;
                HudEditorScreen editor = HudEditorScreen.fromChat(click.x(), click.y());
                if (editor == null) return true;
                client.setScreen(editor);
                return false;
            });
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) ->
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((shown, context, mouseX, mouseY, delta) -> Cursor.draw(context, mouseX, mouseY)));

        // NBT-Tooltips: alle Daten-Komponenten des Gegenstands, nur mit erweiterten Tooltips (F3+H), nicht mehr über Shift
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!settings.enabled("nbttooltips") || stack.isEmpty() || !type.isAdvanced()) return;
            int width = Math.round(settings.number("nbttooltips.linelength"));
            lines.add(Text.translatable("whitevisuals.nbttooltips.title").formatted(Formatting.WHITE));
            for (var component : stack.getComponents()) {
                String value = component.type() + ": " + component.value();
                for (int i = 0; i < value.length() && i < width * 6; i += width) {
                    lines.add(Text.literal((i == 0 ? "  " : "    ") + value.substring(i, Math.min(value.length(), i + width))).formatted(i == 0 ? Formatting.GRAY : Formatting.DARK_GRAY));
                }
            }
        });

        // Loot Box: Inhalt von Kisten-Gegenständen zusammengefasst
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!settings.enabled("lootbox")) return;
            ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
            if (container == null) return;
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (ItemStack inside : container.iterateNonEmpty()) counts.merge(inside.getName().getString(), inside.getCount(), Integer::sum);
            if (counts.isEmpty()) return;
            lines.add(Text.translatable("whitevisuals.contents").formatted(Formatting.WHITE));
            int shown = 0;
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                if (shown++ == 8) {
                    lines.add(Text.literal("  …").formatted(Formatting.DARK_GRAY));
                    break;
                }
                lines.add(Text.literal("  " + entry.getValue() + "× " + entry.getKey()).formatted(Formatting.GRAY));
            }
        });

        Discord discord = new Discord(settings);
        KeyBinding.Category keys =KeyBinding.Category.create(Identifier.of("whitevisuals", "main"));
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.whitevisuals.menu", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT, keys));
        KeyBinding zoom = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.whitevisuals.zoom", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_C, keys));
        // Mausrad-Klick: Wegpunkt dort, wohin man schaut (änderbar unter Steuerung)
        KeyBinding emotes = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.whitevisuals.emotes", InputUtil.Type.KEYSYM,
            org.lwjgl.glfw.GLFW.GLFW_KEY_B, keys));
        KeyBinding mark = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.whitevisuals.mark", InputUtil.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE, keys));
        // Rechtsklick auf die Übungs-Puppe: nie an den Server
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
            world.isClient() && Dummy.is(entity) ? ActionResult.FAIL : ActionResult.PASS);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Visuals.zoom(zoom.isPressed() && client.currentScreen == null);
            Visuals.hitColor(client);
            Visuals.heat(client);
            Dummy.tick(client, settings);
            HoldMyItems.tick(client, settings);
            Voice.tick(client, settings);
            Visuals.tickOutlines(client);
            ShaderClouds.tick(client);
            FreeLook.tick(client, settings);
            autoSprint(client, settings);
            Swaps.tick(client, settings);
            autoRespawn(client, settings);
            discord.tick(client);
            Stats.tick(client);
            effects.tick(client);
            while (mark.wasPressed()) {
                if (client.player != null && settings.enabled("waypoints")) {
                    // frei im Raum: am Treffpunkt knapp vor der Fläche, ins Leere geklickt 12 Blöcke vor einem schwebend
                    var look = client.player.raycast(192, 1f, false);
                    var at = look.getType() == net.minecraft.util.hit.HitResult.Type.MISS
                        ? client.player.getEyePos().add(client.player.getRotationVec(1f).multiply(12)) : look.getPos().add(client.player.getRotationVec(1f).multiply(-0.3));
                    float volume = client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER);
                    if (client.player.isSneaking()) { // Shift: langer Wegpunkt
                        boolean set = waypoints.toggle(client, at, "mark");
                        Sounds.play(set, volume);
                        if (set) OnlineClient.shareWaypoint(client, at, "mark");
                    } else {
                        waypoints.addQuick(client, at); // schneller Wegpunkt, 6 Sekunden
                        Sounds.play(true, volume);
                        OnlineClient.shareWaypoint(client, at, "quick");
                    }
                }
            }
            moduleKeys(client, settings);
            Emotes.tick(client);
            OnlineClient.tick(client);
            RwHelper.tick(client);
            FtHelper.tick(client); // eigene Anarchie aus der Seitenleiste, einmal je Sekunde
            guard(client, settings);
            while (emotes.wasPressed()) {
                if (client.currentScreen == null && client.player != null && settings.enabled("emotes")) client.setScreen(new EmoteScreen());
            }
            while (menu.wasPressed()) {
                if (client.currentScreen == null) {
                    settings.reload();
                    client.setScreen(new MenuScreen(settings, null));
                }
            }
        });
    }
}
