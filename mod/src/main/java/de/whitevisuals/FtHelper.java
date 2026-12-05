package de.whitevisuals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;

/**
 * FT Helper (Modul „fthelper“), nur auf FunTime (funtime.su): liest Ankündigungen der Anarchie-Ereignisse aus dem Chat
 * (Mystische Truhe, Vulkan, Leuchtturm …) und zeigt Countdown, „läuft“ und die vom Server genannten Koordinaten.
 * Eigene Timer: /fth add <Minuten> <Name>, /fth clear. Die aktuelle Anarchie kommt aus /an<Nummer> oder dem Chat.
 * Reine Anzeige: nichts wird gesendet, gewechselt oder automatisch getan.
 */
public final class FtHelper {
    /** Name im HUD → Muster im Chat (Kleinbuchstaben) */
    private static final Map<String, Pattern> EVENTS = new LinkedHashMap<>();
    static {
        event("Мистический сундук", "мистическ\\S*\\s+сундук|mystic\\S*\\s+chest");
        event("Сундук смерти", "сундук\\S*\\s+смерти");
        event("Маяк-убийца", "маяк|beacon");
        event("Вулкан", "вулкан|volcano");
        event("Метеорит", "метеорит|meteor");
        event("Аирдроп", "а[иэ]рдроп|airdrop");
        event("Воздушный корабль", "воздушн\\S*\\s+корабл|airship");
        event("Босс", "босс|boss");
        event("Ивент", "ивент|event");
    }
    private static final Pattern IN = Pattern.compile("через\\s+(\\d+)\\s*(сек|с\\b|мин|м\\b|час|ч\\b)|in\\s+(\\d+)\\s*(sec|s\\b|min|m\\b|hour|h\\b)");
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):(\\d{2})(?![\\d:])");
    private static final Pattern STARTED = Pattern.compile("начал|появил|открыл|открыт|стартовал|запущен|приземлил|started|spawned|opened|landed");
    private static final Pattern COORDS = Pattern.compile("(-?\\d{1,7})[\\s,;]+(-?\\d{1,3})[\\s,;]+(-?\\d{1,7})|x\\W*(-?\\d+)\\D+?y\\W*(-?\\d+)\\D+?z\\W*(-?\\d+)");
    private static final Pattern ANARCHY = Pattern.compile("анархи[а-я]*\\s*[#№-]?\\s*(\\d{1,4})|anarchy\\s*[#-]?\\s*(\\d{1,4})");
    private static final Pattern SWITCH = Pattern.compile("^an(\\d{1,4})\\b");
    /** Wie lange ein laufendes Ereignis noch angezeigt wird */
    private static final long SHOWN_RUNNING = 10 * 60_000L;

    /** Ein Ereignis auf einer Anarchie: Start (ms, 0 = läuft, Zeit unbekannt), Koordinaten oder null, eigener Timer */
    record Entry(String anarchy, String name, long start, long seen, int[] at, boolean own) {}

    private static final List<Entry> entries = new ArrayList<>();
    static String anarchy = "?";
    /** Nur für den Spieltest: FunTime vortäuschen */
    public static boolean testServer;

    private FtHelper() {}

    private static void event(String name, String regex) {
        EVENTS.put(name, Pattern.compile(regex));
    }

    /** An, wenn das Modul an ist und die Verbindung zu funtime.su (oder einer Unteradresse) besteht */
    static boolean active() {
        if (!Visuals.on("fthelper")) return false;
        if (testServer) return true;
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        if (server == null) return false;
        String host = server.address.toLowerCase(Locale.ROOT).replaceAll(":\\d+$", "");
        return host.equals("funtime.su") || host.endsWith(".funtime.su");
    }

    /** Jede Chatzeile (ChatMixin) */
    public static void chat(String line) {
        if (!active()) return;
        parse(line.toLowerCase(Locale.ROOT), System.currentTimeMillis());
    }

    /** Eigene Befehle: true = abgefangen, nicht an den Server */
    public static boolean command(String command) {
        if (!active()) return false;
        String lower = command.toLowerCase(Locale.ROOT).trim();
        Matcher go = SWITCH.matcher(lower);
        if (go.find()) anarchy = go.group(1); // Wechsel auf eine Anarchie: der Befehl geht normal an den Server
        if (!lower.startsWith("fth")) return false;
        String[] parts = command.trim().split("\\s+", 4);
        if (parts.length >= 2 && parts[1].equalsIgnoreCase("clear")) clearOwn();
        else if (parts.length >= 3 && parts[1].equalsIgnoreCase("add") && parts[2].matches("\\d{1,4}")) {
            add(anarchy, parts.length == 4 ? parts[3] : "Timer", Integer.parseInt(parts[2]));
        }
        return true;
    }

    /** Eigener Timer (Events-Menü, /fth add): ersetzt einen gleichnamigen auf derselben Anarchie */
    static void add(String where, String name, int minutes) {
        long now = System.currentTimeMillis();
        synchronized (entries) {
            entries.removeIf(e -> e.own() && e.name().equals(name) && e.anarchy().equals(where));
            entries.add(new Entry(where, name, now + minutes * 60_000L, now, null, true));
        }
    }

    static void remove(Entry entry) {
        synchronized (entries) {
            entries.remove(entry);
        }
    }

    static void clearOwn() {
        synchronized (entries) {
            entries.removeIf(Entry::own);
        }
    }

    /** Alle Einträge für das Events-Menü (ohne Grenze von 6) */
    static List<Entry> all(boolean every, long now) {
        synchronized (entries) {
            entries.removeIf(e -> now - Math.max(e.start(), e.seen()) > SHOWN_RUNNING);
            List<Entry> list = new ArrayList<>();
            for (Entry e : entries) if (every || e.anarchy().equals(anarchy)) list.add(e);
            list.sort((a, b) -> Long.compare(a.start(), b.start()));
            return list;
        }
    }

    /** Eine Zeile (klein geschrieben) auswerten; getrennt testbar */
    static void parse(String line, long now) {
        Matcher where = ANARCHY.matcher(line);
        if (where.find()) anarchy = where.group(1) != null ? where.group(1) : where.group(2);
        String name = null;
        for (var event : EVENTS.entrySet()) {
            if (event.getValue().matcher(line).find()) {
                name = event.getKey();
                break;
            }
        }
        if (name == null) return;
        long start = -1;
        Matcher in = IN.matcher(line);
        Matcher clock = CLOCK.matcher(line);
        if (in.find()) {
            int amount = Integer.parseInt(in.group(1) != null ? in.group(1) : in.group(3));
            String unit = in.group(2) != null ? in.group(2) : in.group(4);
            long ms = unit.startsWith("с") || unit.startsWith("s") ? 1000L : unit.startsWith("ч") || unit.startsWith("h") ? 3_600_000L : 60_000L;
            start = now + amount * ms;
        } else if (clock.find()) {
            start = now + (Integer.parseInt(clock.group(1)) * 60L + Integer.parseInt(clock.group(2))) * 1000L;
        } else if (STARTED.matcher(line).find()) {
            start = 0;
        }
        int[] at = null;
        Matcher c = COORDS.matcher(line);
        if (c.find()) {
            int g = c.group(1) != null ? 1 : 4;
            at = new int[] {Integer.parseInt(c.group(g)), Integer.parseInt(c.group(g + 1)), Integer.parseInt(c.group(g + 2))};
        }
        if (start < 0 && at == null) return; // nur ein Wort, keine Zeit und kein Ort
        synchronized (entries) {
            Entry old = null;
            for (Entry e : entries) if (!e.own() && e.name().equals(name) && e.anarchy().equals(anarchy)) old = e;
            if (old != null) entries.remove(old);
            // Koordinaten kommen oft in einer eigenen Zeile nach der Ankündigung: Zeit bzw. Ort vom alten Eintrag behalten
            long keepStart = start >= 0 ? start : old != null ? old.start() : 0;
            entries.add(new Entry(anarchy, name, keepStart, now, at != null ? at : old != null ? old.at() : null, false));
        }
    }

    /** Für das HUD: höchstens 6 */
    static List<Entry> shown(boolean every, long now) {
        List<Entry> list = all(every, now);
        return list.size() > 6 ? list.subList(0, 6) : list;
    }

    /** „04:31“ bis zum Start, sonst null (läuft) */
    static String countdown(Entry e, long now) {
        long left = (e.start() - now) / 1000;
        if (e.start() == 0 || left <= 0) return null;
        return left >= 3600 ? String.format("%d:%02d:%02d", left / 3600, left / 60 % 60, left % 60) : String.format("%02d:%02d", left / 60, left % 60);
    }

    /** Selbsttest der Chat-Auswertung (SelfCheck) */
    static void check() {
        entries.clear();
        anarchy = "?";
        long now = 1_000_000;
        parse("[анархия-212] мистический сундук появится через 5 минут", now);
        parse("вулкан начнётся через 2:30 на координатах 120 64 -340", now);
        parse("маяк-убийца появился! x: 15 y: 70 z: -900", now);
        parse("игрок написал привет", now);
        var list = shown(true, now);
        if (list.size() != 3 || !anarchy.equals("212")) throw new IllegalStateException("FT Helper: " + list);
        Entry chest = list.stream().filter(e -> e.name().startsWith("Мист")).findFirst().orElseThrow();
        Entry volcano = list.stream().filter(e -> e.name().equals("Вулкан")).findFirst().orElseThrow();
        Entry beacon = list.stream().filter(e -> e.name().startsWith("Маяк")).findFirst().orElseThrow();
        if (chest.start() != now + 300_000 || volcano.start() != now + 150_000 || volcano.at()[2] != -340
            || beacon.start() != 0 || beacon.at()[0] != 15 || !"02:30".equals(countdown(volcano, now))) throw new IllegalStateException("FT Helper Zeiten");
        entries.clear();
        anarchy = "?";
    }
}
