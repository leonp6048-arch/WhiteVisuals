package de.whitevisuals;

import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import net.minecraft.client.MinecraftClient;
import static de.whitevisuals.FtHelper.Entry;

final class FtFeed {
    /** So lange gilt ein Stand als aktuell; bei einer Störung bleibt er bis KEPT sichtbar (dann ohne „Live“) */
    private static final long LIVE = 90_000, KEPT = 300_000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static volatile long next, taken;
    private static volatile boolean busy;
    private static volatile List<Entry> snapshot = List.of();
    private static final Map<String,String> TYPES = Map.ofEntries(
        Map.entry("VOLCANO","Вулкан"), Map.entry("DEATH_CHEST","Сундук смерти"),
        Map.entry("MYSTIC_CHEST","Мистический сундук"), Map.entry("METEOR_RAIN","Метеоритный дождь"),
        Map.entry("KILLER_BEACON","Маяк-убийца"), Map.entry("AIRDROP","Аирдроп"),
        Map.entry("MYSTIC_BEACON","Загадочный маяк"), Map.entry("ALTAR_UNDEAD","Алтарь нежити"));
    /** Schreibweisen des Dienstes → Namen aus FtHelper; sonst zählen sie im Filter als „Weitere“ und passen nicht zum Chat */
    private static final Map<String,String> NAMES = Map.of("Аир-дроп","Аирдроп","Маяк убийца","Маяк-убийца",
        "Дед мороз","Дед Мороз","Санта","Дед Мороз","Зимний Данж","Зимний данж","Зимняя крепость","Зимний данж");
    /**
     * FunTime 23.0.0: das Portal am Spawn führt statt zur Адская резня in den Зимний данж, der Dienst meldet es noch unter dem alten Namen.
     * shortcut: gilt fest bis 1. März 2027, anpassen, sobald FunTime das Portal zurückbaut
     */
    private static final long WINTER = 1_803_859_200_000L;
    private static final Map<String,String> LOOT = Map.of("COMMON","Обычный","SOLID","Солидный","RICH","Богатый",
        "ELITE","Элитный","LEGENDARY","Легендарный","SPECIAL","Особый","NONE","");

    private static long lastManual;
    static void refresh(MinecraftClient client,long now) {
        if (now-lastManual < 10000 || busy) return;
        lastManual=now;
        next=0;
        tick(client,now);
    }

    static boolean live(long now) { return now - taken < LIVE; }

    /** Holt alle 30 s einen neuen Stand, solange jemand ihn braucht (Menü offen oder HUD an); nach einem Fehler schon nach 10 s */
    static void tick(MinecraftClient client, long now) {
        if (FtHelper.testServer || busy || now < next) return;
        String base = Online.normalize(Online.address("events.txt"));
        if (base.isBlank()) { next = now + 60000; return; }
        busy = true;
        next = now + 30000;
        Thread.startVirtualThread(() -> {
            try {
                var request = HttpRequest.newBuilder(URI.create(base + "/api/funtime/events")).timeout(Duration.ofSeconds(15))
                    .header("Accept-Encoding", "gzip").GET().build();
                var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
                String text;
                try (var body = response.body(); var plain = response.headers().firstValue("Content-Encoding").orElse("").equals("gzip")
                    ? new java.util.zip.GZIPInputStream(body) : body) {
                    text = new String(plain.readNBytes(500000), java.nio.charset.StandardCharsets.UTF_8);
                }
                if (response.statusCode() != 200) throw new java.io.IOException("HTTP " + response.statusCode());
                var json = JsonParser.parseString(text).getAsJsonObject();
                long at = System.currentTimeMillis() - Math.max(0, json.get("ageMs").getAsLong());
                var rows = decode(json.getAsJsonArray("events"), at);
                client.execute(() -> {
                    snapshot = rows;
                    taken = at;
                    FtHelper.version++;
                });
            } catch (Throwable error) { // der letzte Stand und der Chat bleiben sichtbar
                next = System.currentTimeMillis() + 10000;
            } finally {
                busy = false;
            }
        });
    }

    static List<Entry> decode(com.google.gson.JsonArray events, long now) {
        List<Entry> list = new ArrayList<>();
        for (var item : events) {
            var row = item.getAsJsonObject();
            String where = row.get("server").getAsString();
            if (!where.matches("[1-9][0-9]{0,3}")) continue;
            String name = row.get("name").getAsString();
            String type = row.get("type").getAsString();
            if (name.isBlank()) name = TYPES.getOrDefault(type, type);
            if (name.isBlank() || name.equals("UNKNOWN") || name.equals("SOON")) name = "Скоро событие";
            name = NAMES.getOrDefault(name,name);
            if (name.equals("Адская резня") && now < WINTER) name = "Зимний данж";
            String loot = row.get("loot").getAsString();
            loot = LOOT.getOrDefault(loot,loot);
            String phase = row.get("phase").getAsString().toUpperCase(Locale.ROOT);
            if (phase.matches("ENDED|FINISHED|EXPIRED|CANCELLED|CLOSED")) continue;
            boolean ready = phase.matches("LOOTING|LOOT_READY|READY|OPENED|OPEN|ЛУТ ГОТОВ");
            boolean active = ready || phase.matches("ACTIVE|RUNNING|STOPPING|SPAWNED|ACTIVATION|ACTIVATING|STARTED|АКТИВАЦИЯ");
            long seconds = row.get("seconds").isJsonNull() ? -1 : row.get("seconds").getAsLong();
            long until = seconds < 0 ? 0 : now + seconds * 1000;
            int[] xyz = null;
            if (row.get("xyz").isJsonArray()) {
                var a = row.getAsJsonArray("xyz");
                xyz = new int[]{a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt()};
            }
            if (!loot.isBlank()) name += " • " + loot;
            list.add(new Entry(where,name,active ? 0 : until == 0 ? Long.MAX_VALUE : until,now,xyz,false,
                active ? until : 0,ready));
        }
        return list;
    }

    /** Nur für die Selbstprüfung */
    static void testSnapshot(List<Entry> rows, long now) {
        snapshot = rows;
        taken = now;
    }

    static void merge(List<Entry> local, long now, boolean every) {
        if (now - taken >= KEPT) return;
        var visible = new ArrayList<Entry>();
        for (var e : snapshot) {
            if ((!every && !e.anarchy().equals(FtHelper.anarchy)) || e.expired(now)) continue;
            if (e.start() > 0 && e.start() <= now && e.unknown()) continue;
            Entry best = e;
            for (var it = local.listIterator(); it.hasNext();) {
                var other = it.next();
                if (other.own() || !other.anarchy().equals(e.anarchy())) continue;
                if (!other.kind().equals(e.kind()) && !other.unknown() && !e.unknown()) continue;
                if (other.unknown() != e.unknown() && (other.running(now) || e.running(now))) continue;
                boolean same = other.kind().equals(e.kind()); // „läuft“ aus dem Chat nennt oft keinen Ort, der Dienst schon (und umgekehrt)
                if (other.seen() > e.seen() || e.unknown() && !other.unknown()) {
                    if (same && other.at() == null && e.at() != null)
                        it.set(new Entry(other.anarchy(),other.name(),other.start(),other.seen(),e.at(),false,other.end(),other.ready()));
                    best = null;
                    break;
                }
                if (e.at() == null && other.at() != null && (same || other.running(now) == e.running(now)))
                    best = new Entry(e.anarchy(),e.name(),e.start(),e.seen(),other.at(),false,e.end(),e.ready());
                it.remove();
            }
            if (best != null) visible.add(best);
        }
        local.addAll(visible);
    }
}
