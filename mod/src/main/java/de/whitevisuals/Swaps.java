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
            return;
        }
        if (toss != null && toss.tick(client)) toss = null;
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
        if (free && settings.enabled("offhandswap") && pressed(client, settings, "offhandswap.swap")) offhandSwap(client, settings);
        if (free && settings.enabled("elytraswap") && pressed(client, settings, "elytraswap.swap")) elytraSwap(client);
    }

    /** Taste gedrückt (Code wie in Keys): öffnet das Auswahlrad sofort statt erst im nächsten Tick; true = Druck verbraucht */
    public static boolean openWheel(int code) {
        MinecraftClient client = MinecraftClient.getInstance();
        Settings settings = Visuals.settings;
        if (client.currentScreen != null || client.player == null || settings == null || !settings.enabled("swapwheel")
            || code <= 0 || code != Math.round(settings.number("swapwheel.potions"))) return false;
        client.setScreen(new SwapWheelScreen(code));
        return true;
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

    /** Talisman oder Sphäre, am Namen erkannt (ReallyWorld nennt Sphären „Шар“) */
    private static boolean charm(ItemStack stack, String kind) {
        if (!stack.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) return false;
        String name = FtHelper.plain(stack.getName().getString(), true);
        return kind.equals("ostalisman") ? name.contains("талисман") : stack.isOf(Items.PLAYER_HEAD) && (name.contains("сфер") || name.contains("шар"));
    }

    /** Ein Druck, ein Tausch: liegt „Tauschen von“ in der Zweithand, kommt „Tauschen auf“, sonst zurück. Bei zweimal derselben Art ein anderes Stück */
    static void offhandSwap(MinecraftClient client, Settings settings) {
        PlayerEntity player = client.player;
        if (!inventoryFree(player)) return;
        ItemStack held = player.getOffHandStack();
        String from = settings.get("offhandswap.osfrom"), to = settings.get("offhandswap.osto"), kind = !from.equals(to) && charm(held, to) ? from : to;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!charm(stack, kind) || ItemStack.areItemsAndComponentsEqual(stack, held)) continue;
            swap(client, i < 9 ? 36 + i : i, OFFHAND_BUTTON);
            return;
        }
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
        if (player == null) return;
        if (wanted.test(player.getOffHandStack())) {
            use(client, Hand.OFF_HAND);
            return;
        }
        for (int i = 0; i < 9; i++) {
            if (toss != null && toss.now != null && i == toss.hotbar) continue; // gehört schon dem laufenden Wurf
            if (!wanted.test(player.getInventory().getStack(i))) continue;
            throwFrom(client, i);
            return;
        }
        if (find(player, wanted) < 0 || !inventoryFree(player)) return;
        if (toss == null) toss = new Toss(player);
        toss.queue.add(wanted);
        if (toss.now == null) toss.start(client);
    }

    private static void throwFrom(MinecraftClient client, int slot) {
        var inventory = client.player.getInventory();
        int before = inventory.getSelectedSlot();
        inventory.setSelectedSlot(slot);
        use(client, Hand.MAIN_HAND);
        inventory.setSelectedSlot(before);
    }

    /** Platz im Inventar (9–35) mit diesem Gegenstand, sonst -1 */
    private static int find(PlayerEntity player, Predicate<ItemStack> wanted) {
        for (int i = 9; i < 36; i++) if (wanted.test(player.getInventory().getStack(i))) return i;
        return -1;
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
    /** Ticks zwischen Tausch, Wurf und Rücktausch; steigt auf 3, sobald ein Server einen schnellen Wurf zurücknimmt */
    private static int delay = 1;

    /**
     * Würfe aus dem Inventar in Schritten wie von Hand: tauschen, werfen, nächster Trank oder zurücktauschen. Alles in einem Tick
     * verwerfen Server wie FunTime. Danach wird nachgesehen, ob der Server alles angenommen hat; das hält neue Würfe nicht auf.
     */
    private static final class Toss {
        private static final int CHECK = 10, END = 50; // Ticks
        private final PlayerEntity player;
        private final int hotbar;
        private final java.util.ArrayDeque<Predicate<ItemStack>> queue = new java.util.ArrayDeque<>();
        private final java.util.List<Predicate<ItemStack>> tossed = new java.util.ArrayList<>();
        private ItemStack held; // lag vor dem Wurf in der Hand
        private int home = 9; // dort liegt es solange
        private Predicate<ItemStack> now, last; // unterwegs in die Hand; zuletzt geworfen und noch nicht bestätigt
        private boolean retry;
        private int age, left;

        Toss(PlayerEntity player) {
            this.player = player;
            this.hotbar = player.getInventory().getSelectedSlot();
            this.held = player.getMainHandStack().copy();
        }

        private ItemStack hand() {
            return player.getInventory().getStack(hotbar);
        }

        /** Von diesen Würfen in die Hand geholt, nicht vom Spieler selbst */
        private boolean mine(ItemStack stack) {
            return tossed.stream().anyMatch(wanted -> wanted.test(stack));
        }

        private int count(Predicate<ItemStack> wanted) {
            int count = 0;
            for (int i = 0; i < 36; i++) if (wanted.test(player.getInventory().getStack(i))) count += player.getInventory().getStack(i).getCount();
            return count;
        }

        /** Nächsten Trank aus der Reihe in die Hand holen */
        void start(MinecraftClient client) {
            Predicate<ItemStack> wanted = queue.poll();
            int from = wanted.test(hand()) ? hotbar : find(player, wanted);
            if (from < 0) return;
            tossed.add(wanted);
            if (from != hotbar) {
                if (!hand().isEmpty() && !mine(hand())) held = hand().copy();
                if (ItemStack.areItemsAndComponentsEqual(hand(), held)) home = from;
                swap(client, from, hotbar);
            }
            now = wanted;
            age = 0;
        }

        /** true = fertig */
        boolean tick(MinecraftClient client) {
            if (client.player != player) return true; // neue Welt oder Tod
            if (!inventoryFree(player)) { // Truhe offen: nichts mehr werfen, zurücktauschen, sobald sie zu ist
                now = null;
                queue.clear();
                age = 0;
                return false;
            }
            age++;
            if (now != null) {
                if (age < delay) return false;
                last = null;
                if (!now.test(hand())) { // verspätete Antwort des Servers auf den Wurf davor hat die Hand kurz geleert: warten, dann einmal neu holen
                    if (age < CHECK + ping(client)) return false;
                    if (!retry) queue.addFirst(now);
                    retry = !retry;
                    now = null;
                    delay = 3;
                    age = 0;
                    return false;
                }
                int before = count(now);
                throwFrom(client, hotbar);
                left = count(now);
                if (left < before && !retry) last = now;
                retry = false;
                now = null;
                age = 0;
                return false;
            }
            if (age < delay) return false;
            if (!queue.isEmpty()) {
                start(client);
                return false;
            }
            // Trank nach Antwort des Servers wieder da: Wurf kam nicht an, einmal langsamer wiederholen
            // shortcut: ein in dieser halben Sekunde aufgehobener gleicher Trank zählt auch als „wieder da“
            if (last != null && age >= CHECK + ping(client)) {
                boolean lost = count(last) > left;
                if (lost) {
                    delay = 3;
                    retry = true;
                    queue.add(last);
                }
                last = null;
                if (lost) {
                    start(client);
                    return false;
                }
            }
            if ((age - delay) % CHECK != 0) return false;
            return restore(client) && age > delay && last == null || age >= END;
        }

        private int ping(MinecraftClient client) {
            var entry = client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(player.getUuid());
            return entry == null ? 0 : Math.max(0, Math.min(20, entry.getLatency() / 50));
        }

        /** Alten Gegenstand zurück in die Hand; true = liegt schon dort. Server lehnen den Rücktausch manchmal ab, darum mehrmals aufgerufen */
        private boolean restore(MinecraftClient client) {
            ItemStack hand = hand();
            if (ItemStack.areItemsAndComponentsEqual(hand, held)) return true;
            if (!hand.isEmpty() && !mine(hand)) return true; // Spieler hat selbst etwas ins Fach gelegt
            var inventory = player.getInventory();
            int at = ItemStack.areItemsAndComponentsEqual(inventory.getStack(home), held) ? home : find(player, s -> ItemStack.areItemsAndComponentsEqual(s, held));
            if (at < 0 && ItemStack.areItemsEqual(inventory.getStack(home), held)) at = home; // Server hat ihn dabei verändert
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
