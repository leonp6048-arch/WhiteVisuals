package de.whitevisuals;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

/** Minecraft-Seite der Online-Funktionen: Anmeldung, pro Tick senden und abrufen, Looks und Skins anderer anwenden */
public final class OnlineClient {
    /** Look-Slot der Website ↔ Modul und Einstellung der Mod */
    private static final String[][] SLOTS = {
        {"cape", "cape", "cape.design"}, {"hat", "headwear", "headwear.design"}, {"wings", "wings", "wings.design"},
        {"item", "helditem", "helditem.design"}, {"back", "backpack", "backpack.design"}, {"mood", "mood", "mood.design"},
    };

    static Online online;
    private static Settings settings;
    private static int ticks;
    private static List<UUID> watched = List.of();
    private static String sentInventory = "";
    private static final Map<String, RemoteSkin> SKINS = new ConcurrentHashMap<>();

    private record RemoteSkin(long at, AssetInfo.TextureAsset texture) {}

    private OnlineClient() {}

    static void init(Settings own) {
        settings = own;
        MinecraftClient client = MinecraftClient.getInstance();
        var session = client.getSession();
        online = new Online(Online.address(), session.getUsername(), serverId -> {
            // Nur Mojang bekommt das Zugriffstoken: dieselbe Prüfung wie beim Betreten eines Servers
            client.getApiServices().sessionService().joinServer(session.getUuidOrNull(), session.getAccessToken(), serverId);
        }, client::execute);
        online.ownLook = () -> ownLook(settings);
        online.webLook = OnlineClient::applyWebLook;
        var folder = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("whitevisuals");
        online.session = Online.readSession(folder.resolve("session.json"));
        if (online.session != null) welcome(folder.resolve("account.txt"), online.session.uuid());
        online.notices = notice -> client.execute(() -> Notices.online(notice[0], notice[1]));
        online.voice = Voice::receive;
        online.groupChat = message -> client.execute(() -> showGroupChat(client, message));
    }

    /** Mit einem Konto aus dem Launcher zum ersten Mal hier: Online, Freunde und Gruppe einschalten; danach gelten die Schalter im Menü */
    private static void welcome(java.nio.file.Path file, String account) {
        try {
            if (Files.isRegularFile(file) && Files.readString(file).strip().equals(account)) return;
            for (String module : new String[] {"online", "friends", "group"}) set(module, true);
            settings.save();
            Files.createDirectories(file.getParent());
            Files.writeString(file, account);
        } catch (IOException error) {
            // dann beim nächsten Start noch einmal
        }
    }

    /* ---------- Gruppe: Chat ---------- */

    /** Eingehende Gruppen-Nachricht im Chat, in der Farbe der Gruppe */
    private static void showGroupChat(MinecraftClient client, String[] message) {
        Online.Group group = online == null ? null : online.group;
        if (group == null || !settings.enabled("group") || !settings.on("group.chat") || client.inGameHud == null) return;
        log(groupLine(group, message[1], message[2]));
        client.inGameHud.getChatHud().addMessage(LOG.getLast());
    }

    private static final java.util.LinkedList<Text> LOG = new java.util.LinkedList<>();

    private static void log(Text line) {
        LOG.add(line);
        if (LOG.size() > 20) LOG.removeFirst();
    }

    /** Letzte Gruppen-Nachrichten für das Gruppen-Menü (Spiel-Thread) */
    static List<Text> groupLog() {
        return List.copyOf(LOG);
    }

    private static Text groupLine(Online.Group group, String name, String text) {
        int color = 0x4DFF88;
        try {
            color = Integer.parseInt(group.color().substring(1), 16);
        } catch (RuntimeException keep) {
            // Standardfarbe
        }
        return Text.literal("[" + group.name() + "] ").withColor(color).append(Text.literal(name + ": ").withColor(0xE8E8EE)).append(Text.literal(text).withColor(0xFFFFFF));
    }

    /** Chat-Eingabe mit # am Anfang geht an die Gruppe statt an den Server; true = erledigt */
    static boolean sendGroupChat(MinecraftClient client, String message) {
        Online.Group group = online == null || !online.online() ? null : online.group;
        if (group == null || !settings.enabled("group") || !settings.on("group.chat") || !message.startsWith("#") || message.length() < 2) return false;
        String text = message.substring(1).strip();
        online.groupChat(text);
        log(groupLine(group, me(group), text));
        client.inGameHud.getChatHud().addMessage(LOG.getLast());
        return true;
    }

    private static String me(Online.Group group) {
        for (Online.Member member : group.members()) if (member.uuid().equals(online.uuid())) return member.name();
        return MinecraftClient.getInstance().getSession().getUsername();
    }

    /* ---------- Freunde und Gruppe: wer ist wer ---------- */

    /**
     * Konto hinter einem Spieler: bei Freunden und Gruppenmitgliedern über den Namen (auch auf Servern ohne Mojang-Prüfung,
     * wo die UUID eine andere ist), sonst die UUID im Spiel
     */
    static UUID account(PlayerEntity player) {
        if (online != null) {
            String name = player.getGameProfile().name();
            Online.Friend friend = online.friend(name);
            String id = friend != null && friend.state().equals("accepted") ? friend.uuid() : null;
            if (id == null && online.groupMember(name) != null) id = online.groupMember(name).uuid();
            if (id != null) {
                try {
                    return UUID.fromString(id);
                } catch (IllegalArgumentException odd) {
                    // dann die im Spiel
                }
            }
        }
        return player.getUuid();
    }

    static boolean close(PlayerEntity player) {
        return online != null && account(player) != player.getUuid();
    }

    static void tick(MinecraftClient client) {
        if (online == null) return;
        online.enable(settings.enabled("online"));
        if (!online.online()) return;
        ticks++;
        if (ticks % 20 == 0) {
            online.publishLook();
            var server = client.getCurrentServerEntry();
            online.status(settings.on("online.presence") && server != null && client.world != null ? server.address : null);
        }
        if (ticks % 40 == 5) {
            if (Skins.stamp() != sentSkin) { // im Launcher geändert (oder erstes Mal in dieser Sitzung)
                sentSkin = Skins.stamp();
                uploadSkin(sentSkin < 0);
            }
            List<UUID> visible = new ArrayList<>();
            if (client.world != null && (settings.on("online.cosmetics") || settings.on("online.friendlooks"))) {
                for (PlayerEntity player : client.world.getPlayers()) {
                    if (player == client.player || visible.size() >= 100) continue;
                    boolean friend = close(player);
                    // NPCs haben andere UUIDs; Freunde und Gruppe über ihren Namen auch auf Servern ohne Mojang-Prüfung
                    if (friend ? settings.on("online.friendlooks") : settings.on("online.cosmetics") && player.getUuid().version() == 4) visible.add(account(player));
                }
            }
            if (ticks % 600 == 5) online.forgetEmpty(visible); // Freunde, die WhiteVisuals inzwischen nutzen
            if (!visible.equals(watched) || ticks % 600 == 5) {
                watched = visible;
                online.watch(visible);
            }
        }
        if (ticks % 20 == 10) {
            // geteilte Pings laufen wie eigene nach wenigen Sekunden ab und verschwinden auch beim Server
            long clock = System.currentTimeMillis();
            for (Online.Waypoint point : online.waypoints) if (point.quick() && clock - point.at() > Waypoints.QUICK_MS) online.dismiss(point);
            // Inventar nur senden, wenn eingeschaltet, jemand aus der Gruppe zuschaut und sich etwas geändert hat
            // auf gesperrten (strengen) Servern wird auch das Inventar nicht geteilt
            if (online.inventoryWanted > 0 && settings.on("online.inventory") && client.player != null) {
                List<Online.Item> items = inventory(client);
                int selected = client.player.getInventory().getSelectedSlot();
                String now = items.toString() + selected;
                if (!now.equals(sentInventory) || online.inventoryDue) {
                    online.inventoryDue = false;
                    sentInventory = now;
                    online.sendInventory(items, selected);
                }
            } else {
                sentInventory = "";
            }
            // Inventar der Gruppe nur abonnieren, solange die Karte im Esc-Menü offen ist
            boolean looking = client.currentScreen instanceof GameMenuScreen && settings.enabled("friends") && settings.on("friends.panel");
            Online.Group group = online.group;
            if (group == null) watching.clear();
            else for (Online.Member member : group.members()) {
                if (member.uuid().equals(online.uuid())) continue;
                boolean want = looking && member.online();
                // alle 10 s erneut anmelden: nach einer Wiederverbindung kennt der Server das Zuschauen sonst nicht mehr
                if (want != watching.contains(member.uuid()) || want && ticks % 200 == 10) {
                    online.watchInventory(member.uuid(), want);
                    if (want) watching.add(member.uuid());
                    else watching.remove(member.uuid());
                }
            }
        }
    }

    /** In einer Gruppe: deren Wegpunkte erscheinen auch ohne das Wegpunkte-Modul */
    static boolean grouped() {
        return online != null && online.group != null;
    }

    /** Wegpunkte der Gruppe, die hier gelten: gleiche Dimension und gleicher Server (für Zeichen in der Welt und Pfeile) */
    static List<Online.Waypoint> groupPoints(MinecraftClient client) {
        if (online == null || online.waypoints.isEmpty() || client.world == null || !settings.on("waypoints.friends")) return List.of();
        String dimension = client.world.getRegistryKey().getValue().toString();
        var server = client.getCurrentServerEntry();
        long now = System.currentTimeMillis();
        List<Online.Waypoint> here = new ArrayList<>();
        for (Online.Waypoint point : online.waypoints) {
            if (!point.dimension().equals(dimension) || point.quick() && now - point.at() > Waypoints.QUICK_MS) continue;
            if (sameServer(server == null ? "" : server.address, point.server()) || server != null && inTab(client, point.from())) here.add(point);
        }
        return here;
    }

    /** Steht das Gruppenmitglied in der Spielerliste, ist es derselbe Server, egal über welche Adresse */
    private static boolean inTab(MinecraftClient client, String uuid) {
        Online.Group group = online.group;
        if (group == null || client.getNetworkHandler() == null) return false;
        for (Online.Member member : group.members())
            if (member.uuid().equals(uuid)) return client.getNetworkHandler().getPlayerListEntry(member.game().isEmpty() ? member.name() : member.game()) != null;
        return false;
    }

    /** Leere Adresse = nicht mitgeschickt, gilt überall. mc.funtime.su, funtime.su:25565 und play.funtime.me sind derselbe Server */
    static boolean sameServer(String here, String shared) {
        return shared.isEmpty() || !here.isEmpty() && site(here).equals(site(shared));
    }

    // shortcut: Hoster mit vielen Servern unter einem Namen (a.aternos.me, b.aternos.me) gelten als einer, trennen, wenn das stört
    private static String site(String address) {
        String host = address.toLowerCase(java.util.Locale.ROOT).strip().replaceFirst(":\\d+$", "").replaceFirst("\\.$", "");
        String[] parts = host.split("\\.");
        return parts.length < 2 || host.matches("[\\d.]+") ? host : parts[parts.length - 2];
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        if (!sameServer("funtime.su", "mc.funtime.su:25565") || !sameServer("play.FunTime.me.", "funtime.su") || !sameServer("", "") || !sameServer("a.b", "")
            || sameServer("funtime.su", "reallyworld.ru") || sameServer("", "funtime.su") || sameServer("1.2.3.4", "9.2.3.5") || !sameServer("1.2.3.4:25565", "1.2.3.4"))
            throw new IllegalStateException("Gruppen-Wegpunkte: Server");
    }

    private static final java.util.Set<String> watching = new java.util.HashSet<>();

    /** Gesetzten Wegpunkt mit der Gruppe teilen (Wegpunkte → Teilen mit); label „quick“ oder die Art */
    static void shareWaypoint(MinecraftClient client, net.minecraft.util.math.Vec3d at, String label) {
        if (!settings.get("waypoints.share").equals("off")) shareWaypoint(client, at, label, false);
    }

    /** Von Hand geteilt: mit Hinweis im Spiel; Serveradresse nur mit „Server mit Freunden teilen“ */
    static void shareWaypoint(MinecraftClient client, net.minecraft.util.math.Vec3d at, String label, boolean notice) {
        if (online == null || !online.online() || online.group == null || client.world == null) return;
        var server = client.getCurrentServerEntry();
        String address = server != null && settings.on("online.presence") ? server.address : "";
        online.share("group", (int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z), client.world.getRegistryKey().getValue().toString(), address, label, notice);
    }

    private static List<Online.Item> inventory(MinecraftClient client) {
        List<Online.Item> items = new ArrayList<>();
        var inventory = client.player.getInventory();
        for (int slot = 0; slot < Math.min(41, inventory.size()); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty()) items.add(new Online.Item(slot, Registries.ITEM.getId(stack.getItem()).toString(), Math.min(99, stack.getCount()), Math.min(100000, stack.getDamage())));
        }
        return items;
    }

    /** Gegenstand aus der Übertragung; unbekannte werden leer */
    static ItemStack stack(Online.Item item) {
        Identifier id = Identifier.tryParse(item.id());
        if (id == null || !Registries.ITEM.containsId(id)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(Registries.ITEM.get(id), item.count());
        if (stack.isDamageable()) stack.setDamage(Math.min(item.damage(), stack.getMaxDamage() - 1));
        return stack;
    }

    /* ---------- Look ---------- */

    static Map<String, String> ownLook(Settings settings) {
        Map<String, String> look = new LinkedHashMap<>();
        for (String[] slot : SLOTS) {
            String id = settings.enabled(slot[1]) ? settings.get(slot[2]) : "none";
            if (slot[0].equals("cape") && id.equals("cape_mono")) id = "mono";
            look.put(slot[0], id);
        }
        // China-Hut der Website: Modul „hat“, wenn keine andere Kopfbedeckung getragen wird
        if (look.get("hat").equals("none") && settings.enabled("hat")) look.put("hat", "cone");
        return look;
    }

    /** Auf der Website geänderter Look: Module und Designs übernehmen; unbekannte Werte ignorieren */
    private static void applyWebLook(Map<String, String> look) {
        for (String[] slot : SLOTS) {
            String id = look.get(slot[0]);
            if (id == null) continue;
            if (slot[0].equals("cape") && id.equals("mono")) id = "cape_mono";
            if (slot[0].equals("hat")) {
                set("hat", id.equals("cone"));
                if (id.equals("cone")) id = "none";
            }
            boolean known = Catalog.option(slot[2]).choices().contains(id);
            if (known) settings.set(slot[2], id);
            set(slot[1], known);
        }
        settings.save();
    }

    private static void set(String module, boolean on) {
        if (settings.chosen(module) != on) settings.toggle(module);
    }

    /** Veröffentlichter Look eines anderen Spielers oder null (offline, ausgeschaltet, nutzt WhiteVisuals nicht) */
    static Map<String, String> look(PlayerEntity player) {
        if (online == null || !online.online()) return null;
        boolean friend = close(player);
        if (!(friend ? settings.on("online.friendlooks") : settings.on("online.cosmetics"))) return null;
        Map<String, String> look = online.looks.get(account(player).toString());
        return look == null || look.isEmpty() ? null : look;
    }

    /** Umhang eines anderen Spielers: nur bekannte Designs */
    public static AssetInfo.TextureAsset capeOf(PlayerEntity player) {
        Map<String, String> look = look(player);
        if (look == null) return null;
        String design = look.getOrDefault("cape", "none");
        if (design.equals("mono")) design = "cape_mono";
        if (!Catalog.option("cape.design").choices().contains(design)) return null;
        Identifier id = Identifier.of("whitevisuals", "cape/" + design);
        return new AssetInfo.TextureAssetInfo(id);
    }

    /* ---------- Skins der Freunde ---------- */

    /** Skin eines Freundes (nur angenommene Freundschaft) oder null; lädt beim ersten Mal im Hintergrund */
    public static AssetInfo.TextureAsset skinOf(String name) {
        if (online == null || !online.online() || !settings.on("online.cosmetics")) return null;
        Online.Friend friend = online.friend(name);
        if (friend == null || friend.skinAt() == 0 || !friend.state().equals("accepted")) return null;
        RemoteSkin skin = SKINS.get(friend.uuid());
        if (skin != null && skin.at() == friend.skinAt()) return skin.texture();
        SKINS.put(friend.uuid(), new RemoteSkin(friend.skinAt(), null)); // nur einmal anfragen
        online.friendSkin(friend.uuid(), png -> MinecraftClient.getInstance().execute(() -> register(friend, png)));
        return null;
    }

    private static void register(Online.Friend friend, byte[] png) {
        try {
            NativeImage image = NativeImage.read(png);
            if (image.getWidth() != 64 || image.getHeight() != 64) {
                image.close();
                return;
            }
            Identifier id = Identifier.of("whitevisuals", "dynamic/friend/" + friend.uuid().replace("-", ""));
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "whitevisuals friend skin", image));
            SKINS.put(friend.uuid(), new RemoteSkin(friend.skinAt(), new AssetInfo.TextureAssetInfo(id, id)));
        } catch (IOException | RuntimeException error) {
            // kaputtes Bild: Konto-Skin behalten
        }
    }

    public static PlayerSkinType skinModel(String name) {
        Online.Friend friend = online == null ? null : online.friend(name);
        return friend != null && friend.slim() ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
    }

    /** Eigenen Skin für Freunde in Aetheris hochladen oder entfernen (nach dem Wählen im Skin-Menü) */
    private static long sentSkin = Long.MIN_VALUE;

    private static void uploadSkin(boolean remove) {
        if (online == null || !online.online()) return;
        try {
            if (remove) online.skin(null, false);
            else if (Files.isRegularFile(Skins.file()) && Files.size(Skins.file()) <= 32768) online.skin(Files.readAllBytes(Skins.file()), Skins.slim());
        } catch (IOException error) {
            // bleibt nur lokal
        }
    }

}
