package de.whitevisuals;

import java.util.Map;
import java.util.Set;

/**
 * Hinweise zu Modulen, die auf strengen Servern als Vorteil gelten können (Text im Modulfenster).
 * Keine Freigabe: Was erlaubt ist, bestimmen die Regeln des jeweiligen Servers. Ohne Minecraft-Klassen, damit testbar.
 */
final class Safety {
    private Safety() {}

    /** BLOCK = auf strengen Servern oft verboten, WARN = nur Hinweis. Wert = Textschlüssel des Grundes */
    enum Level { BLOCK, WARN }

    record Risk(Level level, String reason) {}

    static final Map<String, Risk> RISKS = Map.ofEntries(
        block("hitboxes", "info"), warn("hitrange", "info"), block("trajectories", "aim"), block("healthbar", "info"), block("damagenumbers", "info"), block("nametags", "info"),
        block("freelook", "camera"), block("bright", "sight"), block("nooverlay", "sight"),
        block("rendertweaks", "sight"), block("playerglow", "highlight"), block("friendglow", "highlight"), block("fireaura", "highlight"),
        warn("targethud", "info"), warn("tnttimer", "info"), warn("zoom", "camera"), 
        warn("autorespawn", "automation"), warn("shulker", "info"), warn("playerstyle", "sight"), warn("usetracker", "info"), warn("breadcrumbs", "info"), warn("waypoints", "info"),
        warn("fogdistance", "sight"), warn("friends", "info"), warn("online", "info"),
        warn("scoreboardhp", "info"), warn("deathmark", "info"), warn("camera", "camera"));

    /** Wirken mit einem Shaderpack nicht (das Pack berechnet Licht und Nebel selbst) */
    static final Set<String> NO_EFFECT_WITH_SHADERS = Set.of();
    /** Ohne Wirkung, solange Hold My Items Hand und Gegenstand animiert (die Mod rendert die Ich-Sicht selbst) */
    static final Set<String> NOT_WITH_HMI = Set.of("viewmodel", "swing", "miniitems", "equipsmooth", "itemswap", "lowfire");
    /** Wirken mit Shaderpack nur, wenn das Pack die Nachtsicht auswertet (die meisten tun das, z. B. Complementary) */
    static final Set<String> LIMITED_WITH_SHADERS = Set.of("bright");

    private static Map.Entry<String, Risk> block(String module, String reason) {
        return Map.entry(module, new Risk(Level.BLOCK, reason));
    }

    private static Map.Entry<String, Risk> warn(String module, String reason) {
        return Map.entry(module, new Risk(Level.WARN, reason));
    }
}
