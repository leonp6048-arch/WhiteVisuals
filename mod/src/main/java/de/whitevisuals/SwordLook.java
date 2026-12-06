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
        if (original == null || settings == null || !settings.enabled("swords") || !stack.isIn(ItemTags.SWORDS)) return original;
        if (holder != null && holder.getEntity() != null && holder.getEntity() != MinecraftClient.getInstance().player) return original;
        return Identifier.of("whitevisuals", "sword_" + settings.get("swords.design"));
    }
}
