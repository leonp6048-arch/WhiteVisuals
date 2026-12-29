package de.whitevisuals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

/** Läuft mit „gradle selfCheck“ (und als Teil von „gradle build“). */
public final class SelfCheck {
    public static void main(String[] args) throws Exception {
        // Kill-Effekte: ein Würfel, bei 0,25 geschnitten, ergibt zwei geschlossene Stücke der richtigen Höhe
        java.util.List<Body.Face> cube = new java.util.ArrayList<>();
        for (int axis = 0; axis < 3; axis++) for (int side = 0; side < 2; side++) {
            float[] v = new float[20];
            int[][] ring = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
            for (int i = 0; i < 4; i++) {
                v[i * 5 + axis] = side;
                v[i * 5 + (axis + 1) % 3] = ring[i][0];
                v[i * 5 + (axis + 2) % 3] = ring[i][1];
            }
            cube.add(new Body.Face(v, axis == 0 ? side * 2 - 1 : 0, axis == 1 ? side * 2 - 1 : 0, axis == 2 ? side * 2 - 1 : 0, -1, 0, null, true));
        }
        var halves = Body.cut(Body.Piece.of(cube), 1, 0.25f);
        assert halves.size() == 2 && Math.abs(halves.get(0).half().y - 0.125f) < 1e-4 && Math.abs(halves.get(1).half().y - 0.375f) < 1e-4 : halves;
        for (var half : halves) assert half.faces().size() == 6 : "Schnittfläche fehlt: " + half.faces().size();
        assert Body.chunks(Body.Piece.of(cube), 0.5f).size() == 8;
        var day = java.time.LocalDate.of(2026, 12, 26);
        assert Stats.daysUntil(day, 1, 1) == 6 && Stats.daysUntil(day, 12, 25) == 364 && Stats.daysUntil(day, 12, 26) == 0;
        int[] exact = PostShader.exact(-1234.567f); // so liest exact.glsl die Zahl zurück
        assert Float.intBitsToFloat((exact[0] >> 8) << 16 | exact[1] >> 8) == -1234.567f;
        assert Settings.worn(90, 100) && !Settings.worn(89, 100) && !Settings.worn(0, 0);
        assert Settings.tps(20, 1_000_000_000L) == 20f;
        assert Settings.tps(20, 2_000_000_000L) == 10f;
        assert Settings.tps(40, 1_000_000_000L) == 20f && Settings.tps(20, 0) == 20f;

        // Jede Vorgabe ist selbst gültig, jede Standard-Einschaltung existiert
        for (Catalog.Module module : Catalog.MODULES.values()) {
            assert Catalog.CATEGORIES.contains(module.category()) || module.category().equals("design") || module.id().equals("layout") : module.id();
            for (Catalog.Option option : module.options()) {
                assert Settings.valid(option, option.fallback()) : option.key();
                assert option.key().startsWith(module.id() + ".") || module.id().equals("atmosphere") && option.key().startsWith("seasons.") : option.key();
            }
        }
        assert Catalog.MODULES.keySet().containsAll(Settings.DEFAULTS);
        java.util.Set<String> bundled = new java.util.HashSet<>(); // Sammel-Einträge: jedes Modul gibt es und steht nur in einem
        for (Catalog.Bundle bundle : Catalog.BUNDLES) {
            assert Catalog.CATEGORIES.contains(bundle.category()) && bundle.modules().size() > 1 : bundle.id();
            for (String module : bundle.modules()) assert Catalog.MODULES.containsKey(module) && bundled.add(module) : module;
        }
        // Maustasten als Taste: eigener Bereich über den Tastatur-Codes, passt in die Grenze der Tasten-Optionen (512)
        assert Keys.isMouse(Keys.mouse(3)) && !Keys.isMouse(348) && !Keys.isMouse(0) && Keys.mouse(7) <= 512;

        // NEA im Spiel aus und wieder an: Schalter aus, „disable…“ an, danach genau die alten Werte
        NeaSwitch.Probe probe = new NeaSwitch.Probe();
        NeaSwitch.apply(probe, true);
        NeaSwitch.apply(probe, true);
        assert !probe.enableFoo && probe.disableBar && !probe.sheathSwords;
        NeaSwitch.apply(probe, false);
        assert probe.enableFoo && !probe.disableBar && probe.sheathSwords;

        for (String module : Safety.RISKS.keySet()) assert Catalog.MODULES.containsKey(module) : module;
        BuiltinConfigs.check();
        assert UpdateCheck.compare("0.1.10", "0.1.9") > 0 && UpdateCheck.compare("0.1.5", "0.1.5") == 0 && UpdateCheck.compare("0.1.4", "0.2.0") < 0;
        java.nio.file.Path manifest = java.nio.file.Path.of("../releases/manifest.json");
        if (java.nio.file.Files.exists(manifest)) { // echte, unterschriebene Liste: Unterschrift muss passen, verfälschte nicht
            String text = java.nio.file.Files.readString(manifest);
            assert UpdateCheck.verified(text) != null : "manifest signature";
            assert UpdateCheck.verified(text.replace("\\\"minecraft\\\":\\\"1.21.11", "\\\"minecraft\\\":\\\"1.21.12")) == null : "tampered manifest";
        }
        // Klang: kurz, leise ausblendend, nie übersteuert
        java.util.List<String> names = new java.util.ArrayList<>(Catalog.SOUNDS);
        names.add("glass_off");
        names.add("tick_off");
        names.addAll(java.util.List.of("ui_select", "ui_step", "ui_open", "ui_close"));
        for (double t = 0; t < WorldFx.FLIGHT; t += 0.05) { // Vorschau-Flug: die Figur bleibt im Bild, erst hoch, dann nach vorn
            WorldFx.Flight f = WorldFx.flightAt(t);
            assert Math.hypot(f.ahead() - f.camAhead(), f.up() - f.camUp()) < 1.5 : "Flug " + t;
            assert t > WorldFx.LAUNCH + 1 || f.ahead() < f.up() + 0.01 : "Start " + t;
        }
        for (String name : names) for (float pitch : new float[] {0.5f, 1f, 2f}) {
            byte[] sound = Sounds.samples(name, 1, pitch);
            assert sound.length > 2000 && sound.length % 4 == 0 && sound.length < 44100 * 4 * 1.35 : name + " " + sound.length;
            int peak = 0;
            for (int i = 0; i < sound.length; i += 2) peak = Math.max(peak, Math.abs((short) ((sound[i] & 255) | (sound[i + 1] << 8))));
            assert peak > 500 && peak < 20000 : name + " peak " + peak;
            assert Math.abs((short) ((sound[0] & 255) | (sound[1] << 8))) < 200 : "harter Anfang";
            assert Math.abs((short) ((sound[sound.length - 2] & 255) | (sound[sound.length - 1] << 8))) < 200 : "hartes Ende";
        }

        // Shader: leere Iris-Wahl wird gefüllt, andere Einträge bleiben; eine eigene Wahl bleibt unberührt
        Path iris = Files.createTempDirectory("whitevisuals-iris").resolve("config").resolve("iris.properties");
        ShaderSetup.enable(iris);
        assert Files.readString(iris).contains("shaderPack=" + ShaderSetup.PACK);
        Files.writeString(iris, "maxShadowRenderDistance=32\nshaderPack=\nenableShaders=true\n");
        ShaderSetup.enable(iris);
        String filled = Files.readString(iris);
        assert filled.contains("shaderPack=" + ShaderSetup.PACK) && filled.contains("maxShadowRenderDistance=32") : filled;
        Files.writeString(iris, "shaderPack=BSL.zip\n");
        ShaderSetup.enable(iris);
        assert Files.readString(iris).equals("shaderPack=BSL.zip\n");
        assert !ShaderSetup.valid(iris);

        // Totem-Kurven: beginnen und enden bei 0 bzw. 1, Schwung geht über 1 hinaus
        assert Math.abs(Visuals.easeOutBack(0)) < 1e-4 && Math.abs(Visuals.easeOutBack(1) - 1) < 1e-4;
        assert Visuals.easeOutBack(0.6f) > 1 : "kein Schwung";
        assert Visuals.easeInOutQuad(0) == 0 && Visuals.easeInOutQuad(1) == 1 && Math.abs(Visuals.easeInOutQuad(0.5f) - 0.5f) < 1e-4;

        Path file = Files.createTempFile("whitevisuals", ".json");
        try {
            Settings settings = new Settings(file);
            Files.writeString(file, "{\"modules\":[\"watermark\"],\"lang\":\"uk\",\"settings\":{\"hat.size\":\"9999\",\"hat.color\":\"#123456\"}}");
            settings.reload();
            assert settings.enabled("watermark") && !settings.enabled("cps");
            assert settings.number("hat.size") == 55 : "ungültiger Wert zählt nicht";
            assert settings.color("hat.color") == 0x123456;
            // Akzentfarbe gilt für alles ohne eigene Farbe
            settings.set("design.accent", "#ff0000");
            assert settings.color("watermark.color") == 0xFF0000 && settings.color("hat.color") == 0x123456;
            settings.set("watermark.color", "rot");
            assert settings.get("watermark.color").equals("accent");
            assert settings.toggle("cps") && !settings.toggle("watermark");
            assert settings.star("fog");
            settings.save();
            Settings again = new Settings(file);
            again.reload();
            assert again.enabled("cps") && !again.enabled("watermark") && again.color("design.accent") == 0xFF0000 && again.favorite("fog") && again.star("hat") && !again.star("hat");
            assert Files.readString(file).contains("\"uk\"") : "fremde Einträge bleiben";
            again.reset(Catalog.MODULES.get("hat"));
            assert again.get("hat.color").equals("accent");
            // Kaputte Datei: letzter Stand bleibt
            Files.writeString(file, "{ kaputt");
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));
            settings.reload();
            assert settings.enabled("cps");
        } finally {
            Files.delete(file);
        }
        // Freunde: der Launcher schreibt dieselbe Datei, während das Spiel läuft
        Path friendFile = Files.createTempDirectory("whitevisuals-friends").resolve("whitevisuals").resolve("friends.json");
        Friends friends = new Friends(friendFile);
        assert friends.all().isEmpty() && friends.add("Alex_1", "Lexi") && !friends.add("a b", "");
        Files.writeString(friendFile, "[{\"name\":\"alex_1\",\"nick\":\"Lexi\"},{\"name\":\"Steve\",\"nick\":\"\"}]");
        Files.setLastModifiedTime(friendFile, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assert friends.add("Noor", "") && friends.all().keySet().equals(java.util.Set.of("alex_1", "steve", "noor")) : "Änderung aus dem Launcher ging verloren: " + friends.all();
        assert "Lexi".equals(friends.nick("ALEX_1")) && Files.readString(friendFile).contains("steve");
        friends.remove("Steve");
        assert !friends.all().containsKey("steve");

        Path folder = Files.createTempDirectory("whitevisuals-configs");
        try {
            Settings settings = new Settings(folder.resolve("config.json"));
            // Der Launcher schreibt keine Module: dann gelten die Vorgaben
            Files.writeString(folder.resolve("config.json"), "{\"client\":\"WhiteVisuals\",\"lang\":\"de\"}");
            settings.reload();
            assert settings.enabled("mainmenu") && settings.enabled("lowfire") && !settings.enabled("cps");
            for (String bad : new String[] {"", " ", "..", "a/b", "a\\b", "x.json", "ende ", "a".repeat(25)}) {
                assert !Settings.validPreset(bad) && !settings.savePreset(bad) : bad;
            }
            assert settings.presets().isEmpty() && !settings.loadPreset("fehlt");
            settings.set("hat.size", "70");
            assert settings.savePreset("PvP 1") && settings.savePreset("CON");
            settings.set("hat.size", "40");
            settings.toggle("cps");
            assert settings.loadPreset("PvP 1") && settings.number("hat.size") == 70 && !settings.enabled("cps");
            Settings fresh = new Settings(folder.resolve("config.json"));
            fresh.reload();
            assert fresh.number("hat.size") == 70 : "geladene Config wird gespeichert";
            assert settings.presets().equals(java.util.List.of("CON", "PvP 1"));
            Files.writeString(folder.resolve("configs").resolve("cfg-CON.json"), "{ kaputt");
            assert !settings.loadPreset("CON") && settings.number("hat.size") == 70;
            for (int i = 0; i < 20; i++) settings.savePreset("n" + i);
            assert settings.presets().size() == Settings.MAX_PRESETS && settings.savePreset("PvP 1");
            assert settings.deletePreset("PvP 1") && !settings.presets().contains("PvP 1");
            // Umbenennen, Export und Import über die Zwischenablage
            assert settings.renamePreset("n1", "Neu") && !settings.renamePreset("n2", "Neu") && !settings.renamePreset("fehlt", "x");
            String json = settings.exportPreset("Neu");
            assert json != null && settings.deletePreset("n2") && settings.deletePreset("n3");
            assert settings.importPreset(json).equals("Import") && settings.importPreset(json).equals("Import 2");
            assert settings.importPreset("{\"modules\":[\"hat\",\"aimbot\"],\"settings\":{\"hat.size\":\"9999\",\"x\":\"1\"}}") != null;
            assert settings.importPreset("{ kaputt") == null && settings.importPreset("{\"settings\":{}}") == null;
            String imported = settings.exportPreset("Import 3");
            assert imported.contains("hat") && !imported.contains("aimbot") && !imported.contains("9999") : imported;
            assert settings.exportPreset("Import").contains("anim2") : "Merker bleiben beim Import";
            // Schloss: Inhalt nur mit Schlüssel lesbar, auch nach Export, Import und Umbenennen
            for (String gone : new String[] {"n4", "n5", "n6"}) assert settings.deletePreset(gone);
            settings.set("hat.size", "77");
            assert settings.savePreset("Geheim");
            String key = settings.lockPreset("Geheim"), shut = settings.exportPreset("Geheim");
            assert key != null && Settings.validPreset(key) && settings.lockPreset("Geheim") == null;
            assert settings.lockedPreset("Geheim") && !shut.contains("modules") && !shut.contains("hat") && !shut.contains(key) : shut;
            settings.set("hat.size", "40");
            assert settings.loadPreset("Geheim") && settings.number("hat.size") == 77 : "eigener Schlüssel ist gemerkt";
            assert settings.renamePreset("Geheim", "Tresor") && key.equals(settings.keyOf("Tresor"));
            settings.set("hat.size", "55");
            assert settings.savePreset("Tresor") && settings.lockedPreset("Tresor") && key.equals(settings.keyOf("Tresor")) : "bleibt verschlossen";
            Path other = Files.createDirectory(folder.resolve("other"));
            Settings friend = new Settings(other.resolve("config.json"));
            String copy = friend.importPreset(settings.exportPreset("Tresor"));
            assert "Import".equals(copy) && friend.keyOf(copy) == null && friend.openPreset(copy) == null && !friend.loadPreset(copy);
            assert !friend.savePreset(copy) && !friend.removeLock(copy) : "ohne Schlüssel nicht überschreibbar";
            assert !friend.unlockPreset(copy, ConfigLock.newKey()) && !friend.unlockPreset(copy, "abc") && !friend.unlockPreset(copy, null);
            assert friend.unlockPreset(copy, " " + key.toLowerCase(java.util.Locale.ROOT).replace("-", "") + "\n") && friend.loadPreset(copy) && friend.number("hat.size") == 55;
            assert friend.removeLock(copy) && !friend.lockedPreset(copy) && friend.exportPreset(copy).contains("hat.size");
            // Veränderte Datei: öffnet nicht mehr
            String shutNow = settings.exportPreset("Tresor");
            int at = shutNow.indexOf("\"data\":\"") + 12;
            String broken = shutNow.substring(0, at) + (shutNow.charAt(at) == 'A' ? 'B' : 'A') + shutNow.substring(at + 1);
            assert ConfigLock.open(shutNow, key) != null && ConfigLock.open(broken, key) == null;
            // Fremder Inhalt im Schloss wird genauso gesäubert wie eine offene Config
            String evil = ConfigLock.lock("{\"modules\":[\"hat\",\"unbekannt\"],\"settings\":{\"hat.size\":\"9999\"}}", key);
            String in = friend.importPreset(evil);
            assert friend.unlockPreset(in, key) && !friend.openPreset(in).contains("unbekannt") && !friend.openPreset(in).contains("9999");
            assert Settings.locked("{\"lock\":1,\"salt\":\"x\"}") == false && friend.importPreset("{\"lock\":1}") == null;
            // Tasten und Schalter
            settings.set("zoom.key", "67");
            assert settings.number("zoom.key") == 67;
            settings.set("zoom.key", "-3");
            settings.set("rendertweaks.fire", "vielleicht");
            assert settings.number("zoom.key") == 67 && !settings.on("rendertweaks.fire") && settings.on("rendertweaks.hurtcam");
        } finally {
            try (var paths = Files.walk(folder)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        Settings missing = new Settings(file);
        missing.reload();
        assert missing.enabled("island") && missing.enabled("targethud") && !missing.enabled("cps");
        // Gruppen-Sprache: µ-law hin und zurück bleibt nah am Original (Fehler wächst mit der Lautstärke, wie bei G.711)
        for (int sample = -32768; sample <= 32767; sample += 97) {
            int back = Voice.decode(Voice.encode(sample));
            assert Math.abs(back - sample) <= Math.abs(sample) / 16 + 16 : sample + " → " + back;
        }
        assert Voice.decode(Voice.encode(0)) == 0;
        // FT Helper: Ankündigungen aus dem Chat (Zeit „через 5 минут“, „2:30“, Koordinaten, Anarchie-Nummer)
        FtHelper.check();
        Zones.check();
        FtItems.check();
        WheelItems.check();
        Auction.check();
        if (Gps.parse("100 -200")[2] != -200 || Gps.parse("[x=889.00 y=64.00 z=1083.00]")[2] != 1083 || Gps.parse("1, 70, -3")[1] != 70 || Gps.parse("5") != null) throw new IllegalStateException("GPS");
        Ui.light = true; // heller Modus: Schrift dunkel, Flächen hell, bunt bleibt bunt
        if (Ui.tone(0xFFFFFFFF) != 0xFFC56A88 || Ui.luminance(Ui.tone(0xFF0E0F12)) < 0.9f || Ui.tone(0x80FF0000) != 0x80FF0000) throw new IllegalStateException("Heller Modus");
        if (Ui.ink(0xFFFFFFFF) != 0xFFAF5271 || Ui.tone(Ui.ink(0xFFFFFFFF)) != 0xFFAF5271 || Ui.ink(0xFF000000) != 0xFF000000) throw new IllegalStateException("Rosa Schrift");
        Ui.light = false;
        Binds.check();
        PvpGuard.check();
        AutoDuel.check();
        OnlineClient.check();
        System.out.println("Mod: alle Prüfungen bestanden.");
    }
}
