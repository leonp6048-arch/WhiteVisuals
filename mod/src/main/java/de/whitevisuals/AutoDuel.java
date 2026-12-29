package de.whitevisuals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

/**
 * ReallyWorld: sucht einen Duell-Gegner. Schickt der Reihe nach Spielern aus der TAB-Liste /duel, wählt im Menü den eingestellten
 * Kit und bestätigt. Sobald jemand annimmt, schaltet sich das Modul aus. Kämpft nie selbst. Geld wird nicht gesetzt: das Feld
 * dafür im Menü ist nicht bekannt. Fächer werden nur am Namen erkannt; passt keiner, hört das Modul auf, statt blind zu klicken.
 */
final class AutoDuel {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern STARTED = Pattern.compile("дуэли » игрок \\S+ принял ваш запрос|^(\\d{2}:\\d{2}\\s+)?начался матч против");
    private static final Pattern CONFIRM = Pattern.compile("отправить|подтверд|начать|создать|бросить вызов");
    /** Kit → Teil des Namens, russisch oder in Umschrift (der Server schreibt „chiterskii rai“) */
    private static final Map<String, Pattern> KITS = Map.of(
        "adballs", Pattern.compile("(^|[^а-яa-z])(шар|shar)"), "adshield", Pattern.compile("щит|shchit|schit"), "adthorns", Pattern.compile("шип|ship"),
        "adbow", Pattern.compile("(^|[^а-яa-z])(лук|luk)([^а-яa-z]|$)"), "adtotem", Pattern.compile("тотем|totem"), "adnodebuff", Pattern.compile("но\\s?у?\\s?деба|no\\s?debuf"),
        "adclassic", Pattern.compile("классик|klassik|classic"), "adcheater", Pattern.compile("читерск|chitersk"), "adnether", Pattern.compile("незер|nezer|nether"));
    private static final long SAME_PLAYER_MS = 300_000;

    private enum Step { IDLE, KIT, CONFIRM }

    private static final Map<String, Long> ASKED = new HashMap<>();
    private static Step step = Step.IDLE;
    private static long due, since;
    private static int ready;
    private static boolean running;
    /** Nur für den Spieltest: Menü ohne Server prüfen */
    static boolean test;

    private AutoDuel() {}

    static boolean onReallyworld() {
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        String address = server == null ? "" : server.address.toLowerCase(Locale.ROOT);
        return test || address.contains("reallyworld") || address.contains("playrw");
    }

    static void tick(MinecraftClient client, Settings settings) {
        boolean on = settings.enabled("autoduel") && client.player != null && client.interactionManager != null && onReallyworld();
        if (!on) {
            // Server verlassen: nicht beim nächsten Beitritt von selbst weitermachen
            if (running && client.world == null && settings.enabled("autoduel")) off(settings);
            running = false;
            step = Step.IDLE;
            return;
        }
        long now = System.currentTimeMillis();
        if (!running) due = now;
        running = true;
        if (step != Step.IDLE) {
            menu(client, settings, now);
            return;
        }
        if (now < due || client.currentScreen != null || client.player.isDead() || PvpGuard.left() > 0) return;
        due = now + Math.round(settings.number("autoduel.addelay")) * 1000L;
        ASKED.values().removeIf(at -> now - at > SAME_PLAYER_MS);
        List<String> names = new ArrayList<>();
        for (var entry : client.player.networkHandler.getPlayerList()) {
            String name = entry.getProfile().name();
            if (NAME.matcher(name).matches() && !entry.getProfile().id().equals(client.player.getUuid()) && !ASKED.containsKey(name)) names.add(name);
        }
        if (names.isEmpty()) return;
        String name = names.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(names.size()));
        ASKED.put(name, now);
        client.player.networkHandler.sendChatCommand("duel " + name);
        expect(Step.KIT, now);
    }

    private static void expect(Step next, long now) {
        step = next;
        since = now;
        ready = 0;
    }

    private static void menu(MinecraftClient client, Settings settings, long now) {
        List<Slot> slots = new ArrayList<>();
        if (client.currentScreen instanceof HandledScreen<?> screen && client.player.currentScreenHandler != client.player.playerScreenHandler) {
            for (Slot slot : screen.getScreenHandler().slots) if (!(slot.inventory instanceof PlayerInventory) && slot.hasStack()) slots.add(slot);
        }
        Pattern wanted = step == Step.KIT ? KITS.get(settings.get("autoduel.adkit")) : CONFIRM;
        Slot found = null;
        for (Slot slot : slots) if (wanted.matcher(FtHelper.plain(slot.getStack().getName().getString(), false)).find()) {
            found = slot;
            break;
        }
        if (found != null) {
            if (++ready < 5) return; // Menü kurz stehen lassen, der Inhalt kommt in Teilen
            client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId, found.id, 0, SlotActionType.PICKUP, client.player);
            if (step == Step.KIT) expect(Step.CONFIRM, now);
            else {
                step = Step.IDLE;
                due = Math.max(due, now + 2000);
            }
            return;
        }
        ready = 0;
        if (now - since < 3000) return;
        if (slots.isEmpty()) { // kein Menü: Spieler nicht erreichbar oder Antwort nur im Chat
            step = Step.IDLE;
            return;
        }
        System.out.println("Aetheris Auto Duel, " + step + ": " + client.currentScreen.getTitle().getString() + " " + slots.stream().map(s -> s.id + "=" + s.getStack().getName().getString()).toList());
        client.player.closeHandledScreen();
        client.player.sendMessage(Text.translatable("whitevisuals.autoduel.unknown"), false);
        off(settings);
    }

    /** Für den Spieltest: als wäre /duel gerade geschickt */
    static void testMenu() {
        test = running = true;
        due = Long.MAX_VALUE;
        expect(Step.KIT, System.currentTimeMillis());
    }

    /** Jede Chatzeile (ChatMixin) */
    static void chat(String line) {
        if (running && STARTED.matcher(FtHelper.plain(line, false)).find()) off(Visuals.settings);
    }

    private static void off(Settings settings) {
        step = Step.IDLE;
        running = false;
        if (!settings.chosen("autoduel")) return;
        settings.toggle("autoduel");
        Hud.toggled("autoduel", false);
        settings.save();
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        if (!STARTED.matcher("21:34  дуэли » игрок name_1 принял ваш запрос на поединок").find() || !STARTED.matcher("21:34  начался матч против name(3029) с китом chiterskii rai.").find()
            || STARTED.matcher("дуэли » игрок a победил игрока b").find() || STARTED.matcher("21:27  запрос на поединок отправлен").find()) throw new IllegalStateException("Auto Duel: Chat");
        if (!KITS.keySet().equals(java.util.Set.copyOf(Catalog.option("autoduel.adkit").choices()))) throw new IllegalStateException("Auto Duel: Kits");
        String[][] names = {{"Шары", "adballs"}, {"Щит", "adshield"}, {"Шипы 3", "adthorns"}, {"Лук", "adbow"}, {"Тотемы", "adtotem"}, {"Но дебафф", "adnodebuff"}, {"Классик", "adclassic"},
            {"Читерский рай", "adcheater"}, {"chiterskii rai", "adcheater"}, {"Незеритка", "adnether"}};
        for (String[] name : names) for (var kit : KITS.entrySet())
            if (kit.getValue().matcher(FtHelper.plain(name[0], false)).find() != kit.getKey().equals(name[1])) throw new IllegalStateException("Auto Duel: " + name[0] + " " + kit.getKey());
    }
}
