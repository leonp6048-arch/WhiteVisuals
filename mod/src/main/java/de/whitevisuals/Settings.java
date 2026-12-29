package de.whitevisuals;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Module und Einstellungen aus whitevisuals/config.json. Launcher und Spielmenü schreiben dieselbe Datei.
 * Ohne Minecraft-Klassen, damit testbar.
 */
public final class Settings {
    /** Gilt, solange noch nichts gespeichert wurde. */
    static final Set<String> DEFAULTS = Set.of("nea", "holdmyitems", "island", "targethud", "targetfx", "outline", "mainmenu", "miniitems", "lowfire", "menuwaves", "customsounds", "freelook", "totempop", "vanillaplus", "safemode", "hotbar");
    static final int MAX_PRESETS = 12;
    private static final Pattern PRESET = Pattern.compile("[\\p{L}\\p{N}_-]([\\p{L}\\p{N} _-]{0,22}[\\p{L}\\p{N}_-])?");
    private static final long MAX_BYTES = 256 * 1024;
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    private final Path file;
    private Set<String> modules = new LinkedHashSet<>(DEFAULTS);
    private Map<String, String> values = new TreeMap<>();
    /** Mit Stern markierte Module; gehören zum Spieler, nicht zu einer Config */
    private Set<String> favorites = new LinkedHashSet<>();
    private FileTime seen;
    private boolean dirty;
    /** Geprüfte Werte, damit get() im Bild nicht jedes Mal prüft; bei jeder Änderung geleert */
    private final Map<String, String> cache = new java.util.concurrent.ConcurrentHashMap<>();
    /** Schon umgewandelte Zahlen und Farben (je Bild viele Abfragen; geleert mit cache) */
    private final Map<String, Float> numbers = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Integer> colors = new java.util.concurrent.ConcurrentHashMap<>();

    Settings(Path file) {
        this.file = file;
    }

    /** Im Menü gerade bearbeitetes Cosmetic: gilt für die Vorschau als an */
    volatile String preview;

    boolean enabled(String module) {
        return modules.contains(module) || module.equals(preview);
    }

    /** Für den Spieltest: Zustand im Speicher ersetzen, ohne Datei */
    void testReplace(java.util.Collection<String> next, Map<String, String> settings) {
        modules = new LinkedHashSet<>(next);
        values = new TreeMap<>(settings);
        clearCaches();
        dirty = true;
    }

    /** Vom Spieler eingeschaltet (ohne die Vorschau im Menü) */
    boolean chosen(String module) {
        return modules.contains(module);
    }

    boolean toggle(String module) {
        if (!modules.remove(module)) modules.add(module);
        dirty = true;
        return chosen(module);
    }

    boolean favorite(String module) {
        return favorites.contains(module);
    }

    boolean star(String module) {
        if (!favorites.remove(module)) favorites.add(module);
        dirty = true;
        return favorite(module);
    }

    /** Gespeicherter Wert, sonst die Vorgabe. Ungültiges wird ignoriert. */
    String get(String key) {
        String cached = cache.get(key);
        if (cached != null) return cached;
        Catalog.Option option = Catalog.option(key);
        String value = values.get(key);
        String result = value != null && valid(option, value) ? value : option.fallback();
        cache.put(key, result);
        return result;
    }

    float number(String key) {
        Float known = numbers.get(key);
        if (known != null) return known;
        float value = Float.parseFloat(get(key));
        numbers.put(key, value);
        return value;
    }

    private void clearCaches() {
        cache.clear();
        numbers.clear();
        colors.clear();
    }

    /** Farbe als 0xRRGGBB. „accent“ folgt der Akzentfarbe. */
    int color(String key) {
        Integer known = colors.get(key);
        if (known != null) return known;
        int rgb = parseColor(key);
        colors.put(key, rgb);
        return rgb;
    }

    private int parseColor(String key) {
        String value = get(key);
        if (value.equals("accent")) value = key.equals(Catalog.ACCENT.key()) ? "#ffffff" : get(Catalog.ACCENT.key());
        return value.equals("accent") ? 0xFFFFFF : Integer.parseInt(value.substring(1), 16);
    }

    void set(String key, String value) {
        if (!valid(Catalog.option(key), value)) return;
        values.put(key, value);
        clearCaches();
        dirty = true;
    }

    void reset(Catalog.Module module) {
        for (Catalog.Option option : module.options()) values.remove(option.key());
        clearCaches();
        dirty = true;
    }

    static boolean valid(Catalog.Option option, String value) {
        return switch (option.kind()) {
            case COLOR -> value.equals("accent") || HEX.matcher(value).matches();
            case CHOICE, TOGGLE -> option.choices().contains(value);
            case KEY -> value.matches("\\d{1,3}") && Integer.parseInt(value) <= option.max();
            case SLIDER -> {
                try {
                    float number = Float.parseFloat(value);
                    yield number >= option.min() && number <= option.max();
                } catch (NumberFormatException error) {
                    yield false;
                }
            }
        };
    }

    /** Liest neu, wenn sich die Datei geändert hat. Eine kaputte Datei behält den letzten Stand. */
    void reload() {
        if (dirty) return; // eigene Änderungen nicht überschreiben
        try {
            if (!Files.isRegularFile(file)) return;
            FileTime changed = Files.getLastModifiedTime(file);
            if (!changed.equals(seen) && read(file)) seen = changed;
        } catch (IOException error) {
            // Beim nächsten Durchlauf erneut versuchen
        }
    }

    /* Übernimmt Module und Werte nur, wenn die ganze Datei lesbar ist. */
    private boolean read(Path source) {
        try {
            if (!Files.isRegularFile(source) || Files.size(source) > MAX_BYTES) return false;
            return read(Files.readString(source, StandardCharsets.UTF_8));
        } catch (IOException error) {
            return false;
        }
    }

    private boolean read(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            Set<String> nextModules = new LinkedHashSet<>();
            // Der Launcher schreibt keine Module: dann gelten die Vorgaben
            if (root.has("modules")) {
                for (JsonElement entry : root.getAsJsonArray("modules")) nextModules.add(entry.getAsString());
            } else {
                nextModules.addAll(DEFAULTS);
            }
            // Ältere Dateien kennen Vanilla Plus noch nicht: einmal einschalten
            if (!root.has("plus")) nextModules.add("vanillaplus");
            // Einmalig: Not Enough Animations an (die Mod lädt der Launcher dazu; Hold My Items schaltet das Modul im Spiel)
            if (!root.has("anim2")) nextModules.add("nea");
            if (!root.has("hands2") || nextModules.remove("realhands")) nextModules.add("holdmyitems"); // „Echte Hände“ ging in Hold My Items auf
            // Einmalig: Event-Pfeil an; er war in älteren Dateien und Configs aus, ohne dass man es sah
            if (!root.has("events2")) nextModules.add("events");
            // Einmalig: Safe Mode an; die Sperre galt vorher immer und ist jetzt ein Modul
            if (!root.has("safe1")) nextModules.add("safemode");
            Map<String, String> nextValues = new TreeMap<>();
            if (root.has("settings")) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("settings").entrySet()) {
                    nextValues.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
            // Einmalig: Hotbar-Modul an, wo die rosa Leiste des hellen Modus bisher immer stand; jetzt lässt sie sich ausschalten
            if (!root.has("hotbar1") && root.has("modules") && nextValues.getOrDefault("design.light", "on").equals("on")) nextModules.add("hotbar");
            for (String part : new String[] {"size", "x", "height", "z", "tilt"}) {
                String old = nextValues.remove("realhands." + part);
                if (old != null) nextValues.putIfAbsent("holdmyitems." + part, old);
            }
            // „Leuchten“ war ein Bildlook und ist jetzt das Modul Bloom
            if (nextModules.contains("shader") && nextValues.getOrDefault("shader.mode", "bloom").equals("bloom")) {
                nextModules.remove("shader");
                nextModules.add("bloom");
                nextValues.remove("shader.mode");
            }
            // Einmalig: Nebel war Teil von Himmel und ist jetzt ein eigenes Modul; alte Werte mitnehmen
            if (!root.has("fog2") && nextModules.contains("sky")) {
                nextModules.add("fog");
                if (nextValues.containsKey("sky.fog")) nextValues.put("fog.fog", nextValues.get("sky.fog"));
                if (nextValues.containsKey("sky.fogdistance")) nextValues.put("fog.fogdistance", nextValues.get("sky.fogdistance"));
            }
            // Einmalig: erzeugte Treffer- und Krit-Klänge durch die aufgenommenen ersetzen
            if (!root.has("sounds2")) {
                java.util.Map<String, String> fresh = java.util.Map.of("customsounds.critsound", "crack", "customsounds.hitsound", "punch", "critfx.sound", "crystal");
                fresh.forEach((key, value) -> {
                    String old = nextValues.get(key);
                    if (old != null && !old.equals("off") && !Sounds.RECORDED.contains(old)) nextValues.put(key, value);
                });
            }
            if (root.has("favorites")) { // fehlt in Configs: dann bleiben die eigenen
                Set<String> starred = new LinkedHashSet<>();
                for (JsonElement entry : root.getAsJsonArray("favorites")) starred.add(entry.getAsString());
                favorites = starred;
            }
            modules = nextModules;
            values = nextValues;
            clearCaches();
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    /** Schreibt Änderungen aus dem Spielmenü; fremde Einträge der Datei bleiben erhalten. */
    void save() {
        if (!dirty) return;
        JsonObject root = new JsonObject();
        try {
            if (Files.isRegularFile(file)) root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException broken) {
            root = new JsonObject();
        }
        JsonArray starred = new JsonArray();
        favorites.forEach(starred::add);
        root.add("favorites", starred);
        if (!write(file, root)) return; // bleibt „dirty“ und wird beim nächsten Schließen erneut versucht
        try {
            seen = Files.getLastModifiedTime(file);
        } catch (IOException error) {
            seen = null;
        }
        dirty = false;
    }

    private boolean write(Path target, JsonObject root) {
        return store(target, content(root));
    }

    private String content(JsonObject root) {
        JsonArray list = new JsonArray();
        modules.forEach(list::add);
        JsonObject stored = new JsonObject();
        values.forEach(stored::addProperty);
        root.addProperty("client", "WhiteVisuals");
        for (String flag : FLAGS) root.addProperty(flag, true);
        root.add("modules", list);
        root.add("settings", stored);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /* ---------- Configs: benannte Stände unter whitevisuals/configs ---------- */

    /** Nur Buchstaben, Ziffern, Leerzeichen, _ und -: so kann kein Name aus dem Ordner führen. */
    static boolean validPreset(String name) {
        return PRESET.matcher(name).matches();
    }

    private Path preset(String name) {
        // Vorsilbe, weil Windows Namen wie CON oder NUL sperrt
        return file.resolveSibling("configs").resolve("cfg-" + name + ".json");
    }

    List<String> presets() {
        try (Stream<Path> files = Files.list(file.resolveSibling("configs"))) {
            return files.map(path -> path.getFileName().toString())
                .filter(name -> name.startsWith("cfg-") && name.endsWith(".json"))
                .map(name -> name.substring(4, name.length() - 5))
                .filter(Settings::validPreset)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        } catch (IOException error) {
            return List.of();
        }
    }

    boolean on(String key) {
        return get(key).equals("on");
    }

    /** Config als JSON-Text, z. B. für die Zwischenablage; null wenn es sie nicht gibt */
    String exportPreset(String name) {
        try {
            return validPreset(name) ? Files.readString(preset(name), StandardCharsets.UTF_8) : null;
        } catch (IOException error) {
            return null;
        }
    }

    /** Übernimmt eine Config aus JSON-Text unter einem freien Namen „Import“, „Import 2“ …; liefert den Namen oder null */
    String importPreset(String json) {
        return importPreset(json, "Import");
    }

    /** Wie oben, mit eigenem Grundnamen (z. B. aus der Cloud); ungültige Namen werden zu „Import“ */
    String importPreset(String json, String base) {
        String stem = base == null ? "" : base.strip();
        if (stem.length() > 20 || !validPreset(stem)) stem = "Import";
        if (json == null || json.length() > MAX_BYTES || presets().size() >= MAX_PRESETS) return null;
        // Verschlossen: unverändert ablegen, geprüft wird der Inhalt beim Öffnen
        String clean = locked(json) ? json : clean(json);
        if (clean == null) return null;
        for (int n = 1; n <= MAX_PRESETS + 1; n++) {
            String name = n == 1 ? stem : stem + " " + n;
            if (Files.exists(preset(name))) continue;
            return store(name, clean) ? name : null;
        }
        return null;
    }

    private boolean store(String name, String json) {
        return store(preset(name), json);
    }

    /** Erst daneben schreiben, dann tauschen: bricht etwas ab, bleibt die alte Datei heil */
    private static boolean store(Path target, String json) {
        try {
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    private static final List<String> FLAGS = List.of("plus", "sounds2", "anim2", "hands2", "fog2", "events2", "safe1", "hotbar1");

    /** Config aus fremder Hand: nur bekannte Module und gültige Werte; null, wenn es keine Config ist */
    private static String clean(String json) {
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("modules") || !root.get("modules").isJsonArray()) return null;
        } catch (RuntimeException broken) {
            return null;
        }
        // Nur bekannte Module und gültige Werte übernehmen
        JsonObject clean = new JsonObject();
        JsonArray modules = new JsonArray();
        for (JsonElement entry : root.getAsJsonArray("modules")) {
            if (entry.isJsonPrimitive() && Catalog.MODULES.containsKey(entry.getAsString())) modules.add(entry.getAsString());
        }
        JsonObject values = new JsonObject();
        if (root.has("settings") && root.get("settings").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("settings").entrySet()) {
                try {
                    if (entry.getValue().isJsonPrimitive() && valid(Catalog.option(entry.getKey()), entry.getValue().getAsString())) {
                        values.addProperty(entry.getKey(), entry.getValue().getAsString());
                    }
                } catch (IllegalArgumentException unknown) {
                    // Unbekannte Einstellung: weglassen
                }
            }
        }
        clean.addProperty("client", "WhiteVisuals");
        clean.add("modules", modules);
        clean.add("settings", values);
        // Merker der einmaligen Umstellungen: ohne sie schaltet das Laden Module von selbst ein
        for (String flag : FLAGS) if (root.has(flag)) clean.addProperty(flag, true);
        return new GsonBuilder().setPrettyPrinting().create().toJson(clean);
    }

    /* ---------- Schloss: der Inhalt der Config steht nur verschlüsselt in der Datei (Verfahren in ConfigLock) ---------- */

    static boolean locked(String json) {
        return ConfigLock.id(json) != null;
    }

    boolean lockedPreset(String name) {
        return locked(exportPreset(name));
    }

    /** Schlüssel, die auf diesem PC schon einmal gepasst haben, je Schloss; nie Teil der Config selbst */
    private Path keyFile() {
        return file.resolveSibling("config-keys.json");
    }

    private JsonObject keys() {
        try {
            return JsonParser.parseString(Files.readString(keyFile(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException none) {
            return new JsonObject();
        }
    }

    /** Bekannter Schlüssel einer verschlossenen Config oder null */
    String keyOf(String name) {
        String id = ConfigLock.id(exportPreset(name));
        JsonElement key = id == null ? null : keys().get(id);
        return key != null && key.isJsonPrimitive() ? key.getAsString() : null;
    }

    private boolean remember(String locked, String key) {
        JsonObject keys = keys();
        keys.addProperty(ConfigLock.id(locked), key);
        return store(keyFile(), keys.toString());
    }

    /** Lesbarer Inhalt; null, wenn die Config verschlossen ist und der Schlüssel fehlt oder nicht passt */
    String openPreset(String name) {
        String json = exportPreset(name);
        if (!locked(json)) return json;
        String key = keyOf(name), open = key == null ? null : ConfigLock.open(json, key);
        return open == null ? null : clean(open);
    }

    /** Verschließt eine offene Config; liefert den neuen Schlüssel oder null */
    String lockPreset(String name) {
        String json = exportPreset(name);
        if (json == null || locked(json) || clean(json) == null) return null;
        String key = ConfigLock.newKey();
        return lock(name, json, key) ? key : null;
    }

    /** Erst den Schlüssel merken, dann die Datei ersetzen: sonst könnte niemand sie mehr öffnen */
    private boolean lock(String name, String json, String key) {
        String locked = ConfigLock.lock(json, key);
        return locked != null && locked.length() <= MAX_BYTES && remember(locked, key) && store(name, locked);
    }

    /** Prüft den Schlüssel und merkt ihn sich, wenn er passt */
    boolean unlockPreset(String name, String key) {
        String json = exportPreset(name), typed = ConfigLock.normal(key);
        if (!locked(json) || typed == null) return false;
        String open = ConfigLock.open(json, typed);
        return open != null && clean(open) != null && remember(json, typed);
    }

    /** Nimmt das Schloss ab; der Schlüssel muss bekannt sein */
    boolean removeLock(String name) {
        String open = lockedPreset(name) ? openPreset(name) : null;
        return open != null && store(name, open);
    }

    boolean renamePreset(String from, String to) {
        if (!validPreset(from) || !validPreset(to) || !Files.exists(preset(from)) || Files.exists(preset(to))) return false;
        try {
            Files.move(preset(from), preset(to));
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    boolean savePreset(String name) {
        if (!validPreset(name) || (!Files.exists(preset(name)) && presets().size() >= MAX_PRESETS)) return false;
        if (!lockedPreset(name)) return write(preset(name), new JsonObject());
        // Verschlossene Config überschreiben: nur mit passendem Schlüssel, und sie bleibt verschlossen
        String key = openPreset(name) == null ? null : keyOf(name);
        return key != null && lock(name, content(new JsonObject()), key);
    }

    boolean loadPreset(String name) {
        String json = openPreset(name);
        if (json == null || json.length() > MAX_BYTES || !read(json)) return false;
        dirty = true;
        save();
        return true;
    }

    boolean deletePreset(String name) {
        try {
            return validPreset(name) && Files.deleteIfExists(preset(name));
        } catch (IOException error) {
            return false;
        }
    }

    /** Spielticks als m:ss */
    static String duration(int ticks) {
        int seconds = Math.max(0, ticks / 20);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** Wirkungsstufe 1 bis 10 als römische Zahl, darüber als Ziffer */
    static String level(int amplifier) {
        String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return amplifier >= 0 && amplifier < roman.length ? roman[amplifier] : String.valueOf(amplifier + 1);
    }

    /** Warnen, wenn höchstens zehn Prozent Haltbarkeit übrig sind */
    static boolean worn(int damage, int max) {
        return max > 0 && (max - damage) * 10 <= max;
    }

    /** Server-TPS aus Weltzeit-Differenz und echter Zeit, höchstens 20 */
    static float tps(long ticks, long nanos) {
        return nanos <= 0 ? 20f : (float) Math.max(0, Math.min(20, ticks * 1e9 / nanos));
    }
}
