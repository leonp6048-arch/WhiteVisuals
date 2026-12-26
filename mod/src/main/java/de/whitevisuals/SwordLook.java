package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;

/**
 * Eigene Schwert-Designs (Modul „swords“, Texturen und Modelle aus tools/swords.py): jedes Schwert (Holz bis Netherite und
 * Schwerter mit eigenem Modell vom Server) zeigt das gewählte Design. Umgeleitet wird das Item-Modell selbst (SwordModelMixin),
 * nicht die Definition minecraft:items/*_sword: die ersetzen Server-Ressourcenpakete (FunTime u. a.) gern, dann griff das Design
 * bei Netherite-Schwertern nicht. Nur Aussehen, nur eigene Schwerter (Hand, Inventar); andere Spieler behalten ihr Aussehen.
 */
public final class SwordLook {
    private SwordLook() {}

    public static Identifier model(ItemStack stack, HeldItemContext holder, Identifier original) {
        Settings settings = Visuals.settings;
        if (original == null || settings == null) return original;
        // Resource Packs: Talismane, Streitkolben, Rüstung, Äpfel, Perle; eigene Modelle (Zwinker-Pop) bleiben
        Identifier pack = original.getNamespace().equals("whitevisuals") ? null : Packs.model(stack, holder);
        if (pack != null) return pack;
        // Totem: nur das echte Modell des Spiels (der Zwinker-Pop hat sein eigenes), überall wo das eigene Totem zu sehen ist
        if (settings.enabled("totemskin") && stack.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING) && original.getNamespace().equals("minecraft")
            && (holder == null || holder.getEntity() == null || holder.getEntity() == MinecraftClient.getInstance().player))
            return Identifier.of("whitevisuals", "totem_" + settings.get("totemskin.design"));
        if (!settings.enabled("swords")) return original;
        String kind = stack.isIn(ItemTags.SWORDS) ? "sword" : !settings.on("swords.tools") ? null : stack.isIn(ItemTags.AXES) ? "axe"
            : stack.isIn(ItemTags.PICKAXES) ? "pickaxe" : stack.isIn(ItemTags.SHOVELS) ? "shovel" : stack.isIn(ItemTags.HOES) ? "hoe" : null;
        if (kind == null) return original;
        if (holder != null && holder.getEntity() != null && holder.getEntity() != MinecraftClient.getInstance().player) return original;
        return Identifier.of("whitevisuals", kind + "_" + settings.get("swords.design"));
    }
}
