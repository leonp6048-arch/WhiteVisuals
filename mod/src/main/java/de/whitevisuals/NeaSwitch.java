package de.whitevisuals;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Schalter von NEA, die ab Werk aus sind (Fallen, Frieren, Streicheln …), stellt das Modul einzeln ein.
 * Modul „nea“ schaltet Not Enough Animations im laufenden Spiel: aus = alle Schalter seiner Einstellungen im Speicher aus
 * („disable…“ an), an = die eigenen Werte zurück. Die Datei von NEA bleibt unberührt. Ohne NEA oder bei anderem Aufbau: nichts.
 */
final class NeaSwitch {
    private static Object config;
    private static final Map<Field, Boolean> saved = new HashMap<>();
    private static boolean broken;
    private static int ticks;

    private NeaSwitch() {}

    static void tick(Settings settings) {
        if (broken || ++ticks % 10 != 0 || !FabricLoader.getInstance().isModLoaded("notenoughanimations")) return;
        try {
            if (config == null) {
                Object mod = Class.forName("dev.tr7zw.notenoughanimations.NEAnimationsLoader").getField("INSTANCE").get(null);
                Field field = Class.forName("dev.tr7zw.notenoughanimations.versionless.NEABaseMod").getDeclaredField("config");
                field.setAccessible(true);
                config = field.get(mod);
                if (config == null) return;
            }
            apply(config, !settings.enabled("nea"));
            if (settings.enabled("nea")) tune(settings);
        } catch (ReflectiveOperationException | RuntimeException error) {
            broken = true; // andere NEA-Fassung: nicht weiter versuchen
            Visuals.error("nea", error);
        }
    }

    /** Option des Moduls → Schalter in NEA */
    private static final Map<String, String[]> FIELDS = Map.ofEntries(Map.entry("map", new String[] {"enableInWorldMapRendering"}), Map.entry("eat", new String[] {"enableEatDrinkAnimation"}),
        Map.entry("ladder", new String[] {"enableLadderAnimation", "enableRotateToLadder"}), Map.entry("crawl", new String[] {"enableCrawlingAnimation"}), Map.entry("row", new String[] {"enableRowBoatAnimation"}),
        Map.entry("horse", new String[] {"enableHorseAnimation", "enableHorseLegAnimation"}), Map.entry("swap", new String[] {"itemSwapAnimation"}), Map.entry("elytra", new String[] {"tweakElytraAnimation"}),
        Map.entry("falling", new String[] {"fallingAnimation"}), Map.entry("freezing", new String[] {"freezingAnimation"}), Map.entry("burning", new String[] {"burningAnimation"}), Map.entry("petting", new String[] {"petAnimation"}),
        Map.entry("hugging", new String[] {"huggingAnimation"}), Map.entry("lantern", new String[] {"animateLanterns"}), Map.entry("sheath", new String[] {"showLastUsedSword"}), Map.entry("naruto", new String[] {"narutoRunning"}));

    /** Werte des Moduls in die laufenden Einstellungen; ein Feld, das diese NEA-Fassung nicht kennt, wird übersprungen */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void tune(Settings settings) throws IllegalAccessException {
        for (Field f : config.getClass().getFields()) {
            if (f.getName().equals("animationSmoothingSpeed")) f.setFloat(config, 0.6f - settings.number("nea.nesmooth") / 200f); // klein = weicher
            else if (f.getName().equals("enableAnimationSmoothing")) f.setBoolean(config, settings.number("nea.nesmooth") > 0);
            else if (f.getName().equals("bowAnimation") && f.getType().isEnum())
                f.set(config, Enum.valueOf((Class) f.getType(), settings.on("nea.nebow") ? "CUSTOM_V1" : "VANILLA"));
            else for (Map.Entry<String, String[]> entry : FIELDS.entrySet())
                for (String name : entry.getValue()) if (f.getName().equals(name)) f.setBoolean(config, settings.on("nea.ne" + entry.getKey()));
        }
    }

    /** off: alle öffentlichen Schalter aus, „disable…“ an, alte Werte merken; sonst die gemerkten zurück. Zweimal dasselbe: nichts */
    static void apply(Object target, boolean off) throws IllegalAccessException {
        if (off == !saved.isEmpty()) return;
        if (off) {
            for (Field f : target.getClass().getFields()) {
                if (f.getType() != boolean.class || Modifier.isStatic(f.getModifiers())) continue;
                saved.put(f, f.getBoolean(target));
                f.setBoolean(target, f.getName().startsWith("disable"));
            }
        } else {
            for (Map.Entry<Field, Boolean> e : saved.entrySet()) e.getKey().setBoolean(target, e.getValue());
            saved.clear();
        }
    }

    /** Für SelfCheck: Aufbau wie die Einstellungen von NEA */
    public static final class Probe {
        public boolean enableFoo = true, disableBar = false, sheathSwords = true;
    }
}
