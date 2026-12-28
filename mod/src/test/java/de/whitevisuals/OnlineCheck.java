package de.whitevisuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Online-Teil der Mod gegen den echten Server (gradle onlineCheck, braucht Node):
 * Anmeldung, Freunde, Looks, Wegpunkte, Inventar, Skin, Verknüpfen, Neustart des Servers und Offline-Verhalten.
 */
public final class OnlineCheck {
    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private static final class Server implements AutoCloseable {
        final Process process;
        final String fake;

        Server(int port, Path db) throws IOException {
            process = new ProcessBuilder("node", "test/e2e-server.js", String.valueOf(port), db.toString())
                .directory(new File("../server")).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            var out = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String line;
            do line = out.readLine(); while (line != null && !line.startsWith("READY "));
            check(line != null, "Server startet");
            fake = line.substring(6);
        }

        @Override
        public void close() throws InterruptedException {
            process.destroyForcibly().waitFor();
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        System.out.println("ok  " + what);
    }

    private static void await(String what, BooleanSupplier done) throws InterruptedException {
        long end = System.currentTimeMillis() + 20_000;
        while (!done.getAsBoolean()) {
            if (System.currentTimeMillis() > end) throw new AssertionError("Zeit abgelaufen: " + what);
            Thread.sleep(50);
        }
        System.out.println("ok  " + what);
    }

    private static JsonObject post(String url, JsonObject body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        check(response.statusCode() < 300, "POST " + URI.create(url).getPath());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static Online client(String base, String name, String[] fake, List<String> notices) {
        Online online = new Online(base, name, serverId -> {
            HTTP.send(HttpRequest.newBuilder(URI.create(fake[0] + "/join?name=" + name + "&serverId=" + serverId)).build(), HttpResponse.BodyHandlers.discarding());
        }, Runnable::run);
        online.notices = notice -> notices.add(notice[0]);
        return online;
    }

    public static void main(String[] args) throws Exception {
        check(Online.normalize("http://example.org").isEmpty(), "kein unverschlüsseltes http im Netz");
        check(Online.normalize("https://example.org/").equals("https://example.org"), "https erlaubt");
        check(Online.normalize("http://localhost:1").equals("http://localhost:1"), "http nur lokal");
        check(Online.normalize("quatsch").isEmpty() && Online.normalize(null).isEmpty(), "Unsinn = offline");
        check(Online.firstLine("# Kommentar\n\n https://a.b \n").equals("https://a.b"), "Adressdatei");

        // Ohne Server: kein Absturz, Meldung statt Fehler
        List<String> offlineNotes = new CopyOnWriteArrayList<>();
        Online nobody = client("http://127.0.0.1:1", "Nobody", new String[] {""}, offlineNotes);
        nobody.enable(true);
        await("unerreichbarer Server → offline", () -> nobody.state() == Online.State.OFFLINE);
        nobody.addFriend("Wer");
        nobody.publishLook();
        nobody.watch(List.of(UUID.randomUUID()));
        nobody.emote("dab");
        nobody.status("x");
        await("Aktion offline meldet sich", () -> offlineNotes.contains("whitevisuals.online.offline"));
        nobody.enable(false);
        await("ausschalten", () -> nobody.state() == Online.State.OFF);
        Online empty = client("", "Nobody", new String[] {""}, offlineNotes);
        empty.enable(true);
        check(empty.state() == Online.State.OFF && !empty.configured(), "ohne Adresse passiert nichts");

        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        String base = "http://127.0.0.1:" + port;
        Path db = Files.createTempDirectory("wv-online").resolve("e2e.db");
        String[] fake = {""};
        Server server = new Server(port, db);
        fake[0] = server.fake;
        try {
            Online bad = new Online(base, "NoAccount", serverId -> { throw new IllegalStateException("kein Konto"); }, Runnable::run);
            bad.enable(true);
            await("ohne prüfbares Konto → unverified", () -> bad.state() == Online.State.UNVERIFIED);

            List<String> aliceNotes = new CopyOnWriteArrayList<>(), bobNotes = new CopyOnWriteArrayList<>();
            Online alice = client(base, "Alice", fake, aliceNotes), bob = client(base, "Bob", fake, bobNotes);
            alice.enable(true);
            bob.enable(true);
            await("beide online", () -> alice.online() && bob.online());

            alice.addFriend("bob");
            await("Anfrage kommt an", () -> bob.friend("Alice") != null && bob.friend("Alice").state().equals("incoming"));
            check(bobNotes.contains("whitevisuals.online.request"), "Meldung zur Anfrage");
            bob.accept(bob.friend("Alice").uuid());
            await("Freundschaft beidseitig, online", () -> alice.friend("Bob") != null && alice.friend("Bob").state().equals("accepted") && alice.friend("Bob").online());
            alice.status("play.example.org");
            await("Server sichtbar", () -> bob.friend("Alice").server().equals("play.example.org"));

            alice.ownLook = () -> Map.of("hat", "foxears", "cape", "orbit", "wings", "seraph");
            alice.publishLook();
            await("ungekaufte Stücke bleiben privat", () -> alice.locked.contains("seraph"));
            bob.watch(List.of(UUID.fromString(alice.uuid())));
            await("Bob sieht Alices Look", () -> "foxears".equals(bob.looks.getOrDefault(alice.uuid(), Map.of()).get("hat")));
            check(!bob.looks.get(alice.uuid()).containsKey("wings"), "ohne Kauf keine Flügel");
            alice.ownLook = () -> Map.of("hat", "catears");
            alice.publishLook();
            await("Änderung kommt live", () -> "catears".equals(bob.looks.getOrDefault(alice.uuid(), Map.of()).get("hat")));

            alice.share("group", 12, 64, -7, "minecraft:overworld", "", "Base");
            await("Wegpunkt ohne Gruppe abgelehnt", () -> aliceNotes.contains("whitevisuals.online.error.no_group"));
            alice.createGroup("Team", "#4fe3ff");
            await("Gruppe erstellt", () -> alice.group != null && alice.group.owner().equals(alice.uuid()));
            alice.inviteToGroup(bob.uuid());
            await("Einladung kommt an", () -> bob.invites.size() == 1);
            bob.joinGroup(bob.invites.get(0).id());
            await("beide in der Gruppe", () -> bob.group != null && alice.group.has(bob.uuid()) && alice.groupMember("Bob") != null);
            alice.share("group", 12, 64, -7, "minecraft:overworld", "", "Base");
            await("Wegpunkt empfangen", () -> bob.waypoints.size() == 1 && bob.waypoints.get(0).label().equals("Base") && bob.waypoints.get(0).z() == -7);
            bob.refreshWaypoints();
            check(bob.waypoints.size() == 1, "Abgleich verdoppelt nichts");
            bob.waypoints.clear();
            bob.refreshWaypoints();
            check(bob.waypoints.size() == 1, "Abgleich holt verlorenen Wegpunkt nach");
            bob.dismiss(bob.waypoints.get(0));
            bob.refreshWaypoints();
            check(bob.waypoints.isEmpty(), "Wegpunkt verworfen, auch nach einem Abgleich");

            bob.watchInventory(alice.uuid(), true);
            await("Alice weiß, dass jemand zuschaut", () -> alice.inventoryWanted == 1);
            alice.sendInventory(List.of(new Online.Item(2, "minecraft:diamond_sword", 1, 3)), 2);
            await("Inventar kommt an", () -> bob.inventories.containsKey(alice.uuid()) && bob.inventories.get(alice.uuid()).get(0).damage() == 3
                && bob.selectedSlots.get(alice.uuid()) == 2);
            bob.watchInventory(alice.uuid(), false);
            await("Zuschauen beendet", () -> alice.inventoryWanted == 0);

            byte[] png = png();
            alice.skin(png, true);
            await("Freund sieht Skin-Eintrag", () -> bob.friend("Alice").skinAt() > 0 && bob.friend("Alice").slim());
            List<byte[]> loaded = new ArrayList<>();
            bob.friendSkin(alice.uuid(), loaded::add);
            await("Skin geladen", () -> loaded.size() == 1 && java.util.Arrays.equals(loaded.get(0), png));

            // Website: Konto, Kauf, Verknüpfen; danach sieht Bob die Flügel
            JsonObject account = post(base + "/api/auth/register", Online.object("email", "a@example.org", "name", "Alice", "password", "geheim-12345", "termsAccepted", true), null);
            String web = account.get("token").getAsString();
            post(base + "/api/shop/checkout", Online.object("kind", "item", "id", "seraph", "termsAccepted", true, "waiverAccepted", true), web);
            alice.link("FALSCH00");
            await("falscher Code wird gemeldet", () -> aliceNotes.contains("whitevisuals.online.error.code"));
            alice.link(post(base + "/api/me/link-code", new JsonObject(), web).get("code").getAsString());
            await("verknüpft", alice::linked);
            alice.ownLook = () -> Map.of("wings", "seraph");
            alice.publishLook();
            await("gekaufte Flügel sichtbar", () -> "seraph".equals(bob.looks.getOrDefault(alice.uuid(), Map.of()).get("wings")));

            // Cloud-Configs: Tarif (Beta: kostenlos), hochladen, teilen, Bob löst den Code ein
            alice.uploadConfig("PvP", "{\"modules\":[\"hud\"],\"settings\":{\"hud.scale\":\"90\"}}");
            await("ohne Tarif abgelehnt", () -> aliceNotes.contains("whitevisuals.online.error.plan_required"));
            post(base + "/api/shop/checkout", Online.object("kind", "plan", "id", "d30", "termsAccepted", true), web);
            alice.uploadConfig("PvP", "{\"modules\":[\"hud\"],\"settings\":{\"hud.scale\":\"90\"}}");
            await("Config in der Cloud", () -> alice.cloud.size() == 1 && alice.cloud.get(0).name().equals("PvP"));
            String[] shareCode = {null};
            alice.shareCloud(alice.cloud.get(0).id(), code -> shareCode[0] = code);
            await("Code erhalten", () -> shareCode[0] != null && shareCode[0].length() == 8);
            String[] got = {null, null};
            bob.fetchShared(shareCode[0].toLowerCase(), (name, json) -> { got[0] = name; got[1] = json; });
            await("Bob hat den geteilten Config", () -> "PvP".equals(got[0]) && got[1].contains("hud.scale"));
            bob.refreshCloud();
            await("Bob ohne Konto: keine Cloud", () -> bobNotes.contains("whitevisuals.online.error.not_linked"));
            alice.deleteCloud(alice.cloud.get(0).id());
            await("gelöscht", () -> alice.cloud.isEmpty());

            // Konto aus dem Launcher: ohne Mojang-Prüfung online, unter dem Aetheris-Namen befreundet, im Spiel am Spielnamen erkannt
            String carolWeb = post(base + "/api/auth/register", Online.object("name", "Carol", "password", "geheim-12345", "termsAccepted", true), null).get("token").getAsString();
            Path file = Files.createTempDirectory("wv-session").resolve("session.json");
            Files.writeString(file, post(base + "/api/me/player", new JsonObject(), carolWeb).toString());
            Online carol = new Online(base, "SpielName", serverId -> { throw new IllegalStateException("kein Konto"); }, Runnable::run);
            carol.session = Online.readSession(file);
            check(carol.session != null && !Files.exists(file) && Online.readSession(file) == null, "Sitzung gelesen und Datei gelöscht");
            carol.enable(true);
            await("Launcher-Konto online", () -> carol.online() && carol.linked());
            carol.status(null);
            bob.addFriend("carol");
            await("Anfrage an den Aetheris-Namen", () -> carol.friends.size() == 1);
            carol.accept(bob.uuid());
            await("am Spielnamen erkannt", () -> bob.friend("SpielName") != null && bob.friend("SpielName").name().equals("Carol") && bob.friend("Carol") == null);
            carol.enable(false);
            bob.leaveGroup();
            await("Gruppe verlassen", () -> bob.group == null && !alice.group.has(bob.uuid()));

            server.close();
            await("Server weg → offline", () -> !alice.online() && !bob.online());
            check(alice.looks.isEmpty() && bob.friends.isEmpty(), "Zwischenstände geleert");
            server = new Server(port, db);
            fake[0] = server.fake;
            await("nach Neustart wieder verbunden", () -> alice.online() && bob.online() && bob.friend("Alice") != null);
            bob.remove(bob.friend("Alice").uuid());
            await("Entfernen", () -> alice.friends.isEmpty());
            alice.enable(false);
            bob.enable(false);
            await("sauber getrennt", () -> alice.state() == Online.State.OFF);
            System.out.println("OnlineCheck bestanden");
        } finally {
            server.close();
        }
        System.exit(0);
    }

    private static byte[] png() throws IOException {
        var image = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
