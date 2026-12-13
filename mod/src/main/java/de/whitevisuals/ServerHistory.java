package de.whitevisuals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.network.ServerInfo;

/** Zuletzt betretene Server (neueste zuerst), eine Zeile "Adresse TAB Name". */
final class ServerHistory {
    private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("servers.txt");

    private ServerHistory() {}

    record Entry(String address, String name) {}

    static List<Entry> list() {
        List<Entry> entries = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", 2);
                if (parts.length == 2 && !parts[0].isBlank()) entries.add(new Entry(parts[0], parts[1]));
            }
        } catch (Exception ignored) { }
        return entries;
    }

    static void add(ServerInfo server) {
        if (server == null || server.isRealm() || server.isLocal()) return;
        List<Entry> entries = list();
        entries.removeIf(entry -> entry.address().equalsIgnoreCase(server.address));
        entries.add(0, new Entry(server.address, server.name.replaceAll("[\\t\\r\\n]", " ")));
        try {
            Files.createDirectories(FILE.getParent());
            Files.write(FILE, entries.stream().limit(3).map(e -> e.address() + "\t" + e.name()).toList(), StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
    }
}
