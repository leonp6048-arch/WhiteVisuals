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
 * (Аирдроп, Мистический сундук, Вулкан, Шахта …) und zeigt Countdown, „läuft“ und die vom Server genannten Koordinaten.
 * Jedes Ereignis wird unter Anarchie + Name (+ Stufe) gespeichert: Ankündigungen anderer Anarchien überschreiben sich
 * nicht gegenseitig, eine neue Meldung zum selben Ereignis aktualisiert nur dessen Eintrag.
 * Eigene Timer: Events-Menü oder /fth add <Minuten> <Name>, /fth clear. Die eigene Anarchie kommt aus /an<Nummer>
 * oder einer Beitritts-Meldung oder der Seitenleiste; nach einem Weltwechsel ist sie unbekannt („?“), bis eine davon sie nennt. Reine Anzeige: nichts wird gesendet, gewechselt oder automatisch getan.
 */
public final class FtHelper {
    /** Name im HUD → Muster im Chat (Kleinbuchstaben); Шахта vor dem allgemeinen „Ивент“ */
    private static final Map<String, Pattern> EVENTS = new LinkedHashMap<>();
    static {
        event("Мистический сундук", "мистическ\\S*\\s+сундук|mystic\\S*\\s+chest");
        event("Сундук смерти", "сундук\\S*\\s+смерти");
        event("Загадочный маяк", "загадочн\\S*\\s+маяк");
        event("Алтарь нежити", "алтар\\S*\\s+нежити");
        event("Маяк-убийца", "маяк|beacon");
        event("Вулкан", "вулкан|volcano");
        event("Метеорит", "метеорит|meteor");
        event("Аирдроп", "а[иэ]р-?дроп|airdrop");
        event("Воздушный корабль", "воздушн\\S*\\s+корабл|airship");
        event("Шахта", "шахт|\\bmine\\b");
        event("Дед Мороз", "дед\\S*\\s+мороз|санта"); // vor „Босс“: seine Meldungen nennen auch Крампус und Снеговик
        event("Зимний данж", "зимн\\S*\\s+(данж|крепост)");
        event("Гейзер", "гейзер|geyser");
        event("Смертельный вагон", "смертельн\\S*\\s+вагон");
        event("Босс", "босс|boss");
        event("Адская резня", "адск\\S*\\s+резн");
        event("Проклятое кладбище", "проклят\\S*\\s+кладбищ");
        event("Голосование", "голосовани");
        event("Портал", "портал");
        event("Скоро событие", "ивент|событи|event");
    }
    /** Stufe des Ereignisses (Wortanfang → Anzeige) */
    private static final Map<String, String> TIERS = new LinkedHashMap<>();
    static {
        TIERS.put("обычн", "Обычный");
        TIERS.put("редк", "Редкий");
        TIERS.put("солидн", "Солидный");
        TIERS.put("элитн", "Элитный");
        TIERS.put("эпическ", "Эпический");
        TIERS.put("мифическ", "Мифический");
        TIERS.put("легендарн", "Легендарный");
        TIERS.put("богат", "Богатый"); // Вулкан: „Уровень лута: Богатый“
    }
    private static final Pattern IN = Pattern.compile("через\\s+(\\d+)\\s*(сек|с\\b|мин|м\\b|час|ч\\b)|in\\s+(\\d+)\\s*(sec|s\\b|min|m\\b|hour|h\\b)");
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):(\\d{2})(?![\\d:])");
    private static final Pattern STARTED = Pattern.compile("начал|появил|открыл|открыт(?!и)|стартовал|запущен|приземлил|started|spawned|opened|landed");
    private static final Pattern COORDS = Pattern.compile("(-?\\d{1,7})[\\s,;]+(-?\\d{1,3})[\\s,;]+(-?\\d{1,7})|x\\W*(-?\\d+)\\D+?y\\W*(-?\\d+)\\D+?z\\W*(-?\\d+)");
    private static final Pattern ANARCHY = Pattern.compile("анархи[а-я]*[\\s#№:-]*(\\d{1,4})|anarchy[\\s#:-]*(\\d{1,4})|\\ban[-#]?(\\d{1,4})\\b");
    /** Beitritt zu einer Anarchie (die eigene wechselt hier, per /an oder aus der Seitenleiste) */
    private static final Pattern JOINED = Pattern.compile("(подключ|перемещ|переход|вы\\s+на|телепорт)\\S*.*?анархи[а-я]*[\\s#№:-]*(\\d{1,4})");
    private static final Pattern SWITCH = Pattern.compile("^an(\\d{1,4})\\b");
    /** Titel eines Ereignis-Menüs (/event) */
    private static final Pattern EVENT_MENU = Pattern.compile("ивент|событи|event");
    /** Wie lange ein laufendes Ereignis noch angezeigt wird */
    private static final long SHOWN_RUNNING = 10 * 60_000L;

    /** Ein Ereignis auf einer Anarchie: Start (ms, 0 = läuft, Zeit unbekannt), Koordinaten oder null, eigener Timer */
    record Entry(String anarchy, String name, long start, long seen, int[] at, boolean own, long end, boolean ready) {
        Entry(String anarchy, String name, long start, long seen, int[] at, boolean own) {
            this(anarchy,name,start,seen,at,own,0,false);
        }

        String kind() {
            int split = name.indexOf(" • ");
            return split < 0 ? name : name.substring(0,split);
        }

        boolean unknown() { return kind().equals("Скоро событие"); }
        boolean expired(long now) {
            if (end > 0) return now >= end;
            if (start == Long.MAX_VALUE) return now - seen > SHOWN_RUNNING;
            if (unknown()) return start <= now;
            return now - Math.max(start,seen) > SHOWN_RUNNING;
        }
        String phase(long now) { return running(now) ? ready ? "ready" : "active" : unknown() ? "soon" : "prep"; }
        String timer(long now) {
            if (start == Long.MAX_VALUE) return "–";
            if (!running(now)) return countdown(this,now);
            if (end > 0) return duration((end - now + 999)/1000);
            return "+" + duration(Math.max(0,now - (start > 0 ? start : seen))/1000);
        }

        boolean mine() {
            return name.startsWith("Шахта");
        }

        boolean running(long now) {
            return start <= now;
        }
    }

    /** Schlüssel „own|chat : Anarchie : Name“ → Eintrag; Reihenfolge egal, sortiert wird beim Lesen */
    private static final Map<String, Entry> entries = new LinkedHashMap<>();
    static volatile String anarchy = "?";
    /** Steigt bei jeder Änderung: Anzeigen rechnen ihre Liste nur dann neu */
    static volatile int version;
    private static long pruned;
    /** Welt beim letzten Tick: ein Wechsel (Anarchie über den Proxy) macht die eigene Nummer unbekannt, bis die Seitenleiste sie nennt */
    private static Object world;
    /** Per /an<Nummer> angefragte Anarchie: gilt nach dem Weltwechsel, auch wenn die Seitenleiste keine Nummer zeigt */
    private static String requested;
    private static long requestedAt;
    /** Adresse, auf der Seitenleiste oder TAB-Liste FunTime genannt haben (auch bei einer IP-Adresse statt des Namens) */
    private static volatile String hinted;
    private static long lastTick;
    /** Zuletzt gelesener Text je Quelle (Bossleiste, Actionbar, TAB-Zeile) */
    private static final Map<String, String> lastTexts = new java.util.HashMap<>();
    /** Zuletzt genannte Anarchie einer Zeile ohne Ereignis („Анархия #212:“ über einer /event-Liste) und wann */
    private static String context;
    private static long contextAt;
    /** Nur für den Spieltest: FunTime vortäuschen */
    public static boolean testServer;

    private FtHelper() {}

    private static void event(String name, String regex) {
        EVENTS.put(name, Pattern.compile(regex));
    }

    private static String key(boolean own, String where, String name) {
        return (own ? "own" : "chat") + ':' + where + ':' + name;
    }

    /** Zeichen in der Welt: nur mit eingeschaltetem Modul und auf FunTime. Menü und Chat brauchen das Modul nicht */
    static boolean active() {
        return Visuals.on("events") && onFuntime();
    }

    static boolean onFuntime() {
        if (testServer) return true;
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        // jede Adresse mit „funtime“ (funtime.su, mc.funtime.su, play.funtime.me …); sonst erkennt die Seitenleiste/TAB den Server
        return server != null && (server.address.equals(hinted) || server.address.toLowerCase(Locale.ROOT).contains("funtime"));
    }

    private static final String SMALL = "ᴀʙᴄᴅᴇғꜰɢʜɪᴊᴋʟᴍɴᴏᴘᴩʀꜱᴛᴜᴠᴡʏᴢ", LATIN = "abcdeffghijklmnopprstuvwyz", CYRILLIC = "авсдеффгнизклмпорряётуввуз";

    /** Klein geschrieben, Zierschrift aufgelöst: Server schreiben ihren Namen gern in Kapitälchen („ꜰᴜɴᴛɪᴍᴇ“) */
    static String plain(String text, boolean cyrillic) {
        String lower = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower);
        for (int i = 0; i < out.length(); i++) {
            int at = SMALL.indexOf(out.charAt(i));
            if (at >= 0) out.setCharAt(i, (cyrillic ? CYRILLIC : LATIN).charAt(at));
        }
        return out.toString();
    }

    /**
     * Jede Sekunde (Client-Tick): die eigene Anarchie aus der Seitenleiste (Titel und Zeilen) lesen. So stimmt sie auch nach
     * einem Wechsel über das Server-Menü, nicht nur nach /an; Meldungen ohne Nummer landen dann unter der richtigen Anarchie
     * und überschreiben nicht die Einträge der vorigen.
     */
    static void tick(MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (Visuals.on("events")) FtFeed.tick(client, now); // für das HUD; das Menü lädt selbst
        if (client.world == null) {
            // auch beim Anarchie-Wechsel kurz so: Ereignisse laufen von selbst ab, /an<Nummer> gilt weiter
            if (world != null) {
                world = null;
                lastTexts.clear();
                anarchy = "?";
                context = null;
                version++;
            }
            return;
        }
        boolean switched = client.world != world;
        world = client.world;
        if (switched) {
            // Meldungen bis zur nächsten Nummer landen unter „?“ und ziehen dann um, statt die alte Anarchie zu überschreiben
            anarchy = requested != null && now - requestedAt < 15000 ? requested : "?";
            context = null;
            lastTexts.clear();
            entries.values().removeIf(e -> !e.own() && e.anarchy().equals("?"));
            version++;
            requested = null;
        } else if (now - lastTick < 1000) return; // eigene Uhr: die Weltzeit steht auf manchen Servern still
        lastTick = now;
        var hud = client.inGameHud;
        var tab = (de.whitevisuals.mixin.PlayerListHudAccessor) hud.getPlayerListHud();
        String header = text(tab.whitevisuals$header()), footer = text(tab.whitevisuals$footer());
        String board = sidebar(client) + header + '\n' + footer;
        if (client.getCurrentServerEntry() != null && plain(board, false).contains("funtime")) hinted = client.getCurrentServerEntry().address;
        if (!onFuntime()) return;
        fromBoard(board); // Seitenleiste zuerst, sonst die TAB-Liste
        // Countdowns in Bossleisten, der Zeile über der Hotbar und der TAB-Liste: nur geänderte Texte auswerten,
        // sonst würde ein gleichbleibendes „через 5 минут“ den Start jede Sekunde nach hinten schieben
        java.util.Set<String> live = new java.util.HashSet<>();
        for (var bar : ((de.whitevisuals.mixin.BossBarHudAccessor) hud.getBossBarHud()).whitevisuals$bars().entrySet()) {
            seen("boss:" + bar.getKey(), bar.getValue().getName().getString(), now, live);
        }
        var overlay = (de.whitevisuals.mixin.InGameHudAccessor) hud;
        if (overlay.whitevisuals$overlayRemaining() > 0) seen("actionbar", text(overlay.whitevisuals$overlay()), now, live);
        int line = 0;
        for (String part : (header + '\n' + footer).split("\n")) seen("tab:" + line++, part, now, live);
        // /event (und andere Ereignis-Menüs): Name und Beschreibung jedes Gegenstands als eine Zeile
        if (client.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?> menu
            && EVENT_MENU.matcher(menu.getTitle().getString().toLowerCase(Locale.ROOT)).find()) {
            int slot = 0;
            for (var stack : menu.getScreenHandler().getStacks()) {
                if (stack.isEmpty()) { slot++; continue; }
                // Name des Gegenstands vor jede Zeile seiner Beschreibung: „Аирдроп“ oben, „Анархия 101: 05:00“ darunter
                String name = stack.getName().getString();
                StringBuilder item = new StringBuilder(name);
                var lore = stack.get(net.minecraft.component.DataComponentTypes.LORE);
                if (lore != null) for (var row : lore.lines()) item.append('\n').append(name).append(' ').append(row.getString());
                seen("menu:" + slot++, item.toString(), now, live);
            }
        }
        lastTexts.keySet().retainAll(live);
    }

    /** Text einer Quelle auswerten, wenn er sich seit der letzten Sekunde geändert hat */
    private static void seen(String source, String text, long now, java.util.Set<String> live) {
        live.add(source);
        if (text.isBlank() || text.equals(lastTexts.put(source, text))) return;
        block(text, now);
    }

    private static String text(net.minecraft.text.Text text) {
        return text == null ? "" : text.getString();
    }

    /** Titel und Zeilen der Seitenleiste */
    private static String sidebar(MinecraftClient client) {
        var board = client.world.getScoreboard();
        var sidebar = board.getObjectiveForSlot(net.minecraft.scoreboard.ScoreboardDisplaySlot.SIDEBAR);
        if (sidebar == null) return "";
        StringBuilder text = new StringBuilder(sidebar.getDisplayName().getString()).append('\n');
        for (var entry : board.getScoreboardEntries(sidebar)) {
            if (entry.hidden()) continue;
            text.append(net.minecraft.scoreboard.Team.decorateName(board.getScoreHolderTeam(entry.owner()), entry.name()).getString()).append('\n');
        }
        return text.toString();
    }

    /** Anarchie-Nummer aus dem Text der Seitenleiste übernehmen (getrennt testbar) */
    static void fromBoard(String text) {
        for (boolean cyrillic : new boolean[] {true, false}) {
            Matcher m = ANARCHY.matcher(plain(text, cyrillic));
            if (!m.find()) continue;
            here(number(m));
            return;
        }
    }

    /** Eigene Anarchie setzen; was seit dem Wechsel ohne Nummer kam (unter „?“), zieht mit dorthin */
    private static void here(String found) {
        if (anarchy.equals("?")) {
            // Was seit dem Wechsel ohne Nummer kam, gehört zu dieser Anarchie
            synchronized (entries) {
                List<Entry> moved = new ArrayList<>();
                entries.values().removeIf(e -> e.anarchy().equals("?") && moved.add(e));
                for (Entry e : moved) entries.put(key(e.own(), found, e.name()), new Entry(found, e.name(), e.start(), e.seen(), e.at(), e.own(), e.end(), e.ready()));
                if (!moved.isEmpty()) version++;
            }
        }
        if (!found.equals(anarchy)) version++;
        anarchy = found;
    }

    /** Erste gefundene Gruppe des ANARCHY-Musters */
    private static String number(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return "?";
    }

    /** Jede Chatzeile (ChatMixin) */
    public static void chat(String line) {
        if (!onFuntime()) return;
        block(line, System.currentTimeMillis());
    }

    /**
     * Mehrzeiliger Text (eine Chat-Nachricht von /event, Bossleiste, Menü-Beschreibung): jede Zeile und jeder mit „|“ getrennte
     * Teil für sich. Vorher lief die ganze Nachricht als eine Zeile durch und lieferte nur ihr erstes Ereignis, alle anderen
     * Anarchien der Liste fehlten. Überschriften „Анархия #N“ gelten für die Zeilen darunter (context).
     */
    static void block(String text, long now) {
        String lower = text.toLowerCase(Locale.ROOT);
        // Spieler-Chat („Ⓖ Name ⇨ тепну на вулкан…“), Werbung und Ansagen von Spielern sind keine Server-Ereignisse
        if (lower.contains("⇨") || lower.contains("реклама") || lower.contains("объявлени")) return;
        // FunTime-Ansage als Kasten: „||| [Метеоритный дождь] |||“, darunter „Появится уже через 3 минуты!“.
        // Name und Zeit stehen in verschiedenen Zeilen: Zeilen ohne eigenes Ereignis hängen am letzten Ereignis der Nachricht.
        String pending = null;
        for (String raw : lower.split("\\R|\\s\\|\\s")) {
            String part = raw.replaceAll("[║╔╗╚╝╠╣═╦╩|\\[\\]]", " ").strip();
            if (part.isEmpty()) continue;
            if (named(part) && !(pending != null && part.startsWith("портал активируется"))) {
                pending = part;
                parse(part, now);
            } else if (pending != null) {
                pending += " " + part;
                parse(pending, now);
            } else {
                parse(part, now);
            }
        }
    }

    private static boolean named(String line) {
        for (Pattern event : EVENTS.values()) if (event.matcher(line).find()) return true;
        return false;
    }

    /** Eigene Befehle: true = abgefangen, nicht an den Server */
    public static boolean command(String command) {
        if (!onFuntime()) return false;
        String lower = command.toLowerCase(Locale.ROOT).trim();
        Matcher go = SWITCH.matcher(lower);
        if (go.find()) { requested = go.group(1); requestedAt = System.currentTimeMillis(); } // Wechsel auf eine Anarchie: der Befehl geht normal an den Server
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
        put(new Entry(where, name, now + minutes * 60_000L, now, null, true));
    }

    static void remove(Entry entry) {
        synchronized (entries) {
            if (entries.remove(key(entry.own(), entry.anarchy(), entry.name())) != null) version++;
        }
    }

    static void clearOwn() {
        synchronized (entries) {
            if (entries.values().removeIf(Entry::own)) version++;
        }
    }

    private static void put(Entry entry) {
        synchronized (entries) {
            entries.put(key(entry.own(), entry.anarchy(), entry.name()), entry);
            version++;
        }
    }

    /** Alle Einträge (eigene Anarchie oder alle), bald zuerst; Abgelaufene fliegen höchstens einmal je Sekunde raus */
    static List<Entry> all(boolean every, long now) {
        synchronized (entries) {
            if (now - pruned > 1000) {
                pruned = now;
                if (entries.values().removeIf(e -> e.expired(now))) version++;
            }
            List<Entry> list = new ArrayList<>();
            for (Entry e : entries.values()) if (!e.expired(now) && (every || e.anarchy().equals(anarchy))) list.add(e);
            FtFeed.merge(list,now,every);
            list.sort((a, b) -> Long.compare(a.start(), b.start()));
            return list;
        }
    }

    /** Für das HUD: alle Anarchien, höchstens 6; Countdowns vor laufenden, damit Bevorstehende anderer Anarchien nicht verdrängt werden */
    static List<Entry> shown(long now) {
        List<Entry> list = all(true, now);
        list.sort((a, b) -> Boolean.compare(a.running(now), b.running(now))); // stabil: innerhalb bleibt „bald zuerst“
        return list.size() > 6 ? list.subList(0, 6) : list;
    }

    /** Eine Zeile (klein geschrieben) auswerten; getrennt testbar */
    static void parse(String line, long now) {
        Matcher joined = JOINED.matcher(line);
        boolean join = joined.find();
        if (join) here(joined.group(2));
        String name = null;
        for (var event : EVENTS.entrySet()) {
            if (event.getValue().matcher(line).find()) {
                name = event.getKey();
                break;
            }
        }
        Matcher where = ANARCHY.matcher(line);
        boolean named = where.find();
        if (name == null) {
            // Überschrift einer Liste: die folgenden Zeilen ohne eigene Nummer gehören zu dieser Anarchie
            if (named && !join) {
                context = number(where);
                contextAt = now;
            }
            return;
        }
        for (var tier : TIERS.entrySet()) {
            if (line.contains(tier.getKey())) {
                name += " • " + tier.getValue();
                break;
            }
        }
        // Anarchie der Meldung; ohne Angabe die eigene. Die eigene ändert sich dadurch nicht.
        String place = named ? number(where) : context != null && now - contextAt < 3000 ? context : anarchy;
        if (line.matches(".*(завершился|окончено|закончился|завершено|ended|finished).*")) {
            String base = name.split(" • ")[0];
            if (entries.values().removeIf(e -> !e.own() && e.anarchy().equals(place) && e.kind().equals(base))) version++;
            return;
        }
        long start = -1;
        Matcher in = IN.matcher(line);
        Matcher clock = CLOCK.matcher(line);
        boolean ready = line.contains("лут готов") || line.contains("сундук открыт");
        boolean started = STARTED.matcher(line).find() || ready || line.contains("активирован");
        boolean remaining = line.matches(".*(до конца|до завершения|исчезнет|продлится|закончится|до исчезновения|осталось до конца).*");
        if (in.find()) {
            String digits = in.group(1) != null ? in.group(1) : in.group(3);
            if (digits.length() > 5) return;
            int amount = Integer.parseInt(digits);
            String unit = in.group(2) != null ? in.group(2) : in.group(4);
            long ms = unit.startsWith("с") || unit.startsWith("s") ? 1000L : unit.startsWith("ч") || unit.startsWith("h") ? 3_600_000L : 60_000L;
            start = now + amount * ms;
        } else if (clock.find()) {
            start = now + (Integer.parseInt(clock.group(1)) * 60L + Integer.parseInt(clock.group(2))) * 1000L;
        } else if (started) {
            start = 0;
        }
        int[] at = null;
        Matcher c = COORDS.matcher(line);
        if (c.find()) {
            int g = c.group(1) != null ? 1 : 4;
            at = new int[] {Integer.parseInt(c.group(g)), Integer.parseInt(c.group(g + 1)), Integer.parseInt(c.group(g + 2))};
        }
        if (start < 0 && at == null && name.equals("Скоро событие") && line.contains("скоро")) start = Long.MAX_VALUE;
        if (start < 0 && at == null) return; // nur ein Wort, keine Zeit und kein Ort
        String base = name.split(" • ")[0];
        Entry old = null;
        for (Entry e : entries.values()) {
            if (e.own() || !e.anarchy().equals(place) || e.expired(now)) continue;
            if (e.kind().equals(base)) old = e;
        }
        if (!base.equals("Скоро событие") && !base.equals("Шахта")) {
            Entry pending = entries.get(key(false,place,"Скоро событие"));
            if (pending != null && (start <= 0 || pending.start() == Long.MAX_VALUE || Math.abs(pending.start()-start) <= 60000)) remove(pending);
        }
        if (old != null && start > now && !remaining && old.running(now)) old = null;
        if (old != null && name.equals(base)) name = old.name();
        if (old != null && !name.equals(old.name())) remove(old);
        long end = remaining && start > now ? start : old == null ? 0 : old.end();
        if (remaining || started) start = 0;
        long keepStart = start >= 0 ? start : old != null ? old.start() : 0;
        if (keepStart == 0 && old != null && old.running(now)) keepStart = old.start();
        put(new Entry(place, name, keepStart, keepStart == 0 && old != null && old.running(now) ? old.seen() : now,
            at != null ? at : old != null ? old.at() : null, false,end,ready || old != null && old.ready()));
    }

    /** „04:31“ bis zum Start, sonst null (läuft) */
    static String countdown(Entry e, long now) {
        if (e.start() == Long.MAX_VALUE) return "–";
        long left = (e.start() - now + 999) / 1000;
        if (e.start() == 0 || left <= 0) return null;
        return duration(left);
    }

    private static String duration(long left) {
        return left >= 3600 ? String.format("%d:%02d:%02d", left / 3600, left / 60 % 60, left % 60) : String.format("%02d:%02d", left / 60, left % 60);
    }

    /** Selbsttest der Chat-Auswertung (SelfCheck) */
    static void check() {
        entries.clear();
        anarchy = "?";
        long now = 1_000_000;
        block("Анархия #1001: Скоро событие через 2 минуты",now);
        block("Анархия #1001: Вулкан через 1 минуту",now+60000);
        if (all(true,now+60000).size()!=1 || !FtFilters.seriesOf("1001").equals("10xx"))
            throw new IllegalStateException("FT phase merge");
        block("Анархия #1001: Вулкан появился! 15 70 -900 До конца 02:00",now+120000);
        var activeEvent = find(all(true,now+120000),"Вулкан","1001");
        if (!activeEvent.running(now+120000) || !activeEvent.timer(now+120000).equals("02:00")
            || activeEvent.at()[2] != -900 || !activeEvent.expired(now+240000))
            throw new IllegalStateException("FT active phase "+activeEvent);
        var feed = FtFeed.decode(com.google.gson.JsonParser.parseString("""
            [{"server":"201","name":"","type":"VOLCANO","phase":"ACTIVE","loot":"RICH","seconds":32,"xyz":[1,70,-34]},
             {"server":"305","name":"","type":"UNKNOWN","phase":"SOON","loot":"","seconds":300,"xyz":null},
             {"server":"101","name":"Алтарь нежити","type":"ALTAR_UNDEAD","phase":"LOOTING","loot":"ELITE","seconds":510,"xyz":[-360,72,519]},
             {"server":"101","name":"Загадочный маяк","type":"MYSTIC_BEACON","phase":"CLOSED","loot":"","seconds":0,"xyz":[2301,121,568]},
             {"server":"320","name":"Алтарь нежити","type":"ALTAR_UNDEAD","phase":"WAITING","loot":"ELITE","seconds":18,"xyz":[1039,64,-2404]}]
            """).getAsJsonArray(),now);
        if (!feed.get(0).timer(now).equals("00:32") || !feed.get(1).unknown() || !feed.get(1).timer(now).equals("05:00")
            || !feed.get(2).ready() || !feed.get(2).running(now) || !feed.get(2).timer(now).equals("08:30")
            || !feed.get(2).name().equals("Алтарь нежити • Элитный") || feed.get(2).at()[0] != -360
            || feed.size() != 4 || feed.get(3).running(now) || !feed.get(3).timer(now).equals("00:18"))
            throw new IllegalStateException("FT snapshot");
        var alias = FtFeed.decode(com.google.gson.JsonParser.parseString("""
            [{"server":"101","name":"Аир-дроп","type":"AIR_DROP","phase":"LOOTING","loot":"","seconds":60,"xyz":[1,70,-34]},
             {"server":"102","name":"Адская резня","type":"HELLISH_MASSACRE","phase":"RUNNING","loot":"","seconds":60,"xyz":[0,65,0]}]
            """).getAsJsonArray(),now);
        if (!alias.get(0).kind().equals("Аирдроп") || !alias.get(1).kind().equals("Зимний данж") || !FtFilters.kinds.contains(feed.get(2).kind())) throw new IllegalStateException("FT Namen");
        anarchy = "101";
        block("╔═════« Загадочный маяк »═════╗\n ║ Призван игроком Name \n ║ на координатах [-1517 121 -2488]\n ╚═════╝", now);
        var called = find(all(false, now), "Загадочный маяк", "101");
        if (!called.running(now) || called.at() == null || called.at()[0] != -1517 || called.at()[2] != -2488) throw new IllegalStateException("FT gerufenes Event " + called);
        entries.clear();
        pruned = 0;
        parse("вы подключились к анархии 212", now);
        parse("[анархия-212] мистический сундук появится через 5 минут", now);
        parse("вулкан начнётся через 2:30 на координатах 120 64 -340", now);
        parse("маяк-убийца появился! x: 15 y: 70 z: -900", now);
        parse("[анархия-201] элитный аирдроп через 7 минут", now);
        parse("[анархия-202] элитный аирдроп через 4 минуты", now);
        parse("[анархия-201] элитный аирдроп через 6 минут", now); // gleiche Anarchie: nur aktualisieren
        parse("[анархия-305] шахта откроется через 10 минут", now);
        fromBoard("FunTime\n Анархия: #305\n Онлайн: 120");
        parse("вулкан начнётся через 3 минуты", now); // ohne Nummer: jetzt unter 305, der Vulkan von 212 bleibt
        if (!anarchy.equals("305") || find(all(true, now), "Вулкан", "212").at() == null) throw new IllegalStateException("FT Helper: Seitenleiste");
        anarchy = "?"; // Wechsel: Nummer noch unbekannt
        parse("[анархия-305] элитный аирдроп через 8 минут", now);
        parse("метеорит упадёт через 9 минут", now); // ohne Nummer: erst „?“, dann nach 118
        fromBoard("Сервер: an118");
        if (!anarchy.equals("118") || find(all(true, now), "Метеорит", "118").start() != now + 540_000) throw new IllegalStateException("FT Helper: Wechsel");
        if (shown(now).get(0).running(now)) throw new IllegalStateException("FT Helper: HUD-Reihenfolge");
        entries.remove(key(false, "118", "Метеорит"));
        entries.remove(key(false, "305", "Аирдроп • Элитный"));
        anarchy = "212";
        parse("игрок написал привет", now);
        var list = all(true, now);
        if (list.size() != 7 || !anarchy.equals("212")) throw new IllegalStateException("FT Helper: " + list);
        if (all(false, now).size() != 3) throw new IllegalStateException("FT Helper: eigene Anarchie");
        if (!plain("ꜰᴜɴᴛɪᴍᴇ", false).equals("funtime") || !plain("ᴀнᴀᴩхия 𝟹0", true).equals("анархия 30")) throw new IllegalStateException("FT Helper: Zierschrift");
        // /event-Liste: Überschrift mit Nummer, darunter Ereignisse ohne
        parse("анархия #415:", now);
        parse("вулкан через 12 минут", now);
        if (find(all(true, now), "Вулкан", "415").start() != now + 720_000) throw new IllegalStateException("FT Helper: /event");
        entries.remove(key(false, "415", "Вулкан"));
        // eine Nachricht mit mehreren Anarchien (Zeilen und „|“): jede landet unter ihrer Nummer
        block("Ивенты:\nАнархия #501: Аирдроп через 3 минуты\nАнархия #502: Вулкан через 9 минут | Анархия #503: Метеорит через 1 минуту", now);
        if (find(all(true, now), "Аирдроп", "501").start() != now + 180_000 || find(all(true, now), "Вулкан", "502").start() != now + 540_000
            || find(all(true, now), "Метеорит", "503").start() != now + 60_000) throw new IllegalStateException("FT Helper: mehrere Anarchien in einer Nachricht");
        entries.keySet().removeIf(k -> k.contains(":50"));
        // echte FunTime-Ansage (aus einem Spiel-Log): Name im Kasten, Zeit eine Zeile tiefer, Lootstufe dazwischen
        anarchy = "601";
        context = null; // Überschrift aus dem /event-Test oben gilt hier nicht
        block(" ╔═══╦═╦══╗\n ║\n ║     |||   [Вулкан]   |||\n ║   Уровень лута: Богатый\n ║   Появится уже через 3 минуты!\n ║\n ╚═══╩═╩══╝", now);
        block("\n ╔══╦══╗\n ║\n ║      |||   [Адская резня]   |||\n ║   Портал активируется через 3 минуты!\n ║   Телепортация: /warp portal\n ╚══╩══╝\n", now);
        block("\n[$] Реклама ⇨ тепну на вулкан за 100к через 5 минут\n", now); // Werbung: kein Eintrag
        if (find(all(true, now), "Вулкан • Богатый", "601").start() != now + 180_000 || find(all(true, now), "Адская резня", "601").start() != now + 180_000
            || all(true, now).stream().filter(e -> e.anarchy().equals("601")).count() != 2) throw new IllegalStateException("FT Helper: FunTime-Kasten");
        entries.keySet().removeIf(k -> k.contains(":601:"));
        // neue Ereignisse aus FunTime 23.0.0
        for (String[] e : new String[][] {{"Дед Мороз прилетит", "Дед Мороз"}, {"Зимняя крепость откроется", "Зимний данж"}, {"Гейзер", "Гейзер"}, {"Смертельный вагон", "Смертельный вагон"}}) {
            parse("[анархия-601] " + e[0].toLowerCase(java.util.Locale.ROOT) + " через 3 минуты", now);
            if (find(all(true, now), e[1], "601").start() != now + 180_000 || !FtFilters.kinds.contains(e[1])) throw new IllegalStateException("FT Helper: " + e[1]);
        }
        entries.keySet().removeIf(k -> k.contains(":601:"));
        anarchy = "212";
        context = null;
        Entry chest = find(list, "Мист", "212");
        Entry volcano = find(list, "Вулкан", "212");
        Entry beacon = find(list, "Маяк", "212");
        Entry drop201 = find(list, "Аирдроп • Элитный", "201");
        if (chest.start() != now + 300_000 || volcano.start() != now + 150_000 || volcano.at()[2] != -340
            || beacon.start() != 0 || beacon.at()[0] != 15 || !"02:30".equals(countdown(volcano, now))
            || drop201.start() != now + 360_000 || find(list, "Аирдроп • Элитный", "202").start() != now + 240_000
            || !find(list, "Шахта", "305").mine()) throw new IllegalStateException("FT Helper Zeiten");
        entries.clear();
        // Chat meldet den Start ohne Ort, der Dienst kennt den Ort noch von der Ankündigung: Ort bleibt
        FtFeed.testSnapshot(List.of(new Entry("212", "Вулкан • Богатый", now + 60_000, now, new int[] {5, 70, 9}, false)), now);
        put(new Entry("212", "Вулкан", 0, now + 1000, null, false));
        var merged = all(true, now + 1000);
        if (merged.size() != 1 || merged.get(0).at() == null || !merged.get(0).running(now + 1000)) throw new IllegalStateException("FT Ort " + merged);
        FtFeed.testSnapshot(List.of(), 0);
        entries.clear();
        anarchy = "?";
    }

    /** Für den Spieltest: gibt es ein Ereignis name auf Anarchie where? */
    public static boolean testHas(String name, String where) {
        return all(true, System.currentTimeMillis()).stream().anyMatch(e -> e.name().startsWith(name) && e.anarchy().equals(where));
    }

    private static Entry find(List<Entry> list, String name, String where) {
        return list.stream().filter(e -> e.name().startsWith(name) && e.anarchy().equals(where)).findFirst().orElseThrow();
    }
}
