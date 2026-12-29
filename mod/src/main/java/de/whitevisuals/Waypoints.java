package de.whitevisuals;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/**
 * Markierungen je Welt bzw. Server und Dimension.
 * Lange Wegpunkte (Menü, Shift + Mausrad-Klick) bleiben in whitevisuals/waypoints.json, bis man sie löscht.
 * Schnelle Wegpunkte (Mausrad-Klick) liegen nur im Speicher und verschwinden nach 6 Sekunden.
 * Punkte sind frei im Raum: auf einer Fläche genau am Treffpunkt, ins Leere geklickt schwebend vor einem.
 */
final class Waypoints {
    private static final int LIMIT = 30;
    static final long QUICK_MS = 6000;
    /** Arten mit eigener Farbe und eigenem Symbol; „mark“ nutzt die eingestellte Wegpunkt-Farbe */
    static final String[] TYPES = {"mark", "loot", "help", "danger", "home", "meet"};

    /** name leer = Name der Art, tint -1 = Farbe der Art */
    record Point(double x, double y, double z, String type, String name, int tint) {
        Point(double x, double y, double z, String type) {
            this(x, y, z, type, "", -1);
        }

        String label() {
            return name.isEmpty() ? net.minecraft.text.Text.translatable("whitevisuals.waypoint." + type).getString() : name;
        }

        Vec3d pos() {
            return new Vec3d(x, y, z);
        }

        int color() {
            return tint >= 0 ? tint : Waypoints.color(type);
        }
    }

    /** Schneller Wegpunkt: wo, welche Welt, wann gesetzt */
    record Quick(Point point, String key, long at) {}

    private final Path file;
    private JsonObject all;
    private final List<Quick> quick = new CopyOnWriteArrayList<>();

    Waypoints(Path file) {
        this.file = file;
    }

    static int color(String type) {
        return switch (type) {
            case "loot" -> 0xFFD23F;
            case "help" -> 0xFF3B50;
            case "danger" -> 0xFF8A2A;
            case "home" -> 0x4DFF88;
            case "meet" -> 0xB58CFF;
            default -> Visuals.settings == null ? 0x4FE3FF : Visuals.settings.color("waypoints.color");
        };
    }

    static Ui.Icon icon(String type) {
        return switch (type) {
            case "loot" -> Ui.Icon.CHEST;
            case "help" -> Ui.Icon.QUESTION;
            case "danger" -> Ui.Icon.FIRE;
            case "home" -> Ui.Icon.STAR;
            case "meet" -> Ui.Icon.PERSON;
            default -> Ui.Icon.PIN;
        };
    }

    private JsonObject all() {
        if (all != null) return all;
        try {
            all = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException missing) {
            all = new JsonObject();
        }
        return all;
    }

    private static String key(MinecraftClient client) {
        String place = client.getServer() != null ? "sp:" + client.getServer().getSaveProperties().getLevelName()
            : client.getCurrentServerEntry() != null ? "mp:" + client.getCurrentServerEntry().address : "?";
        return place + "|" + client.world.getRegistryKey().getValue();
    }

    /** Lange Wegpunkte dieser Welt; alte Einträge [x, y, z] (ganze Blöcke) gelten als Blockmitte, Art „mark“ */
    List<Point> list(MinecraftClient client) {
        List<Point> result = new ArrayList<>();
        if (client.world == null || !all().has(key(client))) return result;
        for (JsonElement entry : all().getAsJsonArray(key(client))) {
            JsonArray p = entry.getAsJsonArray();
            boolean old = p.size() == 3 && p.get(0).getAsDouble() == Math.floor(p.get(0).getAsDouble());
            double x = p.get(0).getAsDouble() + (old ? 0.5 : 0), y = p.get(1).getAsDouble(), z = p.get(2).getAsDouble() + (old ? 0.5 : 0);
            result.add(new Point(x, y, z, p.size() > 3 ? p.get(3).getAsString() : "mark",
                p.size() > 4 ? p.get(4).getAsString() : "", p.size() > 5 ? p.get(5).getAsInt() : -1));
        }
        return result;
    }

    /** Schnelle Wegpunkte dieser Welt, die noch nicht abgelaufen sind */
    List<Quick> quick(MinecraftClient client) {
        if (client.world == null) return List.of();
        long now = System.currentTimeMillis();
        quick.removeIf(q -> now - q.at() > QUICK_MS);
        String key = key(client);
        return quick.stream().filter(q -> q.key().equals(key)).toList();
    }

    /** Alle sichtbaren Punkte (lang und schnell) für Pfeile am Fadenkreuz */
    List<Point> active(MinecraftClient client) {
        List<Point> result = new ArrayList<>(list(client));
        for (Quick q : quick(client)) result.add(q.point());
        return result;
    }

    void addQuick(MinecraftClient client, Vec3d at) {
        quick.add(new Quick(new Point(at.x, at.y, at.z, "mark"), key(client), System.currentTimeMillis()));
    }

    /** Setzt einen langen Wegpunkt; steht schon einer in der Nähe, wird er entfernt. Liefert true beim Setzen. */
    boolean toggle(MinecraftClient client, Vec3d at, String type) {
        List<Point> points = list(client);
        boolean removed = points.removeIf(p -> p.pos().squaredDistanceTo(at) <= 2.25);
        if (!removed && points.size() < LIMIT) points.add(new Point(at.x, at.y, at.z, type));
        store(client, points);
        return !removed;
    }

    /** Genau an diesen Koordinaten; false wenn das Limit erreicht ist */
    boolean add(MinecraftClient client, Vec3d at, String type) {
        List<Point> points = list(client);
        if (points.stream().anyMatch(p -> p.pos().squaredDistanceTo(at) < 0.01)) return true;
        if (points.size() >= LIMIT) return false;
        points.add(new Point(at.x, at.y, at.z, type));
        store(client, points);
        return true;
    }

    void remove(MinecraftClient client, Point point) {
        List<Point> points = list(client);
        points.remove(point);
        store(client, points);
    }

    /** Punkt an Stelle i ersetzen (Menü: Name, Ort, Art, Farbe) */
    void set(MinecraftClient client, int i, Point point) {
        List<Point> points = list(client);
        if (i >= points.size()) return;
        points.set(i, point);
        store(client, points);
    }

    private void store(MinecraftClient client, List<Point> points) {
        JsonArray stored = new JsonArray();
        for (Point p : points) {
            JsonArray xyz = new JsonArray();
            xyz.add(Math.round(p.x() * 100) / 100.0);
            xyz.add(Math.round(p.y() * 100) / 100.0);
            xyz.add(Math.round(p.z() * 100) / 100.0);
            xyz.add(p.type());
            xyz.add(p.name());
            xyz.add(p.tint());
            stored.add(xyz);
        }
        all().add(key(client), stored);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, new Gson().toJson(all()), StandardCharsets.UTF_8);
        } catch (IOException error) {
            // Bleibt bis zum Neustart im Speicher
        }
    }
}
