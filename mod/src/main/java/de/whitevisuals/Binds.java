package de.whitevisuals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;

/**
 * Command Binds: Taste → Text. Ein Druck öffnet den Chat mit dem fertigen Text („/ah sell 3“, „!spec“); abgeschickt wird er
 * nur vom Spieler selbst mit Enter. Gespeichert in whitevisuals/binds.txt, je Zeile Tasten-Code, Tabulator, Text.
 */
final class Binds {
    /** So viel nimmt das Chatfeld des Spiels an */
    static final int LENGTH = 256, LIMIT = 40;

    static final class Bind {
        String text;
        int key;

        Bind(String text, int key) {
            this.text = text;
            this.key = key;
        }
    }

    private static List<Bind> list;
    private static final java.util.Set<Integer> down = new java.util.HashSet<>();

    private Binds() {}

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals/binds.txt");
    }

    static List<Bind> all() {
        if (list != null) return list;
        list = new ArrayList<>();
        try {
            if (Files.isRegularFile(file())) list = read(Files.readAllLines(file()));
        } catch (IOException error) {
            Visuals.error("binds", error);
        }
        return list;
    }

    static List<Bind> read(List<String> lines) {
        List<Bind> binds = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.split("\t", 2);
            if (parts.length < 2 || !parts[0].matches("\\d{1,3}") || parts[1].isBlank() || binds.size() >= LIMIT) continue;
            binds.add(new Bind(clean(parts[1]), Integer.parseInt(parts[0])));
        }
        return binds;
    }

    static List<String> write(List<Bind> binds) {
        return binds.stream().filter(b -> !b.text.isBlank()).map(b -> b.key + "\t" + b.text).toList();
    }

    /** Ohne Steuer- und Farbzeichen (die nimmt der Chat nicht an) */
    static String clean(String text) {
        String plain = text.replaceAll("[\\p{Cntrl}§]", "");
        return plain.length() > LENGTH ? plain.substring(0, LENGTH) : plain;
    }

    static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), write(all()));
        } catch (IOException error) {
            Visuals.error("binds", error);
        }
    }

    /** Jede Taste gehört zu höchstens einer Zeile */
    static void bind(Bind target, int key) {
        for (Bind other : all()) if (key != 0 && other.key == key) other.key = 0;
        target.key = key;
        save();
    }

    static void tick(MinecraftClient client, Settings settings) {
        if (client.player == null || !settings.enabled("cmdbinds")) return;
        for (Bind bind : all()) {
            if (!Keys.down(bind.key)) down.remove(bind.key);
            else if (down.add(bind.key) && client.currentScreen == null && !bind.text.isBlank()) { // in Fenstern nur merken, dass sie gedrückt ist
                client.setScreen(new ChatScreen(bind.text, false));
                return;
            }
        }
    }

    static void check() {
        List<Bind> binds = read(List.of("82\t/ah sell 3", "0\t!spec", "x\tkaputt", "71\t  ", "404\t/a\u0007§cb"));
        if (binds.size() != 3 || !binds.get(0).text.equals("/ah sell 3") || binds.get(0).key != 82 || !binds.get(2).text.equals("/acb")
            || !write(binds).equals(List.of("82\t/ah sell 3", "0\t!spec", "404\t/acb"))) throw new IllegalStateException("Command Binds");
    }
}
