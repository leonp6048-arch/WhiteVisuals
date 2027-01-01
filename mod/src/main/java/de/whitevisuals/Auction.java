package de.whitevisuals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

/**
 * Auction Helper: liest die Preise aus der Beschreibung der Angebote auf der offenen Seite, markiert das billigste und das günstigste je
 * Stück und listet sie neben dem Fenster auf, dazu die der Seiten, die du in dieser Suche schon aufgeblättert hast. Blättert und kauft nie
 * von selbst: Ein Klick auf eine Karte ist genau ein Klick auf dieses Angebot.
 */
final class Auction {
    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:[ ',.]\\d{3}(?!\\d))*(?:[.,]\\d+)?)\\s*(кк|kk|млн|млрд|тыс|к|k|м|m)?(?![a-zа-я0-9])");
    private static final Pattern TITLE = Pattern.compile("аукцион|auction|поиск|рынок|market|\\bah\\b"), PAGE = Pattern.compile("(\\d+)\\s*(?:/|из|of)\\s*\\d+|(?:стр|page)\\D{0,10}(\\d+)");
    // Server mischen gern lateinische Buchstaben in kyrillische Wörter
    private static final Pattern NAMED = Pattern.compile("ц[еe]н[аa]|[сc]т[оo]им[оo][сc]ть|price|cost"), SELLER = Pattern.compile("[пp]р[оo]д[аa]в[еe]ц|seller");
    private static final Pattern EACH = Pattern.compile("за 1(?![\\d.,]| \\d{3})|за шт|за единиц|за один|per item|each"), BALANCE = Pattern.compile("баланс|balance");
    private static final long KEEP = 180_000; // so lange gelten Angebote anderer Seiten, danach sind sie wohl weg
    private static final int W = 132, ROW = 24, HEAD = 17, MOST = 8; // höchstens 8 Karten, der Rest per Mausrad

    /** slot = null: liegt auf einer anderen, schon gesehenen Seite */
    private record Lot(Slot slot, ItemStack stack, long price, int page, long seen) {
        double unit() {
            return (double) price / stack.getCount();
        }
    }

    private static Screen screen, tried; // tried = zuletzt gelesen, auch wenn es keine Auktion war
    private static long read, triedAt;
    private static List<Lot> lots = List.of();
    private static Lot cheap, best; // auf dieser Seite, für die Fächer
    private static Lot lowest, lowestUnit; // in der ganzen Liste
    private static final Map<String, Lot> known = new HashMap<>();
    private static String search = "";
    private static boolean byTotal;
    private static int scroll;

    private Auction() {}

    static void register() {
        ScreenEvents.AFTER_INIT.register((client, opened, width, height) -> {
            if (!(opened instanceof HandledScreen<?> handled)) return;
            ScreenEvents.afterRender(opened).register((shown, context, mouseX, mouseY, delta) -> panel(context, handled, mouseX, mouseY));
            ScreenMouseEvents.allowMouseClick(opened).register((shown, click) -> !click(handled, click.x(), click.y(), click.button()));
            ScreenMouseEvents.allowMouseScroll(opened).register((shown, x, y, dx, dy) -> !scroll(handled, x, y, dy));
        });
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!Visuals.on("auctionhelper") || !Visuals.settings.on("auctionhelper.ahunit") || stack.getCount() < 2 || !(MinecraftClient.getInstance().currentScreen instanceof HandledScreen<?> handled)) return;
            scan(handled);
            if (screen != handled) return;
            long price = price(stack);
            if (price > 0) lines.add(Text.translatable("whitevisuals.auction.unit", money(Math.round((double) price / stack.getCount()))).withColor(Visuals.settings.color("auctionhelper.ahbest")));
        });
    }

    /* ---------- Preise ---------- */

    /**
     * Preis aus der Beschreibung eines Angebots, 0 = keiner. Zeilen mit „Цена“ gehen vor; der Preis je Stück zählt nicht.
     * Die letzte passende Zeile gilt: der Server hängt seine an die eigene Beschreibung des Gegenstands an.
     */
    static long price(List<String> lore) {
        long named = 0, money = 0;
        for (String raw : lore) {
            String line = FtHelper.plain(raw, true);
            if (EACH.matcher(line).find() || BALANCE.matcher(line).find()) continue;
            Matcher word = NAMED.matcher(line);
            long value = word.find() ? number(line.substring(word.end())) : 0;
            if (value > 0) named = value;
            else if (line.contains("$") && (value = number(line)) > 0) money = value;
        }
        return named > 0 ? named : money;
    }

    /** Erste Zahl: „1 250 000“, „1,250,000“, „1.5кк“, „12.500“, „99,90“ */
    static long number(String text) {
        Matcher found = NUMBER.matcher(text);
        if (!found.find()) return 0;
        String digits = found.group(1).replaceAll("[ ']", ""), unit = found.group(2) == null ? "" : found.group(2);
        int last = Math.max(digits.lastIndexOf('.'), digits.lastIndexOf(','));
        // Trennzeichen vor genau drei Ziffern trennt Tausender, außer bei „1.234кк“
        boolean decimal = last >= 0 && (digits.length() - last - 1 != 3 || !unit.isEmpty());
        String whole = (decimal ? digits.substring(0, last) : digits).replaceAll("[.,]", "");
        double value;
        try {
            value = Double.parseDouble(decimal ? whole + "." + digits.substring(last + 1) : whole);
        } catch (NumberFormatException error) {
            return 0;
        }
        value *= switch (unit) {
            case "к", "k", "тыс" -> 1e3;
            case "кк", "kk", "м", "m", "млн" -> 1e6;
            case "млрд" -> 1e9;
            default -> 1;
        };
        return value > 1e15 ? 0 : Math.round(value);
    }

    private static long price(ItemStack stack) {
        return price(lore(stack));
    }

    static String money(long value) {
        return "$" + String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    /* ---------- Angebote der Seite ---------- */

    static int level(ItemStack stack, RegistryKey<Enchantment> wanted) {
        for (var entry : stack.getEnchantments().getEnchantmentEntries()) if (entry.getKey().matchesKey(wanted)) return entry.getIntValue();
        return 0;
    }

    /** Einige Male je Sekunde lesen: der Server füllt die Seite nach und nach */
    private static void scan(HandledScreen<?> handled) {
        long now = System.currentTimeMillis();
        if (handled == tried && now - triedAt < 150) return;
        boolean opened = handled != tried;
        tried = handled;
        triedAt = now;
        screen = null;
        cheap = best = lowest = lowestUnit = null;
        lots = new ArrayList<>();
        String title = FtHelper.plain(handled.getTitle().getString(), true), base = title.replaceAll("\\d+", "");
        List<Slot> offers = handled.getScreenHandler().slots.stream().filter(slot -> !(slot.inventory instanceof PlayerInventory) && !slot.getStack().isEmpty()).toList();
        // Titel aus Bildzeichen des Server-Pakets: dann verrät der Verkäufer in der Beschreibung die Auktion
        if (!TITLE.matcher(title).find() && offers.stream().noneMatch(slot -> sold(slot.getStack()))) return;
        // andere Suche oder zwischendurch geschlossen: die gemerkten Seiten gehören nicht mehr dazu
        if (!base.equals(search) || opened && now - read > 1500) known.clear();
        search = base;
        if (opened) scroll = 0;
        int page = page(title);
        known.values().removeIf(lot -> now - lot.seen > KEEP || page > 0 && lot.page == page);
        Set<String> here = new HashSet<>();
        Set<Item> kinds = new HashSet<>();
        for (Slot slot : offers) {
            ItemStack stack = slot.getStack();
            long price = price(stack);
            if (price <= 0 || !wanted(stack, price)) continue;
            lots.add(new Lot(slot, stack, price, page, now));
            kinds.add(stack.getItem());
            String key = key(stack, price);
            while (!here.add(key)) key += "+"; // zwei gleiche Angebote desselben Verkäufers
            known.put(key, new Lot(null, stack.copy(), price, page, now));
        }
        screen = handled;
        read = now;
        cheap = lots.stream().min(Comparator.comparingLong(Lot::price)).orElse(null);
        best = lots.stream().min(Comparator.comparingDouble(Lot::unit)).orElse(null);
        known.forEach((key, lot) -> {
            if (!here.contains(key) && kinds.contains(lot.stack.getItem()) && wanted(lot.stack, lot.price)) lots.add(lot);
        });
        sort();
        lowest = lots.stream().min(Comparator.comparingLong(Lot::price)).orElse(null);
        lowestUnit = lots.stream().min(Comparator.comparingDouble(Lot::unit)).orElse(null);
    }

    private static void sort() {
        lots.sort(byTotal ? Comparator.comparingLong(Lot::price).thenComparingDouble(Lot::unit) : Comparator.comparingDouble(Lot::unit).thenComparingLong(Lot::price));
    }

    /** Seitennummer aus dem Titel, 0 = steht dort nicht */
    static int page(String title) {
        Matcher found = PAGE.matcher(title);
        if (!found.find()) return 0;
        String number = found.group(1) != null ? found.group(1) : found.group(2);
        return number.length() > 5 ? 0 : Integer.parseInt(number);
    }

    private static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponentTypes.LORE);
        return lore == null ? List.of() : lore.lines().stream().map(Text::getString).toList();
    }

    private static boolean sold(ItemStack stack) {
        return lore(stack).stream().anyMatch(line -> SELLER.matcher(FtHelper.plain(line, true)).find()) && price(stack) > 0;
    }

    /** Erkennt ein Angebot wieder; Ziffern der Beschreibung zählen nicht, weil dort die Restzeit läuft */
    private static String key(ItemStack stack, long price) {
        return price + "|" + stack.getCount() + "|" + stack.getItem() + "|" + stack.getName().getString() + "|" + String.join("|", lore(stack)).replaceAll("\\d+", "");
    }

    /** Eigene Filter: was durchfällt, wird weder markiert noch aufgelistet */
    private static boolean wanted(ItemStack stack, long price) {
        Settings settings = Visuals.settings;
        if (settings.on("auctionhelper.ahnoshulker") && stack.isIn(ItemTags.SHULKER_BOXES)) return false;
        if (stack.isDamageable() && 100f * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage() < settings.number("auctionhelper.ahdurability")) return false;
        if (settings.on("auctionhelper.aharmor") && stack.isIn(ItemTags.ARMOR_ENCHANTABLE))
            return level(stack, Enchantments.PROTECTION) >= settings.number("auctionhelper.aharmorprot") && price <= settings.number("auctionhelper.aharmormax") * 1e6
                && !(settings.on("auctionhelper.aharmorthorns") && level(stack, Enchantments.THORNS) > 0);
        if (settings.on("auctionhelper.ahsword") && stack.isIn(ItemTags.SWORDS))
            return level(stack, Enchantments.SHARPNESS) >= settings.number("auctionhelper.ahswordsharp") && price <= settings.number("auctionhelper.ahswordmax") * 1e6
                && !(settings.on("auctionhelper.ahswordknock") && level(stack, Enchantments.KNOCKBACK) > 0);
        return !settings.on("auctionhelper.ahmace") || !stack.isOf(Items.MACE) || price <= settings.number("auctionhelper.ahmacemax") * 1e6;
    }

    /** Farbe für ein Fach oder 0 */
    static int color(Slot slot) {
        if (!Visuals.on("auctionhelper") || !(MinecraftClient.getInstance().currentScreen instanceof HandledScreen<?> handled)) return 0;
        scan(handled);
        return cheap != null && cheap.slot == slot ? color("ahcheap") : best != null && best.slot == slot ? color("ahbest") : 0;
    }

    /** Fach mit Angeboten der offenen Auktion (nach color(slot) aufrufen) */
    static boolean lots(Slot slot) {
        return screen != null && screen == MinecraftClient.getInstance().currentScreen && !lots.isEmpty() && !(slot.inventory instanceof PlayerInventory);
    }

    private static int color(String option) {
        return 0xFF000000 | Visuals.settings.color("auctionhelper." + option);
    }

    /* ---------- Liste neben dem Fenster ---------- */

    private static boolean shown(HandledScreen<?> handled) {
        return Visuals.on("auctionhelper") && Visuals.settings.on("auctionhelper.ahpanel") && screen == handled && !lots.isEmpty();
    }

    private static float scale() {
        return Visuals.settings.number("auctionhelper.ahsize") / 125f;
    }

    /** x, y und Zahl der Karten: rechts vom Fenster, ohne Platz dort links */
    private static float[] place(HandledScreen<?> handled) {
        var at = (de.whitevisuals.mixin.HandledScreenAccessor) handled;
        float k = scale(), w = W * k, right = at.whitevisuals$x() + at.whitevisuals$width() + 6;
        float x = right + w <= handled.width - 2 ? right : Math.max(2, at.whitevisuals$x() - 6 - w);
        int rows = Math.max(1, Math.min(Math.min(MOST, lots.size()), (int) ((handled.height - 8 - (HEAD + 4) * k) / (ROW * k))));
        scroll = Math.max(0, Math.min(scroll, lots.size() - rows));
        float h = (HEAD + 4 + rows * ROW) * k;
        return new float[] {x, Math.max(4, Math.min(at.whitevisuals$y(), handled.height - 4 - h)), rows};
    }

    private static int row(HandledScreen<?> handled, double mouseX, double mouseY) {
        float[] at = place(handled);
        double x = (mouseX - at[0]) / scale(), y = (mouseY - at[1]) / scale() - HEAD;
        return x < 4 || x > W - 4 || y < 0 || y >= at[2] * ROW ? -1 : (int) (y / ROW);
    }

    private static boolean over(HandledScreen<?> handled, double mouseX, double mouseY) {
        float[] at = place(handled);
        double x = (mouseX - at[0]) / scale(), y = (mouseY - at[1]) / scale();
        return x >= 0 && x <= W && y >= 0 && y <= HEAD + 4 + at[2] * ROW;
    }

    private static boolean scroll(HandledScreen<?> handled, double x, double y, double amount) {
        if (!shown(handled) || !over(handled, x, y)) return false;
        scroll -= (int) Math.signum(amount);
        return true;
    }

    private static void panel(DrawContext context, HandledScreen<?> handled, int mouseX, int mouseY) {
        if (!shown(handled)) return;
        float[] at = place(handled);
        int over = row(handled, mouseX, mouseY), rows = (int) at[2];
        boolean light = Ui.light;
        Ui.light = Ui.lightOn();
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(at[0], at[1]);
        m.scale(scale(), scale());
        Ui.round(context, 0, 0, W, HEAD + 4 + rows * ROW, 8, Ui.alpha(Ui.matte(), 0.95f));
        Ui.bold(context, Text.translatable("whitevisuals.auction.title").getString(), 8, 5, 0xFFFFFFFF);
        String order = lots.size() + "  " + Text.translatable(byTotal ? "whitevisuals.auction.total" : "whitevisuals.auction.perunit").getString();
        boolean head = over < 0 && over(handled, mouseX, mouseY);
        Ui.text(context, order, W - 8 - Ui.width(order), 5, head ? 0xFFFFFFFF : 0xFF8E93A2);
        for (int i = 0; i < rows; i++) {
            Lot lot = lots.get(i + scroll);
            float y = HEAD + i * ROW;
            int mark = lot == lowest ? color("ahcheap") : lot == lowestUnit ? color("ahbest") : 0;
            Ui.round(context, 4, y, W - 8, ROW - 2, 5, mark != 0 ? Ui.alpha(mark, i == over ? 0.34f : 0.2f) : i == over ? 0x24FFFFFF : 0x0EFFFFFF);
            context.drawItem(lot.stack, 7, Math.round(y + 3));
            context.drawStackOverlay(MinecraftClient.getInstance().textRenderer, lot.stack, 7, Math.round(y + 3));
            String page = lot.slot != null ? "" : lot.page > 0 ? Text.translatable("whitevisuals.auction.page", lot.page).getString() : "…"; // liegt auf einer anderen Seite
            Ui.text(context, page, W - 9 - Ui.width(page), y + 2.5f, 0xFF8E93A2);
            Ui.text(context, Ui.fit(lot.stack.getName().getString(), W - 40 - (page.isEmpty() ? 0 : Ui.width(page) + 4)), 28, y + 2.5f, 0xFFFFFFFF);
            String total = money(lot.price), each = Text.translatable("whitevisuals.auction.each", money(Math.round(lot.unit()))).getString();
            boolean stacked = lot.stack.getCount() > 1;
            String first = stacked && !byTotal ? each : total, second = !stacked ? "" : byTotal ? each : total;
            Ui.bold(context, first, 28, y + 12, 0xFFFFFFFF);
            if (Ui.width(second) <= W - 40 - Ui.boldWidth(first)) Ui.text(context, second, W - 9 - Ui.width(second), y + 12, 0xFF8E93A2);
        }
        if (lots.size() > rows) { // Leiste: es geht noch weiter
            float track = rows * ROW - 2, bar = Math.max(10, track * rows / lots.size());
            Ui.round(context, W - 3, HEAD + (track - bar) * scroll / (lots.size() - rows), 1.5f, bar, 0.75f, 0x66FFFFFF);
        }
        m.popMatrix();
        Ui.light = light;
    }

    /** true = der Klick galt der Liste */
    private static boolean click(HandledScreen<?> handled, double x, double y, int button) {
        if (!shown(handled)) return false;
        int row = row(handled, x, y);
        if (row < 0) {
            if (!over(handled, x, y)) return false;
            if ((y - place(handled)[1]) / scale() < HEAD) { // Kopfzeile: Reihenfolge wechseln
                byTotal = !byTotal;
                scroll = 0;
                sort();
            }
            return true;
        }
        Lot lot = lots.get(row + scroll);
        MinecraftClient client = MinecraftClient.getInstance();
        // Nur, wenn dort noch genau dieses Angebot liegt: rückt die Seite nach, darf der Klick kein anderes treffen
        if (button == 0 && Visuals.settings.on("auctionhelper.ahbuy") && lot.slot != null && ItemStack.areEqual(lot.slot.getStack(), lot.stack) && client.interactionManager != null)
            client.interactionManager.clickSlot(handled.getScreenHandler().syncId, lot.slot.id, 0, SlotActionType.PICKUP, client.player);
        return true;
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        Object[][] cases = {{"Цена: $1 250 000", 1_250_000L}, {" $ Цена: 1,250,000$", 1_250_000L}, {"Цена 1.5кк", 1_500_000L}, {"Price: 12.500", 12_500L}, {"Цена: 99,90", 100L}, {"Цена: 1.234kk", 1_234_000L},
            {"Цена: 750k", 750_000L}, {"▍ Стоимость: ¤300", 300L}, {"Продавец: Player123", 0L}, {"$5000", 5000L}, {"Цена: 1,234.50", 1235L}, {"$ Ценa: 1,664 C", 1664L}, {"Купить за 12,000 $", 12_000L}, {"Купить за 1 250 000$", 1_250_000L}};
        for (Object[] c : cases) if (price(List.of((String) c[0])) != (Long) c[1]) throw new IllegalStateException("Auction " + c[0] + " = " + price(List.of((String) c[0])));
        if (price(List.of("Цена: $5 у торговца", "", "Цена: $900")) != 900 || page("поиск: бур [3/12]") != 3 || page("аукцион (стр. 2)") != 2 || page("аукцион") != 0) throw new IllegalStateException("Auction Seite");
        if (price(List.of("Цена за 1 шт: $10", "Баланс $7", "Цена: $640")) != 640 || !money(1250000).equals("$1 250 000")) throw new IllegalStateException("Auction");
    }
}
