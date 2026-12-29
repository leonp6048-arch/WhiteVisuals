package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Auswahlrad: Wurf- und Verweiltränke aus Schnellleiste und Inventar kommen von selbst hinein, weitere Gegenstände legt man über den
 * Knopf „+“ über dem Rad aus dem Inventar dazu (WheelItems; Modus „Nur Tränke“: keine). Rechtsklick nimmt eine Sorte aus dem Rad. Taste halten, mit der Maus wählen, loslassen: Wurfgegenstände werden sofort einmal
 * benutzt, alles andere kommt in die Hand. Nur Inventar-Klicks wie beim normalen Umsortieren.
 */
final class SwapWheelScreen extends Screen {
    private static final float INNER = 54, OUTER = 100;
    private static final int DARK = 0x0B0B0D, MILK = 0xE8EAF4;

    /** Eine Sorte: ein Stapel als Vorbild, die Gesamtzahl und was sie bewirkt */
    private static final class Sort {
        final ItemStack stack;
        final String key;
        final List<String> buffs;
        final int color;
        int count;
        float glow;

        Sort(ItemStack stack, String key) {
            this.stack = stack.copyWithCount(1);
            this.key = key;
            this.buffs = buffs(stack);
            var potion = stack.get(DataComponentTypes.POTION_CONTENTS);
            String known = FtItems.key(stack);
            this.color = !known.isEmpty() ? Visuals.settings.color("itemcolor." + known + "color")
                : potion == null ? Ui.lightOn() ? 0xC56A88 : MILK : Ui.mix(potion.getColor() & 0xFFFFFF, 0xFFFFFF, 0.25f); // dunkle Tränke bleiben sichtbar
        }
    }

    private final int key;
    private final List<Sort> sorts = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private int hovered = -1;
    private long last = opened;
    private double needle = Double.NaN;
    private float plus; // Aufleuchten des Knopfs „+“

    SwapWheelScreen(int key) {
        super(Text.empty());
        this.key = key;
        fill();
    }

    /** Erst die selbst gelegten (auch wenn gerade keiner da ist, sonst rutschen die Plätze), dann die Tränke */
    private void fill() {
        sorts.clear();
        if (own()) for (String line : WheelItems.all()) {
            ItemStack stack = WheelItems.stack(line);
            if (!stack.isEmpty()) sorts.add(new Sort(stack, line));
        }
        var inventory = MinecraftClient.getInstance().player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            String id = fits(stack) ? sortKey(stack) : WheelItems.line(stack);
            int at = -1;
            for (int s = 0; s < sorts.size(); s++) if (sorts.get(s).key.equals(id)) at = s;
            if (at < 0) {
                if (!fits(stack) || sorts.size() >= 18 || WheelItems.hidden().contains(id)) continue;
                sorts.add(new Sort(stack, id));
                at = sorts.size() - 1;
            } else if (sorts.get(at).count == 0) sorts.set(at, new Sort(stack, id)); // echter Stapel statt Vorbild: mit Beschreibung des Servers
            sorts.get(at).count += stack.getCount();
        }
    }

    /** Eigene Gegenstände erlaubt; sonst liegen nur Tränke im Rad */
    private static boolean own() {
        return !Visuals.settings.get("swapwheel.wheelmode").equals("wheelpotions");
    }

    private static boolean inWheel(ItemStack stack) {
        return fits(stack) ? !WheelItems.hidden().contains(sortKey(stack)) : own() && WheelItems.all().contains(WheelItems.line(stack));
    }

    static boolean fits(ItemStack stack) {
        return stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION);
    }

    /** Gleiche Wirkung = gleiche Sorte: Server hängen unsichtbare Daten an, darum zählen nicht alle Eigenschaften, nur die sichtbare Wirkung */
    static String sortKey(ItemStack stack) {
        List<String> effects = new ArrayList<>();
        var potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (potion != null) for (var effect : potion.getEffects()) effects.add(effect.getTranslationKey() + "/" + effect.getAmplifier() + "/" + effect.getDuration());
        effects.sort(null);
        String item = stack.getItem().toString();
        if (!effects.isEmpty()) return item + effects;
        return item + stack.getName().getString().replaceAll("\\p{Cntrl}", " ");
    }

    /** Was die Sorte bewirkt: Trank-Effekte und Werte, sonst die Beschreibung des Servers */
    static List<String> buffs(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        var potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (potion != null) for (var effect : potion.getEffects()) {
            int ticks = Math.round(effect.getDuration() * stack.getOrDefault(DataComponentTypes.POTION_DURATION_SCALE, 1f));
            lines.add(Text.translatable(effect.getTranslationKey()).getString() + (effect.getAmplifier() > 0 ? " " + Settings.level(effect.getAmplifier()) : "")
                + (ticks > 20 ? " " + Settings.duration(ticks) : "")); // sofort wirkende und endlose Effekte ohne Zeit
        }
        var values = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (values != null) for (var entry : values.modifiers()) {
            var modifier = entry.modifier();
            boolean plain = modifier.operation() == net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE;
            String value = new java.text.DecimalFormat("+0.##;-0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(modifier.value() * (plain ? 1 : 100));
            lines.add(value + (plain ? " " : "% ") + Text.translatable(entry.attribute().value().getTranslationKey()).getString());
        }
        var lore = stack.get(DataComponentTypes.LORE);
        if (lines.isEmpty() && lore != null) for (Text line : lore.lines()) if (!line.getString().isBlank()) lines.add(line.getString().strip());
        return lines;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Rechts das Inventar zum Belegen: 9 × 4 Fächer wie im Spiel, unten die Schnellleiste */
    private static final int CELL = 20, PANEL_W = 9 * CELL + 14, PANEL_H = 4 * CELL + 50;
    private boolean edit;
    private float slide; // 0 = Rad in der Mitte, 1 = Rad links, Inventar rechts

    private float centerX() {
        float left = Math.max(OUTER + 12, (width - PANEL_W) / 2f - 12);
        return width / 2f + (left - width / 2f) * slide;
    }

    private float panelX() {
        return Math.min(width - PANEL_W - 6, centerX() + OUTER + 24);
    }

    private float panelY() {
        return height / 2f - PANEL_H / 2f;
    }

    /** Knopf „+“ über dem Rad: außerhalb der Felder und nur per Klick, damit ihn beim Wählen niemand aus Versehen trifft */
    private static final float PLUS_W = 34, PLUS_H = 18;

    private float plusY() {
        return Math.max(4, height / 2f - OUTER - 24 - PLUS_H);
    }

    private boolean overPlus(double x, double y) {
        return Math.abs(x - centerX()) <= PLUS_W / 2 && y >= plusY() && y <= plusY() + PLUS_H;
    }

    /** Inventarplatz unter der Maus, -1 = keiner */
    private int slotAt(double x, double y) {
        double dx = x - panelX() - 7, dy = y - panelY() - 32;
        if (dy >= 3 * CELL) dy -= 5; // Abstand über der Schnellleiste
        int col = (int) Math.floor(dx / CELL), row = (int) Math.floor(dy / CELL);
        return col < 0 || col > 8 || row < 0 || row > 3 ? -1 : row == 3 ? col : 9 + row * 9 + col;
    }

    private void panel(DrawContext context, int mouseX, int mouseY) {
        float x = panelX() + 16 * (1 - slide), y = panelY();
        Ui.fade = slide;
        Ui.round(context, x, y, PANEL_W, PANEL_H, 10, Ui.alpha(Ui.matte(), 0.95f));
        Ui.bold(context, Text.translatable("whitevisuals.swapwheel.inventory").getString(), x + 9, y + 7, 0xFFFFFFFF);
        Ui.text(context, Ui.fit(Text.translatable("whitevisuals.swapwheel.hint").getString(), PANEL_W - 18), x + 9, y + 18, 0xFF8E93A2);
        int over = slotAt(mouseX, mouseY);
        var inventory = client.player.getInventory();
        for (int i = 0; i < 36; i++) {
            float sx = x + 7 + i % 9 * CELL, sy = y + 32 + (i < 9 ? 3 * CELL + 5 : (i / 9 - 1) * CELL);
            ItemStack stack = inventory.getStack(i);
            boolean bound = !stack.isEmpty() && inWheel(stack), locked = !own() && !fits(stack);
            Ui.round(context, sx + 1, sy + 1, CELL - 2, CELL - 2, 4, i == over && !locked && !stack.isEmpty() ? 0x38FFFFFF : 0x14FFFFFF);
            if (bound) Ui.outline(context, sx + 1, sy + 1, CELL - 2, CELL - 2, 4, 0xFFFFFFFF);
            if (stack.isEmpty() || slide < 0.6f) continue;
            context.drawItem(stack, Math.round(sx + 2), Math.round(sy + 2));
            context.drawStackOverlay(client.textRenderer, stack, Math.round(sx + 2), Math.round(sy + 2));
            if (locked) Ui.round(context, sx + 1, sy + 1, CELL - 2, CELL - 2, 4, Ui.alpha(Ui.matte(), 0.7f)); // Modus „Nur Tränke“
        }
        Ui.fade = 1;
        if (over >= 0 && !inventory.getStack(over).isEmpty()) context.drawItemTooltip(client.textRenderer, inventory.getStack(over), mouseX, mouseY);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int n = sorts.size();
        long now = System.currentTimeMillis();
        float open = 1 - Math.min(1, (now - opened) / 70f), k = 1 - open * open * open, size = 0.86f + 0.14f * k;
        long shownAt = last;
        float follow = 1 - (float) Math.exp(-(now - last) / 25f); // gleich schnell bei jeder Bildrate
        slide = edit ? slide + (1 - slide) * (1 - (float) Math.exp(-(now - shownAt) / 55f)) : 0;
        if (slide > 0.995f) slide = 1;
        last = now;
        float cx = centerX(), cy = height / 2f;
        double part = Math.PI * 2 / n;
        int before = hovered;
        hovered = aimed(mouseX, mouseY);
        boolean light = Ui.lightOn(), wasLight = Ui.light;
        Ui.light = light;
        int base = light ? 0xFDF3F7 : DARK, rim = light ? 0xF8E6ED : 0x1B1C22, chosen = light ? 0xF6C3D3 : MILK, chosenRim = light ? 0xFAD6E1 : 0xFFFFFF;
        if (hovered >= 0 && hovered != before) Sounds.ui("step", client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
        // Rauchglas-Felder (heller Modus: Papier, gewählt rosa), außen je ein Streifen in der Farbe des Tranks; das gewählte Feld wird milchig weiß und rückt heraus
        sector(context, cx, cy, OUTER * size, (OUTER + 16) * size, 0, Math.PI * 2, light ? 0xF8CCDE : 0, 0.32f * k, light ? 0xF8CCDE : 0, 0);
        if (n == 0) sector(context, cx, cy, INNER * size, OUTER * size, 0, Math.PI * 2, base, 0.6f * k, rim, 0.6f * k); // leeres Rad
        boolean over = overPlus(mouseX, mouseY);
        plus(context, cx, over, light, follow, k);
        for (int i = 0; i < sorts.size(); i++) {
            Sort sort = sorts.get(i);
            sort.glow += ((i == hovered ? 1 : 0) - sort.glow) * follow;
            double a = -Math.PI / 2 + i * part;
            float push = 5 * sort.glow, inner = INNER * size + push, outer = OUTER * size + push;
            sector(context, cx, cy, inner, outer - 3.5f, a - part / 2, a + part / 2, Ui.mix(base, chosen, sort.glow), (light ? 0.92f : 0.86f - 0.06f * sort.glow) * k, Ui.mix(rim, chosenRim, sort.glow), (light ? 0.92f : 0.8f + 0.1f * sort.glow) * k);
            sector(context, cx, cy, outer - 2, outer, a - part / 2, a + part / 2, sort.color, (0.6f + 0.4f * sort.glow) * k, sort.color, (0.6f + 0.4f * sort.glow) * k);
            float middle = (inner + outer - 3.5f) / 2 + (sort.count > 1 ? 4 : 0), x = cx + (float) Math.cos(a) * middle, y = cy + (float) Math.sin(a) * middle;
            item(context, sort.stack, x, y, 1 + 0.15f * sort.glow);
            if (sort.count == 0) sector(context, cx, cy, inner, outer, a - part / 2, a + part / 2, base, 0.6f * k, base, 0.6f * k); // gerade keiner da
            if (sort.count < 2) continue;
            String count = String.valueOf(sort.count);
            // Anzahl zur Mitte hin: bleibt auch in schmalen Feldern im eigenen Feld
            Ui.bold(context, count, x - (float) Math.cos(a) * 16 - Ui.boldWidth(count) / 2f, y - (float) Math.sin(a) * 16 - 4, Ui.alpha(!light && sort.glow > 0.5f ? DARK : 0xFFFFFF, k));
        }
        // Mitte: gewählter Trank groß, Name, Wirkung; am Rand läuft ein kurzer Bogen in seiner Farbe zur Auswahl mit
        float disc = (INNER - 5) * size;
        sector(context, cx, cy, 0, disc, 0, Math.PI * 2, base, 0.94f * k, base, 0.9f * k);
        sector(context, cx, cy, disc - 1, disc, 0, Math.PI * 2, light ? 0xC56A88 : 0xFFFFFF, (light ? 0.35f : 0.14f) * k, light ? 0xC56A88 : 0xFFFFFF, (light ? 0.35f : 0.14f) * k);
        if (edit) panel(context, mouseX, mouseY);
        else if (hovered >= 0 && hovered < sorts.size()) {
            String hint = Text.translatable("whitevisuals.swapwheel.remove").getString();
            float w = Ui.width(hint), y = cy + OUTER + 24;
            Ui.round(context, cx - w / 2 - 8, y, w + 16, 17, 8, Ui.alpha(Ui.matte(), 0.85f * k));
            Ui.text(context, hint, cx - w / 2, y + 5, Ui.alpha(0xFFFFFF, 0.8f * k));
        }
        if (hovered < 0) {
            needle = Double.NaN;
            String title = Ui.fit(Text.translatable("whitevisuals.swapwheel." + (over || edit || n == 0 ? "add" : "pick")).getString(), 86);
            Ui.bold(context, title, cx - Ui.boldWidth(title) / 2f, cy - 4, Ui.alpha(0xFFFFFF, 0.8f * k));
            Ui.light = wasLight;
            return;
        }
        Sort sort = sorts.get(hovered);
        double aim = -Math.PI / 2 + hovered * part;
        needle = Double.isNaN(needle) ? aim : needle + Math.IEEEremainder(aim - needle, Math.PI * 2) * follow;
        double half = Math.min(part / 2, 0.42);
        sector(context, cx, cy, disc - 2, disc, needle - half, needle + half, sort.color, k, sort.color, k);
        List<String> lines = sort.buffs;
        if (edit) lines = List.of(Text.translatable("whitevisuals.swapwheel.remove").getString());
        String title = sort.stack.getName().getString();
        // „Wurftrank der …“ passt nicht in den Kreis: dann steht die Wirkung selbst oben
        if (Ui.boldWidth(title) > 84 && !lines.isEmpty() && sort.stack.contains(DataComponentTypes.POTION_CONTENTS)) {
            title = lines.get(0);
            lines = lines.subList(1, lines.size());
        }
        int shown = Math.min(3, lines.size());
        float top = cy - 17 - shown * 5;
        item(context, sort.stack, cx, top + 4, 1.5f);
        title = Ui.fit(title, 84);
        Ui.bold(context, title, cx - Ui.boldWidth(title) / 2f, top + 20, Ui.alpha(0xFFFFFF, k));
        for (int i = 0; i < shown; i++) {
            String line = Ui.fit(lines.get(i), 88 - i * 9); // unten wird der Kreis schmaler
            MenuScreen.sized(context, line, cx - Ui.width(line) * 0.4f, top + 36 + i * 10, 0.8f, Ui.alpha(0xFFFFFF, 0.62f * k));
        }
        Ui.light = wasLight;
    }

    /** Rauchglas-Knopf wie die Felder: unter dem Zeiger hell; beim Belegen wird das Plus zum Kreuz und schließt */
    private void plus(DrawContext context, float cx, boolean over, boolean light, float follow, float k) {
        plus += ((over ? 1 : 0) - plus) * follow;
        Ui.light = false; // eigene Töne für hell, nicht noch einmal umfärben
        float w = PLUS_W + 2 * plus, h = PLUS_H + plus, x = cx - w / 2, y = plusY() - plus / 2;
        Ui.round(context, x - 1, y + 1, w + 2, h + 1, 7, Ui.alpha(light ? 0xF8CCDE : 0, 0.3f * k));
        Ui.round(context, x, y, w, h, 6, Ui.alpha(Ui.mix(light ? 0xFDF3F7 : DARK, light ? 0xF6C3D3 : MILK, plus), 0.9f * k));
        Ui.outline(context, x, y, w, h, 6, Ui.alpha(light ? 0xC56A88 : 0xFFFFFF, (0.2f + 0.3f * plus) * k));
        int ink = Ui.alpha(light ? 0xB0486C : plus > 0.5f ? DARK : 0xFFFFFF, (0.8f + 0.2f * plus) * k);
        if (edit) Ui.icon(context, Ui.Icon.CLOSE, cx - 4, y + h / 2 - 4, 8, ink);
        else {
            Ui.round(context, cx - 4.5f, y + h / 2 - 0.75f, 9, 1.5f, 0.75f, ink);
            Ui.round(context, cx - 0.75f, y + h / 2 - 4.5f, 1.5f, 9, 0.75f, ink);
        }
        Ui.light = light;
    }

    /** Feld unter dem Zeiger, in der Mitte und auf dem Knopf „+“ keins (-1) */
    private int aimed(double mouseX, double mouseY) {
        int n = sorts.size();
        if (n == 0 || overPlus(mouseX, mouseY)) return -1;
        double dx = mouseX - centerX(), dy = mouseY - height / 2f, part = Math.PI * 2 / n, far = Math.hypot(dx, dy);
        return far < 18 || edit && far > OUTER + 8 ? -1 : (int) Math.floor((Math.atan2(dy, dx) + Math.PI / 2 + Math.PI * 2 + part / 2) % (Math.PI * 2) / part) % n;
    }

    /** Gegenstand mittig um (x, y) */
    private static void item(DrawContext context, ItemStack stack, float x, float y, float size) {
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(size, size);
        context.drawItem(stack, -8, -8);
        m.popMatrix();
    }

    /** Ringstück mit weichen Kanten (r0 = 0: Kreis), zwischen Nachbarn bleibt ein schmaler Spalt gleicher Breite; Farbe und Deckkraft laufen von innen (0) nach außen (1) */
    private void sector(DrawContext context, float cx, float cy, float r0, float r1, double from, double to, int rgb0, float alpha0, int rgb1, float alpha1) {
        float soft = 1f / client.getWindow().getScaleFactor(); // eine Bildschirm-Pixelbreite
        boolean whole = to - from > Math.PI * 2 - 0.01;
        float[] radii = {Math.max(0, r0 - soft), r0, r1, r1 + soft}, cover = {r0 == 0 ? alpha0 : 0, alpha0, alpha1, 0};
        int steps = Math.max(6, (int) Math.ceil((to - from) * 16)), cols = whole ? steps : steps + 2, at = 0;
        float[] quads = new float[cols * 3 * 28];
        for (int s = 0; s < cols; s++) for (int r = 0; r < 3; r++) for (int c = 0; c < 4; c++) {
            int col = s + (c == 1 || c == 2 ? 1 : 0), row = r + (c > 1 ? 1 : 0);
            float radius = radii[row], fade = cover[row];
            double angle;
            if (whole) angle = from + (to - from) * col / steps;
            else {
                boolean edge = col == 0 || col == cols; // äußerste Spalte läuft auf null aus
                double inset = (edge ? 0.75 : 0.75 + soft) / Math.max(1, radius), a = from + inset, b = to - inset;
                angle = a + (b - a) * Math.max(0, Math.min(steps, col - 1)) / steps;
                if (edge) fade = 0;
            }
            quads[at] = cx + (float) Math.cos(angle) * radius;
            quads[at + 1] = cy + (float) Math.sin(angle) * radius;
            quads[at + 3] = Float.intBitsToFloat(row < 2 ? rgb0 : rgb1);
            quads[at + 4] = fade;
            quads[at + 5] = quads[at + 6] = 0.9375f; // Mitte der größten Scheibe: deckend weiß
            at += 7;
        }
        FlatQuads.add(context, quads, 0, quads.length, 1, new ScreenRect(0, 0, width, height), Ui.DISC);
    }

    /** Taste losgelassen: gewählte Sorte nehmen */
    @Override
    public boolean keyReleased(KeyInput input) {
        if (input.key() != key || edit) return super.keyReleased(input);
        choose();
        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        if (!edit && Keys.mouse(click.button()) == key) choose();
        return true;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        if (click.button() == 0 && overPlus(click.x(), click.y())) {
            Sounds.ui(edit ? "close" : "open", client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
            if (edit) close();
            else edit = true; // Rad bleibt offen, rechts kommt das Inventar dazu
            return true;
        }
        int at = click.button() == 1 && key != Keys.mouse(1) ? aimed(click.x(), click.y()) : -1;
        if (at >= 0 && at < sorts.size()) {
            edit = true; // Rad bleibt offen: sonst träfe das Loslassen die nachgerückte Sorte, und im Inventar lässt es sich zurückholen
            toggle(sorts.get(at).stack);
        } else if (edit) bind(click.x(), click.y());
        else choose();
        return true;
    }

    /** Belegen: Gegenstand im Inventar hinein oder wieder heraus, belegtes Feld im Rad heraus, daneben schließt */
    private void bind(double x, double y) {
        int slot = slotAt(x, y), at = aimed(x, y);
        ItemStack stack = slot < 0 ? ItemStack.EMPTY : client.player.getInventory().getStack(slot);
        if (stack.isEmpty() && at >= 0 && at < sorts.size()) stack = sorts.get(at).stack;
        if (!stack.isEmpty()) toggle(stack);
        else if (at < 0 && !(x >= panelX() && x < panelX() + PANEL_W && y >= panelY() && y < panelY() + PANEL_H)
            && Math.hypot(x - centerX(), y - height / 2f) > OUTER + 8) close();
    }

    private void toggle(ItemStack stack) {
        if (fits(stack)) WheelItems.toggleHidden(sortKey(stack));
        else if (!own() || !WheelItems.toggle(WheelItems.line(stack))) return;
        Sounds.ui("select", client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
        fill();
    }

    private void choose() {
        MinecraftClient client = MinecraftClient.getInstance();
        // Zeiger von jetzt, nicht vom letzten Bild: schnelle Bewegung und sofort loslassen trifft trotzdem
        int at = aimed(client.mouse.getScaledX(client.getWindow()), client.mouse.getScaledY(client.getWindow()));
        Sort sort = at < 0 ? null : sorts.get(at);
        close();
        if (sort != null && sort.count > 0) pick(client, sort.stack);
    }

    /** Gewählte Sorte werfen oder benutzen; was sich nicht werfen lässt, kommt in die Hand (Totem und Schild in die Zweithand) */
    static void pick(MinecraftClient client, ItemStack stack) {
        if (fits(stack)) {
            String wanted = sortKey(stack);
            Swaps.toss(client, s -> fits(s) && sortKey(s).equals(wanted));
            return;
        }
        String wanted = WheelItems.line(stack);
        java.util.function.Predicate<ItemStack> same = s -> !s.isEmpty() && WheelItems.line(s).equals(wanted);
        if (FtItems.used(stack) || stack.isOf(Items.EGG)) Swaps.toss(client, same);
        else Swaps.bring(client, same, stack.isOf(Items.TOTEM_OF_UNDYING) || stack.isOf(Items.SHIELD));
    }

    /** Hält der Spieler die Taste nicht mehr (z. B. losgelassen, bevor das Menü offen war): wählen und schließen */
    @Override
    public void tick() {
        if (!edit && key > 0 && !Keys.down(key)) choose();
    }
}
