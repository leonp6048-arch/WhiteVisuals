package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;

/**
 * Fast XP: Rechtsklick halten mit Erfahrungsfläschchen wirft jeden Tick (fastxp.rate Würfe). Die Taste fastxp.hold wählt das
 * Fläschchen auch selbst und kehrt beim Loslassen zum alten Fach zurück. „fastxp.key“ schaltet nur das Modul ein und aus.
 */
final class FastXp {
    private FastXp() {}

    private static int back = -1;

    static void tick(MinecraftClient client, Settings settings) {
        var player = client.player;
        if (player == null || client.interactionManager == null) return;
        boolean free = client.currentScreen == null && settings.enabled("fastxp");
        boolean key = free && Keys.down(Math.round(settings.number("fastxp.hold")));
        if (key) {
            if (back < 0) back = player.getInventory().getSelectedSlot();
            if (!player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE)) take(client);
        } else if (back >= 0) {
            player.getInventory().setSelectedSlot(back);
            back = -1;
        }
        if (!(key || free && client.options.useKey.isPressed()) || !player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE) || player.isUsingItem()) return;
        ((de.whitevisuals.mixin.MinecraftClientAccessor) client).whitevisuals$setItemUseCooldown(4); // das Spiel wirft nicht zusätzlich
        int rate = Math.max(1, Math.round(settings.number("fastxp.rate")));
        for (int i = 0; i < rate && player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE); i++) client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.swingHand(Hand.MAIN_HAND);
    }

    /** Fläschchen in die Hand: aus der Schnellleiste wählen, sonst aus dem Inventar ins gewählte Fach */
    private static void take(MinecraftClient client) {
        var player = client.player;
        var inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            if (!inventory.getStack(i).isOf(Items.EXPERIENCE_BOTTLE)) continue;
            var handler = player.playerScreenHandler;
            if (i < 9) inventory.setSelectedSlot(i);
            else if (player.currentScreenHandler == handler && handler.getCursorStack().isEmpty())
                client.interactionManager.clickSlot(handler.syncId, i, inventory.getSelectedSlot(), SlotActionType.SWAP, player);
            return;
        }
    }
}
