package de.whitevisuals;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.world.World;

final class FtFilters {
    static final List<String> kinds = List.of("Вулкан","Мистический сундук","Сундук смерти","Загадочный маяк","Маяк-убийца","Алтарь нежити","Метеорит",
        "Аирдроп","Дед Мороз","Зимний данж","Гейзер","Смертельный вагон","Воздушный корабль","Шахта","Босс","Адская резня","Проклятое кладбище","Голосование","Портал","other");
    static final List<String> series = List.of("1xx","2xx","3xx","5xx","9xx","10xx","other");
    static final List<String> loot = List.of("Обычный","Солидный","Богатый","Элитный","Легендарный","Особый","other","none");
    static final List<String> stages = List.of("soon","prep","active","ready");
    static final List<List<String>> groups = List.of(kinds,series,loot,stages);
    static final String[] titles = {"types","series","loot","stages"};
    private static final Set<String> hidden = new HashSet<>();
    private static Set<String> numbers = Set.of();
    static String exact = "";
    static boolean byNumber, marks = true, groupSame = true;
    private static final Map<FtHelper.Entry,Integer> multiples = new HashMap<>();
    static String suffix(FtHelper.Entry e) {
        int n = multiples.getOrDefault(e,1);
        return n > 1 ? " ×"+n : "";
    }
    private static boolean loaded;
    private static long cacheTime;
    private static int revision = -1;
    private static List<FtHelper.Entry> cached = List.of();
    private static Path file() { return FabricLoader.getInstance().getGameDir().resolve("whitevisuals/ft-events.txt"); }

    static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.isRegularFile(file())) for (String line : Files.readAllLines(file())) {
                if (line.startsWith("#")) setNumbers(line.substring(1));
                else if (line.equals("sort")) byNumber = true;
                else if (line.equals("noMarks")) marks = false;
                else if (line.equals("separate")) groupSame = false;
                else hidden.add(line);
            }
        } catch (java.io.IOException error) { Visuals.error("ft-events", error); }
    }

    static void save() {
        revision = -1;
        var lines = new ArrayList<>(hidden);
        lines.add("#" + exact);
        if (byNumber) lines.add("sort");
        if (!marks) lines.add("noMarks");
        if (!groupSame) lines.add("separate");
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(),lines);
        } catch (java.io.IOException error) { Visuals.error("ft-events", error); }
    }

    static void setNumbers(String value) {
        exact = value;
        numbers = new HashSet<>(Arrays.asList(value.split("[, ]+")));
        numbers.remove("");
        revision = -1;
    }

    static String label(String word) {
        return word.matches("[a-z]+") ? Text.translatable("whitevisuals.ft."+word).getString() : word;
    }

    static boolean selected(int group, String value) { return !hidden.contains(group + ":" + value); }
    static void toggle(int group, String value) {
        String key = group + ":" + value;
        if (!hidden.add(key)) hidden.remove(key);
        save();
    }

    static String seriesOf(String number) {
        String prefix = number.length() >= 3 ? number.substring(0,number.length()-2) + "xx" : "other";
        return series.contains(prefix) ? prefix : "other";
    }

    static boolean visible(FtHelper.Entry e, long now) {
        if (e.own()) return true;
        if (!numbers.isEmpty() && !numbers.contains(e.anarchy())) return false;
        if (!selected(1,seriesOf(e.anarchy())) || !selected(3,e.phase(now))) return false;
        return e.unknown() || wanted(e);
    }

    /** Art und Lootstufe sind im Fenster „Events“ nicht abgewählt */
    private static boolean wanted(FtHelper.Entry e) {
        String kind = e.kind();
        if (kind.startsWith("Метеорит")) kind = "Метеорит";
        if (!selected(0,kinds.contains(kind) ? kind : "other")) return false;
        int split = e.name().indexOf(" • ");
        String tier = split < 0 ? "none" : e.name().substring(split+3);
        return selected(2,loot.contains(tier) ? tier : "other");
    }

    static List<FtHelper.Entry> rows(long now) {
        load();
        if (revision == FtHelper.version && now/1000 == cacheTime) return cached;
        var result = FtHelper.all(true,now);
        result.removeIf(e -> !visible(e,now));
        Comparator<FtHelper.Entry> time = Comparator.comparingLong(e -> !e.running(now) ? e.start() : e.end() > 0 ? e.end() : Long.MAX_VALUE);
        Comparator<FtHelper.Entry> number = Comparator.comparingInt(e -> e.anarchy().matches("[0-9]{1,4}") ? Integer.parseInt(e.anarchy()) : 10000);
        result.sort(byNumber ? number.thenComparing(time) : time.thenComparing(number));
        multiples.clear();
        if (groupSame) {
            var first = new HashMap<String,FtHelper.Entry>();
            for (var it = result.iterator(); it.hasNext();) {
                var e = it.next();
                if (e.own()) continue;
                String key = e.anarchy()+":"+e.name()+":"+e.phase(now)+":"+Arrays.toString(e.at());
                var previous = first.putIfAbsent(key,e);
                if (previous != null) {
                    it.remove();
                    multiples.put(previous,multiples.getOrDefault(previous,1)+1);
                }
            }
        }
        cached = result;
        revision = FtHelper.version;
        cacheTime = now/1000;
        return cached;
    }

    /** Alles, wohin Pfeil und Schild zeigen: eigenes Ziel aus .gps (überall), dann die Events */
    static Map<Waypoints.Point, String> targets(MinecraftClient client) {
        if (Gps.target == null) return events(client);
        Map<Waypoints.Point, String> all = new LinkedHashMap<>();
        all.put(Gps.target, "GPS");
        all.putAll(events(client));
        return all;
    }

    private static Map<Waypoints.Point, String> places = Map.of();
    private static int placesVersion = -1;
    private static long placesTime;

    /**
     * Orte der Ereignisse dieser Anarchie mit ihrem Namen, bei kommenden mit Countdown. Nummern-, Serien- und Stufenfilter der
     * Liste gelten hier nicht: Sonst fehlt der Weg zum Ereignis auf der eigenen Anarchie.
     */
    static Map<Waypoints.Point, String> events(MinecraftClient client) {
        load();
        if (!marks || !FtHelper.active() || client.world == null || client.world.getRegistryKey().equals(World.NETHER)
            || client.world.getRegistryKey().equals(World.END) || FtHelper.anarchy.equals("?")) return Map.of();
        long now = System.currentTimeMillis();
        if (placesVersion == FtHelper.version && placesTime == now/1000) return places;
        placesVersion = FtHelper.version;
        placesTime = now/1000;
        Map<Waypoints.Point, String> points = new LinkedHashMap<>();
        var list = FtHelper.all(false,now);
        // laufende zuerst, davon die nächsten: das HUD zeigt nur vier
        var me = client.player;
        list.sort(Comparator.<FtHelper.Entry, Boolean>comparing(e -> !e.running(now))
            .thenComparingDouble(e -> e.at() == null || me == null ? Double.MAX_VALUE : Math.hypot(e.at()[0]-me.getX(),e.at()[2]-me.getZ())));
        for (var e : list) {
            var at = e.at();
            if (at != null && wanted(e)) points.putIfAbsent(new Waypoints.Point(at[0]+0.5,at[1],at[2]+0.5,"loot"),
                e.running(now) || e.start() == Long.MAX_VALUE ? e.name() : e.name()+"  "+e.timer(now));
        }
        return places = points;
    }
}
