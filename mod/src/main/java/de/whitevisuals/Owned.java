package de.whitevisuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Welche Shop-Cosmetics das Konto besitzt. Quelle: whitevisuals/account.json (schreibt der Launcher beim Spielen und
 * die Mod nach jeder Online-Anmeldung und nach jedem Kauf auf der Website).
 * Kostenlose Stücke sind immer wählbar; Shop-Stücke nur, wenn sie gekauft (in der Beta: freigeschaltet) sind, auch in der Beta.
 * Ohne Minecraft-Klassen, damit testbar.
 */
final class Owned {
    private Owned() {}

    /** Alle Shop-Stücke, wie in js/logic.js (SHOP); tools/assets.py prüft, dass beide Listen gleich sind */
    static final Set<String> SHOP = Set.of(
        "verdant", "sunstrike", "nightshade", "crimson", "raven", "basalt", "glacier", "blossom", "seraph", "obsidian", "sapphire", "polarwing", "emberwing", "lilacwing", "tidewing",
        "tidebreaker", "cape_blade", "cape_night", "cape_silver",
        "pumpkinwitch", "voidcap", "limeslime", "springfruit", "halo", "stoneguard", "desertmask", "deepsea", "bearcap", "rustplate",
        "capybara", "chicken", "frogking", "sheep", "crown", "wizard", "mushroom", "headphones", "cowboy", "astronaut",
        "pack_silver", "pack_moon", "pack_bolt", "pack_signal", "pack_flame", "pack_jungle", "pack_zigzag", "pack_star", "pack_saturn", "pack_heart",
        "floss", "dab", "wave", "robot", "spin", "flex", "clap", "disco", "jacks", "kicks",
        "salute", "shuffle", "headbang", "zombie", "airguitar", "bow",
        "mood_happy", "mood_angry", "mood_sad", "mood_love", "mood_wow", "mood_cool");

    /** Einstellungen, deren Auswahl Shop-Stücke enthält */
    static final Set<String> COSMETIC_OPTIONS = Set.of("cape.design", "headwear.design", "wings.design", "helditem.design",
        "backpack.design", "mood.design");

    private static volatile Set<String> owned = Set.of();
    private static Path file;

    static boolean has(String id) {
        return !SHOP.contains(id) || owned.contains(id);
    }

    /** Für die Auswahl im Menü: nur Freies und Gekauftes */
    static List<String> visible(String key, List<String> choices) {
        return COSMETIC_OPTIONS.contains(key) ? choices.stream().filter(Owned::has).toList() : choices;
    }

    /** Liest die gespeicherte Liste; ohne Datei gibt es nur kostenlose Stücke */
    static void init(Path folder) {
        file = folder.resolve("account.json");
        read(file);
    }

    static void read(Path source) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> next = new HashSet<>();
            if (root.has("owned") && root.get("owned").isJsonArray()) {
                for (JsonElement e : root.getAsJsonArray("owned")) if (e.isJsonPrimitive() && SHOP.contains(e.getAsString())) next.add(e.getAsString());
            }
            owned = Set.copyOf(next);
        } catch (Exception missing) {
            // noch keine Datei: nur kostenlose Stücke
        }
    }

    /** Vom Server bestätigte Liste (Online-Anmeldung); wird für den nächsten Start gespeichert */
    static void set(List<String> ids) {
        Set<String> next = new HashSet<>();
        for (String id : ids) if (SHOP.contains(id)) next.add(id);
        owned = Set.copyOf(next);
        write();
    }

    private static synchronized void write() {
        if (file == null) return;
        JsonObject root = new JsonObject();
        JsonArray list = new JsonArray();
        owned.stream().sorted().forEach(list::add);
        root.add("owned", list);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, root.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            // nur ein Zwischenspeicher
        }
    }
}
