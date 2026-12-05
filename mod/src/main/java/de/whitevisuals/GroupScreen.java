package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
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
 * Gruppe: erstellen (Name, Farbe), Einladungen annehmen, Freunde einladen, Mitglieder mit Sprech-Anzeige,
 * Gruppen-Chat, eigene Position an alle, verlassen. Glaskarte wie das Freunde-Menü.
 */
public final class GroupScreen extends Screen {
    private static final int W = 280, ROW = 18, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private static final String[] COLORS = {"#4dff88", "#4fe3ff", "#8f7bff", "#ff74d4", "#ff4d5e", "#ffd23f", "#ffffff"};
    private final Screen parent;
    private String name = "", message = "", color = COLORS[0];
    private int focus = 0; // 0 Name bzw. Nachricht
    private final List<Spot> spots = new ArrayList<>();
    private final long opened = System.currentTimeMillis();

    private record Spot(float x, float y, float w, float h, Runnable action) {}

    public GroupScreen(Screen parent) {
        super(Text.translatable("whitevisuals.group.title"));
        this.parent = parent;
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private static Online online() {
        return OnlineClient.online != null && OnlineClient.online.online() ? OnlineClient.online : null;
    }

    private static int rgb(String hex) {
        try {
            return Integer.parseInt(hex.substring(1), 16);
        } catch (RuntimeException odd) {
            return 0x4DFF88;
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        spots.clear();
        Online online = online();
        Online.Group group = online == null ? null : online.group;
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 220f);
        int accent = group != null ? rgb(group.color()) : rgb(color);
        List<Online.Friend> invitable = new ArrayList<>();
        if (online != null && group != null) for (Online.Friend f : online.friends) if (f.state().equals("accepted") && !group.has(f.uuid())) invitable.add(f);
        int rows = group == null ? Math.max(1, online == null ? 1 : online.invites.size()) : group.members().size() + Math.min(4, invitable.size()) + 6;
        float h = 70 + rows * ROW, x = (width - W) / 2f, y = Math.max(8, (height - h) / 2) + (1 - appear) * 8;
        Hud.glow(context, x, y, W, h, 12, accent, 0.35f * appear);
        Ui.card(context, x, y, W, h, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PERSON, x + 12, y + 11, 9, 0xFF000000 | accent);
        Ui.bold(context, group != null ? group.name() : tr("whitevisuals.group.title"), x + 25, y + 12, WHITE);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);
        float ly = y + 36;
        if (online == null) {
            Ui.text(context, tr("whitevisuals.friends.offlinehint"), x + 12, ly + 4, DIM);
            return;
        }
        if (group == null) {
            // Neue Gruppe: Name, Farbe, Erstellen
            field(context, x + 12, ly, 128, name, "whitevisuals.group.name", 0);
            float cx = x + 146;
            for (String c : COLORS) {
                boolean chosen = c.equals(color);
                Ui.round(context, cx, ly + 3, 10, 10, 5, 0xFF000000 | rgb(c));
                if (chosen) Ui.outline(context, cx - 1.5f, ly + 1.5f, 13, 13, 6.5f, WHITE);
                spots.add(new Spot(cx - 1, ly + 1, 12, 14, () -> color = c));
                cx += 13;
            }
            button(context, mouseX, mouseY, x + W - 12 - 36, ly, 36, "+", this::create);
            ly += 24;
            Ui.text(context, tr("whitevisuals.group.invites"), x + 12, ly, SOFT);
            ly += 12;
            if (online.invites.isEmpty()) Ui.text(context, tr("whitevisuals.group.noinvites"), x + 12, ly + 4, DIM);
            for (Online.Invite invite : online.invites) {
                Ui.round(context, x + 8, ly, W - 16, ROW - 2, 6, 0x0DFFFFFF);
                Ui.text(context, invite.name() + "  ·  " + invite.from(), x + 16, ly + 4.5f, WHITE);
                button(context, mouseX, mouseY, x + W - 82, ly + 1, 52, tr("whitevisuals.group.join"), () -> online.joinGroup(invite.id()), 14);
                icon(context, mouseX, mouseY, Ui.Icon.CLOSE, x + W - 26, ly, () -> online.declineGroup(invite.id()));
                ly += ROW;
            }
            return;
        }
        // Mitglieder: online, spricht gerade, Besitzer
        for (Online.Member member : group.members()) {
            boolean me = member.name().equalsIgnoreCase(client.getSession().getUsername());
            boolean speaking = me ? Voice.talking() : Voice.speaking(member.uuid());
            Ui.round(context, x + 8, ly, W - 16, ROW - 2, 6, speaking ? Ui.alpha(accent, 0.22f) : 0x0DFFFFFF);
            Ui.round(context, x + 14, ly + 6, 5, 5, 2.5f, member.online() ? 0xFF4DFF88 : 0xFF55555E);
            Ui.bold(context, member.name(), x + 25, ly + 4.5f, member.uuid().equals(group.owner()) ? 0xFF000000 | accent : WHITE);
            if (speaking) Ui.icon(context, Ui.Icon.MIC, x + W - 26, ly + 4, 8, 0xFF000000 | accent);
            ly += ROW;
        }
        // Freunde einladen
        for (Online.Friend friend : invitable.subList(0, Math.min(4, invitable.size()))) {
            Ui.text(context, friend.name(), x + 16, ly + 4.5f, SOFT);
            button(context, mouseX, mouseY, x + W - 82, ly + 1, 70, tr("whitevisuals.group.invite"), () -> {
                online.inviteToGroup(friend.uuid());
                Sounds.play(true, volume());
            }, 14);
            ly += ROW;
        }
        // Chat: letzte Nachrichten und Eingabe
        ly += 4;
        List<Text> log = OnlineClient.groupLog();
        for (Text line : log.subList(Math.max(0, log.size() - 3), log.size())) {
            context.drawTextWithShadow(textRenderer, line, Math.round(x + 12), Math.round(ly + 3), WHITE);
            ly += 12;
        }
        ly = y + h - 58;
        field(context, x + 12, ly, W - 24 - 50, message, "whitevisuals.group.message", 0);
        button(context, mouseX, mouseY, x + W - 58, ly, 46, tr("whitevisuals.group.send"), this::send);
        ly += 22;
        button(context, mouseX, mouseY, x + 12, ly, 120, tr("whitevisuals.group.sharepos"), this::sharePosition);
        button(context, mouseX, mouseY, x + W - 92, ly, 80, tr("whitevisuals.group.leave"), () -> {
            online.leaveGroup();
            Sounds.play(false, volume());
        });
        String key = Visuals.settings.enabled("group") ? tr("whitevisuals.group.talkhint",
            net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(Math.round(Visuals.settings.number("group.talk"))).getLocalizedText().getString())
            : tr("whitevisuals.group.moduleoff");
        Ui.text(context, Voice.micFailed() ? tr("whitevisuals.group.nomic") : key, x + 12, y + h - 13, DIM);
    }

    private void create() {
        Online online = online();
        if (online == null || name.isBlank()) return;
        online.createGroup(name.strip(), color);
        name = "";
        Sounds.play(true, volume());
    }

    private void send() {
        if (message.isBlank() || client == null) return;
        OnlineClient.sendGroupChat(client, "#" + message);
        message = "";
    }

    /** Eigene Position an alle anderen in der Gruppe */
    private void sharePosition() {
        Online online = online();
        if (online == null || client.player == null || client.world == null) return;
        BlockPos at = client.player.getBlockPos();
        var server = client.getCurrentServerEntry();
        String address = server != null && Visuals.settings.on("online.presence") ? server.address : "";
        online.share("group", at.getX(), at.getY(), at.getZ(), client.world.getRegistryKey().getValue().toString(), address, "");
        Sounds.play(true, volume());
    }

    private void field(DrawContext context, float x, float y, float w, String value, String hint, int index) {
        boolean active = focus == index;
        Ui.round(context, x, y, w, 16, 6, active ? 0x22FFFFFF : 0x12FFFFFF);
        Ui.outline(context, x, y, w, 16, 6, active ? 0xB3FFFFFF : 0x26FFFFFF);
        boolean empty = value.isEmpty() && !active;
        String shown = empty ? tr(hint) : value + (active && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        while (shown.length() > 1 && Ui.width(shown) > w - 12) shown = shown.substring(1);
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

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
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
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean inGroup = online() != null && online().group != null;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (inGroup) send();
            else create();
        } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (inGroup && !message.isEmpty()) message = message.substring(0, message.length() - 1);
            else if (!inGroup && !name.isEmpty()) name = name.substring(0, name.length() - 1);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (!input.isValidChar()) return true;
        boolean inGroup = online() != null && online().group != null;
        if (inGroup && message.length() < 200) message += input.asString();
        else if (!inGroup && name.length() < 24) name += input.asString();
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
