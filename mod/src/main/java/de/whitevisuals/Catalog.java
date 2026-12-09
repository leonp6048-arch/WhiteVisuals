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

    public static final List<String> CATEGORIES = List.of("hud", "effects", "world", "hand", "cosmetics", "extra");
    public static final Map<String, Module> MODULES = new LinkedHashMap<>();
    /** Elemente, die der HUD-Editor verschieben kann */
    public static final List<String> LAYOUT = List.of("island", "column", "potions", "keystrokes", "inventory", "targethud", "compass", "bossbar", "scoreboard", "paperdoll", "fthelper", "enchants");
    /** Gilt für alles, was keine eigene Farbe hat. */
    public static final Option ACCENT = color("design.accent", "#ffffff");
    /** ClickGUI-Thema: Akzent, Tönung und Deckkraft der Glasflächen, Modul-Icons */
    public static final List<Option> THEME = List.of(ACCENT, color("design.glasscolor", "#000000"), slider("design.opacity", 92, 40, 100), toggle("design.icons", true), toggle("design.stars", true), color("design.starcolor", "#ffffff"));
    /** Namen der eingebauten Klänge, in Sounds.java erzeugt (vor dem static-Block, der sie braucht) */
    /** Zuerst die aufgenommenen Klänge aus dem Spiel (Sounds.RECORDED), dann die im Code erzeugten */
    public static final List<String> SOUNDS = List.of("punch", "smack", "slice", "ding", "xp", "crystal", "crack", "heavy", "metal", "glass", "bubble", "pop", "chime", "kalimba", "marimba", "coin", "boop", "sparkle", "drop", "duck", "strike", "slash", "shimmer", "thud");

    static {
        module("island", "hud", color("island.color", "accent"), slider("island.opacity", 82, 20, 100));
        module("targethud", "hud", color("targethud.color", "accent"), color("targethud.bar", "#ff4d5e"), slider("targethud.size", 100, 60, 160), toggle("targethud.extra", true));
        module("mainmenu", "hud");
        module("menuwaves", "hud", slider("menuwaves.opacity", 45, 5, 100), slider("menuwaves.speed", 100, 30, 250));
        module("watermark", "hud", color("watermark.color", "accent"));
        module("fps", "hud", color("fps.color", "accent"), choice("fps.label", "lower", "lower", "upper", "number"), toggle("fps.ping", true),
            toggle("fps.colorcode", false), slider("fps.target", 60, 30, 240), toggle("fps.graph", false));
        module("coords", "hud", color("coords.color", "accent"));
        module("keystrokes", "hud", color("keystrokes.color", "accent"), toggle("keystrokes.cps", true));
        module("potions", "hud", color("potions.color", "accent"), toggle("potions.split", true));
        module("armorwarn", "hud", color("armorwarn.color", "#ffb020"), choice("armorwarn.value", "percent", "percent", "number"), slider("armorwarn.below", 20, 5, 50));
        // Namensschilder anderer Spieler: nur Werte, die der Client ohnehin kennt; sichtbar wie im Spiel (nie durch Wände)
        module("nametags", "hud", toggle("nametags.health", true), toggle("nametags.armor", true), toggle("nametags.ping", true), toggle("nametags.totem", true));
        module("armorhud", "hud", color("armorhud.color", "accent"));
        module("inventory", "hud", color("inventory.color", "accent"));
        module("saturation", "hud", color("saturation.color", "#ffb020"));
        module("cooldowns", "hud", color("cooldowns.color", "accent"));
        module("flighttrails", "effects", choice("flighttrails.style", "glimmer", "glimmer", "ribbon", "sparks", "stars", "smoke", "spiral", "pixels", "rainbow", "comet"),
            color("flighttrails.color", "#9cc8ff"), color("flighttrails.color2", "#ff9ad5"), slider("flighttrails.length", 24, 6, 60), toggle("flighttrails.projectiles", true),
            toggle("flighttrails.pearl", true), toggle("flighttrails.arrow", true), toggle("flighttrails.trident", true), toggle("flighttrails.windcharge", true),
            toggle("flighttrails.thrown", true), toggle("flighttrails.other", true), toggle("flighttrails.elytra", true));
        module("enchants", "hud", color("enchants.color", "#c8a8ff"));
        module("statusbars", "hud", choice("statusbars.health", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons"), color("statusbars.healthcolor", "#ff4d5e"),
            choice("statusbars.food", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons"), color("statusbars.foodcolor", "#ffb020"),
            choice("statusbars.armor", "bar", "vanilla", "bar", "pill", "segments", "numeric", "icons"), color("statusbars.armorcolor", "#9cc8ff"));
        module("hitcounter", "hud", color("hitcounter.color", "accent"));
        module("effectnotify", "hud", color("effectnotify.color", "accent"));
        module("lowhp", "hud", color("lowhp.color", "#ff3b50"), slider("lowhp.threshold", 6, 2, 14));
        module("hotbar", "hud", choice("hotbar.style", "glass", "glass", "slots", "minimal", "solid", "pill", "neon", "dock", "split", "frost", "smoke", "outline", "chest"), color("hotbar.color", "accent"));
        // Eigenes Aussehen für Inventar, Truhen und Shulker-Kisten
        // Truhen, Fässer, Shulker: Welt bleibt sichtbar, Fenster seitlich, eigener Look, die geöffnete Truhe leuchtet
        module("chestview", "hud", choice("chestview.style", "inventory", "inventory", "frost", "glass", "smoke", "outline", "dark", "light", "neon", "minimal", "carbon"), choice("chestview.side", "right", "center", "right", "left"),
            toggle("chestview.sideview", true), toggle("chestview.highlight", true), color("chestview.color", "accent"));
        module("invstyle", "hud", choice("invstyle.style", "glass", "glass", "dark", "light", "neon", "minimal", "frost", "outline", "carbon", "smoke", "chest"), color("invstyle.color", "accent"));
        module("cps", "hud", color("cps.color", "accent"));
        module("streak", "hud", color("streak.color", "accent"));
        module("totems", "hud", color("totems.color", "#ffd23f"));
        module("speed", "hud", color("speed.color", "accent"));
        module("compass", "hud", color("compass.color", "accent"), toggle("compass.server", true));
        module("scoreboard", "hud", color("scoreboard.color", "accent"), toggle("scoreboard.numbers", false), slider("scoreboard.size", 100, 50, 150));
        module("bossbar", "hud", choice("bossbar.mode", "compact", "compact", "hide"), color("bossbar.color", "accent"), slider("bossbar.size", 80, 50, 130));
        module("paperdoll", "hud", slider("paperdoll.size", 30, 15, 60), toggle("paperdoll.health", true));
        module("hitmarker", "hud", color("hitmarker.color", "#ffffff"));
        module("crosshair", "hud", color("crosshair.color", "accent"), choice("crosshair.shape", "cross", "cross", "dot", "ring"),
            slider("crosshair.size", 4, 2, 12));

        module("targetfx", "effects", choice("targetfx.mode", "orbits", "orbits", "orbitcrystals", "ghosts", "pointers", "ring", "marker", "contour", "crystals", "cube", "halo", "spiral", "brackets"),
            color("targetfx.color", "#8fc4ff"), color("targetfx.color2", "#ffffff"), color("targetfx.hit", "#ff3b50"), slider("targetfx.speed", 100, 20, 250), slider("targetfx.size", 100, 60, 160),
            slider("targetfx.count", 8, 3, 16), slider("targetfx.height", 100, 40, 160), slider("targetfx.spin", 100, 0, 300), toggle("targetfx.glow", true));
        module("particles", "effects", choice("particles.shape", "mix", "mix", "shards", "arcs", "stars", "circles", "cubes", "diamonds", "hearts", "streaks", "loops", "triangles", "notes", "hanzi"), color("particles.color", "accent"),
            color("particles.color2", "#8fc4ff"), color("particles.color3", "#ff8fd8"), choice("particles.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("particles.saturation", 100, 0, 150), slider("particles.brightness", 100, 20, 150), slider("particles.colorspeed", 100, 0, 300),
            slider("particles.amount", 18, 4, 60), slider("particles.size", 100, 40, 250), slider("particles.spread", 100, 30, 250),
            slider("particles.gravity", 100, -50, 200), slider("particles.glow", 60, 0, 100), slider("particles.life", 900, 300, 2500));
        module("jump", "effects", choice("jump.style", "ring", "ring", "star", "cube", "hexagon", "ripples", "burst", "wavy", "fountain", "flower", "grid"), color("jump.color", "accent"),
            color("jump.color2", "#8fc4ff"), slider("jump.radius", 18, 8, 40));
        module("trails", "cosmetics", choice("trails.style", "ribbon", "ribbon", "line", "comet", "wave", "double", "dots", "stars", "circles", "cubes", "sparkle", "notes", "hanzi",
                "helix", "flame", "rainbow", "hoops"), choice("trails.position", "behind", "behind", "feet", "hands"), color("trails.color", "#8f7bff"),
            color("trails.color2", "#4fe3ff"), color("trails.color3", "#ffd27a"), choice("trails.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("trails.saturation", 100, 0, 150), slider("trails.brightness", 100, 20, 150), slider("trails.colorspeed", 100, 0, 300),
            slider("trails.length", 30, 8, 80), slider("trails.width", 100, 40, 200), toggle("trails.firstperson", false));
        module("hat", "cosmetics", color("hat.color", "accent"), slider("hat.size", 55, 30, 90));
        module("hitcolor", "effects", color("hitcolor.color", "#ff3b50"));
        module("tnttimer", "effects");
        module("killfx", "effects", choice("killfx.style", "ghost", "ghost", "pillar", "shatter", "cubes", "vortex", "lightning", "nova", "soul", "risingrings", "dissolve", "grave", "confetti", "implode"), choice("killfx.who", "target", "target", "all"),
            color("killfx.color", "accent"), color("killfx.color2", "#8fc4ff"));
        module("worldparticles", "effects", choice("worldparticles.style", "cubes", "cubes", "minicubes", "starfield", "glow", "snow", "fireflies", "embers", "bubbles", "leaves", "petals", "sparkles", "dust", "notes", "hanzi"), color("worldparticles.color", "#9cc8ff"), color("worldparticles.color2", "#ffffff"),
            color("worldparticles.color3", "#ffd27a"), choice("worldparticles.colormode", "single", "single", "rainbow", "perparticle", "palette"),
            slider("worldparticles.saturation", 100, 0, 150), slider("worldparticles.brightness", 100, 20, 150), slider("worldparticles.colorspeed", 100, 0, 300),
            slider("worldparticles.amount", 220, 20, 400));
        module("playerglow", "effects", choice("playerglow.scope", "target", "self", "target", "players"), choice("playerglow.style", "outline", "outline", "glow"),
            choice("playerglow.colormode", "custom", "basic", "custom", "rainbow", "team"), color("playerglow.color", "accent"),
            slider("playerglow.width", 8, 2, 20), slider("playerglow.softness", 60, 0, 100), slider("playerglow.brightness", 70, 10, 100));
        // Freunde (und Gruppe) leuchten, nur wenn sichtbar
        module("friendglow", "effects", color("friendglow.color", "#4dff88"), choice("friendglow.style", "shine", "outline", "shine", "breathe", "rainbow"), toggle("friendglow.group", true));
        module("fireaura", "effects", color("fireaura.color", "#b9c8ff"), color("fireaura.hit", "#ff3b50"), color("fireaura.color2", "#ffffff"), toggle("fireaura.hand", true),
            choice("fireaura.who", "target", "off", "target", "players"), slider("fireaura.size", 100, 50, 200), slider("fireaura.intensity", 80, 10, 100));
        module("crystalaura", "effects", choice("crystalaura.style", "halo", "halo", "prism", "pulse"), color("crystalaura.color", "#c8a8ff"),
            color("crystalaura.color2", "#ffffff"), slider("crystalaura.size", 100, 50, 200),
            toggle("crystalaura.burst", true));
        // Tränke funkeln im Inventar und in der Hand
        module("potionfx", "hand", toggle("potionfx.slots", true), toggle("potionfx.hand", true), slider("potionfx.amount", 100, 30, 250));
        module("itemswap", "hand", slider("itemswap.speed", 100, 40, 250));
        module("cape", "cosmetics", choice("cape.design", "whitevisuals", "whitevisuals", "orbit", "raster", "cape_mono", "cape_blade", "cape_night", "cape_silver",
            "cape_eclipse", "cape_wave", "cape_grid", "cape_constellation", "cape_split", "cape_aurora", "cape_sunset", "cape_circuit"));
        // Cosmetics der Website (Shop und Launcher), als Voxel-Modelle am eigenen Spieler
        module("wings", "cosmetics", choice("wings.design", "verdant", "verdant", "sunstrike", "nightshade", "crimson", "raven", "basalt", "glacier", "blossom", "seraph", "obsidian", "sapphire", "wing_dragon", "wing_phoenix", "wing_butterfly", "wing_mecha"), toggle("wings.flap", true),
            color("wings.tint", "#ff3b50"), slider("wings.tintstrength", 0, 0, 100));
        module("headwear", "cosmetics", choice("headwear.design", "halo", "catears", "foxears", "bandana", "pumpkinwitch", "voidcap", "limeslime", "springfruit", "halo", "stoneguard", "desertmask", "deepsea", "bearcap", "rustplate", "capybara", "chicken", "frogking", "sheep",
            "crown", "wizard", "mushroom", "headphones", "cowboy", "astronaut", "headset_studio", "headset_neon", "headset_gamer", "headset_aurora", "headset_mono"),
            toggle("headwear.particles", true), color("headwear.color", "#8fc4ff"), color("headwear.tint", "#8fc4ff"), slider("headwear.tintstrength", 0, 0, 100));
        module("backpack", "cosmetics", choice("backpack.design", "pack_silver", "pack_silver", "pack_moon", "pack_bolt", "pack_signal", "pack_flame", "pack_jungle", "pack_zigzag", "pack_star", "pack_saturn", "pack_heart"), color("backpack.tint", "#8fc4ff"), slider("backpack.tintstrength", 0, 0, 100));
        module("mood", "cosmetics", choice("mood.design", "mood_happy", "mood_happy", "mood_angry", "mood_sad", "mood_love", "mood_wow", "mood_cool"), toggle("mood.icon", true));
        module("helditem", "cosmetics", choice("helditem.design", "tidebreaker", "tidebreaker", "item_lantern", "item_staff", "item_katana", "item_torch", "item_rose", "item_wand"), color("helditem.tint", "#8fc4ff"), slider("helditem.tintstrength", 0, 0, 100));
        // Hüte auf Mobs (nur bei dir): benannte, alle Tiere oder alle; eigene Größe und Einfärbung
        module("mobcosmetics", "cosmetics", choice("mobcosmetics.mobs", "named", "named", "animals", "all"), choice("mobcosmetics.hat", "crown", "crown", "halo", "catears", "foxears",
            "bandana", "pumpkinwitch", "voidcap", "limeslime", "springfruit", "stoneguard", "desertmask", "deepsea", "bearcap", "rustplate", "capybara", "chicken", "frogking",
            "sheep", "wizard", "mushroom", "headphones", "cowboy", "astronaut", "headset_studio", "headset_neon"), slider("mobcosmetics.size", 100, 50, 200),
            color("mobcosmetics.tint", "#ffd23f"), slider("mobcosmetics.tintstrength", 0, 0, 100));
        module("skin", "cosmetics", choice("skin.model", "classic", "classic", "slim"));
        module("pet", "cosmetics", choice("pet.type", "fox", "fox", "cat", "slime", "spirit", "bee", "phantom", "owl", "bat", "dragon", "penguin", "axolotl", "frog"), choice("pet.spot", "shoulder", "shoulder", "float"), color("pet.tint", "#8fc4ff"), slider("pet.tintstrength", 0, 0, 100));
        module("pixelart", "cosmetics", toggle("pixelart.walk", true), toggle("pixelart.elytra", true), slider("pixelart.amount", 100, 30, 250),
            slider("pixelart.size", 100, 50, 200), choice("pixelart.who", "self", "self", "players"));
        module("aura", "cosmetics", choice("aura.style", "stars", "stars", "snow", "orbit", "embers", "runes", "hearts", "galaxy", "bubbles", "petals", "lightning", "rings"), color("aura.color", "#ffd140"), color("aura.color2", "#ff80cc"));
        module("armorfx", "cosmetics", choice("armorfx.style", "glow", "glow", "heartbeat", "energy", "glint", "shimmer", "wave", "rainbow", "frost", "ember", "duo"), color("armorfx.color", "accent"),
            color("armorfx.color2", "#ffffff"), slider("armorfx.intensity", 55, 10, 100), slider("armorfx.speed", 100, 30, 250),
            color("armorfx.tint", "accent"), slider("armorfx.tintstrength", 25, 0, 100), choice("armorfx.who", "players", "self", "players"));
        module("emotes", "cosmetics", color("emotes.color", "accent"), toggle("emotes.camera", true));
        // Krit-Effekt: mehr Funken, ein Zeichen in der Mitte der Hitbox und ein eigener Klang
        module("critfx", "effects", choice("critfx.style", "star", "star", "claws", "slash", "burst", "cross", "bolt", "shards", "flare", "spiral", "comic"), color("critfx.color", "#ffd23f"),
            color("critfx.color2", "#ffffff"), slider("critfx.size", 100, 50, 200), sound("critfx.sound", "crystal"), toggle("critfx.particles", true));
        module("breadcrumbs", "effects", choice("breadcrumbs.style", "line", "line", "ribbon", "dots", "arrows", "dashes", "footsteps", "wave", "sparkle"),
            color("breadcrumbs.color", "#8fc4ff"), slider("breadcrumbs.length", 800, 100, 3000), slider("breadcrumbs.lifetime", 30, 5, 300));
        module("itemphysics", "effects");
        module("hitboxes", "effects", choice("hitboxes.style", "lines", "lines", "softglow", "neon", "pulse", "scan", "corners", "dashed", "hologram", "rainbow", "gradient"),
            choice("hitboxes.show", "f3b", "f3b", "always"), choice("hitboxes.targets", "all", "all", "players", "mobs", "target"), slider("hitboxes.thickness", 4, 1, 12),
            color("hitboxes.color", "#ffffff"), color("hitboxes.color2", "accent"), toggle("hitboxes.fill", true), color("hitboxes.fillcolor", "accent"),
            slider("hitboxes.fillopacity", 18, 0, 80), color("hitboxes.targetcolor", "#ff4d5e"), toggle("hitboxes.eyes", true));
        module("totempop", "effects", choice("totempop.style", "classic", "classic", "halo", "shards", "spiral", "stars", "wings"), toggle("totempop.small", true), slider("totempop.size", 35, 15, 80), toggle("totempop.burst", true),
            toggle("totempop.anim", true), slider("totempop.tilt", 22, 5, 45), slider("totempop.speed", 100, 50, 200), slider("totempop.stay", 180, 100, 300),
            color("totempop.color", "#ffd23f"), color("totempop.color2", "#4dff88"), sound("totempop.sound", "shimmer"), toggle("totempop.flash", true),
            color("totempop.flashcolor", "#ffd23f"));
        // Andere Spieler in eigenem Look (nur Darstellung, Tiefentest bleibt)
        module("playerstyle", "effects", choice("playerstyle.style", "ghost", "ghost", "phantom", "shadow", "glass", "hologram", "statue", "gold", "custom"),
            choice("playerstyle.who", "all", "all", "others", "friends"), slider("playerstyle.opacity", 100, 20, 100), color("playerstyle.color", "#9fb4ff"));
        module("damagenumbers", "effects", color("damagenumbers.color", "accent"), toggle("damagenumbers.heal", true), color("damagenumbers.healcolor", "#4dff88"));
        module("healthbar", "effects", color("healthbar.color", "#ff4d5e"), choice("healthbar.show", "target", "target", "players"));
        module("blockfx", "effects", toggle("blockfx.break", true), choice("blockfx.breakstyle", "edges", "edges", "shatter", "implode", "rings", "dust"),
            toggle("blockfx.place", true), choice("blockfx.placestyle", "edges", "edges", "fall", "ripple", "flash", "scan"), color("blockfx.color", "accent"));
        // Eigener Rahmen um den anvisierten Block statt des schwarzen des Spiels: folgt der Form (Treppen, Stufen …)
        module("blockoutline", "effects", choice("blockoutline.style", "line", "line", "energy", "neon", "dashed", "corners", "breathe", "rainbow"),
            color("blockoutline.color", "#ff5a36"), color("blockoutline.color2", "#8fc4ff"), slider("blockoutline.width", 100, 50, 300), toggle("blockoutline.glow", true));
        module("blockoverlay", "effects", choice("blockoverlay.style", "fill", "fill", "glass", "pulse", "corners", "scan"), color("blockoverlay.color", "accent"), slider("blockoverlay.opacity", 22, 5, 70));

        module("sky", "world", color("sky.color", "#1a1440"), color("sky.fog", "#4a3a80"), slider("sky.fogdistance", 100, 25, 100),
            choice("sky.time", "night", "server", "sunrise", "day", "sunset", "night"),
            choice("sky.preset", "saturn", "none", "saturn", "aurora", "space", "dusk", "nebula", "galaxy", "starlight", "twilight", "golden", "cyber", "void", "eclipse", "sunsetfade", "ocean", "candy", "toxic", "ember", "polar"), slider("sky.size", 100, 50, 200), slider("sky.softness", 50, 0, 100),
            toggle("sky.custom", false), color("sky.primary", "#ffffff"), color("sky.secondary", "#8fb4ff"), slider("sky.speed", 100, 0, 300),
            slider("sky.brightness", 80, 10, 150), slider("sky.contrast", 50, 0, 100), slider("sky.fade", 1500, 0, 6000),
            color("sky.tint", "#ffffff"), slider("sky.tintstrength", 0, 0, 100), slider("sky.saturation", 100, 0, 200), slider("sky.stars", 100, 0, 200),
            slider("sky.starsize", 100, 40, 250));
        // Vögel, die hoch über dem Spieler kreisen (nur Darstellung)
        module("birds", "world", choice("birds.species", "ravens", "ravens", "crows", "gulls", "falcons", "owls", "doves", "mix"),
            slider("birds.amount", 8, 1, 30), slider("birds.height", 24, 6, 80), slider("birds.speed", 100, 20, 300), slider("birds.radius", 18, 6, 60),
            toggle("birds.flap", true), slider("birds.flapspeed", 100, 30, 250), choice("birds.look", "natural", "natural", "mono"), color("birds.color", "#ffffff"));
        // Mit Shaderpack zusätzlich über die Nachtsicht des Packs (siehe GameRendererMixin)
        module("bright", "world");
        module("aspect", "world", choice("aspect.ratio", "r43", "r43", "r54", "r1610", "r11"));
        module("motionblur", "world", slider("motionblur.strength", 45, 10, 90));
        module("rendertweaks", "world", toggle("rendertweaks.hurtcam", true), toggle("rendertweaks.fire", false), toggle("rendertweaks.pumpkin", true),
            toggle("rendertweaks.water", false),
            toggle("rendertweaks.explosions", true));
        module("weather", "world", choice("weather.mode", "clear", "clear", "rain", "thunder"));
        // Nur Bildschirm-Überlagerungen; Blindheit und Dunkelheit bleiben (das wäre ein Vorteil im Kampf)
        module("nooverlay", "world", toggle("nooverlay.pumpkin", true), toggle("nooverlay.spyglass", true), toggle("nooverlay.portal", true),
            toggle("nooverlay.nausea", true), toggle("nooverlay.powdersnow", true));
        module("timechanger", "world", choice("timechanger.time", "day", "sunrise", "day", "noon", "sunset", "night", "midnight"));
        module("fogdistance", "world", slider("fogdistance.start", 70, 0, 100), slider("fogdistance.end", 100, 10, 100));
        module("seasons", "world", choice("seasons.season", "winter", "winter", "spring", "summer", "autumn"),
            color("seasons.wintertint", "#bcd8ff"), slider("seasons.winterfog", 35, 0, 100), slider("seasons.winterparticles", 60, 0, 100), slider("seasons.wintercontrast", 50, 0, 100),
            color("seasons.springtint", "#ffe4f0"), slider("seasons.springfog", 25, 0, 100), slider("seasons.springparticles", 45, 0, 100), slider("seasons.springcontrast", 45, 0, 100),
            color("seasons.summertint", "#ffe0a8"), slider("seasons.summerfog", 5, 0, 100), slider("seasons.summerparticles", 30, 0, 100), slider("seasons.summercontrast", 60, 0, 100),
            color("seasons.autumntint", "#ffb870"), slider("seasons.autumnfog", 40, 0, 100), slider("seasons.autumnparticles", 50, 0, 100), slider("seasons.autumncontrast", 55, 0, 100));
        module("heathaze", "world", slider("heathaze.strength", 60, 10, 100), slider("heathaze.range", 6, 3, 12));
        module("blockanim", "world", color("blockanim.color", "#ffffff"), slider("blockanim.duration", 400, 100, 1000));
        // Ohne Shaderpack (im Launcher aus): Film-Look, Dunst in der Ferne, leise Lichtpunkte; mit Shaderpack wirkungslos
        module("vanillaplus", "world", slider("vanillaplus.strength", 70, 0, 100), toggle("vanillaplus.haze", true), toggle("vanillaplus.particles", true));
        module("shader", "world", choice("shader.mode", "bloom", "bloom", "glass", "cinema", "mono", "vivid"), slider("shader.strength", 60, 0, 100),
            toggle("shader.smooth", true));

        module("viewmodel", "hand", slider("viewmodel.x", 0, -100, 100), slider("viewmodel.y", 0, -100, 100), slider("viewmodel.z", 0, -100, 100),
            slider("viewmodel.scale", 100, 30, 200), slider("viewmodel.rotx", 0, -180, 180), slider("viewmodel.roty", 0, -180, 180), slider("viewmodel.rotz", 0, -180, 180),
            slider("viewmodel.offx", 0, -100, 100), slider("viewmodel.offy", 0, -100, 100), slider("viewmodel.offz", 0, -100, 100), slider("viewmodel.offscale", 100, 30, 200),
            slider("viewmodel.offrotx", 0, -180, 180), slider("viewmodel.offroty", 0, -180, 180), slider("viewmodel.offrotz", 0, -180, 180));
        module("swing", "hand", choice("swing.style", "smooth", "vanilla", "smooth", "oldblock", "spin", "bonk", "stab", "chop", "swirl", "push"), slider("swing.speed", 100, 40, 200));
        module("miniitems", "hand", slider("miniitems.size", 65, 30, 100));
        module("lowfire", "hand", slider("lowfire.offset", 30, 10, 100));
        module("nohurtcam", "hand", slider("nohurtcam.strength", 0, 0, 100));
        module("equipsmooth", "hand");
        module("selfnametag", "hand");
        // Hold My Items (eigenständige Mod von sapling, von Modrinth geladen): ein/aus über ihr Ressourcenpaket
        module("holdmyitems", "hand");
        // Not Enough Animations (tr7zw): der Launcher lädt die Mod beim nächsten Start von Modrinth, wenn das Modul an ist
        module("nea", "hand");
        // Eigene Schwert-Designs, nur Aussehen und nur die eigenen Schwerter
        module("swords", "hand", choice("swords.design", "inferno", "inferno", "frostbite", "voidblade", "royal", "laser", "jade", "sakura", "storm", "solar", "phantom", "crimson", "abyss"),
            toggle("swords.tools", true));
        module("realhands", "hand", choice("realhands.style", "natural", "natural", "relaxed", "close", "wide", "pro"), slider("realhands.height", 0, -100, 100), slider("realhands.sway", 100, 0, 250), slider("realhands.bob", 100, 0, 200));
        module("outline", "hand", choice("outline.mode", "glass", "glass", "flow", "outline", "aura"), color("outline.color", "#b58cff"),
            color("outline.color2", "#4fd8ff"), slider("outline.fill", 45, 0, 100), slider("outline.width", 3, 1, 8), slider("outline.glow", 70, 0, 100));

        module("zoom", "extra", slider("zoom.level", 4, 2, 10), toggle("zoom.scroll", true), toggle("zoom.sensitivity", true), toggle("zoom.cinematic", false));
        module("freelook", "extra", key("freelook.hold", 342), slider("freelook.return", 100, 30, 300));
        module("shulker", "extra");
        // Shift + linke Maustaste gedrückt über Fächer ziehen: jedes Fach einmal wie Shift-Klick (Komfort, nur was du selbst überfährst)
        module("itemscroller", "extra");
        // Nur auf FunTime (funtime.su): Ereignisse der Anarchien aus dem Chat und eigene Timer, reine Anzeige
        module("fthelper", "hud", color("fthelper.color", "accent"), toggle("fthelper.eventcoords", true));
        module("trajectories", "extra", color("trajectories.color", "#ffffff"), color("trajectories.color2", "#8fc4ff"), toggle("trajectories.marker", true), toggle("trajectories.info", true));
        module("waypoints", "extra", color("waypoints.color", "#4fe3ff"), toggle("waypoints.labels", true), toggle("waypoints.arrows", true), toggle("waypoints.friends", true), color("waypoints.friendcolor", "#7fb2ff"));
        module("chathelper", "extra");
        module("eathelper", "extra");
        module("friends", "extra", color("friends.color", "#7fb2ff"), toggle("friends.panel", true));
        module("chattweaks", "extra", toggle("chattweaks.stack", true), toggle("chattweaks.history", true));
        module("nameprotect", "extra", toggle("nameprotect.chat", false), toggle("nameprotect.island", false));
        module("autogg", "extra");
        module("commandsafe", "extra");
        module("lootbox", "extra");
        module("optimizations", "extra", slider("optimizations.distance", 64, 16, 128));
        module("sounds", "extra", slider("sounds.explosions", 40, 0, 100), slider("sounds.hits", 100, 0, 100), slider("sounds.steps", 100, 0, 100));
        module("customsounds", "extra", sound("customsounds.critsound", "crack"), sound("customsounds.hitsound", "off"), sound("customsounds.clicksound", "glass"),
            slider("customsounds.volume", 70, 0, 100), slider("customsounds.pitch", 100, 50, 200));
        module("autosprint", "extra");
        // Fast Swap: eine Taste je PvP-Gegenstand (Swaps.ITEMS), dazu „back“ = zuletzt gewähltes Fach
        module("fastswap", "extra", Stream.of("back", "sword", "axe", "mace", "spear", "trident", "pickaxe", "pearl", "gapple", "egapple", "chorus", "potion", "drink", "xpbottle", "windcharge", "bow", "crossbow", "snowball", "rod", "cobweb", "waterbucket", "lavabucket", "flint", "obsidian", "crystal", "anchor", "glowstone", "blocks", "firework", "totem", "shield")
            .map(item -> key("fastswap." + item, 0)).toArray(Option[]::new));
        module("fastxp", "extra", slider("fastxp.rate", 2, 1, 4), key("fastxp.hold", 0));
        module("elytraswap", "extra", key("elytraswap.swap", 71));
        module("autorespawn", "extra");
        // Übungs-Puppe: nur bei dir, eine Kopie deines Skins vor dir; Schläge gehen nie an den Server
        module("dummy", "extra", choice("dummy.motion", "still", "still", "turn", "walk"), toggle("dummy.armor", false));
        // Server-Schutz: riskante Module auf strengen Servern sperren (an, bis man ihn abschaltet)
        module("serverguard", "extra", choice("serverguard.guardscope", "strict", "strict", "everywhere"));
        // WhiteVisuals-Server: Looks, Freunde, Emotes, Wegpunkte. Aus, bis man es einschaltet (Daten gehen an den Server)
        // Gruppe aus Freunden: Chat (# vor der Nachricht) und Sprache (Taste halten); Mitglieder im Freunde-Menü
        module("group", "extra", key("group.talk", 86), slider("group.volume", 100, 0, 200), slider("group.mic", 100, 0, 200), toggle("group.chat", true));
        module("online", "extra", toggle("online.cosmetics", true), toggle("online.friendlooks", true), toggle("online.presence", false), toggle("online.inventory", true));
        module("discord", "extra", toggle("discord.server", false), toggle("discord.modules", true), toggle("discord.playtime", true));

        // Positionen aus dem HUD-Editor (Promille der Bildschirmgröße, -1 = Standard); erscheint nicht im Menü
        List<Option> places = new ArrayList<>();
        for (String element : LAYOUT) {
            places.add(slider("layout." + element + ".x", -1, -1, 1000));
            places.add(slider("layout." + element + ".y", -1, -1, 1000));
            places.add(slider("layout." + element + ".scale", 100, 50, 200));
        }
        MODULES.put("layout", new Module("layout", "layout", List.copyOf(places)));
    }

    /** Jedes Modul bekommt zusätzlich eine frei wählbare Taste zum Ein- und Ausschalten */
    private static void module(String id, String category, Option... options) {
        List<Option> all = new ArrayList<>(List.of(options));
        all.add(new Option(id + ".key", Kind.KEY, "0", 0, 512, List.of()));
        MODULES.put(id, new Module(id, category, List.copyOf(all)));
    }

    /** Taste mit Vorgabe (GLFW-Code), z. B. 342 = linke Alt-Taste */
    private static Option key(String key, int fallback) {
        return new Option(key, Kind.KEY, String.valueOf(fallback), 0, 512, List.of());
    }

    private static Option toggle(String key, boolean fallback) {
        return new Option(key, Kind.TOGGLE, fallback ? "on" : "off", 0, 0, List.of("on", "off"));
    }

    private static Option color(String key, String fallback) {
        return new Option(key, Kind.COLOR, fallback, 0, 0, List.of());
    }

    private static Option slider(String key, float fallback, float min, float max) {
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
