package de.whitevisuals;

import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import net.minecraft.client.MinecraftClient;
import static de.whitevisuals.FtHelper.Entry;

final class FtFeed {
    private static long next, expires;
    private static boolean busy;
    private static int generation;
    private static List<Entry> snapshot = List.of();
    private static final Map<String,String> TYPES = Map.ofEntries(
        Map.entry("VOLCANO","Вулкан"), Map.entry("DEATH_CHEST","Сундук смерти"),
        Map.entry("MYSTIC_CHEST","Мистический сундук"), Map.entry("METEOR_RAIN","Метеоритный дождь"),
        Map.entry("KILLER_BEACON","Маяк-убийца"), Map.entry("AIRDROP","Аирдроп"));
    private static final Map<String,String> LOOT = Map.of("COMMON","Обычный","SOLID","Солидный","RICH","Богатый",
        "ELITE","Элитный","LEGENDARY","Легендарный","SPECIAL","Особый","NONE","");

    private static long lastManual;
    static void refresh(MinecraftClient client,long now) {
        if (now-lastManual < 10000 || busy || !FtHelper.active()) return;
        lastManual=now;
        next=0;
        tick(client,now);
    }
    static void reset() {
        generation++;
        busy = false;
        snapshot = List.of();
        expires = next = 0;
    }

    static boolean live(long now) { return now < expires; }
    static void tick(MinecraftClient client, long now) {
        if (FtHelper.testServer || busy || now < next) return;
        String base = Online.normalize(Online.address("events.txt"));
        if (base.isBlank()) { next = now + 60000; return; }
        final String endpoint = base + "/api/funtime/events";
        int ticket = generation;
        busy = true;
        next = now + 30000;
        Thread.startVirtualThread(() -> {
            List<Entry> result = null;
            long valid = 0;
            try {
                var request = HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(18)).GET().build();
                var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body().length() < 500000) {
                    var json = JsonParser.parseString(response.body()).getAsJsonObject();
                    long age = json.get("ageMs").getAsLong();
                    if (age >= 0 && age < 90000) {
                        long at = System.currentTimeMillis() - age;
                        result = decode(json.getAsJsonArray("events"), at);
                        valid = at + 90000;
                    }
                }
            } catch (Exception ignored) { /* chat remains usable during outages */ }
            var rows = result;
            long until = valid;
            client.execute(() -> {
                if (ticket != generation) return;
                busy = false;
                if (rows != null) {
                    snapshot = rows;
                    expires = until;
                    FtHelper.version++;
                } else next = System.currentTimeMillis() + 60000;
            });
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

    static void merge(List<Entry> local, long now, boolean every) {
        if (!live(now)) return;
        var visible = new ArrayList<Entry>();
        for (var e : snapshot) {
            if ((!every && !e.anarchy().equals(FtHelper.anarchy)) || e.expired(now)) continue;
            if (e.start() > 0 && e.start() <= now && e.unknown()) continue;
            Entry best = e;
            for (var it = local.iterator(); it.hasNext();) {
                var other = it.next();
                if (other.own() || !other.anarchy().equals(e.anarchy())) continue;
                if (!other.kind().equals(e.kind()) && !other.unknown() && !e.unknown()) continue;
                if (other.unknown() != e.unknown() && (other.running(now) || e.running(now))) continue;
                if (other.seen() > e.seen() || e.unknown() && !other.unknown()) { best = null; break; }
                if (e.at() == null && other.at() != null && other.running(now) == e.running(now))
                    best = new Entry(e.anarchy(),e.name(),e.start(),e.seen(),other.at(),false,e.end(),e.ready());
                it.remove();
            }
            if (best != null) visible.add(best);
        }
        local.addAll(visible);
    }
}
