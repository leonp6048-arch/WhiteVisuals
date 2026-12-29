package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/**
 * Gruppe: erst erstellen, dann Freunde hinzufügen. Nur untereinander gibt es Wegpunkte, das Inventar im Esc-Menü, Chat und Sprache.
 */
public final class GroupScreen extends PanelScreen {
    private static final int TALL = 20;
    private static final String[] COLORS = {"#4dff88", "#4fe3ff", "#8f7bff", "#ff74d4", "#ff4d5e", "#ffd23f", "#ffffff"};
    private String name = "", message = "", color = COLORS[0];

    public GroupScreen(Screen parent) {
        super("whitevisuals.group.title", parent);
        focus = 0;
    }

    private static Online online() {
        return OnlineClient.online != null && OnlineClient.online.online() ? OnlineClient.online : null;
    }

    private static String connection() {
        return tr("whitevisuals.online.state." + (OnlineClient.online == null || !OnlineClient.online.configured() ? "none"
            : OnlineClient.online.state().name().toLowerCase(java.util.Locale.ROOT)));
    }

    static int rgb(String hex) {
        try {
            return Integer.parseInt(hex.substring(1), 16);
        } catch (RuntimeException odd) {
            return 0x4DFF88;
        }
    }

    @Override
    void draw(DrawContext context, float x, float y, float w, float h, long now) {
        Online online = online();
        Online.Group group = online == null ? null : online.group;
        Ui.icon(context, Ui.Icon.GROUP, x + PAD, y + 5, 7, group == null ? WHITE : 0xFF000000 | rgb(group.color()));
        Ui.bold(context, group == null ? tr("whitevisuals.group.title") : group.name(), x + PAD + 11, y + 4.5f, WHITE);
        state(context, x, y, w, group == null ? connection() : group.members().size() + " / 8", online != null ? 0xFF000000 | GREEN : DIM);
        if (group != null) inside(context, online, group, x, y + HEAD, w, h - HEAD, now);
        else outside(context, online, x, y + HEAD, w, h - HEAD, now);
    }

    /** Noch keine Gruppe: erstellen oder eine Einladung annehmen */
    private void outside(DrawContext context, Online online, float x, float y, float w, float h, long now) {
        float left = x + PAD, right = x + w - PAD;
        if (online == null) {
            lines(context, tr("whitevisuals.friends.offlinehint"), left, y + 8, w - 2 * PAD);
            return;
        }
        String create = tr("whitevisuals.group.create");
        float bx = right - buttonWidth(create), dots = bx - 6 - COLORS.length * 12;
        field(context, 0, left, y + 4, dots - 6 - left, name, tr("whitevisuals.group.name"), now);
        for (int i = 0; i < COLORS.length; i++) {
            String c = COLORS[i];
            float cx = dots + i * 12;
            Ui.swatch(context, cx + 2, y + 7.5f, 8, 8, 4, 0xFF000000 | rgb(c));
            if (c.equals(color)) Ui.outline(context, cx, y + 5.5f, 12, 12, 6, WHITE);
            hit(cx, y + 4, 12, 15, () -> color = c);
        }
        button(context, bx, y + 4, create, true, this::create);
        float ly = lines(context, tr("whitevisuals.group.what"), left, y + 27, w - 2 * PAD - 8) + 8;
        for (Online.Invite invite : online.invites) {
            Ui.round(context, left, ly + 1, right - left, TALL - 2, 4.5f, 0x16FFFFFF);
            float mid = ly + TALL / 2f, cx = right - 5;
            String yes = tr("whitevisuals.friends.accept"), no = tr("whitevisuals.friends.decline");
            cx -= choiceWidth(yes);
            choice(context, cx, mid - 7, Ui.Icon.CHECK, yes, GREEN, () -> {
                online.joinGroup(invite.id());
                sound(true);
            });
            cx -= choiceWidth(no) + 4;
            choice(context, cx, mid - 7, Ui.Icon.CLOSE, no, RED, () -> {
                online.declineGroup(invite.id());
                sound(false);
            });
            Ui.icon(context, Ui.Icon.GROUP, left + 6, mid - 4, 8, WHITE);
            Ui.bold(context, invite.name(), left + 20, mid - 4.3f, WHITE);
            float tx = left + 26 + Ui.boldWidth(invite.name());
            Ui.text(context, Ui.fit(tr("whitevisuals.group.from", invite.from()), cx - 6 - tx), tx, mid - 4.3f, SOFT);
            ly += TALL;
        }
    }

    /** Text auf mehrere Zeilen; gibt das Ende zurück */
    private static float lines(DrawContext context, String text, float x, float y, float w) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && Ui.width(line + " " + word) > w) {
                Ui.text(context, line.toString(), x, y, SOFT);
                line.setLength(0);
                y += 10;
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        Ui.text(context, line.toString(), x, y, SOFT);
        return y + 10;
    }

    private void inside(DrawContext context, Online online, Online.Group group, float x, float y, float w, float h, long now) {
        float left = x + PAD, right = x + w - PAD, wide = right - left;
        List<Online.Friend> invitable = new ArrayList<>();
        for (Online.Friend f : online.friends) if (f.state().equals("accepted") && !group.has(f.uuid())) invitable.add(f);
        List<Online.Waypoint> points = online.waypoints.stream().filter(p -> !p.quick()).toList();

        // Mitglieder, Freunde zum Hinzufügen, Wegpunkte der Gruppe; unten Chat und Aktionen
        List<Text> log = OnlineClient.groupLog();
        int said = Math.min(3, log.size());
        float top = y + 3, bottom = y + h - 41 - said * 10;
        float content = group.members().size() * TALL + 14 + Math.max(1, invitable.size()) * TALL + (points.isEmpty() ? 0 : 14 + points.size() * TALL);
        float ry = top - scrolled(context, x, top, w, bottom, content);
        int from = spots.size();
        for (Online.Member member : group.members()) {
            member(context, online, group, member, left, ry, wide);
            ry += TALL;
        }
        ry = title(context, "whitevisuals.group.add", left, ry);
        if (invitable.isEmpty()) {
            Ui.text(context, tr("whitevisuals.group.nofriends"), left + 5, ry + 5.7f, DIM);
            ry += TALL;
        }
        for (Online.Friend friend : invitable) {
            row(context, left, ry, wide);
            float mid = ry + TALL / 2f;
            face(context, friend.game().isEmpty() ? friend.name() : friend.game(), left + 5, mid - 5, friend.online());
            Ui.bold(context, friend.name(), left + 20, mid - 4.3f, friend.online() ? WHITE : SOFT);
            String label = tr("whitevisuals.group.invite");
            button(context, right - 5 - buttonWidth(label), mid - 7.5f, label, false, () -> {
                online.inviteToGroup(friend.uuid());
                sound(true);
            });
            ry += TALL;
        }
        if (!points.isEmpty()) ry = title(context, "whitevisuals.group.points", left, ry);
        for (Online.Waypoint point : points) {
            row(context, left, ry, wide);
            float mid = ry + TALL / 2f;
            Ui.icon(context, Ui.Icon.PIN, left + 6, mid - 4, 8, 0xFF000000 | rgb(group.color()));
            Ui.bold(context, point.name(), left + 20, mid - 4.3f, WHITE);
            Ui.text(context, point.x() + "  " + point.y() + "  " + point.z(), left + 26 + Ui.boldWidth(point.name()), mid - 4.3f, SOFT);
            icon(context, Ui.Icon.CLOSE, right - 14, mid, () -> {
                online.dismiss(point);
                sound(false);
            });
            String keep = tr("whitevisuals.group.keep");
            button(context, right - 21 - buttonWidth(keep), mid - 7.5f, keep, false, () -> keep(online, point));
            ry += TALL;
        }
        if (my < top || my >= bottom) while (spots.size() > from) spots.removeLast();
        context.disableScissor();

        float ly = y + h - 38 - said * 10;
        for (Text line : log.subList(log.size() - said, log.size())) {
            Ui.text(context, Ui.fit(line.getString(), wide), left, ly, SOFT);
            ly += 10;
        }
        ly = y + h - 36;
        String send = tr("whitevisuals.group.send"), share = tr("whitevisuals.group.sharepos"), leave = tr("whitevisuals.group.leave");
        field(context, 0, left, ly, wide - buttonWidth(send) - 3, message, tr("whitevisuals.group.message"), now);
        button(context, right - buttonWidth(send), ly, send, false, this::send);
        ly += 17;
        button(context, left, ly, share, true, this::sharePosition);
        choice(context, right - choiceWidth(leave), ly + 0.5f, Ui.Icon.CLOSE, leave, RED, () -> {
            online.leaveGroup();
            sound(false);
        });
        String talk = Voice.micFailed() ? tr("whitevisuals.group.nomic") : Visuals.on("group")
            ? tr("whitevisuals.group.talkhint", Keys.name(Math.round(Visuals.settings.number("group.talk")))) : tr("whitevisuals.group.moduleoff");
        float hx = left + buttonWidth(share) + 7;
        Ui.text(context, Ui.fit(talk, right - choiceWidth(leave) - 6 - hx), hx, ly + 3.4f, DIM);
    }

    private static float title(DrawContext context, String key, float x, float y) {
        Ui.text(context, tr(key), x + 1, y + 4, DIM);
        return y + 14;
    }

    private void row(DrawContext context, float x, float y, float w) {
        Ui.round(context, x, y + 1, w, TALL - 2, 4.5f, Ui.alpha(0xFFFFFF, over(x, y, w, TALL) ? 0.065f : 0.03f));
    }

    private void member(DrawContext context, Online online, Online.Group group, Online.Member member, float x, float y, float w) {
        boolean me = member.uuid().equals(online.uuid()), speaking = me ? Voice.talking() : Voice.speaking(member.uuid());
        row(context, x, y, w);
        float mid = y + TALL / 2f, text = mid - 4.3f;
        face(context, member.game().isEmpty() ? member.name() : member.game(), x + 5, mid - 5, member.online());
        Ui.bold(context, member.name(), x + 20, text, member.online() ? WHITE : SOFT);
        float tx = x + 26 + Ui.boldWidth(member.name());
        if (me) Ui.text(context, tr("whitevisuals.group.you"), tx, text, DIM);
        else if (!member.game().isEmpty() && !member.game().equalsIgnoreCase(member.name())) Ui.text(context, member.game(), tx, text, DIM);
        String state = member.online() ? "Online" : tr("whitevisuals.friends.offline");
        float right = x + w - 6 - Ui.width(state);
        Ui.text(context, state, right, text, SOFT);
        Ui.round(context, right - 7, mid - 1.5f, 3, 3, 1.5f, member.online() ? 0xFF000000 | GREEN : 0xFF55555E);
        if (member.uuid().equals(group.owner())) Ui.icon(context, Ui.Icon.CROWN, right -= 19, mid - 3.5f, 7, SOFT);
        if (speaking) Ui.icon(context, Ui.Icon.MIC, right - 12, mid - 3.5f, 7, 0xFF000000 | rgb(group.color()));
    }

    /** Wegpunkt aus der Gruppe zu den eigenen übernehmen */
    private void keep(Online online, Online.Waypoint point) {
        boolean here = client.world != null && client.world.getRegistryKey().getValue().toString().equals(point.dimension());
        boolean added = here && Visuals.waypoints != null && Visuals.waypoints.add(client, Vec3d.ofBottomCenter(new BlockPos(point.x(), point.y(), point.z())), "meet");
        if (added) online.dismiss(point);
        sound(added);
    }

    private void create() {
        Online online = online();
        if (online == null || name.isBlank()) return;
        online.createGroup(name.strip(), color);
        name = "";
        sound(true);
    }

    private void send() {
        if (message.isBlank()) return;
        OnlineClient.sendGroupChat(client, "#" + message);
        message = "";
    }

    /** Eigene Position an alle anderen in der Gruppe */
    private void sharePosition() {
        if (client.player == null) return;
        OnlineClient.shareWaypoint(client, client.player.getEntityPos(), "meet", true);
        sound(true);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean inGroup = online() != null && online().group != null;
        if (key == GLFW.GLFW_KEY_ESCAPE) close();
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (inGroup) send();
            else create();
        } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (inGroup) message = shorter(message);
            else name = shorter(name);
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
}
