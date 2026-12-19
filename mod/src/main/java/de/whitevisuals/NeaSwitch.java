package de.whitevisuals;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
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
        } catch (ReflectiveOperationException | RuntimeException error) {
            broken = true; // andere NEA-Fassung: nicht weiter versuchen
            Visuals.error("nea", error);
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
