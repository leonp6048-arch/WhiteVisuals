package de.whitevisuals;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mitgelieferte Configs für bekannte Spielarten. Werden einmal je Name in whitevisuals/configs angelegt;
 * wer eine löscht oder ändert, behält seinen Stand (configs/.builtin merkt sich, was schon angelegt wurde).
 * Nur Darstellung und Komfort; die Hypixel- und BedWars-Configs lassen alles weg, was Safety auf strengen Servern sperrt.
 */
final class BuiltinConfigs {
    private BuiltinConfigs() {}

    private record Config(List<String> modules, Map<String, String> settings) {}

    private static final List<String> BASE = List.of("island", "fps", "crosshair", "hotbar", "potions", "armorhud", "effectnotify", "hitmarker", "critfx", "particles");

    static final Map<String, Config> CONFIGS = new LinkedHashMap<>();

    static {
        CONFIGS.put("DonutSMP", new Config(join(BASE, "coords", "compass", "targethud", "totems", "totempop", "cooldowns", "saturation", "lowhp", "paperdoll",
                "killfx", "damagenumbers", "healthbar", "hitcolor", "waypoints", "shulker", "itemphysics", "potionfx", "cape", "pet"),
            Map.of("killfx.style", "grave", "critfx.style", "star", "paperdoll.size", "26", "cape.design", "whitevisuals")));
        CONFIGS.put("Hypixel", new Config(join(BASE, "cps", "keystrokes", "streak", "hitcounter", "cooldowns", "killfx", "jump", "chathelper", "autogg", "cape", "trails"),
            Map.of("killfx.style", "confetti", "trails.style", "comet", "critfx.style", "flare")));
        CONFIGS.put("BedWars", new Config(join(BASE, "cps", "keystrokes", "streak", "inventory", "compass", "blockfx", "blockoverlay", "tnttimer", "killfx", "lowhp"),
            Map.of("killfx.style", "nova", "blockoverlay.opacity", "18", "critfx.style", "slash")));
        CONFIGS.put("Anarchy", new Config(join(BASE, "coords", "compass", "targethud", "totems", "totempop", "crystalaura", "armorwarn", "lowhp", "nametags",
                "hitboxes", "trajectories", "bright", "rendertweaks", "lowfire", "nohurtcam", "waypoints", "breadcrumbs", "killfx", "playerglow"),
            Map.of("killfx.style", "lightning", "playerglow.scope", "players", "playerglow.style", "outline", "totempop.flash", "on")));
        CONFIGS.put("Grief", new Config(join(BASE, "coords", "compass", "blockfx", "blockoverlay", "tnttimer", "waypoints", "breadcrumbs", "shulker", "itemphysics",
                "inventory", "totems", "bright", "lowfire", "killfx"),
            Map.of("killfx.style", "grave", "breadcrumbs.lifetime", "120")));
    }

    static {
        // Alles in Eisblau und Weiß: Glas-Aurora am Himmel, Rauch um die Hände, Kristall-Treffer, Glasfalter und schlanke HUDs
        CONFIGS.put("Kristall", new Config(List.of("island", "targethud", "armorhud", "hotkeys", "notifications", "crosshair", "sky", "outline", "blockoverlay", "hiteffect", "stardust",
                "butterflies", "worldparticles", "menuwaves", "mainmenu", "hitcolor", "damagenumbers", "betterminecraft"),
            Map.ofEntries(Map.entry("design.theme", "midnight"), Map.entry("design.accent", "#8fc4ff"), Map.entry("design.layout", "panels"), Map.entry("design.hudstyle", "hudclean"),
                Map.entry("armorhud.layout", "ahclean"), Map.entry("sky.preset", "skglass"), Map.entry("sky.time", "day"), Map.entry("outline.mode", "hasmoke"), Map.entry("outline.color", "#7fb0ff"),
                Map.entry("outline.color2", "#d8e8ff"), Map.entry("outline.width", "2"), Map.entry("outline.glow", "85"), Map.entry("blockoverlay.style", "boaurora"), Map.entry("hiteffect.mode", "hecrystals"),
                Map.entry("butterflies.style", "bfglass"), Map.entry("butterflies.color", "#9fdcff"), Map.entry("butterflies.density", "24"), Map.entry("worldparticles.style", "wpfrost"),
                Map.entry("worldparticles.color", "#8fb8ff"), Map.entry("hitcolor.strength", "60"), Map.entry("betterminecraft.bmlook", "bmcold"))));
    }

    private static List<String> join(List<String> base, String... more) {
        List<String> all = new java.util.ArrayList<>(base);
        for (String m : more) if (!all.contains(m)) all.add(m);
        return List.copyOf(all);
    }

    /** Legt fehlende, noch nie angelegte Configs an */
    static void seed(Path configs) {
        Path marker = configs.resolve(".builtin");
        try {
            Files.createDirectories(configs);
            Set<String> done = Files.exists(marker) ? Set.copyOf(Files.readAllLines(marker, StandardCharsets.UTF_8)) : Set.of();
            StringBuilder next = new StringBuilder();
            for (Map.Entry<String, Config> entry : CONFIGS.entrySet()) {
                String name = entry.getKey();
                Path file = configs.resolve("cfg-" + name + ".json");
                if (!done.contains(name) && !Files.exists(file)) Files.writeString(file, json(entry.getValue()), StandardCharsets.UTF_8);
                next.append(name).append('\n');
            }
            for (String old : done) if (!CONFIGS.containsKey(old) && !old.isBlank()) next.append(old).append('\n');
            Files.writeString(marker, next.toString(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            // ohne Schreibrecht: keine mitgelieferten Configs
        }
    }

    static String json(Config config) {
        JsonObject root = new JsonObject();
        root.addProperty("client", "WhiteVisuals");
        root.addProperty("fog2", true); // Himmel ohne Nebel: sonst schaltet Settings ihn als Umzug alter Dateien ein
        JsonArray modules = new JsonArray();
        config.modules().forEach(modules::add);
        root.add("modules", modules);
        JsonObject values = new JsonObject();
        config.settings().forEach(values::addProperty);
        root.add("settings", values);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** Für den Selbsttest: alle Module bekannt, alle Werte gültig, keine auf strengen Servern gesperrten Module in Hypixel/BedWars */
    static void check() {
        CONFIGS.forEach((name, config) -> {
            for (String module : config.modules()) {
                if (!Catalog.MODULES.containsKey(module)) throw new IllegalStateException(name + ": unknown module " + module);
                boolean strict = name.equals("Hypixel") || name.equals("BedWars");
                Safety.Risk risk = Safety.RISKS.get(module);
                if (strict && risk != null && risk.level() == Safety.Level.BLOCK) throw new IllegalStateException(name + ": blocked module " + module);
            }
            config.settings().forEach((key, value) -> {
                if (!Settings.valid(Catalog.option(key), value)) throw new IllegalStateException(name + ": bad value " + key + "=" + value);
            });
        });
    }
}
