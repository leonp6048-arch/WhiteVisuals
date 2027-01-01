package de.whitevisuals;

import org.joml.Vector4f;

/** Werte für die Mixins: Himmel, Nebel, Tageszeit, Helligkeit und Ego-Hand. */
public final class Visuals {
    static Settings settings;
    static HandShader handShader;
    static Hud hud;
    private static final PostShader GRADE = new PostShader("grade");
    private static final PostShader MOTION = new PostShader("motion");

    private Visuals() {}


    /** Eigenes Elytra-Aussehen oder null */
    public static String elytraSkin() {
        return on("elytraskin") ? settings.get("elytraskin.design") : null;
    }

    public static boolean on(String module) {
        return settings != null && settings.enabled(module);
    }

    /** Chunk-Animation: Section nach dem Laden mit weichem Abbremsen von oben oder unten an ihren Platz schieben */
    public static org.joml.Matrix4f chunkSlide(org.joml.Matrix4f view, long loaded, int x, int z) {
        if (loaded == 0 || !on("chunkanim")) return view;
        float p = (net.minecraft.util.Util.getMeasuringTimeMs() - loaded) / settings.number("chunkanim.duration");
        if (p >= 1) return view;
        float rest = 1 - Math.max(0, p), lift = rest * rest * rest * settings.number("chunkanim.height"); // Ease-out kubisch
        boolean down = switch (settings.get("chunkanim.style")) {
            case "frombottom" -> false;
            case "mixed" -> (((x >> 4) + (z >> 4)) & 1) == 0; // Schachbrett: Nachbarn kommen aus der anderen Richtung
            default -> true;
        };
        return view.translate(0, down ? lift : -lift, 0);
    }

    static String season() {
        if (on("atmosphere")) {
            String preset = settings.get("atmosphere.season");
            if (!preset.equals("off")) return preset;
        }
        return "off";
    }

    private static float sunAngle;

    public static void updateSun(float angle) {
        sunAngle = angle;
    }

    /** Himmel des Moduls „Nordlicht-Tag“; geht vor dem Himmel aus „sky“ */
    static final String DAY = "auroraday";

    static boolean skyOn() {
        return on(DAY) || on("sky");
    }

    static String skyPreset() {
        return on(DAY) ? DAY : settings.get("sky.preset");
    }

    /** Himmelsfarbe als ARGB */
    public static int sky(int original) {
        return skyOn() ? 0xFF000000 | skyColor() : original;
    }

    /** Die Glas-Aurora bringt ihren hellen Himmel mit; alle anderen liegen auf der gewählten Farbe */
    private static int skyColor() {
        if (NeonSky.is(skyPreset())) return 0; // Neon braucht einen schwarzen Grund
        return switch (settings.get("sky.preset")) {
            case "skglass" -> settings.on("sky.custom") ? Ui.mix(settings.color("sky.primary"), 0xFFFFFF, 0.2f) : 0xA3B8FA;
            case "frostdawn" -> settings.on("sky.custom") ? settings.color("sky.primary") : 0x8C9AE2; // Nebel wird daraus ein heller Lavendel-Dunst
            default -> settings.color("sky.color");
        };
    }

    /** Färbt den Nebel ein; Helligkeit folgt nicht mehr der Tageszeit, die Farbe ist genau die gewählte. */
    public static void fogColor(Vector4f color) {
        if (!on("fog") && !skyOn()) return;
        // Nur Himmel an: der Horizont nimmt die etwas hellere Himmelsfarbe, sonst steht ein dunkler Himmel über hellem Nebel (harte Kante)
        int rgb = on("fog") ? settings.color("fog.fog") : on(DAY) ? Ui.mix(settings.color("auroraday.color"), 0xFFFFFF, 0.8f) : NeonSky.is(settings.get("sky.preset")) ? NeonSky.horizon(settings) : Ui.mix(skyColor(), 0xFFFFFF, settings.get("sky.preset").equals("frostdawn") ? 0.42f : 0.14f);
        color.set(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, color.w);
    }

    /** Vanilla Plus wirkt nur ohne Shaderpack und ohne eigenen Shader-Look (der hat Vorrang) */
    public static boolean plus() {
        return on("vanillaplus") && !on("shader") && !HandShader.irisPack();
    }

    /** Dunst: Nebel beginnt früher und läuft weich zum Horizont aus (nur Vanilla Plus, nur ohne eigenen Nebel) */
    public static boolean plusFog() {
        return plus() && settings.on("vanillaplus.haze") && !on("fogdistance");
    }

    /** Fog Distance: Nebel-Anfang als Anteil des Endes und Ende als Anteil der Sichtweite; -1 = Modul aus */
    public static float fogStart() {
        return on("fogdistance") ? settings.number("fogdistance.start") / 100f : -1;
    }

    public static float fogEnd() {
        return on("fogdistance") ? settings.number("fogdistance.end") / 100f : -1;
    }

    /** Anteil der normalen Sichtweite, höchstens 1 – der Nebel wird nur dichter, nie dünner. */
    public static float fogDistance() {
        float distance = on("fog") ? Math.min(1f, settings.number("fog.fogdistance") / 100f) : 1f;
        if (!season().equals("off")) distance *= 1 - settings.number("seasons." + season() + "fog") / 100f * 0.75f;
        if (!on("fog") && skyOn() && skyPreset().equals("frostdawn")) distance *= 0.6f; // dichter Dunst: Ferne löst sich im Himmel auf
        return distance;
    }

    /** Nur die Anzeige: Der Server behält seine Zeit. Time Changer hat Vorrang vor der Zeit des Himmels. */
    public static long timeOfDay(long original) {
        if (on("timechanger")) {
            return switch (settings.get("timechanger.time")) {
                case "sunrise" -> 23000;
                case "noon" -> 6000;
                case "sunset" -> 12800;
                case "night" -> 15500;
                case "midnight" -> 18000;
                default -> 2000; // Vormittag
            };
        }
        if (on(DAY) && settings.on("auroraday.asday")) return 6000;
        if (!on("sky")) return original;
        return switch (settings.get("sky.time")) {
            case "sunrise" -> 23000;
            case "day" -> 6000;
            case "sunset" -> 12800;
            case "night" -> 18000;
            // Zyklus: eigener Tageslauf, ein ganzer Tag dauert sky.cycle Minuten
            case "cycle" -> (long) (System.currentTimeMillis() / (settings.number("sky.cycle") * 60_000.0 / 24_000.0)) % 24000L;
            default -> original;
        };
    }

    private static float adaptiveGamma = -1;

    /**
     * Helligkeit: „normal“ hebt alles auf die gewählte Stärke; „adaptiv“ hellt nur dunkle Orte auf, je dunkler desto mehr,
     * und folgt dem Licht weich, damit Höhlen nicht flackern.
     */
    public static float gamma(float original) {
        if (PreviewCam.studio() > 0.5f) return Math.max(original, 8); // Bühne der Vorschau ist immer hell
        if (!on("bright")) return original;
        float strength = settings.number("bright.strength") / 100f * 15f;
        if (!settings.get("bright.mode").equals("adaptive")) return Math.max(original, strength);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        float goal = original;
        if (client.player != null && client.world != null) {
            int light = client.world.getLightLevel(client.player.getBlockPos());
            goal = Math.max(original, original + (strength - original) * (1 - light / 15f));
        }
        adaptiveGamma = adaptiveGamma < 0 ? goal : adaptiveGamma + (goal - adaptiveGamma) * 0.05f;
        return adaptiveGamma;
    }

    /** Fullbright mit Shaderpack: Packs rechnen ihr Licht selbst, werten aber die Nachtsicht aus. Ohne Pack bleibt alles wie bisher. */
    public static boolean nightVision(net.minecraft.entity.LivingEntity entity) {
        return on("bright") && HandShader.irisPack() && entity == net.minecraft.client.MinecraftClient.getInstance().player;
    }

    public static Settings viewmodel() {
        return on("viewmodel") ? settings : null;
    }

    public static float value(String key) {
        return settings.number(key);
    }

    /** Für den Spieltest: fester Schwung-Fortschritt, -1 = echter */
    public static float testSwing = -1;

    /** Abgefangene Fehler in Effekten: werden übersprungen, gemeldet und im Spieltest gezählt */
    public static volatile int errors;
    private static final java.util.Set<String> reported = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static void error(String where, Throwable error) {
        errors++;
        if (reported.add(where + error.getClass().getName())) {
            System.err.println("WhiteVisuals-Fehler [" + where + "]: " + error);
            error.printStackTrace();
        }
    }

    /** Für den Spieltest: Fälle „Modul, Option, Wert“ (jede Auswahl jedes Moduls einmal) */
    public static java.util.List<String[]> testCases() {
        java.util.List<String[]> cases = new java.util.ArrayList<>();
        for (Catalog.Module module : Catalog.MODULES.values()) {
            cases.add(new String[] {module.id(), "", ""});
            for (Catalog.Option option : module.options()) {
                if (option.kind() != Catalog.Kind.CHOICE || option.choices().contains("off")) continue; // Klänge: ohne Bild
                for (String choice : option.choices()) if (!choice.equals(option.fallback())) cases.add(new String[] {module.id(), option.key(), choice});
            }
        }
        return cases;
    }

    /** Für den Spieltest: ursprüngliche Kategorie eines Moduls */
    public static String testHome(String id) {
        return Catalog.HOME.get(id);
    }

    /** Für den Spieltest: genau diese Module an, alle Werte auf Vorgabe außer den genannten (sofort wirksam) */
    public static void testApply(java.util.Collection<String> modules, java.util.Map<String, String> values) {
        settings.testReplace(modules, values);
    }

    public static String testState() {
        return OnlineClient.online == null ? "-" : OnlineClient.online.state().name();
    }

    /** Für den Spieltest: Todes-Effekt, Sprungkreis und Ziel setzen */
    public static void testKill(net.minecraft.entity.LivingEntity entity) {
        if (effects != null) effects.testKill(entity);
    }

    public static void testJump(net.minecraft.util.math.Vec3d at) {
        if (effects != null) effects.testJump(at);
    }

    /** Für den Spieltest: Treffer (Welle, Partikel) und ein Wegpunkt für die Pfeile am Fadenkreuz */
    public static void testHit(net.minecraft.entity.Entity entity) {
        if (effects != null) effects.hit(entity, false);
    }

    /** Für den Spieltest: Benachrichtigung wie nach einem Tastendruck, Auswahlrad öffnen */
    public static void testToggle(String module, boolean on) {
        Hud.toggled(module, on);
    }

    /** Unschärfe unter dem Auswahlrad: nur hinter seinen Feldern */
    public static boolean wheelGlass(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        return client.currentScreen instanceof SwapWheelScreen wheel && wheel.glass(pool);
    }

    public static void testWheel() {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(new SwapWheelScreen(0));
    }

    /** Für den Spieltest: diese Sorte wie im Auswahlrad gewählt */
    public static void testPick(net.minecraft.item.ItemStack stack) {
        SwapWheelScreen.pick(net.minecraft.client.MinecraftClient.getInstance(), stack);
    }

    public static void testWaypoint(net.minecraft.util.math.Vec3d at) {
        if (waypoints != null) waypoints.add(net.minecraft.client.MinecraftClient.getInstance(), at, "mark");
    }

    /** Für den Spieltest: Mitte eines HUD-Elements in GUI-Einheiten */
    public static double[] testBox(String id) {
        for (Hud.Box box : hud.boxes()) if (box.id().equals(id)) return new double[] {box.x() + box.width() / 2, box.y() + box.height() / 2};
        throw new IllegalStateException("Nicht im Bild: " + id);
    }

    public static void testTarget(net.minecraft.entity.Entity entity) {
        Stats.attacked(entity);
    }

    /** Für den Spieltest: Krit-Zeichen am Wesen auslösen */
    public static void testCrit(net.minecraft.entity.Entity entity) {
        if (effects != null) effects.crit(entity);
    }

    /** Für den Spieltest: Abbau- oder Setz-Effekt an einem Block */
    public static void testBurst(net.minecraft.util.math.BlockPos pos, boolean broken) {
        if (effects != null) effects.blockBurst(pos, broken);
    }

    /** Für den Spieltest: Verbindung mit abgelegter backend.txt und session.json neu aufbauen */
    public static void testOnline() {
        OnlineClient.init(settings);
    }

    /** Für den Spieltest: Freund in die eigene Liste */
    public static void testFriend(String name) {
        if (friends != null) friends.add(name, "");
    }

    /** Für den Spieltest: Meldung, wie sie der Online-Teil schickt */
    public static void testNotice(String key, String name) {
        Notices.online(key, name);
    }

    /** Für den Spieltest: Wegpunkt, wie ihn die Gruppe schickt */
    public static void testShared(net.minecraft.util.math.BlockPos at, String server) {
        OnlineClient.online.waypoints.add(new Online.Waypoint("t" + at.asLong(), "test", "Steve", at.getX(), at.getY(), at.getZ(), "minecraft:overworld", server, "loot", System.currentTimeMillis()));
    }

    /** Für den Spieltest: schnellen Wegpunkt frei im Raum setzen */
    public static void testQuick(net.minecraft.util.math.Vec3d at) {
        if (waypoints != null) waypoints.addQuick(net.minecraft.client.MinecraftClient.getInstance(), at);
    }

    /** Für den Spieltest: eigenen Wegpunkt setzen */
    public static void testWaypoint(net.minecraft.util.math.BlockPos pos) {
        if (waypoints != null) waypoints.add(net.minecraft.client.MinecraftClient.getInstance(), net.minecraft.util.math.Vec3d.ofBottomCenter(pos), "loot");
    }

    /** null = Schwung des Spiels */
    public static String swingStyle() {
        if (emptyHand()) return null;
        if (!on("swing")) return null;
        // „Nur bei Treffer“: eigener Schwung nur, wenn gerade ein Wesen getroffen wurde
        if (settings.on("swing.onlyhit") && testSwing < 0 && System.currentTimeMillis() - Stats.lastHitTime() > 400) return null;
        String style = settings.get("swing.style");
        return style.equals("vanilla") ? null : style;
    }

    /** Waagrechte PvP-Haltung (Klinge liegt quer, Spitze nach innen), für Spieltests veränderbar */
    public static final float[] FLAT = {-10, 72, -23, 95, 30, 0, -110};

    /** Liegende Klinge von „swdrop“: Spitze nach links, flache Seite zum Spieler */
    private static final float[] LYING = {8, 34, -14, 82, -85, 0, 88};

    /** Haltung je Vorlage: x, y, z (wie ViewModel, 160 = 1 Block), Größe in %, Drehung x, y, z in Grad */
    private static final java.util.Map<String, float[]> POSES = java.util.Map.of("posegame", new float[] {0, 0, 0, 100, 0, 0, 0},
        "poseclean", new float[] {8, -14, -10, 82, 0, -4, 0}, "poselow", new float[] {4, -26, -4, 92, 0, 0, 0}, "poseclose", new float[] {-12, -6, 12, 105, 0, 4, 0},
        "poseside", new float[] {12, -10, -8, 86, 0, 6, -4}, "posetilt", new float[] {2, -6, -6, 90, 0, -12, 16},
        "poseflat", FLAT);

    /** Haltung aus der Schwung-Animation (Vorlage plus eigene Regler) oder null; die Nebenhand nur, wenn eingeschaltet */
    public static float[] swingPose(boolean offHand) {
        if (!on("swing") || offHand && !settings.on("swing.posoff")) return null;
        String pose = settings.get("swing.pose");
        // „swdrop“ lebt von der liegenden Klinge: ohne eigene Haltung und ohne View Model legt er sie selbst hin
        if (pose.equals("posegame") && viewmodel() == null && settings.get("swing.style").equals("swdrop")) pose = "";
        float[] p = pose.isEmpty() ? LYING.clone() : POSES.get(pose).clone();
        p[0] += settings.number("swing.posx");
        p[1] += settings.number("swing.posy");
        p[2] += settings.number("swing.posz");
        p[3] *= settings.number("swing.posscale") / 100f;
        p[4] += settings.number("swing.posrx");
        p[5] += settings.number("swing.posry");
        p[6] += settings.number("swing.posrz");
        return p;
    }

    /** Ausschlag des PvP-Hiebs „slash“ in Grad (für Spieltests veränderbar) */
    public static float SLASH = 45;

    public static boolean swingCubic() {
        return on("swing") && settings.on("swing.cubic");
    }

    public static float swingAmount() {
        return on("swing") ? settings.number("swing.angle") / 100f : 1;
    }

    public static float swingTilt() {
        return on("swing") ? settings.number("swing.tilt") : 0;
    }

    public static float swingItemSize() {
        return on("swing") ? settings.number("swing.itemsize") / 100f : 1;
    }

    /** Eigener Schwung nur mit einem Gegenstand in der Hand; mit leerer Hand schlägt die Faust wie im Spiel */
    private static boolean emptyHand() {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        return player != null && player.getMainHandStack().isEmpty() && testSwing < 0;
    }

    /** Dauer eines Schwungs in Ticks; nur die Animation, Angriffe und Abklingzeit bleiben gleich */
    public static int swingDuration(int original) {
        return on("swing") && !emptyHand() ? Math.max(1, Math.round(original * 100f / settings.number("swing.speed"))) : original;
    }

    /** -1 = Wetter des Servers, sonst 0 klar, 1 Regen, 2 Gewitter (nur Anzeige) */
    public static int weather() {
        if (!on("weather")) return -1;
        return switch (settings.get("weather.mode")) {
            case "rain" -> 1;
            case "thunder" -> 2;
            case "snow" -> 3;
            case "blizzard" -> 4;
            case "server" -> -1; // Wetter des Servers, nur mit eigenen Effekten
            default -> 0;
        };
    }

    public static boolean customWeather() {
        return on("weather") && settings.on("weather.custom");
    }

    /** Wolken des Spiels aus (Wetter: eigene Wolken oder „Wolken entfernen“) */
    public static boolean cloudsRemoved() {
        return on("weather") && (settings.on("weather.removeclouds") || settings.on("weather.clouds")) || noSky("clouds");
    }

    /** Modul „nosky“: dieser Teil des Himmels (clouds, sun, moon, stars, sunset) wird nicht gezeichnet */
    public static boolean noSky(String part) {
        if (part.equals("sunset") && skyOn() && NeonSky.is(skyPreset())) return true;
        return on("nosky") && settings.on("nosky.no" + part)
                || (part.equals("sun") || part.equals("moon")) && (on("atmosphere") || !season().equals("off"));
    }

    /** Stärke des eigenen Wetters 0..1 (Dichte des Niederschlags) */
    public static float weatherIntensity() {
        return on("weather") ? settings.number("weather.intensity") / 100f : 1f;
    }

    public static boolean clearWater() {
        return on("rendertweaks") && settings.on("rendertweaks.water") || removed("waterfog");
    }

    public static boolean cape() {
        return on("cape") && Owned.has(settings.get("cape.design"));
    }

    public static String capeDesign() {
        return settings.get("cape.design");
    }

    public static boolean itemPhysics() {
        return on("itemphysics");
    }

    /** Zeitpunkt, zu dem das Spiel zuletzt Hitboxen zeichnen wollte (F3 + B); dann zeichnet WorldFx die eigenen */
    public static long hitboxFrame;

    public static boolean customHitboxes() {
        return on("hitboxes");
    }

    /** Zeitpunkt, zu dem das Spiel zuletzt Chunk-Grenzen zeichnen wollte (F3 + G) */
    public static long chunkFrame;

    /* ---------- Kamera ---------- */

    private static boolean wasThird;
    private static long thirdSince;

    /**
     * Entfernung der Kamera in der dritten Person; 0 = wie im Spiel. Mit weichem Umschalten wächst sie nach F5 von nah
     * auf die Zielweite (Dauer aus animations.duration).
     */
    public static float cameraDistance(boolean third) {
        long now = System.currentTimeMillis();
        if (third && !wasThird) thirdSince = now;
        wasThird = third;
        if (FreeLook.active()) return FreeLook.distance();
        boolean custom = on("camera");
        boolean smooth = on("animations") && settings.on("animations.perspective");
        if (!custom && !smooth) return 0;
        float target = custom ? settings.number("camera.distance") : 4;
        if (!smooth) return target;
        float k = Math.min(1, (now - thirdSince) / Math.max(1f, settings.number("animations.duration")));
        float ease = 1 - (1 - k) * (1 - k) * (1 - k);
        return 0.6f + (target - 0.6f) * ease;
    }

    /** Gestalt, die gerade ein Kill-Effekt zeichnet: das Spiel lässt sie weg */
    public static boolean fallen(net.minecraft.entity.Entity entity) {
        return effects != null && effects.fallen(entity);
    }

    public static float cameraOffset() {
        return on("camera") && !(FreeLook.active() && FreeLook.fromEye()) ? settings.number("camera.offset") / 10f : 0;
    }

    private static net.minecraft.util.math.Vec3d lastEye, shownCamera, teleportFrom;
    private static long teleportAt, cameraFrame;

    /**
     * Weiche Kamera: folgt dem Spieler mit etwas Nachlauf (camera.smooth); weicher Teleport: springt der Spieler 4 bis 64
     * Blöcke weit (Perle), gleitet die Kamera die Strecke kurz nach statt zu springen. null = Kamera bleibt.
     */
    public static net.minecraft.util.math.Vec3d smoothCamera(net.minecraft.util.math.Vec3d camera, net.minecraft.util.math.Vec3d eye, boolean third) {
        long now = System.currentTimeMillis();
        double dt = cameraFrame == 0 ? 0.016 : Math.min(0.1, (now - cameraFrame) / 1000.0);
        cameraFrame = now;
        net.minecraft.util.math.Vec3d previousEye = lastEye;
        lastEye = eye;
        net.minecraft.util.math.Vec3d result = null;
        if (on("animations") && settings.on("animations.pearl") && previousEye != null) {
            double jump = previousEye.distanceTo(eye);
            if (jump > 4 && jump < 64) {
                teleportFrom = previousEye.subtract(eye);
                teleportAt = now;
            }
            float k = teleportFrom == null ? 1 : Math.min(1, (now - teleportAt) / 350f);
            if (k < 1) result = camera.add(teleportFrom.multiply((1 - k) * (1 - k) * (1 - k)));
        }
        if (third && on("camera") && settings.on("camera.smooth")) { // nur in der dritten Person: in der Ich-Sicht würde Nachlauf schwindelig machen
            net.minecraft.util.math.Vec3d goal = result != null ? result : camera;
            if (shownCamera == null || shownCamera.squaredDistanceTo(goal) > 64 * 64) shownCamera = goal;
            double speed = settings.number("camera.smoothspeed") / 10.0;
            shownCamera = shownCamera.lerp(goal, 1 - Math.exp(-dt * speed));
            return shownCamera;
        }
        shownCamera = null;
        return result;
    }

    private static long deathSince;

    /** Todes-Kamera: Kamera kreist um den Körper; x, y, z, Gieren, Neigen oder null */
    public static float[] deathOrbit(net.minecraft.entity.Entity player, float tickProgress) {
        if (!on("deathcam") || !(player instanceof net.minecraft.entity.LivingEntity living) || !living.isDead()) {
            deathSince = 0;
            return null;
        }
        long now = System.currentTimeMillis();
        if (deathSince == 0) deathSince = now;
        double t = (now - deathSince) / 1000.0, speed = settings.number("deathcam.speed") / 100.0, radius = settings.number("deathcam.distance");
        double a = t * 0.6 * speed + Math.toRadians(player.getYaw());
        net.minecraft.util.math.Vec3d body = player.getLerpedPos(tickProgress).add(0, 0.4, 0);
        double rise = Math.min(1, t / 1.5);
        net.minecraft.util.math.Vec3d at = body.add(Math.cos(a) * radius, 1.2 + rise * 1.5, Math.sin(a) * radius);
        net.minecraft.util.math.Vec3d look = body.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) Math.toDegrees(-Math.atan2(look.y, look.horizontalLength()));
        return new float[] {(float) at.x, (float) at.y, (float) at.z, yaw, pitch};
    }

    /** Tab-Liste weich auf- und zurollen; nur aus, wenn Animationen an und die Tab-Liste darin abgeschaltet ist */
    public static boolean tabAnimation() {
        return !on("animations") || settings.on("animations.tablist");
    }

    /** Versatz von Tab-Liste und Bossleiste nach unten (GUI-Pixel) */
    public static float listOffset() {
        return on("animations") ? settings.number("animations.listoffset") : 0;
    }

    /** Größe des Inventars kurz nach dem Öffnen (weiches Herauswachsen), 1 = fertig oder aus */
    public static float inventoryOpenScale(long opened) {
        if (opened == 0 || !on("animations") || !settings.on("animations.inventory")) return 1;
        float k = Math.min(1, (System.currentTimeMillis() - opened) / Math.max(1f, settings.number("animations.duration") * 0.8f));
        float back = 1.70158f, x = k - 1; // leichtes Überschwingen
        return 0.86f + 0.14f * (1 + (back + 1) * x * x * x + back * x * x);
    }

    /** Sekunden seit dem Tod (für die Todes-Plakette), -1 = lebt */
    public static float deathSeconds() {
        return deathSince == 0 ? -1 : (System.currentTimeMillis() - deathSince) / 1000f;
    }

    private static final java.util.Map<String, net.minecraft.text.StyleSpriteSource.Font> GAME_FONTS = new java.util.HashMap<>();

    /** Eigene Schrift statt der Spielschrift (Höhe 9, Oberlänge 7 wie im Spiel), je GUI-Größe eigens gerastert: ein Bildpunkt der Schrift ist ein Bildpunkt auf dem Schirm */
    public static net.minecraft.text.StyleSpriteSource customFont(net.minecraft.text.StyleSpriteSource original) {
        if (!on("customfont")) return original;
        var client = net.minecraft.client.MinecraftClient.getInstance();
        int scale = client.getWindow() == null ? 2 : Math.max(1, Math.min(6, client.getWindow().getScaleFactor()));
        return GAME_FONTS.computeIfAbsent((settings.get("customfont.weight").equals("bold") ? "gb" : "gm") + scale,
            name -> new net.minecraft.text.StyleSpriteSource.Font(net.minecraft.util.Identifier.of("whitevisuals", name)));
    }

    /** Slot-Sperre: dieser Platz der Schnellleiste (0..8) darf nicht weggeworfen werden */
    public static boolean lockedSlot(int index) {
        return index >= 0 && index < 9 && on("lockslot") && settings.on("lockslot.slot" + (index + 1));
    }

    /**
     * Leben für die Zielkarte: mit Scoreboard-HP der Wert unter dem Namen (viele Server rechnen dort das echte Leben aus,
     * das Spiel bekommt für andere Spieler oft nur einen Platzhalter)
     */
    public static float health(net.minecraft.entity.LivingEntity entity) {
        Integer score = scoreHealth(entity);
        return score != null ? score : entity.getHealth();
    }

    /** Höchstes Leben; mit „Höchstwert anpassen“ wächst es mit, wenn der Scoreboard-Wert darüber liegt */
    public static float maxHealth(net.minecraft.entity.LivingEntity entity) {
        Integer score = scoreHealth(entity);
        float max = entity.getMaxHealth();
        return score != null && settings.on("scoreboardhp.fixmax") ? Math.max(max, score) : max;
    }

    private static Integer scoreHealth(net.minecraft.entity.LivingEntity entity) {
        if (!on("scoreboardhp") || !(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return null;
        var scoreboard = player.getEntityWorld().getScoreboard();
        var objective = scoreboard.getObjectiveForSlot(net.minecraft.scoreboard.ScoreboardDisplaySlot.BELOW_NAME);
        if (objective == null) return null;
        var score = scoreboard.getScore(player, objective);
        return score == null ? null : score.getScore();
    }

    public static boolean customChunks() {
        return on("chunkborders");
    }

    public static boolean scoreboard() {
        return on("scoreboard");
    }

    public static boolean bossbar() {
        return on("bossbar");
    }

    public static boolean blockOutline() {
        return on("blockoutline") || on("blockoverlay") && (settings.on("blockoverlay.boedges") && WorldFx.GLASS_BLOCKS.contains(settings.get("blockoverlay.style")) || plantTarget());
    }

    /** Ziel ist eine Pflanze (ohne Kollision): dann kein Spiel-Umriss um den ganzen Block, das Overlay sitzt eng an der Pflanze */
    private static boolean plantTarget() {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.world == null || !(client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit) || hit.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) return false;
        return client.world.getBlockState(hit.getBlockPos()).getCollisionShape(client.world, hit.getBlockPos()).isEmpty();
    }

    public static boolean chatStack() {
        return on("chattweaks") && settings.on("chattweaks.stack");
    }

    public static int chatHistory(int original) {
        return on("chattweaks") && settings.on("chattweaks.history") ? 1000 : original;
    }

    /** Name Protect: eigener Name als ganzes Wort durch „You“ ersetzt (Island-Leiste) */
    public static String protectName(String text) {
        if (!on("nameprotect") || text == null) return text;
        String name = net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername();
        return name.isEmpty() ? text : ownName(name).matcher(text).replaceAll("You");
    }

    /** Im Chat nur mit „Auch im Chat“; sonst bleiben eigene Nachrichten und Server-Meldungen unverändert */
    private static final java.util.regex.Pattern LINK = java.util.regex.Pattern.compile("(?i)\\b(https?://\\S+|www\\.\\S+|[a-z0-9-]+\\.(gg|com|net|org|ru|de|me|io|su)(/\\S*)?)\\b");

    public static net.minecraft.text.Text protect(net.minecraft.text.Text message) {
        if (!on("nameprotect")) return message;
        boolean names = settings.on("nameprotect.chat"), links = settings.on("nameprotect.links");
        if (!names && !links) return message;
        String name = net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername();
        String plain = message.getString();
        boolean hasName = names && !name.isEmpty() && ownName(name).matcher(plain).find(), hasLink = links && LINK.matcher(plain).find();
        if (!hasName && !hasLink) return message;
        java.util.regex.Pattern pattern = name.isEmpty() ? null : ownName(name);
        net.minecraft.text.MutableText out = net.minecraft.text.Text.empty();
        message.visit((style, part) -> {
            String shown = hasName && pattern != null ? pattern.matcher(part).replaceAll("You") : part;
            if (hasLink) shown = LINK.matcher(shown).replaceAll("[link]"); // Links ausblenden (Werbung, Grief-Server)
            out.append(net.minecraft.text.Text.literal(shown).setStyle(hasLink ? style.withClickEvent(null) : style));
            return java.util.Optional.empty();
        }, net.minecraft.text.Style.EMPTY);
        return out;
    }

    /** Nur der ganze Name: „Leon“ trifft nicht „Leonie“ */
    private static java.util.regex.Pattern ownName(String name) {
        return java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(name) + "(?![A-Za-z0-9_])");
    }


    /**
     * Eat Helper: Farbe für ein Inventarfach oder 0. Kritisch wenig Leben (≤ 3 Herzen): verzauberter Goldapfel,
     * wenig Leben (≤ 6 Herzen): Goldapfel, Hunger: alles Essbare.
     */
    public static int eatHint(net.minecraft.item.ItemStack stack) {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (!on("eathelper") || player == null || stack.isEmpty()) return 0;
        float health = player.getHealth() + player.getAbsorptionAmount();
        if (stack.isOf(net.minecraft.item.Items.ENCHANTED_GOLDEN_APPLE)) return health <= settings.number("eathelper.egapplehp") ? settings.color("eathelper.egapple") : 0;
        if (stack.isOf(net.minecraft.item.Items.GOLDEN_APPLE)) return health <= settings.number("eathelper.gapplehp") ? settings.color("eathelper.gapple") : 0;
        if (player.getHungerManager().getFoodLevel() > settings.number("eathelper.hunger")) return 0;
        float value = foodValue(stack);
        if (value <= 0) return 0;
        if (settings.on("eathelper.best")) {
            // bestes Essen einmal je Tick bestimmen, nicht für jedes Fach neu
            if (bestFoodTick != player.age) {
                bestFoodTick = player.age;
                bestFood = 0;
                for (int slot = 0; slot < 41; slot++) bestFood = Math.max(bestFood, foodValue(player.getInventory().getStack(slot)));
            }
            if (value < bestFood) return 0;
        }
        return settings.color("eathelper.color");
    }

    private static int bestFoodTick = -1;
    private static float bestFood;

    /** Hunger plus Sättigung; 0 = kein Essen oder eines, das schadet */
    private static float foodValue(net.minecraft.item.ItemStack stack) {
        var food = stack.get(net.minecraft.component.DataComponentTypes.FOOD);
        if (food == null || stack.isOf(net.minecraft.item.Items.GOLDEN_APPLE) || stack.isOf(net.minecraft.item.Items.ENCHANTED_GOLDEN_APPLE)
            || stack.isOf(net.minecraft.item.Items.ROTTEN_FLESH) || stack.isOf(net.minecraft.item.Items.POISONOUS_POTATO)
            || stack.isOf(net.minecraft.item.Items.SPIDER_EYE) || stack.isOf(net.minecraft.item.Items.PUFFERFISH) || stack.isOf(net.minecraft.item.Items.CHICKEN)) return 0;
        return food.nutrition() + food.saturation();
    }

    /** Eat Helper hinter einem Fach zeichnen: Füllung, Rahmen, Schein oder Ecken, auf Wunsch pulsierend */
    /** Hinter dem Gegenstand eines Fachs: Eat Helper, sonst Auction Helper (slot, null in der Schnellleiste), sonst Item Color */
    public static void slotMark(net.minecraft.client.gui.DrawContext context, net.minecraft.item.ItemStack stack, net.minecraft.screen.slot.Slot slot, int x, int y) {
        if (stack.isEmpty()) return;
        int eat = eatHint(stack);
        if (eat != 0) {
            eatMark(context, x - 0.5f, y - 0.5f, 17, eat);
            return;
        }
        int lot = slot == null ? 0 : Auction.color(slot), color = lot != 0 ? lot : slot != null && Auction.lots(slot) ? 0 : FtItems.color(stack); // Angebote tragen nur die Auktions-Farben
        if (color == 0) return;
        float pulse = settings.get(lot != 0 ? "auctionhelper.mark" : "itemcolor.mark").equals("mkblink") ? 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 200.0) : 1;
        Ui.round(context, x - 0.5f, y - 0.5f, 17, 17, 3, Ui.alpha(color, 0.4f * pulse));
        Ui.outline(context, x - 0.5f, y - 0.5f, 17, 17, 3, Ui.alpha(color, 0.9f * pulse));
    }

    public static void eatMark(net.minecraft.client.gui.DrawContext context, float x, float y, float size, int color) {
        float pulse = settings.on("eathelper.pulse") ? 0.7f + 0.3f * (float) Math.sin(System.currentTimeMillis() / 260.0) : 1;
        switch (settings.get("eathelper.style")) {
            case "ehframe" -> Ui.outline(context, x, y, size, size, 3, Ui.alpha(color, 0.95f * pulse));
            case "ehglow" -> Hud.glow(context, x + 1, y + 1, size - 2, size - 2, 3, color, 0.75f * pulse);
            case "ehdot" -> Ui.round(context, x + size - 5, y + 1, 4, 4, 2, Ui.alpha(color, pulse));
            default -> {
                Ui.round(context, x, y, size, size, 3, Ui.alpha(color, 0.38f * pulse));
                Ui.outline(context, x, y, size, size, 3, Ui.alpha(color, 0.9f * pulse));
            }
        }
    }

    private static long motionFrame;

    /**
     * Anteil des alten Bildes je Bild, unabhängig von der Bildrate: dieselbe Nachzieh-Zeit bei 30 wie bei 240 FPS.
     * Die Bildzeit wird geglättet, damit einzelne Ruckler die Unschärfe nicht flackern lassen.
     */
    private static final org.joml.Quaternionf motionLast = new org.joml.Quaternionf();
    private static final org.joml.Vector3f motionTurn = new org.joml.Vector3f();
    private static boolean motionSeen;
    private static float motionDt = 1 / 60f;

    /**
     * Motion Blur aus der Kameradrehung: Drehung seit dem letzten Bild, auf 1/60 s umgerechnet (gleich stark bei 30 und 240 FPS)
     * und über ~40 ms geglättet, damit es nicht zuckt. Ohne Drehung läuft der Shader gar nicht.
     */
    /** Drehung seit dem letzten Bild; false, wenn die Kamera ruht und nichts zu verwischen ist */
    private static boolean motionParams(net.minecraft.client.MinecraftClient client) {
        long now = System.nanoTime();
        float raw = motionFrame == 0 ? 1 / 60f : Math.max(1 / 1000f, Math.min(0.1f, (now - motionFrame) / 1e9f));
        motionFrame = now;
        // Bildzeit geglättet: ein einzelnes kurzes Bild (Bildraten-Sprung) blähte die Unschärfe sonst auf das Vielfache auf
        motionDt += (raw - motionDt) * 0.12f;
        org.joml.Quaternionf rotation = new org.joml.Quaternionf(client.gameRenderer.getCamera().getRotation());
        if (!motionSeen) {
            motionLast.set(rotation);
            motionTurn.zero();
            motionDt = 1 / 60f;
            motionSeen = true;
            return false;
        }
        org.joml.Quaternionf delta = new org.joml.Quaternionf(motionLast).conjugate().mul(rotation);
        motionLast.set(rotation);
        if (delta.w < 0) delta.mul(-1); // kürzerer Weg (q und -q sind dieselbe Drehung)
        float sin = (float) Math.sqrt(delta.x * delta.x + delta.y * delta.y + delta.z * delta.z);
        float angle = 2 * (float) Math.atan2(sin, delta.w);
        org.joml.Vector3f turn = new org.joml.Vector3f();
        // Sprung über 30° in einem Bild (Teleport, Respawn, F5): nicht verwischen
        if (sin > 1e-6f && angle < 0.52f) {
            turn.set(delta.x / sin, delta.y / sin, delta.z / sin).mul(angle * (1 / 60f) / motionDt * settings.number("motionblur.strength") / 50f);
        }
        motionTurn.lerp(turn, 1 - (float) Math.exp(-raw / 0.05f)); // weich an und weich aus
        if (!Float.isFinite(motionTurn.x) || !Float.isFinite(motionTurn.y) || !Float.isFinite(motionTurn.z)) motionTurn.zero();
        if (motionTurn.length() < 2e-4f) return false;
        double tan = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2);
        float aspect = client.getWindow().getFramebufferWidth() / (float) Math.max(1, client.getWindow().getFramebufferHeight());
        return MOTION.params(client, signed(motionTurn.x), signed(motionTurn.y), signed(motionTurn.z), PostShader.share(tan / 4), PostShader.share(aspect / 4));
    }

    /** ±0,25 rad auf 16 Bit */
    private static int signed(float radians) {
        return PostShader.share(Math.max(-1, Math.min(1, radians / 0.25f)) * 0.5 + 0.5);
    }

    static WorldFx effects;
    static Friends friends;
    /** Wesen-ID → Umriss-Farbe dieses Ticks (ungerades Rot = Feuer) */
    private static java.util.Map<Integer, Integer> outlines = java.util.Map.of();
    private static NativeParams entityParams;

    /** Sichtprüfung je Wesen: Tick der Prüfung << 1 | sichtbar */
    private static final java.util.Map<Integer, Long> sight = new java.util.HashMap<>();
    private static int sightTick;

    /** canSee ist ein Strahl durch die Welt: je Wesen nur jeden 2. Tick neu prüfen, versetzt nach ID (viele Spieler = weniger Last) */
    static boolean visible(net.minecraft.client.MinecraftClient client, net.minecraft.entity.Entity entity) {
        Long last = sight.get(entity.getId());
        if (last == null || sightTick - (last >> 1) >= 2) {
            last = ((long) sightTick << 1) | (client.player.canSee(entity) ? 1 : 0);
            sight.put(entity.getId(), last);
        }
        return (last & 1) == 1;
    }

    static boolean grouped(net.minecraft.entity.player.PlayerEntity player) {
        return OnlineClient.online != null && OnlineClient.online.groupMember(player.getGameProfile().name()) != null;
    }

    static boolean friend(net.minecraft.entity.player.PlayerEntity player) {
        return friends != null && friends.isFriend(player.getGameProfile().name()) || OnlineClient.close(player);
    }

    /** Pro Tick: welche sichtbaren Wesen leuchten oder brennen; nie durch Wände (canSee) */
    static void tickOutlines(net.minecraft.client.MinecraftClient client) {
        if (client.player == null || client.world == null || settings == null) {
            outlines = java.util.Map.of();
            return;
        }
        java.util.Map<Integer, Integer> next = new java.util.HashMap<>();
        if (++sightTick % 600 == 0) sight.clear(); // alte Einträge entfernter Wesen loswerden
        boolean firstPerson = client.options.getPerspective().isFirstPerson();
        net.minecraft.entity.LivingEntity target = Stats.target();
        if (on("playerglow")) {
            switch ("playerglow".equals(PreviewCam.stage) ? "self" : settings.get("playerglow.scope")) { // Vorschau: am eigenen Spieler
                case "self" -> { if (!firstPerson) next.put(client.player.getId(), glowColor(client.player) & 0xFEFFFF); } // gerades Rot
                case "players" -> {
                    for (var player : client.world.getPlayers()) {
                        if (player == client.player ? !firstPerson : player.squaredDistanceTo(client.player) < 48 * 48 && visible(client, player)) next.put(player.getId(), glowColor(player) & 0xFEFFFF);
                    }
                }
                case "plmobs" -> { // Spieler und Mobs in Sichtweite
                    for (var entity : client.world.getEntities()) {
                        if (!(entity instanceof net.minecraft.entity.LivingEntity living) || entity instanceof net.minecraft.entity.decoration.ArmorStandEntity || !living.isAlive()) continue;
                        if (entity == client.player ? !firstPerson : entity.squaredDistanceTo(client.player) < 48 * 48 && visible(client, entity)) next.put(entity.getId(), glowColor(entity) & 0xFEFFFF);
                    }
                }
                default -> { if (target != null && target != client.player) next.put(target.getId(), glowColor(target) & 0xFEFFFF); } // Ziel: Spieler oder Mob
            }
        }
        net.minecraft.entity.Entity burning = null; // die größte brennende Gestalt im Bild
        if (on("fireaura")) {
            int base = settings.color("fireaura.color"), hit = settings.color("fireaura.hit");
            if ("fireaura".equals(PreviewCam.stage)) { // Vorschau: am eigenen Spieler
                next.put(client.player.getId(), base | 0x010000);
                burning = client.player;
                fireShow = 1;
            } else if (settings.get("fireaura.who").equals("players")) {
                for (var player : client.world.getPlayers()) {
                    if (player != client.player && player.squaredDistanceTo(client.player) < 40 * 40 && visible(client, player)) {
                        next.put(player.getId(), (player == target ? Ui.mix(base, hit, Stats.hitFade()) : base) | 0x010000);
                        if (burning == null || apparent(client, player) > apparent(client, burning)) burning = player;
                    }
                }
                fireShow = 1;
            } else if (settings.get("fireaura.who").equals("target")) {
                var shown = target != null && target != client.player ? target : null;
                // weich ein- und ausblenden, beim Zielwechsel erst aus, dann ein
                long now = System.currentTimeMillis();
                float dt = fireShowAt == 0 ? 0 : Math.min(0.1f, (now - fireShowAt) / 1000f);
                fireShowAt = now;
                if (shown != null && shown != fireTarget && (fireTarget == null || fireFade < 0.05f || !fireTarget.isAlive())) {
                    fireTarget = shown;
                    fireFade = 0;
                }
                boolean wanted = shown != null && shown == fireTarget;
                fireFade += ((wanted ? 1 : 0) - fireFade) * (1 - (float) Math.exp(-dt / (wanted ? 0.18f : 0.25f)));
                if (fireTarget != null && (fireTarget.isRemoved() || !wanted && fireFade < 0.01f)) fireTarget = null;
                fireShow = fireFade * fireFade * (3 - 2 * fireFade);
                if (fireTarget != null) {
                    next.put(fireTarget.getId(), Ui.mix(base, hit, fireTarget == target ? Stats.hitFade() : 0) | 0x010000);
                    burning = fireTarget;
                }
            }
        }
        fireBody = burning;
        // Unsichtbare (Trank, Zuschauer) bekommen nie einen Umriss: sonst verriete er sie
        next.keySet().removeIf(id -> {
            var entity = client.world.getEntityById(id);
            return entity == null || entity.isInvisible() || entity.isSpectator();
        });
        outlines = next;
    }

    /** Feuer-Aura auf dem Ziel: weiches Ein- und Ausblenden (0..1), an den Shader als Deckkraft */
    private static float fireShow = 1, fireFade;
    private static long fireShowAt;
    private static net.minecraft.entity.LivingEntity fireTarget;

    /** Größte brennende Gestalt: ihr Feuer wächst mit ihr im Bild und hängt an ihrer Mitte */
    private static net.minecraft.entity.Entity fireBody, windBody;
    private static float fireHeight, fireX, fireY;
    private static final HandShader.Wind fireWind = new HandShader.Wind();

    /** Höhe im Bild als Anteil der Bildhöhe */
    private static float apparent(net.minecraft.client.MinecraftClient client, net.minecraft.entity.Entity entity) {
        double distance = Math.max(0.5, entity.getLerpedPos(client.getRenderTickCounter().getTickProgress(false)).distanceTo(client.gameRenderer.getCamera().getCameraPos()));
        return (float) Math.min(1, entity.getHeight() * Tags.zoom() / distance);
    }

    private static void placeFire(net.minecraft.client.MinecraftClient client) {
        if (fireBody == null) return;
        fireHeight = apparent(client, fireBody);
        var middle = fireBody.getLerpedPos(client.getRenderTickCounter().getTickProgress(false)).add(0, fireBody.getHeight() / 2, 0);
        float[] at = Tags.screen(middle);
        if (at != null) {
            fireX = at[0];
            fireY = at[1];
        }
        fireWind.move(fireBody.getX() - fireBody.lastX, fireBody.getY() - fireBody.lastY, fireBody.getZ() - fireBody.lastZ,
            client.gameRenderer.getCamera().getYaw(), settings.number("fireaura.sway") / 100f, fireBody != windBody);
        windBody = fireBody;
    }

    /** −2…3 Bildbreiten in 16 Bit */
    private static int wide16(float value) {
        return Math.round(Math.clamp((value + 2) / 5, 0f, 1f) * 65535);
    }

    /** Spieler-Leuchten: Basic (weiß), eigene Farbe, Regenbogen (läuft), Teamfarbe (sonst eigene) */
    private static int glowColor(net.minecraft.entity.Entity entity) {
        return switch (settings.get("playerglow.colormode")) {
            case "basic" -> 0xFFFFFF;
            case "rainbow" -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f + entity.getId() * 0.13f, 0.75f, 1f) & 0xFFFFFF;
            case "team" -> entity.getTeamColorValue() != 0xFFFFFF ? entity.getTeamColorValue() : settings.color("playerglow.color");
            default -> settings.color("playerglow.color");
        };
    }

    /** 0 = kein eigener Umriss */
    public static int outlineColor(net.minecraft.entity.Entity entity) {
        Integer color = outlines.get(entity.getId());
        if (color == null) return 0;
        // Entfernung in die untersten Bits (siehe body.glsl): der Shader blendet damit alles aus, was hinter einer Wand liegt
        var camera = net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera();
        var look = net.minecraft.util.math.Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        double ahead = Math.max(0.5, entity.getBoundingBox().getCenter().subtract(camera.getCameraPos()).dotProduct(look));
        int steps = (int) Math.max(0, Math.min(63, Math.round(Math.log(ahead / 0.5) / Math.log(2) / 7 * 63)));
        return 0xFF000000 | color & 0xFDF8F8 | 0x020000 | (steps >> 3) << 8 | steps & 7;
    }

    /** Die Werte-Textur muss existieren, bevor das Spiel den Umriss-Shader lädt (sonst Absturz beim Laden) */
    public static void ensureEntityParams(net.minecraft.client.MinecraftClient client) {
        if (entityParams == null) entityParams = new NativeParams(client, "entityfx");
    }

    /** Werte für entity_fx.fsh: Breite, Weichheit, Helligkeit; Flammenhöhe, Stärke; Uhr */
    static void entityParams(net.minecraft.client.MinecraftClient client) {
        if (outlines.isEmpty()) return;
        ensureEntityParams(client);
        placeFire(client);
        int x = wide16(fireX), y = wide16(fireY), high = Math.round(fireHeight * 65535);
        boolean glow = on("playerglow") && settings.get("playerglow.style").equals("glow");
        entityParams.set(
            (PostShader.byteOf(settings.number("playerglow.width") / 20f) << 16) | (PostShader.byteOf(settings.number("playerglow.softness") / 100f) << 8)
                | PostShader.byteOf(settings.number("playerglow.brightness") / 100f),
            (PostShader.byteOf(settings.number("fireaura.size") / 200f) << 16) | (PostShader.byteOf(settings.number("fireaura.intensity") / 100f) << 8)
                | high >> 8,
            PostShader.clock(),
            (glow ? 0xFF0000 : 0) | HandShader.fireStyle(settings) << 8 | PostShader.byteOf(far(client)),
            settings.color("fireaura.color2"),
            rgb(fireShow, settings.number("fireaura.height") / 100f, settings.number("fireaura.speed") / 100f),
            x << 8 | y >> 8,
            (y & 255) << 16 | HandShader.packedWind(fireWind.rootX, fireWind.rootY) >> 8,
            HandShader.packedWind(fireWind.tipX, fireWind.tipY) | PostShader.byteOf(fireWind.pace),
            high & 255,
            settings.color("fireaura.color"));
    }

    /** Nur die eigenen Effekte zeigen: Spiel-Partikel weglassen, die WhiteVisuals ersetzt */
    public static boolean hideParticle(net.minecraft.particle.ParticleType<?> type) {
        if (settings == null) return false;
        if ((type == net.minecraft.particle.ParticleTypes.EXPLOSION || type == net.minecraft.particle.ParticleTypes.EXPLOSION_EMITTER)
            && on("rendertweaks") && settings.on("rendertweaks.explosions")) return true;
        if (type == net.minecraft.particle.ParticleTypes.TOTEM_OF_UNDYING && on("totempop") && settings.on("totempop.burst")) return true;
        return (type == net.minecraft.particle.ParticleTypes.CRIT || type == net.minecraft.particle.ParticleTypes.ENCHANTED_HIT) && on("particles");
    }

    /** Spitzname eines Freundes in seiner Farbe, sonst null */
    public static net.minecraft.text.Text friendName(net.minecraft.entity.player.PlayerEntity player) {
        if (!on("friends") || friends == null) return null;
        String name = player.getGameProfile().name();
        if (!friends.isFriend(name)) return null;
        String nick = friends.nick(name);
        return net.minecraft.text.Text.literal("★ " + (nick == null ? name : nick)).withColor(settings.color("friends.color"));
    }
    static Waypoints waypoints;

    /** Kleiner Totem: Anteil der normalen Größe des aufpoppenden Totems, 1 = unverändert */
    public static float totemScale() {
        return on("totempop") && settings.on("totempop.small") ? settings.number("totempop.size") / 100f : 1f;
    }

    /** Dauer der Totem-Animation in ms (Tempo-Regler 50–200 %) */
    private static float totemLength() {
        return 1300f * 100f / settings.number("totempop.speed");
    }

    /** Wie lange der Totem vor dem Bild bleibt, in ms (Spiel: 2000); länger nur mit eingeschalteter Animation */
    public static int totemDuration() {
        return totemAnim() ? Math.round(20 * settings.number("totempop.stay")) : 2000;
    }

    private static boolean totemAnim() {
        return on("totempop") && settings.on("totempop.anim");
    }

    /**
     * Neigung des Totems in Grad, ms nach dem Pop: in 35 % der Zeit mit Schwung (easeOutBack) nach rechts,
     * dann weich (easeInOutQuad) zurück, mit einem kleinen Nachfedern; danach 0.
     */
    public static float totemTilt(long ms) {
        if (!totemAnim()) return 0;
        float t = (ms - 0.2f * totemDuration()) / totemLength(); // beginnt, wenn der Totem den Bildschirm füllt
        if (t <= 0 || t >= 1) return 0;
        float max = settings.number("totempop.tilt");
        if (t < 0.35f) return max * easeOutBack(t / 0.35f);
        float u = (t - 0.35f) / 0.65f;
        float back = 1 - easeInOutQuad(u);
        return max * (back - 0.12f * (float) Math.sin(u * Math.PI) * u); // kurz über die Mitte hinaus, dann ruhig
    }

    /** Zwinkern, solange der Totem groß vor dem Bild steht; endet, sobald er wegfliegt (Spiel: 40 Ticks, Abflug ab etwa Tick 30) */
    public static boolean totemWink(long ms) {
        // Eigenes Totem-Design: kein Zwinker-Modell, das wäre das normale Totem mitten in der Animation
        if (on("totemskin")) return false;
        return totemAnim() && ms >= 0.23f * totemDuration() && ms < 0.73f * totemDuration();
    }

    static float easeOutBack(float x) {
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    static float easeInOutQuad(float x) {
        return x < 0.5f ? 2 * x * x : 1 - (float) Math.pow(-2 * x + 2, 2) / 2;
    }

    /** Von der Netzwerk-Meldung „Totem ausgelöst“ (Status 35) für ein Wesen */
    public static void totemPop(net.minecraft.entity.Entity entity) {
        popCounts.merge(entity.getUuid(), 1, Integer::sum);
        if (effects != null && on("totempop") && settings.on("totempop.burst")) effects.totem(entity);
        if (effects != null && entity != net.minecraft.client.MinecraftClient.getInstance().player && entity instanceof net.minecraft.entity.LivingEntity living) effects.killTotem(living);
        if (effects != null) effects.particleTotem(entity);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (entity == client.player && on("totempop")) {
            if (settings.on("totempop.flash")) popFlash = System.currentTimeMillis();
        }
    }

    /** Block abgebaut (vom Spieler, bestätigt): Effekt an der Stelle */
    public static void blockBroken(net.minecraft.util.math.BlockPos pos) {
        Stats.blockBroken();
        if (effects != null && on("blockfx") && settings.on("blockfx.break")) effects.blockBurst(pos, true);
    }

    /* ---------- Trajectory-Details (vom WorldFx berechnet, im HUD angezeigt) ---------- */
    public static double trajectoryDistance = -1, trajectorySeconds;

    // leer statt ItemStack.EMPTY: so lädt Visuals auch ohne Minecraft (SelfCheck)
    private static final net.minecraft.item.ItemStack[] swapItem = new net.minecraft.item.ItemStack[2];
    private static final long[] swapAt = new long[2];

    public static boolean itemSwap() {
        return on("itemswap");
    }

    /** Item Swap: 0 direkt nach einem Wechsel des Gegenstands, steigt weich auf 1 (Dauer 220 ms / Tempo) */
    public static float swapProgress(boolean main, net.minecraft.item.ItemStack stack) {
        if (!on("itemswap")) return 1;
        int i = main ? 0 : 1;
        long now = System.currentTimeMillis();
        if (swapItem[i] == null || !net.minecraft.item.ItemStack.areItemsEqual(stack, swapItem[i])) {
            swapItem[i] = stack.copy();
            swapAt[i] = now;
        }
        float length = 220f * 100f / settings.number("itemswap.speed");
        return Math.min(1, (now - swapAt[i]) / length);
    }

    /**
     * Eigene Lage und Größe der Hände (Hold My Items): seitlich, Höhe, Abstand, Neigung, Größe. side = 1 rechts, -1 links.
     */
    public static void handPose(net.minecraft.client.util.math.MatrixStack matrices, float side) {
        matrices.translate(side * value("holdmyitems.x") / 400f, value("holdmyitems.height") / 400f, value("holdmyitems.z") / 400f);
        // um die Hand drehen und vergrößern: um das Auge gestreckt sähe alles gleich groß aus
        float px = side * 0.56f, py = -0.52f, pz = -0.72f, size = value("holdmyitems.size") / 100f;
        matrices.translate(px, py, pz);
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(side * value("holdmyitems.tilt")));
        matrices.scale(size, size, size);
        matrices.translate(-px, -py, -pz);
    }

    /** Hold My Items geladen, aber nicht gewünscht: seine Hand-Darstellung wird übersprungen (HmiSwitchMixin) */
    public static boolean hmiOff() {
        return settings != null && HoldMyItems.installed() && !HoldMyItems.wanted(settings);
    }

    /** Shulker-Vorschau: mit Shift über einer Box im Inventar; true = gezeichnet, normaler Tooltip entfällt */
    public static boolean shulkerPreview(net.minecraft.client.gui.DrawContext context, net.minecraft.item.ItemStack stack, int mouseX, int mouseY) {
        if (!on("shulker") || stack.isEmpty()) return false;
        var container = stack.get(net.minecraft.component.DataComponentTypes.CONTAINER);
        if (container == null) return false;
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (settings.on("shulker.needshift") && !Keys.down(Math.round(settings.number("shulker.hold")))) return false;
        java.util.List<net.minecraft.item.ItemStack> items = new java.util.ArrayList<>();
        container.stream().forEach(items::add);
        int columns = 9, rows = Math.max(3, (items.size() + 8) / 9), cell = 18, pad = 7, head = 14;
        int w = columns * cell + pad * 2, h = rows * cell + pad * 2 + head;
        int x = Math.min(mouseX + 12, context.getScaledWindowWidth() - w - 4), y = Math.max(4, Math.min(mouseY - 12, context.getScaledWindowHeight() - h - 4));
        context.createNewRootLayer(); // über dem Inventar
        Ui.light = Ui.lightOn();
        Ui.round(context, x, y, w, h, 8, 0xE60E0E12); // dunkler Grund, damit das Inventar nicht durchscheint
        Ui.card(context, x, y, w, h, 8, 0xFFFFFF, 0.96f);
        Ui.bold(context, stack.getName().getString(), x + pad, y + 5, 0xFFFFFFFF);
        for (int i = 0; i < columns * rows; i++) {
            int sx = x + pad + (i % columns) * cell, sy = y + pad + head + (i / columns) * cell;
            Ui.round(context, sx, sy, 16, 16, 3, 0x14FFFFFF);
            if (i < items.size() && !items.get(i).isEmpty()) {
                context.drawItem(items.get(i), sx, sy);
                context.drawStackOverlay(client.textRenderer, items.get(i), sx, sy);
            }
        }
        Ui.light = false;
        return true;
    }

    public static void duelChat(String line) {
        AutoDuel.chat(line);
    }

    /** Für den Spieltest: Auto Duel und OffHand Swap ohne ReallyWorld */
    public static void testDuel() {
        AutoDuel.testMenu();
    }

    public static boolean mainMenu() {
        return on("mainmenu");
    }

    /** Anteil der Originalgröße für Gegenstände in der Ego-Ansicht */
    /** Höchste Bildrate in offenen Menüs, 0 = keine eigene Grenze */
    public static int menuFps() {
        if (settings == null || net.minecraft.client.MinecraftClient.getInstance().currentScreen == null) return 0;
        int limit = Math.round(settings.number("design.menufps"));
        return limit == 0 ? 0 : Math.max(30, limit);
    }

    public static float itemScale() {
        return on("miniitems") ? settings.number("miniitems.size") / 100f : 1f;
    }

    /** So weit rückt das Feuer auf dem Bildschirm nach unten */
    public static float fireOffset() {
        return on("lowfire") ? settings.number("lowfire.offset") / 100f * 0.6f : 0f;
    }

    private static float zoom = 1, zoomGoal = 1, scrolled = -1;
    private static long zoomFrame;

    /** Pro Tick: nur das Ziel; geglättet wird pro Bild in fov(), sonst springt das Sichtfeld 20-mal pro Sekunde */
    private static Boolean cinematicBefore;

    static void zoom(boolean held) {
        var options = net.minecraft.client.MinecraftClient.getInstance().options;
        boolean cinematic = held && on("zoom") && settings.on("zoom.cinematic");
        if (cinematic && cinematicBefore == null) {
            cinematicBefore = options.smoothCameraEnabled;
            options.smoothCameraEnabled = true;
        } else if (!cinematic && cinematicBefore != null) {
            options.smoothCameraEnabled = cinematicBefore;
            cinematicBefore = null;
        }
        if (!held || !on("zoom")) scrolled = -1; // Mausrad-Stufe gilt nur bis zum Loslassen
        zoomGoal = held && on("zoom") ? (scrolled > 0 ? scrolled : settings.number("zoom.level")) : 1;
    }

    /** Mausrad während des Zooms: Stufe ändern statt Schnellleiste wechseln */
    public static boolean scrollZoom(double amount) {
        if (FreeLook.scroll(amount)) return true;
        if (zoomGoal <= 1 || amount == 0 || !settings.on("zoom.scroll")) return false;
        scrolled = Math.max(1.5f, Math.min(40f, zoomGoal * (amount > 0 ? 1.18f : 1 / 1.18f)));
        zoomGoal = scrolled;
        return true;
    }

    public static float fov(float fov) {
        long now = System.nanoTime();
        float seconds = zoomFrame == 0 ? 0 : Math.min(0.1f, (now - zoomFrame) / 1e9f);
        zoomFrame = now;
        zoom += (zoomGoal - zoom) * (1 - (float) Math.exp(-seconds * 14)); // gleich weich bei 30 und 300 FPS
        if (Math.abs(zoomGoal - zoom) < 0.002f) zoom = zoomGoal;
        return fov / zoom;
    }

    /** Mausempfindlichkeit beim Zoomen: je näher, desto ruhiger */
    public static double lookFactor() {
        return settings != null && on("zoom") && settings.on("zoom.sensitivity") ? 1 / zoom : 1;
    }

    /** Breitenfaktor der Welt-Projektion für Aspect Ratio */
    public static float stretch() {
        if (!on("aspect")) return 1;
        var window = net.minecraft.client.MinecraftClient.getInstance().getWindow();
        float screen = window.getFramebufferWidth() / (float) Math.max(1, window.getFramebufferHeight());
        float target = switch (settings.get("aspect.ratio")) {
            case "r54" -> 5f / 4;
            case "r1610" -> 16f / 10;
            case "r11" -> 1f;
            default -> 4f / 3;
        };
        return screen / target;
    }

    public static boolean noHurtCam() {
        return on("rendertweaks") && settings.on("rendertweaks.hurtcam");
    }

    public static boolean noFire() {
        return on("rendertweaks") && settings.on("rendertweaks.fire");
    }

    /** No Overlay: einzelne Bildschirm-Überlagerungen (spyglass, portal, nausea, powdersnow) */
    public static boolean noOverlay(String which) {
        return on("nooverlay") && settings.on("nooverlay." + which);
    }

    /** Stärke des Wackelns bei Schaden: 1 = wie im Spiel, 0 = gar nicht */
    public static float hurtStrength() {
        if (noHurtCam()) return 0;
        return on("nohurtcam") ? settings.number("nohurtcam.strength") / 100f : 1;
    }

    /** Equip-Glättung: weicher Verlauf beim Hoch- und Runterfahren der Hand (gleiche Dauer, sanfte Enden) */
    public static float equip(float progress) {
        if (!on("equipsmooth")) return progress;
        float x = Math.max(0, Math.min(1, progress));
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    /* ---------- Namensschilder ---------- */

    public static boolean holdsTotem(net.minecraft.entity.LivingEntity entity) {
        return entity.getMainHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING) || entity.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING);
    }

    /* ---------- Totem-Pops zählen, Bildschirm-Aufleuchten ---------- */

    private static final java.util.Map<java.util.UUID, Integer> popCounts = new java.util.HashMap<>();
    public static long popFlash;

    /** Gezählte Totem-Pops eines Wesens seit dem Betreten der Welt (nach dem Tod wieder 0) */
    public static int pops(net.minecraft.entity.Entity entity) {
        return popCounts.getOrDefault(entity.getUuid(), 0);
    }

    static void forgetPops(net.minecraft.entity.Entity entity) {
        popCounts.remove(entity.getUuid());
    }

    static void clearPops() {
        popCounts.clear();
    }

    public static boolean selfNametag() {
        return on("selfnametag");
    }

    /** Removals: dieses Element (nooverlay.<name>) wird nicht gezeigt */
    public static boolean removed(String name) {
        return on("nooverlay") && settings.on("nooverlay." + name);
    }

    /** Stufe der Optimierung: 0 aus, 1 niedrig, 2 mittel, 3 ultra */
    public static int optimizeLevel() {
        if (!on("optimizations")) return 0;
        return switch (settings.get("optimizations.mode")) {
            case "medium" -> 2;
            case "ultra" -> 3;
            default -> 1;
        };
    }

    private static int particleCounter;

    /** Spiel-Partikel ausdünnen: Mittel jedes zweite, Ultra drei von vier weglassen; Removals „Abbau-Partikel“ läuft getrennt */
    public static boolean dropParticle() {
        int level = optimizeLevel();
        if (level < 2) return false;
        return ++particleCounter % (level == 3 ? 4 : 2) != 0;
    }

    /** 0 = aus; sonst Sichtweite für Wesen außer Spielern */
    public static float entityDistance() {
        return on("optimizations") ? settings.number("optimizations.distance") * (optimizeLevel() == 3 ? 0.6f : 1) : 0;
    }

    /** Optimierung: so viele Chunks höchstens zeichnen; 0 = aus */
    public static int viewLimit() {
        return on("optimizations") ? Math.round(settings.number("optimizations.optview")) : 0;
    }

    /** Optimierung: Bild-Effekte ab dieser Stufe weglassen */
    private static boolean savesFx(int level) {
        return settings.on("optimizations.optfx") && optimizeLevel() >= level;
    }

    static boolean occlusion() {
        return on("optimizations") && settings.on("optimizations.optcull");
    }

    public static float soundFactor(String path) {
        if (!on("sounds")) return 1;
        if (path.contains("explode") || path.contains("explosion")) return settings.number("sounds.explosions") / 100f;
        if (path.contains(".attack.") || path.endsWith(".hurt")) return settings.number("sounds.hits") / 100f;
        if (path.endsWith(".step")) return settings.number("sounds.steps") / 100f;
        return 1;
    }

    private static final java.time.format.DateTimeFormatter CHAT_TIME = java.time.format.DateTimeFormatter.ofPattern("HH:mm"),
        CHAT_SECONDS = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss");
    /** Werbung: Einladungen und fremde Server-Adressen */
    private static final java.util.regex.Pattern AD = java.util.regex.Pattern.compile("(?i)(discord\\.gg/|t\\.me/|\\b(?:play|mc)\\.[a-z0-9-]+\\.[a-z]{2,}\\b)");

    /** Chat Helper: diese Zeile ist Werbung eines Spielers und bleibt weg (Systemzeilen ohne Namen davor bleiben) */
    public static boolean chatAd(String raw) {
        return on("chathelper") && settings.on("chathelper.noads") && AD.matcher(raw).find() && raw.matches("(?s)\\s*(<[^>]+>|[^:»›>]{1,60}[:»›>]).*");
    }

    /** Steht der Name als ganzes Wort in der Nachricht (nicht als ihr Absender)? */
    static boolean mentions(String raw, String name) {
        int at = Math.max(raw.indexOf('>'), Math.max(raw.indexOf(": "), Math.max(raw.indexOf('»'), raw.indexOf('›'))));
        return java.util.regex.Pattern.compile("(?i)(?<![\\p{L}\\p{N}_])" + java.util.regex.Pattern.quote(name) + "(?![\\p{L}\\p{N}_])").matcher(raw.substring(at + 1)).find() && at >= 0;
    }

    public static boolean chatOption(String option) {
        return on("chathelper") && settings.on("chathelper." + option);
    }

    public static net.minecraft.text.Text chatLine(net.minecraft.text.Text message, String raw) {
        if (!on("chathelper")) return message;
        var line = net.minecraft.text.Text.empty(); // eigene Teile, damit die Farbe der Uhrzeit nicht auf die Nachricht übergeht
        if (settings.on("chathelper.stamp"))
            line.append(net.minecraft.text.Text.literal(java.time.LocalTime.now().format(settings.on("chathelper.seconds") ? CHAT_SECONDS : CHAT_TIME) + "  ").withColor(settings.color("chathelper.stampcolor")));
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (settings.on("chathelper.mention") && client.player != null && mentions(raw, client.player.getGameProfile().name())) {
            line.append(net.minecraft.text.Text.literal("▌ ").withColor(settings.color("chathelper.mentioncolor")));
        }
        return line.append(message);
    }

    private static int hitColor = 0xFF0000;
    private static final it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap HIT_AT = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
    private static final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap HURT_BEFORE = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();

    public static boolean hitFadeOn() {
        return on("hitcolor");
    }

    /** Stärke der Treffer-Farbe 0..1: schnell rein (12 %), dann weich aus über hitcolor.duration */
    public static float hitFade(net.minecraft.entity.LivingEntity entity) {
        if (!on("hitcolor")) return entity.hurtTime > 0 || entity.deathTime > 0 ? 1 : 0;
        long now = System.currentTimeMillis();
        int id = entity.getId(), before = HURT_BEFORE.getOrDefault(id, 0);
        HURT_BEFORE.put(id, entity.hurtTime);
        if (entity.hurtTime > before) HIT_AT.put(id, now); // neuer Treffer
        if (entity.deathTime > 0) return 1;
        long at = HIT_AT.getOrDefault(id, 0L);
        if (at == 0) return 0;
        float k = (now - at) / Math.max(1f, settings.number("hitcolor.duration"));
        if (k >= 1) {
            HIT_AT.remove(id);
            if (HIT_AT.isEmpty()) HURT_BEFORE.clear(); // nichts mehr zu tun: Speicher klein halten
            return 0;
        }
        if (k < 0.12f) {
            float r = 1 - k / 0.12f;
            return 1 - r * r * r;
        }
        return (float) (0.5 + 0.5 * Math.cos(Math.PI * (k - 0.12f) / 0.88f));
    }

    /** Hit Color: färbt die Schadens-Tönung neu, sobald sich die Farbe ändert */
    static void hitColor(net.minecraft.client.MinecraftClient client) {
        int color = on("hitcolor") ? settings.color("hitcolor.color") : 0xFF0000;
        // Stil: fest, Puls (wechselt weich zur zweiten Farbe) oder Brennen (flackert zwischen Glut-Tönen)
        if (on("hitcolor")) {
            double t = System.currentTimeMillis() / 1000.0;
            switch (settings.get("hitcolor.style")) {
                case "pulse" -> color = Ui.mix(color, settings.color("hitcolor.color2"), (float) (0.5 + 0.5 * Math.sin(t * 8)));
                case "burn" -> color = Ui.mix(0xFF3A10, 0xFFC040, (float) (0.5 + 0.5 * Math.sin(t * 23) * Math.sin(t * 7.3)));
                default -> { }
            }
        }
        if (on("wardenflash") && Stats.target() != null && Stats.target().hurtTime > 0) // alle Mobs, Tiere und Spieler, nicht nur der Wärter
            color = settings.color("wardenflash.color");
        int alpha = on("hitcolor") ? Math.round(settings.number("hitcolor.strength") / 100f * 0xB2) : 0xB2;
        int wanted = (alpha << 24) | color;
        if (wanted == hitColor) return;
        hitColor = wanted;
        var texture = ((de.whitevisuals.mixin.OverlayTextureAccessor) client.gameRenderer.getOverlayTexture()).whitevisuals$texture();
        // mit Treffer-Farbe: 8 Stufen (Zeile 0 schwach … 7 voll) für den weichen Übergang; sonst wie im Spiel eine Farbe
        for (int y = 0; y < 8; y++) {
            int row = on("hitcolor") ? (Math.round((alpha * (y + 1)) / 8f) << 24) | color : wanted;
            for (int x = 0; x < 16; x++) texture.getImage().setColorArgb(x, y, row);
        }
        texture.upload();
    }

    public static boolean replaceCrosshair() {
        return on("crosshair");
    }

    private static final PostShader HEAT = new PostShader("heat");
    private static final PostShader SEASON = new PostShader("season");
    private static float heat, heatGoal;
    private static int heatTimer;

    /** Pro Tick: Nähe zur Lava (alle 10 Ticks gesucht), weich nachgeführt */
    static void heat(net.minecraft.client.MinecraftClient client) {
        if (!on("heathaze") || client.player == null || client.world == null) {
            heat = heatGoal = 0;
            return;
        }
        if (--heatTimer <= 0) {
            heatTimer = 10;
            int radius = Math.round(settings.number("heathaze.range"));
            net.minecraft.util.math.Vec3d eye = client.player.getEyePos();
            double nearest = Double.MAX_VALUE;
            int found = 0, most = Math.round(settings.number("heathaze.maxsources"));
            for (net.minecraft.util.math.BlockPos pos : net.minecraft.util.math.BlockPos.iterate(client.player.getBlockPos().add(-radius, -radius, -radius),
                    client.player.getBlockPos().add(radius, radius, radius))) {
                if (found >= most) break; // genug Quellen gefunden: nicht weiter suchen
                if (heatSource(client.world, pos)) {
                    found++;
                    nearest = Math.min(nearest, net.minecraft.util.math.Vec3d.ofCenter(pos).squaredDistanceTo(eye));
                }
            }
            // Wurzel: schon in mittlerer Entfernung deutlich spürbar
            heatGoal = nearest == Double.MAX_VALUE ? 0 : (float) Math.sqrt(Math.max(0, 1 - Math.sqrt(nearest) / (radius + 1)));
        }
        heat += (heatGoal - heat) * 0.12f;
    }

    /** Wärmequelle für das Hitzeflimmern: Lava, Feuer und Lagerfeuer, Magma und brennende Öfen (je schaltbar) */
    private static boolean heatSource(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        if (settings.on("heathaze.lava") && world.getFluidState(pos).isIn(net.minecraft.registry.tag.FluidTags.LAVA)) return true;
        var state = world.getBlockState(pos);
        if (settings.on("heathaze.fire") && (state.isIn(net.minecraft.registry.tag.BlockTags.FIRE)
            || state.isIn(net.minecraft.registry.tag.BlockTags.CAMPFIRES) && state.get(net.minecraft.block.CampfireBlock.LIT))) return true;
        return settings.on("heathaze.magma") && (state.isOf(net.minecraft.block.Blocks.MAGMA_BLOCK)
            || state.contains(net.minecraft.block.AbstractFurnaceBlock.LIT) && state.get(net.minecraft.block.AbstractFurnaceBlock.LIT));
    }

    /** Bildlook über der fertigen Welt (Modul „Shader“) */
    public static void afterWorld(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        if (client.world == null) return;
        ScreenFx.render(settings, client, pool);
        // Himmel: ganze Welt in eine Farbe tönen (sky.worldtint), vor Jahreszeit und Bildlook
        if (on("sky") && settings.number("sky.worldtintstrength") > 0) {
            int tint = Ui.mix(0xFFFFFF, settings.color("sky.worldtint"), settings.number("sky.worldtintstrength") / 100f);
            WORLDTINT.render(client, pool, tint, PostShader.byteOf(0.4167f) << 16); // Kontrast unverändert
        }
        // Wenig Leben: die Welt färbt sich rot, je weniger Leben desto stärker (lowhp.tint)
        if (on("lowhp") && settings.on("lowhp.tint") && client.player != null && !client.player.isCreative()) {
            float limit = settings.number("lowhp.threshold") * 2, health = client.player.getHealth();
            if (health < limit) {
                float danger = 1 - health / limit;
                LOWTINT.render(client, pool, Ui.mix(0xFFFFFF, settings.color("lowhp.color"), 0.25f + 0.6f * danger), PostShader.byteOf(0.45f) << 16);
            }
        }
        boolean seasons = !season().equals("off"), summer = season().equals("summer");
        boolean haze = on("heathaze") && heat > 0.01f && !savesFx(3), blur = on("motionblur") && !savesFx(2), motion = blur && motionParams(client);
        if (!blur) motionSeen = false; // beim Wiedereinschalten nicht die ganze Drehung seit dem Ausschalten verwischen
        int grade = gradeSetup();
        // Jahreszeit direkt vor dem Bildlook: beide in einer Kette (ein Rückkopieren ins Bild weniger), Ergebnis gleich
        boolean colorgrade = on("colorgrade") || on("betterminecraft");
        if (seasons && grade >= 0 && !summer && !haze && !motion && !colorgrade && seasonParams(client) && GRADE.params(client, grade, PostShader.clock())
            && SEASON_GRADE.run(client, pool)) return;
        if (seasons && seasonParams(client)) {
            SEASON.run(client, pool);
            if (summer) HEAT.render(client, pool, (PostShader.byteOf(0.12f) << 16) | (PostShader.byteOf(0.5f) << 8) | PostShader.byteOf(1f), PostShader.clock());
        }
        if (haze) {
            HEAT.render(client, pool, (PostShader.byteOf(heat * settings.number("heathaze.strength") / 100f) << 16)
                | (PostShader.byteOf(settings.number("heathaze.speed") / 200f) << 8) | PostShader.byteOf(settings.number("heathaze.height") / 100f), PostShader.clock());
        }
        if (motion) MOTION.run(client, pool);
        boolean bloom = on("bloom") && !savesFx(3);
        int[] look = {rgb(half("exposure"), half("contrast"), half("saturation")), rgb(half("vibrance"), half("gamma"), half("temperature")),
            rgb(half("tint"), extra("sharpness"), extra("vignette")), colorgrade ? rgb(on("colorgrade") ? settings.number("colorgrade.strength") / 100f : 1, 0, 0) : 0};
        int shine = bloom ? rgb(settings.number("bloom.strength") / 100f, settings.number("bloom.bloomfrom") / 100f, settings.number("bloom.radius") / 100f) : 0;
        // Farbkorrektur, Bloom und Bildlook in einer Kette: zwei volle Durchgänge statt sechs, jeder einzelne kostet bei großem Fenster viel
        if (bloom && (colorgrade || grade >= 0) && COLORGRADE.params(client, look) && BLOOM.params(client, shine)
            && (grade < 0 ? LOOKS.run(client, pool) : GRADE.params(client, grade, PostShader.clock()) && LOOKS_GRADE.run(client, pool))) grade = -1;
        else {
            if (colorgrade) COLORGRADE.render(client, pool, look);
            if (bloom) BLOOM.render(client, pool, shine);
            if (grade >= 0) GRADE.render(client, pool, grade, PostShader.clock());
        }
        if (on("hiteffect") && lensAt != null) hitLens(client, pool);
        if (heatAt != null && System.currentTimeMillis() - heatSeen < 150 && heatStrength > 0.01f) targetHeat(client, pool);
    }

    private static final PostShader HITLENS = new PostShader("hitlens");
    private static net.minecraft.util.math.Vec3d lensAt;
    private static long lensBorn;
    private static int lensColor;

    /** Treffer-Effekt „Shader“: Stelle und Farbe für den Bildschirm-Effekt merken */
    static void lensHit(net.minecraft.util.math.Vec3d at, int color) {
        lensAt = at;
        lensBorn = System.currentTimeMillis();
        lensColor = color;
    }

    private static final PostShader JUMPWAVE = new PostShader("jumpwave");

    /** Sprungkreis „Shader-Welle“: Ort, Fortschritt 0..1, Reichweite in Blöcken; WorldFx meldet die Wellen jedes Bild neu */
    record JumpWave(net.minecraft.util.math.Vec3d at, float phase, float reach, int color) {}
    static final java.util.List<JumpWave> jumpWaves = new java.util.ArrayList<>();

    private static void jumpWave(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool, JumpWave wave) {
        var camera = client.gameRenderer.getCamera();
        net.minecraft.util.math.Vec3d d = wave.at.subtract(camera.getCameraPos());
        if (d.lengthSquared() > 32 * 32) return;
        org.joml.Vector3f v = new org.joml.Vector3f((float) d.x, (float) d.y, (float) d.z);
        new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(v);
        float aspect = (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        JUMPWAVE.render(client, pool, PostShader.share((v.x + 32) / 64), PostShader.share((v.y + 32) / 64), PostShader.share((v.z + 32) / 64),
            PostShader.share(wave.phase), rgb(far(client), tanHalfFov(client) / 2, aspect / 4), rgb(wave.reach / 64, HandShader.irisPack() ? 1 : 0, 0), wave.color);
    }

    private static final PostShader TARGETHEAT = new PostShader("targetheat");
    private static net.minecraft.util.math.Vec3d heatAt;
    private static double heatRadius;
    private static float heatStrength;
    private static long heatSeen;

    /** Zieleffekt meldet jedes Bild: hier flimmert die Luft wie über Lava (Radius in Blöcken) */
    static void heatAt(net.minecraft.util.math.Vec3d at, double radius, float strength) {
        heatAt = at;
        heatRadius = radius;
        heatStrength = strength;
        heatSeen = System.currentTimeMillis();
    }

    private static void targetHeat(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        var camera = client.gameRenderer.getCamera();
        net.minecraft.util.math.Vec3d d = heatAt.subtract(camera.getCameraPos());
        org.joml.Vector3f v = new org.joml.Vector3f((float) d.x, (float) d.y, (float) d.z);
        new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(v);
        if (v.z > -0.3f) return; // hinter der Kamera
        float tan = tanHalfFov(client), aspect = (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        float sx = v.x / (-v.z * tan * aspect) * 0.5f + 0.5f, sy = v.y / (-v.z * tan) * 0.5f + 0.5f;
        float radius = (float) (heatRadius / (-v.z * tan) * 0.5); // Anteil der Bildhöhe
        if (sx < -radius || sx > 1 + radius || sy < -radius || sy > 1 + radius) return;
        TARGETHEAT.render(client, pool, PostShader.share(Math.max(0, Math.min(1, sx))), PostShader.share(Math.max(0, Math.min(1, sy))),
            rgb(heatStrength, Math.min(1, radius), aspect / 4), PostShader.clock());
    }

    private static void hitLens(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        long duration = Math.round(settings.number("hiteffect.shaderduration"));
        float k = (System.currentTimeMillis() - lensBorn) / (float) duration;
        if (k >= 1) {
            lensAt = null;
            return;
        }
        var camera = client.gameRenderer.getCamera();
        net.minecraft.util.math.Vec3d d = lensAt.subtract(camera.getCameraPos());
        org.joml.Vector3f v = new org.joml.Vector3f((float) d.x, (float) d.y, (float) d.z);
        new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(v);
        if (v.z > -0.2f) return; // hinter der Kamera
        float tan = tanHalfFov(client), aspect = (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        float sx = v.x / (-v.z * tan * aspect) * 0.5f + 0.5f, sy = v.y / (-v.z * tan) * 0.5f + 0.5f;
        int style = switch (settings.get("hiteffect.shaderstyle")) {
            case "liquid" -> 1;
            case "lens" -> 2;
            default -> 0;
        };
        HITLENS.render(client, pool, PostShader.share(Math.max(0, Math.min(1, sx))), PostShader.share(Math.max(0, Math.min(1, sy))),
            rgb(k, settings.number("hiteffect.shaderradius") / 100f, settings.number("hiteffect.wavestrength") / 100f), lensColor,
            rgb(style / 255f, settings.on("hiteffect.glow") ? 1 : 0, aspect / 4), rgb(settings.number("hiteffect.rim") / 100f, 0, 0));
    }

    private static final PostShader WORLDTINT = new PostShader("worldtint"), LOWTINT = new PostShader("lowtint");
    private static final PostShader COLORGRADE = new PostShader("colorgrade"), BLOOM = new PostShader("bloom"), LOOKS = new PostShader("looks"), LOOKS_GRADE = new PostShader("looks_grade"), FOGGLOW = new PostShader("fogglow"), FOGBLUR = new PostShader("fogblur"),
        ATMOSPHERE = new PostShader("atmosphere"), FOGGLOW_ATMOSPHERE = new PostShader("fogglow_atmosphere"), FOG = new PostShader("fog"), WETWORLD = new PostShader("wetworld");

    /** Regler 0..200 (100 = unverändert) als Anteil 0..1 */
    /** 0,5 = neutral; Farbkorrektur und Better Minecraft teilen sich einen Durchgang, ihre Änderungen zählen zusammen */
    private static float half(String option) {
        return (on("colorgrade") ? settings.number("colorgrade." + option) / 200f : 0.5f) + better(option);
    }

    /** Schärfe und Vignette: 0 = aus */
    private static float extra(String option) {
        return (on("colorgrade") ? settings.number("colorgrade." + option) / 100f : 0) + better(option);
    }

    /** Better Minecraft: Änderung je Wert, nach Look und Stärke */
    private static float better(String option) {
        if (!on("betterminecraft")) return 0;
        if (option.equals("sharpness")) return settings.number("betterminecraft.bmsharp") / 100f * 0.5f;
        // Belichtung, Kontrast, Sättigung, Lebendigkeit, Temperatur, Vignette
        float[] v = switch (settings.get("betterminecraft.bmlook")) {
            case "natural" -> new float[] {0.004f, 0.015f, 0.05f, 0.08f, 0, 0.04f};
            case "bmwarm" -> new float[] {0.01f, 0.03f, 0.11f, 0.12f, 0.07f, 0.1f};
            case "bmcold" -> new float[] {0.004f, 0.035f, 0.1f, 0.12f, -0.06f, 0.1f};
            case "cinema" -> new float[] {-0.006f, 0.06f, 0.06f, 0.1f, 0.025f, 0.28f};
            default -> new float[] {0.01f, 0.035f, 0.15f, 0.16f, 0.015f, 0.08f}; // satt
        };
        float strength = settings.number("betterminecraft.strength") / 100f;
        return strength * switch (option) {
            case "exposure" -> v[0];
            case "contrast" -> v[1];
            case "saturation" -> v[2];
            case "vibrance" -> v[3];
            case "temperature" -> v[4];
            case "vignette" -> v[5];
            default -> 0;
        };
    }

    private static int rgb(float r, float g, float b) {
        return (PostShader.byteOf(r) << 16) | (PostShader.byteOf(g) << 8) | PostShader.byteOf(b);
    }

    private static float far(net.minecraft.client.MinecraftClient client) {
        return Math.min(1, client.gameRenderer.getFarPlaneDistance() / 4096f);
    }

    /** Sichtweite in Blöcken als Anteil von 1024 */
    private static float viewDistance(net.minecraft.client.MinecraftClient client) {
        return Math.min(1, client.options.getClampedViewDistance() * 16 / 1024f);
    }

    /** Halbes senkrechtes Sichtfeld als Tangens */
    private static float tanHalfFov(net.minecraft.client.MinecraftClient client) {
        return (float) Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2);
    }

    /** Nebel mit Shaderpack: dort wirkt FogRendererMixin nicht, also als eigener Durchgang nach Tiefe */
    private static void packFog(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        if (client.gameRenderer.getCamera().getSubmersionType() != net.minecraft.block.enums.CameraSubmersionType.NONE) return;
        boolean own = on("fogdistance");
        float end = fogDistance() * (own ? Math.min(1, fogEnd()) : 1), start = own ? end * fogStart() : end * 0.25f;
        // Horizont im Bild aus der Neigung der Kamera
        double pitch = Math.toRadians(client.gameRenderer.getCamera().getPitch());
        float horizon = (float) (0.5 + 0.5 * Math.tan(Math.max(-1.4, Math.min(1.4, pitch))) / tanHalfFov(client));
        float view = viewDistance(client) * 1024;
        fogRange(end * view, end * view, start * view, end * view);
        if (on("fog") && !savesFx(3)) return; // zeichnet fogGlow
        FOG.render(client, pool, on("fog") ? settings.color("fog.fog") : 0xAEBBD0, rgb(start, end, on("fog") ? 1 : 0),
            rgb(far(client), viewDistance(client), (Math.max(-1, Math.min(2, horizon)) + 1) / 3));
    }

    /** Nebel dieses Bildes in Blöcken: Umgebung Anfang/Ende, Sichtweite Anfang/Ende (für Fog Blur) */
    private static final float[] fogRange = new float[4];

    public static void fogRange(float environmentStart, float environmentEnd, float start, float end) {
        fogRange[0] = environmentStart;
        fogRange[1] = environmentEnd;
        fogRange[2] = start;
        fogRange[3] = end;
    }

    /** Unschärfe nur dort, wo Nebel liegt */
    private static void fogBlur(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        float[] v = PostShader.view(24);
        v[16] = settings.number("fogblur.blurstart") / 100f;
        v[17] = settings.number("fogblur.blurlength") / 100f;
        v[18] = settings.number("fogblur.strength") / 100f;
        // Himmel nur, wenn der Nebel schon vor dem Rand der Sichtweite deckt (den schmalen Rand hat das Spiel immer)
        float near = viewDistance(client) * 1024 * 0.85f;
        float fog = Math.max((near - fogRange[0]) / Math.max(0.001f, fogRange[1] - fogRange[0]), (near - fogRange[2]) / Math.max(0.001f, fogRange[3] - fogRange[2]));
        v[19] = settings.on("fogblur.blursky") && fog > v[16] ? 1 : 0;
        System.arraycopy(fogRange, 0, v, 20, 4);
        FOGBLUR.render(client, pool, PostShader.exact(v));
    }

    /** Milchiger Nebel mit Übergang in den Himmel: Werte von Fog Glow, sonst von Fog und Fog Distance (dann mit deren Farbe und Entfernung) */
    private static boolean fogGlow(net.minecraft.client.MinecraftClient client) {
        if (client.gameRenderer.getCamera().getSubmersionType() != net.minecraft.block.enums.CameraSubmersionType.NONE) return false;
        boolean own = on("fogglow");
        float view = viewDistance(client) * 1024;
        float[] v = PostShader.view(26);
        if (own) {
            v[16] = settings.number("fogglow.start") / 100f * view;
            v[17] = Math.min(view, v[16] + Math.max(0.05f, settings.number("fogglow.distance") / 100f) * view);
        } else {
            v[17] = Math.min(view, fogRange[3]);
            v[16] = Math.min(fogRange[2], v[17] * 0.65f); // nie als harte Wand am Rand
        }
        v[18] = own ? settings.number("fogglow.glow") / 100f : 0.5f;
        v[19] = own ? settings.number("fogglow.softness") / 100f : 0.5f;
        PostShader.color(v, 20, settings.color(own ? "fogglow.color" : "fog.fog"));
        v[23] = view;
        v[24] = PostShader.seconds();
        v[25] = 1;
        return FOGGLOW.params(client, PostShader.exact(v));
    }

    /** Sonne aus der Tageszeit (geht im Osten auf, mittags oben), auf den Bildschirm gerechnet; Dunst und Strahlen */
    private static boolean atmosphere(net.minecraft.client.MinecraftClient client) {
        var camera = client.gameRenderer.getCamera();
        String season = season();
        double angle = sunAngle + Math.PI / 2;
        boolean night = Math.sin(angle) < -0.05;
        // Mond-Dunst: nachts kommen die Strahlen vom Mond (gegenüber der Sonne)
        if (night) angle += Math.PI;
        org.joml.Vector3f sun = new org.joml.Vector3f((float) Math.cos(angle), (float) Math.sin(angle), 0);
        new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(sun);
        float tan = tanHalfFov(client), aspect = (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        boolean visible = sun.z < -0.05f && Math.sin(angle) > -0.05
                && !(on("nosky") && settings.on(night ? "nosky.nomoon" : "nosky.nosun"));
        float sx = visible ? sun.x / (-sun.z * tan * aspect) : 0, sy = visible ? sun.y / (-sun.z * tan) : 0;
        visible &= Math.abs(sx) < 1.4 && Math.abs(sy) < 1.4;
        float daylight = (float) Math.max(0.2, Math.min(1, Math.sin(angle) * 2 + 0.4));
        int haze, rays;
        switch (settings.get("atmosphere.palette")) {
            case "twilight" -> { haze = 0x8A7AB8; rays = 0xC8B0FF; }
            case "accent" -> { haze = rays = settings.color(Catalog.ACCENT.key()); }
            case "custom" -> { haze = settings.color("atmosphere.hazecolor"); rays = settings.color("atmosphere.raycolor"); }
            default -> { haze = 0xF3C9A0; rays = 0xFFD9A0; } // Morgenrot
        }
        int climate = switch (season) {
            case "winter" -> 1;
            case "spring" -> 2;
            case "summer" -> 3;
            case "autumn" -> 4;
            case "halloween" -> 5;
            default -> 0;
        };
        if (climate != 0) {
            haze = settings.color("seasons." + season + "tint");
            if (climate == 1) haze = Ui.mix(haze, 0xFFFFFF, 0.55f); // sonst färbt der Dunst den Schnee blau
            rays = switch (season) {
                case "winter" -> 0xE6F1FF;
                case "spring" -> 0xFFE1EF;
                case "halloween" -> 0xFF8844;
                default -> 0xFFE4A9;
            };
        }
        // warme oder kühle Tönung, nachts auf Wunsch bläulicher Nacht-Dunst statt nur dunkler
        haze = Ui.mix(haze, 0xFFB070, settings.number("atmosphere.warm") / 100f * 0.6f);
        haze = Ui.mix(haze, 0x8AB0FF, settings.number("atmosphere.cool") / 100f * 0.6f);
        haze = night && settings.on("atmosphere.nighthaze") ? Ui.mix(0x1A2440, haze, 0.25f) : Ui.mix(0, haze, daylight);
        if (night && settings.on("atmosphere.moonhaze")) rays = Ui.mix(rays, 0xB8C8FF, 0.7f);
        String mode = settings.get("atmosphere.mode");
        float density = mode.equals("rays") ? 0 : settings.number("atmosphere.density") / 100f;
        float strength = mode.equals("fog") || (night && !settings.on("atmosphere.moonhaze")) ? 0 : settings.number("atmosphere.rays") / 100f * (night && settings.on("atmosphere.moonhaze") ? 0.5f : daylight);
        if (climate != 0 && !mode.equals("rays")) density = settings.number("seasons." + season + "fog") / 100f;
        float pitch = (float) Math.toRadians(camera.getPitch());
        // The blue channels are unused by the two 16-bit screen coordinates.
        int ground = climate == 0 ? 0 : PostShader.byteOf(settings.number("seasons." + season + "ground") / 100f);
        float motes = settings.number("atmosphere.bokeh") / 100f;
        if (climate != 0) motes *= Math.min(1.4f, settings.number("seasons." + season + "particles") / 40f);
        double yaw = camera.getYaw() / 360.0;
        return ATMOSPHERE.params(client, haze, rays, PostShader.share((Math.max(-1, Math.min(2, sx)) + 1) / 3) | climate | (night ? 8 : 0),
            PostShader.share((Math.max(-1, Math.min(2, sy)) + 1) / 3) | ground,
            rgb(density, settings.number("atmosphere.height") / 100f, strength),
            rgb((float) (Math.sin(-pitch) * 0.5 + 0.5), tan / 2, visible ? 1 : 0),
            rgb(far(client), settings.number("atmosphere.saturation") / 200f, settings.number("atmosphere.softness") / 100f),
            rgb(viewDistance(client), settings.number("atmosphere.sunglow") / 100f, settings.number("atmosphere.horizon") / 100f),
            PostShader.clock() | PostShader.byteOf(motes),
            PostShader.share(yaw - Math.floor(yaw)) | PostShader.byteOf(settings.number("atmosphere.lensflare") / 100f), WorldFx.groundRadius());
    }

    /** Nasse Welt: Blickrichtung „oben“, Projektion und Uhr für die Spiegelung */
    private static void wetWorld(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        var camera = client.gameRenderer.getCamera();
        org.joml.Vector3f up = new org.joml.Vector3f(0, 1, 0);
        new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(up);
        float aspect = (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        boolean rain = client.world.getRainGradient(1) > 0.2f;
        WETWORLD.render(client, pool,
            rgb(settings.number("wetworld.reflection") / 100f, settings.number("wetworld.wetness") / 100f, settings.number("wetworld.softness") / 100f),
            rgb(settings.number("wetworld.activity") / 100f, rain ? 1 : 0, settings.number("wetworld.distortion") / 100f),
            rgb(up.x * 0.5f + 0.5f, up.y * 0.5f + 0.5f, up.z * 0.5f + 0.5f),
            rgb(far(client), tanHalfFov(client) / 2, aspect / 4), PostShader.clock(),
            (switch (settings.get("wetworld.quality")) {
                case "low" -> 14;
                case "high" -> 48;
                default -> 28;
            }) << 16 | (HandShader.irisPack() ? 0xFF00 : 0));
    }

    /** Kette aus Jahreszeit und Bildlook; liest die Werte von SEASON und GRADE */
    private static final PostShader SEASON_GRADE = new PostShader("season_grade");

    private static boolean seasonParams(net.minecraft.client.MinecraftClient client) {
        String season = season();
        return SEASON.params(client, settings.color("seasons." + season + "tint"),
            PostShader.byteOf(settings.number("seasons." + season + "contrast") / 100f) << 16);
    }

    /** Erster Wert für den Bildlook (Modus, Stärke, Glättung); -1 = kein Bildlook in diesem Bild */
    private static int gradeSetup() {
        if (!on("shader")) {
            // Vanilla Plus: weicher Film-Look mit leichtem Leuchten und Kantenglättung
            if (!plus() && !savesFx(2) && on("betterminecraft") && settings.on("betterminecraft.bmglow") && !HandShader.irisPack())
                return (5 << 16) | (PostShader.byteOf(Math.min(1, 0.7f * settings.number("betterminecraft.strength") / 100f)) << 8) | 255;
            return plus() && !savesFx(2) ? (5 << 16) | (PostShader.byteOf(settings.number("vanillaplus.strength") / 100f) << 8) | 255 : -1;
        }
        int mode = switch (settings.get("shader.mode")) {
            case "cinema" -> 1;
            case "mono" -> 2;
            case "vivid" -> 3;
            case "glass" -> 4;
            default -> 1;
        };
        return (mode << 16) | (PostShader.byteOf(settings.number("shader.strength") / 100f) << 8) | (settings.on("shader.smooth") ? 255 : 0);
    }

    /**
     * Mit Iris-Shaderpack: kurz bevor Minecraft den Tiefenpuffer für die Hand leert. Iris hat Welt und Hand dann schon
     * fertig gezeichnet; die Hand liegt in einem eigenen Tiefenbereich (gemessen 0,5…0,6).
     */
    public static void beforeHandClear(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        // Tiefen-Effekte: hier steht die Welt noch im Tiefenpuffer (danach leert das Spiel ihn für die Hand).
        // Ohne Shaderpack kommt die Hand erst danach; mit Iris liegen sie auf dem fertigen Bild des Packs, die Glas-Hand danach obendrauf.
        if (client.world != null) {
            if (skyOn() && HandShader.irisPack() && NeonSky.is(skyPreset())) NeonSky.render(settings, 1);
            if (on("wetworld") && (!settings.on("wetworld.rainonly") || client.world.getRainGradient(1) > 0.2f)) wetWorld(client, pool);
            if ((on("fog") || on("fogdistance")) && HandShader.irisPack()) packFog(client, pool);
            boolean glow = (on("fogglow") || on("fog")) && !savesFx(3) && fogGlow(client);
            boolean air = (on("atmosphere") && !savesFx(3) || !season().equals("off")) && atmosphere(client);
            // beide in einer Kette (ein Rückkopieren ins Bild weniger), Ergebnis gleich
            if (glow && air && jumpWaves.isEmpty() && !on("fogblur") && FOGGLOW_ATMOSPHERE.run(client, pool)) glow = air = false;
            if (glow) FOGGLOW.run(client, pool);
            for (JumpWave wave : jumpWaves) jumpWave(client, pool, wave);
            jumpWaves.clear();
            if (on("fogblur")) fogBlur(client, pool);
            if (air) ATMOSPHERE.run(client, pool);
            if (effects != null) effects.renderLate(client);
        }
        if (handShader != null && HandShader.irisPack()) handShader.render(client, pool, true);
    }

    /** Ohne Shaderpack: Bild hinter der Hand für die durchsichtige Glas-Hand (mit Iris ist die Hand hier schon gezeichnet) */
    public static void beforeHand(net.minecraft.client.MinecraftClient client) {
        if (handShader != null && handShader.wantsBehind(client) && !HandShader.irisPack()) BehindHand.capture(client);
    }

    public static void afterHand(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        // Mit Iris-Shaderpack kommt dieser Aufruf nie: Iris zeichnet die Hand selbst (siehe afterWorld)
        if (handShader != null) handShader.render(client, pool, false);
    }
}
