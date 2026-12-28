package de.whitevisuals;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;

/** Item Color: erkennt PvP- und FunTime-Gegenstände an Art und Namen (Namen der Einstellungen: Catalog.ITEM_COLORS). Nur Anzeige */
final class FtItems {
    /** Bild in der Liste des Menüs */
    static final Map<String, String> ICONS = Map.ofEntries(Map.entry("itdisorient", "ender_eye"), Map.entry("itfireball", "fire_charge"), Map.entry("itcleardust", "sugar"),
        Map.entry("ittrap", "netherite_scrap"), Map.entry("itplast", "dried_kelp"), Map.entry("itfreezeball", "snowball"), Map.entry("itgodaura", "phantom_membrane"),
        Map.entry("ittotem", "totem_of_undying"), Map.entry("itgapple", "golden_apple"), Map.entry("itegapple", "enchanted_golden_apple"), Map.entry("itsnowball", "snowball"),
        Map.entry("ittraptwo", "popped_chorus_fruit"), Map.entry("itstun", "nether_star"), Map.entry("itlamp", "jack_o_lantern"), Map.entry("itblasttrap", "prismarine_shard"),
        Map.entry("itcrossbow", "crossbow"), Map.entry("itshulker", "shulker_box"), Map.entry("itpearl", "ender_pearl"), Map.entry("itchorus", "chorus_fruit"),
        Map.entry("itwindcharge", "wind_charge"), Map.entry("itxp", "experience_bottle"), Map.entry("itmending", "netherite_chestplate"));
    /** Wirken mit einem Rechtsklick in die Luft: das Auswahlrad benutzt sie gleich, alles andere kommt nur in die Hand */
    private static final Set<String> USED = Set.of("itdisorient", "itfireball", "itcleardust", "ittrap", "ittraptwo", "itblasttrap", "itplast", "itfreezeball", "itgodaura", "itstun",
        "itsnowball", "itpearl", "itwindcharge", "itxp");
    /** Spezialgegenstände mit eigenem Namen: Teil des Namens → Einstellung */
    private static final String[][] NAMES = {{"дезориентац", "itdisorient"}, {"огненный шар", "itfireball"}, {"явная пыль", "itcleardust"}, {"пласт", "itplast"}, {"заморозк", "itfreezeball"},
        {"божья аура", "itgodaura"}, {"светильник", "itlamp"}};
    private static final String[][] POTIONS = {{"ассасин", "itassassin"}, {"паладин", "itpaladin"}, {"палладин", "itpaladin"}, {"святая вода", "itholywater"}, {"радиаци", "itradiation"},
        {"снотворн", "itsleep"}, {"гнев", "itwrath"}, {"хлопушк", "itcracker"}};
    private static final String[][] TALISMANS = {{"мрак", "itdark"}, {"вихр", "itwhirl"}, {"демон", "itdemon"}, {"раздор", "itdiscord"}, {"ярост", "itfury"}, {"крушит", "itcrusher"},
        {"карат", "itpunisher"}, {"тиран", "ittyrant"}};

    /** Je Stapel einmal bestimmen; ItemStack vergleicht nach Identität, alte Stapel verschwinden von selbst */
    private static final Map<ItemStack, String> KNOWN = new WeakHashMap<>();

    private FtItems() {}

    /** Name der Einstellung oder "" */
    static String key(ItemStack stack) {
        if (stack.isEmpty()) return "";
        return KNOWN.computeIfAbsent(stack, s -> key(Registries.ITEM.getId(s.getItem()).getPath(), s.contains(DataComponentTypes.CUSTOM_NAME) ? s.getName().getString() : "",
            (s.isIn(ItemTags.ARMOR_ENCHANTABLE)) && Auction.level(s, Enchantments.MENDING) > 0));
    }

    /** name = eigener Name, "" bei gewöhnlichen Gegenständen */
    static String key(String item, String name, boolean mendingArmor) {
        String plain = FtHelper.plain(name, true);
        if (!plain.isEmpty()) {
            if (plain.contains("трапк")) return item.equals("popped_chorus_fruit") ? "ittraptwo" : plain.contains("взрывн") ? "itblasttrap" : "ittrap";
            if (plain.matches("(.*[^а-яё])?стан([^а-яё].*)?")) return "itstun";
            String found = first(NAMES, plain);
            if (found.isEmpty() && item.endsWith("potion")) found = first(POTIONS, plain);
            if (found.isEmpty() && plain.contains("талисман")) found = first(TALISMANS, plain);
            if (!found.isEmpty()) return found;
        }
        if (item.endsWith("shulker_box")) return "itshulker";
        return switch (item) {
            case "totem_of_undying" -> "ittotem";
            case "golden_apple" -> "itgapple";
            case "enchanted_golden_apple" -> "itegapple";
            case "snowball" -> "itsnowball";
            case "crossbow" -> "itcrossbow";
            case "ender_pearl" -> "itpearl";
            case "chorus_fruit" -> "itchorus";
            case "wind_charge" -> "itwindcharge";
            case "experience_bottle" -> "itxp";
            default -> mendingArmor ? "itmending" : "";
        };
    }

    private static String first(String[][] rules, String name) {
        for (String[] rule : rules) if (name.contains(rule[0])) return rule[1];
        return "";
    }

    static boolean used(ItemStack stack) {
        return USED.contains(key(stack));
    }

    static ItemStack icon(String key) {
        String item = ICONS.getOrDefault(key, Catalog.TALISMANS.contains(key) ? "totem_of_undying" : "splash_potion");
        return new ItemStack(Registries.ITEM.get(net.minecraft.util.Identifier.of("minecraft", item)));
    }

    /** Eingestellte Farbe des Gegenstands, 0 = nicht hervorheben */
    static int color(ItemStack stack) {
        if (!Visuals.on("itemcolor")) return 0;
        String key = key(stack);
        return key.isEmpty() || !Visuals.settings.on("itemcolor." + key) ? 0 : 0xFF000000 | Visuals.settings.color("itemcolor." + key + "color");
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        String[][] cases = {{"ender_eye", "[★] Дезориентация", "itdisorient"}, {"netherite_scrap", "[★] Трапка", "ittrap"}, {"prismarine_shard", "Взрывная трапка", "itblasttrap"},
            {"popped_chorus_fruit", "Трапка", "ittraptwo"}, {"nether_star", "[★] Стан", "itstun"}, {"nether_star", "Станция", ""}, {"snowball", "Снежок заморозка", "itfreezeball"}, {"snowball", "", "itsnowball"},
            {"totem_of_undying", "[★] Талисман Крушителя", "itcrusher"}, {"totem_of_undying", "", "ittotem"}, {"splash_potion", "Зелье Ассасина", "itassassin"}, {"red_shulker_box", "", "itshulker"},
            {"sugar", "", ""}, {"sugar", "[★] Явная пыль", "itcleardust"}, {"wind_charge", "", "itwindcharge"}};
        for (String[] c : cases) if (!key(c[0], c[1], false).equals(c[2])) throw new IllegalStateException("FtItems " + c[0] + " " + c[1] + " = " + key(c[0], c[1], false));
        if (!key("diamond_boots", "", true).equals("itmending")) throw new IllegalStateException("FtItems mending");
        for (String[][] rules : new String[][][] {NAMES, POTIONS, TALISMANS}) for (String[] rule : rules) if (!Catalog.ITEM_COLORS.containsKey(rule[1])) throw new IllegalStateException(rule[1]);
        if (!Catalog.ITEM_COLORS.keySet().containsAll(ICONS.keySet()) || !Catalog.ITEM_COLORS.keySet().containsAll(USED)) throw new IllegalStateException("FtItems");
    }
}
