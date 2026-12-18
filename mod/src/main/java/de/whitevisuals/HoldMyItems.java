package de.whitevisuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;

/**
 * Modul „holdmyitems“: schaltet die eigenständige Mod Hold My Items (sapling, von Modrinth) ein und aus.
 * Ihre Hand- und Gegenstands-Animationen kommen aus ihrem eingebauten Ressourcenpaket; das wird passend zum Modul
 * aktiviert. Die Datei selbst lädt der Launcher nur bei eingeschaltetem Modul (beim nächsten Start).
 */
final class HoldMyItems {
    static final String PACK = "holdmyitems:pack_test";
    private static int ticks;

    private HoldMyItems() {}

    static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("holdmyitems");
    }

    /** Hand-Animationen von Hold My Items gewünscht: eigenes Modul oder „Echte Hände“ (die nutzen die Mod, wenn sie da ist) */
    static boolean active(Settings settings) {
        return installed() && wanted(settings);
    }

    static boolean wanted(Settings settings) {
        return settings.enabled("holdmyitems") || settings.enabled("realhands");
    }

    /** Alle 20 Ticks: Paket an/aus wie das Modul, nie während eines Ladevorgangs */
    static void tick(MinecraftClient client, Settings settings) {
        if (++ticks % 20 != 0 || !installed() || client.getOverlay() != null) return;
        ResourcePackManager manager = client.getResourcePackManager();
        if (manager.getProfile(PACK) == null) return;
        boolean wanted = active(settings);
        if (wanted == manager.getEnabledIds().contains(PACK)) return;
        if (wanted) manager.enable(PACK);
        else manager.disable(PACK);
        client.options.refreshResourcePacks(manager); // speichert die Auswahl und lädt die Ressourcen neu
    }
}
