package de.whitevisuals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Selbst ins Auswahlrad gelegte Gegenstände, gespeichert in whitevisuals/wheel.txt: je Zeile Gegenstand, Tabulator, eigener Name (leer = gewöhnlicher Gegenstand); mit „-“ davor: ausgeblendete Tranksorte */
final class WheelItems {
    static final int LIMIT = 12;
    private static List<String> list, hidden;

    private WheelItems() {}

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals/wheel.txt");
    }

    static List<String> all() {
        if (list != null) return list;
        list = new ArrayList<>();
        hidden = new ArrayList<>();
        try {
            if (Files.isRegularFile(file())) {
                List<String> lines = Files.readAllLines(file());
                list = read(lines);
                hidden = readHidden(lines);
            }
        } catch (IOException error) {
            Visuals.error("wheel", error);
        }
        return list;
    }

    static List<String> read(List<String> lines) {
        return new ArrayList<>(lines.stream().filter(line -> line.matches("[a-z0-9_.-]+:[a-z0-9_./-]+\t[^\t]*")).distinct().limit(LIMIT).toList());
    }

    static List<String> readHidden(List<String> lines) {
        return new ArrayList<>(lines.stream().filter(line -> line.startsWith("-") && line.length() > 1).map(line -> line.substring(1)).distinct().toList());
    }

    /** Tranksorten (SwapWheelScreen.sortKey), die nicht von selbst ins Rad sollen */
    static List<String> hidden() {
        all();
        return hidden;
    }

    /** Tranksorte ausblenden oder wieder zeigen */
    static void toggleHidden(String sort) {
        if (!hidden().remove(sort)) hidden.add(sort);
        save();
    }

    /** So heißt der Gegenstand in der Datei: Server unterscheiden ihre Spezialgegenstände am Namen */
    static String line(ItemStack stack) {
        Text name = stack.get(DataComponentTypes.CUSTOM_NAME);
        return Registries.ITEM.getId(stack.getItem()) + "\t" + (name == null ? "" : name.getString().replaceAll("\\p{Cntrl}", " ").strip());
    }

    /** Vorbild zum Zeichnen, wenn gerade keiner im Inventar liegt; leer = diesen Gegenstand gibt es nicht */
    static ItemStack stack(String line) {
        String[] parts = line.split("\t", 2);
        ItemStack stack = new ItemStack(Registries.ITEM.get(Identifier.of(parts[0])));
        if (!stack.isEmpty() && !parts[1].isEmpty()) stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(parts[1]));
        return stack;
    }

    /** Hinzufügen oder wieder entfernen; false = voll */
    static boolean toggle(String line) {
        if (!all().remove(line)) {
            if (list.size() >= LIMIT) return false;
            list.add(line);
        }
        save();
        return true;
    }

    private static void save() {
        List<String> lines = new ArrayList<>(list);
        for (String sort : hidden) lines.add("-" + sort);
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), lines);
        } catch (IOException error) {
            Visuals.error("wheel", error);
        }
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        List<String> read = read(List.of("minecraft:sugar\t[★] Явная пыль", "minecraft:sugar\t[★] Явная пыль", "kaputt", "-minecraft:splash_potion[x/0/1]", "minecraft:ender_pearl\t", "A:b\tx"));
        if (!read.equals(List.of("minecraft:sugar\t[★] Явная пыль", "minecraft:ender_pearl\t"))) throw new IllegalStateException("WheelItems " + read);
        if (!readHidden(List.of("minecraft:sugar\t", "-", "-minecraft:splash_potion[x/0/1]")).equals(List.of("minecraft:splash_potion[x/0/1]"))) throw new IllegalStateException("WheelItems hidden");
    }
}
