package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

/**
 * Freunde: Anfrage an einen Aetheris-Namen senden, erhaltene annehmen (grün) oder ablehnen (rot), darunter die Liste.
 * Ohne Konto bleibt die eigene Liste mit Spitznamen.
 */
public final class FriendsScreen extends PanelScreen {
    private static final int TALL = 20;
    /** Name, Spitzname */
    private final String[] fields = {"", ""};
    private String notice = "";
    private long noticeAt;

    /** Eine Zeile: Freund vom Server (remote), nur eigene Liste (remote null) */
    private record Row(String name, String nick, Online.Friend remote) {
        boolean is(String state) {
            return remote != null && remote.state().equals(state);
        }
    }

    public FriendsScreen(Screen parent) {
        super("whitevisuals.module.friends", parent);
        focus = 0;
    }

    static Online online() {
        return OnlineClient.online != null && OnlineClient.online.online() ? OnlineClient.online : null;
    }

    static String connection() {
        return tr("whitevisuals.online.state." + (OnlineClient.online == null || !OnlineClient.online.configured() ? "none"
            : OnlineClient.online.state().name().toLowerCase(Locale.ROOT)));
    }

    /** Anfragen zuerst, dann wer online ist */
    private static List<Row> rows(Online online) {
        List<Row> rows = new ArrayList<>();
        if (online != null) for (Online.Friend f : online.friends) {
            String nick = Visuals.friends.all().getOrDefault(f.name().toLowerCase(Locale.ROOT), "");
            rows.add(new Row(f.name(), nick, f));
        }
        for (var own : Visuals.friends.all().entrySet())
            if (rows.stream().noneMatch(r -> r.name().equalsIgnoreCase(own.getKey()))) rows.add(new Row(own.getKey(), own.getValue(), null));
        rows.sort(java.util.Comparator.comparingInt(r -> r.is("incoming") ? 0 : r.is("accepted") ? r.remote().online() ? 1 : 2 : r.is("outgoing") ? 3 : 4));
        return rows;
    }

    @Override
    void draw(DrawContext context, float x, float y, float w, float h, long now) {
        Online online = online();
        float left = x + PAD, right = x + w - PAD;
        Ui.icon(context, Ui.Icon.PERSON, x + PAD, y + 5, 7, WHITE);
        Ui.bold(context, tr("whitevisuals.module.friends"), x + PAD + 11, y + 4.5f, WHITE);
        state(context, x, y, w, connection(), online != null ? 0xFF000000 | GREEN : DIM);

        String send = tr(online != null ? "whitevisuals.friends.request" : "whitevisuals.waypoint.add");
        float bx = right - buttonWidth(send), fy = y + HEAD + 4, half = (bx - 6 - left) / 2;
        field(context, 0, left, fy, half, fields[0], tr("whitevisuals.friends.name"), now);
        field(context, 1, left + half + 3, fy, half, fields[1], tr("whitevisuals.friends.nick"), now);
        button(context, bx, fy, send, true, this::add);

        List<Row> rows = rows(online);
        float top = y + HEAD + 24, bottom = y + h - 16;
        float offset = scrolled(context, x, top, w, bottom, rows.size() * TALL);
        for (int i = 0; i < rows.size(); i++) {
            float ry = top + i * TALL - offset;
            if (ry + TALL <= top || ry >= bottom) continue;
            int from = spots.size();
            row(context, online, rows.get(i), left, ry, right - left);
            if (my < top || my >= bottom) while (spots.size() > from) spots.removeLast();
        }
        context.disableScissor();
        if (rows.isEmpty()) {
            String empty = tr("whitevisuals.friends.empty");
            Ui.text(context, empty, x + (w - Ui.width(empty)) / 2, (top + bottom) / 2 - 4, DIM);
        }
        boolean recent = now - noticeAt < 2500;
        Ui.text(context, Ui.fit(recent ? notice : tr(online != null ? "whitevisuals.friends.hint" : "whitevisuals.friends.offlinehint"), w - 2 * PAD), left, y + h - 12, recent ? WHITE : DIM);
    }

    private void row(DrawContext context, Online online, Row row, float x, float y, float w) {
        Online.Friend remote = row.remote();
        boolean incoming = row.is("incoming"), hover = over(x, y, w, TALL), on = remote != null && remote.online();
        Ui.round(context, x, y + 1, w, TALL - 2, 4.5f, Ui.alpha(0xFFFFFF, (incoming ? 0.085f : 0.03f) + (hover ? 0.035f : 0)));
        float mid = y + TALL / 2f, text = mid - 4.3f, right = x + w - 5;
        face(context, remote != null && !remote.game().isEmpty() ? remote.game() : row.name(), x + 5, mid - 5, on);
        if (row.is("accepted")) Ui.round(context, x + 12.5f, mid + 2.5f, 3.5f, 3.5f, 1.75f, on ? 0xFF000000 | GREEN : 0xFF55555E);

        if (incoming) {
            String yes = tr("whitevisuals.friends.accept"), no = tr("whitevisuals.friends.decline");
            right -= choiceWidth(yes);
            choice(context, right, mid - 7, Ui.Icon.CHECK, yes, GREEN, () -> {
                online.accept(remote.uuid());
                sound(true);
            });
            right -= choiceWidth(no) + 4;
            choice(context, right, mid - 7, Ui.Icon.CLOSE, no, RED, () -> remove(online, row));
        } else {
            right -= 9;
            icon(context, Ui.Icon.CLOSE, right, mid, () -> remove(online, row));
            if (row.is("accepted") && online.group != null) {
                boolean in = online.group.has(remote.uuid());
                String label = tr(in ? "whitevisuals.friends.ingroup" : "whitevisuals.group.invite");
                right -= buttonWidth(label) + 5;
                if (in) Ui.text(context, label, right + 6, text, DIM);
                else button(context, right, mid - 7.5f, label, false, () -> {
                    online.inviteToGroup(remote.uuid());
                    sound(true);
                });
            }
        }
        String name = row.nick().isEmpty() ? row.name() : row.nick();
        Ui.bold(context, name, x + 20, text, WHITE);
        float tx = x + 26 + Ui.boldWidth(name);
        String extra = incoming ? tr("whitevisuals.friends.incoming") : row.is("outgoing") ? tr("whitevisuals.friends.outgoing")
            : remote == null ? tr("whitevisuals.friends.local")
            : !on ? tr("whitevisuals.friends.offline") : remote.server().isEmpty() ? "Online" : remote.server();
        Ui.text(context, Ui.fit(extra, right - 6 - tx), tx, text, SOFT);
    }

    private void remove(Online online, Row row) {
        Visuals.friends.remove(row.name());
        if (row.remote() != null) online.remove(row.remote().uuid());
        sound(false);
    }

    private void add() {
        String name = fields[0].trim();
        boolean added = Visuals.friends.add(name, fields[1]);
        Online online = online();
        if (added && online != null && online.friends.stream().noneMatch(f -> f.name().equalsIgnoreCase(name))) online.addFriend(name);
        notice = tr(!added ? "whitevisuals.friends.invalid" : online != null ? "whitevisuals.online.sent" : "whitevisuals.friends.added", name);
        noticeAt = System.currentTimeMillis();
        sound(added);
        if (added) fields[0] = fields[1] = "";
        focus = 0;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) close();
        else if (key == GLFW.GLFW_KEY_TAB) focus = focus == 0 ? 1 : 0;
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) add();
        else if (key == GLFW.GLFW_KEY_BACKSPACE && focus >= 0) fields[focus] = shorter(fields[focus]);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        if (focus == 0 && fields[0].length() < 16 && c.matches("[A-Za-z0-9_]")) fields[0] += c;
        else if (focus == 1 && fields[1].length() < 24 && input.isValidChar()) fields[1] += c;
        return true;
    }
}
