package de.whitevisuals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * Freunde: lokal (Name und Spitzname) und, online, Anfragen, Anwesenheit, Wegpunkte teilen und empfangen,
 * Konto verknüpfen. Glaskarte wie das Wegpunkt-Menü; Mausrad blättert.
 */
public final class FriendsScreen extends Screen {
    private static final int W = 260, ROW = 18, ROWS = 6, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private final Screen parent;
    private final String[] fields = {"", "", ""}; // Name, Spitzname, Verknüpfungscode
    private int focus = 0, scroll = 0;
    private String notice = "";
    private long noticeAt;
    private final long opened = System.currentTimeMillis();
    private final List<Spot> spots = new ArrayList<>();

    private record Spot(float x, float y, float w, float h, Runnable action) {}

    /** Eine Zeile: Freund (lokal, online oder beides) oder ein empfangener Wegpunkt */
    private record Row(String name, String nick, Online.Friend remote, Online.Waypoint point) {}

    public FriendsScreen(Screen parent) {
        super(Text.translatable("whitevisuals.module.friends"));
        this.parent = parent;
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private static Online online() {
        return OnlineClient.online != null && OnlineClient.online.online() ? OnlineClient.online : null;
    }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        Online online = online();
        if (online != null) for (Online.Waypoint point : online.waypoints) rows.add(new Row(point.name(), "", null, point));
        Map<String, Row> friends = new LinkedHashMap<>();
        if (Visuals.friends != null) {
            for (var entry : Visuals.friends.all().entrySet()) friends.put(entry.getKey(), new Row(entry.getKey(), entry.getValue(), null, null));
        }
        if (online != null) {
            for (Online.Friend remote : online.friends) {
                String key = remote.name().toLowerCase(Locale.ROOT);
                Row local = friends.get(key);
                Row row = new Row(remote.name(), local == null ? "" : local.nick(), remote, null);
                if (remote.state().equals("incoming")) rows.add(row);
                else friends.put(key, row);
                if (remote.state().equals("incoming")) friends.remove(key);
            }
        }
        rows.addAll(friends.values());
        return rows;
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float top() {
        return Math.max(8, height / 2f - 118);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        spots.clear();
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 220f);
        float x = left(), y = top() + (1 - appear) * 8;
        var rows = rows();
        scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
        int visible = Math.max(1, Math.min(ROWS, rows.size()));
        boolean connected = online() != null;
        boolean linking = connected && !OnlineClient.online.linked();
        float h = 96 + visible * ROW + (linking ? 24 : 0);
        int accent = Visuals.settings.color("friends.color");
        Hud.glow(context, x, y, W, h, 12, accent, 0.35f * appear);
        Ui.card(context, x, y, W, h, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PERSON, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, tr("whitevisuals.module.friends"), x + 25, y + 12, WHITE);
        String state = tr("whitevisuals.online.state." + (OnlineClient.online == null || !OnlineClient.online.configured() ? "none"
            : OnlineClient.online.state().name().toLowerCase(Locale.ROOT)));
        Ui.text(context, state, x + W - 12 - Ui.width(state), y + 12, connected ? 0xFF4DFF88 : DIM);
        if (connected) button(context, mouseX, mouseY, x + W - 74 - Ui.width(state), y + 8, 56, tr("whitevisuals.group.title"), () -> client.setScreen(new GroupScreen(this)), 14);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);

        float fy = y + 36, fx = x + 12;
        field(context, mouseX, mouseY, 0, fx, fy, 84, "whitevisuals.friends.name");
        field(context, mouseX, mouseY, 1, fx + 88, fy, 84, "whitevisuals.friends.nick");
        button(context, mouseX, mouseY, fx + 176, fy, W - 24 - 176, tr("whitevisuals.waypoint.add"), this::add);

        float ly = y + 62;
        Ui.text(context, tr("whitevisuals.friends.list"), x + 12, ly, SOFT);
        ly += 12;
        if (rows.isEmpty()) Ui.text(context, tr("whitevisuals.friends.empty"), x + 12, ly + 4, DIM);
        for (Row row : rows.subList(scroll, Math.min(rows.size(), scroll + ROWS))) {
            boolean over = over(mouseX, mouseY, x + 8, ly, W - 16, ROW - 2);
            Ui.round(context, x + 8, ly, W - 16, ROW - 2, 6, over ? 0x1AFFFFFF : 0x0DFFFFFF);
            if (row.point() != null) pointRow(context, mouseX, mouseY, row.point(), x, ly);
            else friendRow(context, mouseX, mouseY, row, x, ly, accent);
            ly += ROW;
        }
        ly = y + 74 + visible * ROW;
        if (linking) {
            field(context, mouseX, mouseY, 2, x + 12, ly, 150, "whitevisuals.online.code");
            button(context, mouseX, mouseY, x + 166, ly, W - 178, tr("whitevisuals.online.link"), this::link);
            ly += 24;
        }
        boolean recent = System.currentTimeMillis() - noticeAt < 2500;
        Ui.text(context, recent ? notice : tr(connected ? "whitevisuals.friends.hint" : "whitevisuals.friends.offlinehint"), x + 12, y + h - 14, recent ? WHITE : DIM);
    }

    private void friendRow(DrawContext context, int mouseX, int mouseY, Row row, float x, float y, int accent) {
        Online.Friend remote = row.remote();
        boolean nearby = client.world != null && client.world.getPlayers().stream().anyMatch(p -> p.getGameProfile().name().equalsIgnoreCase(row.name()));
        boolean online = nearby || remote != null && remote.online();
        Ui.round(context, x + 14, y + 6, 5, 5, 2.5f, online ? 0xFF4DFF88 : 0xFF55555E);
        String nick = row.nick().isEmpty() ? row.name() : row.nick();
        Ui.bold(context, nick, x + 25, y + 4.5f, 0xFF000000 | accent);
        float tx = x + 31 + Ui.boldWidth(nick);
        String extra = remote == null ? row.nick().isEmpty() ? "" : row.name()
            : remote.state().equals("incoming") ? tr("whitevisuals.friends.incoming")
            : remote.state().equals("outgoing") ? tr("whitevisuals.friends.outgoing") : remote.server();
        if (!extra.isEmpty()) Ui.text(context, extra.length() > 22 ? extra.substring(0, 21) + "…" : extra, tx, y + 4.5f, SOFT);
        float ix = x + W - 26;
        icon(context, mouseX, mouseY, Ui.Icon.CLOSE, ix, y, () -> {
            Visuals.friends.remove(row.name());
            if (remote != null && online() != null) online().remove(remote.uuid());
            Sounds.play(false, volume());
        });
        if (remote == null || online() == null) return;
        if (remote.state().equals("incoming")) {
            button(context, mouseX, mouseY, ix - 52, y + 1, 48, tr("whitevisuals.friends.accept"), () -> {
                online().accept(remote.uuid());
                Visuals.friends.add(remote.name(), "");
                Sounds.play(true, volume());
            }, 14);
            button(context, mouseX, mouseY, ix - 104, y + 1, 48, tr("whitevisuals.friends.decline"), () -> {
                online().remove(remote.uuid());
                Visuals.friends.remove(remote.name());
                Sounds.play(false, volume());
            }, 14);
        } else if (remote.state().equals("accepted") && client.player != null) {
            icon(context, mouseX, mouseY, Ui.Icon.PIN, ix - 16, y, () -> share(remote));
        }
    }

    private void pointRow(DrawContext context, int mouseX, int mouseY, Online.Waypoint point, float x, float y) {
        Ui.icon(context, Ui.Icon.PIN, x + 13, y + 4, 8, 0xFF4FE3FF);
        String text = point.name() + ": " + (point.label().isEmpty() ? "" : point.label() + " · ") + point.x() + " " + point.y() + " " + point.z();
        while (text.length() > 4 && Ui.width(text) > W - 110) text = text.substring(0, text.length() - 2) + "…";
        Ui.text(context, text, x + 25, y + 4.5f, WHITE);
        icon(context, mouseX, mouseY, Ui.Icon.CLOSE, x + W - 26, y, () -> online().dismiss(point));
        button(context, mouseX, mouseY, x + W - 78, y + 1, 48, tr("whitevisuals.friends.accept"), () -> accept(point), 14);
    }

    /** Eigene Position an einen Freund; Serveradresse nur, wenn „Server teilen“ an ist */
    private void share(Online.Friend friend) {
        BlockPos at = client.player.getBlockPos();
        var server = client.getCurrentServerEntry();
        String address = server != null && Visuals.settings.on("online.presence") ? server.address : "";
        online().share(friend.uuid(), at.getX(), at.getY(), at.getZ(), client.world.getRegistryKey().getValue().toString(), address, "");
        Sounds.play(true, volume());
    }

    private void accept(Online.Waypoint point) {
        if (client.world == null || !client.world.getRegistryKey().getValue().toString().equals(point.dimension())) {
            say("whitevisuals.friends.dimension", false);
            return;
        }
        boolean added = Visuals.waypoints != null && Visuals.waypoints.add(client, net.minecraft.util.math.Vec3d.ofBottomCenter(new BlockPos(point.x(), point.y(), point.z())), "meet");
        if (added && online() != null) online().dismiss(point);
        say(added ? "whitevisuals.friends.pointadded" : "whitevisuals.friends.invalid", added);
    }

    private void field(DrawContext context, int mouseX, int mouseY, int index, float x, float y, float w, String hint) {
        boolean active = focus == index;
        Ui.round(context, x, y, w, 16, 6, active ? 0x22FFFFFF : 0x12FFFFFF);
        Ui.outline(context, x, y, w, 16, 6, active ? 0xB3FFFFFF : 0x26FFFFFF);
        boolean empty = fields[index].isEmpty() && !active;
        String shown = empty ? tr(hint) : fields[index] + (active && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        Ui.text(context, shown, x + 7, y + 4, empty ? DIM : WHITE);
        spots.add(new Spot(x, y, w, 16, () -> focus = index));
    }

    private void button(DrawContext context, int mouseX, int mouseY, float x, float y, float w, String label, Runnable action) {
        button(context, mouseX, mouseY, x, y, w, label, action, 16);
    }

    private void button(DrawContext context, int mouseX, int mouseY, float x, float y, float w, String label, Runnable action, float h) {
        Ui.round(context, x, y, w, h, 6, over(mouseX, mouseY, x, y, w, h) ? 0xFFFFFFFF : 0xE6FFFFFF);
        Ui.bold(context, label, x + (w - Ui.boldWidth(label)) / 2, y + (h - 8) / 2, 0xFF000000);
        spots.add(0, new Spot(x, y, w, h, action));
    }

    private void icon(DrawContext context, int mouseX, int mouseY, Ui.Icon icon, float x, float y, Runnable action) {
        Ui.icon(context, icon, x, y + 4, 8, over(mouseX, mouseY, x - 3, y, 14, ROW - 2) ? WHITE : SOFT);
        spots.add(0, new Spot(x - 3, y, 14, ROW - 2, action));
    }

    private static boolean over(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        for (Spot spot : List.copyOf(spots)) {
            if (over(click.x(), click.y(), spot.x(), spot.y(), spot.w(), spot.h())) {
                spot.action().run();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll -= (int) Math.signum(vertical);
        return true;
    }

    private void say(String key, boolean good) {
        notice = tr(key);
        noticeAt = System.currentTimeMillis();
        Sounds.play(good, volume());
    }

    private void add() {
        String name = fields[0].trim();
        boolean added = Visuals.friends != null && Visuals.friends.add(name, fields[1]);
        if (added && online() != null && online().friend(name) == null) online().addFriend(name);
        say(added ? "whitevisuals.friends.added" : "whitevisuals.friends.invalid", added);
        if (added) fields[0] = fields[1] = "";
        focus = 0;
    }

    private void link() {
        if (online() != null && fields[2].length() >= 8) online().link(fields[2]);
        fields[2] = "";
    }

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        boolean linking = online() != null && !online().linked();
        if (key == GLFW.GLFW_KEY_TAB) focus = (focus + 1) % (linking ? 3 : 2);
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (focus == 2) link();
            else add();
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && !fields[focus].isEmpty()) {
            fields[focus] = fields[focus].substring(0, fields[focus].length() - 1);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        if (focus == 0 && fields[0].length() < 16 && c.matches("[A-Za-z0-9_]")) fields[0] += c;
        else if (focus == 1 && fields[1].length() < 24 && input.isValidChar()) fields[1] += c;
        else if (focus == 2 && fields[2].length() < 8 && c.matches("[A-Za-z0-9]")) fields[2] += c.toUpperCase(Locale.ROOT);
        return true;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
