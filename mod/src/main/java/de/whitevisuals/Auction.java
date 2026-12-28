package de.whitevisuals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

/**
 * Auction Helper: liest die Preise aus der Beschreibung der Angebote auf der offenen Seite, markiert das billigste und das günstigste je
 * Stück und listet sie neben dem Fenster auf. Kauft nie von selbst: Ein Klick auf eine Karte ist genau ein Klick auf dieses Angebot.
 */
final class Auction {
    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:[ ',.]\\d{3}(?!\\d))*(?:[.,]\\d+)?)\\s*(кк|kk|млн|млрд|тыс|к|k|м|m)?(?![a-zа-я0-9])");
    private static final Pattern TITLE = Pattern.compile("аукцион|auction|поиск|рынок|market|\\bah\\b");
    private static final int W = 132, ROW = 24, HEAD = 17;

    private record Lot(Slot slot, ItemStack stack, long price) {
        double unit() {
            return (double) price / stack.getCount();
        }
    }

    private static Screen screen;
    private static long read;
    private static List<Lot> lots = List.of();
    private static Lot cheap, best;

    private Auction() {}

    static void register() {
        ScreenEvents.AFTER_INIT.register((client, opened, width, height) -> {
            if (!(opened instanceof HandledScreen<?> handled)) return;
            ScreenEvents.afterRender(opened).register((shown, context, mouseX, mouseY, delta) -> panel(context, handled, mouseX, mouseY));
            ScreenMouseEvents.allowMouseClick(opened).register((shown, click) -> !click(handled, click.x(), click.y(), click.button()));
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

    /** Preis aus der Beschreibung eines Angebots, 0 = keiner. Zeilen mit „Цена“ gehen vor; der Preis je Stück zählt nicht */
    static long price(List<String> lore) {
        long money = 0;
        for (String raw : lore) {
            String line = FtHelper.plain(raw, true);
            if (line.matches(".*(за 1|за шт|за единиц|за один|per item|each).*")) continue;
            Matcher named = Pattern.compile("цена|стоимость|price|cost").matcher(line);
            if (named.find()) {
                long value = number(line.substring(named.end()));
                if (value > 0) return value;
            }
            if (money == 0 && line.contains("$")) money = number(line);
        }
        return money;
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
        var lore = stack.get(DataComponentTypes.LORE);
        return lore == null ? 0 : price(lore.lines().stream().map(Text::getString).toList());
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
        if (handled == screen && now - read < 150) return;
        screen = null;
        cheap = best = null;
        lots = new ArrayList<>();
        if (!TITLE.matcher(FtHelper.plain(handled.getTitle().getString(), true)).find()) return;
        for (Slot slot : handled.getScreenHandler().slots) {
            ItemStack stack = slot.getStack();
            if (slot.inventory instanceof PlayerInventory || stack.isEmpty()) continue;
            long price = price(stack);
            if (price > 0 && wanted(stack, price)) lots.add(new Lot(slot, stack, price));
        }
        screen = handled;
        read = now;
        lots.sort(Comparator.comparingDouble(Lot::unit));
        cheap = lots.stream().min(Comparator.comparingLong(Lot::price)).orElse(null);
        best = lots.isEmpty() ? null : lots.get(0);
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
        return Visuals.settings.number("auctionhelper.ahsize") / 100f;
    }

    /** x, y und Zahl der Karten: rechts vom Fenster, ohne Platz dort links */
    private static float[] place(HandledScreen<?> handled) {
        var at = (de.whitevisuals.mixin.HandledScreenAccessor) handled;
        float k = scale(), w = W * k, right = at.whitevisuals$x() + at.whitevisuals$width() + 6;
        float x = right + w <= handled.width - 2 ? right : Math.max(2, at.whitevisuals$x() - 6 - w);
        int rows = Math.max(1, Math.min(lots.size(), (int) ((handled.height - 8 - (HEAD + 4) * k) / (ROW * k))));
        float h = (HEAD + 4 + rows * ROW) * k;
        return new float[] {x, Math.max(4, Math.min(at.whitevisuals$y(), handled.height - 4 - h)), rows};
    }

    private static int row(HandledScreen<?> handled, double mouseX, double mouseY) {
        float[] at = place(handled);
        double x = (mouseX - at[0]) / scale(), y = (mouseY - at[1]) / scale() - HEAD;
        return x < 4 || x > W - 4 || y < 0 || y >= at[2] * ROW ? -1 : (int) (y / ROW);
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
        String count = String.valueOf(lots.size());
        Ui.text(context, count, W - 8 - Ui.width(count), 5, 0xFF8E93A2);
        for (int i = 0; i < rows; i++) {
            Lot lot = lots.get(i);
            float y = HEAD + i * ROW;
            int mark = lot == cheap ? color("ahcheap") : lot == best ? color("ahbest") : 0;
            Ui.round(context, 4, y, W - 8, ROW - 2, 5, mark != 0 ? Ui.alpha(mark, i == over ? 0.34f : 0.2f) : i == over ? 0x24FFFFFF : 0x0EFFFFFF);
            context.drawItem(lot.stack, 7, Math.round(y + 3));
            context.drawStackOverlay(MinecraftClient.getInstance().textRenderer, lot.stack, 7, Math.round(y + 3));
            Ui.text(context, Ui.fit(lot.stack.getName().getString(), W - 40), 28, y + 2.5f, 0xFFFFFFFF);
            String price = money(lot.price);
            Ui.bold(context, price, 28, y + 12, 0xFFFFFFFF);
            if (lot.stack.getCount() > 1) {
                String unit = Text.translatable("whitevisuals.auction.each", money(Math.round(lot.unit()))).getString();
                float room = W - 40 - Ui.boldWidth(price);
                if (Ui.width(unit) <= room) Ui.text(context, unit, W - 9 - Ui.width(unit), y + 12, 0xFF8E93A2);
            }
        }
        m.popMatrix();
        Ui.light = light;
    }

    /** true = der Klick galt der Liste */
    private static boolean click(HandledScreen<?> handled, double x, double y, int button) {
        if (!shown(handled)) return false;
        int row = row(handled, x, y);
        if (row < 0) return false;
        Lot lot = lots.get(row);
        MinecraftClient client = MinecraftClient.getInstance();
        // Nur, wenn dort noch genau dieses Angebot liegt: rückt die Seite nach, darf der Klick kein anderes treffen
        if (button == 0 && Visuals.settings.on("auctionhelper.ahbuy") && ItemStack.areEqual(lot.slot.getStack(), lot.stack) && client.interactionManager != null)
            client.interactionManager.clickSlot(handled.getScreenHandler().syncId, lot.slot.id, 0, SlotActionType.PICKUP, client.player);
        return true;
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        Object[][] cases = {{"Цена: $1 250 000", 1_250_000L}, {" $ Цена: 1,250,000$", 1_250_000L}, {"Цена 1.5кк", 1_500_000L}, {"Price: 12.500", 12_500L}, {"Цена: 99,90", 100L}, {"Цена: 1.234kk", 1_234_000L},
            {"Цена: 750k", 750_000L}, {"▍ Стоимость: ¤300", 300L}, {"Продавец: Player123", 0L}, {"$5000", 5000L}, {"Цена: 1,234.50", 1235L}};
        for (Object[] c : cases) if (price(List.of((String) c[0])) != (Long) c[1]) throw new IllegalStateException("Auction " + c[0] + " = " + price(List.of((String) c[0])));
        if (price(List.of("Цена за 1 шт: $10", "Баланс $7", "Цена: $640")) != 640 || !money(1250000).equals("$1 250 000")) throw new IllegalStateException("Auction");
    }
}
