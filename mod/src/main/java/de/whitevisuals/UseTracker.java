package de.whitevisuals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Item-Nutzung: zeigt am Bildrand, wenn sichtbare Spieler in der Nähe ein Totem verlieren, einen (verzauberten) Goldapfel
 * essen, einen Trank trinken oder eine Enderperle werfen. Nur was ohnehin zu sehen ist; nichts durch Wände.
 */
final class UseTracker {
    private static final Map<Integer, ItemStack> USING = new HashMap<>();
    private static final Map<Integer, Integer> USE_TICKS = new HashMap<>();
    private static final Map<Integer, Integer> PEARLS_SEEN = new HashMap<>();

    private UseTracker() {}

    static void tick(MinecraftClient client, List<Entity> near) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("usetracker") || client.player == null) {
            USING.clear();
            USE_TICKS.clear();
            return;
        }
        Map<Integer, Boolean> alive = new HashMap<>();
        for (Entity entity : near) {
            if (!(entity instanceof PlayerEntity player) || player == client.player || player.isInvisible() || !client.player.canSee(player)) continue;
            int id = player.getId();
            alive.put(id, true);
            ItemStack before = USING.get(id);
            if (player.isUsingItem()) {
                USING.put(id, player.getActiveItem().copy());
                USE_TICKS.put(id, player.getItemUseTime());
            } else if (before != null) { // fertig benutzt (lange genug gehalten), nicht abgebrochen
                int held = USE_TICKS.getOrDefault(id, 0);
                if (before.isOf(Items.ENCHANTED_GOLDEN_APPLE) && held >= 30 && settings.on("usetracker.gapples")) say("egapple", player, 0);
                else if (before.isOf(Items.GOLDEN_APPLE) && held >= 30 && settings.on("usetracker.gapples")) say("gapple", player, 0);
                else if (before.isOf(Items.POTION) && held >= 30 && settings.on("usetracker.potions")) say("potion", player, 0);
                USING.remove(id);
            }
        }
        // geworfene Perlen: neue Enderperle in der Nähe eines sichtbaren Spielers
        if (settings.on("usetracker.pearls")) {
            for (Entity entity : near) {
                if (!(entity instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pearl) || PEARLS_SEEN.containsKey(pearl.getId())) continue;
                PEARLS_SEEN.put(pearl.getId(), pearl.age);
                if (pearl.getOwner() instanceof PlayerEntity owner && owner != client.player && pearl.age < 5) say("pearl", owner, 0);
            }
            if (PEARLS_SEEN.size() > 200) PEARLS_SEEN.clear();
        }
        USING.keySet().removeIf(id -> !alive.containsKey(id));
        USE_TICKS.keySet().removeIf(id -> !alive.containsKey(id));
    }

    /** Eine Meldung: wer, womit, wie oft; gleiche Meldungen werden zusammengezählt */
    private static final class Entry {
        final String name, key;
        final ItemStack stack;
        int count;
        long at, born;
        float y = Float.NaN;

        Entry(String name, String key, ItemStack stack) {
            this.name = name;
            this.key = key;
            this.stack = stack;
        }
    }

    private static final List<Entry> FEED = new ArrayList<>();
    private static final int W = 128, ROW = 24, MAX = 5;

    /** Neue Meldung; count > 0 setzt die Zahl fest (Totems seit Beginn), sonst zählt sie hier hoch */
    static void say(String key, PlayerEntity player, int count) {
        String name = player.getName().getString();
        long now = System.currentTimeMillis();
        Entry entry = null;
        for (Entry e : FEED) if (e.name.equals(name) && e.key.equals(key)) entry = e;
        if (entry == null) {
            entry = new Entry(name, key, new ItemStack(switch (key) {
                case "totem" -> Items.TOTEM_OF_UNDYING;
                case "egapple" -> Items.ENCHANTED_GOLDEN_APPLE;
                case "gapple" -> Items.GOLDEN_APPLE;
                case "potion" -> Items.POTION;
                default -> Items.ENDER_PEARL;
            }));
            entry.born = now;
            FEED.add(0, entry);
            if (FEED.size() > MAX) FEED.remove(FEED.size() - 1);
        }
        entry.count = count > 0 ? count : entry.count + 1;
        entry.at = now;
    }

    /** Liste am rechten Rand: Gegenstand, Name, was passiert ist, Anzahl; unten läuft die Restzeit ab */
    static float[] draw(net.minecraft.client.gui.DrawContext context, MinecraftClient client, int width, int height) {
        Settings settings = Visuals.settings;
        long now = System.currentTimeMillis();
        float life = settings.number("usetracker.stay") * 1000f;
        FEED.removeIf(e -> now - e.at > life);
        List<Entry> shown = FEED;
        if (FEED.isEmpty() && (client.currentScreen instanceof HudEditorScreen || client.currentScreen instanceof MenuScreen) && client.player != null) {
            Entry one = new Entry(client.player.getName().getString(), "totem", new ItemStack(Items.TOTEM_OF_UNDYING)), two = new Entry("Steve", "egapple", new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            one.count = 2;
            two.count = 1;
            one.at = two.at = now - (long) (life * 0.3f);
            shown = List.of(one, two);
        }
        if (shown.isEmpty()) return null;
        float x = width - W - 6, y = height * 0.36f;
        int accent = settings.color("usetracker.color");
        for (int i = 0; i < shown.size(); i++) {
            Entry e = shown.get(i);
            float age = (now - e.born) / 260f, in = age >= 1 ? 1 : 1 - (1 - age) * (1 - age) * (1 - age), left = 1 - (now - e.at) / life, out = Math.min(1, left * life / 300f);
            float target = y + i * ROW;
            e.y = Float.isNaN(e.y) ? target : e.y + (target - e.y) * 0.25f; // Reihen rücken weich nach
            float rx = x + (1 - in * out) * 26, ry = e.y, fade = Ui.fade;
            Ui.fade = fade * in * out;
            Ui.card(context, rx, ry, W, ROW - 3, 7, accent, 0.9f);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(rx + 5, ry + 3.5f);
            context.getMatrices().scale(0.85f, 0.85f);
            if (Ui.fade > 0.35f) context.drawItem(e.stack, 0, 0);
            context.getMatrices().popMatrix();
            String count = "×" + e.count;
            float cw = e.count > 1 ? Ui.boldWidth(count) + 9 : 0;
            Ui.bold(context, Ui.fit(e.name, (int) (W - 32 - cw)), rx + 24, ry + 2.6f, 0xFFFFFFFF);
            Ui.text(context, Ui.fit(Text.translatable("whitevisuals.usetracker." + e.key).getString(), (int) (W - 32 - cw)), rx + 24, ry + 11, 0xFF9C9CA6);
            if (e.count > 1) {
                Ui.round(context, rx + W - cw - 5, ry + 5, cw, 11, 5.5f, Ui.alpha(accent, 0.2f));
                Ui.bold(context, count, rx + W - cw - 0.5f, ry + 6.6f, 0xFF000000 | accent);
            }
            Ui.round(context, rx + 7, ry + ROW - 4.2f, (W - 14) * Math.max(0, left), 0.7f, 0.35f, Ui.alpha(accent, 0.5f));
            Ui.fade = fade;
        }
        return new float[] {x, y, W, shown.size() * ROW - 3};
    }
}
