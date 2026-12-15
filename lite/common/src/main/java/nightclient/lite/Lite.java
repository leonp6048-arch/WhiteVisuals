package nightclient.lite;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Kern von NightClient Lite: Module, Einstellungen, HUD. Läuft unverändert in jeder Minecraft-Version (Java 8, keine Spiel-Klassen). */
public final class Lite {
    /** aus der eigenen Mod-Datei gelesen */
    static final String VERSION = version();
    public static final Lite INSTANCE = new Lite();
    static final String[] COLUMNS = {"interface", "world", "player"};
    /** Akzentfarben unten im Menü */
    static final int[] ACCENTS = {0xFFFFFF, 0x8FC4FF, 0x4FE3FF, 0xA98BFF, 0xFF9CCF, 0xFF4D5E, 0xFF9A3D, 0x4DFF88};

    public final Map<String, Module> modules = new LinkedHashMap<>();
    public Platform platform;
    int accent = 0x8FC4FF;
    private float zoom = 1;
    private long zoomAt;
    private double[] last;
    private double speed;
    private long lastAt;

    private Lite() {
        add("island", "interface", true, "Island-Leiste|Island bar|Панель Island|Панель Island", "Name, Bildrate, Ping und Uhrzeit oben in der Mitte.|Name, frame rate, ping and time at the top centre.|Ім’я, FPS, пінг і час угорі.|Имя, FPS, пинг и время вверху.");
        add("coords", "interface", true, "Koordinaten|Coordinates|Координати|Координаты", "Deine Position oben links.|Your position in the top left.|Твоя позиція вгорі ліворуч.|Твоя позиция слева вверху.");
        add("speed", "interface", false, "Tempo|Speed|Швидкість|Скорость", "Blöcke je Sekunde unter den Koordinaten.|Blocks per second below the coordinates.|Блоків на секунду під координатами.|Блоков в секунду под координатами.");
        add("armor", "interface", true, "Rüstung|Armour HUD|Броня|Броня", "Rüstung und Hand mit Haltbarkeit neben der Schnellleiste.|Armour and held item with durability next to the hotbar.|Броня й предмет у руці з міцністю біля панелі.|Броня и предмет в руке с прочностью у панели.");
        add("keystrokes", "interface", false, "Tastenanzeige|Keystrokes|Клавіші|Клавиши", "Zeigt WASD, Maustasten und Springen.|Shows WASD, mouse buttons and jump.|Показує WASD, кнопки миші та стрибок.|Показывает WASD, кнопки мыши и прыжок.");
        add("fullbright", "world", false, "Fullbright|Fullbright|Fullbright|Fullbright", "Nacht und Höhlen taghell.|Night and caves as bright as day.|Ніч і печери світлі, як день.|Ночь и пещеры светлые, как день.");
        add("nohurtcam", "world", false, "Kein Treffer-Wackeln|No hurt cam|Без тряски від удару|Без тряски от удара", "Die Kamera kippt bei Treffern nicht.|The camera does not tilt when you are hit.|Камера не хитається від ударів.|Камера не качается от ударов.");
        add("zoom", "player", true, "Zoom|Zoom|Зум|Зум", "Taste halten, um heranzuzoomen.|Hold the key to zoom in.|Утримуй клавішу, щоб наблизити.|Удерживай клавишу, чтобы приблизить.");
        add("sprint", "player", false, "Dauersprint|Toggle sprint|Автобіг|Автобег", "Du sprintest beim Laufen von selbst.|You sprint by yourself while walking.|Ти біжиш сам під час ходьби.|Ты бежишь сам при ходьбе.");
    }

    private Module add(String id, String column, boolean on, String names, String texts) {
        Module module = new Module(id, column, on, names.split("\\|"), texts.split("\\|"));
        modules.put(id, module);
        return module;
    }

    /** Einmal beim Start, sobald das Spiel seinen Ordner kennt */
    public void start(Platform platform) {
        this.platform = platform;
        modules.get("zoom").key = platform.keys()[3];
        Properties saved = new Properties();
        try (java.io.Reader in = Files.newBufferedReader(file().toPath(), StandardCharsets.UTF_8)) {
            saved.load(in);
        } catch (java.io.IOException | IllegalArgumentException missing) {
            return; // erster Start oder unlesbar: Vorgaben
        }
        for (Module module : modules.values()) {
            String value = saved.getProperty(module.id);
            if (value != null) module.on = value.equals("on");
            module.key = number(saved.getProperty(module.id + ".key"), module.key);
        }
        accent = number(saved.getProperty("accent"), accent) & 0xFFFFFF;
    }

    private static int number(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value.trim());
        } catch (NumberFormatException broken) {
            return fallback;
        }
    }

    private File file() {
        return new File(platform.folder(), "nightclient-lite.properties");
    }

    void save() {
        Properties out = new Properties();
        for (Module module : modules.values()) {
            out.setProperty(module.id, module.on ? "on" : "off");
            if (module.key != 0) out.setProperty(module.id + ".key", String.valueOf(module.key));
        }
        out.setProperty("accent", String.valueOf(accent));
        file().getParentFile().mkdirs();
        try (java.io.Writer writer = Files.newBufferedWriter(file().toPath(), StandardCharsets.UTF_8)) {
            out.store(writer, "NightClient Lite");
        } catch (java.io.IOException error) {
            System.err.println("NightClient Lite: " + error);
        }
    }

    public boolean on(String id) {
        return modules.get(id).on;
    }

    void toggle(Module module) {
        module.on = !module.on;
        save();
    }

    int language() {
        String code = platform.language();
        return code.startsWith("de") ? 0 : code.startsWith("uk") ? 2 : code.startsWith("ru") ? 3 : 1;
    }

    String name(Module module) {
        return module.names[language()];
    }

    String text(Module module) {
        return module.texts[language()];
    }

    /** Taste gedrückt, während kein Fenster offen ist; true = verbraucht */
    public boolean key(int code) {
        if (code == platform.keys()[0]) {
            platform.openMenu();
            return true;
        }
        for (Module module : modules.values()) {
            if (module.key == code && code != 0 && !module.id.equals("zoom")) toggle(module);
        }
        return false;
    }

    /** Sichtfeld: Zoom gleitet weich hinein und heraus */
    public float fov(float fov) {
        Module module = modules.get("zoom");
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - zoomAt) / 1e9f), goal = module.on && module.key != 0 && platform.inWorld() && platform.keyDown(module.key) ? 0.28f : 1;
        zoomAt = now;
        zoom += (goal - zoom) * (1 - (float) Math.exp(-seconds * 14));
        return Math.abs(zoom - 1) < 0.002f ? fov : fov * zoom;
    }

    /* ---------- HUD ---------- */

    private static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("nightclient-lite").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    public void hud() {
        Draw d = new Draw(platform);
        if (on("island")) island(d);
        float y = 6;
        double[] at = platform.position();
        if (on("coords")) y = pill(d, 6, y, (int) Math.floor(at[0]) + "  " + (int) Math.floor(at[1]) + "  " + (int) Math.floor(at[2]), "XYZ");
        long now = System.nanoTime();
        if (last == null || now - lastAt > 100_000_000L) {
            if (last != null) speed += (Math.hypot(at[0] - last[0], at[2] - last[2]) / ((now - lastAt) / 1e9) - speed) * 0.5;
            last = at;
            lastAt = now;
        }
        if (on("speed")) pill(d, 6, y, String.format(java.util.Locale.ROOT, "%.1f", speed), "BPS");
        if (on("armor")) armor(d);
        if (on("keystrokes")) keystrokes(d);
    }

    private float pill(Draw d, float x, float y, String value, String unit) {
        float w = 16 + d.width(value, true) + 5 + d.width(unit, false);
        d.card(x, y, w, 17, 6);
        d.text(unit, x + 8, y + 8.5f, 0x9DA5B6, 1, false);
        d.text(value, x + 13 + d.width(unit, false), y + 8.5f, 0xF2F4F8, 1, true);
        return y + 20;
    }

    private void island(Draw d) {
        List<String[]> parts = new ArrayList<>();
        parts.add(new String[] {platform.name(), ""});
        parts.add(new String[] {String.valueOf(platform.fps()), "fps"});
        parts.add(new String[] {String.valueOf(platform.ping()), "ms"});
        parts.add(new String[] {java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), ""});
        float w = 26;
        for (String[] part : parts) w += 12 + d.width(part[0], true) + (part[1].isEmpty() ? 0 : 3 + d.width(part[1], false));
        float x = (d.screenWidth() - w) / 2, cursor = x + 25;
        d.card(x, 5, w, 18, 6);
        d.logo(x + 7, 8, 12);
        for (String[] part : parts) {
            d.round(cursor, 13.1f, 1.8f, 1.8f, 0.9f, 0x66AEB6C8);
            cursor += 7;
            d.text(part[0], cursor, 14, 0xF2F4F8, 1, true);
            cursor += d.width(part[0], true);
            if (!part[1].isEmpty()) {
                d.text(part[1], cursor + 3, 14, 0x9DA5B6, 1, false);
                cursor += 3 + d.width(part[1], false);
            }
            cursor += 5;
        }
    }

    /** Rechts neben der Schnellleiste: Stücke mit feinem Balken */
    private void armor(Draw d) {
        float x = d.screenWidth() / 2 + 91 * platform.gui() / d.unit + 8, y = platform.height() / d.unit - 26;
        for (int slot = 0; slot < 5; slot++) {
            float left = platform.item(slot, d.px(x), d.px(y), d.unit);
            if (left < 0) continue;
            int tone = left > 0.5f ? Draw.mix(0xFFD23F, 0x8BE04E, (left - 0.5f) * 2) : Draw.mix(0xFF4D5E, 0xFFD23F, left * 2);
            d.round(x + 1, y + 17.5f, 14, 1.6f, 0.8f, 0x90101318);
            d.round(x + 1, y + 17.5f, Math.max(1.6f, 14 * left), 1.6f, 0.8f, 0xFF000000 | tone);
            x += 19;
        }
    }

    private void keystrokes(Draw d) {
        float x = d.screenWidth() - 70, y = platform.height() / d.unit - 92;
        String[] labels = {"W", "A", "S", "D", "", "LMB", "RMB"};
        float[][] place = {{21, 0, 20, 19}, {0, 21, 20, 19}, {21, 21, 20, 19}, {42, 21, 20, 19}, {0, 63, 62, 14}, {0, 42, 30.5f, 19}, {31.5f, 42, 30.5f, 19}};
        for (int i = 0; i < labels.length; i++) {
            float[] p = place[i];
            boolean down = platform.pressed(i);
            if (down) d.round(x + p[0], y + p[1], p[2], p[3], 5, 0xF0000000 | accent);
            else d.card(x + p[0], y + p[1], p[2], p[3], 5);
            int ink = down ? 0x0B0E16 : 0xF2F4F8;
            if (labels[i].isEmpty()) d.round(x + 21, y + p[1] + 6.2f, 20, 1.6f, 0.8f, 0xFF000000 | ink);
            else d.text(labels[i], x + p[0] + (p[2] - d.width(labels[i], true)) / 2, y + p[1] + p[3] / 2, ink, 1, true);
        }
    }
}
