package de.whitevisuals;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import de.whitevisuals.mixin.MinecraftClientAccessor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

/** Local offline profiles. They do not contain or replace Microsoft credentials. */
final class OfflineAccounts {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("accounts.json");
    private static final DateTimeFormatter ADDED = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());

    private OfflineAccounts() {}

    static boolean valid(String name) { return name != null && NAME.matcher(name).matches(); }

    static List<String> list() {
        List<String> names = new ArrayList<>(read().keySet());
        String current = MinecraftClient.getInstance().getSession().getUsername();
        if (valid(current) && names.stream().noneMatch(n -> n.equalsIgnoreCase(current))) names.add(0, current);
        return names;
    }

    static String addedOn(String name) {
        Long time = find(read(), name);
        return time == null || time <= 0 ? "" : ADDED.format(Instant.ofEpochMilli(time));
    }

    static String activeName() {
        try {
            var json = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            String active = json.has("active") ? json.get("active").getAsString() : "";
            return valid(active) ? active : "";
        } catch (Exception ignored) { return ""; }
    }

    static boolean add(String name) {
        if (!valid(name)) return false;
        Map<String, Long> names = read();
        if (find(names, name) != null) return false;
        names.put(name, System.currentTimeMillis());
        save(names);
        return true;
    }

    static void remove(String name) {
        Map<String, Long> names = read();
        names.keySet().removeIf(n -> n.equalsIgnoreCase(name));
        if (names.isEmpty()) names.put(MinecraftClient.getInstance().getSession().getUsername(), System.currentTimeMillis());
        save(names);
    }

    static void activate(String name) {
        if (!valid(name)) return;
        MinecraftClient client = MinecraftClient.getInstance();
        UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        if (!name.equalsIgnoreCase(client.getSession().getUsername()))
            ((MinecraftClientAccessor) client).whitevisuals$setSession(new Session(name, uuid, "0", Optional.empty(), Optional.empty()));
        Map<String, Long> names = read();
        if (find(names, name) == null) names.put(name, System.currentTimeMillis());
        save(names, name);
    }

    private static Map<String, Long> read() {
        Map<String, Long> names = new LinkedHashMap<>();
        try {
            var json = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            var items = json.getAsJsonArray("accounts");
            if (items != null) for (var item : items) {
                String name;
                long added = 0;
                if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) name = item.getAsString();
                else if (item.isJsonObject()) {
                    var account = item.getAsJsonObject();
                    name = account.has("name") ? account.get("name").getAsString() : "";
                    added = account.has("addedAt") ? account.get("addedAt").getAsLong() : 0;
                } else continue;
                if (valid(name) && find(names, name) == null) names.put(name, added);
            }
        } catch (Exception ignored) { }
        return names;
    }

    private static Long find(Map<String, Long> names, String name) {
        return names.entrySet().stream().filter(entry -> entry.getKey().equalsIgnoreCase(name)).map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private static void save(Map<String, Long> names) {
        save(names, activeName());
    }

    private static void save(Map<String, Long> names, String active) {
        try {
            Files.createDirectories(FILE.getParent());
            JsonArray accounts = new JsonArray();
            names.forEach((name, date) -> {
                if (!valid(name)) return;
                var account = new com.google.gson.JsonObject();
                account.addProperty("name", name);
                account.addProperty("addedAt", date == null || date <= 0 ? System.currentTimeMillis() : date);
                accounts.add(account);
            });
            var json = new com.google.gson.JsonObject();
            json.add("accounts", accounts);
            if (valid(active)) json.addProperty("active", active);
            Path temp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            try { Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException ignored) { Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException ignored) { }
    }
}
