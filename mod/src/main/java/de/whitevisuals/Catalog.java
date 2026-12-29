package de.whitevisuals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;
import java.util.Map;

/** Alle Module mit Kategorie und Einstellungen. Ohne Minecraft-Klassen. Namen stehen in den Sprachdateien. */
public final class Catalog {
    public enum Kind { COLOR, SLIDER, CHOICE, TOGGLE, KEY }

    public record Option(String key, Kind kind, String fallback, float min, float max, List<String> choices) {}

    public record Module(String id, String category, List<Option> options) {}

    /** Kategorien des Menüs */
    public static final List<String> CATEGORIES = new java.util.concurrent.CopyOnWriteArrayList<>(List.of("hud", "effects", "world", "hand", "cosmetics", "extra"));
    /** Mehrere ähnliche Module als ein Eintrag im Menü: aufgeklappt stehen die Module darunter. Schalter, Werte und Configs bleiben je Modul */
    record Bundle(String id, String category, List<String> modules) {}

    static final List<Bundle> BUNDLES = List.of(
        new Bundle("hits", "effects", List.of("targetfx", "particles")),
        new Bundle("hitfx", "effects", List.of("hiteffect", "hitcolor", "hitwave", "wardenflash", "critfx")),
        new Bundle("tnt", "effects", List.of("tnttimer", "tntwave")),
        new Bundle("health", "effects", List.of("healthhearts", "healthbar")),
        new Bundle("blocks", "effects", List.of("blockoutline", "blockoverlay")),
        new Bundle("widgets", "hud", List.of("island", "watermark", "keystrokes", "hotkeys", "armorhud", "armorwarn", "cooldowns", "potions", "effectnotify", "targethud", "inventory", "itemcounter", "notifications",
            "enchants", "compass", "coords", "speed", "speeddial", "cps", "hitcounter", "streak", "totems", "debuginfo", "fpsgraph", "playtime", "date", "countdown", "jumps", "lookat", "paperdoll",
            "statusbars", "bossbar", "scoreboard", "scoreboardhp")),
        new Bundle("inv", "hud", List.of("invstyle", "chestview", "hotbar")),
        new Bundle("names", "hud", List.of("nametags", "selfnametag")),
        new Bundle("skies", "world", List.of("sky", "nosky")),
        new Bundle("fogs", "world", List.of("fog", "fogdistance", "fogglow", "fogblur")),
        new Bundle("wet", "world", List.of("weather", "wetworld")),
        new Bundle("chunks", "world", List.of("chunkanim", "chunkborders")),
        new Bundle("animals", "world", List.of("butterflies", "birds")),
        new Bundle("hands", "hand", List.of("viewmodel", "swing", "miniitems", "equipsmooth")),
        new Bundle("handlook", "hand", List.of("outline", "handaura")),
        new Bundle("back", "cosmetics", List.of("cape", "elytraskin")),
        new Bundle("social", "extra", List.of("friends", "group")),
        new Bundle("chat", "extra", List.of("chattweaks", "chathelper")),
        new Bundle("sound", "extra", List.of("customsounds", "keysounds")));
    private static final Map<String, Bundle> BUNDLE_OF = new java.util.HashMap<>();
    static {
        for (Bundle bundle : BUNDLES) for (String module : bundle.modules()) BUNDLE_OF.put(module, bundle);
    }

    /** Sammel-Eintrag eines Moduls, null = steht einzeln */
    static Bundle bundle(String module) {
        return BUNDLE_OF.get(module);
    }

    /** Ursprüngliche Kategorie je Modul */
    static final Map<String, String> HOME = new java.util.concurrent.ConcurrentHashMap<>();
    public static final Map<String, Module> MODULES = new LinkedHashMap<>();
    /** Abschnitt „Neu“ im Menü: was zuletzt dazukam oder neue Stile bekam */
    static final List<String> FRESH = List.of("offhandswap", "safemode", "tapemouse", "shulker", "autorespawn", "autoduel", "hotbar", "invstyle", "itemcolor", "auctionhelper", "swapwheel", "cmdbinds", "hitrange", "silkwater", "auroraday", "screenfx", "fpsgraph", "speeddial", "fogblur", "worldparticles", "outline", "waypoints", "itemswap", "customsounds", "fireaura");
    /** Reihenfolge der Anmeldung: danach liegen die Modul-Icons im Bild */
    static final List<String> ORDER = new ArrayList<>();
    /** Elemente, die der HUD-Editor verschieben kann */
    public static final List<String> LAYOUT = List.of("island", "column", "speedpill", "potions", "keystrokes", "inventory", "targethud", "compass", "bossbar", "scoreboard", "paperdoll", "enchants", "itemcounter", "debuginfo", "hotkeys", "playtime", "armorhud", "coords", "lookat", "date", "countdown", "jumps", "fpsgraph", "speeddial", "eventarrow");
    /** Gilt für alles, was keine eigene Farbe hat. */
    public static final Option ACCENT = color("design.accent", "#ffffff");
    /** ClickGUI-Thema: Akzent, Tönung und Deckkraft der Glasflächen, Modul-Icons */
    public static final List<Option> THEME = List.of(choice("design.menulayout", "mlcolumns", "mlcolumns", "mlcards", "mlliquid"), choice("design.wallpaper", "wpsilver", "wpsilver", "wpice", "wpaurora", "wpaccent"), choice("design.theme", "midnight", "midnight", "ocean", "sakura", "emerald", "sunset", "violet", "ruby", "mono", "thcoral", "thamber", "thlime", "thteal", "custom"),
        toggle("design.light", true), toggle("design.glassmode", false), toggle("design.blur", true), slider("design.dim", 50, 0, 100), choice("design.hudstyle", "hudclean", "hudclean", "hudclassic"), slider("design.menusize", 100, 60, 160), slider("design.menufps", 0, 0, 240), ACCENT, color("design.glasscolor", "#000000"), slider("design.opacity", 92, 40, 100), toggle("design.stars", true), color("design.starcolor", "#ffffff"), toggle("design.glare", true));
    /** Namen der eingebauten Klänge, in Sounds.java erzeugt (vor dem static-Block, der sie braucht) */
    /** Zuerst die aufgenommenen Klänge aus dem Spiel (Sounds.RECORDED), dann die im Code erzeugten */
    public static final List<String> SOUNDS = List.of("tick", "punch", "smack", "slice", "ding", "xp", "crystal", "crack", "heavy", "metal", "glass", "bubble", "pop", "chime", "kalimba", "marimba", "coin", "boop", "sparkle", "drop", "duck", "strike", "slash", "shimmer", "thud");

    /** Item Color: Gegenstand (FtItems) → Farbe, in der Reihenfolge der Liste */
    static final Map<String, String> ITEM_COLORS = new LinkedHashMap<>();
    static final List<String> TALISMANS = List.of("itdark", "itwhirl", "itdemon", "itdiscord", "itfury", "itcrusher", "itpunisher", "ittyrant");
    static {
        String[] items = {"itdisorient", "#ff2626", "itfireball", "#ff4a26", "itcleardust", "#ff6f26", "ittrap", "#ff9326", "itplast", "#ffb726", "itfreezeball", "#ffdb26", "itgodaura", "#ffff26",
            "ittotem", "#dbff26", "itgapple", "#b7ff26", "itegapple", "#93ff26", "itsnowball", "#6eff26", "ittraptwo", "#4aff26", "itstun", "#26ff26", "itlamp", "#26ff4a", "itblasttrap", "#26ff6f",
            "itcrossbow", "#26ff93", "itshulker", "#26ffb7", "itassassin", "#26ffdb", "itpaladin", "#26ffff", "itholywater", "#26dbff", "itradiation", "#26b7ff", "itsleep", "#2693ff", "itwrath", "#266fff",
            "itcracker", "#264aff", "itdark", "#2626ff", "itwhirl", "#4a26ff", "itdemon", "#6e26ff", "itdiscord", "#9326ff", "itfury", "#b726ff", "itcrusher", "#db26ff", "itpunisher", "#ff26ff", "ittyrant", "#ff26db",
            "itpearl", "#ff26b7", "itchorus", "#ff2693", "itwindcharge", "#ff266f", "itxp", "#ff264a", "itmending", "#55ff55"};
        for (int i = 0; i < items.length; i += 2) ITEM_COLORS.put(items[i], items[i + 1]);
    }

    static {
        module("island", "hud", color("island.color", "accent"), slider("island.opacity", 82, 20, 100), toggle("island.music", false),
            choice("island.rows", "isclean", "isclean", "tworows", "onerow"), toggle("island.isname", true), toggle("island.isfps", true), toggle("island.isping", true),
            toggle("island.isclock", true), toggle("island.iscoords", true), toggle("island.istps", true), toggle("island.isbps", true));
        module("targethud", "hud", color("targethud.color", "accent"), color("targethud.bar", "#ff4d5e"), slider("targethud.size", 100, 60, 160), toggle("targethud.extra", true));
        // Hauptmenü und Knopf-Wellen stehen in den Menü-Einstellungen (Design), nicht in den Spalten
        module("mainmenu", "design", choice("mainmenu.background", "mbsaturn", "mbsaturn", "mbspring", "mbsummer", "mbautumn", "mbwinter", "mbaurora", "mbspace"));
        module("menuwaves", "design", choice("menuwaves.wavestyle", "mwarcs", "mwarcs", "mwsilk", "mwboth"), slider("menuwaves.opacity", 60, 5, 100), slider("menuwaves.speed", 100, 0, 250), slider("menuwaves.motion", 100, 0, 250),
            slider("menuwaves.thickness", 100, 30, 300), slider("menuwaves.glow", 100, 0, 250), slider("menuwaves.count", 5, 1, 5), color("menuwaves.color", "accent"));
        module("watermark", "hud", color("watermark.color", "accent"));
        module("keystrokes", "hud", color("keystrokes.color", "accent"), toggle("keystrokes.cps", true));
        module("potions", "hud", color("potions.color", "accent"), toggle("potions.split", true));
        module("armorwarn", "hud", color("armorwarn.color", "#ffb020"), choice("armorwarn.value", "percent", "percent", "number"), slider("armorwarn.below", 20, 5, 50));
        // Namensschilder anderer Spieler: nur Werte, die der Client ohnehin kennt; sichtbar wie im Spiel (nie durch Wände)
        module("nametags", "hud");
        module("armorhud", "hud", color("armorhud.color", "accent"), choice("armorhud.layout", "row", "row", "column", "split", "islandbar", "islandsplit", "ahclean"), toggle("armorhud.armorsplit", false), choice("armorhud.value", "percent", "none", "bar", "percent", "number"),
            toggle("armorhud.held", true), toggle("armorhud.totems", true));
        // kleine Anzeigen: Ziel-Bogen und Plaketten für Tage, Sitzung und FPS
        module("inventory", "hud", color("inventory.color", "accent"));
        module("cooldowns", "hud", color("cooldowns.color", "accent"));
        module("flighttrails", "effects", choice("flighttrails.style", "glimmer", "glimmer", "ribbon", "sparks", "stars", "smoke", "spiral", "pixels", "rainbow", "comet", "fairy", "flames", "electric", "blizzard", "cosmos", "hearts", "fxrunes", "fxpetals", "fxfeathers", "fxbubbles", "fxnebula"),
            choice("flighttrails.elytrastyle", "fxsame", "fxsame", "fxrunes", "fxpetals", "fxfeathers", "fxbubbles", "fxnebula", "glimmer", "ribbon", "fairy", "flames", "electric", "blizzard", "cosmos", "rainbow"),
            color("flighttrails.color", "#9cc8ff"), color("flighttrails.color2", "#ff9ad5"), slider("flighttrails.length", 24, 6, 60), toggle("flighttrails.projectiles", true),
            toggle("flighttrails.pearl", true), toggle("flighttrails.arrow", true), toggle("flighttrails.trident", true), toggle("flighttrails.windcharge", true),
            toggle("flighttrails.thrown", true), toggle("flighttrails.other", true), toggle("flighttrails.elytra", true));
        module("enchants", "hud", color("enchants.color", "#c8a8ff"), choice("enchants.mode", "enicons", "enicons", "enlist", "ensigns"));
        // Item-Zähler: wie viele vom gehaltenen Item (und Pfeile für Bogen/Armbrust, Raketen für die Elytra) im Inventar sind
        module("debuginfo", "hud", color("debuginfo.color", "accent"), toggle("debuginfo.ping", true), toggle("debuginfo.direction", true), toggle("debuginfo.speed", true));
        module("notifications", "hud", color("notifications.color", "accent"));
        module("hotkeys", "hud", color("hotkeys.color", "accent"));
        module("playtime", "hud", color("playtime.color", "accent"), toggle("playtime.clock", true));
        module("itemcounter", "hud", color("itemcounter.color", "accent"), toggle("itemcounter.ammo", true), toggle("itemcounter.blocks", true));
        module("statusbars", "hud", choice("statusbars.health", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons", "pixel", "minimal"), color("statusbars.healthcolor", "#ff4d5e"),
            choice("statusbars.food", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons", "pixel", "minimal"), color("statusbars.foodcolor", "#ffb020"),
            choice("statusbars.foodicon", "drumstick", "drumstick", "mushroom", "moon", "gem", "apple", "heart"),
            choice("statusbars.armor", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons", "pixel", "minimal"), color("statusbars.armorcolor", "#9cc8ff"),
            choice("statusbars.xp", "gradient", "vanilla", "bar", "gradient", "rainbow", "striped", "vine", "dotted"), color("statusbars.xpcolor", "#7cff6a"), color("statusbars.xpcolor2", "#4fe3ff"),
            choice("statusbars.level", "clean", "vanilla", "clean", "outline", "hidden"),
            color("statusbars.emptycolor", "#3a3a42"), color("statusbars.absorbcolor", "#ffd23f"), toggle("statusbars.lowpulse", true));
        module("hitcounter", "hud", color("hitcounter.color", "accent"));
        module("effectnotify", "hud", color("effectnotify.color", "accent"));
        module("lowhp", "hud", color("lowhp.color", "#ff3b50"), slider("lowhp.threshold", 6, 2, 14),
            toggle("lowhp.tint", true));
        // Truhen, Fässer, Shulker: Welt bleibt sichtbar, Fenster seitlich, eigener Look, die geöffnete Truhe leuchtet
        module("hotbar", "hud", choice("hotbar.style", "hbauto", "hbauto", "sakura", "glass", "smoke", "dark", "light", "outline", "minimal", "hbgame"), slider("hotbar.hbslot", 16, 12, 20),
            slider("hotbar.hbround", 4, 0, 10), slider("hotbar.opacity", 100, 10, 100), color("hotbar.color", "accent"), toggle("hotbar.hbxp", true));
        module("invstyle", "hud", choice("invstyle.style", "hbauto", "hbauto", "sakura", "glass", "smoke", "dark", "light", "frost", "outline", "neon", "carbon", "minimal"),
            slider("invstyle.invslot", 16, 12, 18), slider("invstyle.opacity", 100, 30, 100), color("invstyle.color", "accent"));
        module("chestview", "hud", choice("chestview.style", "frost", "frost", "glass", "smoke", "outline", "dark", "light", "neon", "minimal", "carbon"), choice("chestview.side", "right", "center", "right", "left"),
            toggle("chestview.sideview", true), toggle("chestview.highlight", true), color("chestview.color", "accent"));
        module("cps", "hud", color("cps.color", "accent"));
        module("streak", "hud", color("streak.color", "accent"));
        module("totems", "hud", color("totems.color", "#ffd23f"));
        module("speed", "hud", color("speed.color", "accent"));
        module("compass", "hud", color("compass.color", "accent"), toggle("compass.server", true));
        module("scoreboard", "hud", color("scoreboard.color", "accent"), toggle("scoreboard.numbers", false), slider("scoreboard.size", 100, 50, 150));
        module("bossbar", "hud", choice("bossbar.mode", "compact", "compact", "hide"), color("bossbar.color", "accent"), slider("bossbar.size", 80, 50, 130));
        module("paperdoll", "hud", slider("paperdoll.size", 30, 15, 60));
        module("hitmarker", "hud", color("hitmarker.color", "#ffffff"),
            choice("hitmarker.style", "cross", "cross", "brackets", "circle", "text"), choice("hitmarker.colormode", "custom", "custom", "accent", "health"), toggle("hitmarker.crit", true), color("hitmarker.critcolor", "#ffd23f"), slider("hitmarker.size", 100, 50, 250), slider("hitmarker.duration", 260, 100, 1000));
        module("crosshair", "hud", color("crosshair.color", "accent"), choice("crosshair.shape", "cross", "cross", "dot", "ring"),
            slider("crosshair.size", 4, 2, 12),
            slider("crosshair.gap", 3, 0, 12), slider("crosshair.thickness", 2, 1, 6), toggle("crosshair.dynamic", false), slider("crosshair.expansion", 100, 20, 300), toggle("crosshair.hover", true), color("crosshair.hovercolor", "#ff4d5e"),
            toggle("crosshair.reload", true), choice("crosshair.reloadstyle", "ring", "ring", "bar", "sides", "dots"), color("crosshair.reloadcolor", "accent"),
            slider("crosshair.reloadsize", 10, 5, 30), slider("crosshair.reloadthick", 2, 1, 5), toggle("crosshair.reloadready", true));

        module("targetfx", "effects", choice("targetfx.mode", "ghosts", "orbits", "orbitcrystals", "ghosts", "cards", "pointers", "ring", "marker", "contour", "crystals", "nova", "cube", "halo", "spiral", "brackets", "eclipse", "starfall", "crystalrelay"),
            color("targetfx.color", "#8fc4ff"), color("targetfx.color2", "#ffffff"), color("targetfx.hit", "#ff3b50"), slider("targetfx.speed", 100, 20, 250), slider("targetfx.size", 100, 60, 160),
            slider("targetfx.count", 8, 3, 16), slider("targetfx.height", 100, 40, 160), slider("targetfx.spin", 100, 0, 300), toggle("targetfx.glow", true),
            slider("targetfx.crystals", 28, 6, 64), choice("targetfx.crystalstyle", "neon", "neon", "glass", "solid", "shards", "prismhelix", "corona"),
            choice("targetfx.whirl", "always", "always", "onhit", "off"), slider("targetfx.whirlduration", 1000, 200, 3000), color("targetfx.whirlcolor", "#ffffff"),
            slider("targetfx.whirlsize", 100, 40, 250), slider("targetfx.whirlarms", 7, 3, 12), slider("targetfx.whirlspeed", 100, 0, 300),
            toggle("targetfx.heat", true), slider("targetfx.heatstrength", 50, 0, 100));
        module("particles", "effects", choice("particles.shape", "mix", "mix", "shards", "arcs", "stars", "circles", "cubes", "diamonds", "hearts", "streaks", "loops", "triangles", "notes", "hanzi", "crowns", "dollars", "bolts", "snowflakes", "lines", "cards"), color("particles.color", "accent"),
            color("particles.color2", "#8fc4ff"), color("particles.color3", "#ff8fd8"), choice("particles.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("particles.saturation", 100, 0, 150), slider("particles.brightness", 100, 20, 150), slider("particles.colorspeed", 100, 0, 300),
            slider("particles.amount", 18, 4, 60), slider("particles.size", 100, 40, 250), slider("particles.spread", 100, 30, 250),
            slider("particles.gravity", 100, -50, 200), slider("particles.glow", 60, 0, 100), slider("particles.life", 900, 300, 2500),
            toggle("particles.onhit", true), toggle("particles.ontotem", false), toggle("particles.onwalk", false), slider("particles.walkamount", 10, 1, 40),
            choice("particles.mode", "normal", "normal", "explode", "dissolve", "soul", "ash"), toggle("particles.onidle", false), slider("particles.idleamount", 25, 5, 100), toggle("particles.onkill", false));
        module("jump", "effects", choice("jump.style", "ring", "ring", "neonring", "starburst", "ringburst", "blockwave", "shaderwave", "hoarfrost", "lotus", "star", "cube", "hexagon", "ripples", "burst", "wavy", "fountain", "flower", "grid", "diamond", "lightning", "circle2", "flexible", "leeches", "wave"), color("jump.color", "accent"),
            color("jump.color2", "#8fc4ff"), slider("jump.radius", 18, 8, 40),
            slider("jump.duration", 900, 300, 2500), choice("jump.animation", "normal", "normal", "elastic", "back"), choice("jump.colormode", "gradient", "single", "gradient", "rainbow"), toggle("jump.glow", false),
            slider("jump.thickness", 100, 30, 300), slider("jump.turbulence", 30, 0, 200), slider("jump.radius2", 60, 20, 95), slider("jump.filings", 100, 20, 300), slider("jump.glowheight", 60, 10, 250), slider("jump.glowopacity", 70, 0, 100), choice("jump.wavecolor", "first", "first", "second"));
        // Sterne fallen aus dem Schritt und glimmen am Boden aus
        module("stardust", "effects", color("stardust.color", "accent"), color("stardust.color2", "#ffffff"), slider("stardust.amount", 14, 2, 60), slider("stardust.size", 100, 40, 300),
            slider("stardust.lifetime", 3, 1, 10), toggle("stardust.sdidle", true));
        module("trails", "cosmetics", choice("trails.style", "ribbon", "ribbon", "line", "comet", "wave", "double", "dots", "stars", "circles", "cubes", "sparkle", "notes", "hanzi",
                "helix", "flame", "rainbow", "hoops", "dash", "ghosts", "aether"), choice("trails.position", "behind", "behind", "feet", "hands"), color("trails.color", "#8f7bff"),
            color("trails.color2", "#4fe3ff"), color("trails.color3", "#ffd27a"), choice("trails.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("trails.saturation", 100, 0, 150), slider("trails.brightness", 100, 20, 150), slider("trails.colorspeed", 100, 0, 300),
            slider("trails.length", 30, 8, 80), slider("trails.width", 100, 40, 200), toggle("trails.firstperson", false),
            choice("trails.who", "self", "self", "friends", "players"), slider("trails.distance", 32, 8, 64));
        module("hat", "cosmetics", color("hat.color", "accent"), slider("hat.size", 55, 30, 90),
            choice("hat.mode", "normal", "normal", "gradient", "outline", "ghosts", "ghosts2", "ghosts3"), color("hat.color2", "#4fe3ff"), choice("hat.display", "self", "self", "friends", "players"), slider("hat.height", 50, 20, 120), slider("hat.speed", 100, 0, 300), slider("hat.opacity", 100, 20, 100), toggle("hat.always", false),
            slider("hat.padding", 0, 0, 60), slider("hat.trail", 4, 2, 8), slider("hat.coloroffset", 0, 0, 100));
        module("wardenflash", "effects", color("wardenflash.color", "#ffffff"));
        module("hitcolor", "effects", color("hitcolor.color", "#ff3b50"), choice("hitcolor.style", "solid", "solid", "pulse", "burn"), color("hitcolor.color2", "#ffffff"),
            slider("hitcolor.strength", 100, 20, 140), slider("hitcolor.duration", 600, 150, 2000));
        module("tnttimer", "effects");
        module("killfx", "effects", choice("killfx.style", "ghost", "ghost", "pillar", "shatter", "cubes", "vortex", "lightning", "nova", "soul", "risingrings", "dissolve", "grave", "confetti", "implode", "wave", "frag", "cards", "icestatue"), choice("killfx.who", "target", "target", "all"),
            color("killfx.color", "accent"), color("killfx.color2", "#8fc4ff"),
            slider("killfx.size", 100, 50, 200), slider("killfx.duration", 100, 50, 250), toggle("killfx.nomobs", false), toggle("killfx.totem", false), toggle("killfx.sound", true),
            slider("killfx.density", 100, 20, 250));
        module("worldparticles", "effects", choice("worldparticles.style", "cubes", "cubes", "minicubes", "starfield", "fallbig", "fallsmall", "glow", "snow", "fireflies", "embers", "bubbles", "leaves", "petals", "sparkles", "dust", "notes", "hanzi", "hearts", "crowns", "dollars", "bolts", "diamonds", "triangles", "flakes", "lines", "cubeburst", "stars", "stars2", "glows", "twinkles", "swords", "mixed", "wpfrost", "souls", "lanterns", "meteors", "lineglyphs", "glassdust", "polardrift"), toggle("worldparticles.addbig", false), toggle("worldparticles.addsmall", false), color("worldparticles.color", "#9cc8ff"), color("worldparticles.color2", "#ffffff"),
            color("worldparticles.color3", "#ffd27a"), choice("worldparticles.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("worldparticles.saturation", 100, 0, 150), slider("worldparticles.brightness", 100, 20, 150), slider("worldparticles.colorspeed", 100, 0, 300),
            slider("worldparticles.amount", 220, 20, 400), slider("worldparticles.reach", 110, 20, 200),
            choice("worldparticles.animation", "hover", "hover", "pendulum", "tumble", "pulse"), slider("worldparticles.animspeed", 100, 20, 300), slider("worldparticles.animstrength", 100, 0, 200), slider("worldparticles.size", 100, 40, 300), slider("worldparticles.lifetime", 8, 2, 30), slider("worldparticles.glowsize", 100, 0, 250), toggle("worldparticles.physics", false), toggle("worldparticles.animalpha", true), toggle("worldparticles.randomcolor", false),
            choice("worldparticles.glowtype", "type1", "type1", "type2"));
        module("cubefield", "effects", choice("cubefield.layout", "cfsky", "cfsky", "cfring"), choice("cubefield.colormode", "custom", "accent", "custom", "random"),
            color("cubefield.color", "#9cc8ff"), slider("cubefield.count", 22, 4, 60), slider("cubefield.size", 100, 40, 250), slider("cubefield.cfrange", 16, 6, 32));
        module("fireflies", "effects", choice("fireflies.colormode", "custom", "random", "custom", "accent"), color("fireflies.color", "#d8ff6a"),
            toggle("fireflies.darktrail", false), toggle("fireflies.glow", true), slider("fireflies.spawndelay", 200, 50, 1000));
        module("bowcharge", "effects", choice("bowcharge.style", "bcring", "bcring", "bcfocus", "bcwings", "bcdots", "bcbar", "bcarrow"), toggle("bowcharge.firstperson", true), toggle("bowcharge.thirdperson", true), toggle("bowcharge.pulse", true),
            color("bowcharge.color", "accent"), slider("bowcharge.brightness", 100, 20, 150), slider("bowcharge.size", 100, 50, 200),
            slider("bowcharge.strands", 6, 2, 12), slider("bowcharge.pulseduration", 600, 200, 1500));
        module("hitwave", "effects", color("hitwave.color", "#4fe3ff"), slider("hitwave.speed", 100, 30, 300), slider("hitwave.radius", 24, 8, 64),
            toggle("hitwave.blockpulse", true), slider("hitwave.brightness", 80, 20, 150), toggle("hitwave.glow", true));
        module("tntwave", "effects", color("tntwave.color", "#ffb347"), slider("tntwave.strength", 100, 20, 200), slider("tntwave.radius", 8, 3, 20),
            slider("tntwave.duration", 900, 300, 2000));
        module("hiteffect", "effects", choice("hiteffect.mode", "hecrystals", "hecrystals", "bubble", "sphere", "marker", "spiral", "fracture", "shrink", "crescent", "claws", "bloom", "impactnova", "shader"),
            choice("hiteffect.colormode", "custom", "accent", "custom", "enemy"), color("hiteffect.color", "#8fc4ff"), color("hiteffect.color2", "#ffd23f"),
            slider("hiteffect.size", 100, 40, 250), toggle("hiteffect.glow", true), toggle("hiteffect.critsonly", false),
            choice("hiteffect.shaderstyle", "glass", "glass", "liquid", "lens"), slider("hiteffect.shaderduration", 450, 150, 1500), slider("hiteffect.shaderradius", 30, 10, 100),
            slider("hiteffect.wavestrength", 60, 0, 100), slider("hiteffect.rim", 70, 0, 100), sound("hiteffect.sound", "off"), slider("hiteffect.volume", 70, 0, 100),
            slider("hiteffect.appear", 80, 0, 800), slider("hiteffect.display", 200, 0, 1500), slider("hiteffect.disappear", 250, 50, 1500), slider("hiteffect.alpha", 100, 10, 100), toggle("hiteffect.scaleanim", true), slider("hiteffect.markersize", 100, 50, 250), toggle("hiteffect.hecracks", true), toggle("hiteffect.slash", false), slider("hiteffect.slashsize", 100, 40, 250), slider("hiteffect.slashtime", 220, 80, 800), toggle("hiteffect.ring", false), slider("hiteffect.ringglow", 60, 0, 100), slider("hiteffect.ringtime", 400, 100, 1500), slider("hiteffect.ringradius", 100, 30, 300), color("hiteffect.ringcolor", "accent"));
        module("deathmark", "effects", color("deathmark.color", "#ff4d5e"), slider("deathmark.lifetime", 30, 5, 300), toggle("deathmark.players", true), toggle("deathmark.mobs", false));
        module("playerglow", "effects", choice("playerglow.scope", "target", "self", "target", "players", "plmobs"), choice("playerglow.style", "outline", "outline", "glow"),
            choice("playerglow.colormode", "custom", "basic", "custom", "rainbow", "team"), color("playerglow.color", "accent"),
            slider("playerglow.width", 8, 2, 20), slider("playerglow.softness", 60, 0, 100), slider("playerglow.brightness", 70, 10, 100));
        // Freunde (und Gruppe) leuchten, nur wenn sichtbar
        module("fireaura", "effects", choice("fireaura.style", "opalflow", "opalflow", "flames", "glow", "faclean", "fireveil", "fasilk"), color("fireaura.color", "#b9c8ff"), color("fireaura.hit", "#ff3b50"), color("fireaura.color2", "#ffffff"), toggle("fireaura.hand", true),
            choice("fireaura.who", "target", "off", "target", "players"), slider("fireaura.size", 100, 50, 200), slider("fireaura.intensity", 80, 10, 100),
            slider("fireaura.height", 55, 0, 100), slider("fireaura.speed", 40, 0, 100), slider("fireaura.sway", 60, 0, 100));
        module("crystalaura", "effects", choice("crystalaura.style", "halo", "halo", "cryorbit", "crysigil", "cryaurora", "crybloom", "cryhelix", "crystar", "prism", "pulse"), color("crystalaura.color", "#c8a8ff"),
            color("crystalaura.color2", "#ffffff"), slider("crystalaura.size", 100, 50, 200),
            toggle("crystalaura.burst", true),
            slider("crystalaura.opacity", 100, 20, 100), slider("crystalaura.outline", 100, 30, 300), slider("crystalaura.glow", 100, 0, 200),
            slider("crystalaura.outlineopacity", 100, 0, 100));
        // Tränke funkeln im Inventar und in der Hand
        module("potionfx", "hand", toggle("potionfx.slots", true), toggle("potionfx.hand", true), slider("potionfx.amount", 100, 30, 250));
        module("itemswap", "hand", slider("itemswap.speed", 100, 40, 250));
        module("cape", "cosmetics", choice("cape.design", "whitevisuals", "whitevisuals", "orbit", "raster", "cape_mono", "cape_blade", "cape_night", "cape_silver",
            "cape_eclipse", "cape_wave", "cape_grid", "cape_constellation", "cape_split", "cape_aurora", "cape_sunset", "cape_circuit"));
        module("elytraskin", "cosmetics", choice("elytraskin.design", "ely_aetheris", "ely_aetheris", "ely_noir", "ely_angel", "ely_phoenix", "ely_sakura", "ely_raven", "ely_dragon", "ely_void", "ely_frost", "ely_emerald", "ely_aurora", "ely_galaxy", "ely_mecha", "ely_butterfly"));
        // Cosmetics der Website (Shop und Launcher), als Voxel-Modelle am eigenen Spieler
        module("picture", "cosmetics", choice("picture.image", "heart", "heart", "star", "crown", "ghost", "flame", "moon", "custom"), choice("picture.target", "self", "self", "friends", "all"),
            slider("picture.size", 100, 40, 250), slider("picture.height", 20, 0, 150), toggle("picture.spin", false));
        module("wings", "cosmetics", choice("wings.design", "wing_aetheris", "verdant", "sunstrike", "nightshade", "crimson", "raven", "basalt", "glacier", "blossom", "seraph", "obsidian", "sapphire", "wing_dragon", "wing_phoenix", "wing_butterfly", "wing_mecha", "wing_aetheris", "wing_noir", "wing_glass", "polarwing", "emberwing", "lilacwing", "tidewing", "angelwing", "aetherwing", "aurorawing", "voidwing", "sakurawing", "stormwing", "goldwing", "bloodwing", "frostwing", "nebulawing"), toggle("wings.flap", true),
            color("wings.tint", "#ff3b50"), slider("wings.tintstrength", 0, 0, 100));
        module("headwear", "cosmetics", choice("headwear.design", "hat_aetheris", "catears", "foxears", "bandana", "pumpkinwitch", "voidcap", "limeslime", "springfruit", "halo", "stoneguard", "desertmask", "deepsea", "bearcap", "rustplate", "capybara", "chicken", "frogking", "sheep",
            "crown", "wizard", "mushroom", "headphones", "cowboy", "astronaut", "hat_aetheris", "hat_aurorahalo", "hat_beanie", "hat_visor", "hat_frostcrown", "hat_horns", "hat_antlers", "hat_samurai", "hat_tophat", "hat_flowers", "hat_wolf", "hat_planet"),
            toggle("headwear.particles", true), color("headwear.color", "#8fc4ff"), color("headwear.tint", "#8fc4ff"), slider("headwear.tintstrength", 0, 0, 100));
        module("backpack", "cosmetics", choice("backpack.design", "pack_aetheris", "pack_silver", "pack_moon", "pack_bolt", "pack_signal", "pack_flame", "pack_jungle", "pack_zigzag", "pack_star", "pack_heart", "pack_aetheris", "pack_galaxy", "pack_crystal", "pack_ember", "pack_neon", "pack_sakura", "pack_crown", "pack_snow", "pack_wave", "pack_comet"), color("backpack.tint", "#8fc4ff"), slider("backpack.tintstrength", 0, 0, 100));
        module("mood", "cosmetics", choice("mood.design", "mood_happy", "mood_happy", "mood_angry", "mood_sad", "mood_love", "mood_wow", "mood_cool"), toggle("mood.icon", true));
        module("helditem", "cosmetics", choice("helditem.design", "item_aetherblade", "tidebreaker", "item_lantern", "item_staff", "item_katana", "item_torch", "item_rose", "item_wand", "item_scythe", "item_spear", "item_orb", "item_blossom", "item_aetherblade", "item_auroratwin", "item_iceaxe", "item_moonstaff", "item_book", "item_fan", "item_umbrella", "item_feather", "item_hammer", "item_dagger", "item_crossbolt", "item_snowglobe"), color("helditem.tint", "#8fc4ff"), slider("helditem.tintstrength", 0, 0, 100));
        // Hüte auf Mobs (nur bei dir): benannte, alle Tiere oder alle; eigene Größe und Einfärbung
        module("mobcosmetics", "cosmetics", choice("mobcosmetics.mobs", "named", "named", "animals", "all"), choice("mobcosmetics.hat", "crown", "crown", "halo", "catears", "foxears",
            "bandana", "pumpkinwitch", "voidcap", "limeslime", "springfruit", "stoneguard", "desertmask", "deepsea", "bearcap", "rustplate", "capybara", "chicken", "frogking",
            "sheep", "wizard", "mushroom", "headphones", "cowboy", "astronaut", "hat_aetheris", "hat_aurorahalo", "hat_beanie", "hat_visor", "hat_frostcrown", "hat_horns", "hat_antlers", "hat_samurai", "hat_tophat", "hat_flowers", "hat_wolf", "hat_planet"), slider("mobcosmetics.size", 100, 50, 200),
            color("mobcosmetics.tint", "#ffd23f"), slider("mobcosmetics.tintstrength", 0, 0, 100));
        module("aura", "cosmetics", choice("aura.style", "stars", "stars", "snow", "orbit", "embers", "runes", "hearts", "galaxy", "bubbles", "petals", "lightning", "rings", "aetheris", "starcrown", "comets", "constellation", "halolight", "vortex", "wisps", "feathers", "pulse"), color("aura.color", "#dff3fb"), color("aura.color2", "#4be0b0"));
        module("armorfx", "cosmetics", choice("armorfx.style", "glow", "glow", "heartbeat", "energy", "glint", "shimmer", "wave", "rainbow", "frost", "ember", "duo"), color("armorfx.color", "accent"),
            color("armorfx.color2", "#ffffff"), slider("armorfx.intensity", 55, 10, 100), slider("armorfx.speed", 100, 30, 250),
            color("armorfx.tint", "accent"), slider("armorfx.tintstrength", 25, 0, 100), choice("armorfx.who", "players", "self", "players"));
        // Krit-Effekt: mehr Funken, ein Zeichen in der Mitte der Hitbox und ein eigener Klang
        module("critfx", "effects", choice("critfx.style", "star", "star", "claws", "slash", "burst", "cross", "bolt", "shards", "flare", "spiral", "comic"), color("critfx.color", "#ffd23f"),
            color("critfx.color2", "#ffffff"), slider("critfx.size", 100, 50, 200), sound("critfx.sound", "crystal"), toggle("critfx.particles", true));
        module("breadcrumbs", "effects", toggle("breadcrumbs.firstperson", false), choice("breadcrumbs.style", "line", "line", "ribbon", "dots", "arrows", "dashes", "footsteps", "wave", "sparkle"),
            color("breadcrumbs.color", "#8fc4ff"), slider("breadcrumbs.length", 800, 100, 3000), slider("breadcrumbs.lifetime", 30, 5, 300));
        module("itemphysics", "effects");
        // Chunks fahren beim Laden von oben oder unten an ihren Platz
        module("chunkanim", "world", choice("chunkanim.style", "fromtop", "fromtop", "frombottom", "mixed"), slider("chunkanim.duration", 800, 200, 3000),
            slider("chunkanim.height", 24, 4, 64));
        module("chunkborders", "world", choice("chunkborders.style", "grid", "grid", "walls", "corners", "glow"), choice("chunkborders.show", "f3b", "f3b", "always"),
            color("chunkborders.color", "accent"), color("chunkborders.color2", "#ffd27a"), slider("chunkborders.opacity", 60, 10, 100));
        module("hitboxes", "effects", choice("hitboxes.style", "lines", "lines", "softglow", "neon", "pulse", "scan", "corners", "dashed", "hologram", "rainbow", "gradient"),
            choice("hitboxes.show", "f3b", "f3b", "always"), choice("hitboxes.targets", "all", "all", "players", "mobs", "target"), slider("hitboxes.thickness", 4, 1, 12),
            color("hitboxes.color", "#ffffff"), color("hitboxes.color2", "accent"), toggle("hitboxes.fill", true), color("hitboxes.fillcolor", "accent"),
            slider("hitboxes.fillopacity", 18, 0, 80), color("hitboxes.targetcolor", "#ff4d5e"), toggle("hitboxes.eyes", true));
        // Reichweite nur anzeigen: Ring am Boden, die Reichweite selbst bleibt die des Spiels
        module("hitrange", "effects", toggle("hitrange.hrown", true), toggle("hitrange.hrenemy", true), choice("hitrange.targets", "players", "players", "target"),
            color("hitrange.hrowncolor", "#ffffff"), color("hitrange.hrenemycolor", "#ff4d5e"), slider("hitrange.thickness", 4, 1, 12), slider("hitrange.opacity", 85, 10, 100));
        // Wirkungsbereiche der Fallen und Spezialgegenstände in der eigenen Hand (Zones), nur auf dem jeweiligen Server
        module("funtime", "effects", color("funtime.color", "#8fc4ff"), toggle("funtime.invest", false),
            slider("funtime.investamount", 100, 1, 5000), slider("funtime.investevery", 10, 1, 120));
        module("holyworld", "effects", color("holyworld.color", "#ffd27a"), slider("holyworld.trapradius", 3, 1, 15));
        module("totempop", "effects", choice("totempop.style", "tpmatch", "tpmatch", "classic", "tpnova", "tpphoenix", "tpgalaxy", "tpsakura", "tpsigil", "tpfrost", "tpglitch", "tpsoul", "halo", "shards", "spiral", "stars", "wings"), toggle("totempop.small", true), slider("totempop.size", 35, 15, 80), toggle("totempop.burst", true),
            toggle("totempop.anim", true), slider("totempop.tilt", 22, 5, 45), slider("totempop.speed", 100, 50, 200), slider("totempop.stay", 180, 100, 300),
            color("totempop.color", "#ffd23f"), color("totempop.color2", "#4dff88"), sound("totempop.sound", "shimmer"), toggle("totempop.flash", true),
            color("totempop.flashcolor", "#ffd23f"));
        // Andere Spieler in eigenem Look (nur Darstellung, Tiefentest bleibt)
        module("playerstyle", "effects", choice("playerstyle.style", "ghost", "ghost", "phantom", "shadow", "glass", "hologram", "statue", "gold", "custom"),
            choice("playerstyle.who", "all", "all", "others", "friends"), slider("playerstyle.opacity", 100, 20, 100), color("playerstyle.color", "#9fb4ff"));
        module("damagenumbers", "effects", color("damagenumbers.color", "accent"), toggle("damagenumbers.heal", true), color("damagenumbers.healcolor", "#4dff88"));
        // Herzen über Spielern und Mobs, nur bei freier Sicht
        module("healthhearts", "effects", choice("healthhearts.show", "all", "all", "players", "mobs"), choice("healthhearts.style", "hhrow", "hhrow", "hhcompact"), slider("healthhearts.sight", 24, 6, 40),
            slider("healthhearts.size", 100, 50, 180), toggle("healthhearts.hurtonly", false));
        module("healthbar", "effects", color("healthbar.color", "#ff4d5e"), choice("healthbar.show", "target", "target", "players"));
        module("blockfx", "effects", toggle("blockfx.break", true), choice("blockfx.breakstyle", "edges", "edges", "shatter", "implode", "rings", "dust"),
            toggle("blockfx.place", true), choice("blockfx.placestyle", "edges", "edges", "fall", "ripple", "flash", "scan"), color("blockfx.color", "accent"));
        // Eigener Rahmen um den anvisierten Block statt des schwarzen des Spiels: folgt der Form (Treppen, Stufen …)
        module("blockoutline", "effects", choice("blockoutline.style", "line", "line", "energy", "neon", "dashed", "corners", "breathe", "rainbow", "gradient", "pastel"),
            color("blockoutline.color", "#ff5a36"), color("blockoutline.color2", "#8fc4ff"), slider("blockoutline.width", 100, 50, 300), toggle("blockoutline.glow", true),
            choice("blockoutline.target", "block", "block", "face"), slider("blockoutline.tint", 0, 0, 60));
        module("blockoverlay", "effects", choice("blockoverlay.style", "boaurora", "boaurora", "boveins", "bostripes", "bogrid", "bofill", "fill", "glass", "pulse", "corners", "scan", "lightning", "bowaves", "boripple", "boplasma", "boliquid", "bohex", "borunes", "bogalaxy"), color("blockoverlay.color", "accent"),
            color("blockoverlay.color2", "#b79cff"), slider("blockoverlay.opacity", 42, 5, 100), slider("blockoverlay.boscale", 100, 40, 250), slider("blockoverlay.speed", 100, 10, 300), toggle("blockoverlay.boedges", true), toggle("blockoverlay.bosmooth", true));

        module("sky", "world", color("sky.color", "#1a1440"),
            choice("sky.time", "night", "server", "sunrise", "day", "sunset", "night", "cycle"),
            choice("sky.preset", "saturn", "none", "saturn", "aurora", "nebula", "galaxy", "dusk", "lava", "space", "halloween", "skglass", "starlight", "twilight", "golden", "cyber", "void", "eclipse", "sunsetfade", "ocean", "candy", "toxic", "ember", "polar", "frostdawn", "storm", "rift", "pulsar", "pearl", "cloudyhorizon", "juice", "origin", "cloudnebula", "moonlit", "ionveil", "magnetstorm", "skthunder", "skcrimson", "sksakura", "skjade"), toggle("sky.sklightning", true), slider("sky.size", 100, 50, 200), slider("sky.softness", 50, 0, 100),
            toggle("sky.custom", false), color("sky.primary", "#ffffff"), color("sky.secondary", "#8fb4ff"), slider("sky.speed", 100, 0, 300),
            slider("sky.brightness", 80, 10, 150), slider("sky.contrast", 50, 0, 100), slider("sky.fade", 1500, 0, 6000),
            color("sky.tint", "#ffffff"), slider("sky.tintstrength", 0, 0, 100), slider("sky.saturation", 100, 0, 200), slider("sky.stars", 100, 0, 200),
            slider("sky.starsize", 100, 40, 250),
            color("sky.worldtint", "#ffb070"), slider("sky.worldtintstrength", 0, 0, 100),
            slider("sky.cycle", 10, 1, 60));
        // Nebel: eigene Farbe und Sichtweite, getrennt vom Himmel
        module("fog", "world", color("fog.fog", "#4a3a80"), slider("fog.fogdistance", 100, 25, 100));
        // Vögel, die hoch über dem Spieler kreisen (nur Darstellung)
        module("colorgrade", "world", slider("colorgrade.strength", 100, 0, 100), slider("colorgrade.exposure", 100, 0, 200), slider("colorgrade.contrast", 100, 0, 200),
            slider("colorgrade.saturation", 110, 0, 200), slider("colorgrade.vibrance", 100, 0, 200), slider("colorgrade.gamma", 100, 0, 200),
            slider("colorgrade.temperature", 100, 0, 200), slider("colorgrade.tint", 100, 0, 200), slider("colorgrade.sharpness", 0, 0, 100), slider("colorgrade.vignette", 0, 0, 100));
        module("fogglow", "world", color("fogglow.color", "#b8c8e0"), slider("fogglow.start", 40, 0, 95), slider("fogglow.distance", 50, 5, 100),
            slider("fogglow.glow", 50, 0, 100), slider("fogglow.softness", 50, 0, 100));
        module("fogblur", "world", slider("fogblur.strength", 60, 5, 100), slider("fogblur.blurstart", 20, 0, 95), slider("fogblur.blurlength", 45, 5, 100), toggle("fogblur.blursky", true));
        module("atmosphere", "world", choice("atmosphere.season", "off", "off", "winter", "spring", "summer", "autumn", "halloween"),
            choice("atmosphere.mode", "full", "full", "fog", "rays"), choice("atmosphere.palette", "dawn", "dawn", "twilight", "accent", "custom"),
            color("atmosphere.hazecolor", "#f3c9a0"), color("atmosphere.raycolor", "#ffd9a0"), slider("atmosphere.density", 50, 0, 100), slider("atmosphere.height", 40, 0, 100),
            slider("atmosphere.rays", 60, 0, 100), slider("atmosphere.saturation", 100, 0, 200), slider("atmosphere.softness", 40, 0, 100),
            toggle("atmosphere.nighthaze", true), toggle("atmosphere.moonhaze", true), slider("atmosphere.bokeh", 70, 0, 100), slider("atmosphere.lensflare", 65, 0, 100), slider("atmosphere.sunglow", 40, 0, 100), slider("atmosphere.horizon", 30, 0, 100), slider("atmosphere.warm", 0, 0, 100), slider("atmosphere.cool", 0, 0, 100),
            // Werte je Jahreszeit (nur sichtbar, wenn oben eine gewählt ist)
            color("seasons.wintertint", "#bcd8ff"), slider("seasons.winterfog", 35, 0, 100), slider("seasons.winterparticles", 60, 0, 100), slider("seasons.wintercontrast", 50, 0, 100),
            color("seasons.springtint", "#ffe4f0"), slider("seasons.springfog", 25, 0, 100), slider("seasons.springparticles", 45, 0, 100), slider("seasons.springcontrast", 45, 0, 100),
            color("seasons.summertint", "#ffe0a8"), slider("seasons.summerfog", 5, 0, 100), slider("seasons.summerparticles", 30, 0, 100), slider("seasons.summercontrast", 60, 0, 100),
            color("seasons.autumntint", "#ffb870"), slider("seasons.autumnfog", 40, 0, 100), slider("seasons.autumnparticles", 50, 0, 100), slider("seasons.autumncontrast", 55, 0, 100),
            color("seasons.halloweentint", "#dfb4ff"), slider("seasons.halloweenfog", 55, 0, 100),
            slider("seasons.halloweenparticles", 50, 0, 100), slider("seasons.halloweencontrast", 68, 0, 100),
            slider("seasons.winterground", 90, 0, 100), slider("seasons.winterwind", 55, 0, 160),
            slider("seasons.springground", 55, 0, 100), slider("seasons.springwind", 40, 0, 160),
            slider("seasons.summerground", 45, 0, 100), slider("seasons.summerwind", 25, 0, 160),
            slider("seasons.autumnground", 75, 0, 100), slider("seasons.autumnwind", 70, 0, 160),
            slider("seasons.halloweenground", 60, 0, 100), slider("seasons.halloweenwind", 48, 0, 160),
            choice("seasons.quality", "medium", "low", "medium", "high"));
        module("wetworld", "world", slider("wetworld.reflection", 60, 0, 100), slider("wetworld.wetness", 40, 0, 100), slider("wetworld.softness", 30, 0, 100),
            slider("wetworld.activity", 50, 0, 100), slider("wetworld.distortion", 40, 0, 100), toggle("wetworld.splashes", true), toggle("wetworld.rainonly", false),
            choice("wetworld.quality", "medium", "low", "medium", "high"), toggle("wetworld.rainsounds", false), slider("wetworld.rainvolume", 50, 0, 100), slider("wetworld.splashstrength", 100, 30, 300), slider("wetworld.wavelife", 1, 1, 5));
        module("butterflies", "world", choice("butterflies.style", "normal", "normal", "void", "aura", "bfglass", "bfprismatic"), color("butterflies.color", "#8a5cff"), color("butterflies.color2", "#98eaff"), slider("butterflies.radius", 12, 4, 32), slider("butterflies.density", 30, 5, 100), slider("butterflies.size", 100, 50, 250),
            slider("butterflies.spawnrate", 100, 20, 400), slider("butterflies.auraradius", 16, 6, 60), toggle("butterflies.sparks", true));
        module("birds", "world", choice("birds.species", "ravens", "ravens", "crows", "gulls", "falcons", "owls", "doves", "mix"),
            slider("birds.amount", 18, 1, 60), slider("birds.height", 24, 6, 80), slider("birds.speed", 100, 20, 300), slider("birds.radius", 18, 6, 60),
            toggle("birds.flap", true), slider("birds.flapspeed", 100, 30, 250), choice("birds.look", "natural", "natural", "mono"), color("birds.color", "#ffffff"));
        // Mit Shaderpack zusätzlich über die Nachtsicht des Packs (siehe GameRendererMixin)
        // Himmel aufräumen: Wolken, Sonne, Mond, Sterne, Abendrot einzeln ausblenden
        module("nosky", "world", toggle("nosky.noclouds", true), toggle("nosky.nosun", false), toggle("nosky.nomoon", false), toggle("nosky.nostars", false), toggle("nosky.nosunset", false));
        module("bright", "world", choice("bright.mode", "normal", "normal", "adaptive"), slider("bright.strength", 100, 10, 100));
        module("aspect", "world", choice("aspect.ratio", "r43", "r43", "r54", "r1610", "r11"));
        module("motionblur", "world", slider("motionblur.strength", 45, 10, 90));
        module("rendertweaks", "world", toggle("rendertweaks.hurtcam", true), toggle("rendertweaks.fire", false),
            toggle("rendertweaks.water", false),
            toggle("rendertweaks.explosions", true));
        module("weather", "world", choice("weather.mode", "clear", "server", "clear", "rain", "thunder", "snow", "blizzard"), slider("weather.intensity", 100, 10, 100),
            toggle("weather.custom", false), choice("weather.rainlook", "rainclassic", "rainclassic", "raincomet"), slider("weather.range", 24, 8, 64), slider("weather.fallspeed", 100, 30, 300), slider("weather.size", 100, 40, 300), slider("weather.windspeed", 30, 0, 300), slider("weather.winddir", 45, 0, 360), color("weather.raincolor", "#a8c4ff"), color("weather.snowcolor", "#ffffff"), toggle("weather.ground", true), slider("weather.groundtime", 500, 100, 3000), slider("weather.groundsize", 100, 40, 300), toggle("weather.lightning", false), slider("weather.lightningcount", 2, 1, 6), slider("weather.lightningspeed", 100, 20, 400), toggle("weather.thunder", true), slider("weather.thundervolume", 60, 0, 100), toggle("weather.clouds", false), slider("weather.cloudamount", 30, 5, 80), slider("weather.cloudspeed", 100, 0, 400), choice("weather.cloudquality", "medium", "low", "medium", "high"), toggle("weather.removeclouds", false));
        // Nur Bildschirm-Überlagerungen; Blindheit und Dunkelheit bleiben (das wäre ein Vorteil im Kampf)
        module("nooverlay", "world", toggle("nooverlay.spyglass", true), toggle("nooverlay.portal", true),
            toggle("nooverlay.nausea", true), toggle("nooverlay.powdersnow", true),
            toggle("nooverlay.scoreboard", false), toggle("nooverlay.bossbar", false), toggle("nooverlay.breakparticles", false), toggle("nooverlay.rain", false), toggle("nooverlay.shadows", false), toggle("nooverlay.smoke", false), toggle("nooverlay.totem", false), toggle("nooverlay.vignette", false), toggle("nooverlay.holograms", false), toggle("nooverlay.waterfog", false), toggle("nooverlay.dynamicfov", false), toggle("nooverlay.titles", false),
            toggle("nooverlay.glowing", false), toggle("nooverlay.maps", false));
        module("timechanger", "world", choice("timechanger.time", "day", "sunrise", "day", "noon", "sunset", "night", "midnight"));
        module("fogdistance", "world", slider("fogdistance.start", 70, 0, 100), slider("fogdistance.end", 100, 10, 100));
        module("heathaze", "world", slider("heathaze.strength", 60, 10, 100), slider("heathaze.range", 6, 3, 12),
            toggle("heathaze.lava", true), toggle("heathaze.fire", true), toggle("heathaze.magma", true), slider("heathaze.height", 100, 20, 100), slider("heathaze.speed", 100, 20, 300),
            slider("heathaze.maxsources", 64, 4, 256));
        module("blockanim", "world", color("blockanim.color", "#ffffff"), slider("blockanim.duration", 400, 100, 1000));
        // Ohne Shaderpack (im Launcher aus): Film-Look, Dunst in der Ferne, leise Lichtpunkte; mit Shaderpack wirkungslos
        module("vanillaplus", "world", slider("vanillaplus.strength", 70, 0, 100), toggle("vanillaplus.haze", true), toggle("vanillaplus.particles", true));
        // Better Minecraft: ein Schalter für ein satteres, klareres Bild (Farbkorrektur, Schärfe, weiches Leuchten)
        module("betterminecraft", "world", choice("betterminecraft.bmlook", "bmrich", "bmrich", "natural", "bmwarm", "bmcold", "cinema"), slider("betterminecraft.strength", 100, 10, 150),
            slider("betterminecraft.bmsharp", 25, 0, 100), toggle("betterminecraft.bmglow", true));
        module("bloom", "world", slider("bloom.strength", 45, 0, 100), slider("bloom.bloomfrom", 60, 10, 95), slider("bloom.radius", 50, 10, 100));
        module("shader", "world", choice("shader.mode", "cinema", "glass", "cinema", "mono", "vivid"), slider("shader.strength", 60, 0, 100),
            toggle("shader.smooth", true));

        // Teilchen schweben um die Hand: Zaubertisch-Zeichen, Sterne, Glut …
        module("handaura", "hand", choice("handaura.style", "fxrunes", "fxrunes", "hasigil", "hawisp", "haribbon", "hapetals", "haarc", "hashards", "hamist", "stars", "hearts", "embers", "snow", "orbit"), choice("handaura.which", "haoff", "haoff", "hamain", "haboth"),
            color("handaura.color", "#ffffff"), color("handaura.color2", "accent"), slider("handaura.amount", 14, 4, 40), slider("handaura.size", 100, 40, 250), slider("handaura.speed", 100, 20, 300),
            toggle("handaura.haitem", true));
        module("camera", "hand", slider("camera.distance", 4, 1, 12), slider("camera.offset", 0, -30, 30),
            toggle("camera.smooth", false), slider("camera.smoothspeed", 80, 20, 300));
        module("animations", "hand", toggle("animations.inventory", true), toggle("animations.perspective", true), toggle("animations.pearl", true),
            slider("animations.duration", 300, 100, 1000),
            toggle("animations.tablist", true), slider("animations.listoffset", 0, 0, 60));
        module("deathcam", "hand", slider("deathcam.speed", 100, 20, 300), slider("deathcam.distance", 4, 2, 10), toggle("deathcam.banner", true), color("deathcam.color", "#ff4d5e"));
        module("viewmodel", "hand", slider("viewmodel.x", 0, -100, 100), slider("viewmodel.y", 0, -100, 100), slider("viewmodel.z", 0, -100, 100),
            slider("viewmodel.scale", 100, 30, 200), slider("viewmodel.rotx", 0, -180, 180), slider("viewmodel.roty", 0, -180, 180), slider("viewmodel.rotz", 0, -180, 180),
            slider("viewmodel.offx", 0, -100, 100), slider("viewmodel.offy", 0, -100, 100), slider("viewmodel.offz", 0, -100, 100), slider("viewmodel.offscale", 100, 30, 200),
            slider("viewmodel.offrotx", 0, -180, 180), slider("viewmodel.offroty", 0, -180, 180), slider("viewmodel.offrotz", 0, -180, 180));
        module("swing", "hand", choice("swing.style", "smooth", "vanilla", "smooth", "oldblock", "spin", "bonk", "stab", "chop", "swirl", "push", "slide", "dive", "flick", "short", "wave", "cleancut", "crisp", "pvpslash", "fluidslash", "swsilk", "swglide", "swfeather", "swdrift", "swarc", "swtap", "swdrop", "none"),
            choice("swing.pose", "posegame", "posegame", "poseclean", "poselow", "poseclose", "poseside", "posetilt", "poseflat"), slider("swing.speed", 100, 40, 200),
            slider("swing.angle", 100, 30, 200), slider("swing.tilt", 0, -45, 45), slider("swing.itemsize", 100, 50, 150), toggle("swing.onlyhit", false),
            toggle("swing.cubic", false),
            // Haltung: eigene Regler, kommen zur Vorlage (swing.pose) dazu
            slider("swing.posx", 0, -100, 100), slider("swing.posy", 0, -100, 100),
            slider("swing.posz", 0, -100, 100), slider("swing.posscale", 100, 30, 200), slider("swing.posrx", 0, -90, 90), slider("swing.posry", 0, -90, 90), slider("swing.posrz", 0, -90, 90),
            toggle("swing.posoff", false));
        module("miniitems", "hand", slider("miniitems.size", 65, 30, 100));
        module("lowfire", "hand", slider("lowfire.offset", 30, 10, 100));
        module("nohurtcam", "hand", slider("nohurtcam.strength", 0, 0, 100));
        module("equipsmooth", "hand");
        module("selfnametag", "hand");
        // Hold My Items (eigenständige Mod von sapling, von Modrinth geladen): wirkt nur mit der Mod; Lage und Größe der Hände stellen wir dazu
        module("holdmyitems", "hand", slider("holdmyitems.size", 100, 50, 160), slider("holdmyitems.x", 0, -100, 100), slider("holdmyitems.height", 0, -100, 100),
            slider("holdmyitems.z", 0, -100, 100), slider("holdmyitems.tilt", 0, -30, 30));
        // Not Enough Animations (tr7zw): der Launcher lädt die Mod beim nächsten Start von Modrinth, wenn das Modul an ist
        module("nea", "hand", slider("nea.nesmooth", 40, 0, 100), toggle("nea.nemap", true), toggle("nea.neeat", true), toggle("nea.neladder", true), toggle("nea.necrawl", true),
            toggle("nea.nerow", true), toggle("nea.nehorse", true), toggle("nea.neswap", true), toggle("nea.neelytra", true), toggle("nea.nefalling", true), toggle("nea.nefreezing", true),
            toggle("nea.neburning", true), toggle("nea.nepetting", true), toggle("nea.nehugging", true), toggle("nea.nebow", true), toggle("nea.nelantern", true),
            toggle("nea.nesheath", true), toggle("nea.nenaruto", false));
        // Eigene Schwert-Designs, nur Aussehen und nur die eigenen Schwerter
        module("swords", "hand", choice("swords.design", "inferno", "inferno", "frostbite", "voidblade", "royal", "laser", "jade", "sakura", "storm", "solar", "phantom", "crimson", "abyss", "bubblegum", "amethyst", "aqua",
            "onyx", "venom", "cosmos", "dusk", "synth", "rainbow", "ruby", "azure", "midas", "ivory"),
            toggle("swords.tools", true));
        module("totemskin", "hand", choice("totemskin.design", "aetheris", "aetheris", "phoenix", "sakura", "galaxy", "frost", "emerald", "obsidian", "angel", "copper", "candy", "knight", "shades", "mono", "neon", "crystal", "royal", "ghost", "pixel"));
        module("outline", "hand", choice("outline.mode", "glass", "glass", "flow", "outline", "aura", "space", "nebula", "gradient", "hasmoke", "hahologram", "haaurora", "hacrystal", "hachrome", "haember", "haprism", "haplasma", "hastardust", "hamarble", "hasilk", "hacaustic", "haveins"), color("outline.color", "#b58cff"),
            color("outline.color2", "#4fd8ff"), slider("outline.fill", 45, 0, 100), slider("outline.width", 3, 1, 8), slider("outline.glow", 70, 0, 100),
            toggle("outline.rainbow", false), slider("outline.rainbowspeed", 100, 20, 400));

        module("zoom", "extra", key("zoom.hold", 67), slider("zoom.level", 4, 2, 10), toggle("zoom.scroll", true), toggle("zoom.sensitivity", true), toggle("zoom.cinematic", false));
        module("freelook", "extra", key("freelook.hold", 342), choice("freelook.flmode", "flhold", "flhold", "fltoggle"), slider("freelook.fldistance", 5, 2, 12), slider("freelook.flsmooth", 35, 0, 100), toggle("freelook.flscroll", true), slider("freelook.return", 100, 30, 300));
        module("shulker", "extra", key("shulker.hold", 340), toggle("shulker.needshift", true), toggle("shulker.ground", true), toggle("shulker.hands", false));
        // Shift + linke Maustaste gedrückt über Fächer ziehen: jedes Fach einmal wie Shift-Klick
        module("fastxp", "extra", slider("fastxp.rate", 2, 1, 4), key("fastxp.hold", 0));
        // Nur auf FunTime (funtime.su): Ereignisse der Anarchien aus dem Chat und eigene Timer, reine Anzeige
        module("events", "hud");
        module("trajectories", "extra", color("trajectories.color", "#ffffff"), color("trajectories.color2", "#8fc4ff"), toggle("trajectories.marker", true), toggle("trajectories.radius", true), toggle("trajectories.info", true),
            toggle("trajectories.pearl", true), toggle("trajectories.bow", true), toggle("trajectories.crossbow", true), toggle("trajectories.trident", true), toggle("trajectories.throwables", true), toggle("trajectories.windcharge", true), toggle("trajectories.potions", true), toggle("trajectories.xp", true), toggle("trajectories.rod", true));
        module("waypoints", "extra", color("waypoints.color", "#4fe3ff"), toggle("waypoints.labels", true), toggle("waypoints.arrows", true), toggle("waypoints.arrowdistance", true),
            slider("waypoints.arrowgap", 34, 12, 120), slider("waypoints.arrowsize", 100, 50, 300), slider("waypoints.arrowopacity", 100, 10, 100), color("waypoints.arrowcolor", "#ffffff"), toggle("waypoints.friends", true), color("waypoints.friendcolor", "#7fb2ff"),
            choice("waypoints.style", "beacon", "beacon", "wppin", "wpcrystal", "wpring", "compact", "minimal"), choice("waypoints.share", "group", "group", "off"));
        module("chathelper", "extra", toggle("chathelper.stamp", true), toggle("chathelper.seconds", false), color("chathelper.stampcolor", "#6c6c76"),
            toggle("chathelper.mention", true), color("chathelper.mentioncolor", "#6dffd0"), toggle("chathelper.ping", true), toggle("chathelper.copy", true), toggle("chathelper.keep", true), toggle("chathelper.noads", false));
        module("eathelper", "extra", choice("eathelper.style", "ehfill", "ehfill", "ehframe", "ehglow", "ehdot"), color("eathelper.color", "#7be08a"),
            color("eathelper.gapple", "#ffc83d"), color("eathelper.egapple", "#d98bff"), slider("eathelper.hunger", 19, 1, 20),
            slider("eathelper.gapplehp", 14, 1, 20), slider("eathelper.egapplehp", 8, 1, 20), toggle("eathelper.best", true), toggle("eathelper.pulse", true));
        module("itemcolor", "extra", Stream.concat(Stream.of(choice("itemcolor.mark", "mkstatic", "mkstatic", "mkblink")), ITEM_COLORS.entrySet().stream()
            .flatMap(item -> Stream.of(toggle("itemcolor." + item.getKey(), true), color("itemcolor." + item.getKey() + "color", item.getValue())))).toArray(Option[]::new));
        module("auctionhelper", "extra", choice("auctionhelper.mark", "mkstatic", "mkstatic", "mkblink"), color("auctionhelper.ahcheap", "#4bff4b"), color("auctionhelper.ahbest", "#4b7bff"),
            slider("auctionhelper.ahsize", 100, 60, 160), slider("auctionhelper.ahdurability", 0, 0, 100), toggle("auctionhelper.ahpanel", true), toggle("auctionhelper.ahbuy", true),
            toggle("auctionhelper.ahunit", true), toggle("auctionhelper.ahnoshulker", false),
            toggle("auctionhelper.aharmor", false), slider("auctionhelper.aharmorprot", 5, 0, 10), toggle("auctionhelper.aharmorthorns", true), slider("auctionhelper.aharmormax", 5, 1, 100),
            toggle("auctionhelper.ahsword", false), slider("auctionhelper.ahswordsharp", 7, 0, 10), toggle("auctionhelper.ahswordknock", true), slider("auctionhelper.ahswordmax", 10, 1, 100),
            toggle("auctionhelper.ahmace", false), slider("auctionhelper.ahmacemax", 10, 1, 100));
        module("friends", "extra", color("friends.color", "#7fb2ff"), toggle("friends.panel", true));
        module("chattweaks", "extra", toggle("chattweaks.stack", true), toggle("chattweaks.history", true));
        module("cmdbinds", "extra");
        module("nameprotect", "extra", toggle("nameprotect.chat", false), toggle("nameprotect.island", false),
            toggle("nameprotect.links", false));
        module("lockslot", "extra", toggle("lockslot.slot1", true), toggle("lockslot.slot2", false), toggle("lockslot.slot3", false), toggle("lockslot.slot4", false),
            toggle("lockslot.slot5", false), toggle("lockslot.slot6", false), toggle("lockslot.slot7", false), toggle("lockslot.slot8", false), toggle("lockslot.slot9", false));
        module("scoreboardhp", "extra", toggle("scoreboardhp.fixmax", true));
        module("optimizations", "extra", choice("optimizations.mode", "low", "low", "medium", "ultra"), slider("optimizations.distance", 64, 16, 128), slider("optimizations.optview", 12, 4, 32), toggle("optimizations.optcull", true), toggle("optimizations.optfx", true));
        module("sounds", "extra", slider("sounds.explosions", 40, 0, 100), slider("sounds.hits", 100, 0, 100), slider("sounds.steps", 100, 0, 100));
        module("customfont", "extra", choice("customfont.weight", "medium", "medium", "bold"));
        module("cursor", "extra", choice("cursor.style", "arrow", "arrow", "dot", "ring", "cross"), color("cursor.color", "accent"), slider("cursor.size", 14, 8, 32));
        module("keysounds", "extra", choice("keysounds.switch", "blue", "blue", "blue2", "black", "blackpbt", "brown", "brownpbt", "red", "thock"), toggle("keysounds.keyboard", true), toggle("keysounds.mouse", true),
            toggle("keysounds.allkeys", true), slider("keysounds.volume", 50, 0, 100), slider("keysounds.boost", 0, 0, 100));
        module("customsounds", "extra", sound("customsounds.critsound", "crack"), sound("customsounds.hitsound", "off"), sound("customsounds.clicksound", "tick"),
            slider("customsounds.volume", 70, 0, 100), slider("customsounds.pitch", 100, 50, 200));
        // Fast Swap: eine Taste je PvP-Gegenstand (Swaps.ITEMS), dazu „back“ = zuletzt gewähltes Fach
        module("fastswap", "extra", Stream.of("back", "sword", "axe", "mace", "spear", "trident", "pickaxe", "pearl", "gapple", "egapple", "chorus", "potion", "drink", "xpbottle", "windcharge", "bow", "crossbow", "snowball", "rod", "cobweb", "waterbucket", "lavabucket", "flint", "obsidian", "crystal", "anchor", "glowstone", "blocks", "firework", "totem", "shield")
            .map(item -> key("fastswap." + item, 0)).toArray(Option[]::new));
        module("elytraswap", "extra", key("elytraswap.swap", 71));
        module("swapwheel", "extra", key("swapwheel.potions", 0), choice("swapwheel.wheelmode", "wheelown", "wheelpotions", "wheelown"));
        module("offhandswap", "extra", key("offhandswap.swap", 0), choice("offhandswap.osfrom", "ostalisman", "ostalisman", "ossphere"), choice("offhandswap.osto", "ossphere", "ostalisman", "ossphere"));
        // Safe Mode: kein Anarchie-Wechsel im PvP-Modus (PvpGuard)
        module("safemode", "extra");
        module("tapemouse", "extra", slider("tapemouse.tmdelay", 10, 1, 200), choice("tapemouse.tmbutton", "tmleft", "tmleft", "tmright"));
        module("autorespawn", "extra");
        module("autoduel", "extra", choice("autoduel.adkit", "adballs", "adballs", "adshield", "adthorns", "adbow", "adtotem", "adnodebuff", "adclassic", "adcheater", "adnether"), slider("autoduel.addelay", 10, 5, 60));
        // Übungs-Puppe: nur bei dir, eine Kopie deines Skins vor dir; Schläge gehen nie an den Server
        module("dummy", "extra", choice("dummy.motion", "still", "still", "turn", "walk"), toggle("dummy.armor", false));
        // WhiteVisuals-Server: Looks, Freunde, Emotes, Wegpunkte. Aus, bis man es einschaltet (Daten gehen an den Server)
        // Gruppe aus Freunden: Chat (# vor der Nachricht) und Sprache (Taste halten); Mitglieder im Freunde-Menü
        module("group", "extra", key("group.talk", 86), slider("group.volume", 100, 0, 200), slider("group.mic", 100, 0, 200), toggle("group.chat", true));
        module("online", "extra", toggle("online.cosmetics", true), toggle("online.friendlooks", true), toggle("online.presence", false), toggle("online.inventory", true));
        module("silkwater", "extra", color("silkwater.color", "#4fdcff"), color("silkwater.color2", "#0b4fa8"), slider("silkwater.speed", 100, 0, 300), slider("silkwater.size", 100, 40, 300),
            slider("silkwater.strength", 100, 10, 200), slider("silkwater.reflection", 100, 0, 150), slider("silkwater.swglitter", 100, 0, 200));
        module("auroraday", "extra", color("auroraday.color", "#4fe6ff"), color("auroraday.color2", "#0a55c4"), slider("auroraday.speed", 100, 0, 300), slider("auroraday.size", 100, 40, 250),
            slider("auroraday.brightness", 100, 40, 160), slider("auroraday.stars", 100, 0, 200), toggle("auroraday.asday", true));
        module("screenfx", "hud", toggle("screenfx.sfrain", true), toggle("screenfx.sfvignette", false), toggle("screenfx.sfbars", false), toggle("screenfx.sfedges", false), toggle("screenfx.sfspeed", false),
            toggle("screenfx.sfheart", false), toggle("screenfx.sftv", false), slider("screenfx.strength", 70, 10, 100), color("screenfx.color", "#4fe6ff"));
        module("coords", "hud", color("coords.color", "accent"));
        module("lookat", "hud", color("lookat.color", "accent"));
        module("date", "hud", color("date.color", "accent"));
        module("countdown", "hud", color("countdown.color", "accent"), choice("countdown.event", "cdchristmas", "cdchristmas", "cdnewyear"));
        module("jumps", "hud", color("jumps.color", "accent"));
        module("fpsgraph", "hud", color("fpsgraph.color", "accent"));
        module("speeddial", "hud", color("speeddial.color", "accent"));
        module("discord", "extra", toggle("discord.server", false), toggle("discord.modules", true), toggle("discord.playtime", true));

        // Im Chat verschobene Anzeigen (Promille der Bildschirmgröße, -1 = Standard); erscheint nicht im Menü
        List<Option> places = new ArrayList<>();
        for (String element : LAYOUT) {
            places.add(slider("layout." + element + ".x", -1, -1, 1000));
            places.add(slider("layout." + element + ".y", -1, -1, 1000));
            places.add(slider("layout." + element + ".scale", 100, 50, 200));
            places.add(choice("layout." + element + ".haanim", "hapop", "hapop", "haslide", "hafade", "haflip", "hanone"));
            places.add(toggle("layout." + element + ".backdrop", true));
        }
        MODULES.put("layout", new Module("layout", "layout", List.copyOf(places)));
    }

    /** Jedes Modul bekommt zusätzlich eine frei wählbare Taste zum Ein- und Ausschalten */
    private static void module(String id, String category, Option... options) {
        HOME.put(id, category);
        ORDER.add(id);
        List<Option> all = new ArrayList<>(List.of(options));
        all.add(new Option(id + ".key", Kind.KEY, "0", 0, 512, List.of()));
        MODULES.put(id, new Module(id, category, List.copyOf(all)));
    }

    /** Taste mit Vorgabe (GLFW-Code), z. B. 342 = linke Alt-Taste */
    private static Option key(String key, int fallback) {
        return new Option(key, Kind.KEY, String.valueOf(fallback), 0, 512, List.of());
    }

    static Option toggle(String key, boolean fallback) {
        return new Option(key, Kind.TOGGLE, fallback ? "on" : "off", 0, 0, List.of("on", "off"));
    }

    private static Option color(String key, String fallback) {
        return new Option(key, Kind.COLOR, fallback, 0, 0, List.of());
    }

    static Option slider(String key, float fallback, float min, float max) {
        return new Option(key, Kind.SLIDER, String.valueOf((int) fallback), min, max, List.of());
    }

    /** Auswahl aus den eigenen Klängen; „off“ = kein Ton */
    private static Option sound(String key, String fallback) {
        List<String> names = new ArrayList<>(List.of("off"));
        names.addAll(SOUNDS);
        return new Option(key, Kind.CHOICE, fallback, 0, 0, List.copyOf(names));
    }

    private static Option choice(String key, String fallback, String... choices) {
        return new Option(key, Kind.CHOICE, fallback, 0, 0, List.of(choices));
    }

    private static volatile Map<String, Option> index;

    static Option option(String key) {
        Map<String, Option> options = index;
        if (options == null) {
            options = new java.util.HashMap<>();
            for (Option option : THEME) options.put(option.key(), option);
            for (Module module : MODULES.values()) for (Option option : module.options()) options.putIfAbsent(option.key(), option);
            index = options;
        }
        Option option = options.get(key);
        if (option == null) throw new IllegalArgumentException("Unbekannte Einstellung: " + key);
        return option;
    }

    static List<Module> inCategory(String category) {
        List<Module> result = new ArrayList<>();
        for (Module module : MODULES.values()) if (module.category().equals(category)) result.add(module);
        return result;
    }
}
