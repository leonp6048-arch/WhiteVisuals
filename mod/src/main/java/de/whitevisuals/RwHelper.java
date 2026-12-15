package de.whitevisuals;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;

/**
 * ReallyWorld-Helfer: liest nur, was der Server selbst in den Chat schreibt („Аирдроп » Координаты: [-2276; -564]“,
 * „АнтиРелог » Вы вошли в PVP режим …“). Reine Anzeige, schickt nichts. Formate aus echten Spiel-Logs.
 */
public final class RwHelper {
    /** Server-Zeile: wahlweise Uhrzeit davor, dann Absender in kyrillischer Schrift oder „ReallyWorld“. Spieler beginnen mit „▣“ oder „[“ */
    private static final Pattern LINE = Pattern.compile("^\\s*(?:\\d\\d:\\d\\d\\s+)?(Аирдроп|АнтиРелог|ReallyWorld) » (.+)$");
    private static final Pattern COORDS = Pattern.compile("Координаты: \\[(-?\\d{1,8}); (-?\\d{1,8})]");
    private static final Pattern APPEARED = Pattern.compile("Появился (.+?)!?$");
    private static final Pattern LEFT = Pattern.compile("(закончится через|осталось) (\\d{1,4}) сек");
    /** So lange gilt ein Airdrop ohne neue Meldung */
    private static final long DROP_MS = 15 * 60_000L;

    /** at = null, bis die Koordinaten-Zeile kommt; boss = wer den Boss getötet hat oder null */
    record Drop(String name, int[] at, long seen, String boss) {}

    private static Drop drop;
    /** PvP-Modus seit (0 = keiner), Ende einer vom Server genannten Frist und ob sie das Aufheben der Beute meint */
    private static long pvpSince, until;
    private static boolean pickup;
    private static Object world;
    private static Object dimension;
    /** Nur für den Spieltest */
    public static boolean testServer;

    private RwHelper() {}

    static boolean active() {
        if (!Visuals.on("rwhelper")) return false;
        if (testServer) return true;
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        if (server == null) return false;
        String address = server.address.toLowerCase(Locale.ROOT);
        return address.contains("reallyworld") || address.contains("realyworld");
    }

    public static void chat(String message) {
        if (!active()) return;
        for (String line : message.split("\\R")) parse(line, System.currentTimeMillis());
    }

    static void parse(String line, long now) {
        Matcher m = LINE.matcher(line);
        if (!m.find()) return;
        String text = m.group(2).strip();
        switch (m.group(1)) {
            case "Аирдроп" -> {
                Matcher appeared = APPEARED.matcher(text), at = COORDS.matcher(text);
                if (appeared.find()) drop = new Drop(appeared.group(1), null, now, null);
                else if (at.find()) drop = new Drop(drop == null ? "Аирдроп" : drop.name(), new int[] {Integer.parseInt(at.group(1)), Integer.parseInt(at.group(2))}, now, null);
                else if (text.startsWith("Босса убил игрок ") && drop != null) drop = new Drop(drop.name(), drop.at(), drop.seen(), text.substring(17).strip());
            }
            case "АнтиРелог" -> {
                if (text.startsWith("Вы вошли в PVP")) {
                    if (pvpSince == 0) pvpSince = now;
                } else if (text.startsWith("PVP режим закончился")) pvpSince = 0;
            }
            default -> {
                Matcher left = LEFT.matcher(text);
                if (left.find()) {
                    until = now + Integer.parseInt(left.group(2)) * 1000L;
                    pickup = left.group(1).equals("осталось");
                }
            }
        }
    }

    /** Pro Tick: Tod beendet den PvP-Modus; eine andere Welt derselben Dimension ist ein anderer Server, dort gilt der Airdrop nicht */
    static void tick(MinecraftClient client) {
        if (client.world == null) {
            drop = null;
            pvpSince = until = 0;
            world = dimension = null;
            return;
        }
        if (client.world != world) {
            if (world != null && client.world.getRegistryKey().equals(dimension)) {
                drop = null;
                pvpSince = until = 0;
            }
            world = client.world;
            dimension = client.world.getRegistryKey();
        }
        if (client.player != null && client.player.isDead()) pvpSince = 0;
    }

    static Drop drop(long now) {
        if (drop != null && now - drop.seen() > DROP_MS) drop = null;
        return drop;
    }

    /** Sekunden im PvP-Modus, -1 = keiner */
    static long pvpSeconds(long now) {
        return pvpSince == 0 ? -1 : (now - pvpSince) / 1000;
    }

    /** Sekunden bis zum Ende der genannten Frist, -1 = keine */
    static long left(long now) {
        return until <= now ? -1 : (until - now + 999) / 1000;
    }

    static boolean pickup() {
        return pickup;
    }

    /** Selbsttest mit echten Zeilen aus einem Spiel-Log (SelfCheck) */
    static void check() {
        long now = 1_000_000;
        for (String line : new String[] {"22:59  Аирдроп » Появился Обычный аирдроп!", "22:59  Аирдроп » Награда за открытие:", "22:59  Аирдроп » Координаты: [-2276; -564]"}) parse(line, now);
        if (drop == null || !drop.name().equals("Обычный аирдроп") || drop.at()[0] != -2276 || drop.at()[1] != -564) throw new IllegalStateException("RW Helper: Airdrop " + drop);
        parse("▣ [meow] Player » Аирдроп » Координаты: [1; 2]", now); // Spieler darf nichts fälschen
        if (drop.at()[0] != -2276) throw new IllegalStateException("RW Helper: Spieler-Chat");
        parse("23:03  Аирдроп » Босса убил игрок Kai_1135", now);
        if (!"Kai_1135".equals(drop.boss())) throw new IllegalStateException("RW Helper: Boss");
        parse("АнтиРелог » Вы вошли в PVP режим. За выход с сервера - смерть", now);
        if (pvpSeconds(now + 5000) != 5) throw new IllegalStateException("RW Helper: PvP");
        parse("АнтиРелог » PVP режим закончился. Можно спокойно выходить", now);
        parse("ReallyWorld » PVP закончится через 300 сек.", now);
        if (pvpSeconds(now) != -1 || left(now) != 300 || pickup()) throw new IllegalStateException("RW Helper: Frist");
        if (drop(now + DROP_MS + 1) != null) throw new IllegalStateException("RW Helper: Ablauf");
        until = 0;
    }
}
