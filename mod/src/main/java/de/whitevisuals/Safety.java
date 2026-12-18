package de.whitevisuals;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Server-Schutz (Modul „serverguard“): Module, die auf strengen Servern als Vorteil gelten können, werden dort gesperrt.
 * Die Auswahl des Spielers bleibt gespeichert; auf anderen Servern und im Einzelspieler wirkt alles wie gewohnt.
 * Die Liste ist eine Vorsichtsmaßnahme, keine Freigabe: Was erlaubt ist, bestimmen die Regeln des jeweiligen Servers.
 * Ohne Minecraft-Klassen, damit testbar.
 */
final class Safety {
    private Safety() {}

    /** BLOCK = auf strengen Servern gesperrt, WARN = nur Hinweis. Wert = Textschlüssel des Grundes */
    enum Level { BLOCK, WARN }

    record Risk(Level level, String reason) {}

    static final Map<String, Risk> RISKS = Map.ofEntries(
        block("hitboxes", "info"), block("trajectories", "aim"), block("healthbar", "info"), block("nametags", "info"),
        block("damagenumbers", "info"), block("freelook", "camera"), block("bright", "sight"), block("nooverlay", "sight"),
        block("rendertweaks", "sight"), block("playerglow", "highlight"), block("friendglow", "highlight"), block("fireaura", "highlight"),
        warn("targethud", "info"), warn("tnttimer", "info"), warn("zoom", "camera"), warn("autogg", "automation"),
        warn("autorespawn", "automation"), warn("shulker", "info"), warn("breadcrumbs", "info"), warn("waypoints", "info"),
        warn("fogdistance", "sight"), warn("playerstyle", "sight"), warn("friends", "info"), warn("online", "info"),
        warn("usetracker", "info"), warn("scoreboardhp", "info"), warn("deathmark", "info"), warn("camera", "camera"));

    /** Wirken mit einem Shaderpack nicht (das Pack berechnet Licht und Nebel selbst) */
    static final Set<String> NO_EFFECT_WITH_SHADERS = Set.of("fogdistance");
    /** Ohne Wirkung, solange Hold My Items Hand und Gegenstand animiert (die Mod rendert die Ich-Sicht selbst) */
    static final Set<String> NOT_WITH_HMI = Set.of("viewmodel", "swing", "miniitems", "equipsmooth", "itemswap", "lowfire");
    /** Wirken mit Shaderpack nur, wenn das Pack die Nachtsicht auswertet (die meisten tun das, z. B. Complementary) */
    static final Set<String> LIMITED_WITH_SHADERS = Set.of("bright");

    /** Bekannte Server mit strengen Regeln; eigene Einträge in whitevisuals/strict-servers.txt */
    static final List<String> STRICT = List.of("hypixel.net", "hypixel.io", "mccisland.net", "cubecraft.net", "wynncraft.com",
        "hivemc.com", "minemen.club", "gommehd.net");

    private static Map.Entry<String, Risk> block(String module, String reason) {
        return Map.entry(module, new Risk(Level.BLOCK, reason));
    }

    private static Map.Entry<String, Risk> warn(String module, String reason) {
        return Map.entry(module, new Risk(Level.WARN, reason));
    }

    /** Hostname ohne Port, Punkt am Ende und Groß-/Kleinschreibung */
    static String host(String address) {
        if (address == null) return "";
        String host = address.strip().toLowerCase(Locale.ROOT);
        if (host.startsWith("[")) return host.substring(1, Math.max(1, host.indexOf(']'))); // IPv6
        int colon = host.indexOf(':');
        if (colon >= 0 && host.indexOf(':', colon + 1) < 0) host = host.substring(0, colon);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host;
    }

    static boolean strict(String address, List<String> own) {
        String host = host(address);
        if (host.isEmpty()) return false;
        List<String> domains = new ArrayList<>(STRICT);
        domains.addAll(own);
        for (String domain : domains) {
            String d = host(domain);
            if (!d.isEmpty() && (host.equals(d) || host.endsWith("." + d))) return true;
        }
        return false;
    }

    /** Eigene Liste: eine Domain je Zeile, # = Kommentar */
    static List<String> parseList(String text) {
        return text.lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
    }

    /**
     * Gesperrte Module. address = null im Einzelspieler oder Hauptmenü.
     * mode „strict“: nur auf bekannten strengen Servern, „everywhere“: auf jedem Mehrspieler-Server.
     */
    static Set<String> blocked(boolean guard, String mode, String address, List<String> own) {
        if (!guard || address == null || !mode.equals("everywhere") && !strict(address, own)) return Set.of();
        Set<String> result = new LinkedHashSet<>();
        RISKS.forEach((module, risk) -> { if (risk.level() == Level.BLOCK) result.add(module); });
        return result;
    }
}
