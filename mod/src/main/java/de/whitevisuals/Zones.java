package de.whitevisuals;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;

/**
 * FunTime Helper und HolyWorld Helper: Wirkungsbereich der Fallen und Spezialgegenstände, die du selbst in der Hand hältst.
 * Nur Anzeige aus Name und Beschreibung des Gegenstands, nichts wird gesendet oder benutzt.
 */
final class Zones {
    private static final Pattern RADIUS = Pattern.compile("радиус\\S*\\D{0,12}(\\d{1,2})(?!\\d)");

    private Zones() {}

    /** Modul des Servers, auf dem du bist, wenn es an ist; sonst null */
    static String module() {
        if (Visuals.on("funtime") && FtHelper.onFuntime()) return "funtime";
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        return server != null && Visuals.on("holyworld") && server.address.toLowerCase(java.util.Locale.ROOT).contains("holyworld") ? "holyworld" : null;
    }

    /** Radius in Blöcken, 0 = kein Spezialgegenstand; ohne eigenen Namen ist es ein gewöhnlicher Gegenstand */
    static double radius(String module, ItemStack stack) {
        if (module == null || !stack.contains(DataComponentTypes.CUSTOM_NAME)) return 0;
        StringBuilder lore = new StringBuilder();
        var lines = stack.get(DataComponentTypes.LORE);
        if (lines != null) for (var line : lines.lines()) lore.append(line.getString()).append(' ');
        return radius(module, stack.getName().getString(), lore.toString(), Visuals.settings.number("holyworld.trapradius"));
    }

    /** Was der Gegenstand selbst nennt, gilt; sonst die Werte aus dem FunTime-Wiki (Stand v20) und für HolyWorld der Regler */
    static double radius(String module, String name, String lore, double holyTrap) {
        String item = FtHelper.plain(name, true), text = FtHelper.plain(lore, true);
        boolean trap = item.contains("трапк");
        double known = module.equals("holyworld") ? trap ? holyTrap : 0
            : trap ? (item + text).contains("сингуляр") ? 7 : 5
            : item.contains("дезориентац") || item.contains("явная пыль") ? 10
            : item.contains("снежок") && item.contains("заморозк") ? 7 : 0;
        if (known == 0) return 0;
        Matcher named = RADIUS.matcher(text);
        return named.find() && Integer.parseInt(named.group(1)) > 0 ? Integer.parseInt(named.group(1)) : known;
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        if (radius("funtime", "[★] Трапка", "", 3) != 5 || radius("funtime", "Трапка", "Скин: Сингулярная", 3) != 7
            || radius("funtime", "[★] Дезориентация", "Действует в радиусе: 12 блоков", 3) != 12 || radius("funtime", "Явная пыль", "", 3) != 10
            || radius("funtime", "Снежок заморозка", "", 3) != 7 || radius("funtime", "Меч", "Радиус 9", 3) != 0
            || radius("holyworld", "Взрывная трапка", "", 3) != 3 || radius("holyworld", "Явная пыль", "", 3) != 0) throw new IllegalStateException("Zones");
    }
}
