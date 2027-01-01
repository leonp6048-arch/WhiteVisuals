package de.whitevisuals;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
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
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Modulmenü auf der rechten Umschalttaste: ein kompaktes Glasfenster in der Bildmitte.
 * Links die Kategorien, rechts Module, Einstellungen oder Configs (scrollbar).
 */
public final class MenuScreen extends Screen {
    private static final int ROW = 18, COLUMN = 106, GAP = 5, HEAD = 18, LIST = 13 * ROW + 5, CORNER = 8; // LIST: die 14. Zeile ist angeschnitten, so sieht man, dass es weitergeht
    /** Schriftgröße der Zeilen und der Überschriften */
    private static final float TEXT = 0.8f, TITLE = 0.88f;
    /** Fenster für Einstellungen und Configs */
    private static final int W = 300, H = 250;
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xFFCBD0DE, FAINT = 0x14FFFFFF;
    private static final String[] SWATCHES = {"accent", "#ffffff", "#ff4d5e", "#ff9a3d", "#ffd23f", "#4dff88", "#4fe3ff", "#8fc4ff", "#8f7bff", "#ff74d4"};
    private static final Catalog.Module DESIGN = new Catalog.Module("design", "design", Catalog.THEME);
    /** Icon je Modul; sonst das der Kategorie */
    /** Überfahr-Fortschritt je Modul-Icon (0…1) */
    private final Map<String, Float> iconPop = new HashMap<>();
    private static final Map<String, Ui.Icon> CATEGORY_ICONS = Map.of("hud", Ui.Icon.LAYOUT, "effects", Ui.Icon.SPARK, "world", Ui.Icon.SUN, "hand", Ui.Icon.HAND, "cosmetics", Ui.Icon.HEART, "extra", Ui.Icon.GEAR);

    /** Klickbare Fläche des zuletzt gezeichneten Bildes */
    /** Klick an Position (x, y) im Fenster mit Maustaste button */
    private interface Hit { void at(float x, float y, int button); }

    /** Fläche ohne Aufgabe: hält Klicks nur auf, bleibt still */
    private static final Hit NOTHING = (x, y, button) -> {};

    private record Spot(float x, float y, float width, float height, boolean draggable, Hit action) {}

    private final Settings settings;
    private final List<Spot> spots = new ArrayList<>();
    private final Map<String, Float> switches = new HashMap<>();
    private final long opened = System.currentTimeMillis();
    /** Öffnen und Schließen: Einblenden und kräftiges Wachsen aus der Bildmitte (easeOutQuart), dreht bei schnellem Hin und Her sauber um */
    private final Anim shown = new Anim(280, 0, true);
    private boolean closing;
    private final Screen parent;
    private String category = Catalog.CATEGORIES.get(0);
    private Catalog.Module editing;
    private boolean presetsOpen;
    private String presetName = "", deleting;
    /** Config, die gerade direkt in ihrer Zeile umbenannt wird (Stift, nach jedem Import sofort), und der neue Name */
    private String renaming, renameText = "";
    private List<String> presets = List.of();
    private Spot dragging;
    private String search = "";
    /** Suchfenster offen (erst ein Klick in das Suchfeld öffnet es) und seine Treffer: Modul, passender Unterpunkt oder "", Spalte */
    private boolean searching;
    private record Found(Catalog.Module module, String column) {}
    private List<Found> found = List.of();
    private float findScroll, findGoal, placedW, placedH;
    /** Modul, das nach der Suche angesteuert und mit einer Neonlinie markiert wird */
    private String mark;
    private long markAt;
    private float scale = 1, originX, originY, pointerX, pointerY, scroll, scrollGoal, contentHeight;
    private boolean inPane;
    /** Farbe, deren Auswahlfeld gerade offen ist; Option, die auf eine Taste wartet */
    private String openColor, binding;
    private String notice;
    private long noticeAt;
    private float paneX, paneW, paneTop, paneBottom;
    private final Map<String, Float> columnScroll = new HashMap<>();
    private final Map<String, float[]> columnArea = new HashMap<>();
    /** Modul, dessen Einstellungen offen sind (Rechtsklick) */
    private String expanded;
    /** Schwebendes Fenster mit den Einstellungen von expanded: linke Kante seiner Spalte und Höhe seiner Zeile, daraus x, y, Breite, Höhe; null = nicht zu sehen */
    private float[] popAnchor, pop;
    private float popScroll, popGoal;
    private long popAt;
    /** Text über den Spalten: Beschreibung des Moduls unter der Maus, bei Sammel-Einträgen die Namen ihrer Module */
    private String hovered;
    /** Aufgeklappte Einstellungen sind kleiner gezeichnet: Maßstab und Ursprung, Klickflächen werden umgerechnet */
    private float zoom = 1, zoomX, zoomY;

    MenuScreen(Settings settings, Screen parent) {
        super(Text.literal("Aetheris Client"));
        this.settings = settings;
        this.parent = parent;
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    private static String moduleName(String id) {
        return tr("whitevisuals.module." + id);
    }

    /** Farbthemen: Akzent (Schalter, Ränder, HUD-Elemente mit „Akzent“) und Tönung des Glases; „Eigene“ lässt beides frei */
    private static final Map<String, String[]> THEMES = Map.ofEntries(
        Map.entry("midnight", new String[] {"#8fc4ff", "#000000"}), Map.entry("ocean", new String[] {"#4fe3ff", "#062a3a"}), Map.entry("sakura", new String[] {"#ff9ccf", "#2a0a1c"}),
        Map.entry("emerald", new String[] {"#4dff88", "#06241a"}), Map.entry("sunset", new String[] {"#ff9a3d", "#2a1206"}), Map.entry("violet", new String[] {"#a98bff", "#160a2e"}),
        Map.entry("ruby", new String[] {"#ff4d5e", "#2a0608"}), Map.entry("mono", new String[] {"#ffffff", "#000000"}), Map.entry("thcoral", new String[] {"#ff7f5c", "#2a100a"}),
        Map.entry("thamber", new String[] {"#ffb020", "#241804"}), Map.entry("thlime", new String[] {"#9be24a", "#122006"}), Map.entry("thteal", new String[] {"#2fd6b4", "#04221e"}));

    private void theme(String id) {
        String[] colors = THEMES.get(id);
        if (colors == null) return;
        settings.set(Catalog.ACCENT.key(), colors[0]);
        settings.set("design.glasscolor", colors[1]);
    }

    /** Sechs Spalten mit passenden Namen statt der Kategorien (nur, wenn es die sechs gibt); Cosmetics haben eine eigene Spalte */
    private static final Map<String, List<String>> GROUPS = new java.util.LinkedHashMap<>();
    static {
        GROUPS.put("interface", List.of("hud"));
        GROUPS.put("effects", List.of("effects"));
        GROUPS.put("world", List.of("world"));
        GROUPS.put("player", List.of("hand"));
        GROUPS.put("cosmetics", List.of("cosmetics"));
        GROUPS.put("utility", List.of("extra"));
    }

    private boolean grouped() {
        return Catalog.CATEGORIES.containsAll(List.of("hud", "effects", "world", "hand", "cosmetics", "extra"));
    }

    private List<String> columns() {
        return grouped() ? List.copyOf(GROUPS.keySet()) : Catalog.CATEGORIES;
    }

    /** Module einer Spalte; gesammelte stehen hintereinander, auch wenn sie aus einer anderen Kategorie kommen */
    private List<Catalog.Module> modulesOf(String column) {
        List<String> categories = grouped() ? GROUPS.getOrDefault(column, List.of()) : List.of(column);
        java.util.Set<Catalog.Module> sorted = new java.util.LinkedHashSet<>();
        for (Catalog.Module module : Catalog.MODULES.values()) {
            Catalog.Bundle bundle = Catalog.bundle(module.id());
            if (!categories.contains(bundle == null ? module.category() : bundle.category())) continue;
            if (bundle == null) sorted.add(module);
            else for (String id : bundle.modules()) sorted.add(Catalog.MODULES.get(id));
        }
        return List.copyOf(sorted);
    }

    /** Aufgeklappte Sammel-Einträge; bleiben offen, bis das Spiel endet */
    private static final java.util.Set<String> OPEN = new java.util.HashSet<>();

    private static String bundleName(Catalog.Bundle bundle) {
        return tr("whitevisuals.bundle." + bundle.id());
    }

    private long active(Catalog.Bundle bundle) {
        return bundle.modules().stream().filter(settings::chosen).count();
    }

    private static Ui.Icon columnIcon(String id) {
        return switch (id) {
            case "interface" -> Ui.Icon.LINESCREEN;
            case "effects" -> Ui.Icon.LINEEFFECTS;
            case "world" -> Ui.Icon.LINEWORLD;
            case "cosmetics" -> Ui.Icon.LINESHIRT;
            case "player", "person" -> Ui.Icon.LINEPLAYER;
            case "utility", "misc" -> Ui.Icon.LINEUTILITY;
            case "movement" -> Ui.Icon.STEPS;
            case "render" -> Ui.Icon.DROP;
            case "visuals" -> Ui.Icon.SPARK;
            default -> CATEGORY_ICONS.getOrDefault(id, Ui.Icon.SWORD);
        };
    }

    private int accent() {
        return settings.color(Catalog.ACCENT.key());
    }

    /** ClickGUI-Thema: Tönung der Glasflächen und ihre Deckkraft (Design-Menü) */
    private int panel() {
        return settings.color("design.glasscolor");
    }

    private float glass() {
        return settings.number("design.opacity") / 92f;
    }

    private boolean over(float x, float y, float w, float h) {
        float px = (pointerX - zoomX) / zoom, py = (pointerY - zoomY) / zoom;
        return px >= x && px < x + w && py >= y && py < y + h
            && (!inPane || pointerY - scroll >= paneTop && pointerY - scroll < paneBottom);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (client.world == null) MainMenu.sky(0.5f, 0.5f, 0.17f); // aus dem Hauptmenü geöffnet
        // Im Spiel bleibt die Welt klar, unscharf ist sie nur hinter den Karten (blurPanels); Sterne nur im Hauptmenü
        float appear = shown.value();
        if (live() || inWorld()) return; // Welt-Effekt live ansehen: weder Unschärfe noch Abdunkeln
        if (settings.on("design.blur") || liquid()) applyBlur(context); // der flüssige Hintergrund entsteht im selben Schritt
        float dim = settings.number("design.dim") / 50f - 1; // bis 50 gar nicht abdunkeln
        if (dim > 0) context.fill(0, 0, width, height, Ui.alpha(Ui.base(), 0.7f * dim * appear));
        if (liquid()) return; // Sterne und Wellen lägen sonst auf dem Hintergrund des Fensters
        if (client.world == null) Stars.draw(context, appear);
        if (settings.enabled("menuwaves")) waves(context); // auch im Spiel: hinter den Karten
    }

    private static final PostShader GLASS = new PostShader("panelglass");
    /** Karten des zuletzt gezeichneten Bildes in GUI-Einheiten: x, y, Breite, Höhe, Schritt, Anzahl, Breite der unteren Leiste (0 = keine), ihr y */
    private final float[] cards = new float[8];

    private void cards(float x, float y, float w, float h, float step, int count, float searchW, float searchY) {
        if (embedded) return;
        float[] now = {originX + x * scale, originY + y * scale, w * scale, h * scale, step * scale, count, searchW * scale, originY + searchY * scale};
        System.arraycopy(now, 0, cards, 0, 8);
    }

    /** Statt der Unschärfe des Spiels: nur hinter den Karten weichzeichnen, mit weichem Schatten darum; false = Spiel macht es selbst */
    public boolean blurPanels(net.minecraft.client.util.memory.ObjectAllocator pool) {
        if (cards[5] == 0) return true; // erstes Bild: noch keine Karten
        float gui = (float) client.getWindow().getScaleFactor();
        boolean silk = liquid() && editing == null && !presetsOpen;
        if (!GLASS.params(client, PostShader.share((cards[0] / width + 1) / 3) | (silk ? 255 : 0), PostShader.share(cards[1] / height) | (Ui.lightOn() ? 255 : 0), PostShader.share(cards[2] / width), PostShader.share(cards[3] / height),
            PostShader.share(cards[4] / width), PostShader.share(cards[6] / width) | Math.min(255, Math.round(BAR_H * scale * gui)), PostShader.share(cards[7] / height),
            (Math.round(cards[5]) << 16) | (Math.min(255, Math.round(CORNER * scale * gui)) << 8) | PostShader.byteOf(shown.value()),
            PostShader.share(System.currentTimeMillis() % 600_000L / 600_000.0), wallpaper(settings.get("design.wallpaper")))) return false;
        return GLASS.run(client, pool);
    }

    /** Seidenbänder hinter den Karten: Höhe im Bild, Wellenzahl, Phase, Helligkeit */
    private static final float[][] RIBBONS = {{0.74f, 5.2f, 0f, 1f}, {0.26f, 4.1f, 2.4f, 0.8f}, {0.5f, 6.3f, 4.4f, 0.55f}, {0.9f, 4.6f, 1.3f, 0.7f}, {0.1f, 5.6f, 5.5f, 0.6f}};
    private static final int STRANDS = 11, STEPS = 72;

    /**
     * Wellen: jedes Band besteht aus feinen Fäden, die sich langsam umeinander drehen (wie Seide im Wind), links weiß und nach rechts
     * in die Farbe laufend. Enden blenden aus. Alles geht in einem Rutsch in die Zeichenliste.
     */
    private void silk(DrawContext context) {
        float opacity = settings.number("menuwaves.opacity") / 100f * shown.value(), glow = settings.number("menuwaves.glow") / 100f;
        float motion = settings.number("menuwaves.motion") / 100f, pixel = 1f / (float) client.getWindow().getScaleFactor();
        float thin = Math.max(1.6f * pixel, height * 0.0028f * settings.number("menuwaves.thickness") / 100f);
        int rgb = settings.color("menuwaves.color"), count = Math.min(RIBBONS.length, Math.round(settings.number("menuwaves.count")));
        if (opacity < 0.01f) return;
        double clock = (System.currentTimeMillis() % 100_000_000L) / 1000.0 * settings.number("menuwaves.speed") / 100.0;
        float[] quads = new float[count * (STRANDS + 1) * STEPS * 28];
        int used = 0;
        for (int b = 0; b < count; b++) {
            float[] ribbon = RIBBONS[b];
            for (int strand = -1; strand < STRANDS; strand++) { // -1 = breiter, leiser Schein unter dem Band
                boolean halo = strand < 0;
                if (halo && glow <= 0) continue;
                double place = halo ? 0 : (strand / (STRANDS - 1.0) - 0.5) * 2;
                float thick = halo ? height * 0.16f : thin, strength = halo ? 0.05f * glow : strand == 0 || strand == STRANDS - 1 ? 0.42f : 0.15f;
                float px = 0, py = 0, pa = 0;
                int pc = 0;
                for (int i = 0; i <= STEPS; i++) {
                    double t = i / (double) STEPS, a = t * ribbon[1], drift = clock * 0.28 + ribbon[2];
                    double twist = Math.sin(a * 0.9 + drift * 0.8 + ribbon[2]); // wo es 0 ist, kreuzen sich die Fäden
                    double wave = Math.sin(a + drift) * 0.06 + Math.sin(a * 1.7 - drift * 0.7) * 0.03;
                    float x = (float) (t * 1.1 - 0.05) * width;
                    float y = (float) (ribbon[0] + wave * (0.5 + 0.5 * motion) + place * (0.012 + 0.05 * twist)) * height;
                    float alpha = opacity * ribbon[3] * strength * (float) Math.pow(Math.sin(Math.PI * t), 0.8);
                    int color = Ui.mix(0xFFFFFF, rgb, (float) Math.min(1, t * 1.15));
                    if (i > 0) {
                        float dx = x - px, dy = y - py, length = Math.max(0.001f, (float) Math.hypot(dx, dy)), nx = -dy / length * thick / 2, ny = dx / length * thick / 2;
                        used = corner(quads, used, px + nx, py + ny, pc, pa, 0);
                        used = corner(quads, used, x + nx, y + ny, color, alpha, 0);
                        used = corner(quads, used, x - nx, y - ny, color, alpha, 1);
                        used = corner(quads, used, px - nx, py - ny, pc, pa, 1);
                    }
                    px = x;
                    py = y;
                    pa = alpha;
                    pc = color;
                }
            }
        }
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, width, height));
    }

    private void waves(DrawContext context) {
        String style = settings.get("menuwaves.wavestyle");
        if (!style.equals("mwarcs")) silk(context);
        if (!style.equals("mwsilk")) arcs(context);
    }

    /**
     * Große Lichtbögen, je Zeile: Mitte x, Mitte y, Radius, Winkel von/bis (Grad), Helligkeit, Breite, Phase; gemessen an einem Bild mit 1280 × 720.
     */
    private static final float[][] ARCS = {
        {-203, 588, 367, -64, 32, 1f, 1.25f, 0f},          // links: dicker Bogen vom Rand nach unten
        {597, 1618, 1458, -85, -57, 0.9f, 1f, 1.7f},       // rechts oben: flacher Bogen hinter dem Menü
        {-2440, -3967, 5052, 50.3f, 58.8f, 0.8f, 0.85f, 3.1f}, // lange, fast gerade Linie von oben schräg nach links
        {-149, 1420, 1396, -46, -24, 0.85f, 1f, 4.4f},     // rechts unten
        {-144, 1448, 1052, -61, -40, 0.55f, 0.8f, 5.6f}};  // Mitte unten, leise
    private static final int ARC_STEPS = 96;

    /** Wellen „Bögen“: weiter Schein, weicher Rand und heller Kern je Bogen, dazu ein leiser Ring, der beim Suchfeld aufgeht */
    private void arcs(DrawContext context) {
        float opacity = settings.number("menuwaves.opacity") / 100f * shown.value(), thick = settings.number("menuwaves.thickness") / 100f;
        float glow = settings.number("menuwaves.glow") / 100f, motion = settings.number("menuwaves.motion") / 100f;
        if (opacity < 0.01f) return;
        int rgb = settings.color("menuwaves.color"), count = Math.min(ARCS.length, Math.round(settings.number("menuwaves.count")));
        float pixel = 1f / (float) client.getWindow().getScaleFactor(), fit = Math.max(width / 1280f, height / 720f);
        double clock = (System.currentTimeMillis() % 100_000_000L) / 1000.0 * settings.number("menuwaves.speed") / 100.0;
        float[] quads = new float[(count + 1) * 3 * ARC_STEPS * 28];
        int used = 0;
        for (int n = 0; n <= count; n++) {
            boolean ring = n == count;
            float[] arc = ARCS[ring ? 0 : n];
            double drift = clock * 0.22 + arc[7];
            float phase = (float) (clock / 4 % 1), cx, cy, rx, ry, alpha, core;
            double from, span;
            if (ring) {
                cx = width / 2f + 130 * fit;
                cy = height / 2f + 115 * fit;
                rx = (30 + phase * 70) * fit;
                ry = rx * 0.32f;
                alpha = opacity * 0.5f * (float) Math.pow(1 - phase, 1.6) * Math.min(1, phase * 6);
                core = 1.6f * pixel;
                from = 0;
                span = Math.PI * 2;
            } else {
                cx = width / 2f + (arc[0] - 640 + 14 * motion * (float) Math.sin(drift)) * fit;
                cy = height / 2f + (arc[1] - 360 + 10 * motion * (float) Math.cos(drift * 0.8)) * fit;
                rx = ry = arc[2] * fit * (1 + 0.012f * motion * (float) Math.sin(drift * 1.3));
                alpha = opacity * arc[5];
                core = Math.max(1.5f * pixel, height * 0.0065f * thick * arc[6]);
                from = Math.toRadians(arc[3] + 1.4f * motion * (float) Math.sin(drift * 0.6));
                span = Math.toRadians(arc[4] - arc[3]);
            }
            for (int layer = 0; layer < 3; layer++) { // Schein, Rand, Kern
                float wide = core * (layer == 0 ? 9 : layer == 1 ? 3.4f : 1.5f), strength = layer == 0 ? 0.1f * glow : layer == 1 ? 0.26f : 0.75f;
                int color = layer == 2 ? Ui.mix(rgb, 0xFFFFFF, 0.45f) : rgb;
                if (strength <= 0) continue;
                for (int i = 0; i < ARC_STEPS; i++) {
                    for (int k = 0; k < 4; k++) { // außen, außen weiter, innen weiter, innen
                        boolean next = k == 1 || k == 2, inner = k >= 2;
                        double t = (i + (next ? 1 : 0)) / (double) ARC_STEPS, a = from + span * t;
                        float r = (inner ? -wide : wide) / 2;
                        float along = ring ? 1 : (float) (Math.pow(Math.max(0, Math.sin(Math.PI * t)), 0.7) * (0.7 + 0.3 * Math.cos(t * 6.28 - drift * 0.8)));
                        used = corner(quads, used, cx + (float) Math.cos(a) * (rx + r), cy + (float) Math.sin(a) * (ry + r), color, Math.min(1, alpha * strength * along), inner ? 1 : 0);
                    }
                }
            }
        }
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, width, height));
    }

    /** Eine Ecke für FlatQuads; u liegt im Linienteil der Schein-Textur, v läuft quer zur Linie */
    private static int corner(float[] quads, int at, float x, float y, int rgb, float alpha, float v) {
        quads[at++] = x;
        quads[at++] = y;
        quads[at++] = 0;
        quads[at++] = Float.intBitsToFloat(rgb & 0xFFFFFF);
        quads[at++] = alpha;
        quads[at++] = 0.65f;
        quads[at++] = v;
        return at;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        spots.clear();
        fields.clear();
        shown.target(closing ? 0 : 1);
        float appear = shown.value();
        if (closing && shown.done()) {
            client.setScreen(parent);
            return;
        }
        Ui.fade = appear;
        boolean light = Ui.light;
        Ui.light = Ui.lightOn();
        try {
            if (presetsOpen || editing != null) detail(context, mouseX, mouseY, appear);
            else {
                settings.preview = null;
                float finder = glide("finder", searching);
                Ui.fade = appear * (1 - 0.75f * finder); // hinter dem Suchfenster tritt das Menü zurück
                if (cardLayout()) cardBoard(context, mouseX, mouseY, appear);
                else board(context, mouseX, mouseY, appear);
                Ui.fade = appear * finder;
                if (finder > 0.01f) finder(context, mouseX, mouseY, finder);
                Ui.fade = appear;
                renderPanel(context, mouseX, mouseY, delta);
            }
        } finally {
            Ui.light = light;
            Ui.fade = 1;
        }
    }

    private void place(float w, float h, float appear, int mouseX, int mouseY) {
        placedW = w;
        placedH = h;
        // Mittig: 70 % der Breite oder 76 % der Höhe, je nachdem, was zuerst erreicht ist
        // Öffnen wächst von 86 % mit einem kleinen Überschwinger auf 100 %, Schließen schrumpft ohne Überschwinger zurück
        float pop = 0.86f + 0.14f * appear + (closing ? 0 : 0.035f * (float) Math.sin(Math.PI * appear));
        // eingebettet (Fenster über den Spalten): das Fenster ist schon im Menü-Maßstab, also nur einpassen
        // Menügröße (Design): ab 100 % darf das Menü bis fast an den Rand
        float size = settings.number("design.menusize") / 100f;
        float share = 0.7f * Math.max(1, w / (5 * COLUMN + 4 * GAP)); // mehr als fünf Spalten: breiter statt kleiner
        scale = embedded ? Math.min(1f, Math.min(width / w, height / h)) * pop : Math.min(width * Math.min(0.97f, share * size) / w, height * Math.min(0.97f, (h == H ? 0.62f : 0.76f) * size) / h) * pop; // Einstellungen kleiner als die Spalten
        originX = (width - w * scale) / 2;
        originY = (height - h * scale) / 2;
        pointerX = (mouseX - originX) / scale;
        pointerY = (mouseY - originY) / scale;
        if (inPanel(mouseX, mouseY) || searching) pointerX = pointerY = -9999; // offenes Fenster: Zeilen darunter reagieren nicht
    }

    /** Spalten: je Kategorie eine Glaskarte, Suche darunter */
    private void board(DrawContext context, int mouseX, int mouseY, float appear) {
        List<String> columns = columns();
        int count = columns.size();
        float total = count * COLUMN + (count - 1) * GAP, columnHeight = HEAD + LIST, top = ABOUT;
        place(total, top + columnHeight + DOCK + BAR_H, appear, mouseX, mouseY);
        // offenes Fenster (Configs, Freunde …): die Spalten weichen ihm ganz, statt dunkel darunter zu liegen
        float open = panelScreen == null ? 0 : panelShown.value(), before = Ui.fade;
        if (open > 0.5f) {
            float[] r = panelRect();
            cards(r[0], r[1], r[2], r[3], 0, 1, BAR_W, top + columnHeight + DOCK);
        } else cards(0, top, COLUMN, columnHeight, COLUMN + GAP, count, BAR_W, top + columnHeight + DOCK);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(originX, originY);
        context.getMatrices().scale(scale, scale);

        float x = 0, realX = pointerX, realY = pointerY;
        boolean inPop = pop != null && pointerX >= pop[0] && pointerX < pop[0] + pop[2] && pointerY >= pop[1] && pointerY < pop[1] + pop[3];
        if (inPop) pointerX = pointerY = -9999; // unter dem Einstellungsfenster reagiert nichts
        popAnchor = null;
        hovered = null;
        Ui.fade = before * (1 - open);
        if (open < 0.99f) for (String id : columns) {
            slab(context, x, top, COLUMN, columnHeight, appear);
            List<Catalog.Module> modules = modulesOf(id);
            String title = tr("whitevisuals.category." + id);
            float tx = x + (COLUMN - Ui.boldWidth(title) * TITLE - 9.5f) / 2;
            Ui.icon(context, columnIcon(id), tx, top + 5.8f, 7, 0xC8FFFFFF);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(tx + 9.5f, top + 9.3f - 4.3f * TITLE);
            context.getMatrices().scale(TITLE, TITLE);
            Ui.bold(context, title, 0, 0, 0xFFF2F4FF);
            context.getMatrices().popMatrix();
            // Liste der Spalte, scrollt für sich
            paneX = x + 5;
            paneW = COLUMN - 10;
            paneTop = top + HEAD;
            paneBottom = top + HEAD + LIST;
            columnArea.put(id, new float[] {x, top, COLUMN, columnHeight});
            scroll = columnScroll.getOrDefault(id, 0f);
            context.enableScissor(Math.round(paneX - 2), Math.round(paneTop), Math.round(paneX + paneW + 2), Math.round(paneBottom));
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0, -scroll);
            pointerY += scroll;
            inPane = true;
            float y = paneTop;
            for (Catalog.Module module : modules) {
                String name = moduleName(module.id());
                Catalog.Bundle bundle = Catalog.bundle(module.id());
                if (bundle != null) {
                    if (bundle.modules().get(0).equals(module.id())) {
                        bundleRow(context, bundle, paneX, y);
                        y += ROW;
                    }
                    if (!OPEN.contains(bundle.id())) continue;
                }
                if (reveals(module)) columnScroll.put(id + "#goal", Math.max(0, y - paneTop - LIST / 3f));
                float inset = bundle != null ? 5 : 0; // gesammelt: schmaler
                paneX += inset;
                paneW -= inset * 2;
                row(context, module, name, paneX, y, false);
                if (module.id().equals(expanded)) popAnchor = new float[] {x, y - scroll};
                y += ROW;
                paneX -= inset;
                paneW += inset * 2;
            }
            inPane = false;
            pointerY -= scroll;
            context.getMatrices().popMatrix();
            context.disableScissor();
            float room = paneBottom - paneTop, content = y - paneTop;
            float goal = Math.max(0, Math.min(columnScroll.getOrDefault(id + "#goal", 0f), content - room));
            columnScroll.put(id + "#goal", goal);
            columnScroll.put(id, scroll + (goal - scroll) * 0.35f);
            // schmale Leiste nur, solange die Maus über der Spalte ist
            if (content > room && over(x, top, COLUMN, columnHeight)) {
                float bar = Math.max(10, room * room / content), at = paneTop + (room - bar) * scroll / (content - room);
                Ui.round(context, x + COLUMN - 3, at, 1.2f, bar, 0.6f, 0x40FFFFFF);
            }
            x += COLUMN + GAP;
        }
        Ui.fade = before;
        dock(context, total, top + columnHeight + DOCK, appear);
        pointerX = realX;
        pointerY = realY;
        if (open < 0.5f && !searching) {
            caption(context, total, top);
            popup(context, total, top, columnHeight);
        } else pop = null;
        context.getMatrices().popMatrix();
    }

    /** Beschreibung des Moduls unter der Maus, mittig über den Spalten; immer weiß, weil dahinter die Welt liegt */
    private void caption(DrawContext context, float total, float top) {
        if (hovered == null) return;
        List<String> lines = wrap(hovered, total * 0.72f);
        boolean light = Ui.light;
        Ui.light = false;
        int count = Math.min(2, lines.size());
        for (int i = 0; i < count; i++) {
            String line = lines.get(i) + (i == 1 && lines.size() > 2 ? " …" : "");
            float lx = (total - Ui.width(line)) / 2f, ly = top - 7 - (count - i) * 10;
            Ui.text(context, line, lx + 0.5f, ly + 0.6f, 0x90000000);
            Ui.text(context, line, lx, ly, WHITE);
        }
        Ui.light = light;
    }

    private static final int POP_W = 138, POP_HEAD = 19;

    /** Einstellungen des aufgeklappten Moduls als kleines Fenster neben seiner Spalte, scrollt für sich */
    private void popup(DrawContext context, float total, float top, float room) {
        Catalog.Module module = expanded == null ? null : Catalog.MODULES.get(expanded);
        if (module == null || popAnchor == null) {
            pop = null;
            return;
        }
        float content = cardHeights.getOrDefault("inline:" + module.id(), 60f) * TEXT, h = Math.min(room, POP_HEAD + content + 7), view = h - POP_HEAD - 4;
        float x = popAnchor[0] + COLUMN + 3;
        if (x + POP_W > total) x = popAnchor[0] - POP_W - 3;
        float y = Math.max(top, Math.min(top + room - h, popAnchor[1] - 2));
        pop = new float[] {x, y, POP_W, h};
        float before = Ui.fade, grown = Math.min(1, (System.currentTimeMillis() - popAt) / 140f);
        Ui.fade = before * grown;
        boolean light = Ui.light;
        Ui.light = false;
        for (int i = 4; i > 0; i--) Ui.round(context, x - i * 1.5f, y - i * 1.5f + 2, POP_W + i * 3, h + i * 3, 9 + i * 1.5f, light ? 0x0CA04868 : 0x16000000);
        Ui.light = light;
        Ui.round(context, x, y, POP_W, h, 8, light ? Ui.alpha(Ui.matte(), 0.99f) : 0xFA0C0D11);
        Ui.outline(context, x, y, POP_W, h, 8, 0x1EFFFFFF);
        spot(x, y, POP_W, h, false, NOTHING);
        String title = Ui.fit(moduleName(module.id()), (POP_W - 44) / TITLE);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x + (POP_W - Ui.boldWidth(title) * TITLE) / 2, y + 9.8f - 4.3f * TITLE);
        m.scale(TITLE, TITLE);
        Ui.bold(context, title, 0, 0, WHITE);
        m.popMatrix();
        toggle(context, x + POP_W - 20, y + 5.6f, 1, glide(module.id(), settings.chosen(module.id())));
        spot(x + POP_W - 22, y + 2, 20, 15, false, (px, py, b) -> toggle(module.id()));
        Ui.round(context, x + 8, y + POP_HEAD - 1, POP_W - 16, 0.6f, 0, 0x1CFFFFFF);
        popGoal = Math.max(0, Math.min(popGoal, content - view));
        popScroll += (popGoal - popScroll) * 0.35f;
        paneX = x + 4;
        paneW = POP_W - 8;
        paneTop = y + POP_HEAD;
        paneBottom = paneTop + view;
        scroll = popScroll;
        context.enableScissor((int) Math.floor(x), Math.round(paneTop), (int) Math.ceil(x + POP_W), Math.round(paneBottom));
        m.pushMatrix();
        m.translate(0, -scroll);
        pointerY += scroll;
        inPane = true;
        inline(context, module, paneTop);
        inPane = false;
        pointerY -= scroll;
        m.popMatrix();
        context.disableScissor();
        if (content > view + 1) {
            float bar = Math.max(10, view * view / content), at = paneTop + (view - bar) * popScroll / (content - view);
            Ui.round(context, x + POP_W - 3, at, 1.2f, bar, 0.6f, 0x50FFFFFF);
        }
        Ui.fade = before;
    }

    /** Text in anderer Größe, y ist die Mitte der Zeile */
    static void sized(DrawContext context, String text, float x, float y, float size, int argb) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y - 4.3f * size);
        context.getMatrices().scale(size, size);
        Ui.text(context, text, 0, 0, argb);
        context.getMatrices().popMatrix();
    }

    /** Mattes Glas: die Milchigkeit und das feine Korn kommen aus dem Shader (panelglass), hier nur die Tönung; kein Rand, die Karte hebt sich durch ihren Schatten ab */
    private void slab(DrawContext context, float x, float y, float w, float h, float appear) {
        boolean frosted = settings.on("design.blur") && client.world != null;
        if (Ui.light) {
            Ui.light = false;
            Ui.round(context, x, y, w, h, Math.min(CORNER, h / 2), Ui.alpha(Ui.paper(), Math.min(1, (frosted ? 0.9f : 0.95f) * glass()) * appear));
            Ui.light = true;
            return;
        }
        Ui.round(context, x, y, w, h, Math.min(CORNER, h / 2), Ui.alpha(Ui.mix(0x0E0F12, panel(), panel() == 0 ? 0 : 0.35f), Math.min(1, (frosted ? 0.8f : 0.9f) * glass()) * appear));
    }

    /** Configs, Design usw. als Symbole links in der Leiste */
    private void shortcuts(DrawContext context, float x, float y, List<RailItem> items) {
        float step = (RAIL_W - 6f) / 3;
        x += 3;
        for (RailItem item : items) {
            boolean hover = over(x, y, step, BAR_H), open = item.id().equals(panelId) && panelScreen != null;
            if (hover || open) Ui.round(context, x + 0.5f, y + 2, step - 1, BAR_H - 4, 5, open ? 0x2EFFFFFF : 0x18FFFFFF);
            Ui.icon(context, item.icon(), x + step / 2 - 3.5f, y + BAR_H / 2f - 3.5f, 7, hover || open ? WHITE : 0xA0FFFFFF);
            if (hover) tip(context, item.label(), x + step / 2, y);
            spot(x, y, step, BAR_H, false, (px, py, b) -> openPanel(item.id(), 24));
            x += step;
        }
    }

    private static void tip(DrawContext context, String text, float middle, float y) {
        sized(context, text, middle - Ui.width(text) * 0.8f / 2f, y + BAR_H + 6, 0.8f, WHITE);
    }

    /* ---------- Unter den Spalten: Suche in der Mitte, rechts die Symbole ---------- */

    /** Drei schwebende Pillen mit je 7 Abstand: Symbole, Suche, Symbole; die Maße stehen genauso in panelglass.fsh. ABOUT = Platz für die Beschreibung über den Spalten */
    private static final int RAIL_W = 58, SEARCH_W = 118, BAR_W = RAIL_W * 2 + SEARCH_W + 14, BAR_H = 17, DOCK = 14, ABOUT = 26;
    private boolean dockOpen;

    private void dock(DrawContext context, float full, float y, float appear) {
        float x = (full - BAR_W) / 2, right = x + BAR_W;
        slab(context, x, y, RAIL_W, BAR_H, appear);
        slab(context, right - RAIL_W, y, RAIL_W, BAR_H, appear);
        List<RailItem> items = railItems();
        shortcuts(context, x, y, items.subList(0, 3));
        // Suche: ein Klick oder Strg + F öffnet das Suchfenster
        float sx = x + RAIL_W + 7;
        slab(context, sx, y, SEARCH_W, BAR_H, appear);
        boolean near = over(sx, y, SEARCH_W, BAR_H);
        String find = Ui.fit(tr("whitevisuals.search") + "  (Ctrl + F)", (SEARCH_W - 10) / TEXT);
        sized(context, find, sx + (SEARCH_W - Ui.width(find) * TEXT) / 2, y + BAR_H / 2f, TEXT, near ? WHITE : 0xA8FFFFFF);
        spot(sx, y, SEARCH_W, BAR_H, false, (px, py, b) -> openSearch());
        // rechts: Events, hell oder dunkel, Zahnrad
        float rx = right - RAIL_W;
        shortcuts(context, rx, y, items.subList(3, 4));
        float step = (RAIL_W - 6f) / 3;
        for (int i = 1; i < 3; i++) {
            float ix = rx + 3 + i * step;
            boolean gear = i == 2, hover = over(ix, y, step, BAR_H), lit = gear && dockOpen;
            if (hover || lit) Ui.round(context, ix + 0.5f, y + 2, step - 1, BAR_H - 4, 5, lit ? 0x2EFFFFFF : 0x18FFFFFF);
            Ui.icon(context, gear ? Ui.Icon.GEAR : Ui.Icon.SUN, ix + step / 2 - 3.5f, y + BAR_H / 2f - 3.5f, 7, hover || lit ? WHITE : 0xA0FFFFFF);
            if (hover && !gear) tip(context, tr("whitevisuals.option.light"), ix + step / 2, y);
            spot(ix, y, step, BAR_H, false, (px, py, b) -> {
                if (gear) dockOpen = !dockOpen;
                else settings.set("design.light", settings.on("design.light") ? "off" : "on");
            });
        }
        if (dockOpen) dockPanel(context, right, y, appear);
    }

    /** Kleine Karte über dem Zahnrad: das Aussehen des Menüs selbst, jede Zeile ein Schalter */
    private void dockPanel(DrawContext context, float full, float bottom, float appear) {
        String[][] rows = {{"design.light", tr("whitevisuals.option.light")}, {"mlcards", tr("whitevisuals.option.menulayout") + ": " + tr("whitevisuals.choice.mlcards")}, {"mlliquid", tr("whitevisuals.option.menulayout") + ": " + tr("whitevisuals.choice.mlliquid")}, {"design.blur", tr("whitevisuals.option.blur")}, {"menuwaves", moduleName("menuwaves")}, {"design.glassmode", tr("whitevisuals.option.glassmode")},
            {"design.stars", tr("whitevisuals.option.stars")}, {"design.glare", tr("whitevisuals.option.glare")}};
        float w = 128, h = rows.length * 16 + 43, x = full - w, y = bottom - h - 4;
        Ui.round(context, x, y, w, h, 10, Ui.alpha(0x0B0B0F, 0.99f * appear)); // liegt über den Spalten: kräftiger Grund
        Ui.outline(context, x, y, w, h, 10, 0x2EFFFFFF);
        spot(x, y, w, h, false, NOTHING); // Klicks neben den Zeilen nicht an die Module darunter geben
        float ry = y + 4;
        for (String[] row : rows) {
            String key = row[0];
            boolean module = key.equals("menuwaves"), layout = key.startsWith("ml");
            boolean on = layout ? settings.get("design.menulayout").equals(key) : module ? settings.chosen(key) : settings.on(key);
            if (over(x + 3, ry, w - 6, 16)) Ui.round(context, x + 3, ry, w - 6, 16, 6, 0x14FFFFFF);
            Ui.text(context, Ui.fit(row[1], w - 36), x + 9, ry + 4, on ? WHITE : SOFT);
            toggle(context, x + w - 22, ry + 3.5f, on ? 1 : 0.35f, glide("dock:" + key, on));
            spot(x + 3, ry, w - 6, 16, false, (px, py, b) -> {
                if (layout) settings.set("design.menulayout", on ? "mlcolumns" : key); // zweite Ansicht: Karten mit allen Einstellungen
                else if (module) settings.toggle(key);
                else settings.set(key, on ? "off" : "on");
            });
            ry += 16;
        }
        // Größe in Schritten: ein Regler würde das Menü unter der Maus wegziehen
        int size = Math.round(settings.number("design.menusize"));
        Ui.text(context, tr("whitevisuals.option.menusize"), x + 9, ry + 5, WHITE);
        String shown = size + " %";
        Ui.text(context, shown, x + w - 34 - Ui.width(shown) / 2f, ry + 5, WHITE);
        for (int step : new int[] {-10, 10}) {
            float bx = step < 0 ? x + w - 67 : x + w - 20;
            Ui.round(context, bx, ry + 2, 14, 13, 6, over(bx, ry + 2, 14, 13) ? 0x33FFFFFF : 0x1AFFFFFF);
            Ui.bold(context, step < 0 ? "–" : "+", bx + 7 - Ui.boldWidth(step < 0 ? "–" : "+") / 2f, ry + 4.5f, WHITE);
            spot(bx, ry + 2, 14, 13, false, (px, py, b) -> {
                settings.set("design.menusize", String.valueOf(Math.max(60, Math.min(160, size + step))));
            });
        }
        ry += 18;
        button(context, x + 4, ry + 2, w - 8, tr("whitevisuals.design.more"), () -> {
            dockOpen = false;
            openPanel("design", 24);
        });
    }

    /** Weicher Übergang eines Schalters, 0 = aus, 1 = an */
    private float glide(String key, boolean on) {
        float value = switches.getOrDefault(key, on ? 1f : 0f);
        value += ((on ? 1 : 0) - value) * 0.28f;
        switches.put(key, value);
        return value;
    }

    /* ---------- Seitenleiste: Configs, Design, Gruppe, Events ---------- */

    /** Fenster, das rechts aus der Seitenleiste fährt: Inhalt, gewählter Eintrag, Höhe seines Knopfs, Ausfahr-Animation */
    private Screen panelScreen;
    private String panelId;
    private float panelAnchor;
    private Anim panelShown = new Anim(260, 0, true);
    /** In einem Fenster der Seitenleiste eingebettet: „Zurück“ schließt das Fenster statt zur Modulauswahl zu gehen */
    private boolean embedded, embeddedDone;

    private record RailItem(String id, Ui.Icon icon, String label) {}

    private List<RailItem> railItems() {
        return List.of(new RailItem("configs", Ui.Icon.LINECONFIGS, "Configs"), new RailItem("design", Ui.Icon.LINEDROP, "Design"),
            new RailItem("group", Ui.Icon.LINEGROUP, tr("whitevisuals.group.title")), new RailItem("events", Ui.Icon.CALENDAR, tr("whitevisuals.events.title")));
    }

    /** Eintrag öffnen: als Fenster rechts vom Knopf; erneuter Klick schließt */
    private void openPanel(String id, float anchor) {
        if (id.equals(panelId) && panelScreen != null) {
            closePanel();
            return;
        }
        Screen screen = switch (id) {
            case "group" -> new GroupScreen(this);
            case "events" -> new EventsScreen(this);
            default -> { // Configs und Design: dieselbe Ansicht wie bisher, nur eingebettet
                MenuScreen inner = new MenuScreen(settings, this);
                inner.embedded = true;
                if (id.equals("configs")) inner.showConfigs();
                else inner.editing = DESIGN;
                yield inner;
            }
        };
        panelScreen = screen;
        panelId = id;
        panelAnchor = anchor;
        panelShown = new Anim(260, 0, true);
        panelShown.target(1);
        float[] r = panelRect();
        screen.init(Math.round(r[2]), Math.round(r[3])); // in Menü-Einheiten: Inhalt so groß wie die Spalten
    }

    /** true, wenn screen gerade als Fenster in diesem Menü steckt (dann zeichnet es keine eigene Karte) */
    boolean hosts(net.minecraft.client.gui.screen.Screen screen) {
        return panelScreen == screen;
    }

    /** Für eingebettete Fenster: liegt schon das Glas des Menüfensters darunter? */
    static boolean embeddedNow(net.minecraft.client.gui.screen.Screen screen) {
        return net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof MenuScreen menu && menu.hosts(screen);
    }

    private void closePanel() {
        panelShown.target(0);
    }

    /** Fenster in Menü-Einheiten: rechts über den Symbolen, so hoch wie die Spalten, höchstens 330 breit */
    private float[] panelRect() {
        if (cardLayout()) return new float[] {CARD_SIDE + 6, CARD_TOP + 2, CARD_W - CARD_SIDE - 12, CARD_H - CARD_TOP - 8};
        return new float[] {(columns().size() * (COLUMN + GAP) - GAP - PANEL_W) / 2f, 0, PANEL_W, HEAD + LIST};
    }

    private static final int PANEL_W = 330;

    /** Bildschirm-Punkt → Punkt im Fenster (Menü-Einheiten) */
    private double[] toPanel(double x, double y) {
        float[] r = panelRect();
        return new double[] {(x - originX) / scale - r[0], (y - originY) / scale - r[1]};
    }

    /** Fenster zeichnen: fährt von links aus der Leiste heraus (Breite wächst, Inhalt gleitet mit und blendet ein) */
    private void renderPanel(DrawContext context, int mouseX, int mouseY, float delta) {
        if (panelScreen == null) return;
        float t = panelShown.value();
        if (t <= 0.001f && panelShown.done()) {
            panelScreen = null;
            panelId = null;
            return;
        }
        if (panelScreen instanceof MenuScreen inner && inner.embeddedDone) {
            inner.embeddedDone = false;
            closePanel();
        }
        float[] r = panelRect();
        context.createNewRootLayer();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(originX, originY);
        matrices.scale(scale, scale);
        matrices.translate(r[0] - (1 - t) * 24, r[1]);
        context.enableScissor(-2, -2, Math.round(r[2] * t) + 2, Math.round(r[3]) + 2); // Breite wächst beim Ausfahren
        float fade = Ui.fade;
        Ui.fade = fade * t;
        try {
            // dasselbe Glas wie die Spalten; die sind darunter ausgeblendet (siehe board), nichts scheint doppelt durch
            if (!cardLayout()) slab(context, 0, 0, r[2], r[3], t);
            else if (liquid()) plate(context, 0, 0, r[2], r[3], CORNER);
            double[] at = toPanel(mouseX, mouseY);
            panelScreen.render(context, (int) Math.round(at[0]), (int) Math.round(at[1]), delta);
        } finally {
            Ui.fade = fade;
            context.disableScissor();
            matrices.popMatrix();
        }
    }

    private boolean inPanel(double x, double y) {
        if (panelScreen == null || panelShown.value() < 0.5f) return false;
        float[] r = panelRect();
        double[] at = toPanel(x, y);
        return at[0] >= 0 && at[0] < r[2] && at[1] >= 0 && at[1] < r[3];
    }

    private Click shifted(Click click) {
        double[] at = toPanel(click.x(), click.y());
        return new Click(at[0], at[1], click.buttonInfo());
    }

    /** Breite der Vorschau rechts neben den Einstellungen eines Cosmetics */
    private static final int PREVIEW = 112;
    private float previewYaw = 200, dragAnchor;
    private long lastDrag, changedAt;
    private String lastLook = "";

    private boolean previewing() {
        return !presetsOpen && editing != null && editing != DESIGN && client.player != null
            && ("cosmetics".equals(Catalog.HOME.get(editing.id())) || bars() || flat() || flies() || stage() != null);
    }

    /** Vorschau im Flug: Elytra-Designs und Flugspuren an der fliegenden Figur */
    private boolean flies() {
        return editing.id().equals("elytraskin") || editing.id().equals("flighttrails");
    }

    /** Effekt, der in der Vorschau an der Figur in einer Schleife abläuft; null = keiner */
    private String stage() {
        return editing != null && Visuals.effects != null && Visuals.effects.stageLoop(editing.id()) >= 0 ? editing.id() : null;
    }

    /** Cosmetics und Effekte: die Kamera fährt zum echten Spieler, das Fenster weicht nach rechts */
    private boolean inWorld() {
        return previewing() && !bars() && !flat();
    }

    /** Beginn der laufenden Vorschau: Öffnen des Moduls oder letzte Änderung einer Einstellung */
    private long stageStart() {
        return Math.max(editedAt, changedAt);
    }

    private long editedAt;
    /** Skin der Figur im Vorschau-Flug (vom Nutzer gewählt) */
    private static final net.minecraft.util.AssetInfo.TextureAsset FLYER = new net.minecraft.util.AssetInfo.TextureAssetInfo(net.minecraft.util.Identifier.of("whitevisuals", "preview/flyer"));

    /** Vorschau ohne Figur: ein HUD-Element */
    private boolean flat() {
        return editing != null && Visuals.hud != null && Visuals.hud.hasPreview(editing.id());
    }

    /** Effekte in der Welt (Rahmen, Hitboxen, Partikel, Himmel …): solange ihre Einstellungen offen sind, bleibt die Welt dahinter klar */
    private boolean live() {
        // jedes Modul ohne eigene Vorschau (Effekte, Welt, Hand, Extras): live im Spiel neben dem Fenster
        return !presetsOpen && editing != null && editing != DESIGN && !embedded && client.world != null && !previewing();
    }

    /** Leben, Hunger, Rüstung: Vorschau der Symbole statt der Figur */
    private boolean bars() {
        return editing != null && editing.id().equals("statusbars");
    }

    /**
     * Vorschau neben dem Fenster: HUD-Element oder Symbole der Statusleiste.
     * Alles andere steht auf der Bühne (PreviewCam, Studio).
     */
    private void preview(DrawContext context, float appear) {
        float x = W + 6;
        Ui.round(context, x, 0, PREVIEW, H, CORNER, Ui.alpha(Ui.matte(), Math.min(1, 0.82f * glass()) * appear));
        Ui.bold(context, tr("whitevisuals.preview"), x + 12, 11, WHITE);
        if (flat()) { // HUD-Element, mittig
            Visuals.hud.preview(context, client, editing.id(), x + 8, 32, PREVIEW - 16, H - 52);
            return;
        }
        if (bars()) { // Beispielwerte im gewählten Stil, zweifach vergrößert
            var matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(x + (PREVIEW - 81 * 1.2f) / 2f, 40);
            matrices.scale(1.2f, 1.2f);
            StatusBars.preview(context, 0, 0);
            matrices.popMatrix();
        }
    }

    /** Waagrechter Weg der Maus seit dem vorigen Bild beim Ziehen */
    private float dragged(float px) {
        long now = System.currentTimeMillis();
        float moved = now - lastDrag > 120 ? 0 : px - dragAnchor;
        dragAnchor = px;
        lastDrag = now;
        return moved;
    }

    /** Eine Einstellung geändert: die Vorschau beginnt von vorn */
    private void restartOnChange() {
        StringBuilder look = new StringBuilder(editing.id());
        for (var option : editing.options()) look.append('|').append(settings.get(option.key()));
        if (!look.toString().equals(lastLook)) {
            if (lastLook.startsWith(editing.id() + "|")) changedAt = System.currentTimeMillis();
            lastLook = look.toString();
        }
    }

    /** Spieler in die Vorschau (Bildschirm-Koordinaten, nach dem Zurücksetzen der Matrix) */
    private void previewFigure(DrawContext context) {
        var player = client.player;
        int x1 = 0, x2 = Math.round(originX) - 6, y1 = 0, y2 = height; // der ganze freie Platz links vom Fenster
        double seconds = (System.currentTimeMillis() - stageStart()) / 1000.0, flight = seconds % WorldFx.FLIGHT;
        float view = previewYaw + 12 * (float) Math.sin(seconds / 2.4), tilt = -28; // die Kamera pendelt leicht
        WorldFx.Flight path = WorldFx.flightAt(flight);
        var state = client.getEntityRenderDispatcher().getAndUpdateRenderState(player, 1f);
        if (state instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState living) {
            living.bodyYaw = view;
            living.relativeHeadYaw = 0;
            living.pitch = 0;
            living.displayName = null;
            living.invisible = false;
        }
        if (state instanceof net.minecraft.client.render.entity.state.PlayerEntityRenderState glider) fly(glider, player, flight, path);
        float size = Math.min((x2 - x1) / 4.6f, (y2 - y1) / 4.2f);
        // Welt-Cosmetics und Effekte flach dazu: Hinteres vor der Figur zeichnen, Vorderes danach darüber
        float[] quads = Visuals.effects == null ? new float[0]
            : Visuals.effects.previewQuads(client, player.getYaw() - view, tilt, flight);
        float cx = (x1 + x2) / 2f, cy = (y1 + y2) / 2f;
        float[] back = new float[quads.length], front = new float[quads.length];
        int backEnd = 0, frontEnd = 0;
        for (int q = 0; q + 28 <= quads.length; q += 28) {
            float depth = (quads[q + 2] + quads[q + 9] + quads[q + 16] + quads[q + 23]) / 4;
            float[] target = depth > 0 ? back : front;
            int at = depth > 0 ? backEnd : frontEnd;
            for (int k = 0; k < 28; k += 7) {
                target[at + k] = cx + quads[q + k] * size;
                target[at + k + 1] = cy - quads[q + k + 1] * size;
                System.arraycopy(quads, q + k + 2, target, at + k + 2, 5);
            }
            if (depth > 0) backEnd += 28; else frontEnd += 28;
        }
        var clip = new net.minecraft.client.gui.ScreenRect(x1, y1, x2 - x1, y2 - y1); // nie über das Fenster
        FlatQuads.add(context, back, 0, backEnd, Ui.fade, clip);
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(tilt));
        // Füße der Figur, von der Bildmitte aus gesehen
        double heading = Math.toRadians(view), along = path.ahead() - path.camAhead() - 0.95 * Math.cos(path.lift());
        org.joml.Vector3f origin = new org.joml.Vector3f((float) (-Math.sin(heading) * along), (float) (path.up() - path.camUp() - 0.95 * Math.sin(path.lift())), (float) (Math.cos(heading) * along));
        context.addEntity(state, size / player.getScale(), turn.transform(origin), turn,
            new org.joml.Quaternionf().rotateX((float) Math.toRadians(-tilt)), x1, y1, x2, y2);
        if (frontEnd > 0) {
            context.createNewRootLayer();
            FlatQuads.add(context, front, 0, frontEnd, Ui.fade, clip);
        }
    }

    /** Figur im Vorschau-Flug: steht mit der Rakete in der Hand, zündet sie und fliegt; Körper und Flügel folgen dem Steigwinkel */
    private void fly(net.minecraft.client.render.entity.state.PlayerEntityRenderState glider, net.minecraft.client.network.ClientPlayerEntity player, double time, WorldFx.Flight path) {
        var skin = glider.skinTextures;
        glider.skinTextures = net.minecraft.entity.player.SkinTextures.create(FLYER, skin.cape(), skin.elytra(), net.minecraft.entity.player.PlayerSkinType.WIDE);
        glider.capeVisible = false;
        glider.id = -1; // eigene Flügel, Rucksack und Hut blieben sonst vor der Elytra
        glider.shadowPieces.clear(); // kein Boden, also auch kein Schatten darauf
        glider.isInSneakingPose = glider.isSwimming = false;
        glider.applyFlyingRotation = false;
        glider.limbSwingAmplitude = 0;
        glider.equippedHeadStack = glider.equippedLegsStack = glider.equippedFeetStack = net.minecraft.item.ItemStack.EMPTY;
        glider.equippedChestStack = new net.minecraft.item.ItemStack(net.minecraft.item.Items.ELYTRA);
        var rocket = new net.minecraft.item.ItemStack(net.minecraft.item.Items.FIREWORK_ROCKET);
        glider.mainArm = net.minecraft.util.Arm.RIGHT;
        glider.rightHandItem = rocket;
        glider.rightArmPose = net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.ITEM;
        client.getItemModelManager().updateForLivingEntity(glider.rightHandItemState, rocket, net.minecraft.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, player);
        glider.leftHandItem = net.minecraft.item.ItemStack.EMPTY;
        glider.leftArmPose = net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.EMPTY;
        glider.leftHandItemState.clear();
        glider.handSwingProgress = (float) Math.max(0, Math.min(1, (time - WorldFx.LAUNCH + 0.3) / 0.4)) % 1;
        glider.isGliding = time >= WorldFx.LAUNCH;
        glider.pose = glider.isGliding ? net.minecraft.entity.EntityPose.GLIDING : net.minecraft.entity.EntityPose.STANDING;
        glider.glidingTicks = 40;
        glider.pitch = glider.isGliding ? (float) -Math.toDegrees(path.lift()) : 0; // −90 = aufrecht, 0 = liegt flach in der Luft
        float open = (float) WorldFx.wingSpread(path.lift()), wave = (float) Math.sin(System.currentTimeMillis() / 420.0) * 0.04f;
        glider.leftWingPitch = 0.26f + 0.09f * open + wave;
        glider.leftWingRoll = -0.3f - 1.15f * open - wave;
        glider.leftWingYaw = 0;
    }

    /** Fenster für Einstellungen eines Moduls und für Configs */
    private void detail(DrawContext context, int mouseX, int mouseY, float appear) {
        boolean preview = previewing(), world = inWorld();
        place(preview && !world ? W + 6 + PREVIEW : W, H, appear, mouseX, mouseY);
        if (world) { // Fenster an den rechten Rand, links steht der Spieler in der Welt
            originX = width - W * scale - Math.max(8, width * 0.025f);
            pointerX = (mouseX - originX) / scale;
        }
        if (live()) { // Fenster an den linken Rand: Mitte, Fadenkreuz und Hand bleiben frei und zeigen die Änderung sofort
            originX = Math.max(8, width * 0.025f);
            pointerX = (mouseX - originX) / scale;
        }
        paneX = 12;
        paneW = W - 24;
        paneTop = 30;
        paneBottom = H - 8;
        scroll += (scrollGoal - scroll) * 0.35f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(originX, originY);
        context.getMatrices().scale(scale, scale);
        cards(0, 0, W, H, 0, 1, 0, 0);
        if (!embedded) slab(context, 0, 0, W, H, appear); // eingebettet liegt schon das Glas des Fensters darunter
        String title = presetsOpen ? "Configs" : editing == DESIGN ? tr("whitevisuals.design") : moduleName(editing.id());
        float titleX = paneX + 2;
        boolean module = !presetsOpen && editing != DESIGN;
        if (module && Ui.moduleIcon(context, editing.id(), paneX + 1, 8, 12, WHITE)) titleX += 17;
        Ui.bold(context, title, titleX, 11, WHITE);
        button(context, W - 58, 7, 46, tr("whitevisuals.back"), this::back);
        if (module) { // Modul direkt hier an- und ausschalten
            String id = editing.id();
            boolean on = settings.chosen(id);
            toggle(context, W - 80, 10.5f, 1, glide("module:" + id, on));
            spot(W - 86, 6, 24, 17, false, (px, py, b) -> toggle(id));
        }
        context.fill(12, 27, W - 12, 28, Ui.tone(FAINT));

        context.enableScissor(Math.round(paneX - 4), Math.round(paneTop), Math.round(paneX + paneW + 4), Math.round(paneBottom));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(0, -scroll);
        pointerY += scroll;
        inPane = true;
        float end = presetsOpen ? configs(context) : options(context);
        inPane = false;
        pointerY -= scroll;
        context.getMatrices().popMatrix();
        context.disableScissor();
        contentHeight = end - paneTop;
        float room = paneBottom - paneTop;
        scrollGoal = Math.max(0, Math.min(scrollGoal, contentHeight - room));
        if (contentHeight > room) {
            float bar = room * room / contentHeight, at = paneTop + (room - bar) * scroll / (contentHeight - room);
            Ui.round(context, W - 5, at, 2, bar, 1, 0x40FFFFFF);
        }
        if (world) {
            String hint = tr("whitevisuals.preview.hint");
            float free = originX / scale, top = -originY / scale;
            Ui.wordmark(context, 14 - free, top + 12, 22, WHITE);
            Ui.text(context, hint, 16 - free, top + 40, WHITE);
            boolean flying = flies();
            spot(-free, top, free - 4, height / scale, true, (px, py, button) -> {
                if (flying) previewYaw += dragged(px) * 2.4f;
                else PreviewCam.turn += dragged(px) * 1.2f;
            });
        } else if (preview) preview(context, appear);
        if (live()) { // Hinweis: der Effekt ist hinter dem Menü live zu sehen
            String hint = tr("whitevisuals.preview.live");
            Ui.text(context, hint, W / 2f - Ui.width(hint) / 2f, H + 6, SOFT);
        }
        context.getMatrices().popMatrix();
        // das bearbeitete Cosmetic ist in der Vorschau (und im Bild dahinter) zu sehen, auch wenn es noch aus ist
        settings.preview = preview && !bars() && !flat() ? editing.id() : null;
        if (world) {
            restartOnChange();
            PreviewCam.empty = flies();
            if (PreviewCam.empty) previewFigure(context);
            PreviewCam.show(stage(), stageStart(), Math.max(-0.75f, originX / width - 1));
        } else PreviewCam.hide();
    }

    private void back() {
        if (embedded && (presetsOpen || editing != null) && binding == null) embeddedDone = true; // eingebettet: Fenster schließen
        binding = null;
        openColor = null;
        presetsOpen = false;
        editing = null;
        scroll = scrollGoal = 0;
    }

    /** Sammel-Eintrag: Klick klappt seine Module auf und zu; rechts, wie viele davon an sind */
    private void bundleRow(DrawContext context, Catalog.Bundle bundle, float x, float y) {
        float w = paneW, mid = y + ROW / 2f - 0.5f, arrowX = x + w - 9.5f;
        long active = active(bundle);
        boolean open = OPEN.contains(bundle.id()), hover = over(x, y, w, ROW), left = cardLayout();
        if (hover) hovered = bundle.modules().stream().map(MenuScreen::moduleName).collect(java.util.stream.Collectors.joining(",  "));
        float progress = glide("bundle:" + bundle.id(), active > 0);
        pill(context, x, y, w, progress, hover);
        String count = active > 0 ? String.valueOf(active) : "";
        float countX = arrowX - 3 - Ui.width(count) * 0.7f;
        caption(context, bundleName(bundle), x + 5, countX - 3, left ? x + 5 : x + w / 2, left, mid, ink(progress, hover));
        if (active > 0) sized(context, count, countX, mid, 0.7f, 0xFF9CA1B0);
        chevron(context, arrowX, mid, open, open || hover ? 1 : 0.3f);
        spot(x, y, w, ROW, false, (px, py, button) -> {
            if (!OPEN.remove(bundle.id())) OPEN.add(bundle.id());
        });
    }

    /** Zeile als eigene Pille: aus nur angedeutet, an helles Glas mit feinem Rand */
    private void pill(DrawContext context, float x, float y, float w, float progress, boolean hover) {
        int tone = Ui.mix(0xFFFFFF, accent(), 0.35f);
        Ui.round(context, x, y + 1, w, ROW - 3, 5, Ui.alpha(tone, 0.03f + 0.14f * progress + (hover ? 0.05f : 0)));
        if (progress > 0.02f) Ui.outline(context, x, y + 1, w, ROW - 3, 5, Ui.alpha(tone, 0.13f * progress));
    }

    /** Aus ist gedämpft, an oder unter der Maus ganz weiß */
    private static int ink(float progress, boolean hover) {
        return Ui.alpha(0xFFFFFF, hover ? 1 : Ui.light ? 0.72f + 0.28f * progress : 0.6f + 0.4f * progress);
    }

    /** Name in einer Zeile, mittig um anchor (oder linksbündig ab anchor), aber immer zwischen from und to; zu breit wird er erst gestaucht, dann gekürzt */
    private static void caption(DrawContext context, String name, float from, float to, float anchor, boolean left, float mid, int argb) {
        float room = to - from, full = Ui.width(name) * TEXT, squeeze = full > room ? Math.max(0.78f, room / full) : 1;
        String label = Ui.fit(name, room / squeeze / TEXT);
        float w = Ui.width(label) * TEXT * squeeze, x = left ? anchor : Math.max(from, Math.min(to - w, anchor - w / 2));
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x, mid - 4.3f * TEXT);
        m.scale(squeeze * TEXT, TEXT);
        Ui.text(context, label, 0, 0, argb);
        m.popMatrix();
    }

    /** Pfeil am Zeilenende; aufgeklappt zeigt er nach oben (wie auf der Website) */
    private static void chevron(DrawContext context, float x, float mid, boolean open, float alpha) {
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x + 2.75f, mid);
        if (open) m.rotate((float) Math.PI);
        Ui.icon(context, Ui.Icon.CHEVRON, -2.75f, -2.75f, 5.5f, Ui.alpha(0xFFFFFF, alpha));
        m.popMatrix();
    }

    /** box = Kästchen vor dem Namen (Module in einem Sammel-Eintrag) */
    private void row(DrawContext context, Catalog.Module module, String name, float x, float y, boolean box) {
        boolean on = settings.chosen(module.id()), hasOptions = !module.options().isEmpty(), arrow = module.options().size() > 1 || module.id().equals("cmdbinds"); // nur die Taste: kein Pfeil, Rechtsklick geht trotzdem
        float w = paneW, h = ROW - 3, mid = y + ROW / 2f - 0.5f; // Mittellinie: Text, Punkte und Schalter sitzen darauf
        boolean hover = over(x, y, w, ROW);
        float progress = glide(module.id(), on);
        boolean star = cardLayout(), open = module.id().equals(expanded); // Karten-Ansicht: Favoriten-Stern vor dem Pfeil
        if (hover) hovered = tr("whitevisuals.desc." + module.id());
        pill(context, x, y, w, progress, hover || open && !star);
        float textX = x + 5, arrowX = x + w - 9.5f;
        if (box) {
            Ui.check(context, textX, mid - 4.5f, progress, 1);
            textX += 13;
        }
        int code = Math.round(settings.number(module.id() + ".key"));
        if (code > 0) textX += keycap(context, textX, mid, Keys.name(code)) + 3;
        float end = arrow || star ? arrowX - 2 - (star ? 11 : 0) : x + w - 5;
        caption(context, name, textX, end, star ? textX : x + w / 2, star, mid, ink(progress, hover));
        spot(x, y, w, ROW, false, (px, py, button) -> {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && star) edit(module); // Karten: großes Fenster mit Vorschau
            else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && hasOptions) expand(module);
            else toggle(module.id());
        });
        if (module.id().equals(mark)) sweep(context, x, y + 1, w, h, 5);
        if (star) star(context, module.id(), arrowX - 11, mid - 3.5f);
        if (arrow) {
            chevron(context, arrowX, mid, open, open || over(arrowX - 4, y, 16, ROW) ? 1 : hover ? 0.7f : 0.3f);
            spot(arrowX - 4, y, 16, ROW, false, (px, py, button) -> expand(module));
        }
    }

    /* ---------- Suche: eigenes Fenster über dem Menü; ein Treffer führt zum Modul und markiert es ---------- */

    private void openSearch() {
        searching = true;
        search("");
    }

    /** Neuer Suchtext: erst Namen, die so anfangen, dann Namen mit dem Wort darin, dann Module mit passendem Unterpunkt oder Wert */
    private void search(String text) {
        search = text;
        findScroll = findGoal = 0;
        String needle = text.strip().toLowerCase(Locale.ROOT);
        List<List<Found>> ranks = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        if (!needle.isEmpty()) for (String column : columns()) for (Catalog.Module module : modulesOf(column)) {
            String name = moduleName(module.id()).toLowerCase(Locale.ROOT);
            Catalog.Bundle bundle = Catalog.bundle(module.id());
            if (name.contains(needle)) ranks.get(name.startsWith(needle) ? 0 : 1).add(new Found(module, column));
            else if (bundle != null && bundleName(bundle).toLowerCase(Locale.ROOT).contains(needle)) ranks.get(1).add(new Found(module, column));
            else module.options().stream().flatMap(option -> java.util.stream.Stream.concat(java.util.stream.Stream.of(label(option)),
                option.choices().stream().map(choice -> tr("whitevisuals.choice." + choice)))).filter(label -> label.toLowerCase(Locale.ROOT).contains(needle)).findFirst()
                .ifPresent(label -> ranks.get(2).add(new Found(module, column)));
        }
        found = ranks.stream().flatMap(List::stream).toList();
    }

    private static final int FIND_W = 236, FIND_ROW = 17, FIND_ROWS = 9;

    private void finder(DrawContext context, int mouseX, int mouseY, float grown) {
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(originX, originY);
        m.scale(scale, scale);
        Ui.unit = scale;
        float list = FIND_ROWS * FIND_ROW, h = 29 + list + 5, x = (placedW - FIND_W) / 2, y = (placedH - h) / 2 + 8 * (1 - grown), right = x + FIND_W;
        if (searching) { // Maus und Klicks gehören jetzt dem Suchfenster; daneben schließt es
            pointerX = (mouseX - originX) / scale;
            pointerY = (mouseY - originY) / scale;
            spots.clear();
            spot(-9999, -9999, 19998, 19998, false, (px, py, b) -> closeSearch());
            spot(x, y, FIND_W, h, false, (px, py, b) -> { });
        }
        Ui.round(context, x, y, FIND_W, h, 9, Ui.alpha(Ui.matte(), 0.97f));
        // Feld: Text mit Strich, dahinter blass, wie der erste Treffer weitergeht (Tab übernimmt)
        Ui.round(context, x + 6, y + 6, FIND_W - 12, 18, 6, 0x14FFFFFF);
        Ui.outline(context, x + 6, y + 6, FIND_W - 12, 18, 6, Ui.alpha(accent(), 0.45f));
        Ui.icon(context, Ui.Icon.SEARCH, x + 12, y + 11.5f, 7, 0xB0FFFFFF);
        float tx = x + 24, after = tx + Ui.measure(search, false);
        String more = completion();
        if (search.isEmpty()) Ui.text(context, tr("whitevisuals.search"), tx + 3, y + 11.5f, 0x80FFFFFF);
        else Ui.text(context, more, after, y + 11.5f, 0x60FFFFFF);
        Ui.text(context, search, tx, y + 11.5f, WHITE);
        if (System.currentTimeMillis() / 500 % 2 == 0) Ui.round(context, after + 0.5f, y + 10.5f, 0.9f, 9, 0, WHITE);
        Ui.round(context, right - 32, y + 10, 20, 10, 3.5f, 0x16FFFFFF);
        sized(context, "ESC", right - 22 - Ui.width("ESC") * 0.31f, y + 15, 0.62f, 0xA0FFFFFF);

        float top = y + 29;
        if (found.isEmpty()) {
            String title = tr(search.isBlank() ? "whitevisuals.search.start" : "whitevisuals.cards.none");
            Ui.text(context, title, x + (FIND_W - Ui.width(title)) / 2f, top + list / 2 - 6, SOFT);
        }
        findGoal = Math.max(0, Math.min(findGoal, found.size() * FIND_ROW - list));
        findScroll += (findGoal - findScroll) * 0.35f;
        context.enableScissor(Math.round(x), Math.round(top), Math.round(right), Math.round(top + list));
        for (int i = 0; i < found.size(); i++) {
            float ry = top + i * FIND_ROW - findScroll, ty = ry + 5;
            if (ry < top - FIND_ROW || ry > top + list) continue;
            Found hit = found.get(i);
            boolean on = settings.chosen(hit.module().id()), hover = over(x + 5, ry, FIND_W - 10, FIND_ROW) && pointerY >= top && pointerY < top + list;
            if (hover) Ui.round(context, x + 5, ry + 0.5f, FIND_W - 10, FIND_ROW - 1, 5, Ui.alpha(accent(), 0.2f));
            String name = moduleName(hit.module().id()), column = tr("whitevisuals.category." + hit.column());
            float cx = right - 12 - Ui.width(column) * TEXT, room = cx - x - 18;
            Ui.text(context, Ui.fit(name, room), x + 12, ty, on || hover ? WHITE : 0xFFA6AAB8);
            sized(context, column, cx, ry + FIND_ROW / 2f + 0.8f, TEXT, 0xFF9094A2);
            if (!searching || ry + FIND_ROW / 2f < top || ry + FIND_ROW / 2f > top + list) continue;
            spot(x + 5, ry, FIND_W - 10, FIND_ROW, false, (px, py, b) -> reveal(hit.module()));
        }
        context.disableScissor();
        Ui.unit = 1;
        m.popMatrix();
    }

    /** Rest des Namens des ersten Treffers, wenn er mit dem Suchtext anfängt */
    private String completion() {
        if (search.isEmpty() || found.isEmpty()) return "";
        String name = moduleName(found.get(0).module().id());
        return name.toLowerCase(Locale.ROOT).startsWith(search.toLowerCase(Locale.ROOT)) ? name.substring(search.length()) : "";
    }

    private void closeSearch() {
        searching = false;
    }

    private void reveal(Catalog.Module module) {
        searching = false;
        mark = module.id();
        markAt = System.currentTimeMillis();
        openBundle(mark);
        if (!modulesFor(cardCategory).contains(module)) cardCategory = "all";
    }

    private static void openBundle(String module) {
        if (Catalog.bundle(module) != null) OPEN.add(Catalog.bundle(module).id());
    }

    /** Kurz nach der Suche: dieses Modul gerade ins Bild holen (mehrere Bilder lang, weil Kartenhöhen erst beim Zeichnen feststehen) */
    private boolean reveals(Catalog.Module module) {
        return module.id().equals(mark) && System.currentTimeMillis() - markAt < 600;
    }

    /** Gefundenes Modul: seine Fläche leuchtet zweimal weich auf und klingt aus, genau in der runden Form der Zeile */
    private void sweep(DrawContext context, float x, float y, float w, float h, float radius) {
        float t = (System.currentTimeMillis() - markAt - 300) / 1700f;
        if (t < 0) return;
        if (t > 1) {
            mark = null;
            return;
        }
        float glow = (float) Math.pow(Math.sin(t * Math.PI * 2), 2) * (1 - 0.45f * t);
        Ui.round(context, x, y, w, h, radius, Ui.alpha(accent(), 0.34f * glow));
    }

    private void expand(Catalog.Module module) {
        expanded = module.id().equals(expanded) ? null : module.id();
        openColor = null;
        popScroll = popGoal = 0;
        popAt = System.currentTimeMillis();
    }

    /** Einstellungen eines Moduls ab y, kleiner gezeichnet (im Fenster neben den Spalten, in der Karten-Ansicht unter der Zeile). Liefert das Ende. */
    private float inline(DrawContext context, Catalog.Module module, float y) {
        float x0 = paneX, w0 = paneW, z = TEXT;
        Catalog.Module keep = editing;
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x0, y);
        m.scale(z, z);
        zoom = z;
        zoomX = x0;
        zoomY = y;
        paneX = 0;
        paneW = w0 / z;
        editing = module;
        try {
            if (cardLayout()) Ui.round(context, 0, 0, paneW, cardHeights.getOrDefault("inline:" + module.id(), 0f), 7, 0x0EFFFFFF); // das Fenster neben den Spalten hat seinen eigenen Grund
            // eigene Vorschau (Cosmetics, HUD, Inventar) nur auf Wunsch im großen Fenster
            boolean preview = previewing();
            if (preview) button(context, 4, 4, paneW - 8, tr("whitevisuals.preview"), () -> edit(module));
            float end = optionRows(context, preview ? 24 : 2);
            cardHeights.put("inline:" + module.id(), end);
            return y + end * z + 3;
        } finally {
            editing = keep;
            zoom = 1;
            zoomX = zoomY = 0;
            paneX = x0;
            paneW = w0;
            m.popMatrix();
        }
    }

    /** Tastenkappe vor dem Namen: kleines Tastatur-Zeichen und die Taste; liefert die Breite */
    private static float keycap(DrawContext context, float x, float mid, String key) {
        String shown = key.length() > 5 ? key.substring(0, 4) + "." : key;
        float w = 11.5f + Ui.width(shown) * 0.62f;
        Ui.outline(context, x, mid - 4, w, 8, 3.2f, 0x48FFFFFF);
        Ui.icon(context, Ui.Icon.KEYBOARD, x + 2, mid - 3, 6, 0xB0FFFFFF);
        sized(context, shown, x + 9, mid, 0.62f, 0xD8FFFFFF);
        return w;
    }

    /** Kleiner Schiebeschalter (14,5 breit); alpha = Sichtbarkeit, progress = 0 aus … 1 an */
    private void toggle(DrawContext context, float x, float y, float alpha, float progress) {
        Ui.round(context, x + 0.5f, y + 0.5f, 14, 8, 4, Ui.alpha(0xFFFFFF, (0.13f + 0.8f * progress) * alpha));
        Ui.round(context, x + 2 + 6 * progress, y + 2, 5, 5, 2.5f, Ui.alpha(progress > 0.5f ? 0x0A0B0D : 0xFFFFFF, (progress > 0.5f ? 1 : 0.6f) * alpha));
    }

    /** Nur für Spieltests: Menü öffnen mit offener Einstellung eines Moduls oder dem Design-Fenster */
    public static void testShow(String what) {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        MenuScreen menu = new MenuScreen(Visuals.settings, null);
        client.setScreen(menu);
        if (List.of("design", "events", "configs", "group").contains(what)) menu.openPanel(what, 24);
        else if (!what.isEmpty()) menu.edit(Catalog.MODULES.get(what));
    }

    /** Nur für Spieltests: Spalten-Menü, Einstellungen eines Moduls unter seiner Zeile aufgeklappt */
    public static void testExpand(String id) {
        MenuScreen menu = new MenuScreen(Visuals.settings, null);
        net.minecraft.client.MinecraftClient.getInstance().setScreen(menu);
        menu.expanded = id;
        openBundle(id);
    }

    /** Nur für Spieltests: Menü in der Karten-Ansicht mit gewählter Kategorie */
    public static void testCards(String category) {
        MenuScreen menu = new MenuScreen(Visuals.settings, null);
        net.minecraft.client.MinecraftClient.getInstance().setScreen(menu);
        menu.cardCategory = category;
    }

    private void edit(Catalog.Module module) {
        back();
        editing = module;
        editedAt = System.currentTimeMillis();
        // Startansicht: Flug schräg von hinten (Flügel und Spur sichtbar), Laufspur von der Seite
        previewYaw = 42;
        PreviewCam.turn = module.id().equals("trails") ? -75 : List.of("wings", "cape", "backpack").contains(module.id()) ? -125 : 0; // was am Rücken sitzt, schräg von hinten
    }

    /* ---------- Zweite Ansicht (Design → Menü-Aufbau „Karten“): links Kategorien, rechts Module als Karten mit allen Einstellungen ---------- */

    private static final int CARD_W = 600, CARD_H = 350, CARD_SIDE = 104, CARD_TOP = 26;
    private String cardCategory = "all";
    private float cardScroll, cardGoal;
    /** Höhe jeder Karte im vorigen Bild (die Spalten werden danach aufgefüllt) */
    private final Map<String, Float> cardHeights = new HashMap<>();

    /** Alle Module der Spalten (ohne die Werte des Menüs und des HUD-Editors) */
    private List<Catalog.Module> everyModule() {
        List<Catalog.Module> all = new ArrayList<>();
        for (String column : columns()) all.addAll(modulesOf(column));
        return all;
    }

    private boolean cardLayout() {
        return !embedded && !settings.get("design.menulayout").equals("mlcolumns");
    }

    /** Karten-Ansicht, deren Fenster aus fließender Seide besteht (panelglass.fsh) */
    private boolean liquid() {
        return !embedded && settings.get("design.menulayout").equals("mlliquid");
    }

    private int wallpaper(String id) {
        return switch (id) {
            case "wpice" -> 0xB4DCFF;
            case "wpaurora" -> Ui.AURORA;
            case "wpaccent" -> accent();
            default -> Ui.lightOn() ? 0xEBA9BF : 0xF0F0F2; // helle Seide: Sakura-Falten
        };
    }

    /** Dunkle (heller Modus: Blütenpapier), durchscheinende Fläche auf dem flüssigen Hintergrund: hält die Schrift auch über hellen Falten lesbar */
    private static void plate(DrawContext context, float x, float y, float w, float h, float radius) {
        Ui.round(context, x, y, w, h, radius, 0xD4060709);
        Ui.outline(context, x, y, w, h, radius, 0x38FFFFFF);
    }

    /** Eigene Abschnitte über den Kategorien: Zeichen, Module und Hinweis, wenn nichts darin ist */
    private static final Map<String, Ui.Icon> SPECIAL = Map.of("all", Ui.Icon.LINEALL, "favorites", Ui.Icon.LINESTAR, "fresh", Ui.Icon.LINEBOLT, "binds", Ui.Icon.LINEKEYBOARD, "wallpaper", Ui.Icon.LINEPICTURE);

    private List<Catalog.Module> modulesFor(String id) {
        return switch (id) {
            case "all" -> everyModule();
            case "favorites" -> everyModule().stream().filter(module -> settings.favorite(module.id())).toList();
            case "fresh" -> everyModule().stream().filter(module -> Catalog.FRESH.contains(module.id())).sorted(java.util.Comparator.comparingInt(module -> Catalog.FRESH.indexOf(module.id()))).toList();
            case "binds" -> everyModule().stream().filter(module -> module.id().equals("cmdbinds") || settings.number(module.id() + ".key") > 0)
                .sorted(java.util.Comparator.comparing(module -> !module.id().equals("cmdbinds"))).toList(); // eigene Befehle zuerst
            case "wallpaper" -> List.of();
            default -> modulesOf(id);
        };
    }

    private static String cardTitle(String id) {
        return tr((SPECIAL.containsKey(id) ? "whitevisuals.cards." : "whitevisuals.category.") + id);
    }

    private static final int SIDE_ROW = 16;

    /** Eine Zeile der Seitenleiste; count = Zahl rechts (0 = keine) */
    private void sideRow(DrawContext context, Ui.Icon icon, String name, boolean chosen, long count, float y, Hit action) {
        float w = CARD_SIDE - 12;
        boolean hover = over(6, y, w, SIDE_ROW);
        if (chosen || hover) Ui.round(context, 6, y + 0.5f, w, SIDE_ROW - 1, 5, chosen ? 0x24FFFFFF : 0x10FFFFFF);
        Ui.icon(context, icon, 11, y + 4, 8, chosen ? WHITE : 0xC0FFFFFF);
        sized(context, Ui.fit(name, (w - (count > 0 ? 36 : 22)) / 0.9f), 23.5f, y + SIDE_ROW / 2f, 0.9f, chosen ? WHITE : SOFT);
        if (count > 0) {
            String text = String.valueOf(count);
            float cw = Ui.width(text) * 0.62f + 7;
            Ui.round(context, CARD_SIDE - 10 - cw, y + 4, cw, 8, 4, chosen ? 0xF0FFFFFF : 0x1EFFFFFF);
            sized(context, text, CARD_SIDE - 10 - cw + 3.5f, y + 8, 0.62f, chosen ? 0xFF0A0B0D : SOFT);
        }
        spot(6, y, w, SIDE_ROW, false, action);
    }

    private void category(String id) {
        cardCategory = id;
        cardGoal = cardScroll = 0;
        if (panelScreen != null) closePanel();
    }

    /** Unten in der Seitenleiste: rundes Bild (Avatar), Name und wo man gerade spielt */
    private void profile(DrawContext context) {
        float y = CARD_H - 28;
        Avatar.draw(context, client, 10, y, 18);
        var server = client.getCurrentServerEntry();
        String place = client.world == null ? tr("whitevisuals.cards.menu") : server == null ? tr("menu.singleplayer") : server.address;
        float room = CARD_SIDE - 42;
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(33, y + 1.6f);
        m.scale(0.92f, 0.92f);
        Ui.bold(context, Ui.fit(client.getSession().getUsername(), room / 1.02f), 0, 0, WHITE); // fett läuft etwas breiter als fit misst
        m.popMatrix();
        sized(context, Ui.fit(place, room / 0.72f), 33, y + 13.4f, 0.72f, 0x98FFFFFF);
    }

    private static final int SWATCH_W = 288, SWATCH_H = 112;
    private static final net.minecraft.util.Identifier SWATCH = net.minecraft.util.Identifier.of("whitevisuals", "dynamic/silk");
    private static boolean swatched;

    /** Ein stehendes Bild der Seide (silk aus panelglass.fsh) in Weiß, für die Kacheln eingefärbt; einmal berechnet */
    private net.minecraft.util.Identifier swatch() {
        if (swatched) return SWATCH;
        var image = new net.minecraft.client.texture.NativeImage(SWATCH_W, SWATCH_H, false);
        for (int py = 0; py < SWATCH_H; py++) for (int px = 0; px < SWATCH_W; px++) {
            double u = (px - SWATCH_W / 2.0) / SWATCH_H, v = (py - SWATCH_H / 2.0) / SWATCH_H, qx = (0.82 * u - 0.57 * v) * 2, qy = (0.57 * u + 0.82 * v) * 2;
            for (int f = 1; f < 5; f++) {
                qx += 0.7 / f * Math.sin(f * 1.35 * qy + 2.1 * (7 + 3 * f) + f * 1.7);
                qy += 0.5 / f * Math.cos(f * 1.15 * qx - 2.1 * (5 + 4 * f) + f * 2.3);
            }
            double t = Math.max(0, Math.min(1, (0.5 + 0.5 * Math.sin(qx * 1.6 + qy * 4.2) - 0.25) / 0.75)), fold = t * t * (3 - 2 * t);
            image.setColorArgb(px, py, (int) (255 * fold * fold * (0.62 + 0.38 * Math.sin(qx * 1.7 - qy * 1.3))) << 24 | 0xFFFFFF);
        }
        client.getTextureManager().registerTexture(SWATCH, new net.minecraft.client.texture.NativeImageBackedTexture(() -> "whitevisuals silk", image));
        swatched = true;
        return SWATCH;
    }

    /** Abschnitt „Hintergrund“: jede Farbe als Kachel, „Ohne“ geht zurück zu den Karten auf Glas */
    private void wallpapers(DrawContext context, float left, float right, float top) {
        float gap = 8, w = (right - left - 2 * gap) / 3, h = 78, x = left, y = top;
        for (String id : List.of("wpsilver", "wpice", "wpaurora", "wpaccent", "off")) {
            boolean none = id.equals("off"), chosen = none ? !liquid() : liquid() && settings.get("design.wallpaper").equals(id);
            boolean hover = over(x, y, w, h);
            Ui.round(context, x, y, w, h, 7, 0xF0050608);
            if (!none) context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, swatch(), Math.round(x + 3), Math.round(y + 3), 0, 0, Math.round(w - 6), Math.round(h - 22),
                SWATCH_W, SWATCH_H, SWATCH_W, SWATCH_H, Ui.alpha(wallpaper(id), Ui.fade));
            Ui.outline(context, x, y, w, h, 7, chosen ? 0xFF000000 | accent() : hover ? 0x70FFFFFF : 0x26FFFFFF);
            Ui.text(context, Ui.fit(tr(none ? "whitevisuals.cards.nowallpaper" : "whitevisuals.choice." + id), w - 26), x + 8, y + h - 14, chosen || hover ? WHITE : SOFT);
            if (chosen) Ui.icon(context, Ui.Icon.CHECK, x + w - 16, y + h - 15, 8, 0xFF000000 | accent());
            spot(x, y, w, h, false, (px, py, b) -> {
                settings.set("design.menulayout", none ? "mlcards" : "mlliquid");
                if (!none) settings.set("design.wallpaper", id);
            });
            x += w + gap;
            if (x + w > right + 1) {
                x = left;
                y += h + gap;
            }
        }
    }

    private void cardBoard(DrawContext context, int mouseX, int mouseY, float appear) {
        place(CARD_W, CARD_H, appear, mouseX, mouseY);
        cards(0, 0, CARD_W, CARD_H, 0, 1, 0, 0);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(originX, originY);
        m.scale(scale, scale);
        Ui.unit = scale; // sonst misst Ui.width die Schrift in der falschen Größe und Text ragt über seine Fläche
        boolean liquid = liquid();
        if (liquid) {
            Ui.outline(context, 0, 0, CARD_W, CARD_H, CORNER, 0x40FFFFFF);
            plate(context, 3, 3, CARD_SIDE - 2, CARD_H - 6, CORNER - 1);
            plate(context, CARD_SIDE + 5, 3, CARD_W - CARD_SIDE - 8, CARD_TOP - 6, CORNER - 1);
        } else {
            slab(context, 0, 0, CARD_W, CARD_H, appear);
            context.fill(CARD_SIDE, 10, CARD_SIDE + 1, CARD_H - 10, Ui.tone(FAINT));
        }

        // Seitenleiste: Name, eigene Abschnitte und Kategorien mit Zahl der eingeschalteten Module, darunter alles rund um den Client
        Ui.wordmark(context, 8, 6, 16, WHITE);
        sized(context, tr("whitevisuals.cards.functions"), 10, 31, 0.62f, 0xA8FFFFFF);
        float y = 36;
        List<String> ids = new ArrayList<>(List.of("all", "favorites", "fresh"));
        ids.addAll(columns());
        for (String id : ids) {
            long active = modulesFor(id).stream().filter(mod -> settings.enabled(mod.id())).count();
            sideRow(context, SPECIAL.getOrDefault(id, columnIcon(id)), cardTitle(id), id.equals(cardCategory) && panelScreen == null, active, y, (px, py, b) -> category(id));
            y += SIDE_ROW;
        }
        y += 5;
        sized(context, tr("whitevisuals.cards.client"), 10, y + 3, 0.62f, 0xA8FFFFFF);
        y += 8;
        for (RailItem item : railItems()) {
            sideRow(context, item.icon(), item.label(), item.id().equals(panelId) && panelScreen != null, 0, y, (px, py, b) -> openPanel(item.id(), 24));
            y += SIDE_ROW;
        }
        for (String id : List.of("binds", "wallpaper")) {
            sideRow(context, SPECIAL.get(id), cardTitle(id), id.equals(cardCategory) && panelScreen == null, 0, y, (px, py, b) -> category(id));
            y += SIDE_ROW;
        }
        profile(context);

        // Kopfzeile: Kategorie, Suchfeld (Klick öffnet das Suchfenster), Hinweis
        float left = CARD_SIDE + 11, right = CARD_W - 11;
        String title = cardTitle(cardCategory);
        Ui.icon(context, SPECIAL.getOrDefault(cardCategory, columnIcon(cardCategory)), left, 10, 8, WHITE);
        Ui.bold(context, title, left + 12, 10, WHITE);
        float sw = 120, sx = (left + right) / 2 - sw / 2 + 20;
        boolean near = over(sx, 6, sw, 15);
        Ui.round(context, sx, 6, sw, 15, 7.5f, near ? 0x24FFFFFF : 0x14FFFFFF);
        Ui.icon(context, Ui.Icon.SEARCH, sx + 5, 10, 7, 0x90FFFFFF);
        Ui.text(context, tr("whitevisuals.search"), sx + 15, 10, near ? WHITE : 0xA8FFFFFF);
        spot(sx, 6, sw, 15, false, (px, py, b) -> openSearch());
        // ganz rechts: hell oder dunkel (Mond = zum dunklen, Sonne = zum hellen)
        boolean light = Ui.lightOn(), overTheme = over(right - 15, 6, 15, 15);
        Ui.round(context, right - 15, 6, 15, 15, 5, overTheme ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, right - 15, 6, 15, 15, 5, overTheme ? 0x50FFFFFF : 0x20FFFFFF);
        Ui.icon(context, light ? Ui.Icon.MOON : Ui.Icon.SUN, right - 11.5f, 9.5f, 8, WHITE);
        spot(right - 15, 6, 15, 15, false, (px, py, b) -> {
            settings.set("design.light", light ? "off" : "on");
        });
        String hint = tr("whitevisuals.cards.hint");
        float hintRoom = right - 15 - sx - sw - 17;
        sized(context, Ui.fit(hint, hintRoom / 0.62f), right - 22 - Math.min(Ui.width(hint) * 0.62f, hintRoom), 13.5f, 0.62f, 0xA8FFFFFF);
        if (!liquid) context.fill((int) left, CARD_TOP - 2, (int) right, CARD_TOP - 1, Ui.tone(FAINT));

        // Inhalt: Karten in Spalten, jede neue Karte kommt in die gerade kürzeste Spalte
        List<Catalog.Module> shown = modulesFor(cardCategory);
        boolean picking = cardCategory.equals("wallpaper");
        int columns = 2;
        float gap = 6, colW = (right - left - gap * (columns - 1)) / columns;
        paneTop = CARD_TOP + 2;
        paneBottom = CARD_H - 8;
        cardScroll += (cardGoal - cardScroll) * 0.35f;
        scroll = cardScroll;
        context.enableScissor(Math.round(left - 2), Math.round(paneTop), Math.round(right + 2), Math.round(paneBottom));
        m.pushMatrix();
        m.translate(0, -scroll);
        pointerY += scroll;
        inPane = true;
        float[] bottoms = new float[columns];
        java.util.Arrays.fill(bottoms, paneTop + 2);
        float fade = Ui.fade;
        try {
            if (picking) {
                Ui.fade = fade * (panelScreen == null ? 1 : 1 - panelShown.value());
                wallpapers(context, left, right, paneTop + 2);
            }
            boolean bundled = cardCategory.equals("all") || !SPECIAL.containsKey(cardCategory);
            for (Catalog.Module module : shown) {
                Catalog.Bundle bundle = bundled ? Catalog.bundle(module.id()) : null;
                if (bundle != null && !bundle.modules().get(0).equals(module.id())) continue; // steht schon in der Karte seines Sammel-Eintrags
                int c = 0;
                for (int i = 1; i < columns; i++) if (bottoms[i] < bottoms[c] - 0.5f) c = i;
                float x = left + c * (colW + gap), top = bottoms[c];
                float glow = appear * fade * (panelScreen == null ? 1 : 1 - panelShown.value());
                if (bundle != null) {
                    int at = mark == null ? -1 : bundle.modules().indexOf(mark);
                    if (at >= 0 && reveals(Catalog.MODULES.get(mark))) cardGoal = Math.max(0, top + at * ROW - paneTop - 40);
                    float h = cardHeights.getOrDefault("bundle:" + bundle.id(), 25f + bundle.modules().size() * ROW);
                    if (top + h >= scroll + paneTop - 4 && top <= scroll + paneBottom + 4) h = bundleCard(context, bundle, x, top, colW, glow);
                    bottoms[c] = top + h + gap;
                    continue;
                }
                if (reveals(module)) cardGoal = Math.max(0, top - paneTop - 40);
                float h = cardHeights.getOrDefault(module.id(), 24f + module.options().size() * 22f);
                if (top + h >= scroll + paneTop - 4 && top <= scroll + paneBottom + 4) h = moduleCard(context, module, x, top, colW, glow);
                bottoms[c] = top + h + gap;
            }
        } finally {
            Ui.fade = fade;
            editing = null;
            inPane = false;
            pointerY -= scroll;
            m.popMatrix();
            context.disableScissor();
        }
        float content = 0;
        for (float b : bottoms) content = Math.max(content, b - paneTop);
        float room = paneBottom - paneTop;
        cardGoal = Math.max(0, Math.min(cardGoal, content - room));
        if (content > room) {
            float bar = Math.max(12, room * room / content), at = paneTop + (room - bar) * scroll / Math.max(1, content - room);
            Ui.round(context, right + 4, at, 1.5f, bar, 0.75f, 0x40FFFFFF);
        }
        if (shown.isEmpty() && !picking && panelScreen == null) {
            String empty = tr(switch (cardCategory) {
                case "favorites" -> "whitevisuals.cards.emptyfavorites";
                case "binds" -> "whitevisuals.cards.emptybinds";
                default -> "whitevisuals.cards.none";
            });
            float ew = Ui.width(empty), ex = (left + right) / 2 - ew / 2;
            if (liquid) plate(context, ex - 10, paneTop + 23, ew + 20, 22, 7);
            Ui.text(context, empty, ex, paneTop + 30, SOFT);
        }
        Ui.unit = 1;
        m.popMatrix();
    }

    private void star(DrawContext context, String id, float x, float y) {
        Ui.icon(context, Ui.Icon.STAR, x, y, 7, settings.favorite(id) ? 0xFF000000 | accent() : over(x - 1, y - 2.5f, 10, 12) ? 0xB0FFFFFF : 0x38FFFFFF);
        spot(x - 1, y - 2.5f, 10, 12, false, (px, py, b) -> settings.star(id));
    }

    /** Karte eines Sammel-Eintrags: Kopf, darunter je Modul eine Zeile mit Kästchen; Pfeil oder Rechtsklick öffnet dessen Einstellungen darin. Liefert die Höhe. */
    private float bundleCard(DrawContext context, Catalog.Bundle bundle, float x, float y, float w, float fade) {
        String key = "bundle:" + bundle.id();
        long active = active(bundle);
        float fadeBefore = Ui.fade, progress = glide(key, active > 0), h = cardHeights.getOrDefault(key, 24f);
        Ui.fade = fade;
        if (liquid()) plate(context, x, y, w, h, 7);
        Ui.round(context, x, y, w, h, 7, Ui.alpha(0xFFFFFF, 0.035f + 0.03f * progress));
        if (!liquid()) Ui.outline(context, x, y, w, h, 7, Ui.alpha(0xFFFFFF, 0.05f + 0.07f * progress));
        Ui.moduleIcon(context, bundle.modules().get(0), x + 6, y + 6, 9, WHITE);
        Ui.bold(context, bundleName(bundle), x + 20, y + 6.5f, WHITE);
        String count = active + "/" + bundle.modules().size();
        sized(context, count, x + w - 9 - Ui.width(count) * 0.75f, y + 10.8f, 0.75f, 0xFFB4B8C6);
        context.fill(Math.round(x + 7), Math.round(y + 19), Math.round(x + w - 7), Math.round(y + 19) + 1, Ui.tone(0x10FFFFFF));
        paneX = x + 4;
        paneW = w - 8;
        float end = y + 22;
        for (String id : bundle.modules()) {
            Catalog.Module module = Catalog.MODULES.get(id);
            row(context, module, moduleName(id), paneX, end, true);
            end += ROW;
            if (id.equals(expanded)) end = inline(context, module, end);
        }
        float height = end - y + 3;
        cardHeights.put(key, height);
        Ui.fade = fadeBefore;
        return height;
    }

    /** Eine Modul-Karte: Kopf mit Icon, Name, Taste, Schalter; darunter alle Einstellungen; aus = blasser. Liefert die Höhe. */
    private float moduleCard(DrawContext context, Catalog.Module module, float x, float y, float w, float fade) {
        String id = module.id();
        boolean on = settings.chosen(id);
        float fadeBefore = Ui.fade, progress = glide("card:" + id, on);
        float h = cardHeights.getOrDefault(id, 24f);
        Ui.fade = fade;
        if (liquid()) plate(context, x, y, w, h, 7);
        Ui.round(context, x, y, w, h, 7, Ui.alpha(0xFFFFFF, 0.035f + 0.03f * progress));
        if (!liquid()) Ui.outline(context, x, y, w, h, 7, Ui.alpha(0xFFFFFF, 0.05f + 0.07f * progress));
        boolean head = over(x, y, w, 20);
        float tx = x + 7;
        if (Ui.moduleIcon(context, id, x + 6, y + 6, 9, on ? WHITE : 0xB0FFFFFF)) tx += 13;
        String name = moduleName(id);
        Ui.bold(context, Ui.fit(name, w - (tx - x) - 74), tx, y + 6.5f, on ? WHITE : Ui.alpha(0xFFFFFF, head ? 0.95f : 0.75f));
        spot(x, y, w, 20, false, (px, py, button) -> {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && !module.category().equals("design")) edit(module); // Rechtsklick: großes Fenster mit Vorschau
            else toggle(id);
        });
        // Taste zum Umschalten (wie im Video „None“): Klick wartet auf eine Taste
        String keyId = id + ".key";
        float starX = x + w - 33; // Stern links neben Taste und Schalter
        boolean hasKey = module.options().stream().anyMatch(o -> o.key().equals(keyId));
        if (hasKey) {
            int code = Math.round(settings.number(keyId));
            String keyName = keyId.equals(binding) ? "..." : code == 0 ? tr("whitevisuals.key.none") : Keys.name(code);
            keyName = keyName.length() > 5 ? keyName.substring(0, 4) + "." : keyName;
            float kw = Ui.width(keyName) * 0.62f + 8, kx = x + w - 25 - kw;
            Ui.round(context, kx, y + 5.5f, kw, 9, 4.5f, keyId.equals(binding) ? 0xFF000000 | accent() : over(kx, y + 5.5f, kw, 9) ? 0x33FFFFFF : 0x16FFFFFF);
            sized(context, keyName, kx + 4, y + 10, 0.62f, 0xD0FFFFFF);
            spot(kx, y + 5.5f, kw, 9, false, (px, py, b) -> binding = keyId.equals(binding) ? null : keyId);
            starX = kx - 11;
        }
        if (!module.category().equals("design")) {
            star(context, id, starX, y + 6.5f);
        }
        toggle(context, x + w - 20.5f, y + 5.5f, 1, progress);
        float end = y + 20;
        List<Catalog.Option> rest = module.options().stream().filter(o -> !o.key().equals(keyId)).toList();
        if (!rest.isEmpty() || id.equals("cmdbinds")) { // Command Binds: statt Einstellungen die Liste
            context.fill(Math.round(x + 7), Math.round(y + 19), Math.round(x + w - 7), Math.round(y + 19) + 1, Ui.tone(0x10FFFFFF));
            Ui.fade = fade * (on ? 1 : 0.55f); // ausgeschaltete Module: Einstellungen gedämpft, aber bedienbar
            editing = new Catalog.Module(id, module.category(), rest);
            paneX = x + 3;
            paneW = w - 6;
            float top = y + 22;
            if (previewing()) { // Kamera fährt zum eigenen Spieler und zeigt es an ihm
                button(context, paneX + 3, top + 1, paneW - 6, tr("whitevisuals.preview"), () -> edit(module));
                top += 21;
            }
            end = optionRows(context, top);
            editing = null;
        }
        float height = end - y + 3;
        cardHeights.put(id, height);
        if (id.equals(mark)) sweep(context, x, y, w, height, 7);
        Ui.fade = fadeBefore;
        return height;
    }

    private float options(DrawContext context) {
        float y = paneTop + 2;
        if (editing != DESIGN) y = about(context, y);
        y = optionRows(context, y);
        if (editing == DESIGN) { // Hauptmenü und Knopf-Wellen des Spiels: eigene Karten mit Schalter
            for (String id : List.of("mainmenu", "menuwaves")) {
                Catalog.Module module = Catalog.MODULES.get(id);
                float h = moduleCard(context, module, paneX - 3, y + 2, paneW + 6, Ui.fade);
                editing = DESIGN;
                paneX = 12;
                paneW = W - 24;
                y += h + 8;
            }
        }
        button(context, paneX, y + 2, paneW, tr("whitevisuals.reset"), () -> {
            settings.reset(editing);
            if (editing == DESIGN) for (String id : List.of("mainmenu", "menuwaves")) settings.reset(Catalog.MODULES.get(id));
        });
        return y + 22;
    }

    /** Abschnitte in fester Reihenfolge; alles andere (eigene Abschnitte einzelner Module) steht dazwischen */
    private static final List<String> FIRST = List.of("look", "color", "values"), LAST = List.of("toggles", "keys");

    /** Abschnitt einer Einstellung: eigene Gruppen für große Module, sonst nach Art (Aussehen, Farbe, Werte, Schalter, Tasten) */
    static String section(Catalog.Option option) {
        String key = option.key(), name = key.substring(key.indexOf('.') + 1), module = key.substring(0, key.indexOf('.'));
        if (option.kind() == Catalog.Kind.KEY) return "keys";
        String own = switch (module) {
            case "viewmodel" -> name.startsWith("off") ? "offhand" : "mainhand";
            case "swing" -> name.startsWith("pos") ? "pose" : "";
            case "hitrange" -> option.kind() == Catalog.Kind.TOGGLE ? "look" : ""; // wessen Ring: gehört ganz nach oben
            case "crosshair" -> name.startsWith("reload") ? "reload" : "";
            case "targetfx" -> name.startsWith("whirl") ? "whirl" : name.startsWith("heat") ? "heat" : name.startsWith("crystal") ? "crystals" : "";
            case "hiteffect" -> name.startsWith("shader") || name.equals("wavestrength") || name.equals("rim") ? "lens" : name.startsWith("slash") ? "slash"
                : name.equals("appear") || name.equals("display") || name.equals("disappear") ? "timing" : "";
            case "weather" -> name.startsWith("cloud") || name.equals("removeclouds") ? "clouds" : name.startsWith("lightning") ? "storm"
                : name.startsWith("ground") ? "ground" : "";
            case "statusbars" -> name.startsWith("health") || name.equals("absorbcolor") || name.equals("lowpulse") ? "health" : name.startsWith("food") ? "food" : name.startsWith("armor") ? "armor"
                : name.startsWith("xp") || name.equals("level") ? "xp" : "";
            case "flighttrails" -> option.kind() == Catalog.Kind.TOGGLE ? "projectiles" : "";
            case "particles" -> name.matches("on\\w+|walkamount|idleamount") ? "trigger" : "";
            case "worldparticles" -> name.startsWith("add") ? "look" : name.startsWith("anim") ? "motion" : name.startsWith("glow") ? "glow" : "";
            case "blockfx" -> name.startsWith("break") ? "break" : name.startsWith("place") ? "place" : "";
            case "totempop" -> name.matches("small|size|anim|tilt|speed|stay") ? "animation" : name.startsWith("flash") ? "flash" : "";
            case "sky" -> name.startsWith("star") ? "stars" : name.contains("tint") || name.equals("saturation") ? "grading" : "";
            case "atmosphere" -> name.matches("nighthaze|moonhaze|bokeh|lensflare|sunglow|horizon|warm|cool") ? "light" : "";
            case "seasons" -> "season";
            case "nea" -> option.kind() == Catalog.Kind.SLIDER ? "values" : name.matches("neladder|necrawl|nerow|nehorse|neelytra|nefalling|nenaruto") ? "motion" : name.matches("nemap|neeat|neswap|nebow|nelantern|nesheath") ? "handling" : "mood";
            case "chathelper" -> name.startsWith("stamp") || name.equals("seconds") ? "clock" : name.startsWith("mention") || name.equals("ping") ? "mention" : "";
            case "auctionhelper" -> name.startsWith("aharmor") ? "aharmor" : name.startsWith("ahsword") ? "ahsword" : name.startsWith("ahmace") ? "ahmace" : "";
            case "optimizations", "lockslot", "nooverlay" -> "";
            default -> "";
        };
        if (!own.isEmpty()) return own;
        if (option.kind() == Catalog.Kind.COLOR || name.equals("colormode") || name.equals("saturation") || name.equals("brightness") || name.equals("colorspeed") || name.startsWith("tint") || name.startsWith("rainbow"))
            return "color";
        return switch (option.kind()) {
            case CHOICE -> "look";
            case SLIDER -> "values";
            default -> "toggles";
        };
    }

    /** Einstellungen eines Moduls, nach Abschnitten sortiert (Reihenfolge innerhalb bleibt wie im Katalog) */
    static Map<String, List<Catalog.Option>> sections(List<Catalog.Option> options) {
        Map<String, List<Catalog.Option>> found = new java.util.LinkedHashMap<>();
        for (Catalog.Option option : options) found.computeIfAbsent(section(option), k -> new ArrayList<>()).add(option);
        Map<String, List<Catalog.Option>> sorted = new java.util.LinkedHashMap<>();
        for (String id : FIRST) if (found.containsKey(id)) sorted.put(id, found.get(id));
        found.forEach((id, list) -> { if (!FIRST.contains(id) && !LAST.contains(id)) sorted.put(id, list); });
        for (String id : LAST) if (found.containsKey(id)) sorted.put(id, found.get(id));
        return sorted;
    }

    /** Auf- oder zugeklappte Abschnitte, abweichend von der Vorgabe (Modul:Abschnitt) */
    private final Map<String, Boolean> folded = new HashMap<>();
    /** Ab so vielen Einstellungen sind Abschnitte nach den ersten beiden zugeklappt */
    private static final int LONG = 12;

    /** Alle Einstellungen von editing in Abschnitten ab y (Breite paneX … paneX + paneW); liefert das Ende */
    private float optionRows(DrawContext context, float y) {
        List<Catalog.Option> all = editing.options();
        if (editing.id().equals("atmosphere")) { // Werte einer Jahreszeit nur, wenn sie gewählt ist
            String season = settings.get("atmosphere.season");
            boolean off = season.equals("off");
            all = all.stream().filter(o -> o.key().startsWith("seasons.")
                ? !off && (o.key().startsWith("seasons." + season) || o.key().equals("seasons.quality"))
                : off || !List.of("atmosphere.palette", "atmosphere.hazecolor", "atmosphere.raycolor", "atmosphere.density").contains(o.key())).toList();
        }
        if (editing.id().equals("itemcolor")) { // Liste: je Gegenstand eine Zeile
            for (Catalog.Option option : all) {
                if (option.kind() == Catalog.Kind.CHOICE) y = choiceRow(context, option, label(option), y);
                else if (option.kind() == Catalog.Kind.TOGGLE) y = itemRow(context, option, y);
            }
            return y + 4;
        }
        if (editing.id().equals("cmdbinds")) return bindRows(context, y);
        if (editing.id().equals("waypoints")) y = pointRows(context, y); // die Punkte selbst zuerst
        if (editing.id().equals("picture")) y = link(context, paneX + 8, y, "+ " + tr("whitevisuals.picture.load"), this::choosePicture) + 5;
        Map<String, List<Catalog.Option>> parts = sections(all);
        boolean titled = parts.size() > 1 && all.size() > 4, large = all.size() > LONG;
        int index = 0;
        for (Map.Entry<String, List<Catalog.Option>> part : parts.entrySet()) {
            String id = editing.id() + ":" + part.getKey();
            boolean open = !titled || !folded.getOrDefault(id, large && index > 1);
            if (titled) y = heading(context, id, tr("whitevisuals.section." + part.getKey()), part.getValue(), open, y);
            if (open) y = group(context, part.getValue(), y);
            index++;
        }
        return y;
    }

    /* ---------- Textfelder in den Einstellungen (Command Binds, Wegpunkte) ---------- */

    /** Feld: Name, aktueller Text und Übernahme eines neuen; take liefert den angenommenen Text (null = abgelehnt) */
    private record Field(String id, String value, java.util.function.UnaryOperator<String> take) {}

    private final List<Field> fields = new ArrayList<>();
    private Field typing;
    private String typed = "";

    private void type(Field field) {
        typing = field;
        typed = field == null ? "" : field.value;
    }

    private void write(String text) {
        String taken = typing.take.apply(text);
        if (taken != null) typed = taken;
    }

    private void textField(DrawContext context, float x, float y, float w, String label, String hint, Field field) {
        fields.add(field);
        boolean active = typing != null && typing.id.equals(field.id);
        Ui.round(context, x, y, w, 13, 4, active ? 0x22FFFFFF : over(x, y, w, 13) ? 0x1AFFFFFF : 0x10FFFFFF);
        if (active) Ui.outline(context, x, y, w, 13, 4, Ui.alpha(accent(), 0.7f));
        float tx = x + 5;
        if (!label.isEmpty()) {
            Ui.text(context, label, tx, y + 3, 0xFF8E93A2);
            tx += Ui.width(label) + 4;
        }
        float room = x + w - 5 - tx;
        String shown = active ? typed : field.value;
        if (active) while (Ui.width(shown) > room - 2) shown = shown.substring(1); // beim Tippen zählt das Ende
        else shown = Ui.fit(shown, room);
        if (shown.isEmpty() && !active) Ui.text(context, Ui.fit(hint, room), tx, y + 3, 0xFF8E93A2);
        Ui.text(context, shown, tx, y + 3, WHITE);
        if (active && System.currentTimeMillis() / 500 % 2 == 0) Ui.round(context, tx + Ui.measure(shown, false) + 0.5f, y + 2.5f, 0.9f, 8, 0, WHITE);
        spot(x, y, w, 13, false, (px, py, b) -> type(field));
    }

    /** Neue Zeile der Command Binds: kommt in die Liste, sobald sie Text oder Taste hat */
    private Binds.Bind fresh = new Binds.Bind("", 0);
    /** Diese Zeile wartet auf eine Taste */
    private Binds.Bind waiting;

    private void keep(Binds.Bind bind) {
        if (bind != fresh || Binds.all().size() >= Binds.LIMIT) return;
        Binds.all().add(bind);
        fresh = new Binds.Bind("", 0);
    }

    private void bound(int key) {
        Binds.Bind bind = waiting;
        waiting = null;
        if (key != 0) keep(bind);
        Binds.bind(bind, key);
        if (key != 0 && !settings.chosen("cmdbinds")) settings.toggle("cmdbinds"); // wer eine Taste vergibt, will sie auch benutzen
    }

    /** Command Binds: je Zeile Text und Taste, die letzte, leere legt einen Eintrag an */
    private float bindRows(DrawContext context, float y) {
        List<Binds.Bind> binds = new ArrayList<>(Binds.all());
        if (binds.size() < Binds.LIMIT) binds.add(fresh);
        for (int i = 0; i < binds.size(); i++) {
            Binds.Bind bind = binds.get(i);
            boolean active = bind == waiting, saved = bind != fresh;
            float w = Math.min(56, paneW * 0.32f), kx = paneX + paneW - 17 - w;
            textField(context, paneX + 5, y + 1.5f, kx - 4 - paneX - 5, "", tr("whitevisuals.binds.hint"), new Field("bind:" + i, bind.text, text -> {
                bind.text = Binds.clean(text);
                if (!bind.text.isEmpty()) keep(bind);
                Binds.save();
                return bind.text;
            }));
            Ui.round(context, kx, y + 1.5f, w, 13, 4, active ? 0xFF000000 | accent() : over(kx, y + 1.5f, w, 13) ? 0x2CFFFFFF : 0x14FFFFFF);
            String label = Ui.fit(active ? "..." : bind.key == 0 ? tr("whitevisuals.binds.key") : Keys.name(bind.key), w - 6);
            Ui.text(context, label, kx + (w - Ui.width(label)) / 2, y + 4.5f, active && Ui.luminance(accent()) > 0.55f ? 0xFF000000 : active || bind.key != 0 ? WHITE : 0xFF8E93A2);
            spot(kx, y + 1.5f, w, 13, false, (px, py, b) -> waiting = active ? null : bind);
            if (saved) {
                float cx = paneX + paneW - 13;
                Ui.icon(context, Ui.Icon.CLOSE, cx + 1, y + 4.5f, 7, over(cx - 2, y, 13, 16) ? WHITE : 0x90FFFFFF);
                spot(cx - 2, y, 13, 16, false, (px, py, b) -> {
                    Binds.all().remove(bind);
                    Binds.save();
                });
            }
            y += 16.5f;
        }
        for (String line : wrap(tr(waiting != null ? "whitevisuals.binds.press" : "whitevisuals.binds.help"), (paneW - 14) / 0.75f)) {
            sized(context, line, paneX + 6, y + 5, 0.75f, waiting != null ? WHITE : 0xFF8E93A2);
            y += 8.5f;
        }
        return y + 3;
    }

    /** Aufgeklappter Wegpunkt (Stelle in der Liste), -1 = keiner */
    private int openPoint = -1;

    /** Wegpunkte dieser Welt: hinzufügen, aufklappen, Name, Ort, Art und Farbe ändern, teilen, entfernen */
    private float pointRows(DrawContext context, float y) {
        sized(context, Ui.fit(tr("whitevisuals.waypoint.list"), (paneW - 10) / 0.92f), paneX + 4, y + 7.5f, 0.92f, 0xFFE9ECF4);
        y += 15;
        if (client.player == null || Visuals.waypoints == null) {
            for (String line : wrap(tr("whitevisuals.waypoint.needworld"), paneW - 18)) {
                Ui.text(context, line, paneX + 8, y, 0xFF8E93A2);
                y += 10;
            }
            return y + 4;
        }
        List<Waypoints.Point> points = Visuals.waypoints.list(client);
        for (int i = 0; i < points.size(); i++) y = pointRow(context, points.get(i), i, y);
        button(context, paneX + 5, y + 1, paneW - 10, tr("whitevisuals.waypoint.here"), () -> {
            var at = client.player.getEntityPos();
            var place = new net.minecraft.util.math.Vec3d(Math.floor(at.x) + 0.5, Math.floor(at.y), Math.floor(at.z) + 0.5);
            boolean added = Visuals.waypoints.add(client, place, "mark");
            openPoint = added ? (int) Visuals.waypoints.list(client).stream().takeWhile(p -> p.pos().squaredDistanceTo(place) > 0.01).count() : -1;
            if (!added) notice(tr("whitevisuals.waypoint.full"));
        });
        return y + 22;
    }

    private float pointRow(DrawContext context, Waypoints.Point point, int index, float y) {
        boolean open = index == openPoint;
        hover(context, y, 17);
        if (open) Ui.round(context, paneX + 3, y, paneW - 6, cardHeights.getOrDefault("point", 80f), 6, 0x0CFFFFFF);
        Ui.icon(context, Waypoints.icon(point.type()), paneX + 8, y + 4.5f, 8, 0xFF000000 | point.color());
        String away = Math.round(point.pos().distanceTo(client.player.getEntityPos())) + " m";
        float dx = paneX + paneW - 20 - Ui.width(away) * TEXT;
        Ui.text(context, Ui.fit(point.label(), dx - paneX - 25), paneX + 21, y + 5, WHITE);
        sized(context, away, dx, y + 9, TEXT, 0xFF8E93A2);
        chevron(context, paneX + paneW - 11, y + 8.5f, open, open ? 1 : 0.5f);
        spot(paneX, y, paneW, 17, false, (px, py, b) -> {
            openPoint = open ? -1 : index;
        });
        if (!open) return y + 17;
        float top = y, x = paneX + 8, w = paneW - 16;
        y += 18;
        String id = "point:" + index + ":";
        textField(context, x, y, w, "", tr("whitevisuals.waypoint.name"), new Field(id + "name", point.name(), text -> {
            if (text.length() > 24) return null;
            change(index, p -> new Waypoints.Point(p.x(), p.y(), p.z(), p.type(), text, p.tint()));
            return text;
        }));
        y += 16;
        float cell = (w - 6) / 3;
        for (int axis = 0; axis < 3; axis++) {
            int which = axis;
            double value = axis == 0 ? point.x() : axis == 1 ? point.y() : point.z();
            String shown = value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(Math.round(value * 100) / 100.0);
            textField(context, x + axis * (cell + 3), y, cell, "XYZ".substring(axis, axis + 1), "0", new Field(id + axis, shown, text -> {
                if (!text.matches("-?\\d{0,8}(\\.\\d{0,2})?")) return null;
                if (text.matches("-?\\d.*")) {
                    double n = Double.parseDouble(text);
                    change(index, p -> new Waypoints.Point(which == 0 ? n : p.x(), which == 1 ? n : p.y(), which == 2 ? n : p.z(), p.type(), p.name(), p.tint()));
                }
                return text;
            }));
        }
        y += 17;
        // Art: Zeichen, das auch in der Welt steht
        float step = w / Waypoints.TYPES.length;
        for (int i = 0; i < Waypoints.TYPES.length; i++) {
            String type = Waypoints.TYPES[i];
            float cx = x + i * step + step / 2;
            boolean chosen = type.equals(point.type()), near = over(cx - step / 2, y, step, 15);
            if (chosen || near) Ui.round(context, cx - 8, y, 16, 15, 5, chosen ? 0x2EFFFFFF : 0x14FFFFFF);
            Ui.icon(context, Waypoints.icon(type), cx - 4, y + 3.5f, 8, 0xFF000000 | Waypoints.color(type));
            spot(cx - step / 2, y, step, 15, false, (px, py, b) -> change(index, p -> new Waypoints.Point(p.x(), p.y(), p.z(), type, p.name(), p.tint())));
        }
        y += 18;
        // Farbe: zuerst die der Art, dann frei
        step = w / SWATCHES.length;
        for (int i = 0; i < SWATCHES.length; i++) {
            int tint = i == 0 ? -1 : Integer.parseInt(SWATCHES[i].substring(1), 16);
            float cx = x + i * step + step / 2;
            Ui.swatch(context, cx - 4.5f, y + 2, 9, 9, 4.5f, 0xFF000000 | (i == 0 ? Waypoints.color(point.type()) : tint));
            if (i == 0) Ui.bold(context, "A", cx - Ui.boldWidth("A") / 2f, y + 2.6f, Ui.luminance(Waypoints.color(point.type())) > 0.55f ? 0xFF000000 : WHITE);
            if (tint == point.tint()) Ui.outline(context, cx - 6.5f, y, 13, 13, 6.5f, WHITE);
            spot(cx - step / 2, y, step, 13, false, (px, py, b) -> change(index, p -> new Waypoints.Point(p.x(), p.y(), p.z(), p.type(), p.name(), tint)));
        }
        y += 17;
        boolean share = OnlineClient.grouped();
        float bw = share ? (w - 4) / 2 : w;
        if (share) button(context, x, y, bw, Ui.fit(tr("whitevisuals.waypoint.share"), bw - 6), () -> {
            OnlineClient.shareWaypoint(client, point.pos(), point.type(), false);
            notice(tr("whitevisuals.waypoint.shared"));
        });
        button(context, x + w - bw, y, bw, Ui.fit(tr("whitevisuals.waypoint.remove"), bw - 6), () -> {
            Visuals.waypoints.remove(client, point);
            openPoint = -1;
        });
        y += 21;
        cardHeights.put("point", y - top);
        return y + 3;
    }

    private void change(int index, java.util.function.UnaryOperator<Waypoints.Point> edit) {
        List<Waypoints.Point> points = Visuals.waypoints.list(client);
        if (index < points.size()) Visuals.waypoints.set(client, index, edit.apply(points.get(index)));
    }

    /** Überschrift eines Abschnitts; ein Klick klappt ihn auf oder zu, zugeklappt steht rechts die Zahl der geänderten Werte */
    private float heading(DrawContext context, String id, String title, List<Catalog.Option> options, boolean open, float y) {
        boolean hover = over(paneX, y, paneW, 14);
        sized(context, title, paneX + 4, y + 7.5f, 0.92f, hover || open ? 0xFFE9ECF4 : SOFT);
        float turn = glide("fold:" + id, open), cx = paneX + paneW - 9, cy = y + 7.5f;
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(cx, cy);
        m.rotate((float) Math.PI * turn);
        Ui.icon(context, Ui.Icon.CHEVRON, -3, -3, 6, hover ? WHITE : 0x90FFFFFF);
        m.popMatrix();
        long changed = options.stream().filter(o -> !settings.get(o.key()).equals(o.fallback())).count();
        if (!open && changed > 0) {
            String count = String.valueOf(changed);
            sized(context, count, cx - 8 - Ui.width(count) * 0.8f, y + 7.5f, 0.8f, 0xFF000000 | accent());
        }
        spot(paneX, y, paneW, 14, false, (px, py, b) -> {
            folded.put(id, open);
        });
        return y + 15;
    }

    /** Ein Abschnitt: schlichte Zeilen ohne Kästen und Linien, links der Name, rechts der Wert */
    private float group(DrawContext context, List<Catalog.Option> options, float y) {
        long switches = options.stream().filter(o -> o.kind() == Catalog.Kind.TOGGLE).count();
        for (int i = 0; i < options.size(); i++) {
            Catalog.Option option = options.get(i);
            String label = label(option);
            switch (option.kind()) {
                case SLIDER -> y = sliderRow(context, option, label, y);
                case CHOICE -> y = choiceRow(context, option, label, y);
                case COLOR -> y = colorRow(context, option, label, y);
                case KEY -> y = keyRow(context, option, label, y);
                case TOGGLE -> {
                    int end = i;
                    while (end + 1 < options.size() && options.get(end + 1).kind() == Catalog.Kind.TOGGLE) end++;
                    List<Catalog.Option> run = options.subList(i, end + 1);
                    if (switches >= 5 && run.size() >= 5) y = chips(context, run, y); // viele Schalter: Chips zum Antippen statt einer Wand aus Knöpfen
                    else for (Catalog.Option each : run) {
                        switchCell(context, each, paneX, paneW, y);
                        y += 17;
                    }
                    i = end;
                }
            }
        }
        return y + 4;
    }

    /** Regler: Name links, Wert rechts, darunter eine feine Spur mit rundem Knopf */
    private float sliderRow(DrawContext context, Catalog.Option option, String label, float y) {
        float h = 26, number = settings.number(option.key());
        hover(context, y, h);
        boolean changed = !settings.get(option.key()).equals(option.fallback());
        String value = String.valueOf(Math.round(number));
        float vw = Ui.width(value) + 9, vx = paneX + paneW - 6 - vw;
        Ui.text(context, Ui.fit(label, paneW - vw - 20), paneX + 8, y + 4.5f, 0xFFE4E6EE);
        // geänderter Wert in der Akzentfarbe, ein Klick setzt ihn zurück
        if (changed && over(vx, y + 2, vw, 12.5f)) Ui.round(context, vx, y + 2, vw, 12.5f, 4, 0x24FFFFFF);
        Ui.text(context, value, vx + 4.5f, y + 4.5f, changed ? 0xFF000000 | Ui.mix(accent(), 0xFFFFFF, 0.45f) : SOFT);
        float share = Math.max(0, Math.min(1, (number - option.min()) / (option.max() - option.min())));
        float tx = paneX + 8, track = paneW - 16, ty = y + 18.5f, end = track * share;
        Ui.round(context, tx, ty + 0.5f, track, 2, 1, 0x1EFFFFFF);
        if (end > 1) Ui.round(context, tx, ty + 0.5f, Math.max(2, end), 2, 1, 0xFF000000 | Ui.mix(accent(), 0xFFFFFF, 0.25f));
        float d = over(tx - 5, ty - 5, track + 10, 13) ? 7.5f : 6.5f;
        Ui.round(context, tx + end - d / 2, ty + 1.5f - d / 2, d, d, d / 2, WHITE);
        spot(tx - 5, ty - 4, track + 10, 12, true, (px, py, b) -> {
            String next = String.valueOf(Math.round(option.min() + Math.max(0, Math.min(1, (px - tx) / track)) * (option.max() - option.min())));
            if (next.equals(settings.get(option.key()))) return;
            settings.set(option.key(), next);
            if (System.currentTimeMillis() - lastStep > 45) {
                lastStep = System.currentTimeMillis();
                Sounds.ui("step", volume());
            }
        });
        if (changed) spot(vx, y + 2, vw, 12.5f, false, (px, py, b) -> {
            settings.set(option.key(), option.fallback());
        });
        return y + h;
    }

    private long lastStep;

    private float keyRow(DrawContext context, Catalog.Option option, String label, float y) {
        hover(context, y, 17);
        Ui.text(context, Ui.fit(label, paneW - 60), paneX + 8, y + 5, 0xFFD6D6DC);
        int code = Math.round(settings.number(option.key()));
        boolean active = option.key().equals(binding);
        String shown = active ? tr("whitevisuals.key.press") : code == 0 ? tr("whitevisuals.key.none") : Keys.name(code);
        float w = Math.max(26, Ui.width(shown) + 12), kx = paneX + paneW - 6 - w;
        Ui.round(context, kx, y + 2.5f, w, 12, 4, active ? 0xFF000000 | accent() : over(kx, y + 2.5f, w, 12) ? 0x2CFFFFFF : 0x14FFFFFF);
        Ui.outline(context, kx, y + 2.5f, w, 12, 4, 0x1EFFFFFF);
        Ui.text(context, shown, kx + (w - Ui.width(shown)) / 2f, y + 5, active && Ui.luminance(accent()) > 0.55f ? 0xFF000000 : code == 0 && !active ? SOFT : WHITE);
        spot(kx, y + 2.5f, w, 12, false, (px, py, b) -> {
            binding = active ? null : option.key();
        });
        return y + 17;
    }

    /** Viele Schalter mit Kästchen in einem gleichmäßigen Raster */
    private float chips(DrawContext context, List<Catalog.Option> options, float y) {
        float inner = paneW - 12, widest = 0;
        for (Catalog.Option option : options) widest = Math.max(widest, Ui.width(label(option)) + 22);
        int columns = Math.max(1, Math.min(5, (int) (inner / widest)));
        float cell = (inner - (columns - 1) * 3) / columns;
        y += 5;
        for (int i = 0; i < options.size(); i++) {
            Catalog.Option option = options.get(i);
            boolean on = settings.on(option.key());
            float cx = paneX + 6 + i % columns * (cell + 3), cy = y + i / columns * 16f, p = glide(option.key(), on);
            boolean hover = over(cx, cy, cell, 13.5f);
            if (hover) Ui.round(context, cx, cy, cell, 13.5f, 4.5f, 0x12FFFFFF);
            Ui.check(context, cx + 2, cy + 2.25f, p, 1);
            Ui.text(context, Ui.fit(label(option), cell - 18), cx + 15, cy + 3.5f, on ? WHITE : 0xFF9A9EAC);
            spot(cx, cy, cell, 13.5f, false, (px, py, b) -> {
                settings.set(option.key(), on ? "off" : "on");
            });
        }
        return y + (options.size() + columns - 1) / columns * 16f + 2;
    }

    /** Feine Aufhellung der Zeile unter der Maus */
    private void hover(DrawContext context, float y, float h) {
        if (over(paneX, y, paneW, h)) Ui.round(context, paneX, y, paneW, h, 5, 0x0AFFFFFF);
    }

    private static String label(Catalog.Option option) {
        if (option.key().equals("swapwheel.potions")) return tr("whitevisuals.swapwheel.key"); // Name der Einstellung stammt noch vom reinen Trankrad
        return tr("whitevisuals.option." + option.key().substring(option.key().indexOf('.') + 1));
    }

    private void switchCell(DrawContext context, Catalog.Option option, float x, float w, float y) {
        boolean on = settings.on(option.key());
        if (over(x, y, w, 17)) Ui.round(context, x, y, w, 17, 5, 0x0AFFFFFF);
        Ui.text(context, Ui.fit(label(option), w - 34), x + 8, y + 5, on ? WHITE : 0xFFB4B8C4);
        toggle(context, x + w - 21, y + 4, 1, glide(option.key(), on));
        spot(x, y, w, 17, false, (px, py, b) -> flip(option, on));
    }

    /** Beschreibung in einer Karte; Warnungen darunter in Gelb */
    private float about(DrawContext context, float y) {
        List<String> lines = wrap(tr("whitevisuals.desc." + editing.id()), paneW - 26); // Rand: kleine Schriftstufen laufen etwas breiter
        List<String> warnings = new java.util.ArrayList<>();
        if (Safety.NO_EFFECT_WITH_SHADERS.contains(editing.id()) && HandShader.irisPack()) warnings.addAll(wrap(tr("whitevisuals.guard.shaderpack"), paneW - 34));
        if (Safety.NOT_WITH_HMI.contains(editing.id())) warnings.addAll(wrap(tr(HoldMyItems.active(settings) ? "whitevisuals.guard.hmi" : "whitevisuals.guard.hmimaybe"), paneW - 34));
        if ((editing.id().equals("holdmyitems") || editing.id().equals("nea")) && !installedFor(editing.id()))
            warnings.addAll(wrap(tr("whitevisuals.guard.hmirestart"), paneW - 34));
        if (Safety.LIMITED_WITH_SHADERS.contains(editing.id()) && HandShader.irisPack()) warnings.addAll(wrap(tr("whitevisuals.guard.shaderbright"), paneW - 34));
        float h = 8 + lines.size() * 10 + (warnings.isEmpty() ? 0 : 4 + warnings.size() * 10);
        Ui.round(context, paneX, y, paneW, h, 7, 0x0AFFFFFF);
        float ty = y + 5;
        for (String line : lines) {
            Ui.text(context, line, paneX + 8, ty, SOFT);
            ty += 10;
        }
        if (!warnings.isEmpty()) {
            ty += 4;
            int tone = 0xFFFFB020;
            Ui.icon(context, Ui.Icon.SHIELD, paneX + 8, ty, 7, tone);
            for (String line : warnings) {
                Ui.text(context, line, paneX + 18, ty, Ui.mix(tone, 0xFFFFFF, 0.25f) | 0xFF000000);
                ty += 10;
            }
        }
        return y + h + 6;
    }

    /** Text auf eine Breite umbrechen; „ \n “ beginnt einen neuen Absatz */
    static List<String> wrap(String text, float width) {
        List<String> lines = new java.util.ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            if (word.equals("\n")) {
                if (!line.isEmpty()) lines.add(line);
                line = "";
                continue;
            }
            String next = line.isEmpty() ? word : line + " " + word;
            if (Ui.width(next) > width && !line.isEmpty()) {
                lines.add(line);
                next = word;
            }
            line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    /** Auswahl: Name links, rechts „2/4“, darunter die Werte als Chips in ihrer eigenen Breite; der gewählte ist in der Akzentfarbe getönt */
    private float choiceRow(DrawContext context, Catalog.Option option, String label, float y) {
        List<String> choices = Owned.visible(option.key(), option.choices());
        String current = settings.get(option.key()), count = (choices.indexOf(current) + 1) + "/" + choices.size();
        Ui.text(context, Ui.fit(label, paneW - 26 - Ui.width(count)), paneX + 8, y + 4.5f, 0xFFE4E6EE);
        if (choices.isEmpty()) {
            Ui.text(context, tr("whitevisuals.owned.none"), paneX + 8, y + 18, 0xFF8E93A2);
            return y + 31;
        }
        Ui.text(context, count, paneX + paneW - 8 - Ui.width(count), y + 4.5f, 0xFF7C8090);
        float x0 = paneX + 6, inner = paneW - 12, cx = x0, cy = y + 16;
        for (String choice : choices) {
            String name = Ui.fit(tr("whitevisuals.choice." + choice), inner - 11);
            float w = Ui.width(name) + 11;
            if (cx > x0 && cx + w > x0 + inner) {
                cx = x0;
                cy += 15.5f;
            }
            boolean active = current.equals(choice), hover = over(cx, cy, w, 13);
            float p = glide(option.key() + "=" + choice, active);
            Ui.round(context, cx, cy, w, 13, 4.5f, Ui.alpha(Ui.mix(0xFFFFFF, accent(), p), 0.045f + 0.36f * p + (hover ? 0.06f : 0)));
            Ui.text(context, name, cx + 5.5f, cy + 3, active || hover ? WHITE : 0xFFA9ADBB);
            spot(cx, cy, w, 13, false, (px, py, b) -> {
                settings.set(option.key(), choice);
                if (option.key().equals("design.theme")) theme(choice);
            });
            cx += w + 3;
        }
        return cy + 18;
    }

    /** Farbe: eine Zeile mit Farbpunkt; ein Klick klappt Vorlagen, Farbfeld und Farbton auf */
    private float colorRow(DrawContext context, Catalog.Option option, String label, float y) {
        boolean open = option.key().equals(openColor);
        int current = settings.color(option.key());
        hover(context, y, 17);
        Ui.text(context, Ui.fit(label, paneW - 74), paneX + 8, y + 5, open ? WHITE : 0xFFD6D6DC);
        String hex = String.format("#%06X", current), value = settings.get(option.key()).equals("accent") ? tr("whitevisuals.color.accent") : hex;
        Ui.text(context, value, paneX + paneW - 26 - Ui.width(value), y + 5, 0xFF8E93A2);
        // Kästchen mit Stift in der gewählten Farbe und einem Farbpunkt an der Ecke
        float bx = paneX + paneW - 20;
        Ui.round(context, bx, y + 1.5f, 14, 14, 4.5f, open ? 0x2CFFFFFF : 0x14FFFFFF);
        Ui.icon(context, Ui.Icon.PENCIL, bx + 3, y + 4, 7.5f, 0xFF000000 | Ui.mix(current, 0xFFFFFF, 0.25f));
        Ui.swatch(context, bx + 8.5f, y + 10, 5, 5, 2.5f, 0xFF000000 | current);
        Ui.outline(context, bx + 8.5f, y + 10, 5, 5, 2.5f, 0x70FFFFFF);
        spot(paneX, y, paneW, 17, false, (px, py, b) -> {
            openColor = open ? null : option.key();
        });
        return open ? colorPicker(context, option, y + 17) : y + 17;
    }

    /** Item Color: Bild, Name, Farbe auf getöntem Grund, Stift und Schalter in einer Zeile; der Stift klappt die Farbwahl auf */
    private float itemRow(DrawContext context, Catalog.Option option, float y) {
        String id = option.key().substring(option.key().indexOf('.') + 1);
        Catalog.Option color = Catalog.option(option.key() + "color");
        boolean on = settings.on(option.key()), open = color.key().equals(openColor);
        int rgb = settings.color(color.key());
        hover(context, y, 17);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(paneX + 5, y + 2);
        m.scale(0.8f, 0.8f);
        context.drawItem(itemIcons.computeIfAbsent(id, FtItems::icon), 0, 0);
        m.popMatrix();
        String hex = String.format("#%06X", rgb);
        float right = paneX + paneW - 24, edit = right - 15, pill = Ui.width(hex) + 8, px0 = edit - 3 - pill;
        boolean wide = px0 - paneX > 74; // schmale Spalten: statt der Zahl nur ein Farbfeld
        if (!wide) px0 = edit - 14;
        if (wide) {
            Ui.round(context, px0, y + 2.5f, pill, 12, 4, Ui.alpha(rgb, on ? 0.3f : 0.12f));
            Ui.text(context, hex, px0 + 4, y + 5, on ? WHITE : 0xFF8E93A2);
        } else Ui.swatch(context, px0, y + 3.5f, 11, 10, 3.5f, 0xFF000000 | rgb);
        Ui.round(context, edit, y + 2, 13, 13, 4, open || over(edit, y, 13, 17) ? 0x2CFFFFFF : 0x14FFFFFF);
        Ui.icon(context, Ui.Icon.PENCIL, edit + 2.8f, y + 4.8f, 7.5f, SOFT);
        Ui.text(context, Ui.fit(label(option), px0 - paneX - 24), paneX + 21, y + 5, on ? WHITE : 0xFFB4B8C4);
        toggle(context, paneX + paneW - 21, y + 4, 1, glide(option.key(), on));
        spot(paneX, y, px0 - paneX, 17, false, (px, py, b) -> flip(option, on));
        spot(right, y, 24, 17, false, (px, py, b) -> flip(option, on));
        spot(px0, y, right - px0, 17, false, (px, py, b) -> {
            openColor = open ? null : color.key();
        });
        return open ? colorPicker(context, color, y + 17) : y + 17;
    }

    private final Map<String, net.minecraft.item.ItemStack> itemIcons = new HashMap<>();

    private void flip(Catalog.Option option, boolean on) {
        settings.set(option.key(), on ? "off" : "on");
    }

    /** Vorlagen, Farbfeld, Farbton und HEX unter einer Farbzeile; liefert das Ende */
    private float colorPicker(DrawContext context, Catalog.Option option, float y) {
        int current = settings.color(option.key());
        String hex = String.format("#%06X", current);
        float fx = paneX + 8, fw = paneW - 16;
        // Vorlagen: gleichmäßig über die Breite, die gewählte mit Ring; „Akzent“ zuerst
        List<String> swatches = java.util.Arrays.stream(SWATCHES).filter(sw -> !sw.equals("accent") || option != Catalog.ACCENT).toList();
        float cell = fw / swatches.size();
        for (int i = 0; i < swatches.size(); i++) {
            String swatch = swatches.get(i);
            boolean follow = swatch.equals("accent");
            int rgb = follow ? accent() : Integer.parseInt(swatch.substring(1), 16);
            float cx = fx + i * cell + cell / 2;
            boolean chosen = settings.get(option.key()).equalsIgnoreCase(swatch), hover = over(cx - cell / 2, y, cell, 15);
            float d = hover ? 11 : 9.5f;
            Ui.swatch(context, cx - d / 2, y + 7.5f - d / 2, d, d, d / 2, 0xFF000000 | rgb);
            if (follow) Ui.bold(context, "A", cx - Ui.boldWidth("A") / 2f, y + 4, Ui.luminance(rgb) > 0.55f ? 0xFF000000 : WHITE); // folgt der Akzentfarbe des Menüs
            if (chosen) Ui.outline(context, cx - 7, y + 0.5f, 14, 14, 7, WHITE);
            spot(cx - cell / 2, y, cell, 15, false, (px, py, b) -> {
                settings.set(option.key(), swatch);
            });
        }
        y += 18;
        // Farbfeld (Sättigung nach rechts, Helligkeit nach oben), darunter der Farbton über die ganze Breite
        float[] hsb = Color.RGBtoHSB((current >> 16) & 255, (current >> 8) & 255, current & 255, null);
        float fh = 54, top = y, base = scroll;
        boolean light = Ui.light;
        Ui.light = false; // echte Farben
        Ui.round(context, fx, y, fw, fh, 0, WHITE);
        Ui.gradient(context, Ui.RAMP, fx, y, fw, fh, 0xFF000000 | Color.HSBtoRGB(hsb[0], 1, 1) & 0xFFFFFF);
        context.fillGradient(Math.round(fx), Math.round(y), Math.round(fx + fw), Math.round(y + fh), 0x00000000, Ui.alpha(0, Ui.fade));
        Ui.light = light;
        float kx = fx + hsb[1] * fw, ky = y + (1 - hsb[2]) * fh;
        Ui.outline(context, kx - 5, ky - 5, 10, 10, 5, 0x80000000);
        Ui.round(context, kx - 4.2f, ky - 4.2f, 8.4f, 8.4f, 4.2f, WHITE);
        Ui.swatch(context, kx - 3, ky - 3, 6, 6, 3, 0xFF000000 | current);
        spot(fx, y, fw, fh, true, (px, py, b) -> {
            float s = Math.max(0, Math.min(1, (px - fx) / fw)), v = 1 - Math.max(0, Math.min(1, (py + base - top) / fh));
            settings.set(option.key(), String.format("#%06x", Color.HSBtoRGB(hsb[0], s, v) & 0xFFFFFF));
        });
        y += fh + 6;
        Ui.light = false;
        Ui.gradient(context, Ui.HUE, fx, y, fw, 5, WHITE);
        Ui.light = light;
        float hx = fx + hsb[0] * fw;
        Ui.outline(context, hx - 5, y - 2.5f, 10, 10, 5, 0x80000000);
        Ui.round(context, hx - 4.2f, y - 1.7f, 8.4f, 8.4f, 4.2f, WHITE);
        Ui.swatch(context, hx - 3, y - 0.5f, 6, 6, 3, 0xFF000000 | Color.HSBtoRGB(hsb[0], 1, 1));
        spot(fx - 3, y - 3, fw + 6, 11, true, (px, py, b) -> {
            float t = Math.max(0, Math.min(0.999f, (px - fx) / fw));
            float s = hsb[1] < 0.15f ? 0.75f : hsb[1], v = hsb[2] < 0.3f ? 1f : hsb[2];
            settings.set(option.key(), String.format("#%06x", Color.HSBtoRGB(t, s, v) & 0xFFFFFF));
        });
        y += 12;
        // HEX: Klick kopiert; steht eine Farbe in der Zwischenablage, wird sie übernommen
        String hint = tr("whitevisuals.color.hexhint");
        boolean overHex = over(fx, y, fw, 13);
        Ui.round(context, fx, y, fw, 13, 4, overHex ? 0x1EFFFFFF : 0x0EFFFFFF);
        Ui.text(context, hex, fx + 6, y + 3, WHITE);
        if (Ui.width(hint) < fw - 60) Ui.text(context, hint, fx + fw - 6 - Ui.width(hint), y + 3, 0xFF8E93A2);
        spot(fx, y, fw, 13, false, (px, py, b) -> {
            String clip = client.keyboard.getClipboard().trim();
            if (clip.matches("#?[0-9a-fA-F]{6}") && !clip.replace("#", "").equalsIgnoreCase(hex.substring(1))) {
                settings.set(option.key(), "#" + clip.replace("#", "").toLowerCase(Locale.ROOT));
                notice(tr("whitevisuals.color.pasted"));
            } else {
                client.keyboard.setClipboard(hex);
                notice(tr("whitevisuals.color.copied"));
            }
        });
        return y + 18;
    }

    /** Gewählte Config der Liste: Name einer lokalen oder „cloud:“ und die Kennung einer Cloud-Config */
    private String picked;
    /** Module je Config, erst beim Anschauen gelesen; leer nach jeder Änderung der Liste */
    private final Map<String, List<String>> contents = new HashMap<>();
    private static final int LIST_W = 104;
    /** Schloss je Config, gemerkt bis zur nächsten Änderung der Liste: offen, Schlüssel bekannt, Schlüssel fehlt */
    private enum Lock { NONE, KNOWN, SHUT }
    private final Map<String, Lock> locks = new HashMap<>();

    private Lock lockOf(String name) {
        return locks.computeIfAbsent(name, n -> !settings.lockedPreset(n) ? Lock.NONE : settings.openPreset(n) == null ? Lock.SHUT : Lock.KNOWN);
    }

    /** Schlüssel aus dem Namensfeld, sonst aus der Zwischenablage */
    private void unlock(String name) {
        boolean fits = settings.unlockPreset(name, ConfigLock.normal(presetName) != null ? presetName : client.keyboard.getClipboard());
        if (fits) {
            presetName = "";
            listed();
        }
        notice(tr(fits ? "whitevisuals.config.opened" : "whitevisuals.config.wrongkey"));
    }

    private List<String> contentsOf(String key, java.util.function.Supplier<String> json) {
        return contents.computeIfAbsent(key, k -> {
            List<String> names = new ArrayList<>();
            try {
                for (var id : com.google.gson.JsonParser.parseString(json.get()).getAsJsonObject().getAsJsonArray("modules"))
                    if (Catalog.HOME.containsKey(id.getAsString())) names.add(moduleName(id.getAsString()));
            } catch (RuntimeException broken) {
                return List.of(); // unlesbare Datei: Zeile bleibt, Laden meldet den Fehler
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return names;
        });
    }

    /** Links die Liste, rechts die gewählte Config mit ihren Modulen und allem, was man mit ihr tun kann */
    private float configs(DrawContext context) {
        Online online = OnlineClient.online;
        boolean linked = online != null && online.online() && online.linked();
        List<Online.CloudConfig> clouds = linked ? online.cloud : List.of();
        if (picked == null || !presets.contains(picked) && clouds.stream().noneMatch(c -> picked.equals("cloud:" + c.id()))) picked = presets.isEmpty() ? null : presets.get(0);
        String cursor = System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "";

        float y = paneTop + 4;
        for (String name : presets) y = configRow(context, name, name, y);
        if (presets.isEmpty()) {
            sized(context, tr("whitevisuals.config.empty"), paneX, y + 6, 0.8f, SOFT);
            y += 14;
        }
        y += 5;
        y = link(context, paneX, y, "+ " + tr("whitevisuals.config.import"), () -> imported(client.keyboard.getClipboard()));
        y = link(context, paneX, y, "+ " + tr("whitevisuals.config.importfile"), this::importFile) + 6;
        Ui.text(context, "Cloud", paneX, y, 0xB0FFFFFF);
        y += 13;
        if (linked) {
            for (Online.CloudConfig config : clouds) y = configRow(context, "cloud:" + config.id(), config.name(), y);
            if (clouds.isEmpty()) y = lines(context, tr("whitevisuals.cloud.empty"), paneX, y, LIST_W, 3);
            y = link(context, paneX, y + 3, "+ " + tr("whitevisuals.cloud.redeem"), () -> {
                String code = presetName.trim();
                if (code.length() < 6) notice(tr("whitevisuals.cloud.code"));
                else online.fetchShared(code, (name, json) -> imported(json, name));
            });
        } else {
            String why = online == null || !online.configured() ? "whitevisuals.cloud.unavailable" : !online.online() ? "whitevisuals.cloud.offline" : "whitevisuals.cloud.link";
            String text = tr(why).replaceFirst("^[^:]*: ", "");
            y = lines(context, text.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + text.substring(1), paneX, y, LIST_W, 4);
        }

        // Rechte Seite bleibt beim Scrollen der Liste stehen
        float x = paneX + LIST_W + 14, w = paneW - LIST_W - 14, top = paneTop + scroll, bottom = paneBottom + scroll;
        context.fill(Math.round(x - 8), Math.round(top + 4), Math.round(x - 8) + 1, Math.round(bottom - 2), Ui.tone(FAINT));
        // Unten: aktuelle Einstellungen unter einem Namen sichern (einfach tippen, Eingabetaste speichert)
        float save = Ui.width(tr("whitevisuals.config.save")) + 16, field = bottom - 20;
        boolean shut = picked != null && presets.contains(picked) && lockOf(picked) == Lock.SHUT;
        Ui.text(context, presetName.isEmpty() && renaming == null ? tr(shut ? "whitevisuals.config.key" : "whitevisuals.config.name") : Ui.fit(presetName, w - save - 14) + (renaming == null ? cursor : ""), x, field + 4, presetName.isEmpty() ? 0xB0FFFFFF : WHITE);
        Ui.round(context, x, field + 15, w - save - 6, 0.7f, 0, presetName.isEmpty() ? 0x40FFFFFF : 0xE0FFFFFF);
        solid(context, x + w - save, field, save, tr("whitevisuals.config.save"), false, this::savePreset);
        boolean fresh = notice != null && System.currentTimeMillis() - noticeAt < 3000;
        if (fresh) sized(context, Ui.fit(notice, w / 0.85f), x, field - 8, 0.85f, WHITE);
        if (picked == null) return y;

        String key = picked;
        Online.CloudConfig cloud = clouds.stream().filter(c -> key.equals("cloud:" + c.id())).findFirst().orElse(null);
        boolean edit = key.equals(renaming), sure = key.equals(deleting);
        String title = edit ? renameText + cursor : cloud != null ? cloud.name() : key;
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, top + 5);
        matrices.scale(1.5f, 1.5f);
        Ui.bold(context, Ui.fit(title, w / 1.5f), 0, 0, WHITE);
        matrices.popMatrix();
        if (edit) Ui.round(context, x, top + 20, w, 0.7f, 0, 0xE0FFFFFF);
        Lock lock = cloud != null ? Lock.NONE : lockOf(key);
        if (shut) lines(context, tr("whitevisuals.config.lockhint"), x, top + 26, w, 7);
        else {
            List<String> modules = contentsOf(key, () -> cloud != null ? cloud.json() : settings.openPreset(key));
            Ui.text(context, Text.translatable("whitevisuals.config.count", modules.size()).getString(), x, top + 24, 0xC4FFFFFF);
            lines(context, String.join(", ", modules), x, top + 39, w, 7);
        }

        float ay = top + 118;
        solid(context, x, ay, w, tr(shut ? "whitevisuals.config.open" : "whitevisuals.config.load"), true, () -> {
            if (shut) unlock(key);
            else if (cloud != null) imported(cloud.json(), cloud.name());
            else settings.loadPreset(key);
        });
        float left = x, right = x + w / 2, ly = ay + 22;
        if (cloud != null) {
            link(context, left, ly, tr("whitevisuals.cloud.share"), () -> online.shareCloud(cloud.id(), code -> {
                client.keyboard.setClipboard(code);
                notice(Text.translatable("whitevisuals.cloud.shared", code).getString());
            }));
        } else {
            link(context, left, ly, tr("whitevisuals.config.rename"), () -> {
                if (edit) finishRename();
                else startRename(key);
            });
            link(context, right, ly, tr("whitevisuals.config.copy"), () -> {
                String json = settings.exportPreset(key);
                if (json != null) client.keyboard.setClipboard(json);
                notice(tr("whitevisuals.config.copied"));
            });
            link(context, left, ly + 13, tr("whitevisuals.config.export"), () -> exportFile(key));
            if (lock == Lock.NONE) link(context, left, ly + 26, tr("whitevisuals.config.lock"), () -> {
                String code = settings.lockPreset(key);
                if (code != null) client.keyboard.setClipboard(code);
                notice(tr(code != null ? "whitevisuals.config.locked" : "whitevisuals.config.failed"));
                listed();
            });
            if (lock == Lock.KNOWN) {
                link(context, left, ly + 26, tr("whitevisuals.config.lockcopy"), () -> {
                    client.keyboard.setClipboard(settings.keyOf(key));
                    notice(tr("whitevisuals.config.keycopied"));
                });
                link(context, right, ly + 26, tr("whitevisuals.config.unlock"), () -> {
                    boolean done = settings.removeLock(key);
                    notice(tr(done ? "whitevisuals.config.unlocked" : "whitevisuals.config.wrongkey"));
                    listed();
                });
            }
            // Der Server kennt nur offene Configs
            if (linked && lock == Lock.NONE) link(context, right, ly + 26, tr("whitevisuals.cloud.upload"), () -> online.uploadConfig(key, settings.exportPreset(key)));
        }
        // Löschen braucht einen zweiten Klick
        link(context, right, cloud != null ? ly : ly + 13, tr(sure ? "whitevisuals.config.sure" : "whitevisuals.config.delete"), () -> {
            if (!sure) {
                deleting = key;
                return;
            }
            if (cloud != null) online.deleteCloud(cloud.id());
            else {
                settings.deletePreset(key);
                listed();
            }
            deleting = null;
        });
        return y;
    }

    /** Liste neu lesen und gemerkte Inhalte vergessen */
    private void listed() {
        presets = settings.presets();
        contents.clear();
        locks.clear();
    }

    /** Eine Zeile der Liste: nur der Name; die gewählte ist hell und hat links einen Strich */
    private float configRow(DrawContext context, String key, String name, float y) {
        boolean on = key.equals(picked), hover = over(paneX, y, LIST_W, 15);
        float in = glide("config:" + key, on);
        if (in > 0.02f) Ui.round(context, paneX, y + 7.5f - 5 * in, 1.5f, 10 * in, 0, Ui.alpha(0xFFFFFF, in));
        Lock lock = presets.contains(key) ? lockOf(key) : Lock.NONE;
        Ui.text(context, Ui.fit(name, LIST_W - (lock == Lock.NONE ? 10 : 22)), paneX + 7 * in, y + 3.5f, on || hover ? WHITE : 0xC4FFFFFF);
        if (lock != Lock.NONE) Ui.icon(context, Ui.Icon.LOCK, paneX + LIST_W - 10, y + 4, 7, lock == Lock.SHUT ? WHITE : 0x80FFFFFF);
        spot(paneX, y, LIST_W, 15, false, (px, py, b) -> {
            picked = key;
            deleting = renaming = null;
        });
        return y + 15;
    }

    /** Handlung als Wort: beim Überfahren hell und unterstrichen. Liefert die nächste Zeile. */
    private float link(DrawContext context, float x, float y, String label, Runnable action) {
        float w = Ui.width(label);
        boolean hover = over(x, y, w, 12);
        Ui.text(context, label, x, y + 2, hover ? WHITE : 0xD0FFFFFF);
        if (hover) Ui.round(context, x, y + 11.5f, w, 0.7f, 0, 0xE0FFFFFF);
        spot(x, y, w, 12, false, (px, py, b) -> action.run());
        return y + 13;
    }

    /** Fester Knopf ohne Rahmen: weiß für die wichtigste Handlung, sonst nur angedeutet */
    private void solid(DrawContext context, float x, float y, float width, String label, boolean strong, Runnable action) {
        boolean hover = over(x, y, width, 16);
        Ui.round(context, x, y, width, 16, 3, strong ? hover ? 0xFFFFFFFF : 0xE6FFFFFF : hover ? 0xFFFFFFFF : 0x1FFFFFFF);
        Ui.text(context, label, x + (width - Ui.width(label)) / 2f, y + 4, strong || hover ? 0xFF0B0B10 : WHITE);
        spot(x, y, width, 16, false, (px, py, b) -> action.run());
    }

    /** Kleiner grauer Fließtext, umgebrochen, höchstens max Zeilen; liefert das Ende */
    private static float lines(DrawContext context, String text, float x, float y, float width, int max) {
        float size = 0.8f, room = width / size * 0.92f; // kleine Schrift läuft etwas breiter als die skalierte große
        String line = "";
        int row = 0;
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (Ui.width(next) <= room) {
                line = next;
                continue;
            }
            if (row == max - 1) {
                sized(context, Ui.fit(next + " ……", room), x, y + row * 10 + 4, size, 0xB0FFFFFF);
                return y + max * 10 + 2;
            }
            sized(context, Ui.fit(line, room), x, y + row++ * 10 + 4, size, 0xB0FFFFFF);
            line = word;
        }
        sized(context, Ui.fit(line, room), x, y + row * 10 + 4, size, 0xB0FFFFFF);
        return y + (row + 1) * 10 + 2;
    }

    private void startRename(String name) {
        renaming = name;
        renameText = name;
    }

    /** Neuen Namen übernehmen; unverändert oder ungültig: nichts tun */
    private void finishRename() {
        String to = renameText.trim();
        boolean done = renaming != null && (to.equals(renaming) || settings.renamePreset(renaming, to));
        if (done) {
            picked = to;
            renaming = null;
            listed();
        }
    }

    private void imported(String json) {
        imported(json, "Import");
    }

    /** Aus Zwischenablage, Datei oder Cloud als lokale Config übernehmen (danach „Laden“) */
    private void imported(String json, String base) {
        String name = json == null ? null : settings.importPreset(json, base);
        notice(name == null ? tr("whitevisuals.config.failed") : Text.translatable("whitevisuals.config.imported", name).getString());
        listed();
        if (name != null) picked = name;
        if (name != null && lockOf(name) != Lock.SHUT) startRename(name); // verschlossen: das Feld wartet auf den Schlüssel; sonst gleich einen eigenen Namen geben statt „Import 2“
    }

    /* Datei-Dialoge des Systems (blockieren kurz, wie jeder Datei-Dialog) */
    private void importFile() {
        String path;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(tr("whitevisuals.config.importfile"), "", filters, "JSON", false);
        }
        if (path == null) return;
        try {
            java.nio.file.Path file = java.nio.file.Path.of(path);
            imported(java.nio.file.Files.size(file) > 256 * 1024 ? null : java.nio.file.Files.readString(file));
        } catch (java.io.IOException | RuntimeException error) {
            imported(null);
        }
    }

    private void choosePicture() {
        String path;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.png"));
            filters.flip();
            path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(tr("whitevisuals.picture.load"), "", filters, "PNG", false);
        }
        if (path != null) loadPicture(java.nio.file.Path.of(path));
    }

    private void loadPicture(java.nio.file.Path file) {
        boolean ok = Pictures.load(file);
        if (ok) settings.set("picture.image", "ownpng");
        notice(tr(ok ? "whitevisuals.picture.loaded" : "whitevisuals.picture.failed"));
    }

    /** PNG ins offene Menü des Bild-Moduls gezogen */
    @Override
    public void onFilesDropped(List<java.nio.file.Path> paths) {
        if (editing != null && editing.id().equals("picture") && !paths.isEmpty()) loadPicture(paths.getFirst());
    }

    private void exportFile(String name) {
        String json = settings.exportPreset(name);
        if (json == null) return;
        String path;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_saveFileDialog(tr("whitevisuals.config.file"), "aetherisclient-" + name + ".json", filters, "JSON");
        }
        if (path == null) return;
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of(path), json);
            notice(tr("whitevisuals.config.saved"));
        } catch (java.io.IOException | RuntimeException error) {
            notice(tr("whitevisuals.config.failed"));
        }
    }

    private void notice(String text) {
        notice = text;
        noticeAt = System.currentTimeMillis();
    }

    /** Für den Spieltest: Menü über einem anderen Fenster öffnen */
    /** Für den Spieltest: Eintrag der Seitenleiste öffnen wie per Klick */
    public void testRail(String id) {
        openPanel(id, 46);
    }

    public static MenuScreen testOpen(net.minecraft.client.gui.screen.Screen parent) {
        return new MenuScreen(Visuals.settings, parent);
    }

    /** Für den Spieltest: Optionen eines Moduls öffnen */
    public void testEdit(String module) {
        edit(Catalog.MODULES.get(module));
    }

    /** Öffnet das Config-Fenster (auch für den Spieltest) */
    public void showConfigs() {
        back();
        presetsOpen = true;
        listed();
        deleting = null;
        Online online = OnlineClient.online;
        if (online != null && online.online() && online.linked()) online.refreshCloud();
    }

    private void savePreset() {
        String name = presetName.trim();
        if (picked != null && presets.contains(picked) && lockOf(picked) == Lock.SHUT && ConfigLock.normal(name) != null) {
            unlock(picked);
            return;
        }
        if (!settings.savePreset(name)) {
            if (presets.contains(name) && lockOf(name) == Lock.SHUT) notice(tr("whitevisuals.config.needkey"));
            return;
        }
        presetName = "";
        picked = name;
        listed();
    }

    /** Pille der Kopfzeile: Icon und Text, Breite passt zum Text */

    /** Runder Knopf mit gezeichnetem Icon statt Schriftzeichen (die fehlen in der Schrift und wirken verschwommen) */
    private void iconButton(DrawContext context, float x, float y, Ui.Icon icon, Runnable action) {
        boolean hover = over(x, y, 22, 16);
        Ui.round(context, x, y, 22, 16, 8, hover ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, x, y, 22, 16, 8, hover ? 0x99FFFFFF : 0x26FFFFFF);
        Ui.icon(context, icon, x + 7, y + 4, 8, WHITE);
        spot(x, y, 22, 16, false, (px, py, b) -> action.run());
    }

    private void button(DrawContext context, float x, float y, float width, String label, Runnable action) {
        boolean hover = over(x, y, width, 16);
        Ui.round(context, x, y, width, 16, 8, hover ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, x, y, width, 16, 8, hover ? 0x99FFFFFF : 0x26FFFFFF);
        Ui.text(context, label, x + (width - Ui.width(label)) / 2f, y + 4, WHITE);
        spot(x, y, width, 16, false, (px, py, b) -> action.run());
    }

    /* Klickflächen im Scrollbereich zählen nur, soweit sie sichtbar sind; gespeichert in Fensterkoordinaten */
    private void spot(float x, float y, float width, float height, boolean draggable, Hit action) {
        if (zoom != 1) { // aufgeklappte Einstellungen: Fläche ins Fenster umrechnen, Klicks zurück in ihre Koordinaten
            float z = zoom, zx = zoomX, zy = zoomY, s = scroll;
            Hit inner = action;
            action = (px, py, b) -> inner.at((px - zx) / z, (py + s - zy) / z - s, b);
            x = zx + x * z;
            y = zy + y * z;
            width *= z;
            height *= z;
        }
        if (inPane) {
            float top = Math.max(y - scroll, paneTop), bottom = Math.min(y - scroll + height, paneBottom);
            if (bottom <= top) return;
            spots.add(new Spot(x, top, width, bottom - top, draggable, action));
        } else {
            spots.add(new Spot(x, y, width, height, draggable, action));
        }
    }

    private float volume() {
        return client == null ? 1 : client.options.getSoundVolume(SoundCategory.MASTER);
    }

    /** Fremde Mod zum Modul geladen? Sonst lädt sie erst der Launcher beim nächsten Start */
    private static boolean installedFor(String module) {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(module.equals("nea") ? "notenoughanimations" : "holdmyitems");
    }

    void toggle(String module) {
        settings.toggle(module);
        // Hold My Items lässt sich im laufenden Spiel nicht entladen: Hände kommen/gehen erst beim nächsten Start über den Launcher
        if ((module.equals("holdmyitems") || module.equals("nea")) && settings.enabled(module) && !installedFor(module)) notice(tr("whitevisuals.guard.hmirestart"));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) return true; // beim Ausblenden nichts mehr anklicken
        if (inPanel(click.x(), click.y())) return panelScreen.mouseClicked(shifted(click), doubled);
        if (binding != null && click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) { // Maustaste binden (rechts, Mitte, Seitentasten); links bleibt zum Klicken
            settings.set(binding, String.valueOf(Keys.mouse(click.button())));
            binding = null;
            return true;
        }
        if (waiting != null && click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            bound(Keys.mouse(click.button()));
            return true;
        }
        waiting = null; // Klick daneben bricht ab; die Zeile selbst hat ihren Stand schon beim Zeichnen gemerkt
        type(null);
        if (panelScreen != null) closePanel(); // Klick daneben schließt das Fenster (ein anderer Eintrag öffnet gleich sein eigenes)
        float x = (float) ((click.x() - originX) / scale), y = (float) ((click.y() - originY) / scale);
        // Klick neben das Einstellungsfenster schließt es, derselbe Pfeil soll es aber nicht gleich wieder öffnen
        String was = pop != null && !(x >= pop[0] && x < pop[0] + pop[2] && y >= pop[1] && y < pop[1] + pop[3]) ? expanded : null;
        if (was != null) expanded = openColor = null;
        // Zuletzt Gezeichnetes liegt oben
        for (int i = spots.size() - 1; i >= 0; i--) {
            Spot spot = spots.get(i);
            if (x >= spot.x && x <= spot.x + spot.width && y >= spot.y && y <= spot.y + spot.height) {
                if (spot.draggable) dragging = spot;
                if (spot.action == NOTHING) return true;
                spot.action.at(x, y, click.button());
                if (was != null && was.equals(expanded)) expanded = null;
                return true;
            }
        }
        return was != null;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging == null && inPanel(click.x(), click.y())) return panelScreen.mouseDragged(shifted(click), deltaX, deltaY);
        if (dragging == null) return false;
        dragging.action.at((float) ((click.x() - originX) / scale), (float) ((click.y() - originY) / scale), click.button());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (panelScreen != null) panelScreen.mouseReleased(shifted(click));
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (inPanel(mouseX, mouseY)) {
            double[] at = toPanel(mouseX, mouseY);
            return panelScreen.mouseScrolled(at[0], at[1], horizontal, vertical);
        }
        if (searching) {
            findGoal -= (float) vertical * FIND_ROW * 2;
            return true;
        }
        if (presetsOpen || editing != null) {
            scrollGoal = Math.max(0, scrollGoal - (float) vertical * ROW * 2);
            return true;
        }
        if (pop != null && expanded != null) {
            float px = (float) ((mouseX - originX) / scale) - pop[0], py = (float) ((mouseY - originY) / scale) - pop[1];
            if (px >= 0 && px < pop[2] && py >= 0 && py < pop[3]) {
                popGoal -= (float) vertical * ROW * 1.6f; // Grenzen setzt popup()
                return true;
            }
        }
        if (cardLayout()) {
            cardGoal = Math.max(0, cardGoal - (float) vertical * ROW * 3);
            return true;
        }
        float x = (float) ((mouseX - originX) / scale), y = (float) ((mouseY - originY) / scale);
        for (Map.Entry<String, float[]> area : columnArea.entrySet()) {
            float[] r = area.getValue();
            if (x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]) {
                String key = area.getKey() + "#goal";
                columnScroll.put(key, Math.max(0, columnScroll.getOrDefault(key, 0f) - (float) vertical * ROW * 2));
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (closing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) close();
            return true;
        }
        // offenes Fenster der Seitenleiste bekommt die Tasten; Esc schließt es (eingebettete Configs/Design entscheiden selbst)
        if (panelScreen != null && panelShown.value() > 0.5f) {
            if (key == GLFW.GLFW_KEY_ESCAPE && !(panelScreen instanceof MenuScreen)) closePanel();
            else panelScreen.keyPressed(input);
            return true;
        }
        if (binding != null) {
            // Esc oder Rücktaste: keine Taste
            // Modul-Schalter: Umschalt, Strg, Alt, Super nicht annehmen (sonst schaltet Schleichen das Modul um)
            if (binding.endsWith(".key") && key >= GLFW.GLFW_KEY_LEFT_SHIFT && key <= GLFW.GLFW_KEY_RIGHT_SUPER) return true;
            settings.set(binding, key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? "0" : String.valueOf(key));
            binding = null;
            return true;
        }
        if (waiting != null) { // Esc und Rücktaste: keine Taste
            bound(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? 0 : key);
            return true;
        }
        if (typing != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) type(null);
            else if (key == GLFW.GLFW_KEY_TAB) {
                int at = 0;
                while (at < fields.size() && !fields.get(at).id.equals(typing.id)) at++;
                type(at + 1 < fields.size() ? fields.get(at + 1) : null);
            } else if (input.isPaste()) write(typed + client.keyboard.getClipboard().strip());
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !typed.isEmpty()) write(input.hasCtrlOrCmd() ? "" : typed.substring(0, typed.offsetByCodePoints(typed.length(), -1)));
            return true;
        }
        if (presetsOpen && renaming != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) renaming = null;
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) finishRename();
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !renameText.isEmpty()) renameText = renameText.substring(0, renameText.length() - 1);
            return true;
        }
        if (presetsOpen) {
            // Rechte Umschalttaste schließt hier nicht: Sie wird zum Tippen gebraucht
            if (key == GLFW.GLFW_KEY_ESCAPE) back();
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) savePreset();
            else if (input.isPaste()) {
                String pasted = client.keyboard.getClipboard().strip();
                if (pasted.length() <= 24 && Settings.validPreset(pasted)) presetName = pasted;
            }
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !presetName.isEmpty()) presetName = presetName.substring(0, presetName.length() - 1);
            return true;
        }
        if (searching) {
            if (key == GLFW.GLFW_KEY_ESCAPE) closeSearch();
            else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !found.isEmpty()) reveal(found.get(0).module());
            else if (key == GLFW.GLFW_KEY_TAB) search(search + completion());
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) search(search.substring(0, search.length() - 1));
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && editing != null) {
            back();
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && input.hasCtrlOrCmd() && editing == null) {
            openSearch();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && pop != null && expanded != null) {
            expanded = openColor = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) return true;
        if (panelScreen != null && panelShown.value() > 0.5f) return panelScreen.charTyped(input);
        if (typing != null) {
            if (input.isValidChar()) write(typed + input.asString());
            return true;
        }
        if (presetsOpen && renaming != null) {
            String next = renameText + input.asString();
            if (next.length() <= 24 && Settings.validPreset(next.stripTrailing())) renameText = next;
            return true;
        }
        if (presetsOpen) {
            // Nur Zeichen annehmen, aus denen ein gültiger Name werden kann
            String next = presetName + input.asString();
            if (next.length() <= 24 && Settings.validPreset(next.stripTrailing())) presetName = next;
            return true;
        }
        if (!searching || !input.isValidChar() || search.length() >= 24) return false;
        search(search + input.asString());
        return true;
    }

    @Override
    public void close() {
        // Erst ausblenden; ein zweites Schließen während der Animation geht sofort
        if (closing) client.setScreen(parent);
        else closing = true;
    }

    /** Für den Spieltest: Farbfeld einer Einstellung aufklappen */
    public void openColor(String key) {
        openColor = key;
    }

    /** Für den Spieltest: Einstellungen eines Moduls öffnen */
    /** Für den Spieltest: Einstellungen des Menüs aufklappen */
    public void showDock() {
        dockOpen = true;
    }

    public void edit(String module) {
        edit(Catalog.MODULES.get(module));
    }

    @Override
    public void removed() {
        settings.preview = null;
        PreviewCam.hide();
        settings.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
