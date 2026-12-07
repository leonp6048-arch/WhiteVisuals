package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Schnell-Tasten, jede mit eigenem Modul (aus bis zum Einschalten). Bewusst im Tempo eines Menschen, damit Anti-Cheats nichts sehen:
 * Fast Swap: Taste springt zum zuletzt gewählten Fach der Schnellleiste zurück (nur die Auswahl, kein Klick im Inventar).
 * Fast XP: solange die Taste gehalten wird, Erfahrungsfläschchen wählen und werfen, so schnell wie gehaltenes Rechtsklicken
 * im Spiel (alle 4 Ticks); beim Loslassen zurück zum vorigen Fach.
 * Elytra Swap: Taste tauscht Brustpanzer und Elytra, ein Druck = ein Tausch (drei Klicks wie von Hand, nur ohne offenes Inventar).
 */
public final class Swaps {
    private Swaps() {}

    /** Wurfabstand in Ticks wie gehaltenes Rechtsklicken im Spiel */
    private static final int XP_TICKS = 4;
    /** Brustplatz im Inventar-Fenster des Spielers */
    private static final int CHEST_SLOT = 6;

    private static int current = -1, previous = -1, xpReturn = -1, xpWait;
    private static boolean swapDown, elytraDown;

    static void tick(MinecraftClient client, Settings settings) {
        var player = client.player;
        if (player == null || client.interactionManager == null) return;
        int selected = player.getInventory().getSelectedSlot();
        if (selected != current) { // zuletzt gewähltes Fach merken (auch per Mausrad oder Zifferntaste)
            previous = current;
            current = selected;
        }
        boolean free = client.currentScreen == null;
        // Fast Swap
        boolean swap = free && settings.enabled("fastswap") && held(client, settings, "fastswap.key");
        if (swap && !swapDown && previous >= 0 && previous < 9) player.getInventory().setSelectedSlot(previous);
        swapDown = swap;
        // Fast XP
        boolean xp = free && settings.enabled("fastxp") && held(client, settings, "fastxp.key");
        if (xp) {
            int bottle = hotbarSlot(player, Items.EXPERIENCE_BOTTLE);
            if (bottle >= 0) {
                if (xpReturn < 0) xpReturn = selected;
                player.getInventory().setSelectedSlot(bottle);
                if (xpWait-- <= 0 && !player.getItemCooldownManager().isCoolingDown(player.getMainHandStack())) {
                    client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                    player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                    xpWait = XP_TICKS - 1;
                }
            }
        } else if (xpReturn >= 0) {
            player.getInventory().setSelectedSlot(xpReturn);
            xpReturn = -1;
            xpWait = 0;
        }
        // Elytra Swap
        boolean elytra = free && settings.enabled("elytraswap") && held(client, settings, "elytraswap.key");
        if (elytra && !elytraDown) elytraSwap(client);
        elytraDown = elytra;
    }

    /** Für den Spieltest: ein Elytra-Tausch wie per Taste */
    public static void testElytra(MinecraftClient client) {
        elytraSwap(client);
    }

    private static boolean held(MinecraftClient client, Settings settings, String key) {
        int code = Math.round(settings.number(key));
        return code > 0 && InputUtil.isKeyPressed(client.getWindow(), code);
    }

    private static int hotbarSlot(net.minecraft.entity.player.PlayerEntity player, net.minecraft.item.Item item) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getStack(i).isOf(item)) return i;
        return -1;
    }

    /** Elytra an, wenn ein Brustpanzer (oder nichts) getragen wird, sonst den besten Brustpanzer; aus Inventar oder Schnellleiste */
    private static void elytraSwap(MinecraftClient client) {
        var player = client.player;
        var handler = player.playerScreenHandler;
        if (player.currentScreenHandler != handler || !handler.getCursorStack().isEmpty()) return;
        boolean wearingElytra = player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        int best = -1;
        double bestArmor = -1;
        for (int slot = 9; slot <= 44; slot++) { // Inventar 9–35, Schnellleiste 36–44
            ItemStack stack = handler.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            if (!wearingElytra) {
                if (stack.isOf(Items.ELYTRA)) {
                    best = slot;
                    break;
                }
            } else {
                var equippable = stack.get(net.minecraft.component.DataComponentTypes.EQUIPPABLE);
                if (equippable == null || equippable.slot() != EquipmentSlot.CHEST || stack.isOf(Items.ELYTRA)) continue;
                // shortcut: Netherite > Diamant > Rest, reicht für den üblichen Tausch; bei Bedarf über Rüstungswerte vergleichen
                double armor = stack.getItem() == Items.NETHERITE_CHESTPLATE ? 9 : stack.getItem() == Items.DIAMOND_CHESTPLATE ? 8 : 1;
                if (armor > bestArmor) {
                    bestArmor = armor;
                    best = slot;
                }
            }
        }
        if (best < 0) return;
        // wie von Hand: aufnehmen, auf den Brustplatz legen (tauscht), das Abgelegte zurück an die alte Stelle
        client.interactionManager.clickSlot(handler.syncId, best, 0, SlotActionType.PICKUP, player);
        client.interactionManager.clickSlot(handler.syncId, CHEST_SLOT, 0, SlotActionType.PICKUP, player);
        client.interactionManager.clickSlot(handler.syncId, best, 0, SlotActionType.PICKUP, player);
    }
}
