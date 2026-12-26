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

    private static final List<String> BASE = List.of("island", "crosshair", "hotbar", "potions", "armorhud", "effectnotify", "hitmarker", "critfx", "particles");

    static final Map<String, Config> CONFIGS = new LinkedHashMap<>();

    static {
        CONFIGS.put("DonutSMP", new Config(join(BASE, "compass", "targethud", "totems", "totempop", "cooldowns", "saturation", "lowhp", "paperdoll",
                "killfx", "damagenumbers", "healthbar", "hitcolor", "waypoints", "shulker", "itemphysics", "potionfx", "cape"),
            Map.of("killfx.style", "grave", "critfx.style", "star", "paperdoll.size", "26", "cape.design", "whitevisuals")));
        CONFIGS.put("Hypixel", new Config(join(BASE, "cps", "keystrokes", "streak", "hitcounter", "cooldowns", "killfx", "jump", "chathelper", "cape", "trails"),
            Map.of("killfx.style", "confetti", "trails.style", "comet", "critfx.style", "flare")));
        CONFIGS.put("BedWars", new Config(join(BASE, "cps", "keystrokes", "streak", "inventory", "compass", "blockfx", "blockoverlay", "tnttimer", "killfx", "lowhp"),
            Map.of("killfx.style", "nova", "blockoverlay.opacity", "18", "critfx.style", "slash")));
        CONFIGS.put("Anarchy", new Config(join(BASE, "compass", "targethud", "totems", "totempop", "crystalaura", "armorwarn", "lowhp", "nametags",
                "hitboxes", "trajectories", "bright", "rendertweaks", "lowfire", "nohurtcam", "waypoints", "breadcrumbs", "killfx", "playerglow"),
            Map.of("killfx.style", "lightning", "playerglow.scope", "players", "playerglow.style", "outline", "totempop.flash", "on")));
        CONFIGS.put("Grief", new Config(join(BASE, "compass", "blockfx", "blockoverlay", "tnttimer", "waypoints", "breadcrumbs", "shulker", "itemphysics",
                "inventory", "totems", "bright", "lowfire", "killfx"),
            Map.of("killfx.style", "grave", "breadcrumbs.lifetime", "120")));
    }

    static {
        // Alles in Eisblau und Weiß: Glas-Aurora am Himmel, Rauch um die Hände, Kristall-Treffer, Glasfalter und schlanke HUDs
        CONFIGS.put("Kristall", new Config(List.of("island", "targethud", "armorhud", "hotkeys", "notifications", "crosshair", "sky", "outline", "blockoverlay", "hiteffect", "stardust",
                "butterflies", "worldparticles", "menuwaves", "mainmenu", "hitcolor", "damagenumbers", "betterminecraft"),
            Map.ofEntries(Map.entry("design.theme", "midnight"), Map.entry("design.accent", "#8fc4ff"), Map.entry("design.hudstyle", "hudclean"),
                Map.entry("armorhud.layout", "ahclean"), Map.entry("sky.preset", "skglass"), Map.entry("sky.time", "day"), Map.entry("outline.mode", "hasmoke"), Map.entry("outline.color", "#7fb0ff"),
                Map.entry("outline.color2", "#d8e8ff"), Map.entry("outline.width", "2"), Map.entry("outline.glow", "85"), Map.entry("blockoverlay.style", "boaurora"), Map.entry("hiteffect.mode", "hecrystals"),
                Map.entry("butterflies.style", "bfglass"), Map.entry("butterflies.color", "#9fdcff"), Map.entry("butterflies.density", "24"), Map.entry("worldparticles.style", "wpfrost"),
                Map.entry("worldparticles.color", "#8fb8ff"), Map.entry("hitcolor.strength", "60"), Map.entry("betterminecraft.bmlook", "bmcold"))));
        // Violett und Schwarz: schwarzer Himmel mit hellblauem Polarlicht, Fliederdunst in der Ferne, liegendes Schwert mit dünnem Rand,
        // Splitter um das Ziel. Gedacht ohne Shaderpack (mit Pack malt dieses Licht und Himmel mit)
        CONFIGS.put("Nebula", new Config(List.of("island", "keystrokes", "hotkeys", "targethud", "armorhud", "inventory", "sky", "fogglow", "outline", "blockoverlay", "targetfx", "worldparticles", "motionblur", "chattweaks", "viewmodel", "wings", "hat", "mainmenu", "bright", "nooverlay"),
            Map.ofEntries(Map.entry("design.theme", "violet"), Map.entry("design.accent", "#6a5cff"), Map.entry("design.hudstyle", "hudclean"), Map.entry("island.isclock", "off"), Map.entry("island.iscoords", "off"),
                Map.entry("island.istps", "off"), Map.entry("island.isbps", "off"), Map.entry("keystrokes.cps", "off"), Map.entry("layout.keystrokes.x", "4"), Map.entry("layout.keystrokes.y", "312"),
                Map.entry("layout.hotkeys.x", "221"), Map.entry("layout.hotkeys.y", "592"), Map.entry("layout.targethud.x", "744"), Map.entry("layout.targethud.y", "465"), Map.entry("layout.inventory.x", "437"),
                Map.entry("layout.inventory.y", "749"), Map.entry("layout.inventory.backdrop", "off"), Map.entry("armorhud.layout", "ahclean"), Map.entry("layout.armorhud.x", "612"), Map.entry("layout.armorhud.y", "955"),
                Map.entry("sky.time", "day"), Map.entry("sky.custom", "on"), Map.entry("sky.color", "#000000"), Map.entry("sky.brightness", "150"), Map.entry("sky.contrast", "80"),
                Map.entry("fogglow.color", "#cdb8ea"), Map.entry("fogglow.start", "5"), Map.entry("fogglow.distance", "50"), Map.entry("fogglow.glow", "20"), Map.entry("outline.mode", "nebula"),
                Map.entry("outline.color", "#8a6cff"), Map.entry("outline.color2", "#ffffff"), Map.entry("outline.width", "1"), Map.entry("outline.glow", "0"), Map.entry("outline.fill", "35"),
                Map.entry("blockoverlay.style", "bofill"), Map.entry("blockoverlay.color", "#d2b8f4"), Map.entry("blockoverlay.color2", "#d2b8f4"), Map.entry("blockoverlay.opacity", "100"), Map.entry("blockoverlay.boedges", "off"),
                Map.entry("targetfx.mode", "crystals"), Map.entry("targetfx.crystalstyle", "shards"), Map.entry("targetfx.color", "#b08cf0"), Map.entry("targetfx.color2", "#c8a8ff"), Map.entry("targetfx.crystals", "16"),
                Map.entry("targetfx.size", "130"), Map.entry("targetfx.glow", "off"), Map.entry("targetfx.whirl", "off"), Map.entry("worldparticles.style", "twinkles"), Map.entry("worldparticles.color", "#ffffff"),
                Map.entry("worldparticles.amount", "80"), Map.entry("worldparticles.size", "45"), Map.entry("motionblur.strength", "70"), Map.entry("wings.design", "raven"), Map.entry("hat.color", "#d8a8f0"),
                Map.entry("targethud.bar", "#6a5cff"), Map.entry("targethud.color", "#6a5cff"), Map.entry("mainmenu.background", "mbaurora"), Map.entry("viewmodel.scale", "57"), Map.entry("viewmodel.offscale", "175"),
                Map.entry("viewmodel.offx", "-7"), Map.entry("viewmodel.offy", "-46"), Map.entry("nooverlay.vignette", "on"), Map.entry("nooverlay.spyglass", "off"), Map.entry("nooverlay.portal", "off"),
                Map.entry("nooverlay.nausea", "off"), Map.entry("nooverlay.powdersnow", "off"), Map.entry("sky.preset", "skglass"), Map.entry("sky.primary", "#38c8ff"), Map.entry("sky.secondary", "#000000"),
                Map.entry("sky.size", "50"), Map.entry("viewmodel.x", "13"), Map.entry("viewmodel.y", "14"), Map.entry("viewmodel.rotx", "-90"), Map.entry("viewmodel.rotz", "90"))));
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
