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

    public static boolean on(String module) {
        return settings != null && settings.enabled(module);
    }

    /** Himmelsfarbe als ARGB */
    public static int sky(int original) {
        return on("sky") ? 0xFF000000 | settings.color("sky.color") : original;
    }

    /** Färbt den Nebel ein; Helligkeit folgt nicht mehr der Tageszeit, die Farbe ist genau die gewählte. */
    public static void fogColor(Vector4f color) {
        if (!on("sky")) return;
        int rgb = settings.color("sky.fog");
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
        float distance = on("sky") ? Math.min(1f, settings.number("sky.fogdistance") / 100f) : 1f;
        if (on("seasons")) distance *= 1 - settings.number("seasons." + settings.get("seasons.season") + "fog") / 100f * 0.75f;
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
        if (!on("sky")) return original;
        return switch (settings.get("sky.time")) {
            case "sunrise" -> 23000;
            case "day" -> 6000;
            case "sunset" -> 12800;
            case "night" -> 18000;
            default -> original;
        };
    }

    public static float gamma(float original) {
        return on("bright") ? 15f : original;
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

    /** Für den Spieltest: Spieler als Freund eintragen */
    public static void testFriend(String name) {
        if (friends != null) friends.add(name, "");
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
        if (!on("swing") || emptyHand()) return null;
        String style = settings.get("swing.style");
        return style.equals("vanilla") ? null : style;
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
            default -> 0;
        };
    }

    public static boolean clearWater() {
        return on("rendertweaks") && settings.on("rendertweaks.water");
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

    public static boolean scoreboard() {
        return on("scoreboard");
    }

    public static boolean bossbar() {
        return on("bossbar");
    }

    public static boolean blockOutline() {
        return on("blockoutline");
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
    public static net.minecraft.text.Text protect(net.minecraft.text.Text message) {
        if (!on("nameprotect") || !settings.on("nameprotect.chat")) return message;
        String name = net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername();
        if (name.isEmpty() || !ownName(name).matcher(message.getString()).find()) return message;
        java.util.regex.Pattern pattern = ownName(name);
        net.minecraft.text.MutableText out = net.minecraft.text.Text.empty();
        message.visit((style, part) -> {
            out.append(net.minecraft.text.Text.literal(pattern.matcher(part).replaceAll("You")).setStyle(style));
            return java.util.Optional.empty();
        }, net.minecraft.text.Style.EMPTY);
        return out;
    }

    /** Nur der ganze Name: „Leon“ trifft nicht „Leonie“ */
    private static java.util.regex.Pattern ownName(String name) {
        return java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(name) + "(?![A-Za-z0-9_])");
    }

    private static long ggAt;
    private static final java.util.List<String> GAME_OVER = java.util.List.of("winner", "you won", "won the game", "game over", "victory",
        "победил", "победа", "игра окончена", "gewonnen", "sieger");

    /** Auto-GG: nach Spielende auf Servern einmal „gg“, höchstens alle 15 s */
    public static void autoGg(net.minecraft.text.Text message) {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (!on("autogg") || client.player == null || client.isInSingleplayer() || System.currentTimeMillis() - ggAt < 15_000) return;
        String text = message.getString().toLowerCase(java.util.Locale.ROOT);
        if (text.contains(client.getSession().getUsername().toLowerCase(java.util.Locale.ROOT) + ":")) return; // eigene Nachricht
        if (GAME_OVER.stream().anyMatch(text::contains)) {
            ggAt = System.currentTimeMillis();
            client.player.networkHandler.sendChatMessage("gg");
        }
    }

    /**
     * Eat Helper: Farbe für ein Inventarfach oder 0. Kritisch wenig Leben (≤ 3 Herzen): verzauberter Goldapfel,
     * wenig Leben (≤ 6 Herzen): Goldapfel, Hunger: alles Essbare.
     */
    public static int eatHint(net.minecraft.item.ItemStack stack) {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (!on("eathelper") || player == null || stack.isEmpty()) return 0;
        float health = player.getHealth() + player.getAbsorptionAmount();
        if (stack.isOf(net.minecraft.item.Items.ENCHANTED_GOLDEN_APPLE) && health <= 6) return 0xFF4DD2;
        if (stack.isOf(net.minecraft.item.Items.GOLDEN_APPLE) && health <= 12) return 0xFFC83D;
        if (player.getHungerManager().getFoodLevel() < 20 && stack.contains(net.minecraft.component.DataComponentTypes.FOOD)) return 0xFF3B50;
        return 0;
    }

    private static long motionFrame;
    private static float motionDt = 1 / 60f;

    /**
     * Anteil des alten Bildes je Bild, unabhängig von der Bildrate: dieselbe Nachzieh-Zeit bei 30 wie bei 240 FPS.
     * Die Bildzeit wird geglättet, damit einzelne Ruckler die Unschärfe nicht flackern lassen.
     */
    static float motionKeep(float strength) {
        long now = System.nanoTime();
        float dt = motionFrame == 0 ? 1 / 60f : Math.min(0.1f, (now - motionFrame) / 1e9f);
        motionFrame = now;
        motionDt += (dt - motionDt) * 0.1f;
        // Stärke 100 % = Verlauf hält etwa 0,12 s (Halbwertszeit), 10 % kaum sichtbar
        double half = 0.012 + 0.12 * strength * strength;
        return (float) Math.pow(0.5, motionDt / half);
    }

    private static float swayYaw, swayPitch, swayLastYaw, swayLastPitch, swayKey = Float.NaN, swayMove, bobPhase;
    private static long swayFrame;
    private static final float[] sway = new float[4];

    /**
     * Realistic Hands: die Hand folgt Kopfdrehungen mit leichter Trägheit (federt nach) und wippt beim Gehen weich.
     * Ergebnis {seitlich, hoch (Blöcke), Rollen (Grad), Wippen hoch (Blöcke)}; null = Modul aus. Einmal je Bild gerechnet.
     */
    public static float[] handSway(net.minecraft.client.network.AbstractClientPlayerEntity player, float tick) {
        if (!realHands()) return null;
        float key = player.age + tick;
        if (key == swayKey) return sway;
        swayKey = key;
        long now = System.nanoTime();
        float dt = swayFrame == 0 ? 1 / 60f : Math.max(0.001f, Math.min(0.1f, (now - swayFrame) / 1e9f));
        boolean first = swayFrame == 0 || now - swayFrame > 300_000_000L;
        swayFrame = now;
        float yaw = player.getYaw(tick), pitch = player.getPitch(tick);
        float dYaw = first ? 0 : net.minecraft.util.math.MathHelper.wrapDegrees(yaw - swayLastYaw), dPitch = first ? 0 : pitch - swayLastPitch;
        swayLastYaw = yaw;
        swayLastPitch = pitch;
        float k = settings.number("realhands.sway") / 100f, decay = (float) Math.exp(-dt * 9);
        swayYaw = Math.max(-18, Math.min(18, (swayYaw + dYaw * 0.55f * k) * decay));
        swayPitch = Math.max(-14, Math.min(14, (swayPitch + dPitch * 0.45f * k) * decay));
        float moving = player.isOnGround() ? (float) Math.min(1, player.getVelocity().horizontalLength() * 6) : 0;
        swayMove += (moving - swayMove) * (1 - (float) Math.exp(-dt * 6));
        bobPhase = (bobPhase + dt * 8.5f * swayMove) % (float) (Math.PI * 4);
        float bob = settings.number("realhands.bob") / 100f * swayMove;
        sway[0] = -swayYaw * 0.0035f + (float) Math.cos(bobPhase) * 0.012f * bob;
        sway[1] = swayPitch * 0.003f;
        sway[2] = swayYaw * 0.35f;
        sway[3] = -Math.abs((float) Math.sin(bobPhase)) * 0.016f * bob;
        return sway;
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
    private static boolean visible(net.minecraft.client.MinecraftClient client, net.minecraft.entity.Entity entity) {
        Long last = sight.get(entity.getId());
        if (last == null || sightTick - (last >> 1) >= 2) {
            last = ((long) sightTick << 1) | (client.player.canSee(entity) ? 1 : 0);
            sight.put(entity.getId(), last);
        }
        return (last & 1) == 1;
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
            switch (settings.get("playerglow.scope")) {
                case "self" -> { if (!firstPerson) next.put(client.player.getId(), glowColor(client.player) & 0xFEFFFF); } // gerades Rot
                case "players" -> {
                    for (var player : client.world.getPlayers()) {
                        if (player == client.player ? !firstPerson : player.squaredDistanceTo(client.player) < 48 * 48 && visible(client, player)) next.put(player.getId(), glowColor(player) & 0xFEFFFF);
                    }
                }
                default -> { if (target instanceof net.minecraft.entity.player.PlayerEntity && target != client.player) next.put(target.getId(), glowColor(target) & 0xFEFFFF); }
            }
        }
        // Freunde-Leuchten: nur sichtbare Freunde (Sichtlinie), Gruppe auf Wunsch in ihrer Farbe
        java.util.Set<Integer> glowingFriends = new java.util.HashSet<>();
        if (on("friendglow")) {
            for (var player : client.world.getPlayers()) {
                if (player == client.player || player.squaredDistanceTo(client.player) > 64 * 64) continue;
                String name = player.getGameProfile().name();
                boolean member = OnlineClient.online != null && OnlineClient.online.groupMember(name) != null && settings.on("friendglow.group");
                if (!member && !(friends != null && friends.isFriend(name)) && !OnlineClient.close(player)) continue;
                if (!visible(client, player)) continue;
                next.put(player.getId(), friendColor(player, member) & 0xFEFFFF);
                glowingFriends.add(player.getId());
            }
        }
        // Feuer-Leuchten lässt leuchtende Freunde aus, sonst überdeckt es ihr Freunde-Leuchten
        fireHeight = 0;
        if (on("fireaura")) {
            int base = settings.color("fireaura.color"), hit = settings.color("fireaura.hit");
            if (settings.get("fireaura.who").equals("players")) {
                for (var player : client.world.getPlayers()) {
                    if (player != client.player && !glowingFriends.contains(player.getId()) && player.squaredDistanceTo(client.player) < 40 * 40 && visible(client, player)) {
                        next.put(player.getId(), (player == target ? Ui.mix(base, hit, Stats.hitFade()) : base) | 0x010000);
                        fireHeight = Math.max(fireHeight, apparent(client, player));
                    }
                }
            } else if (settings.get("fireaura.who").equals("target") && target != null && target != client.player && !glowingFriends.contains(target.getId())) {
                next.put(target.getId(), Ui.mix(base, hit, Stats.hitFade()) | 0x010000);
                fireHeight = apparent(client, target);
            }
        }
        // Unsichtbare (Trank, Zuschauer) bekommen nie einen Umriss: sonst verriete er sie
        next.keySet().removeIf(id -> {
            var entity = client.world.getEntityById(id);
            return entity == null || entity.isInvisible() || entity.isSpectator();
        });
        outlines = next;
    }

    /** Höhe der größten brennenden Gestalt als Anteil der Bildhöhe: Flammen wachsen mit ihr, statt weit weg turmhoch aufzusteigen */
    private static float fireHeight;

    private static float apparent(net.minecraft.client.MinecraftClient client, net.minecraft.entity.Entity entity) {
        double distance = Math.max(0.5, Math.sqrt(entity.squaredDistanceTo(client.gameRenderer.getCamera().getCameraPos())));
        double fov = Math.toRadians(client.options.getFov().getValue());
        return (float) Math.min(1, entity.getHeight() / (2 * distance * Math.tan(fov / 2)));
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

    /** Freunde: eigene Farbe, atmend, Regenbogen; Gruppenmitglieder in der Gruppenfarbe */
    private static int friendColor(net.minecraft.entity.Entity entity, boolean member) {
        int color = settings.color("friendglow.color");
        if (member) {
            try {
                color = Integer.parseInt(OnlineClient.online.group.color().substring(1), 16);
            } catch (RuntimeException keep) {
                // eigene Farbe
            }
        }
        long now = System.currentTimeMillis();
        return switch (settings.get("friendglow.style")) {
            case "breathe" -> Ui.mix(color, 0x000000, 0.45f * (0.5f + 0.5f * (float) Math.sin(now / 300.0)));
            case "rainbow" -> java.awt.Color.HSBtoRGB((now % 4000) / 4000f + entity.getId() * 0.13f, 0.7f, 1f) & 0xFFFFFF;
            default -> color;
        };
    }

    /** 0 = kein eigener Umriss */
    public static int outlineColor(net.minecraft.entity.Entity entity) {
        Integer color = outlines.get(entity.getId());
        return color == null ? 0 : 0xFF000000 | color;
    }

    /** Die Werte-Textur muss existieren, bevor das Spiel den Umriss-Shader lädt (sonst Absturz beim Laden) */
    public static void ensureEntityParams(net.minecraft.client.MinecraftClient client) {
        if (entityParams == null) entityParams = new NativeParams(client, "entityfx");
    }

    /** Werte für entity_fx.fsh: Breite, Weichheit, Helligkeit; Flammenhöhe, Stärke; Uhr */
    static void entityParams(net.minecraft.client.MinecraftClient client) {
        if (outlines.isEmpty()) return;
        ensureEntityParams(client);
        // Leucht-Stil: Spieler-Leuchten bestimmt ihn, sonst Freunde-Leuchten
        boolean glow = on("playerglow") ? settings.get("playerglow.style").equals("glow") : on("friendglow") && !settings.get("friendglow.style").equals("outline");
        entityParams.set(
            (PostShader.byteOf(settings.number("playerglow.width") / 20f) << 16) | (PostShader.byteOf(settings.number("playerglow.softness") / 100f) << 8)
                | PostShader.byteOf(settings.number("playerglow.brightness") / 100f),
            (PostShader.byteOf(settings.number("fireaura.size") / 200f) << 16) | (PostShader.byteOf(settings.number("fireaura.intensity") / 100f) << 8)
                | PostShader.byteOf(fireHeight),
            PostShader.clock(),
            glow ? 0xFF0000 : 0,
            settings.color("fireaura.color2"));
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
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (entity == client.player && on("totempop")) {
            if (settings.on("totempop.flash")) popFlash = System.currentTimeMillis();
            Sounds.totem(client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
        }
    }

    /** Block abgebaut (vom Spieler, bestätigt): Effekt an der Stelle */
    public static void blockBroken(net.minecraft.util.math.BlockPos pos) {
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

    /** Haltung von Realistic Hands: natural, relaxed, close, wide, pro */
    public static String realHandsStyle() {
        return settings.get("realhands.style");
    }

    public static boolean realHands() {
        return on("realhands");
    }

    /** Shulker-Vorschau: mit Shift über einer Box im Inventar; true = gezeichnet, normaler Tooltip entfällt */
    public static boolean shulkerPreview(net.minecraft.client.gui.DrawContext context, net.minecraft.item.ItemStack stack, int mouseX, int mouseY) {
        if (!on("shulker") || stack.isEmpty()) return false;
        var container = stack.get(net.minecraft.component.DataComponentTypes.CONTAINER);
        if (container == null) return false;
        var client = net.minecraft.client.MinecraftClient.getInstance();
        var window = client.getWindow();
        boolean shift = net.minecraft.client.util.InputUtil.isKeyPressed(window, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT)
            || net.minecraft.client.util.InputUtil.isKeyPressed(window, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT);
        if (!shift) return false;
        java.util.List<net.minecraft.item.ItemStack> items = new java.util.ArrayList<>();
        container.stream().forEach(items::add);
        int columns = 9, rows = Math.max(3, (items.size() + 8) / 9), cell = 18, pad = 7, head = 14;
        int w = columns * cell + pad * 2, h = rows * cell + pad * 2 + head;
        int x = Math.min(mouseX + 12, context.getScaledWindowWidth() - w - 4), y = Math.max(4, Math.min(mouseY - 12, context.getScaledWindowHeight() - h - 4));
        context.createNewRootLayer(); // über dem Inventar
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
        return true;
    }

    public static boolean mainMenu() {
        return on("mainmenu");
    }

    /** Anteil der Originalgröße für Gegenstände in der Ego-Ansicht */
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

    public static boolean noPumpkin() {
        return on("rendertweaks") && settings.on("rendertweaks.pumpkin") || noOverlay("pumpkin");
    }

    /** No Overlay: einzelne Bildschirm-Überlagerungen (pumpkin, spyglass, portal, nausea, powdersnow) */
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

    /** Zusätze hinter dem Namen anderer Spieler: Leben, Rüstung, Ping, Totem in der Hand */
    public static net.minecraft.text.Text nametag(net.minecraft.entity.player.PlayerEntity player, net.minecraft.text.Text name) {
        if (!on("nametags") || name == null) return name;
        net.minecraft.text.MutableText out = net.minecraft.text.Text.empty().append(name);
        if (settings.on("nametags.health")) {
            float health = player.getHealth() + player.getAbsorptionAmount(), share = player.getHealth() / Math.max(1, player.getMaxHealth());
            int color = share > 0.6f ? 0x4DFF88 : share > 0.3f ? 0xFFD23F : 0xFF4D5E;
            out.append(net.minecraft.text.Text.literal("  ❤ " + String.format(java.util.Locale.ROOT, "%.1f", health)).withColor(color));
        }
        if (settings.on("nametags.armor")) {
            int lowest = 101;
            boolean enchanted = false;
            for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[] {net.minecraft.entity.EquipmentSlot.HEAD,
                    net.minecraft.entity.EquipmentSlot.CHEST, net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
                var stack = player.getEquippedStack(slot);
                if (stack.isEmpty()) continue;
                enchanted |= stack.hasGlint();
                if (stack.isDamageable()) lowest = Math.min(lowest, Math.round(100f * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage()));
            }
            if (lowest <= 100) {
                int color = lowest > 50 ? 0xD6D6DC : lowest > 20 ? 0xFFB020 : 0xFF4D5E;
                out.append(net.minecraft.text.Text.literal("  🛡 " + lowest + "%" + (enchanted ? " ✦" : "")).withColor(color));
            }
        }
        if (settings.on("nametags.ping") && net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler() != null) {
            var entry = net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler().getPlayerListEntry(player.getUuid());
            if (entry != null) {
                int ping = entry.getLatency();
                out.append(net.minecraft.text.Text.literal("  " + ping + "ms").withColor(ping < 80 ? 0x4DFF88 : ping < 160 ? 0xFFD23F : 0xFF4D5E));
            }
        }
        if (settings.on("nametags.totem") && holdsTotem(player)) out.append(net.minecraft.text.Text.literal("  ⛨").withColor(0xFFD23F));
        return out;
    }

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

    /** 0 = aus; sonst Sichtweite für Wesen außer Spielern */
    public static float entityDistance() {
        return on("optimizations") ? settings.number("optimizations.distance") : 0;
    }

    public static float soundFactor(String path) {
        if (!on("sounds")) return 1;
        if (path.contains("explode") || path.contains("explosion")) return settings.number("sounds.explosions") / 100f;
        if (path.contains(".attack.") || path.endsWith(".hurt")) return settings.number("sounds.hits") / 100f;
        if (path.endsWith(".step")) return settings.number("sounds.steps") / 100f;
        return 1;
    }

    private static final java.time.format.DateTimeFormatter CHAT_TIME = java.time.format.DateTimeFormatter.ofPattern("HH:mm");

    public static net.minecraft.text.Text chatLine(net.minecraft.text.Text message) {
        if (!on("chathelper")) return message;
        // Eigene Teile, damit die Farbe der Uhrzeit nicht auf die Nachricht übergeht
        return net.minecraft.text.Text.empty().append(net.minecraft.text.Text.literal(java.time.LocalTime.now().format(CHAT_TIME) + "  ").withColor(0x6C6C76)).append(message);
    }

    private static int hitColor = 0xFF0000;

    /** Hit Color: färbt die Schadens-Tönung neu, sobald sich die Farbe ändert */
    static void hitColor(net.minecraft.client.MinecraftClient client) {
        int wanted = on("hitcolor") ? settings.color("hitcolor.color") : 0xFF0000;
        if (wanted == hitColor) return;
        hitColor = wanted;
        var texture = ((de.whitevisuals.mixin.OverlayTextureAccessor) client.gameRenderer.getOverlayTexture()).whitevisuals$texture();
        for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) texture.getImage().setColorArgb(x, y, 0xB2000000 | wanted);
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
            for (net.minecraft.util.math.BlockPos pos : net.minecraft.util.math.BlockPos.iterate(client.player.getBlockPos().add(-radius, -radius, -radius),
                    client.player.getBlockPos().add(radius, radius, radius))) {
                if (client.world.getFluidState(pos).isIn(net.minecraft.registry.tag.FluidTags.LAVA)) {
                    nearest = Math.min(nearest, net.minecraft.util.math.Vec3d.ofCenter(pos).squaredDistanceTo(eye));
                }
            }
            // Wurzel: schon in mittlerer Entfernung deutlich spürbar
            heatGoal = nearest == Double.MAX_VALUE ? 0 : (float) Math.sqrt(Math.max(0, 1 - Math.sqrt(nearest) / (radius + 1)));
        }
        heat += (heatGoal - heat) * 0.12f;
    }

    /** Bildlook über der fertigen Welt (Modul „Shader“) */
    public static void afterWorld(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
        if (client.world == null) return;
        entityParams(client);
        if (on("seasons")) {
            String season = settings.get("seasons." + "season");
            SEASON.render(client, pool, settings.color("seasons." + season + "tint"),
                PostShader.byteOf(settings.number("seasons." + season + "contrast") / 100f) << 16);
            if (season.equals("summer")) HEAT.render(client, pool, PostShader.byteOf(0.12f) << 16, PostShader.clock());
        }
        if (on("heathaze") && heat > 0.01f) {
            HEAT.render(client, pool, PostShader.byteOf(heat * settings.number("heathaze.strength") / 100f) << 16,
                PostShader.clock());
        }
        if (on("motionblur")) MOTION.render(client, pool, PostShader.share(motionKeep(settings.number("motionblur.strength") / 100f)));
        if (!on("shader")) {
            // Vanilla Plus: weicher Film-Look mit leichtem Leuchten und Kantenglättung
            if (plus()) GRADE.render(client, pool, (5 << 16) | (PostShader.byteOf(settings.number("vanillaplus.strength") / 100f) << 8) | 255, PostShader.clock());
            return;
        }
        int mode = switch (settings.get("shader.mode")) {
            case "cinema" -> 1;
            case "mono" -> 2;
            case "vivid" -> 3;
            case "glass" -> 4;
            default -> 0;
        };
        GRADE.render(client, pool, (mode << 16) | (PostShader.byteOf(settings.number("shader.strength") / 100f) << 8) | (settings.on("shader.smooth") ? 255 : 0),
            PostShader.clock());
    }

    /**
     * Mit Iris-Shaderpack: kurz bevor Minecraft den Tiefenpuffer für die Hand leert. Iris hat Welt und Hand dann schon
     * fertig gezeichnet; die Hand liegt in einem eigenen Tiefenbereich (gemessen 0,5…0,6).
     */
    public static void beforeHandClear(net.minecraft.client.MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool) {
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
