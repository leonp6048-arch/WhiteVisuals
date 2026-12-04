package de.whitevisuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Sucht beim Start einmal nach einer neueren Mod-Version: dieselbe unterschriebene Liste (releases/manifest.json), die der Launcher nutzt.
 * Nur mit gültiger Ed25519-Unterschrift wird die Version geglaubt; geladen und ersetzt wird nichts, das macht der Launcher.
 */
final class UpdateCheck {
    /** Öffentlicher Schlüssel aus launcher/release.json (SPKI, Base64) */
    private static final String KEY = "MCowBQYDK2VwAyEAyyk7PJwoUQ7VfZqVfE1qvrwLz9miU96aSHXX5Vy9W78=";
    private static final String DEFAULT_SERVER = "https://whitevisuals.onrender.com";

    /** Neuere Version (ohne „v“) oder null */
    static volatile String newer;

    private UpdateCheck() {}

    static String current() {
        return FabricLoader.getInstance().getModContainer("whitevisuals").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("0");
    }

    static void start() {
        Thread thread = new Thread(UpdateCheck::run, "whitevisuals-update");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run() {
        String server = Online.normalize(Online.address());
        if (server == null || server.isEmpty()) server = DEFAULT_SERVER;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(server + "/releases/manifest.json")).timeout(Duration.ofSeconds(70))
            .header("User-Agent", "whitevisuals-mod").GET().build();
        // Kostenloser Server schläft nach Pausen: erster Abruf kann eine Minute dauern, darum ein zweiter Versuch
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() == 404) return;
                if (response.statusCode() == 200 && response.body().length() < 200_000) {
                    String version = verified(response.body());
                    if (version != null && compare(version, current()) > 0) newer = version;
                    return;
                }
            } catch (Exception ignored) {
                // offline: kein Hinweis
            }
            try {
                Thread.sleep(5000);
            } catch (InterruptedException interrupted) {
                return;
            }
        }
    }

    /** Version der Mod aus der Liste, nur wenn die Unterschrift stimmt und die Spielversion passt */
    static String verified(String text) throws Exception {
        JsonObject outer = JsonParser.parseString(text).getAsJsonObject();
        String payload = outer.get("payload").getAsString();
        PublicKey key = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(KEY)));
        Signature check = Signature.getInstance("Ed25519");
        check.initVerify(key);
        check.update(payload.getBytes(StandardCharsets.UTF_8));
        if (!check.verify(Base64.getDecoder().decode(outer.get("signature").getAsString()))) return null;
        JsonObject mod = JsonParser.parseString(payload).getAsJsonObject().getAsJsonObject("mod");
        if (mod == null || !"1.21.11".equals(mod.get("minecraft").getAsString())) return null;
        String version = mod.get("version").getAsString();
        return version.matches("\\d+\\.\\d+\\.\\d+") ? version : null;
    }

    static int compare(String a, String b) {
        String[] x = a.split("[.+-]"), y = b.split("[.+-]");
        for (int i = 0; i < 3; i++) {
            int p = i < x.length && x[i].matches("\\d+") ? Integer.parseInt(x[i]) : 0, q = i < y.length && y[i].matches("\\d+") ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }
}
