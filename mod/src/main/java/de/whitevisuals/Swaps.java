package de.whitevisuals;

import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;

/**
 * Schnell-Tasten, jede mit eigenem Modul. Die Taste „<modul>.key“ schaltet nur das Modul ein und aus; die Aktions-Tasten
 * haben eigene Namen (fastswap.back, fastswap.<gegenstand>, elytraswap.swap).
 * Fast Swap: je Gegenstand eine Taste (Schwert, Axt, Streitkolben …): aus der Schnellleiste wählen, sonst aus dem Inventar in das
 * gewählte Fach tauschen; Totem in die Zweithand. Dazu eine Taste zurück zum zuletzt gewählten Fach.
 * Elytra Swap: Tausch-Taste legt die Elytra an oder wieder ab (Brustpanzer zurück, ohne Brustpanzer ins Inventar).
 */
public final class Swaps {
    private Swaps() {}

    /** Brustplatz und Zweithand im Inventar-Fenster des Spielers */
    private static final int CHEST_SLOT = 6, OFFHAND_BUTTON = 40;

    /** Gegenstände mit eigener Fast-Swap-Taste: Name der Einstellung → passt dieser Stapel? */
    public static final java.util.Map<String, Predicate<ItemStack>> ITEMS = new java.util.LinkedHashMap<>();
    static {
        ITEMS.put("sword", s -> s.isIn(ItemTags.SWORDS));
        ITEMS.put("axe", s -> s.isIn(ItemTags.AXES));
        ITEMS.put("mace", s -> s.isOf(Items.MACE));
        ITEMS.put("spear", s -> s.isIn(ItemTags.SPEARS));
        ITEMS.put("trident", s -> s.isOf(Items.TRIDENT));
        ITEMS.put("pickaxe", s -> s.isIn(ItemTags.PICKAXES));
        ITEMS.put("pearl", s -> s.isOf(Items.ENDER_PEARL));
        ITEMS.put("gapple", s -> s.isOf(Items.GOLDEN_APPLE));
        ITEMS.put("egapple", s -> s.isOf(Items.ENCHANTED_GOLDEN_APPLE));
        ITEMS.put("chorus", s -> s.isOf(Items.CHORUS_FRUIT));
        ITEMS.put("potion", s -> s.isOf(Items.SPLASH_POTION) || s.isOf(Items.LINGERING_POTION));
        ITEMS.put("drink", s -> s.isOf(Items.POTION));
        ITEMS.put("xpbottle", s -> s.isOf(Items.EXPERIENCE_BOTTLE));
        ITEMS.put("windcharge", s -> s.isOf(Items.WIND_CHARGE));
        ITEMS.put("bow", s -> s.isOf(Items.BOW));
        ITEMS.put("crossbow", s -> s.isOf(Items.CROSSBOW));
        ITEMS.put("snowball", s -> s.isOf(Items.SNOWBALL) || s.isOf(Items.EGG));
        ITEMS.put("rod", s -> s.isOf(Items.FISHING_ROD));
        ITEMS.put("cobweb", s -> s.isOf(Items.COBWEB));
        ITEMS.put("waterbucket", s -> s.isOf(Items.WATER_BUCKET));
        ITEMS.put("lavabucket", s -> s.isOf(Items.LAVA_BUCKET));
        ITEMS.put("flint", s -> s.isOf(Items.FLINT_AND_STEEL));
        ITEMS.put("obsidian", s -> s.isOf(Items.OBSIDIAN));
        ITEMS.put("crystal", s -> s.isOf(Items.END_CRYSTAL));
        ITEMS.put("anchor", s -> s.isOf(Items.RESPAWN_ANCHOR));
        ITEMS.put("glowstone", s -> s.isOf(Items.GLOWSTONE));
        ITEMS.put("blocks", s -> s.getItem() instanceof net.minecraft.item.BlockItem && !s.isOf(Items.OBSIDIAN) && !s.isOf(Items.COBWEB)
            && !s.isOf(Items.RESPAWN_ANCHOR) && !s.isOf(Items.GLOWSTONE)); // Bau-Blöcke zum Abschirmen
        ITEMS.put("firework", s -> s.isOf(Items.FIREWORK_ROCKET));
        ITEMS.put("totem", s -> s.isOf(Items.TOTEM_OF_UNDYING)); // in die Zweithand
        ITEMS.put("shield", s -> s.isOf(Items.SHIELD)); // in die Zweithand
    }

    /** Kommen in die Zweithand statt ins gewählte Fach */
    static final java.util.Set<String> OFFHAND = java.util.Set.of("totem", "shield");

    private static int current = -1, previous = -1;
    private static final java.util.Set<String> down = new java.util.HashSet<>();

    static void tick(MinecraftClient client, Settings settings) {
        var player = client.player;
        if (player == null || client.interactionManager == null) {
            toss = null;
            next = null;
            return;
        }
        if (toss != null && toss.tick(client)) {
            toss = null;
            if (next != null) toss(client, next);
            next = null;
        }
        int selected = player.getInventory().getSelectedSlot();
        if (selected != current) { // zuletzt gewähltes Fach merken (auch per Mausrad oder Zifferntaste)
            previous = current;
            current = selected;
        }
        boolean free = client.currentScreen == null;
        if (free && settings.enabled("fastswap")) {
            if (pressed(client, settings, "fastswap.back") && previous >= 0 && previous < 9) player.getInventory().setSelectedSlot(previous);
            for (var item : ITEMS.entrySet()) {
                if (pressed(client, settings, "fastswap." + item.getKey())) bring(client, item.getValue(), OFFHAND.contains(item.getKey()));
            }
        }
        if (free && settings.enabled("elytraswap") && pressed(client, settings, "elytraswap.swap")) elytraSwap(client);
        if (free && settings.enabled("swapwheel") && pressed(client, settings, "swapwheel.potions")) {
            client.setScreen(new SwapWheelScreen(Math.round(settings.number("swapwheel.potions"))));
        }
    }

    /** Taste gerade gedrückt (Flanke): einmal je Druck */
    private static boolean pressed(MinecraftClient client, Settings settings, String key) {
        if (!held(client, settings, key)) {
            down.remove(key);
            return false;
        }
        return down.add(key);
    }

    private static boolean held(MinecraftClient client, Settings settings, String key) {
        int code = Math.round(settings.number(key));
        return Keys.down(code);
    }

    /** Passenden Gegenstand in die Hand: aus der Schnellleiste wählen, sonst aus dem Inventar ins gewählte Fach (offhand: in die Zweithand) */
    static void bring(MinecraftClient client, Predicate<ItemStack> wanted, boolean offhand) {
        PlayerEntity player = client.player;
        var inventory = player.getInventory();
        if (offhand && wanted.test(player.getOffHandStack())) return;
        if (!offhand) {
            if (wanted.test(player.getMainHandStack())) return;
            for (int i = 0; i < 9; i++) {
                if (wanted.test(inventory.getStack(i))) {
                    inventory.setSelectedSlot(i);
                    return;
                }
            }
        }
        var handler = player.playerScreenHandler;
        if (player.currentScreenHandler != handler || !handler.getCursorStack().isEmpty()) return;
        // Inventar 9–35 hat im Fenster dieselbe Nummer, die Schnellleiste 0–8 liegt dort bei 36–44
        for (int i = offhand ? 0 : 9; i < 36; i++) {
            if (!wanted.test(inventory.getStack(i))) continue;
            int slot = i < 9 ? 36 + i : i;
            client.interactionManager.clickSlot(handler.syncId, slot, offhand ? OFFHAND_BUTTON : inventory.getSelectedSlot(), SlotActionType.SWAP, player);
            return;
        }
    }

    /** Einmal werfen, aus Zweithand, Schnellleiste oder Inventar; danach liegt alles wieder wie vorher und das alte Fach ist gewählt */
    static void toss(MinecraftClient client, Predicate<ItemStack> wanted) {
        PlayerEntity player = client.player;
        if (toss != null) { // der letzte Wurf aus dem Inventar läuft noch: danach werfen
            next = wanted;
            return;
        }
        if (wanted.test(player.getOffHandStack())) {
            use(client, Hand.OFF_HAND);
            return;
        }
        var inventory = player.getInventory();
        int before = inventory.getSelectedSlot(), from = -1;
        for (int i = 0; i < 36 && from < 0; i++) if (wanted.test(inventory.getStack(i))) from = i;
        if (from < 0) return;
        if (from < 9) {
            inventory.setSelectedSlot(from);
            use(client, Hand.MAIN_HAND);
            inventory.setSelectedSlot(before);
            return;
        }
        if (!inventoryFree(player)) return;
        toss = new Toss(player, wanted, from, before, player.getMainHandStack().copy());
        swap(client, from, before);
    }

    private static void use(MinecraftClient client, Hand hand) {
        client.interactionManager.interactItem(client.player, hand);
        client.player.swingHand(hand);
    }

    private static boolean inventoryFree(PlayerEntity player) {
        return player.currentScreenHandler == player.playerScreenHandler && player.playerScreenHandler.getCursorStack().isEmpty();
    }

    /** Inventarplatz mit Schnellleistenfach tauschen und wie beim Schließen des Inventars abmelden, sonst gilt es für den Server als offen */
    private static void swap(MinecraftClient client, int slot, int hotbar) {
        var player = client.player;
        int id = player.playerScreenHandler.syncId;
        client.interactionManager.clickSlot(id, slot, hotbar, SlotActionType.SWAP, player);
        if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>)) {
            player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket(id));
        }
    }

    private static Toss toss;
    private static Predicate<ItemStack> next;

    /** Wurf aus dem Inventar in Schritten wie von Hand: tauschen, werfen, zurücktauschen. Alles in einem Tick verwerfen Server wie FunTime. */
    private static final class Toss {
        private static final int THROW = 3, BACK = 6, CHECK = 10, END = BACK + 5 * CHECK; // Ticks nach dem Tausch
        private final PlayerEntity player;
        private final Predicate<ItemStack> wanted;
        private final int from, hotbar;
        private final ItemStack held;
        private int age;

        Toss(PlayerEntity player, Predicate<ItemStack> wanted, int from, int hotbar, ItemStack held) {
            this.player = player;
            this.wanted = wanted;
            this.from = from;
            this.hotbar = hotbar;
            this.held = held;
        }

        /** true = fertig */
        boolean tick(MinecraftClient client) {
            if (client.player != player) return true; // neue Welt oder Tod
            var inventory = player.getInventory();
            if (age >= BACK - 1 && !inventoryFree(player)) return false; // Truhe offen: zurücktauschen, sobald sie zu ist
            age++;
            ItemStack hand = inventory.getStack(hotbar);
            if (age == THROW && inventory.getSelectedSlot() == hotbar && wanted.test(hand)) use(client, Hand.MAIN_HAND);
            if (age < BACK || (age - BACK) % CHECK != 0) return false;
            // Server lehnen den Rücktausch manchmal ab und legen alles zurück: darum nachsehen und wiederholen
            boolean potion = wanted.test(hand);
            if (age >= END || !potion && ItemStack.areItemsEqual(hand, held)) return true;
            if (!potion && !hand.isEmpty()) return true; // Spieler hat selbst etwas ins Fach gelegt
            int at = ItemStack.areItemsEqual(inventory.getStack(from), held) ? from : -1;
            for (int i = 9; i < 36 && at < 0; i++) if (ItemStack.areItemsAndComponentsEqual(inventory.getStack(i), held)) at = i; // vom Server woanders abgelegt
            if (at >= 0) swap(client, at, hotbar);
            return false;
        }
    }

    /** Für den Spieltest: Fast-Swap-Taste eines Gegenstands wie per Druck */
    public static void testBring(MinecraftClient client, String item) {
        bring(client, ITEMS.get(item), OFFHAND.contains(item));
    }

    /** Für den Spieltest: ein Elytra-Tausch wie per Taste */
    public static void testElytra(MinecraftClient client) {
        elytraSwap(client);
    }

    /**
     * Elytra an, wenn ein Brustpanzer oder nichts getragen wird; mit Elytra den besten Brustpanzer zurück, ohne Brustpanzer
     * wandert die Elytra ins Inventar. Inventar und Schnellleiste werden durchsucht.
     */
    private static void elytraSwap(MinecraftClient client) {
        var player = client.player;
        var handler = player.playerScreenHandler;
        if (player.currentScreenHandler != handler || !handler.getCursorStack().isEmpty()) return;
        boolean wearingElytra = player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        int best = -1, bestRank = -1;
        for (int slot = 9; slot <= 44; slot++) { // Inventar 9–35, Schnellleiste 36–44
            ItemStack stack = handler.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            int rank;
            if (!wearingElytra) rank = stack.isOf(Items.ELYTRA) ? 1 : -1;
            else {
                var equippable = stack.get(net.minecraft.component.DataComponentTypes.EQUIPPABLE);
                rank = equippable == null || equippable.slot() != EquipmentSlot.CHEST || stack.isOf(Items.ELYTRA) ? -1
                    // shortcut: Netherite > Diamant > Rest; bei Bedarf über die Rüstungswerte vergleichen
                    : stack.isOf(Items.NETHERITE_CHESTPLATE) ? 3 : stack.isOf(Items.DIAMOND_CHESTPLATE) ? 2 : 1;
            }
            if (rank > bestRank) {
                bestRank = rank;
                best = slot;
            }
        }
        if (bestRank < 0) {
            // ablegen ohne Brustpanzer: Elytra per Shift-Klick ins Inventar
            if (wearingElytra) client.interactionManager.clickSlot(handler.syncId, CHEST_SLOT, 0, SlotActionType.QUICK_MOVE, player);
            return;
        }
        // wie von Hand: aufnehmen, auf den Brustplatz legen (tauscht), das Abgelegte zurück an die alte Stelle
        client.interactionManager.clickSlot(handler.syncId, best, 0, SlotActionType.PICKUP, player);
        client.interactionManager.clickSlot(handler.syncId, CHEST_SLOT, 0, SlotActionType.PICKUP, player);
        client.interactionManager.clickSlot(handler.syncId, best, 0, SlotActionType.PICKUP, player);
    }
}
