package de.whitevisuals;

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

/** Wegpunkte nach Koordinaten: X, Y, Z eintippen und hinzufügen; Liste mit Entfernen. Glaskarte im WhiteVisuals-Stil. */
public final class WaypointScreen extends Screen {
    private static final int W = 230, ROW = 18, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6;
    private final Screen parent;
    private final String[] fields = {"", "", ""};
    private int focus = 0;
    private String notice = "";
    private long noticeAt;
    private final long opened = System.currentTimeMillis();

    public WaypointScreen(Screen parent) {
        super(Text.translatable("whitevisuals.module.waypoints"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        // Felder mit der eigenen Position vorbelegen: so ist ein Punkt in der Nähe schnell gesetzt
        if (client.player != null && fields[0].isEmpty()) {
            BlockPos here = client.player.getBlockPos();
            fields[0] = String.valueOf(here.getX());
            fields[1] = String.valueOf(here.getY());
            fields[2] = String.valueOf(here.getZ());
        }
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float top() {
        return Math.max(10, height / 2f - 90);
    }

    private List<BlockPos> points() {
        return Visuals.waypoints == null || client.world == null ? List.of() : Visuals.waypoints.list(client);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 220f);
        float x = left(), y = top() + (1 - appear) * 8;
        List<BlockPos> points = points();
        float h = 92 + Math.max(1, points.size()) * ROW;
        Hud.glow(context, x, y, W, h, 12, 0x9CC8FF, 0.35f * appear);
        Ui.card(context, x, y, W, h, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PIN, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, Text.translatable("whitevisuals.module.waypoints").getString(), x + 25, y + 12, WHITE);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);

        // Eingabe: drei Felder X Y Z und „Hinzufügen“
        String[] labels = {"X", "Y", "Z"};
        float fx = x + 12, fy = y + 36, fw = 46;
        for (int i = 0; i < 3; i++) {
            boolean active = focus == i;
            Ui.round(context, fx, fy, fw, 16, 6, active ? 0x22FFFFFF : 0x12FFFFFF);
            Ui.outline(context, fx, fy, fw, 16, 6, active ? 0xB3FFFFFF : 0x26FFFFFF);
            Ui.text(context, labels[i], fx + 6, fy + 4, SOFT);
            String shown = fields[i] + (active && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
            Ui.text(context, shown, fx + 16, fy + 4, WHITE);
            fx += fw + 4;
        }
        float bx = fx, bw = x + W - 12 - bx;
        boolean overAdd = over(mouseX, mouseY, bx, fy, bw, 16);
        Ui.round(context, bx, fy, bw, 16, 6, overAdd ? 0xFFFFFFFF : 0xE6FFFFFF);
        String add = Text.translatable("whitevisuals.waypoint.add").getString();
        Ui.bold(context, add, bx + (bw - Ui.boldWidth(add)) / 2, fy + 4, 0xFF000000);

        // Liste
        float ly = y + 62;
        Ui.text(context, Text.translatable("whitevisuals.waypoint.list").getString(), x + 12, ly, SOFT);
        ly += 12;
        if (points.isEmpty()) Ui.text(context, Text.translatable("whitevisuals.waypoint.empty").getString(), x + 12, ly + 4, 0xFF6C6C76);
        for (BlockPos p : points) {
            boolean over = over(mouseX, mouseY, x + 8, ly, W - 16, ROW - 2);
            Ui.round(context, x + 8, ly, W - 16, ROW - 2, 6, over ? 0x1AFFFFFF : 0x0DFFFFFF);
            Ui.icon(context, Ui.Icon.PIN, x + 14, ly + 4, 8, 0xFF000000 | Visuals.settings.color("waypoints.color"));
            String text = p.getX() + "  " + p.getY() + "  " + p.getZ();
            Ui.text(context, text, x + 27, ly + 4.5f, WHITE);
            if (client.player != null) {
                String distance = Math.round(Math.sqrt(p.getSquaredDistance(client.player.getEntityPos()))) + " m";
                Ui.text(context, distance, x + W - 56 - Ui.width(distance), ly + 4.5f, SOFT);
            }
            if (friends() != null) Ui.icon(context, Ui.Icon.EXPORT, x + W - 42, ly + 4, 8, over ? WHITE : SOFT); // an Freunde senden
            Ui.icon(context, Ui.Icon.CLOSE, x + W - 26, ly + 4, 8, over ? WHITE : SOFT);
            ly += ROW;
        }
        if (System.currentTimeMillis() - noticeAt < 2500) Ui.text(context, notice, x + 12, y + h - 13, WHITE);
    }

    private static boolean over(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        float x = left(), y = top();
        float fx = x + 12, fy = y + 36;
        for (int i = 0; i < 3; i++) {
            if (over(click.x(), click.y(), fx, fy, 46, 16)) {
                focus = i;
                return true;
            }
            fx += 50;
        }
        if (over(click.x(), click.y(), fx, fy, x + W - 12 - fx, 16)) {
            add();
            return true;
        }
        float ly = y + 74;
        for (BlockPos p : points()) {
            if (over(click.x(), click.y(), x + W - 32, ly, 20, ROW - 2)) {
                Visuals.waypoints.remove(client, p);
                Sounds.play(false, volume());
                return true;
            }
            if (friends() != null && over(click.x(), click.y(), x + W - 48, ly, 16, ROW - 2)) {
                share(p);
                return true;
            }
            ly += ROW;
        }
        return super.mouseClicked(click, doubled);
    }

    /** Verbunden und mindestens ein Freund: sonst kein Teilen-Knopf */
    private static Online friends() {
        Online online = OnlineClient.online;
        return online != null && online.online() && !online.friends.isEmpty() ? online : null;
    }

    /** Wegpunkt an alle Freunde; Serveradresse nur mit „Server mit Freunden teilen“ */
    private void share(BlockPos p) {
        Online online = friends();
        if (online == null || client.world == null) return;
        var server = client.getCurrentServerEntry();
        String address = server != null && Visuals.settings.on("online.presence") ? server.address : "";
        String dimension = client.world.getRegistryKey().getValue().toString();
        for (Online.Friend friend : online.friends) online.share(friend.uuid(), p.getX(), p.getY(), p.getZ(), dimension, address, "");
        notice = Text.translatable("whitevisuals.waypoint.shared").getString();
        noticeAt = System.currentTimeMillis();
        Sounds.play(true, volume());
    }

    private void add() {
        try {
            BlockPos at = new BlockPos(Integer.parseInt(fields[0].trim()), Integer.parseInt(fields[1].trim()), Integer.parseInt(fields[2].trim()));
            boolean added = Visuals.waypoints != null && Visuals.waypoints.add(client, at);
            notice = Text.translatable(added ? "whitevisuals.waypoint.added" : "whitevisuals.waypoint.full").getString();
            Sounds.play(added, volume());
        } catch (NumberFormatException wrong) {
            notice = Text.translatable("whitevisuals.waypoint.invalid").getString();
            Sounds.play(false, volume());
        }
        noticeAt = System.currentTimeMillis();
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
        if (key == GLFW.GLFW_KEY_TAB) focus = (focus + 1) % 3;
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) add();
        else if (key == GLFW.GLFW_KEY_BACKSPACE && !fields[focus].isEmpty()) fields[focus] = fields[focus].substring(0, fields[focus].length() - 1);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        String c = input.asString();
        // nur Zahlen und ein Minus am Anfang; höchstens 9 Zeichen
        if (fields[focus].length() < 9 && (c.matches("\\d") || c.equals("-") && fields[focus].isEmpty())) fields[focus] += c;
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
