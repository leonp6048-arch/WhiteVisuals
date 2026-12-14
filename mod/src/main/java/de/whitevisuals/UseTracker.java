package de.whitevisuals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Item-Nutzung: meldet im Chat, wenn sichtbare Spieler in der Nähe ein Totem verlieren, einen (verzauberten) Goldapfel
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
                String name = player.getName().getString();
                if (before.isOf(Items.ENCHANTED_GOLDEN_APPLE) && held >= 30 && settings.on("usetracker.gapples")) say("whitevisuals.usetracker.egapple", name, 0);
                else if (before.isOf(Items.GOLDEN_APPLE) && held >= 30 && settings.on("usetracker.gapples")) say("whitevisuals.usetracker.gapple", name, 0);
                else if (before.isOf(Items.POTION) && held >= 30 && settings.on("usetracker.potions")) say("whitevisuals.usetracker.potion", name, 0);
                USING.remove(id);
            }
        }
        // geworfene Perlen: neue Enderperle in der Nähe eines sichtbaren Spielers
        if (settings.on("usetracker.pearls")) {
            for (Entity entity : near) {
                if (!(entity instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pearl) || PEARLS_SEEN.containsKey(pearl.getId())) continue;
                PEARLS_SEEN.put(pearl.getId(), pearl.age);
                if (pearl.getOwner() instanceof PlayerEntity owner && owner != client.player && pearl.age < 5) say("whitevisuals.usetracker.pearl", owner.getName().getString(), 0);
            }
            if (PEARLS_SEEN.size() > 200) PEARLS_SEEN.clear();
        }
        USING.keySet().removeIf(id -> !alive.containsKey(id));
        USE_TICKS.keySet().removeIf(id -> !alive.containsKey(id));
    }

    /** Kurze Zeile im Chat, nur für dich sichtbar */
    static void say(String key, String name, int count) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud == null) return;
        Text line = Text.literal("◆ ").formatted(Formatting.DARK_AQUA)
            .append(Text.literal(name).formatted(Formatting.WHITE))
            .append(Text.literal(" ").append(count > 0 ? Text.translatable(key, count) : Text.translatable(key)).formatted(Formatting.GRAY));
        client.inGameHud.getChatHud().addMessage(line);
    }
}
