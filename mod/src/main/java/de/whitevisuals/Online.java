package de.whitevisuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Verbindung zum WhiteVisuals-Server (Konto-Prüfung über Mojang, Looks, Freunde, Emotes, Wegpunkte, Inventar).
 * Alles läuft auf einem eigenen Thread; ohne Server, ohne Adresse oder bei Fehlern bleibt die Mod einfach offline.
 * Spieldaten werden nie im Netz-Thread angefasst: Ergebnisse landen in nebenläufigen Feldern oder über die Spiel-Warteschlange.
 * Ohne Minecraft-Klassen, damit testbar (Anmeldung bei Mojang und Spiel-Thread kommen als Funktionen herein).
 */
final class Online {
    /** Meldet die serverId bei Mojang (joinServer); wirft, wenn das Konto nicht geprüft werden kann */
    interface Joiner { void join(String serverId) throws Exception; }

    /** name = Aetheris-Name, game = Name im Spiel (leer, solange er nicht online ist) */
    record Friend(String uuid, String name, String game, String state, boolean online, String server, long skinAt, boolean slim) {}
    /** at = wann gesetzt (Serverzeit beim Abholen, sonst Empfang); label „quick“ = schneller Wegpunkt, sonst Art oder freier Text */
    record Waypoint(String id, String from, String name, int x, int y, int z, String dimension, String server, String label, long at) {
        boolean quick() {
            return label.equals("quick");
        }
    }
    record Item(int slot, String id, int count, int damage) {}
    record Emote(String id, long at) {}
    /** Config in der Cloud; json = {"modules": [...], "settings": {...}} */
    record CloudConfig(String id, String name, String json) {}
    record Member(String uuid, String name, String game, boolean online) {}
    /** Eigene Gruppe: Name, Farbe (#rrggbb), Besitzer, Mitglieder */
    record Group(String id, String name, String color, String owner, List<Member> members) {
        boolean has(String uuid) {
            return members.stream().anyMatch(m -> m.uuid().equals(uuid));
        }
    }
    record Invite(String id, String name, String from) {}
    /** Vom Launcher angemeldetes Aetheris-Konto */
    record Session(String token, String uuid, String name) {}

    enum State { OFF, CONNECTING, ONLINE, OFFLINE, UNVERIFIED }

    private static final long MAX_BACKOFF = 300;

    private final String base;
    private final String name;
    private final Joiner joiner;
    private final Consumer<Runnable> game;
    private final HttpClient http;
    private final ScheduledExecutorService worker;

    private volatile State state = State.OFF;
    private volatile String token, uuid;
    private volatile WebSocket socket;
    private volatile boolean wanted, linked;
    /** Konto aus dem Launcher; ohne (oder wenn abgelaufen) zählt das Minecraft-Konto, geprüft bei Mojang */
    volatile Session session;
    private long backoff = 5;
    private int generation;

    final List<Friend> friends = new CopyOnWriteArrayList<>();
    final List<Waypoint> waypoints = new CopyOnWriteArrayList<>();
    /** uuid (mit Bindestrichen) → veröffentlichter Look */
    final Map<String, Map<String, String>> looks = new ConcurrentHashMap<>();
    final Map<String, Emote> emotes = new ConcurrentHashMap<>();
    final Map<String, List<Item>> inventories = new ConcurrentHashMap<>();
    /** Platz der Haupthand (0–8) je Freund, kommt mit dem Inventar */
    final Map<String, Integer> selectedSlots = new ConcurrentHashMap<>();
    /** Configs des verknüpften Kontos (nach refreshCloud) */
    final List<CloudConfig> cloud = new CopyOnWriteArrayList<>();
    /** Gekaufte Stücke und solche, die andere nicht sehen (nicht gekauft) */
    volatile List<String> locked = List.of();
    /** Wie viele Freunde gerade das eigene Inventar sehen wollen */
    volatile int inventoryWanted;
    /** Jemand hat gerade angefangen zuzuschauen: sofort senden, auch ohne Änderung */
    volatile boolean inventoryDue;
    volatile Group group;
    final List<Invite> invites = new CopyOnWriteArrayList<>();
    /** Gruppen-Chat: [uuid, Name, Text] (Netz-Thread) */
    volatile Consumer<String[]> groupChat = m -> {};
    /** Sprache aus der Gruppe: Sprecher-UUID und µ-law-Daten (Netz-Thread) */
    volatile java.util.function.BiConsumer<String, byte[]> voice = (u, b) -> {};
    /** Alle Sendungen nacheinander: Javas WebSocket erlaubt nur eine gleichzeitig */
    private java.util.concurrent.CompletableFuture<?> outgoing = java.util.concurrent.CompletableFuture.completedFuture(null);
    /** Kurze Meldungen an den Spieler: Textschlüssel und Zusatz */
    volatile Consumer<String[]> notices = n -> {};
    /** Look kam von der Website: auf die eigenen Einstellungen anwenden */
    volatile Consumer<Map<String, String>> webLook = look -> {};
    /** Eigenen Look zum Senden holen (im Spiel-Thread aufgerufen) */
    volatile java.util.function.Supplier<Map<String, String>> ownLook = Map::of;
    private volatile String sentLook = "";
    private volatile String status;

    Online(String base, String name, Joiner joiner, Consumer<Runnable> game) {
        this.base = normalize(base);
        this.name = name;
        this.joiner = joiner;
        this.game = game;
        this.worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "whitevisuals-online");
            thread.setDaemon(true);
            return thread;
        });
        // Gruppe und Wegpunkte jede Minute abgleichen, falls eine Meldung verloren ging
        worker.scheduleWithFixedDelay(() -> {
            if (!online() || group == null) return;
            safely(this::refreshGroup);
            safely(this::refreshWaypoints);
        }, 60, 60, TimeUnit.SECONDS);
        // Cloudflare meldet stille Verbindungen nicht: regelmäßig ein Lebenszeichen, sonst trennt der Server nach 150 s
        worker.scheduleWithFixedDelay(() -> message(object("type", "ping")), 45, 45, TimeUnit.SECONDS);
        // HTTP/1.1: ohne den „Upgrade: h2c“-Kopf, den Java sonst bei http mitschickt (der Server hält ihn für WebSocket)
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(8)).build();
    }

    /** Nur https (oder http auf dem eigenen Rechner zum Testen); sonst keine Verbindung */
    static String normalize(String url) {
        if (url == null) return "";
        String trimmed = url.strip().replaceAll("/+$", "");
        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost();
            if (host == null) return "";
            boolean local = host.equals("localhost") || host.equals("127.0.0.1");
            return "https".equals(uri.getScheme()) || local && "http".equals(uri.getScheme()) ? trimmed : "";
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    /** Adresse: whitevisuals/backend.txt im Spielordner, sonst die in die Mod-Datei gebaute */
    static String address() {
        return address("backend.txt");
    }

    /** Wie address(), aber aus einer anderen Datei, z. B. events.txt für den Event-Feed */
    static String address(String file) {
        try {
            Path own = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve(file);
            if (Files.isRegularFile(own)) return firstLine(Files.readString(own, StandardCharsets.UTF_8));
            try (InputStream built = Online.class.getResourceAsStream("/assets/whitevisuals/" + file)) {
                return built == null ? "" : firstLine(new String(built.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (IOException error) {
            return "";
        }
    }

    static String firstLine(String text) {
        return text.lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).findFirst().orElse("");
    }

    State state() {
        return state;
    }

    boolean online() {
        return state == State.ONLINE;
    }

    boolean linked() {
        return linked;
    }

    boolean configured() {
        return !base.isEmpty();
    }

    String uuid() {
        return uuid;
    }

    /* ---------- Verbinden ---------- */

    /** Ein- oder ausschalten; gefahrlos jeden Tick aufrufbar */
    void enable(boolean on) {
        if (on == wanted || !configured()) return;
        wanted = on;
        run(() -> {
            if (wanted) {
                backoff = 5;
                connect();
            } else {
                disconnect(State.OFF);
            }
        });
    }

    private void run(Task task) {
        worker.execute(() -> safely(task));
    }

    private interface Task { void run() throws Exception; }

    private void safely(Task task) {
        try {
            task.run();
        } catch (Throwable error) { // nichts hier darf das Spiel erreichen
            System.err.println("WhiteVisuals online: " + error.getClass().getSimpleName() + ": " + error.getMessage());
        }
    }

    private void connect() {
        if (!wanted) return;
        int attempt = ++generation;
        state = State.CONNECTING;
        try {
            Session own = session;
            if (own == null) {
                JsonObject challenge = send("POST", "/api/mc/challenge", object("name", name), false);
                String serverId = challenge.get("serverId").getAsString();
                if (!serverId.matches("[0-9a-f]{16,40}")) throw new IOException("ungültige serverId");
                try {
                    joiner.join(serverId);
                } catch (Exception error) {
                    // Konto lässt sich bei Mojang nicht prüfen (z. B. ohne Microsoft-Konto): nicht dauernd wiederholen
                    disconnect(State.UNVERIFIED);
                    return;
                }
                JsonObject verified = send("POST", "/api/mc/verify", object("name", name, "serverId", serverId), false);
                own = new Session(verified.get("token").getAsString(), verified.get("uuid").getAsString(), name);
            }
            token = own.token();
            uuid = own.uuid();
            WebSocket opened = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8))
                .buildAsync(URI.create("ws" + base.substring(4) + "/ws"), new Listener(attempt)).get(12, TimeUnit.SECONDS);
            socket = opened;
            JsonObject auth = object("type", "auth", "token", token);
            opened.sendText(auth.toString(), true).get(8, TimeUnit.SECONDS);
        } catch (Throwable error) {
            retry(attempt);
        }
    }

    private void retry(int attempt) {
        if (attempt != generation || !wanted) return;
        disconnect(State.OFFLINE);
        long delay = backoff;
        backoff = Math.min(MAX_BACKOFF, backoff * 2);
        worker.schedule(() -> safely(this::connect), delay, TimeUnit.SECONDS);
    }

    private void disconnect(State next) {
        generation++;
        WebSocket old = socket;
        socket = null;
        token = null;
        state = next;
        sentLook = "";
        looks.clear();
        emotes.clear();
        inventories.clear();
        selectedSlots.clear();
        friends.clear();
        invites.clear();
        // kurzer Abbruch: Gruppe und Wegpunkte bleiben sichtbar, nach dem Verbinden gleicht refreshWaypoints ab
        if (next != State.OFFLINE) {
            group = null;
            waypoints.clear();
        }
        inventoryWanted = 0;
        if (old != null) old.abort();
    }

    private final class Listener implements WebSocket.Listener {
        private final int attempt;
        private final StringBuilder buffer = new StringBuilder();

        Listener(int attempt) {
            this.attempt = attempt;
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            if (buffer.length() < 65536) buffer.append(data);
            if (last) {
                String text = buffer.toString();
                buffer.setLength(0);
                run(() -> {
                    if (attempt == generation) receive(JsonParser.parseString(text).getAsJsonObject());
                });
            }
            ws.request(1);
            return null;
        }

        private final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();

        /** Sprache: 36 Zeichen Sprecher-UUID, dann µ-law */
        @Override
        public CompletionStage<?> onBinary(WebSocket ws, java.nio.ByteBuffer data, boolean last) {
            if (bytes.size() < 8192) {
                byte[] chunk = new byte[data.remaining()];
                data.get(chunk);
                bytes.writeBytes(chunk);
            }
            if (last) {
                byte[] all = bytes.toByteArray();
                bytes.reset();
                if (attempt == generation && all.length > 36) voice.accept(new String(all, 0, 36, StandardCharsets.ISO_8859_1), java.util.Arrays.copyOfRange(all, 36, all.length));
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            run(() -> {
                if (ws != socket) return;
                if (code == 4001) session = null; // Sitzung vom Launcher abgelaufen oder Konto gelöscht
                if (code == 4000) backoff = MAX_BACKOFF; // dasselbe Konto spielt woanders: nicht ständig gegenseitig verdrängen
                retry(generation);
            });
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            run(() -> { if (ws == socket) retry(generation); });
        }
    }

    private void receive(JsonObject m) throws Exception {
        if (token == null) return;
        switch (text(m, "type")) {
            case "ready" -> {
                state = State.ONLINE;
                backoff = 5;
                status = null;
                JsonObject me = send("GET", "/api/mc/me", null, true);
                applyOwn(me);
                // Hat die Website zuletzt geändert, gilt ihr Look; sonst senden wir den eigenen
                if ("web".equals(text(me, "lookBy"))) {
                    Map<String, String> look = map(me.getAsJsonObject("look"));
                    game.accept(() -> webLook.accept(look));
                }
                // einzeln: scheitert eins, kommen die anderen trotzdem
                run(this::refreshFriends);
                run(this::refreshGroup);
                run(this::refreshWaypoints);
            }
            case "group-changed" -> refreshGroup();
            case "group-invite" -> {
                refreshGroup();
                notices.accept(new String[] {"whitevisuals.group.invited", text(m, "name")});
            }
            case "group-chat" -> groupChat.accept(new String[] {text(m, "uuid"), text(m, "name"), text(m, "text")});
            case "friends-changed" -> refreshFriends();
            case "owned-changed" -> applyOwn(send("GET", "/api/mc/me", null, true)); // Kauf auf der Website: sofort im Spiel
            case "presence" -> refreshFriends();
            case "waypoint" -> {
                Waypoint point = waypoint(m);
                waypoints.removeIf(w -> w.id().equals(point.id()));
                waypoints.add(point);
                if (!point.quick()) notices.accept(new String[] {"whitevisuals.online.waypoint", point.name()}); // Pings ohne Chat-Hinweis
            }
            case "profile" -> looks.put(text(m, "uuid"), map(m.getAsJsonObject("look")));
            case "emote" -> {
                if (m.get("id").isJsonNull()) emotes.remove(text(m, "uuid"));
                else emotes.put(text(m, "uuid"), new Emote(text(m, "id"), System.currentTimeMillis()));
            }
            case "inventory" -> {
                List<Item> items = new ArrayList<>();
                for (JsonElement e : m.getAsJsonArray("items")) {
                    JsonObject i = e.getAsJsonObject();
                    items.add(new Item(i.get("slot").getAsInt(), text(i, "id"), i.get("count").getAsInt(), i.get("damage").getAsInt()));
                }
                inventories.put(text(m, "uuid"), List.copyOf(items));
                selectedSlots.put(text(m, "uuid"), m.has("selected") ? m.get("selected").getAsInt() : 0);
            }
            case "inv-wanted" -> {
                inventoryWanted = m.get("count").getAsInt();
                inventoryDue = inventoryWanted > 0;
            }
            case "web-look" -> {
                Map<String, String> look = map(m.getAsJsonObject("look"));
                sentLook = "";
                game.accept(() -> webLook.accept(look));
            }
            default -> { }
        }
    }

    /** Vom Launcher beim Start hingelegtes Konto (session.json): lesen und sofort löschen, das Token bleibt nur im Speicher; null = keins */
    static Session readSession(Path file) {
        try {
            if (!Files.isRegularFile(file)) return null;
            JsonObject saved = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            Session read = new Session(text(saved, "token"), UUID.fromString(text(saved, "uuid")).toString(), text(saved, "name"));
            return read.token().isEmpty() ? null : read;
        } catch (IOException | RuntimeException broken) {
            return null;
        } finally {
            try {
                Files.deleteIfExists(file);
            } catch (IOException locked) {
                // wird beim nächsten Start vom Launcher überschrieben
            }
        }
    }

    private void applyOwn(JsonObject me) {
        linked = me.get("linked").getAsBoolean();
        if (me.has("owned") && me.get("owned").isJsonArray()) {
            List<String> ids = new ArrayList<>();
            for (JsonElement e : me.getAsJsonArray("owned")) ids.add(e.getAsString());
            if (linked) Owned.set(ids);
        }
        List<String> next = new ArrayList<>();
        for (JsonElement e : me.getAsJsonArray("locked")) next.add(e.getAsString());
        locked = List.copyOf(next);
    }

    /* ---------- HTTP ---------- */

    private static final class Refused extends IOException {
        final String code;

        Refused(int status, String code) {
            super("HTTP " + status + " " + code);
            this.code = code;
        }
    }

    private HttpRequest.Builder request(String path, boolean auth) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(12)).header("User-Agent", "whitevisuals-mod");
        if (auth && token != null) builder.header("Authorization", "Bearer " + token);
        return builder;
    }

    private JsonObject send(String method, String path, JsonObject body, boolean auth) throws IOException, InterruptedException {
        HttpRequest.Builder builder = request(path, auth);
        if (body != null) builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
        else builder.method(method, HttpRequest.BodyPublishers.noBody());
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        JsonObject result;
        try {
            result = JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (RuntimeException error) {
            throw new IOException("keine gültige Antwort (HTTP " + response.statusCode() + ")");
        }
        if (response.statusCode() >= 300) throw new Refused(response.statusCode(), result.has("error") ? result.get("error").getAsString() : "error");
        return result;
    }

    /** Anfrage aus der Oberfläche: Ergebnis als Meldung („whitevisuals.online.error.<code>“ bei Ablehnung) */
    private void action(Task task) {
        run(() -> {
            if (!online()) {
                notices.accept(new String[] {"whitevisuals.online.offline", ""});
                return;
            }
            try {
                task.run();
            } catch (Refused refused) {
                if (refused.code.equals("unauthorized")) retry(generation); // Anmeldung abgelaufen: neu verbinden
                notices.accept(new String[] {"whitevisuals.online.error." + refused.code.replaceAll("[^a-z_]", ""), ""});
            } catch (IOException error) {
                notices.accept(new String[] {"whitevisuals.online.offline", ""});
            }
        });
    }

    /* ---------- Freunde ---------- */

    private void refreshFriends() throws IOException, InterruptedException {
        readFriends(send("GET", "/api/mc/friends", null, true));
    }

    private void readFriends(JsonObject result) {
        List<Friend> next = new ArrayList<>();
        int incoming = 0;
        for (JsonElement e : result.getAsJsonArray("friends")) {
            JsonObject f = e.getAsJsonObject();
            JsonObject skin = f.has("skin") && f.get("skin").isJsonObject() ? f.getAsJsonObject("skin") : null;
            next.add(new Friend(text(f, "uuid"), text(f, "name"), text(f, "game"), text(f, "state"), f.get("online").getAsBoolean(), text(f, "server"),
                skin == null ? 0 : skin.get("at").getAsLong(), skin != null && "slim".equals(text(skin, "model"))));
            if (text(f, "state").equals("incoming")) incoming++;
        }
        boolean fresh = incoming > friends.stream().filter(f -> f.state().equals("incoming")).count();
        friends.clear();
        friends.addAll(next);
        if (fresh) notices.accept(new String[] {"whitevisuals.online.request", ""});
    }

    void addFriend(String friendName) {
        action(() -> {
            readFriends(send("POST", "/api/mc/friends/request", object("name", friendName), true));
            notices.accept(new String[] {"whitevisuals.online.sent", friendName});
        });
    }

    void accept(String friend) {
        action(() -> readFriends(send("POST", "/api/mc/friends/accept", object("uuid", friend), true)));
    }

    void remove(String friend) {
        action(() -> readFriends(send("DELETE", "/api/mc/friends/" + safe(friend), null, true)));
    }

    private static String safe(String id) {
        return id.replaceAll("[^0-9a-fA-F-]", "");
    }

    /** Bekannter Freund mit diesem Namen im Spiel (offline: Aetheris-Name) oder null */
    Friend friend(String player) {
        for (Friend f : friends) if ((f.game().isEmpty() ? f.name() : f.game()).equalsIgnoreCase(player)) return f;
        return null;
    }

    void watchInventory(String friend, boolean on) {
        message(object("type", "inv-watch", "uuid", friend, "on", on));
    }

    void sendInventory(List<Item> items, int selected) {
        JsonArray array = new JsonArray();
        for (Item item : items) array.add(object("slot", item.slot(), "id", item.id(), "count", item.count(), "damage", item.damage()));
        message(object("type", "inventory", "items", array, "selected", selected));
    }

    /* ---------- Wegpunkte ---------- */

    private static Waypoint waypoint(JsonObject w) {
        return new Waypoint(text(w, "id"), text(w, "from"), text(w, "name"), w.get("x").getAsInt(), w.get("y").getAsInt(), w.get("z").getAsInt(),
            text(w, "dimension"), text(w, "server"), text(w, "label"), w.has("created") ? w.get("created").getAsLong() : System.currentTimeMillis());
    }

    /** Verworfene Punkte: ein Abgleich, der gerade läuft, bringt sie nicht zurück */
    private final java.util.Set<String> dismissed = ConcurrentHashMap.newKeySet();

    void refreshWaypoints() throws IOException, InterruptedException {
        List<Waypoint> next = new ArrayList<>();
        for (JsonElement e : send("GET", "/api/mc/waypoints", null, true).getAsJsonArray("waypoints")) next.add(waypoint(e.getAsJsonObject()));
        next.removeIf(w -> dismissed.contains(w.id()));
        waypoints.removeIf(w -> !w.quick() && next.stream().noneMatch(n -> n.id().equals(w.id()))); // schnelle laufen von selbst ab
        next.removeIf(n -> waypoints.stream().anyMatch(w -> w.id().equals(n.id())));
        waypoints.addAll(next);
        next.removeIf(Waypoint::quick);
        if (!next.isEmpty()) notices.accept(new String[] {"whitevisuals.online.waypoint", next.get(next.size() - 1).name()});
    }

    void share(String to, int x, int y, int z, String dimension, String server, String label) {
        share(to, x, y, z, dimension, server, label, true);
    }

    /** notice = Hinweis „geteilt“ im Chat (beim automatischen Teilen jedes Wegpunkts aus) */
    void share(String to, int x, int y, int z, String dimension, String server, String label, boolean notice) {
        action(() -> {
            send("POST", "/api/mc/waypoints", object("to", to, "x", x, "y", y, "z", z, "dimension", dimension, "server", server, "label", label), true);
            if (notice) notices.accept(new String[] {"whitevisuals.online.shared", ""});
        });
    }

    /** Aus dem Posteingang entfernen (angenommen oder verworfen) */
    void dismiss(Waypoint point) {
        dismissed.add(point.id());
        waypoints.remove(point);
        action(() -> send("DELETE", "/api/mc/waypoints/" + point.id().replaceAll("[^0-9a-f]", ""), null, true));
    }

    /* ---------- Look, Skin, Konto ---------- */

    /** Eigenen Look senden, wenn er sich geändert hat (aus dem Spiel-Thread aufrufen) */
    void publishLook() {
        if (!online()) return;
        Map<String, String> look = new LinkedHashMap<>(ownLook.get());
        JsonObject json = new JsonObject();
        look.forEach(json::addProperty);
        String text = json.toString();
        if (text.equals(sentLook)) return;
        sentLook = text;
        run(() -> {
            if (online()) applyOwn(send("PUT", "/api/mc/profile", object("look", json), true));
        });
    }

    /** Eigenen Skin (PNG-Datei) hochladen oder entfernen (null); nur Freunde sehen ihn */
    void skin(byte[] png, boolean slim) {
        action(() -> {
            if (png == null) send("DELETE", "/api/mc/skin", null, true);
            else send("PUT", "/api/mc/skin", object("png", Base64.getEncoder().encodeToString(png), "model", slim ? "slim" : "classic"), true);
        });
    }

    /** Skin eines Freundes laden; Ergebnis im Netz-Thread */
    void friendSkin(String friend, Consumer<byte[]> result) {
        run(() -> {
            if (!online()) return;
            HttpResponse<byte[]> response = http.send(request("/api/players/" + safe(friend) + "/skin", true).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200 && response.body().length <= 32768) result.accept(response.body());
        });
    }

    void link(String code) {
        action(() -> {
            applyOwn(send("POST", "/api/mc/link", object("code", code), true));
            sentLook = "";
            notices.accept(new String[] {"whitevisuals.online.linked", ""});
        });
    }

    /* ---------- Cloud-Configs (braucht ein verknüpftes Konto mit Tarif) ---------- */

    private void readCloud(JsonObject result) {
        List<CloudConfig> next = new ArrayList<>();
        for (JsonElement e : result.getAsJsonArray("configs")) {
            JsonObject c = e.getAsJsonObject();
            JsonObject data = new JsonObject();
            data.add("modules", c.has("modules") ? c.get("modules") : new JsonArray());
            if (c.has("settings") && c.get("settings").isJsonObject()) data.add("settings", c.get("settings"));
            next.add(new CloudConfig(text(c, "id"), text(c, "name"), data.toString()));
        }
        cloud.clear();
        cloud.addAll(next);
    }

    void refreshCloud() {
        action(() -> readCloud(send("GET", "/api/mc/configs", null, true)));
    }

    /** Lokale Config (JSON-Text wie in whitevisuals/configs) unter diesem Namen in die Cloud legen */
    void uploadConfig(String name, String json) {
        action(() -> {
            JsonObject local = JsonParser.parseString(json).getAsJsonObject();
            JsonObject body = object("name", name);
            body.add("modules", local.has("modules") ? local.get("modules") : new JsonArray());
            if (local.has("settings") && local.get("settings").isJsonObject()) body.add("settings", local.get("settings"));
            readCloud(send("POST", "/api/mc/configs", body, true));
            notices.accept(new String[] {"whitevisuals.cloud.uploaded", name});
        });
    }

    void deleteCloud(String id) {
        action(() -> readCloud(send("DELETE", "/api/mc/configs/" + safe(id), null, true)));
    }

    /** Code zum Teilen; Ergebnis im Spiel-Thread */
    void shareCloud(String id, Consumer<String> result) {
        action(() -> {
            String code = text(send("POST", "/api/mc/configs/" + safe(id) + "/share", new JsonObject(), true), "code");
            game.accept(() -> result.accept(code));
        });
    }

    /** Geteilten Config per Code holen; name und JSON-Text im Spiel-Thread */
    void fetchShared(String code, java.util.function.BiConsumer<String, String> result) {
        String clean = code.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        action(() -> {
            JsonObject config = send("GET", "/api/mc/configs/shared/" + clean, null, true).getAsJsonObject("config");
            String name = text(config, "name");
            config.remove("name");
            game.accept(() -> result.accept(name, config.toString()));
        });
    }

    /* ---------- Echtzeit ---------- */

    private void message(JsonObject message) {
        String text = message.toString();
        push(open -> open.sendText(text, true));
    }

    /** Hinten an die Sende-Kette; ein Fehler bricht die Kette nicht ab */
    private synchronized void push(java.util.function.Function<WebSocket, CompletionStage<?>> send) {
        outgoing = outgoing.handle((r, e) -> null).thenCompose(x -> {
            WebSocket open = socket;
            return open != null && online() ? send.apply(open).toCompletableFuture() : java.util.concurrent.CompletableFuture.completedFuture(null);
        });
    }

    /** Ein Sprachpaket an die Gruppe; zu viele wartende werden verworfen statt nachzuhinken */
    void sendVoice(byte[] frame) {
        if (group == null || !online() || pendingVoice.get() > 3) return;
        pendingVoice.incrementAndGet();
        java.nio.ByteBuffer data = java.nio.ByteBuffer.wrap(frame);
        push(open -> open.sendBinary(data, true).whenComplete((r, e) -> pendingVoice.decrementAndGet()));
    }

    private final java.util.concurrent.atomic.AtomicInteger pendingVoice = new java.util.concurrent.atomic.AtomicInteger();

    /* ---------- Gruppe ---------- */

    private void refreshGroup() throws IOException, InterruptedException {
        readGroup(send("GET", "/api/mc/group", null, true));
    }

    private void readGroup(JsonObject result) {
        JsonElement g = result.get("group");
        if (g == null || g.isJsonNull()) {
            group = null;
        } else {
            JsonObject o = g.getAsJsonObject();
            List<Member> members = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("members")) {
                JsonObject m = e.getAsJsonObject();
                members.add(new Member(text(m, "uuid"), text(m, "name"), text(m, "game"), m.get("online").getAsBoolean()));
            }
            group = new Group(text(o, "id"), text(o, "name"), text(o, "color"), text(o, "owner"), List.copyOf(members));
        }
        // Wegpunkte und Inventare gibt es nur untereinander in der Gruppe
        Group own = group;
        waypoints.removeIf(w -> own == null || !own.has(w.from()));
        inventories.keySet().removeIf(id -> own == null || !own.has(id));
        List<Invite> next = new ArrayList<>();
        for (JsonElement e : result.getAsJsonArray("invites")) {
            JsonObject i = e.getAsJsonObject();
            next.add(new Invite(text(i, "id"), text(i, "name"), text(i, "from")));
        }
        invites.clear();
        invites.addAll(next);
    }

    void createGroup(String groupName, String color) {
        action(() -> readGroup(send("POST", "/api/mc/group", object("name", groupName, "color", color), true)));
    }

    void inviteToGroup(String friend) {
        action(() -> {
            readGroup(send("POST", "/api/mc/group/invite", object("uuid", friend), true));
            notices.accept(new String[] {"whitevisuals.group.sent", ""});
        });
    }

    void joinGroup(String id) {
        action(() -> readGroup(send("POST", "/api/mc/group/join", object("id", id), true)));
    }

    void declineGroup(String id) {
        action(() -> readGroup(send("DELETE", "/api/mc/group/invite/" + id.replaceAll("[^0-9a-f]", ""), null, true)));
    }

    void leaveGroup() {
        action(() -> readGroup(send("POST", "/api/mc/group/leave", new JsonObject(), true)));
    }

    void groupChat(String text) {
        if (group != null) message(object("type", "group-chat", "text", text));
    }

    /** Gruppenmitglied mit diesem Namen (für Looks und Leuchten auch ohne direkte Freundschaft) */
    Member groupMember(String memberName) {
        Group g = group;
        if (g != null) for (Member m : g.members()) if ((m.game().isEmpty() ? m.name() : m.game()).equalsIgnoreCase(memberName)) return m;
        return null;
    }

    /** Server, auf dem man spielt, an Freunde (null = nicht teilen); nur bei Änderung */
    void status(String server) {
        String next = server == null ? "" : server;
        if (!online() || next.equals(status)) return;
        status = next;
        message(object("type", "status", "server", server, "game", name));
    }

    /** Sichtbare Spieler: Looks abrufen und Änderungen/Emotes abonnieren */
    void watch(List<UUID> players) {
        if (!online()) return;
        JsonArray ids = new JsonArray();
        List<String> missing = new ArrayList<>();
        for (UUID id : players) {
            ids.add(id.toString());
            if (!looks.containsKey(id.toString())) missing.add(id.toString());
        }
        message(object("type", "watch", "uuids", ids));
        looks.keySet().removeIf(id -> players.stream().noneMatch(p -> p.toString().equals(id)));
        if (missing.isEmpty()) return;
        run(() -> {
            JsonObject result = send("GET", "/api/players?uuids=" + String.join(",", missing), null, true);
            for (String id : missing) looks.put(id, Map.of()); // Spieler ohne WhiteVisuals nicht erneut fragen
            for (JsonElement e : result.getAsJsonArray("players")) {
                JsonObject player = e.getAsJsonObject();
                looks.put(text(player, "uuid"), map(player.getAsJsonObject("look")));
            }
        });
    }

    /** Leer gemerkte Looks (Spieler nutzte WhiteVisuals noch nicht) erneut abfragen */
    void forgetEmpty(List<UUID> players) {
        for (UUID id : players) {
            Map<String, String> look = looks.get(id.toString());
            if (look != null && look.isEmpty()) looks.remove(id.toString());
        }
    }

    void emote(String id) {
        JsonObject message = new JsonObject();
        message.addProperty("type", "emote");
        if (id == null) message.add("id", com.google.gson.JsonNull.INSTANCE);
        else message.addProperty("id", id);
        message(message);
    }

    /* ---------- JSON ---------- */

    static JsonObject object(Object... pairs) {
        JsonObject result = new JsonObject();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value == null) result.add(key, com.google.gson.JsonNull.INSTANCE);
            else if (value instanceof Number number) result.addProperty(key, number);
            else if (value instanceof Boolean flag) result.addProperty(key, flag);
            else if (value instanceof JsonElement element) result.add(key, element);
            else result.addProperty(key, value.toString());
        }
        return result;
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static Map<String, String> map(JsonObject object) {
        Map<String, String> result = new LinkedHashMap<>();
        if (object != null) for (var entry : object.entrySet()) if (entry.getValue().isJsonPrimitive()) result.put(entry.getKey(), entry.getValue().getAsString());
        return result;
    }
}
