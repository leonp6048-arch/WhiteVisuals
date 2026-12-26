package de.whitevisuals;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;

/**
 * Modul „Resource Packs“ (packs): eigene Texturen aus tools/packs.py in zehn Farbwelten, nur Aussehen und nur beim eigenen
 * Spieler. Talismane (FunTime-Totems, erkannt am Namen), Streitkolben, Rüstung (Item-Bild und getragen), Goldäpfel und Enderperle,
 * Feuer auf dem Bildschirm. Schwerter, normale Totems, Inventar, Partikel und Himmel wählt PacksScreen über ihre eigenen Module.
 */
public final class Packs {
    /** Farbwelten in der Reihenfolge von tools/packs.py */
    static final List<String> PALETTES = List.of("aether", "inferno", "void", "jade", "sakura", "royal", "frost", "toxic", "obsidian", "storm");
    /** FunTime-Talismane: Wortstamm im Namen des Totems → Art (wie in tools/packs.py) */
    private static final String[][] TALISMANS = {{"крушител", "krushitel"}, {"карател", "karatel"}, {"раздор", "razdor"}, {"тиран", "tiran"},
        {"ярост", "yarost"}, {"вихр", "vihr"}, {"ураган", "uragan"}, {"демон", "demon"}};

    private Packs() {}

    /** Gewählte Farbwelt einer Gruppe oder null (Modul aus oder „aus“ gewählt) */
    private static String palette(String key) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("packs")) return null;
        String value = settings.get(key); // Wahl „pk<Farbwelt>“: eigener Name, damit die Texte nicht mit anderen Modulen kollidieren
        return value.startsWith("pk") && PALETTES.contains(value.substring(2)) ? value.substring(2) : null;
    }

    /** Art des Talismans aus dem Namen; ein Totem ohne Talisman-Namen ist „totem“ */
    static String talismanKind(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String[] t : TALISMANS) if (lower.contains(t[0]) || lower.contains(t[1])) return t[1];
        return "totem";
    }

    private static boolean own(HeldItemContext holder) {
        return holder == null || holder.getEntity() == null || holder.getEntity() == MinecraftClient.getInstance().player;
    }

    /** Eigenes Item-Modell oder null (dann gilt das bisherige); aus SwordLook, also im SwordModelMixin für jedes Item-Bild */
    public static Identifier model(ItemStack stack, HeldItemContext holder) {
        if (Visuals.settings == null || !Visuals.settings.enabled("packs") || !own(holder)) return null;
        String name = null;
        if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
            String kind = talismanKind(stack.getName().getString());
            // normales Totem: hat das Modul „Totem-Designs“ Vorrang, sonst das Totem der Farbwelt
            if (kind.equals("totem") && Visuals.settings.enabled("totemskin")) return null;
            String p = palette("packs.talisman");
            if (p != null) name = "talisman_" + p + "_" + kind;
        } else if (stack.isOf(Items.MACE)) {
            String p = palette("packs.mace");
            if (p != null) name = "mace_" + p;
        } else if (stack.isOf(Items.GOLDEN_APPLE) || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE) || stack.isOf(Items.ENDER_PEARL)) {
            String p = palette("packs.items");
            if (p != null) name = (stack.isOf(Items.GOLDEN_APPLE) ? "apple_" : stack.isOf(Items.ENDER_PEARL) ? "pearl_" : "eapple_") + p;
        } else {
            String piece = stack.isIn(ItemTags.HEAD_ARMOR) ? "helmet" : stack.isIn(ItemTags.CHEST_ARMOR) ? "chestplate"
                : stack.isIn(ItemTags.LEG_ARMOR) ? "leggings" : stack.isIn(ItemTags.FOOT_ARMOR) ? "boots" : null;
            String p = piece == null ? null : palette("packs.armor");
            if (p != null) name = piece + "_" + p;
        }
        return name == null ? null : Identifier.of("whitevisuals", "pack/" + name);
    }

    /** Getragene Rüstung des eigenen Spielers: eigenes Rüstungsbild der Farbwelt statt des Materials */
    public static RegistryKey<EquipmentAsset> armor(RegistryKey<EquipmentAsset> original, EquipmentModel.LayerType type, Object state) {
        if (type != EquipmentModel.LayerType.HUMANOID && type != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return original;
        if (!(state instanceof PlayerEntityRenderState player)) return original;
        var self = MinecraftClient.getInstance().player;
        String p = self != null && player.id == self.getId() ? palette("packs.armor") : null;
        return p == null ? original : RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY, Identifier.of("whitevisuals", "pack_" + p));
    }

    /** Feuer auf dem Bildschirm: eigenes, animiertes Bild der Farbwelt aus dem Block-Atlas */
    public static Sprite fire(Sprite original) {
        String p = palette("packs.flame");
        if (p == null || original == null) return original;
        Sprite own = MinecraftClient.getInstance().getAtlasManager()
            .getSprite(new SpriteIdentifier(original.getAtlasId(), Identifier.of("whitevisuals", "block/fire_" + p)));
        // fehlt das Bild im Atlas (z. B. Ressourcen noch nicht neu geladen), zeigt der Atlas sein „fehlt“-Bild: dann lieber das echte Feuer
        return own.getContents().getId().getPath().equals("missingno") ? original : own;
    }
}
