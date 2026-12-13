package de.whitevisuals;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.SkinTextures;

/** Resolves a nickname to its public Mojang skin, with a quiet fallback for offline-only names. */
final class SkinAvatars {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private static final ConcurrentMap<String, SkinTextures> SKINS = new ConcurrentHashMap<>();
    private static final java.util.Set<String> LOADING = ConcurrentHashMap.newKeySet();

    private SkinAvatars() {}

    static SkinTextures get(String name) { return SKINS.get(name.toLowerCase(java.util.Locale.ROOT)); }

    static void load(String name) {
        String key = name.toLowerCase(java.util.Locale.ROOT);
        if (SKINS.containsKey(key) || !LOADING.add(key)) return;
        CompletableFuture.runAsync(() -> {
            try {
                var nameRequest = HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                    .timeout(Duration.ofSeconds(5)).header("User-Agent", "WhiteVisuals").GET().build();
                var response = HTTP.send(nameRequest, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) return;
                var profileJson = JsonParser.parseString(response.body()).getAsJsonObject();
                UUID uuid = UUID.fromString(profileJson.get("id").getAsString().replaceFirst(
                    "(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
                MinecraftClient client = MinecraftClient.getInstance();
                var result = client.getApiServices().sessionService().fetchProfile(uuid, false);
                if (result == null) return;
                GameProfile profile = result.profile();
                CompletableFuture<Void> textureLoad = new CompletableFuture<>();
                client.execute(() -> client.getSkinProvider().fetchSkinTextures(profile).whenComplete((textures, failure) -> {
                    if (failure == null && textures != null) textures.ifPresent(skin -> SKINS.put(key, skin));
                    textureLoad.complete(null);
                }));
                textureLoad.join();
            } catch (Exception ignored) {
                // Offline names without a public Mojang profile keep the generated fallback avatar.
            } finally {
                LOADING.remove(key);
            }
        });
    }
}
