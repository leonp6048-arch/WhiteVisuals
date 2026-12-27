package de.whitevisuals;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Freunde: Minecraft-Name → eigener Spitzname, gespeichert in whitevisuals/friends.json. Der Launcher schreibt dieselbe Datei (launcher/lib/friends.js),
 * deshalb wird sie neu gelesen, sobald sie sich ändert.
 * Mit Verbindung zum WhiteVisuals-Server gilt jemand erst als Freund, wenn er die Anfrage angenommen hat (Online.friends).
 */
public final class Friends {
    private static final int LIMIT = 50;
    private final Path file;
    private Map<String, String> friends = new LinkedHashMap<>();
    private long nextLook;
    private FileTime seen;

    Friends(Path file) {
        this.file = file;
    }

    /** Name in Kleinbuchstaben → Spitzname (leer = echter Name) */
    Map<String, String> all() {
        long now = System.nanoTime();
        if (seen != null && now < nextLook) return friends;
        nextLook = now + 1_000_000_000L; // wird je Bild und Spieler gefragt: höchstens einmal je Sekunde nachsehen
        FileTime time;
        try {
            time = Files.getLastModifiedTime(file);
        } catch (IOException missing) {
            time = FileTime.fromMillis(0);
        }
        if (time.equals(seen)) return friends;
        seen = time;
        Map<String, String> next = new LinkedHashMap<>();
        try {
            for (var entry : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject friend = entry.getAsJsonObject();
                String name = friend.get("name").getAsString();
                if (valid(name)) next.put(name.toLowerCase(Locale.ROOT), friend.has("nick") ? clean(friend.get("nick").getAsString()) : "");
            }
        } catch (IOException | RuntimeException missing) {
            return friends; // keine oder kaputte Datei: behalten, was bekannt ist (am Anfang leer)
        }
        return friends = next;
    }

    /** Minecraft-Namen: 3–16 Zeichen aus Buchstaben, Ziffern, Unterstrich */
    static boolean valid(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,16}");
    }

    static String clean(String nick) {
        String trimmed = nick == null ? "" : nick.strip();
        return trimmed.length() > 24 ? trimmed.substring(0, 24) : trimmed;
    }

    /** Mit WhiteVisuals-Konto erst nach angenommener Anfrage; ohne Verbindung zählt die eigene Liste */
    boolean isFriend(String name) {
        if (name == null) return false;
        Online online = OnlineClient.online;
        if (online != null && online.online()) {
            Online.Friend remote = online.friend(name);
            return remote != null && remote.state().equals("accepted");
        }
        return all().containsKey(name.toLowerCase(Locale.ROOT));
    }

    /** Spitzname oder null */
    String nick(String name) {
        if (name == null) return null;
        String nick = all().get(name.toLowerCase(Locale.ROOT));
        return nick == null || nick.isEmpty() ? null : nick;
    }

    /** Vor einer Änderung den neuesten Stand holen, sonst ginge verloren, was der Launcher gerade schrieb */
    private void refresh() {
        nextLook = Long.MIN_VALUE;
        all();
    }

    boolean add(String name, String nick) {
        refresh();
        if (!valid(name) || all().size() >= LIMIT && !isFriend(name)) return false;
        friends.put(name.toLowerCase(Locale.ROOT), clean(nick));
        save();
        return true;
    }

    void remove(String name) {
        refresh();
        friends.remove(name.toLowerCase(Locale.ROOT));
        save();
    }

    private void save() {
        JsonArray list = new JsonArray();
        for (var entry : friends.entrySet()) {
            JsonObject friend = new JsonObject();
            friend.addProperty("name", entry.getKey());
            friend.addProperty("nick", entry.getValue());
            list.add(friend);
        }
        try {
            Files.createDirectories(file.getParent());
            Path fresh = file.resolveSibling("friends.json.tmp"); // der Launcher sieht nie eine halbe Datei
            Files.writeString(fresh, new Gson().toJson(list), StandardCharsets.UTF_8);
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            // bleibt bis zum Neustart im Speicher
        }
    }
}
