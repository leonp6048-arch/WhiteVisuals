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
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/** Eigene Markierungen je Welt bzw. Server und Dimension, gespeichert in whitevisuals/waypoints.json */
final class Waypoints {
    private static final int LIMIT = 30;
    private final Path file;
    private JsonObject all;

    Waypoints(Path file) {
        this.file = file;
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

    List<BlockPos> list(MinecraftClient client) {
        List<BlockPos> result = new ArrayList<>();
        if (client.world == null || !all().has(key(client))) return result;
        for (JsonElement entry : all().getAsJsonArray(key(client))) {
            JsonArray p = entry.getAsJsonArray();
            result.add(new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()));
        }
        return result;
    }

    /** Setzt eine Markierung; steht schon eine in der Nähe, wird sie entfernt. Liefert true beim Setzen. */
    boolean toggle(MinecraftClient client, BlockPos at) {
        List<BlockPos> points = list(client);
        boolean removed = points.removeIf(p -> p.getSquaredDistance(at) <= 9);
        if (!removed && points.size() < LIMIT) points.add(at);
        store(client, points);
        return !removed;
    }

    /** Genau an diesen Koordinaten; false wenn das Limit erreicht ist */
    boolean add(MinecraftClient client, BlockPos at) {
        List<BlockPos> points = list(client);
        if (points.contains(at)) return true;
        if (points.size() >= LIMIT) return false;
        points.add(at);
        store(client, points);
        return true;
    }

    void remove(MinecraftClient client, BlockPos at) {
        List<BlockPos> points = list(client);
        points.remove(at);
        store(client, points);
    }

    private void store(MinecraftClient client, List<BlockPos> points) {
        JsonArray stored = new JsonArray();
        for (BlockPos p : points) {
            JsonArray xyz = new JsonArray();
            xyz.add(p.getX());
            xyz.add(p.getY());
            xyz.add(p.getZ());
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
