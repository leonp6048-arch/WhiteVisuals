package de.whitevisuals;

import java.util.List;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Resource Packs: links die Gruppen, in der Mitte die Kacheln der Gruppe, rechts die eigene Figur (zeigt Rüstung und Item in der
 * Hand gleich mit) und „Fertig“. Eine Kachel wählt sofort; „aus“ schaltet die Gruppe ab. Die Gruppen der eigenen Farbwelten
 * stehen im Modul „packs“, Schwerter, Totems, Inventar, Partikel und Himmel in ihren eigenen Modulen.
 */
public final class PacksScreen extends Screen {
    /** Eine Gruppe: Modul, Einstellung, Bild je Wahl (%s = Wahl, null = nur Name), Kantenlänge des Bilds, Höhe eines Bilds im Streifen */
    private record Group(String id, Ui.Icon icon, String module, String key, String texture, int size, int frames) {}

    private static final List<Group> GROUPS = List.of(
        new Group("talisman", Ui.Icon.CROWN, "packs", "packs.talisman", "textures/item/pack/talisman_%s_krushitel.png", 32, 0),
        new Group("totem", Ui.Icon.HEART, "totemskin", "totemskin.design", "textures/item/totem_%s.png", 16, 0),
        new Group("swords", Ui.Icon.SWORD, "swords", "swords.design", "textures/item/sword_%s.png", 32, 0),
        new Group("mace", Ui.Icon.TARGET, "packs", "packs.mace", "textures/item/pack/mace_%s.png", 32, 0),
        new Group("armor", Ui.Icon.SHIELD, "packs", "packs.armor", "textures/item/pack/chestplate_%s.png", 16, 0),
        new Group("items", Ui.Icon.LEAF, "packs", "packs.items", "textures/item/pack/eapple_%s.png", 16, 0),
        new Group("gui", Ui.Icon.CHEST, "invstyle", "invstyle.style", null, 0, 0),
        new Group("fire", Ui.Icon.FIRE, "packs", "packs.flame", "textures/block/fire_%s.png", 16, 32),
        new Group("particles", Ui.Icon.SPARK, "particles", "particles.shape", null, 0, 0),
        new Group("sky", Ui.Icon.SATURN, "sky", "sky.preset", null, 0, 0));

    private static final int W = 372, H = 226, TILE = 34, GAP = 4, COLS = 4, WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, DIM = 0xFF6C6C76;
    private static final float LEFT = 96, RIGHT = 100;
    private final Screen parent;
    private final long opened = System.currentTimeMillis();
    private int group;
    private float scroll, shownScroll, yaw = 200;
    private long lastFrame, picked;

    public PacksScreen(Screen parent) {
        super(Text.translatable("whitevisuals.module.packs"));
        this.parent = parent;
    }

    /** Für den Spieltest: Gruppe vorwählen */
    public PacksScreen select(int index) {
        group = Math.max(0, Math.min(GROUPS.size() - 1, index));
        return this;
    }

    private float left() {
        return (width - W) / 2f;
    }

    private float top() {
        return (height - H) / 2f;
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    /** Wahlen einer Gruppe: „off“ zuerst, dann die des Moduls (bei Modulen ohne „off“ steht es davor) */
    private static List<String> choices(Group g) {
        List<String> all = Catalog.option(g.key()).choices();
        if (all.contains("off")) return all;
        java.util.ArrayList<String> out = new java.util.ArrayList<>(all.size() + 1);
        out.add("off");
        for (String c : all) if (!c.equals("none")) out.add(c); // „kein Himmel“ ist hier dasselbe wie aus
        return out;
    }

    private static String current(Group g) {
        Settings s = Visuals.settings;
        if (!s.enabled(g.module())) return "off";
        return s.get(g.key());
    }

    private static void choose(Group g, String value) {
        Settings s = Visuals.settings;
        if (value.equals("off")) {
            if (g.module().equals("packs")) s.set(g.key(), "off");
            else if (s.chosen(g.module())) s.toggle(g.module());
            return;
        }
        s.set(g.key(), value);
        if (!s.chosen(g.module())) s.toggle(g.module());
    }

    private float gridX() {
        return left() + LEFT + 8;
    }

    private float gridY() {
        return top() + 36;
    }

    private float gridH() {
        return H - 46;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        float appear = Math.min(1, (System.currentTimeMillis() - opened) / 240f);
        float x = left(), y = top() + (1 - appear) * 8;
        int accent = Visuals.settings.color(Catalog.ACCENT.key());
        Hud.glow(context, x, y, W, H, 12, accent, 0.3f * appear);
        Ui.card(context, x, y, W, H, 12, 0xFFFFFF, 0.95f * appear);
        Ui.icon(context, Ui.Icon.PALETTE, x + 12, y + 11, 9, WHITE);
        Ui.bold(context, tr("whitevisuals.module.packs"), x + 25, y + 12, WHITE);
        String count = tr("whitevisuals.packs.own");
        Ui.text(context, count, x + W - 12 - Ui.width(count), y + 12, DIM);
        context.fill(Math.round(x + 12), Math.round(y + 27), Math.round(x + W - 12), Math.round(y + 28), 0x14FFFFFF);

        // Gruppen links
        for (int i = 0; i < GROUPS.size(); i++) {
            Group g = GROUPS.get(i);
            float gy = y + 34 + i * 18.5f;
            boolean active = i == group, over = mouseX >= x + 8 && mouseX < x + LEFT && mouseY >= gy && mouseY < gy + 16;
            if (active) Ui.round(context, x + 8, gy, LEFT - 8, 16, 6, 0xE6FFFFFF);
            else if (over) Ui.round(context, x + 8, gy, LEFT - 8, 16, 6, 0x1AFFFFFF);
            int ink = active ? 0xFF0B0B10 : over ? WHITE : SOFT;
            Ui.icon(context, g.icon(), x + 13, gy + 4, 8, ink);
            Ui.text(context, Ui.fit(tr("whitevisuals.packs." + g.id()), LEFT - 34), x + 25, gy + 4, ink);
            if (!current(g).equals("off")) Ui.round(context, x + LEFT - 9, gy + 6.5f, 3, 3, 1.5f, active ? 0xFF0B0B10 : 0xFF000000 | accent);
        }

        // Kacheln der Gruppe, weich gescrollt, oben und unten abgeschnitten
        Group g = GROUPS.get(group);
        List<String> list = choices(g);
        String now = current(g);
        float gx = gridX(), gy0 = gridY(), gh = gridH();
        int rows = (list.size() + COLS - 1) / COLS;
        float maxScroll = Math.max(0, rows * (TILE + GAP) - gh);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        shownScroll += (scroll - shownScroll) * 0.3f;
        String hover = null;
        context.enableScissor(Math.round(gx - 2), Math.round(gy0 - 2), Math.round(gx + COLS * (TILE + GAP) + 2), Math.round(gy0 + gh));
        for (int i = 0; i < list.size(); i++) {
            String value = list.get(i);
            float tx = gx + (i % COLS) * (TILE + GAP), ty = gy0 + (i / COLS) * (TILE + GAP) - shownScroll;
            if (ty + TILE < gy0 || ty > gy0 + gh) continue;
            boolean selected = value.equals(now);
            boolean over = mouseX >= tx && mouseX < tx + TILE && mouseY >= ty && mouseY < ty + TILE && mouseY >= gy0 && mouseY < gy0 + gh;
            if (over) hover = value;
            Ui.round(context, tx, ty, TILE, TILE, 7, selected ? 0x26FFFFFF : over ? 0x1AFFFFFF : 0x0DFFFFFF);
            Ui.outline(context, tx, ty, TILE, TILE, 7, selected ? 0xF2FFFFFF : over ? 0x59FFFFFF : 0x14FFFFFF);
            tile(context, g, value, tx, ty, over);
        }
        context.disableScissor();
        if (maxScroll > 0) { // Laufleiste
            float track = gh - 4, knob = Math.max(16, track * gh / (gh + maxScroll)), at = (track - knob) * shownScroll / maxScroll;
            Ui.round(context, gx + COLS * (TILE + GAP) + 1, gy0 + 2 + at, 2, knob, 1, 0x40FFFFFF);
        }

        // Rechts: Figur, Name der Wahl, Fertig
        float rx = x + W - RIGHT, ry = y + 34;
        Ui.round(context, rx, ry, RIGHT - 10, 118, 8, 0x40000000);
        Ui.round(context, rx + 22, ry + 108, RIGHT - 54, 2, 1, 0x1AFFFFFF);
        long t = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (t - lastFrame) / 1000f);
        lastFrame = t;
        yaw += dt * 24;
        if (client.player != null) figure(context, rx, ry, appear, t);
        else Ui.icon(context, Ui.Icon.PERSON, rx + 29, ry + 40, 32, 0x66FFFFFF);
        String shown = hover != null ? hover : now;
        String name = shown.equals("off") ? tr("whitevisuals.packs.vanilla") : tr("whitevisuals.choice." + shown);
        Ui.bold(context, Ui.fit(name, RIGHT - 14), rx + (RIGHT - 10 - Math.min(RIGHT - 14, Ui.boldWidth(name))) / 2f, ry + 124, WHITE);
        String sub = tr("whitevisuals.packs." + g.id());
        Ui.text(context, Ui.fit(sub, RIGHT - 14), rx + (RIGHT - 10 - Math.min(RIGHT - 14, Ui.width(sub))) / 2f, ry + 136, DIM);
        boolean overDone = mouseX >= rx && mouseX < rx + RIGHT - 10 && mouseY >= y + H - 30 && mouseY < y + H - 12;
        Ui.round(context, rx, y + H - 30, RIGHT - 10, 18, 7, overDone ? 0xFFFFFFFF : 0xE6FFFFFF);
        String done = tr("whitevisuals.packs.done");
        Ui.text(context, done, rx + (RIGHT - 10 - Ui.width(done)) / 2f, y + H - 24.5f, 0xFF0B0B10);
    }

    /** Bild der Kachel: eigene Textur der Wahl, sonst der Name; „aus“ zeigt ein durchgestrichenes Zeichen */
    private void tile(DrawContext context, Group g, String value, float tx, float ty, boolean over) {
        if (value.equals("off")) {
            Ui.icon(context, Ui.Icon.CLOSE, tx + TILE / 2f - 6, ty + TILE / 2f - 6, 12, over ? WHITE : SOFT);
            return;
        }
        if (g.texture() == null) {
            String name = tr("whitevisuals.choice." + value);
            String[] words = Ui.fit(name, 60).split(" ", 2);
            float line = words.length > 1 ? 10 : 0;
            for (int k = 0; k < words.length; k++) {
                String w = Ui.fit(words[k], TILE - 4);
                Ui.text(context, w, tx + (TILE - Ui.width(w)) / 2f, ty + TILE / 2f - 4 - line / 2 + k * line, over ? WHITE : 0xFFD8D8E0);
            }
            return;
        }
        Identifier id = Identifier.of("whitevisuals", String.format(g.texture(), value.startsWith("pk") ? value.substring(2) : value));
        int s = g.size(), px = 24;
        float lift = over ? -1 : 0;
        int texH = g.frames() > 0 ? s * g.frames() : s;
        int frame = g.frames() > 0 ? (int) (System.currentTimeMillis() / 50 % g.frames()) : 0; // Feuer läuft in der Kachel
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id, Math.round(tx + (TILE - px) / 2f), Math.round(ty + (TILE - px) / 2f + lift),
            0, frame * s, px, px, s, s, s, texH);
    }

    /** Eigene Figur wie im Skin-Menü: dreht sich ruhig, federt nach einer Wahl kurz ein */
    private void figure(DrawContext context, float px, float py, float appear, long now) {
        var player = client.player;
        float k = picked == 0 ? 1 : Math.min(1, (now - picked) / 420f);
        float pop = 1 - 0.07f * (float) Math.sin(Math.PI * k);
        var state = client.getEntityRenderDispatcher().getAndUpdateRenderState(player, 1f);
        if (state instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState living) {
            living.bodyYaw = yaw;
            living.relativeHeadYaw = 0;
            living.pitch = 0;
            living.displayName = null;
            living.invisible = false;
        }
        int x1 = Math.round(px + 6), y1 = Math.round(py + 6), x2 = Math.round(px + RIGHT - 16), y2 = Math.round(py + 108);
        float size = (y2 - y1) / 2.4f * pop * (0.9f + 0.1f * appear);
        context.addEntity(state, size / player.getScale(), new org.joml.Vector3f(0, player.getHeight() / 2 + 0.0625f, 0),
            new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8)),
            new org.joml.Quaternionf().rotateX((float) Math.toRadians(8)), x1, y1, x2, y2);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        float x = left(), y = top();
        double mx = click.x(), my = click.y();
        for (int i = 0; i < GROUPS.size(); i++) {
            float gy = y + 34 + i * 18.5f;
            if (mx >= x + 8 && mx < x + LEFT && my >= gy && my < gy + 16) {
                if (group != i) {
                    group = i;
                    scroll = shownScroll = 0;
                    Sounds.ui("open", volume());
                }
                return true;
            }
        }
        Group g = GROUPS.get(group);
        List<String> list = choices(g);
        float gx = gridX(), gy0 = gridY();
        if (my >= gy0 && my < gy0 + gridH()) {
            for (int i = 0; i < list.size(); i++) {
                float tx = gx + (i % COLS) * (TILE + GAP), ty = gy0 + (i / COLS) * (TILE + GAP) - shownScroll;
                if (mx >= tx && mx < tx + TILE && my >= ty && my < ty + TILE) {
                    choose(g, list.get(i));
                    picked = System.currentTimeMillis();
                    Sounds.play(!list.get(i).equals("off"), volume());
                    return true;
                }
            }
        }
        float rx = x + W - RIGHT;
        if (mx >= rx && mx < rx + RIGHT - 10 && my >= y + H - 30 && my < y + H - 12) {
            close();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll -= (float) vertical * (TILE + GAP);
        return true;
    }

    private float volume() {
        return client.options.getSoundVolume(SoundCategory.MASTER);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        Visuals.settings.save();
        client.setScreen(parent);
    }
}
