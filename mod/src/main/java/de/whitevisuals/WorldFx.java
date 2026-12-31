package de.whitevisuals;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Leuchtende Effekte in der Welt (additiv gezeichnet, mit Tiefentest – hinter Wänden ist nichts zu sehen).
 */
final class WorldFx {
    private record Ring(Vec3d centre, long born) {}
    /** kind: 0 Würfel, 1 Raute, 2 Stern, 3 Kreis, 4 Splitter, 5 Lichtbogen */
    private record Spark(Vec3d start, Vec3d velocity, long born, int kind, double size, double spin, float tone) {}
    /** Krit-Zeichen an einem Wesen: folgt ihm, solange es lebt */
    private record Crit(Entity entity, Vec3d last, long born, double tilt) {}
    private final List<Crit> crits = new ArrayList<>();
    /** kind: 0 Schnee, 1 Blüte, 2 Pollen, 3 Blatt */
    private record Flake(Vec3d at, Vec3d velocity, long born, long life, int kind, double spin) {}
    /** humanoid: zweibeinige Gestalt (Spieler, Zombie …), sonst Quader in der Größe des Wesens */
    /** entity: das getötete Wesen selbst, damit der Geist seine echte Gestalt zeigen kann */
    private record Kill(Vec3d base, double height, double width, float yaw, boolean humanoid, long born, LivingEntity entity) {}
    private final java.util.Set<Integer> dying = new java.util.HashSet<>();
    /** kind: 0 Lichtpunkt, 1 Glaswürfel, 2 Stern */
    private record Mote(Vec3d at, Vec3d drift, long born, long life, int kind, double size) {}
    /** heal: grüne Zahl mit Plus (Heilung durch Gapple, Regeneration …) */
    private record Damage(Vec3d at, String text, long born, boolean heal) {}

    /** Siebensegment-Ziffern: Bits a b c d e f g (oben, oben rechts, unten rechts, unten, unten links, oben links, Mitte) */
    private static final int[] DIGITS = {0b1111110, 0b0110000, 0b1101101, 0b1111001, 0b0110011, 0b1011011, 0b1011111, 0b1110000, 0b1111111, 0b1111011};

    private final Settings settings;
    private WorldRenderContext context; // für Effekte, die echte Modelle zeichnen (Geist)
    private final List<Ring> rings = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final Deque<Vec3d> trail = new ArrayDeque<>();
    private final Random random = new Random();
    private final List<Kill> kills = new ArrayList<>();
    private final List<Mote> motes = new ArrayList<>();
    private LivingEntity watched;
    private final List<Damage> damages = new ArrayList<>();
    private final java.util.Map<Integer, Float> healths = new java.util.HashMap<>();
    private boolean wasOnGround = true;
    /** Wesen im Umkreis von 48 Blöcken, einmal pro Tick gesucht statt in jedem Bild alle geladenen Wesen */
    private List<Entity> near = List.of();
    /** crystal: lila Kristall-Explosion statt Totem */
    private record Pop(Vec3d base, double height, long born, long seed, boolean crystal) {}
    private final java.util.Map<Integer, Vec3d> crystalsSeen = new java.util.HashMap<>();
    private final List<Pop> pops = new ArrayList<>();

    /** Totem ausgelöst: großer Ausbruch aus Splittern, Würfeln, Funken und Lichtringen */
    void totem(Entity entity) {
        pops.add(new Pop(entity.getEntityPos(), entity.getHeight(), System.currentTimeMillis(), random.nextLong(), false));
        if (pops.size() > 8) pops.remove(0);
    }
    private final List<Vec3d> crumbs = new ArrayList<>();
    /** Zeitpunkt jedes Wegpunkts: der Weg verblasst nach breadcrumbs.time Sekunden */
    private final List<Long> crumbTimes = new ArrayList<>();
    private Object crumbWorld;
    private record Placed(BlockPos pos, long born) {}
    private final List<Placed> placed = new ArrayList<>();
    /** Seiten eines Würfels (Ecken-Nummern) und die drei Achsen-Bits für seine Kanten; einmal statt je Würfel */
    private static final int[][] CUBE_FACES = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
    private static final int[] CUBE_BITS = {1, 2, 4};
    private BlockPos pending;
    private net.minecraft.block.BlockState pendingBefore;
    private net.minecraft.item.Item pendingBlock;
    private int pendingTicks;

    /** Vom Rechtsklick mit einem Block in der Hand: vorher dort (z. B. Gras), welcher Block entstehen soll */
    void placing(BlockPos pos, net.minecraft.block.BlockState before, net.minecraft.item.Item block) {
        pending = pos;
        pendingBefore = before;
        pendingBlock = block;
        pendingTicks = 6;
    }

    /** Wirklich gesetzt: der Zustand hat sich geändert und dort steht jetzt der Block aus der Hand */
    private static boolean placedThere(net.minecraft.block.BlockState before, net.minecraft.block.BlockState now, net.minecraft.item.Item item) {
        return now != before && !now.isAir() && now.getBlock().asItem() == item; // Wandfackel gehört zur Fackel
    }
    private final List<Flake> flakes = new ArrayList<>();
    private Vec3d forward = new Vec3d(0, 0, 1);
    private String skyShown = "";
    private long skyChanged;
    private static final Vec3d[] STARS = new Vec3d[700];
    private static final float[] STAR_LIGHT = new float[700];
    static {
        Random seed = new Random(7);
        for (int i = 0; i < STARS.length; i++) {
            double y = seed.nextDouble() * 1.05 - 0.05, a = seed.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - Math.min(1, y * y));
            STARS[i] = new Vec3d(Math.cos(a) * r, y, Math.sin(a) * r);
            STAR_LIGHT[i] = (float) Math.pow(seed.nextDouble(), 2.2);
        }
    }

    /** Dichtes Sternenfeld („starlight“): Richtungen und Helligkeit; Farben echter Sterne (bläulich bis warm) */
    private static final Vec3d[] DEEP = new Vec3d[1100];
    private static final float[] DEEP_LIGHT = new float[1100];
    private static final int[] STAR_TINTS = {0xFFFFFF, 0xCFE0FF, 0xA9C8FF, 0xFFF1D6, 0xFFD9A8, 0xFFFFFF, 0xE6EEFF};
    static {
        Random seed = new Random(13);
        for (int i = 0; i < DEEP.length; i++) {
            double y = seed.nextDouble() * 1.02 - 0.02, a = seed.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - Math.min(1, y * y));
            DEEP[i] = new Vec3d(Math.cos(a) * r, y, Math.sin(a) * r);
            DEEP_LIGHT[i] = (float) Math.pow(seed.nextDouble(), 2.6);
        }
    }

    private VertexConsumer buffer;
    private net.minecraft.client.render.VertexConsumerProvider consumers;
    private MatrixStack.Entry entry;
    private Vec3d eye;
    private Vec3d right, up;
    /** Halber Öffnungswinkel des Sichtkegels (großzügig, inkl. Bildecken und dynamischem Sichtfeld) */
    private double halfView = Math.PI, viewCos = -1, viewSin = 0;

    private final Waypoints waypoints;

    WorldFx(Settings settings, Waypoints waypoints) {
        this.settings = settings;
        this.waypoints = waypoints;
    }

    void tick(MinecraftClient client) {
        if (client.player == null) {
            rings.clear();
            sparks.clear();
            trail.clear();
            return;
        }
        near = client.world.getOtherEntities(null, client.player.getBoundingBox().expand(48), entity -> true);
        trackPearls(client);
        if (settings.enabled("stardust")) dustTick(client, System.currentTimeMillis());
        else dust.clear();
        // Partikel im Stand: ab und zu steigen ein paar um dich auf
        if (settings.enabled("particles") && settings.on("particles.onidle") && client.player.isOnGround() && client.player.getVelocity().horizontalLengthSquared() < 0.0004
            && random.nextInt(100) < settings.number("particles.idleamount")) {
            Vec3d around = client.player.getEntityPos().add((random.nextDouble() - 0.5) * 2.4, 0.1 + random.nextDouble() * 1.2, (random.nextDouble() - 0.5) * 2.4);
            sparks.add(new Spark(around, new Vec3d(random.nextGaussian() * 0.15, 0.4 + random.nextDouble() * 0.4, random.nextGaussian() * 0.15), System.currentTimeMillis(),
                shapeKind(settings.get("particles.shape"), random.nextInt(10)), settings.number("particles.size") / 100.0 * 0.7, random.nextDouble() * Math.PI * 2, random.nextFloat()));
        }
        // Partikel beim Laufen: wenige am Boden hinter den Füßen
        if (settings.enabled("particles") && settings.on("particles.onwalk") && client.player.isOnGround() && client.player.getVelocity().horizontalLengthSquared() > 0.003) {
            int count = Math.round(settings.number("particles.walkamount") / 10f);
            if (count > 0 || random.nextInt(10) < settings.number("particles.walkamount") % 10) {
                Vec3d feet = client.player.getEntityPos().add(0, 0.1, 0);
                String shape = settings.get("particles.shape");
                double size = settings.number("particles.size") / 100.0 * 0.6;
                for (int i = 0; i < Math.max(1, count); i++) {
                    Vec3d velocity = new Vec3d(random.nextGaussian() * 0.4, 0.6 + random.nextDouble() * 0.5, random.nextGaussian() * 0.4);
                    int kind = shapeKind(shape, i);
                    sparks.add(new Spark(feet, velocity, System.currentTimeMillis(), kind, size * (0.7 + random.nextDouble() * 0.6), random.nextDouble() * Math.PI * 2, random.nextFloat()));
                }
            }
        }
        if (settings.enabled("trails") && !settings.get("trails.who").equals("self")) otherTrailTick(client);
        else otherTrails.clear();
        if (settings.enabled("tntwave")) tntTick(System.currentTimeMillis());
        else tntSeen.clear();
        if (settings.enabled("deathmark")) deathMarkTick(client, System.currentTimeMillis());
        else deathMarks.clear();
        // Nasse Welt: beim Laufen im Regen spritzen kleine Ringe unter den Füßen
        if (settings.enabled("wetworld") && settings.on("wetworld.splashes") && client.world.getRainGradient(1) > 0.2f && client.player.isOnGround()
            && client.player.getVelocity().horizontalLengthSquared() > 0.004 && client.world.hasRain(client.player.getBlockPos().up()) && random.nextInt(3) == 0) {
            splashes.add(new Wave(client.player.getEntityPos().add((random.nextDouble() - 0.5) * 0.6, 0.03, (random.nextDouble() - 0.5) * 0.6), System.currentTimeMillis()));
            if (splashes.size() > 24) splashes.remove(0);
        }
        for (Entity entity : near) if (entity instanceof LivingEntity living && living.isDead()) Visuals.forgetPops(living);
        // Kill-Effekt: das zuletzt getroffene Ziel ist gestorben
        LivingEntity target = Stats.target();
        if (target != null) watched = target;
        if (watched != null && (watched.isDead() || watched.isRemoved())) {
            if (watched.isDead() && settings.enabled("particles") && settings.on("particles.onkill"))
                burst(watched.getEntityPos().add(0, watched.getHeight() * 0.5, 0), Math.round(settings.number("particles.amount") * 3f), 1.6);
            if (watched.isDead() && settings.enabled("killfx") && killShown(watched) && dying.add(watched.getId())) kills.add(kill(watched));
            watched = null;
        }
        // Todes-Effekt für alle Wesen in der Nähe (Einstellung „all“)
        if (settings.enabled("killfx") && settings.get("killfx.who").equals("all")) {
            for (Entity entity : near) {
                if (entity instanceof LivingEntity living && living != client.player && living.deathTime > 0
                    && living.squaredDistanceTo(client.player) < 48 * 48 && killShown(living) && dying.add(living.getId())) kills.add(kill(living));
            }
        }
        if (dying.size() > 256) dying.clear();
        // Schadenszahlen: Lebensverlust sichtbarer Wesen in der Nähe
        if (settings.enabled("damagenumbers")) {
            java.util.Map<Integer, Float> now2 = new java.util.HashMap<>();
            for (Entity entity : near) {
                if (!(entity instanceof LivingEntity living) || living == client.player || living.squaredDistanceTo(client.player) > 24 * 24) continue;
                float health = living.getHealth();
                Float before = healths.get(living.getId());
                boolean heal = before != null && health - before > 0.05f && settings.on("damagenumbers.heal");
                if (before != null && (before - health > 0.05f || heal) && !living.isInvisible()) {
                    float lost = Math.abs(before - health);
                    String text = lost >= 10 || Math.abs(lost - Math.round(lost)) < 0.05f ? String.valueOf(Math.round(lost)) : String.format(java.util.Locale.ROOT, "%.1f", lost);
                    Vec3d at = living.getEntityPos().add((random.nextDouble() - 0.5) * 0.6, living.getHeight() + 0.45, (random.nextDouble() - 0.5) * 0.6);
                    damages.add(new Damage(at, text, System.currentTimeMillis(), heal));
                }
                now2.put(living.getId(), health);
            }
            healths.clear();
            healths.putAll(now2);
            if (damages.size() > 40) damages.subList(0, damages.size() - 40).clear();
        }
        // Welt-Partikel: schwebende Lichtpunkte rund um den Spieler
        long now = System.currentTimeMillis();
        String worldStyle = settings.get("worldparticles.style");
        // „minicubes“ und „starfield“: dieselbe weite Verteilung wie die Würfel, nur kleiner bzw. nur Sterne
        boolean cubes = worldStyle.equals("cubes") || worldStyle.equals("minicubes") || worldStyle.equals("starfield") || !settings.enabled("worldparticles");
        double mini = worldStyle.equals("minicubes") ? 0.32 : worldStyle.equals("starfield") ? 0.9 : 1;
        if (!settings.enabled("worldparticles") && Visuals.plus() && settings.on("vanillaplus.particles")) cubes = false;
        // Stil gewechselt: alte Partikel sofort weg, damit der neue Stil gleich zu sehen ist
        // Vanilla Plus ohne eigene Welt-Partikel: tags feiner Staub im Licht, nachts Glühwürmchen
        boolean plusMotes = !settings.enabled("worldparticles") && Visuals.plus() && settings.on("vanillaplus.particles");
        String moteStyle = settings.enabled("worldparticles") ? settings.get("worldparticles.style") : plusMotes ? (client.world.isDay() ? "dust" : "fireflies") : "";
        if (!moteStyle.equals(lastMoteStyle)) {
            motes.clear();
            lastMoteStyle = moteStyle;
        }
        // Reichweite: so weit um den Spieler entstehen Partikel (Würfel/Sterne als Radius, nahe Partikel ein Viertel davon)
        moteRange = settings.enabled("worldparticles") ? settings.number("worldparticles.reach") : 55;
        double reach = cubes ? moteRange * 1.45 : Math.max(20, moteRange * 0.36);
        motes.removeIf(mote -> now - mote.born > mote.life || mote.at.squaredDistanceTo(client.player.getEntityPos()) > reach * reach);
        boolean menu = client.currentScreen instanceof MenuScreen && settings.enabled("menuwaves");
        int wanted = settings.enabled("worldparticles") || menu ? Math.round(settings.number("worldparticles.amount") * (mini < 0.5 ? 1.6f : 1) * (float) Math.max(1, moteRange / 55)) : plusMotes && !menu ? 26 : 0; // kleine Würfel: mehr davon; weiter weg mehr, nah gleich dicht
        wanted = Math.min(wanted, 1500);
        if (moteStyle.equals("meteors")) wanted = Math.max(4, wanted / 14); // wenige, schnelle Sternschnuppen
        else if (moteStyle.equals("lanterns")) wanted = Math.max(10, wanted / 3);
        // Sternschnuppen groß/klein zusätzlich zu jedem Stil (und miteinander)
        int extra = 0;
        for (String falling : List.of("fallbig", "fallsmall")) {
            if (falling.equals(moteStyle)) continue;
            int kind = falling.equals("fallbig") ? 39 : 38;
            int have = (int) motes.stream().filter(mote -> mote.kind == kind).count();
            int goal = settings.enabled("worldparticles") && settings.on(kind == 39 ? "worldparticles.addbig" : "worldparticles.addsmall") ? Math.max(10, Math.min(wanted, 600) / 3) : 0;
            for (int i = 0; i < 8 && have < goal; i++, have++) motes.add(ambient(client, falling, now));
            extra += have;
        }
        for (int i = 0; i < 24 && motes.size() - extra < wanted; i++) {
            if (!cubes) {
                motes.add(ambient(client, moteStyle, now));
                continue;
            }
            // Glaswürfel in allen Tiefen bis hoch in den Himmel, dazwischen Sterne und kleine Lichter
            int roll = random.nextInt(10), kind = roll < 4 ? 1 : roll < 8 ? 2 : 0; // 40 % Würfel, 40 % Sternchen, 20 % Lichter
            if (mini < 1) kind = worldStyle.equals("starfield") ? (roll < 8 ? 2 : 0) : roll < 5 ? 1 : roll < 9 ? 2 : 0; // kleine Würfel mit vielen Sternen bzw. nur Sterne
            Vec3d at = client.player.getEntityPos().add((random.nextDouble() - 0.5) * moteRange * 2, 4 + random.nextDouble() * Math.max(56, moteRange * 0.6), (random.nextDouble() - 0.5) * moteRange * 2);
            // weiter weg größer, damit auch ferne Würfel gut zu sehen sind
            double far = Math.min(1, at.subtract(client.player.getEntityPos()).horizontalLength() / moteRange);
            double size = (kind == 1 ? 0.15 + Math.pow(random.nextDouble(), 1.5) * 0.65 : 0.1 + random.nextDouble() * 0.12) * (1 + far * 1.4) * mini;
            // Würfel mit Abstand zueinander: nie in- oder dicht aneinander (Drift über die ganze Lebenszeit eingerechnet)
            if (kind == 1 && crowded(at, size, now)) continue;
            motes.add(new Mote(at, new Vec3d(random.nextGaussian() * 0.05, 0.02 + random.nextDouble() * 0.06, random.nextGaussian() * 0.05), now, 7000 + random.nextInt(8000), kind, size));
        }
        seasonTick(client, now);
        // Kristall verschwunden, obwohl nah: er ist explodiert → großer Ausbruch
        if (settings.enabled("crystalaura") && settings.on("crystalaura.burst")) {
            java.util.Map<Integer, Vec3d> current = new java.util.HashMap<>();
            for (Entity entity : near) {
                if (entity instanceof net.minecraft.entity.decoration.EndCrystalEntity && entity.squaredDistanceTo(client.player) < 40 * 40) {
                    current.put(entity.getId(), entity.getEntityPos());
                }
            }
            for (var seen : crystalsSeen.entrySet()) {
                if (!current.containsKey(seen.getKey()) && seen.getValue().squaredDistanceTo(client.player.getEntityPos()) < 32 * 32) {
                    pops.add(new Pop(seen.getValue(), 2, now, random.nextLong(), true));
                }
            }
            crystalsSeen.clear();
            crystalsSeen.putAll(current);
            if (pops.size() > 8) pops.subList(0, pops.size() - 8).clear();
        } else {
            crystalsSeen.clear();
        }
        // Breadcrumbs: Weg alle halbe Blöcke merken; neue Welt oder Dimension beginnt neu
        if (crumbWorld != client.world) {
            crumbs.clear();
            crumbTimes.clear();
            crumbWorld = client.world;
            Visuals.clearPops();
        }
        if (settings.enabled("breadcrumbs")) {
            Vec3d here = client.player.getEntityPos().add(0, 0.1, 0);
            if (crumbs.isEmpty() || crumbs.get(crumbs.size() - 1).squaredDistanceTo(here) > 0.25) {
                crumbs.add(here);
                crumbTimes.add(now);
            }
            int keep = Math.round(settings.number("breadcrumbs.length"));
            long life = Math.round(settings.number("breadcrumbs.lifetime") * 1000);
            int old = Math.max(crumbs.size() - keep, 0);
            while (old < crumbTimes.size() && now - crumbTimes.get(old) > life) old++;
            if (old > 0) {
                crumbs.subList(0, old).clear();
                crumbTimes.subList(0, old).clear();
            }
        }
        // Erst wenn der Block wirklich steht, startet die Animation
        if (pending != null && --pendingTicks >= 0 && placedThere(pendingBefore, client.world.getBlockState(pending), pendingBlock)) {
            if (settings.enabled("blockanim")) placed.add(new Placed(pending, now));
            if (settings.enabled("blockfx") && settings.on("blockfx.place")) blockBurst(pending, false);
            pending = null;
        } else if (pendingTicks < 0) {
            pending = null;
        }
        placed.removeIf(p -> now - p.born > settings.number("blockanim.duration"));
        boolean onGround = client.player.isOnGround();
        if (wasOnGround && !onGround && client.player.getVelocity().y > 0.1) Stats.jumped();
        if (wasOnGround && !onGround && client.player.getVelocity().y > 0.1 && settings.enabled("jump")) {
            rings.add(new Ring(client.player.getEntityPos(), System.currentTimeMillis()));
        }
        wasOnGround = onGround;
        Vec3d step = client.player.getEntityPos();
        if (!trail.isEmpty()) {
            double moved = trail.peekFirst().distanceTo(step);
            trailOdometer += moved > 5 ? 0 : moved; // Teleport zählt nicht als Weg
        }
        trail.addFirst(step);
        int keep = Math.round(settings.number("trails.length"));
        while (trail.size() > keep) trail.removeLast();
    }

    private static Kill kill(LivingEntity entity) {
        boolean humanoid = entity instanceof net.minecraft.entity.player.PlayerEntity || entity instanceof net.minecraft.entity.mob.ZombieEntity
            || entity instanceof net.minecraft.entity.mob.AbstractSkeletonEntity || entity instanceof net.minecraft.entity.mob.AbstractPiglinEntity
            || entity instanceof net.minecraft.entity.passive.MerchantEntity || entity instanceof net.minecraft.entity.mob.IllagerEntity
            || entity.getHeight() / Math.max(0.1, entity.getWidth()) > 2.6;
        return new Kill(entity.getEntityPos(), entity.getHeight(), entity.getWidth(), entity.getBodyYaw(), humanoid, System.currentTimeMillis(), entity);
    }

    /** Für den Spieltest: Todes-Effekt und Sprungkreis sofort zeigen */
    void testKill(LivingEntity entity) {
        kills.add(kill(entity));
    }

    void testJump(Vec3d at) {
        rings.add(new Ring(at, System.currentTimeMillis()));
    }

    /** Krit getroffen: Zeichen in der Mitte der Hitbox */
    void crit(Entity entity) {
        if (!settings.enabled("critfx")) return;
        crits.add(new Crit(entity, entity.getBoundingBox().getCenter(), System.currentTimeMillis(), (random.nextDouble() - 0.5) * 0.5));
        if (crits.size() > 6) crits.remove(0);
    }

    void hit(Entity entity, boolean crit) {
        if (settings.enabled("hiteffect")) addHitFx(entity, crit);
        if (settings.enabled("hitwave")) {
            waves.add(new Wave(entity.getEntityPos(), System.currentTimeMillis()));
            if (waves.size() > 6) waves.remove(0);
        }
        if (!settings.enabled("particles") || !settings.on("particles.onhit")) return;
        float boost = crit && settings.enabled("critfx") && settings.on("critfx.particles") ? 1.2f : 1f; // Krit-Effekt: +20 %
        burst(entity.getEntityPos().add(0, entity.getHeight() * 0.62, 0), Math.round(settings.number("particles.amount") * (crit ? 2.2f : 1f) * boost), 1); // Krit sprüht kräftiger
    }

    private static int shapeKind(String shape, int i) {
        return switch (shape) {
            case "cubes" -> 0;
            case "diamonds" -> 1;
            case "stars" -> 2;
            case "circles" -> 3;
            case "shards" -> 4;
            case "arcs" -> 5;
            case "hearts" -> 6;
            case "streaks" -> 7;
            case "loops" -> 8;
            case "triangles" -> 9;
            case "notes" -> 10;
            case "hanzi" -> 11;
            case "crowns" -> 12;
            case "dollars" -> 13;
            case "bolts" -> 14;
            case "snowflakes" -> 15;
            case "lines" -> 16;
            default -> i % 10;
        };
    }

    /** Partikel beim Totem-Pop (particles.ontotem): großer Ausbruch */
    void particleTotem(Entity entity) {
        if (settings.enabled("particles") && settings.on("particles.ontotem")) burst(entity.getEntityPos().add(0, entity.getHeight() * 0.6, 0), Math.round(settings.number("particles.amount") * 2.5f), 1.4);
    }

    /** Partikel ausstoßen: count Stück aus centre, schneller mit force */
    private void burst(Vec3d centre, int count, double force) {
        String shape = settings.get("particles.shape");
        double size = settings.number("particles.size") / 100.0, spread = settings.number("particles.spread") / 100.0 * force;
        for (int i = 0; i < count; i++) {
            Vec3d velocity = new Vec3d(random.nextGaussian(), random.nextGaussian() * 0.8 + 0.5, random.nextGaussian()).normalize()
                .multiply((1.2 + random.nextDouble() * 1.8) * spread);
            int kind = switch (shape) {
                case "cubes" -> 0;
                case "diamonds" -> 1;
                case "stars" -> 2;
                case "circles" -> 3;
                case "shards" -> 4;
                case "arcs" -> 5;
                case "hearts" -> 6;
                case "streaks" -> 7;
                case "loops" -> 8;
                case "triangles" -> 9;
                case "notes" -> 10;
                case "hanzi" -> 11;
                case "crowns" -> 12;
                case "dollars" -> 13;
                case "bolts" -> 14;
                case "snowflakes" -> 15;
                case "lines" -> 16;
                case "cards" -> 17;
                default -> i % 10;
            };
            sparks.add(new Spark(centre, velocity, System.currentTimeMillis(), kind, size * (0.5 + Math.pow(random.nextDouble(), 1.6)), random.nextDouble() * Math.PI * 2, random.nextFloat())); // viele kleine, wenige große
            if (kind != 17 && i % 2 == 0) sparks.add(new Spark(centre, velocity.multiply(0.5 + random.nextDouble() * 0.8).add(random.nextGaussian() * 0.5, random.nextGaussian() * 0.5, random.nextGaussian() * 0.5),
                System.currentTimeMillis(), 18, size * (0.12 + random.nextDouble() * 0.16), 0, random.nextFloat())); // leuchtender Staub dazwischen
        }
        if (sparks.size() > 450) sparks.subList(0, sparks.size() - 450).clear();
    }

    void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || context.consumers() == null) return;
        Camera camera = client.gameRenderer.getCamera();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        eye = camera.getCameraPos();
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        // senkrecht zu forward und right; mit falschem Vorzeichen lagen alle Flächen beim Blick nach oben oder unten schief (bei 45° unsichtbar)
        up = new Vec3d(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
        forward = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        // Sichtkegel: Bildecken (Seitenverhältnis), Sprint-/Tempo-FOV bis 1,5-fach und etwas Rand
        var window = client.getWindow();
        double vTan = Math.tan(Math.min(1.5, Math.toRadians(client.options.getFov().getValue()) * 1.5 / 2));
        double hTan = vTan * window.getFramebufferWidth() / Math.max(1.0, window.getFramebufferHeight());
        pixelSize = 2 * vTan / 1.5 / Math.max(1.0, window.getFramebufferHeight());
        halfView = Math.atan(Math.sqrt(hTan * hTan + vTan * vTan)) + 0.08;
        viewCos = Math.cos(halfView);
        viewSin = Math.sin(halfView);
        consumers = context.consumers();
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        bloomByShader = HandShader.irisPack();
        entry = context.matrices().peek();
        this.context = context;
        long now = System.currentTimeMillis();
        lateCount = lateCoreCount = 0;

        if (Visuals.skyOn()) {
            skyTint = settings.color("sky.tint");
            skyTintStrength = settings.number("sky.tintstrength") / 100f;
            skySaturation = settings.number("sky.saturation") / 100f;
            skyGraded = skyTintStrength > 0.005f || Math.abs(skySaturation - 1) > 0.005f;
            try {
                inSky = true;
                skyPreset(now);
                inSky = false;
            } finally {
                skyGraded = false;
            }
        }
        LivingEntity target = Stats.target();
        LivingEntity shown = settings.enabled("targetfx") && target != null && target != client.player ? target : null;
        // weich ein- und ausblenden; beim Zielwechsel erst das alte ausblenden, dann das neue einblenden
        float fadeDt = fxFadeAt == 0 ? 0 : Math.min(0.1f, (now - fxFadeAt) / 1000f);
        fxFadeAt = now;
        if (shown != null && shown != fxTarget && (fxTarget == null || fxFade < 0.05f || !fxTarget.isAlive())) {
            fxTarget = shown;
            fxFade = 0;
        }
        boolean wanted = shown != null && shown == fxTarget;
        fxFade += ((wanted ? 1 : 0) - fxFade) * (1 - (float) Math.exp(-fadeDt / (wanted ? 0.16f : 0.22f)));
        if (fxTarget != null && (fxTarget.isRemoved() || !wanted && fxFade < 0.01f)) fxTarget = null;
        if (fxTarget != null) {
            fxAlpha = fxFade * fxFade * (3 - 2 * fxFade);
            try {
                solid(() -> target(fxTarget, tickDelta, now));
            } finally {
                fxAlpha = 1;
            }
        }
        if (settings.enabled("wardenflash") && target != null && target != client.player && target.hurtTime > 0) { // jedes getroffene Wesen
            double progress = 1 - Math.clamp((target.hurtTime - tickDelta) / 10.0, 0.0, 1.0);
            Vec3d origin = target.getLerpedPos(tickDelta);
            Vec3d previous = null;
            for (int i = 0; i <= 56; i++) {
                double u = i / 56.0, a = u * Math.PI * 4 + progress * 5;
                double r = target.getWidth() * (0.68 + progress * 0.72);
                Vec3d at = origin.add(Math.cos(a) * r, target.getHeight() * u, Math.sin(a) * r);
                if (previous != null) line(previous, at, 0.032, settings.color("wardenflash.color"), (float) (1 - progress));
                previous = at;
            }
        }
        if (settings.enabled("jump")) jumpRings(now);
        if (!kills.isEmpty()) solid(() -> kills(now));
        if (!damages.isEmpty()) damages(now);
        if (settings.enabled("tnttimer")) tnt(client, tickDelta);
        if (settings.enabled("waypoints") || OnlineClient.grouped()) beacons(client, now);
        if (Gps.target != null || FtHelper.active()) {
            FtFilters.targets(client).forEach((point, name) -> beacon("minimal", point.pos(), 0xFFFFFF, Ui.Icon.STAR, name, now, 1)); // Ereignisse immer knapp: nur ein kleines Schild
        }
        if (!motes.isEmpty()) clear(() -> solid(() -> motes(now)));
        if (!Visuals.season().equals("off")) {
            buffer = consumers.getBuffer(RenderLayers.entityTranslucent(GLOW));
            try {
                seasonalGround(client, now);
                flakes(client, now, false); // mit dem Boden sortiert, sonst reißen sie Löcher
            } finally {
                buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
            }
            later(() -> { // nach dem Dunst: der färbte sonst um jede Flocke einen dunklen Rand
                flakes(client, now, true);
                groundLights(client, now);
            });
        }
        if (!placed.isEmpty()) placedBlocks(now);
        if (!pops.isEmpty()) totemPops(now);
        if (!crits.isEmpty()) crits(now, tickDelta);
        if (settings.enabled("healthbar")) healthBars(client, tickDelta);
        if (!bursts.isEmpty()) blockBursts(now);
        if (!pearls.isEmpty()) pearls(client, tickDelta);
        if (settings.enabled("flighttrails")) flightTrails(client, tickDelta);
        else if (!flights.isEmpty()) flights.clear();
        if (settings.enabled("aura") && !client.options.getPerspective().isFirstPerson()) aura(client, tickDelta, now);
        if (settings.enabled("breadcrumbs") && crumbs.size() > 1 && (!client.options.getPerspective().isFirstPerson() || settings.on("breadcrumbs.firstperson"))) breadcrumbs();
        if (Visuals.customChunks() && (now - Visuals.chunkFrame < 250 || settings.get("chunkborders.show").equals("always"))) chunkBorders(client, now);
        if (Visuals.customHitboxes() && (now - Visuals.hitboxFrame < 250 || settings.get("hitboxes.show").equals("always"))) hitboxes(client, tickDelta, now);
        if (settings.enabled("hitrange")) hitRange(client, tickDelta);
        if (settings.enabled("crystalaura")) {
            fxAlpha = settings.number("crystalaura.opacity") / 100f;
            fxGlow = settings.number("crystalaura.glow") / 100f;
            fxLine = settings.number("crystalaura.outline") / 100.0;
            fxLineAlpha = settings.number("crystalaura.outlineopacity") / 100f;
            try {
                crystals(client, tickDelta, now);
            } finally {
                fxAlpha = fxGlow = fxLineAlpha = 1;
                fxLine = 1;
            }
        }
        itemZone(client, tickDelta);
        Visuals.trajectoryDistance = -1;
        if (settings.enabled("trajectories")) trajectory(client, tickDelta);
        if (settings.enabled("particles") || !sparks.isEmpty()) particles(now);
        if (settings.enabled("stardust")) dust(now);
        if (settings.enabled("trails")) {
            trails(client, tickDelta);
            if (!settings.get("trails.who").equals("self")) otherTrails(client, tickDelta);
        }
        if (settings.enabled("hat")) hats(client, tickDelta);
        if (settings.enabled("headwear") && settings.on("headwear.particles") && !client.options.getPerspective().isFirstPerson() && !fallen(client.player)) headset(client, tickDelta, now);
        if (settings.enabled("blockoverlay") && PreviewCam.studio() < 0.5f && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            block(client, hit.getBlockPos(), now);
        }
        if (settings.enabled("blockoutline") && PreviewCam.studio() < 0.5f && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            outline(client, hit.getBlockPos());
        }
        if (settings.enabled("chestview") && settings.on("chestview.highlight")) chest(client, now);
        if (settings.enabled("birds")) birds(client, tickDelta, now);
        if (settings.enabled("cubefield")) clear(() -> cubeField(client, tickDelta, now));
        if (settings.enabled("fireflies")) fireflies(client, tickDelta, now);
        else if (!fireflies.isEmpty()) fireflies.clear();
        if (settings.enabled("butterflies")) butterflies(client, now);
        if (settings.enabled("bowcharge")) bowCharge(client, tickDelta, now);
        if (!waves.isEmpty()) hitWaves(client, now);
        if (!blasts.isEmpty()) blasts(client, now);
        if (!splashes.isEmpty()) splashes(now);
        if (settings.enabled("handaura")) handAura(client, tickDelta, now);
        if (settings.enabled("weather")) {
            if (settings.on("weather.custom")) customWeather(client, now);
            else groundHits.clear();
            if (settings.on("weather.lightning")) lightning(client, now);
            if (settings.on("weather.clouds")) clouds(client, now);
        }
        if (Visuals.weather() == 4) blizzard(client, now);
        if (!hitFx.isEmpty()) hitEffects(now);
        if (!deathMarks.isEmpty()) deathMarks(now);
        if (settings.enabled("picture")) pictures(client, tickDelta, now);
        if (settings.enabled("shulker") && (settings.on("shulker.ground") || settings.on("shulker.hands"))) shulkerTags(client, tickDelta);
        if (PreviewCam.stage != null) {
            staging = true;
            try {
                solid(() -> stage(client, PreviewCam.stage, client.player.getLerpedPos(tickDelta), tickDelta, now, now - stageAge(now)));
            } finally {
                staging = false;
            }
        }
        if (!cards.isEmpty()) drawCards();
        if (!sprites.isEmpty()) drawSprites();
        if (!runes.isEmpty()) drawRunes();
    }

    /** Leuchten, vor das sich keine Wolken schieben: die kräftigen Teile kommen danach noch einmal nur in die Tiefe (Wolken und Wetter malt das Spiel später) */
    private void solid(Runnable draw) {
        depthCount = 0;
        depthCapture = true;
        try {
            draw.run();
        } finally {
            depthCapture = false;
        }
        if (depthCount == 0) return;
        // erst die Farbe wirklich zeichnen: ImmediatelyFast sammelt die Schichten und nahm sonst die Tiefe zuerst, die kräftigen Teile blieben leere Scheiben
        if (consumers instanceof net.minecraft.client.render.VertexConsumerProvider.Immediate immediate) immediate.draw(RenderLayers.eyes(GLOW));
        VertexConsumer depthBuffer = consumers.getBuffer(moteDepth());
        for (int i = 0; i < depthCount; i += 7) {
            int rgb = Float.floatToRawIntBits(depthVertices[i + 3]);
            depthBuffer.vertex(entry, depthVertices[i], depthVertices[i + 1], depthVertices[i + 2])
                .color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Math.round(Math.max(0, Math.min(1, depthVertices[i + 4])) * 255))
                .texture(depthVertices[i + 5], depthVertices[i + 6]).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0, 1, 0);
        }
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
    }

    /** Weiches Licht, das erst nach Himmel und Nebel gezeichnet wird: beide färben sonst den Schein über dem Himmel weg und lassen nur einen harten Kern übrig */
    private float[] lateGlow = new float[1 << 14];
    private int lateCount;
    private MatrixStack.Entry lateEntry;
    private final org.joml.Matrix4f lateView = new org.joml.Matrix4f();

    /** Blick der Welt (FOV, Laufwackeln): beim späten Zeichnen steht schon der der Hand, damit lägen die Lichter neben dem Ziel */
    private com.mojang.blaze3d.buffers.GpuBufferSlice lateProjection;
    private com.mojang.blaze3d.systems.ProjectionType lateProjectionType;
    /** Gerade wird für das späte Zeichnen aufgenommen */
    private boolean late;

    /** Weiße Kerne liegen in einer zweiten Liste und kommen nach allen Höfen: das Spiel sortiert jede Schicht nach Abstand, sonst färbt ein naher Hof den Kern */
    private float[] lateCores = new float[1 << 13];
    private int lateCoreCount;

    /** Beim Aufnehmen zwischen Höfen und Kernen wechseln */
    private void swapCores() {
        if (!late) return;
        float[] list = recording;
        int count = recorded;
        recording = lateCores;
        recorded = lateCoreCount;
        lateCores = list;
        lateCoreCount = count;
    }

    private void later(Runnable draw) {
        late = true;
        recording = lateGlow;
        recorded = lateCount;
        try {
            draw.run();
        } finally {
            lateGlow = recording;
            lateCount = recorded;
            recording = null;
            late = false;
        }
        lateEntry = entry.copy();
        lateView.set(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
        lateProjection = com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrixBuffer();
        lateProjectionType = com.mojang.blaze3d.systems.RenderSystem.getProjectionType();
    }

    /** Nach den Tiefen-Effekten, solange die Welt noch im Tiefenpuffer steht: Körper und Wände verdecken das Licht weiterhin */
    void renderLate(MinecraftClient client) {
        if (lateCount == 0 && lateCoreCount == 0) return;
        var view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushMatrix().set(lateView);
        var handProjection = com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrixBuffer();
        var handProjectionType = com.mojang.blaze3d.systems.RenderSystem.getProjectionType();
        com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(lateProjection, lateProjectionType);
        try {
            var provider = client.getBufferBuilders().getEntityVertexConsumers();
            lateDraw(provider, lateGlow, lateCount);
            lateDraw(provider, lateCores, lateCoreCount);
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(handProjection, handProjectionType);
            view.popMatrix();
            lateCount = lateCoreCount = 0;
        }
    }

    private void lateDraw(net.minecraft.client.render.VertexConsumerProvider.Immediate provider, float[] list, int count) {
        if (count == 0) return;
        VertexConsumer glow = provider.getBuffer(RenderLayers.eyes(GLOW));
        for (int i = 0; i < count; i += 7) {
            int rgb = Float.floatToRawIntBits(list[i + 3]);
            glow.vertex(lateEntry, list[i], list[i + 1], list[i + 2])
                .color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Math.round(Math.max(0, Math.min(1, list[i + 4])) * 255))
                .texture(list[i + 5], list[i + 6]).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(lateEntry, 0, 1, 0);
        }
        provider.draw(RenderLayers.eyes(GLOW));
    }

    /** Vorschau am eigenen Spieler läuft (PreviewCam) */
    private boolean staging;

    /** ms seit Beginn der laufenden Runde der Vorschau */
    private long stageAge(long now) {
        long loop = stageLoop(PreviewCam.stage);
        return loop > 0 ? Math.max(0, now - PreviewCam.since) % loop : 0;
    }

    /** Diese Gestalt zeichnet gerade ein Kill-Effekt (in Stücken) oder die Vorschau davon: das Spiel lässt sie weg */
    boolean fallen(Entity entity) {
        long now = System.currentTimeMillis();
        if (PreviewCam.empty && entity == MinecraftClient.getInstance().player) return true;
        if ("killfx".equals(PreviewCam.stage) && entity == MinecraftClient.getInstance().player) return stageAge(now) < stageLoop("killfx") - 1000;
        if (kills.isEmpty() || !(entity instanceof LivingEntity living) || !living.isDead()) return false;
        String style = settings.get("killfx.style");
        if (!style.equals("cards") && !style.equals("icestatue")) return false;
        for (Kill kill : kills) if (kill.entity == entity) return true;
        return false;
    }

    /* ---------- Spielkarten: gesammelt und am Ende gezeichnet (eigene Textur, 4 x 2 Felder, das letzte ist die Rückseite) ---------- */

    /** a, b: halbe Breite und halbe Höhe als Vektoren */
    private record Card(Vec3d at, Vec3d a, Vec3d b, int face, float alpha) {}
    private final List<Card> cards = new ArrayList<>();
    private static final net.minecraft.util.Identifier CARDS = net.minecraft.util.Identifier.of("whitevisuals", "textures/effect/cards.png");

    /** size = halbe Höhe; turn dreht die aufrecht stehende Karte (Blick nach +z) */
    private void card(Vec3d at, org.joml.Quaternionf turn, double size, int face, float alpha) {
        if (alpha < 0.02f || cards.size() >= 600 || outside(at.x, at.y, at.z, size * 1.3)) return;
        org.joml.Vector3f a = turn.transform(new org.joml.Vector3f((float) (size * 2 / 3), 0, 0)), b = turn.transform(new org.joml.Vector3f(0, (float) size, 0));
        cards.add(new Card(at, new Vec3d(a.x, a.y, a.z), new Vec3d(b.x, b.y, b.z), Math.floorMod(face, 7), Math.min(1, alpha)));
    }

    private void drawCards() {
        // erst fest (mit Tiefe), dann leuchtend darüber: allein wäre die Leuchtebene mit Shaderpack an dunklen Stellen durchsichtig
        for (boolean solid : new boolean[] {true, false}) {
            VertexConsumer out = consumers.getBuffer(solid ? RenderLayers.entityTranslucent(CARDS) : RenderLayers.eyes(CARDS));
            for (Card card : cards) {
                Vec3d normal = card.a.crossProduct(card.b).normalize();
                boolean front = normal.dotProduct(eye.subtract(card.at)) > 0;
                int cell = front ? card.face : 7, light = (int) Math.round(255 * (0.86 + 0.14 * Math.abs(normal.y)));
                float u = cell % 4 / 4f, v = cell / 4 / 2f, e = 0.002f;
                for (int i = 0; i < 4; i++) {
                    int sx = i == 0 || i == 3 ? -1 : 1, sy = i < 2 ? -1 : 1;
                    Vec3d p = card.at.add(card.a.multiply(front ? sx : -sx)).add(card.b.multiply(sy)).subtract(eye);
                    out.vertex(entry, (float) p.x, (float) p.y, (float) p.z).color(light, light, light, Math.round(card.alpha * (solid ? 255 : 110)))
                        .texture(sx < 0 ? u + e : u + 0.25f - e, sy < 0 ? v + 0.5f - e : v + e)
                        .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0, 1, 0);
                }
            }
        }
        cards.clear();
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
    }

    /* ---------- Partikel-Bilder: milchige Formen mit weichem Schein, wie die Karten gesammelt gezeichnet (8 x 4 Felder, je Form Körper und darunter Schein) ---------- */

    private record Sprite(int cell, Vec3d at, Vec3d a, Vec3d b, int color, float alpha, float glow) {}
    private final List<Sprite> sprites = new ArrayList<>();
    private static final net.minecraft.util.Identifier SPRITES = net.minecraft.util.Identifier.of("whitevisuals", "textures/effect/particles.png");

    /** size = Radius der Form; turn dreht sie in der Bildebene */
    private void sprite(int cell, Vec3d at, double size, double turn, int color, float alpha, float glow) {
        alpha *= fxAlpha;
        double half = size / 0.52; // die Form füllt 52 % ihres Felds (FILL in sprites.py)
        if (alpha < 0.02f || size < 0.001 || sprites.size() >= 1500 || outside(at.x, at.y, at.z, half * 1.42)) return;
        double c = Math.cos(turn) * half, s = Math.sin(turn) * half;
        sprites.add(new Sprite(cell, at, right.multiply(c).add(up.multiply(s)), up.multiply(c).subtract(right.multiply(s)), color, Math.min(1, alpha), Math.min(1, glow)));
    }

    private void drawSprites() {
        for (int pass = 0; pass < 3; pass++) { // fester Körper mit Tiefe, Schein, leuchtender Körper
            VertexConsumer out = consumers.getBuffer(pass == 0 ? RenderLayers.entityTranslucent(SPRITES) : RenderLayers.eyes(SPRITES));
            for (Sprite sprite : sprites) {
                float alpha = sprite.alpha * (pass == 1 ? sprite.glow : 1);
                if (alpha < 0.01f) continue;
                int rgb = pass == 1 ? sprite.color : Ui.mix(sprite.color, 0xFFFFFF, 0.6f), row = sprite.cell / 8 * 2 + (pass == 1 ? 1 : 0);
                float u = sprite.cell % 8 / 8f, v = row / 4f;
                for (int i = 0; i < 4; i++) {
                    int sx = i == 0 || i == 3 ? -1 : 1, sy = i < 2 ? -1 : 1;
                    out.vertex(entry, (float) (sprite.at.x + sprite.a.x * sx + sprite.b.x * sy - eye.x), (float) (sprite.at.y + sprite.a.y * sx + sprite.b.y * sy - eye.y),
                            (float) (sprite.at.z + sprite.a.z * sx + sprite.b.z * sy - eye.z))
                        .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(alpha * 255)).texture(sx < 0 ? u : u + 0.125f, sy < 0 ? v + 0.25f : v)
                        .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0, 1, 0);
                }
            }
        }
        sprites.clear();
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
    }

    /* ---------- Kill-Effekte an der echten Gestalt: Karten zerschneiden sie, oder sie gefriert und zerspringt ---------- */

    /** Aufgenommene Gestalt eines Kills; ground = Boden unter ihr */
    private static final class Remains {
        /** Körperteile von oben nach unten, und jedes in Stücken */
        List<Body.Piece> parts;
        final List<List<Body.Piece>> shards = new ArrayList<>();
        double ground;
    }

    private record Fallen(long born, int id, String style) {}
    private final java.util.Map<Fallen, Remains> fallen = new java.util.LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Fallen, Remains> eldest) {
            return size() > 24;
        }
    };

    private Remains capture(Kill kill, String style) {
        Remains remains = new Remains();
        remains.parts = new ArrayList<>(Body.capture(kill.entity, context.worldState().cameraRenderState));
        remains.parts.sort(java.util.Comparator.comparingDouble(p -> -Math.round(p.centre().y * 10) - Math.abs(p.centre().x) * 0.1));
        Random seed = new Random(kill.born);
        for (Body.Piece part : remains.parts) {
            if (style.equals("icestatue")) remains.shards.add(Body.chunks(part, (float) Math.max(0.17, kill.height * 0.09)));
            else remains.shards.add(part.half().y > 0.28f ? Body.cut(part, 1, part.centre().y + part.half().y * (seed.nextFloat() - 0.5f) * 0.6f) : List.of(part));
        }
        Vec3d from = kill.base.add(0, 0.3, 0);
        var hit = kill.entity.getEntityWorld().raycast(new net.minecraft.world.RaycastContext(from, from.add(0, -12, 0), net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
            net.minecraft.world.RaycastContext.FluidHandling.NONE, kill.entity));
        remains.ground = hit.getPos().y;
        return remains;
    }

    private void remains(Kill kill, String style, double phase, double size, int color, int color2) {
        Remains remains = fallen.computeIfAbsent(new Fallen(kill.born, kill.entity.getId(), style), key -> capture(kill, style));
        org.joml.Quaternionf facing = new org.joml.Quaternionf().rotateY((float) Math.toRadians(180 - kill.yaw));
        try {
            if (style.equals("cards")) cardKill(kill, remains, facing, phase * 4.6, size, color, color2);
            else iceStatue(kill, remains, facing, phase * 5.2, size, color, color2);
            buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
            if (kill.entity instanceof net.minecraft.entity.player.PlayerEntity p && wearsHat(p)) { // der Hut fällt mit dem Kopf und vergeht mit den Stücken
                boolean ice = style.equals("icestatue");
                double t = phase * (ice ? 5.2 : 4.6), since = Math.max(0, t - (ice ? 1.7 : 0.4)), top = kill.base.y + (kill.height + 0.08) * size + settings.number("hat.padding") / 100.0;
                hat(p, new Vec3d(kill.base.x, Math.max(remains.ground + 0.05, top - 5 * since * since), kill.base.z), (float) (1 - smooth(Math.clamp((t - (ice ? 4.4 : 3.9)) / 0.65, 0, 1))), false);
            }
        } finally {
            buffer = consumers.getBuffer(RenderLayers.eyes(GLOW)); // die Stücke haben eigene Ebenen
        }
    }

    private static Vec3d turned(org.joml.Quaternionf turn, org.joml.Vector3f v, double scale) {
        org.joml.Vector3f p = turn.transform(new org.joml.Vector3f(v)).mul((float) scale);
        return new Vec3d(p.x, p.y, p.z);
    }

    /** Stück since Sekunden nach dem Lösen: fliegt weg, überschlägt sich, landet flach, federt einmal nach; left = Rest seiner Größe */
    private static Body.Placed drop(Body.Piece piece, Kill kill, double ground, org.joml.Quaternionf facing, double size, double since, double push, double left, Random seed) {
        Vec3d rest = kill.base.add(turned(facing, piece.centre(), size));
        double angle = seed.nextDouble() * Math.PI * 2, out = push * (0.4 + seed.nextDouble() * 0.6), lift = push * (0.7 + seed.nextDouble());
        int flips = seed.nextInt(2);
        boolean across = seed.nextBoolean(), tall = piece.half().y > 1.25f * Math.max(piece.half().x, piece.half().z);
        double wayYaw = (seed.nextDouble() - 0.5) * 2;
        if (since <= 0) return new Body.Placed(piece, rest, facing, (float) size);
        Vec3d side = new Vec3d(rest.x - kill.base.x, 0, rest.z - kill.base.z);
        Vec3d v = side.lengthSquared() < 0.01 ? new Vec3d(Math.cos(angle) * out, lift, Math.sin(angle) * out)
            : side.normalize().multiply(out).add(Math.cos(angle) * out * 0.4, lift, Math.sin(angle) * out * 0.4);
        double floor = ground + (tall ? across ? piece.half().x : piece.half().z : piece.half().y) * size + 0.01, g = 13;
        double land = (lift + Math.sqrt(lift * lift + 2 * g * Math.max(0, rest.y - floor))) / g, t = Math.min(since, land), p = t / land;
        double bounce = since > land && since < land + 0.22 ? Math.sin((since - land) / 0.22 * Math.PI) * 0.05 : 0;
        // Endlage ist ein ganzes Vielfaches von 90 Grad: das Stück liegt auf einer Seite statt auf einer Kante
        float tilt = (float) ((tall ? Math.PI / 2 : 0) + flips * Math.PI * 2) * (float) p;
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotateY((float) (wayYaw * p)).mul(facing);
        if (across) turn.rotateZ(tilt); else turn.rotateX(tilt);
        double y = since < land ? rest.y + lift * t - g / 2 * t * t : Math.min(floor, rest.y);
        return new Body.Placed(piece, new Vec3d(rest.x + v.x * t, y + bounce, rest.z + v.z * t), turn, (float) (size * left));
    }

    /** Karten: ein Fächer schneidet durch die Gestalt, sie zerfällt samt Rüstung und Cosmetics in Stücke, die liegen bleiben und verglühen */
    private void cardKill(Kill kill, Remains remains, org.joml.Quaternionf facing, double t, double size, int color, int color2) {
        double height = kill.height * size, left = 1 - smooth(Math.clamp((t - 3.9) / 0.65, 0, 1));
        List<Body.Placed> pieces = new ArrayList<>();
        Random seed = new Random(kill.born);
        for (List<Body.Piece> part : remains.shards) for (Body.Piece piece : part)
            pieces.add(drop(piece, kill, remains.ground, facing, size, t - 0.38 - 0.3 * (1 - piece.centre().y / kill.height), 1.5, left, seed));
        if (left > 0.01) Body.draw(pieces, consumers, entry, eye, Body.PLAIN, Ui.mix(color, 0x101014, 0.25f));
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        if (left < 1 && left > 0) for (Body.Placed piece : pieces) orb(piece.at(), 0.34 * size * (1 - left * 0.4), Ui.mix(color, color2, 0.5f), (float) Math.sin(Math.PI * left) * 0.5f);
        int count = Math.round(6 + settings.number("killfx.density") / 100f * 8);
        for (int i = 0; i < count; i++) {
            double start = 0.5 * i / count, since = t - start, angle = seed.nextDouble() * Math.PI * 2, slope = (seed.nextDouble() - 0.5) * 0.5, spin = 14 + seed.nextDouble() * 10;
            Vec3d through = kill.base.add(0, height * (0.95 - 0.85 * i / count), 0), way = new Vec3d(Math.cos(angle), slope, Math.sin(angle)).normalize();
            if (since < 0) continue;
            double fly = Math.min(1, since / 0.34), beyond = 1 + seed.nextDouble() * 0.9, fall = Math.max(0, since - 0.34);
            Vec3d at = through.add(way.multiply(-3.4 + (3.4 + beyond) * fly));
            double low = remains.ground + 0.02 + 0.004 * i, y = Math.max(low, at.y - 0.9 * fall - 1.6 * fall * fall);
            boolean lies = y <= low;
            double sway = lies ? 0 : Math.sin(fall * 7 + i);
            var turn = new org.joml.Quaternionf().rotateY((float) (-angle + since * (fall > 0 ? 0 : spin) + (fall > 0 ? 0.34 * spin : 0)))
                .rotateX((float) (-Math.PI / 2 * (i % 3 == 0 ? -1 : 1) + sway * 0.7));
            card(new Vec3d(at.x + sway * 0.12, y, at.z), turn, 0.21 * size, i * 3 + (int) (kill.born % 7), (float) Math.min(1, left * 1.5));
            if (since < 0.6) { // Lichtstreif der fliegenden Karte und der Schnitt durch den Körper
                float glow = (float) (since < 0.34 ? 1 : 1 - (since - 0.34) / 0.26);
                for (int s = 1; s <= 12; s++) orb(at.subtract(way.multiply(s * 0.13 * fly)), 0.13 * size * (1 - s / 16.0), Ui.mix(color, 0xFFFFFF, 0.4f), 0.4f * glow * (1 - s / 13f));
                if (since > 0.2) {
                    Vec3d half = way.multiply(kill.width * size * 1.1);
                    line(through.subtract(half), through.add(half), 0.014 * size * glow, Ui.mix(color2, 0xFFFFFF, 0.6f), glow);
                }
            }
        }
    }

    /** Eisstatue: Frost kriecht von den Füßen hoch, die Gestalt erstarrt, bekommt Risse und zerspringt von oben nach unten: Kopf, Arme, Rumpf, Beine */
    private void iceStatue(Kill kill, Remains remains, org.joml.Quaternionf facing, double t, double size, int color, int color2) {
        double height = kill.height * size, front = kill.height * 1.2 * smooth(Math.min(1, t / 1.05)) - 0.1, left = 1 - smooth(Math.clamp((t - 4.4) / 0.75, 0, 1));
        int cold = Ui.mix(0xBFE6FF, color, 0.18f), parts = remains.parts.size();
        double first = 1.7, last = 3.1, shake = t > 1.35 && t < last ? 0.012 * Math.sin(t * 95) * smooth(Math.min(1, (t - 1.35) / 0.35)) : 0;
        Body.Tint tint = y -> Ui.mix(0xFFFFFF, 0x8FCBFF, 0.75f * (float) Math.clamp((front - y) / 0.25, 0, 1));
        Body.Tint cover = y -> Ui.alpha(Ui.mix(0xFFFFFF, cold, 0.4f), 0.92f * (float) Math.clamp((front - y) / 0.25, 0, 1));
        List<Body.Placed> whole = new ArrayList<>(), broken = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            double at = parts == 1 ? first : first + (last - first) * i / (parts - 1), since = t - at;
            Body.Piece part = remains.parts.get(i);
            Vec3d middle = kill.base.add(turned(facing, part.centre(), size));
            if (since < 0) {
                whole.add(new Body.Placed(part, middle.add(shake, 0, shake * 0.6), facing, (float) size));
                continue;
            }
            Random seed = new Random(kill.born + i);
            for (Body.Piece shard : remains.shards.get(i)) broken.add(drop(shard, kill, remains.ground, facing, size, since + 0.001, 2.3, left, seed));
            if (since < 0.5) { // Blitz und Eissplitter im Moment des Bruchs
                float flash = (float) (1 - since / 0.5);
                buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
                orb(middle, (0.5 + since) * size, cold, 0.55f * flash * flash);
                for (int k = 0; k < 14; k++) {
                    Vec3d dir = new Vec3d(seed.nextGaussian(), seed.nextGaussian() * 0.7 + 0.3, seed.nextGaussian()).normalize();
                    Vec3d p = middle.add(dir.multiply((0.2 + 2.2 * since) * size)).add(0, -2.5 * since * since, 0);
                    line(p, p.add(dir.multiply(0.16 * size * flash)), 0.025 * size, 0xFFFFFF, flash);
                }
            }
        }
        if (left > 0.01) {
            List<Body.Placed> all = new ArrayList<>(whole);
            all.addAll(broken);
            Body.draw(all, consumers, entry, eye, tint, 0xD6F0FF);
            Body.ice(whole, consumers, entry, eye, cover, 0.13f, t > 1.35);
            Body.ice(broken, consumers, entry, eye, cover, 0.035f, false);
        }
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        // Reif am Boden: wachsender Ring, Eiszacken um die Füße, kalter Dunst
        Vec3d floor = new Vec3d(kill.base.x, remains.ground + 0.03, kill.base.z);
        double grow = smooth(Math.min(1, t / 0.8)), reach = (0.55 + kill.width) * size * grow;
        float gone = (float) left;
        circle(floor, reach, 0.05 * size, cold, 0.8f * gone);
        circle(floor, reach * 0.72, 0.025 * size, 0xFFFFFF, 0.5f * gone);
        textured(floor.add(-reach * 1.5, 0, -reach * 1.5), floor.add(reach * 1.5, 0, -reach * 1.5), floor.add(reach * 1.5, 0, reach * 1.5), floor.add(-reach * 1.5, 0, reach * 1.5), cold, 0.55f * gone, 0f, 0f, 0.5f, 1f);
        Random seed = new Random(kill.born);
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9 + seed.nextDouble() * 0.4, r = reach * (0.75 + seed.nextDouble() * 0.3), tall = (0.12 + seed.nextDouble() * 0.16) * size * grow * left;
            if (tall > 0.01) shard(floor.add(Math.cos(a) * r, tall * 0.5, Math.sin(a) * r), new Vec3d(Math.cos(a) * 0.5, 1, Math.sin(a) * 0.5).normalize(), a, tall, Ui.mix(cold, color2, 0.3f), false);
        }
        for (int i = 0; i < 16; i++) {
            double q = (t * (0.25 + seed.nextDouble() * 0.2) + seed.nextDouble()) % 1, a = seed.nextDouble() * Math.PI * 2 + t * 0.5, r = reach * (0.5 + q * 0.7);
            orb(floor.add(Math.cos(a) * r, q * height * 0.55, Math.sin(a) * r), 0.32 * size, cold, 0.16f * (float) Math.sin(Math.PI * q) * gone);
            if (t > 0.6 && t < last && Math.floorMod((int) (t * 9) + i * 5, 16) == 0) // Funkeln auf dem Eis
                orb(kill.base.add(Math.cos(a) * kill.width * 0.5 * size, height * ((i * 0.618) % 1), Math.sin(a) * kill.width * 0.5 * size), 0.1 * size, 0xFFFFFF, 0.9f);
        }
    }

    /* ---------- Zaubertisch-Zeichen: schwebende Schrift des Spiels (minecraft:alt), gesammelt und am Ende gezeichnet ---------- */

    private record Rune(Vec3d at, double height, int rgb, float alpha, int letter, float roll) {}
    private final List<Rune> runes = new ArrayList<>();
    private static final net.minecraft.text.Text[] LETTERS = new net.minecraft.text.Text[26];
    static {
        var style = net.minecraft.text.Style.EMPTY.withFont(new net.minecraft.text.StyleSpriteSource.Font(net.minecraft.util.Identifier.ofVanilla("alt")));
        for (int i = 0; i < 26; i++) LETTERS[i] = net.minecraft.text.Text.literal(String.valueOf((char) ('a' + i))).setStyle(style);
    }

    private void rune(Vec3d at, double height, int rgb, float alpha, int letter, float roll) {
        if (recording != null) { // Vorschau: die Spielschrift lässt sich nicht als Viereck aufnehmen, ein gezeichnetes Zeichen steht dafür
            if (alpha >= 0.03f) symbol(false, Math.floorMod(letter, 26), at, height * 0.5, roll, rgb, Math.min(1, alpha));
            return;
        }
        if (alpha < 0.03f || runes.size() >= 400 || outside(at.x, at.y, at.z, height)) return;
        runes.add(new Rune(at, height, rgb, Math.min(1, alpha), Math.floorMod(letter, 26), roll));
    }

    private void drawRunes() {
        var font = MinecraftClient.getInstance().textRenderer;
        org.joml.Quaternionf facing = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        for (Rune r : runes) {
            float scale = (float) (r.height() / 8);
            org.joml.Matrix4f matrix = new org.joml.Matrix4f(entry.getPositionMatrix())
                .translate((float) (r.at().x - eye.x), (float) (r.at().y - eye.y), (float) (r.at().z - eye.z)).rotate(facing).rotateZ(r.roll()).scale(scale, -scale, scale);
            font.draw(LETTERS[r.letter()], -font.getWidth(LETTERS[r.letter()]) / 2f, -4, Math.max(4, Math.round(r.alpha() * 255)) << 24 | r.rgb() & 0xFFFFFF, false, matrix, consumers,
                net.minecraft.client.font.TextRenderer.TextLayerType.NORMAL, 0, 0xF000F0);
        }
        runes.clear();
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW)); // die Schrift hat den Puffer abgeschlossen
    }

    /* ---------- Hand-Aura: Teilchen schweben um die Hand, jedes mit eigener Bahn, alles aus Zeit und Nummer ---------- */

    private void handAura(MinecraftClient client, float tickDelta, long now) {
        var player = client.player;
        String which = settings.get("handaura.which");
        boolean mainRight = player.getMainArm() == net.minecraft.util.Arm.RIGHT, first = client.options.getPerspective().isFirstPerson();
        for (int hand = 0; hand < 2; hand++) { // 0 = Haupthand, 1 = Nebenhand
            if (which.equals("haoff") && hand == 0 || which.equals("hamain") && hand == 1) continue;
            if (settings.on("handaura.haitem") && (hand == 0 ? player.getMainHandStack() : player.getOffHandStack()).isEmpty()) continue;
            int side = (hand == 0) == mainRight ? 1 : -1;
            Vec3d centre;
            double reach;
            if (first) {
                // Die Hand zeichnet das Spiel immer mit 70° Blickwinkel: ihre Lage auf das Sichtfeld der Welt umrechnen
                double k = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2) / Math.tan(Math.toRadians(35));
                centre = eye.add(forward.multiply(0.8)).add(right.multiply(side * 0.74 * k)).add(up.multiply(-0.22 * k));
                reach = 0.32 * k;
            } else {
                double yaw = Math.toRadians(player.getLerpedPos(tickDelta) == null ? 0 : net.minecraft.util.math.MathHelper.lerpAngleDegrees(tickDelta, player.lastBodyYaw, player.bodyYaw));
                centre = player.getLerpedPos(tickDelta).add(-Math.cos(yaw) * 0.42 * side, 0.85, -Math.sin(yaw) * 0.42 * side).add(new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)).multiply(0.2));
                reach = 0.5;
            }
            aura(centre, reach, hand, now);
        }
    }

    private void aura(Vec3d centre, double reach, int hand, long now) {
        String style = settings.get("handaura.style");
        int count = Math.round(settings.number("handaura.amount")), one = settings.color("handaura.color"), two = settings.color("handaura.color2");
        double time = (now % 10_000_000L) / 1000.0 * settings.number("handaura.speed") / 100.0, size = reach * settings.number("handaura.size") / 100.0;
        if (handFigure(style, centre, reach, size, count, one, two, time, hand)) return;
        for (int i = 0; i < count; i++) {
            int seed = i * 2 + hand;
            double life = time * (0.22 + 0.16 * hash(seed, 61)) + hash(seed, 62), t = life % 1;
            int turn = (int) Math.floor(life); // jede Runde ein neuer Ort und ein neues Zeichen
            double a = hash(seed + turn * 131, 63) * Math.PI * 2, r = (0.45 + 0.75 * hash(seed + turn * 131, 64)) * reach, z = (hash(seed + turn * 131, 65) - 0.5) * reach * 0.5;
            float alpha = (float) Math.min(1, Math.sin(Math.PI * t) * 1.6);
            int color = Ui.mix(one, two, (float) hash(seed + turn * 131, 66));
            Vec3d at = centre.add(right.multiply(Math.cos(a) * r + Math.sin(time * 1.3 + i) * reach * 0.06)).add(up.multiply(Math.sin(a) * r * 0.9 + (t - 0.5) * reach * 0.5)).add(forward.multiply(z));
            switch (style) {
                case "stars" -> sparkle(at, size * 0.1, color, alpha);
                case "hearts" -> heart(at, size * 0.11, color, alpha);
                case "embers" -> orb(at.add(up.multiply(t * reach * 0.4)), size * 0.09, Ui.mix(color, 0xFFB040, 0.5f), alpha * (float) (0.7 + 0.3 * Math.sin(now / 60.0 + i)));
                case "snow" -> orb(at.add(up.multiply(-t * reach * 0.7)), size * 0.085, Ui.mix(color, 0xFFFFFF, 0.5f), alpha);
                case "orbit" -> { // Punkte ziehen auf zwei geneigten Ringen um die Hand
                    double b = time * 1.8 + Math.PI * 2 * i / count, tilt = i % 2 == 0 ? 0.5 : -0.5;
                    Vec3d ring = centre.add(right.multiply(Math.cos(b) * reach)).add(up.multiply(Math.sin(b) * reach * 0.35 + Math.cos(b) * reach * tilt)).add(forward.multiply(Math.sin(b) * reach * 0.4));
                    orb(ring, size * 0.1, i % 2 == 0 ? one : two, 0.9f);
                    orb(ring, size * 0.24, i % 2 == 0 ? one : two, 0.18f);
                }
                default -> rune(at, size * (0.2 + 0.16 * hash(seed, 67)), color, alpha, (int) (hash(seed + turn * 131, 68) * 26), (float) ((hash(seed + turn, 69) - 0.5) * 0.5));
            }
        }
    }

    /** Hand-Auren als ganze Figur statt einzelner Teilchen; true = gezeichnet */
    private boolean handFigure(String style, Vec3d c, double reach, double size, int count, int one, int two, double time, int hand) {
        switch (style) {
            case "hawisp" -> { // Seelenfeuer: schmale Flammen steigen auf und kräuseln sich
                for (int i = 0; i < count; i++) {
                    double t = (time * (0.45 + 0.25 * hash(i, 71)) + hash(i, 72)) % 1, a = hash(i, 73) * Math.PI * 2 + time * 0.3, r = reach * (0.25 + 0.5 * hash(i, 74));
                    Vec3d foot = c.add(right.multiply(Math.cos(a) * r)).add(forward.multiply(Math.sin(a) * r * 0.5)).add(up.multiply(-reach * 0.45 + t * reach * 0.9)), last = foot;
                    float alpha = (float) Math.pow(Math.sin(Math.PI * t), 1.2);
                    for (int k = 1; k <= 6; k++) {
                        double q = k / 6.0;
                        Vec3d next = foot.add(up.multiply(q * size * 0.75)).add(right.multiply(Math.sin(time * 5 + i * 2 + q * 4) * q * size * 0.12));
                        line(last, next, size * 0.16 * (1 - q * 0.85), Ui.mix(two, one, (float) q), alpha * 0.42f * (float) (1 - q * 0.6));
                        line(last, next, size * 0.06 * (1 - q * 0.8), Ui.mix(one, 0xFFFFFF, 0.5f), alpha * 0.9f * (float) (1 - q));
                        last = next;
                    }
                }
            }
            case "hasigil" -> { // Siegel: zwei gegenläufige Ringe mit Sechsstern und Zeichen, liegt hinter der Hand
                double r = reach * 1.05 * size / reach, spin = time * 0.5;
                for (int k = 0; k < 2; k++) facingRing(c, r * (k == 0 ? 1 : 0.76), size * 0.022, k == 0 ? one : two, 0.85f, 0);
                for (int s = 0; s < 2; s++) for (int k = 0; k < 3; k++) {
                    double a = spin + s * Math.PI / 3 + k * Math.PI * 2 / 3, b = a + Math.PI * 2 / 3;
                    line(polar(c, r * 0.76, a), polar(c, r * 0.76, b), size * 0.018, s == 0 ? one : two, 0.75f);
                }
                for (int k = 0; k < 12; k++) rune(polar(c, r * 0.88, -spin * 0.8 + k * Math.PI / 6), size * 0.13, k % 2 == 0 ? one : two, 0.95f, k * 7 + hand, 0);
                orb(c, r * 1.1, two, 0.12f);
            }
            case "haribbon" -> { // zwei Seidenbänder winden sich um die Hand
                for (int s = 0; s < 2; s++) {
                    Vec3d last = null;
                    for (int k = 0; k <= 40; k++) {
                        double q = k / 40.0, a = q * Math.PI * 3 + time * 1.6 + s * Math.PI, r = reach * (0.55 + 0.3 * Math.sin(q * Math.PI));
                        Vec3d p = c.add(right.multiply(Math.cos(a) * r)).add(forward.multiply(Math.sin(a) * r * 0.6)).add(up.multiply((q - 0.5) * reach * 1.7));
                        float alpha = (float) Math.sin(Math.PI * q);
                        if (last != null) {
                            line(last, p, size * 0.17, s == 0 ? one : two, alpha * 0.25f);
                            line(last, p, size * 0.055, Ui.mix(s == 0 ? one : two, 0xFFFFFF, 0.3f), alpha * 0.95f);
                        }
                        last = p;
                    }
                }
            }
            case "hapetals" -> { // Blütenblätter treiben im Kreis und taumeln
                for (int i = 0; i < count; i++) {
                    double t = (time * (0.16 + 0.1 * hash(i, 81)) + hash(i, 82)) % 1, a = hash(i, 83) * 6.28 + time * (0.5 + 0.4 * hash(i, 84)), r = reach * (0.5 + 0.5 * hash(i, 85));
                    Vec3d p = c.add(right.multiply(Math.cos(a) * r)).add(forward.multiply(Math.sin(a) * r * 0.5)).add(up.multiply((0.6 - t * 1.2) * reach));
                    petal(p, time * 2 + i, size * 0.13 * (0.8 + 0.5 * hash(i, 86)), Ui.mix(one, two, (float) hash(i, 87)), (float) Math.min(1, Math.sin(Math.PI * t) * 1.8));
                }
            }
            case "haarc" -> { // Lichtbögen springen zwischen Punkten um die Hand
                long step = (long) (time * 11);
                for (int i = 0; i < Math.max(2, count / 4); i++) {
                    int seed = (int) (step + i * 5) / 2 * 31 + i * 97 + hand;
                    double a = hash(seed, 91) * 6.28, b = a + 0.9 + hash(seed, 92) * 1.6;
                    Vec3d from = polar(c, reach * 0.8, a), to = polar(c, reach * 0.85, b), last = from;
                    for (int k = 1; k <= 7; k++) {
                        double q = k / 7.0, off = k == 7 ? 0 : (hash(seed + k, 93) - 0.5) * reach * 0.3;
                        Vec3d p = from.lerp(to, q).add(up.multiply(off)).add(right.multiply(off * 0.6)).add(c.subtract(from.lerp(to, q)).multiply(-0.25 * Math.sin(Math.PI * q)));
                        line(last, p, size * 0.11, two, 0.3f);
                        line(last, p, size * 0.03, Ui.mix(one, 0xFFFFFF, 0.6f), 1);
                        last = p;
                    }
                    orb(from, size * 0.1, two, 0.6f);
                    orb(to, size * 0.1, two, 0.6f);
                }
            }
            case "hashards" -> { // kleine Glaskörper kreisen und drehen sich
                for (int i = 0; i < Math.max(3, count / 3); i++) {
                    double a = time * 0.8 + i * Math.PI * 2 / Math.max(3, count / 3), r = reach * (0.75 + 0.15 * Math.sin(time * 1.4 + i));
                    glassCube(c.add(right.multiply(Math.cos(a) * r)).add(forward.multiply(Math.sin(a) * r * 0.55)).add(up.multiply(Math.sin(time * 1.1 + i * 2) * reach * 0.35)),
                        size * (0.06 + 0.04 * hash(i, 95)), time * 1.2 + i, time * 0.8 + i * 2, i % 2 == 0 ? one : two, 0.95f);
                }
            }
            case "hamist" -> { // weicher, farbiger Nebel wälzt sich um die Hand
                for (int i = 0; i < count; i++) {
                    double t = (time * (0.2 + 0.1 * hash(i, 101)) + hash(i, 102)) % 1, a = hash(i, 103) * 6.28 + time * 0.4, r = reach * (0.2 + 0.7 * t);
                    orb(c.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r * 0.7 + t * reach * 0.25)), size * (0.35 + 0.5 * t), Ui.mix(one, two, (float) hash(i, 104)), (float) Math.sin(Math.PI * t) * 0.2f);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Punkt auf einem Kreis, der zur Kamera zeigt */
    private Vec3d polar(Vec3d c, double r, double a) {
        return c.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r));
    }

    /** Glatter Ring zur Kamera; gap > 0 lässt vier Lücken */
    private void facingRing(Vec3d c, double r, double width, int color, float alpha, double gap) {
        for (int i = 0; i < 64; i++) {
            if (gap > 0 && i % 16 < gap * 16) continue;
            line(polar(c, r, Math.PI * 2 * i / 64), polar(c, r, Math.PI * 2 * (i + 1) / 64), width, color, alpha);
        }
    }

    /** Blütenblatt: Tropfenform aus vier Flächen, taumelt mit turn */
    private void petal(Vec3d p, double turn, double size, int color, float alpha) {
        if (alpha < 0.02f || outside(p.x, p.y, p.z, size)) return;
        Vec3d a = new Vec3d(Math.cos(turn), Math.sin(turn * 0.7) * 0.8, Math.sin(turn)).normalize(), b = a.crossProduct(new Vec3d(Math.sin(turn * 0.6), 1, Math.cos(turn * 0.5))).normalize();
        Vec3d tip = p.add(a.multiply(size)), foot = p.subtract(a.multiply(size)), wide = p.add(a.multiply(size * 0.3));
        int light = Ui.mix(color, 0xFFFFFF, 0.45f);
        for (int s = -1; s <= 1; s += 2) quad(foot, wide.add(b.multiply(s * size * 0.55)), tip.subtract(a.multiply(size * 0.12)).add(b.multiply(s * size * 0.18)), p, s < 0 ? color : light, alpha, alpha * 0.8f);
    }

    /** Magischer Kreis auf dem Boden: Doppelring, Sechsstern, Zeichen dazwischen */
    private void groundSigil(Vec3d c, double r, double spin, int one, int two, float alpha) {
        if (alpha < 0.02f) return;
        groundRing(c, r, 0.045 * r, one, alpha);
        groundRing(c, r * 0.78, 0.025 * r, two, alpha * 0.9f);
        groundRing(c, r * 0.36, 0.025 * r, one, alpha * 0.8f);
        for (int s = 0; s < 2; s++) for (int k = 0; k < 3; k++) {
            double a = spin + s * Math.PI / 3 + k * Math.PI * 2 / 3, b = a + Math.PI * 2 / 3, q = r * 0.78;
            line(c.add(Math.cos(a) * q, 0.04, Math.sin(a) * q), c.add(Math.cos(b) * q, 0.04, Math.sin(b) * q), 0.028 * r, s == 0 ? one : two, alpha * 0.85f);
        }
        for (int k = 0; k < 12; k++) {
            double a = -spin * 0.7 + k * Math.PI / 6;
            rune(c.add(Math.cos(a) * r * 0.89, 0.1 * r, Math.sin(a) * r * 0.89), 0.16 * r, k % 2 == 0 ? one : two, alpha, k * 7, 0);
        }
    }

    /* ---------- Vögel ---------- */

    /**
     * Vogelart: Farben (Rücken, Flügel, Bauch, Schnabel, Flügelspitzen), Größe, Spannweite, Flügelschlag, Gleitflug,
     * Schwanzlänge und Form der Flügelspitze (vorne, hinten; spitz bei Falken, rund bei Eulen)
     */
    private record BirdKind(int back, int wing, int belly, int beak, int tip, double size, double span, double flap, boolean glide, double tail,
                            double tipFront, double tipBack, double nose) {}

    private static final java.util.Map<String, BirdKind> BIRDS = java.util.Map.of(
        "ravens", new BirdKind(0x17171C, 0x1C1C26, 0x101014, 0x2A2A2E, 0x121218, 1.0, 1.3, 1.0, true, 0.3, -0.06, -0.24, 0.48),
        "crows", new BirdKind(0x26262B, 0x2E2E34, 0x1C1C20, 0x333336, 0x202024, 0.75, 1.05, 1.45, false, 0.24, -0.04, -0.22, 0.46),
        "gulls", new BirdKind(0xF2F2F2, 0xBCC3CB, 0xFFFFFF, 0xF2C14E, 0x26262A, 0.9, 1.65, 0.8, true, 0.2, -0.12, -0.22, 0.46),
        "falcons", new BirdKind(0x6E5C48, 0x5A4A3A, 0xE8DCC8, 0xE0B040, 0x3E342A, 0.8, 1.3, 1.6, true, 0.26, -0.2, -0.26, 0.46),
        "owls", new BirdKind(0x9B7B55, 0x8A6A45, 0xE6D2B0, 0x5A4A30, 0x6E5436, 0.95, 1.35, 0.7, true, 0.14, 0.0, -0.22, 0.34),
        "doves", new BirdKind(0xEDEDED, 0xDADADD, 0xFFFFFF, 0xE8A0A0, 0xBDBDC2, 0.6, 1.0, 1.8, false, 0.22, -0.04, -0.2, 0.42));
    private static final List<String> BIRD_ORDER = List.of("ravens", "crows", "gulls", "falcons", "owls", "doves");

    /**
     * Vögel ziehen in kleinen Trupps durch die ganze Gegend, jeder Trupp auf eigener, geschwungener Bahn. Die Bahn hängt an der
     * Welt, nicht am Spieler; was am Rand des Gebiets hinausfliegt, kommt gegenüber wieder herein (weit weg und klein, also unauffällig).
     * Alles folgt aus Zeit und Nummer. Gezeichnet deckend mit Licht-Schattierung, damit dunkle Raben als Raben zu sehen sind.
     */
    private double birdLevel = Double.NaN;

    private void birds(MinecraftClient client, float tickDelta, long now) {
        Vec3d player = client.player.getLerpedPos(tickDelta);
        birdLevel = Math.abs(player.y - birdLevel) < 60 ? birdLevel + (player.y - birdLevel) * 0.01 : player.y; // Sprünge des Spielers nicht mitmachen
        player = new Vec3d(player.x, birdLevel, player.z);
        String species = settings.get("birds.species");
        boolean mono = settings.get("birds.look").equals("mono"), flapping = settings.on("birds.flap");
        int monoColor = settings.color("birds.color");
        double height = settings.number("birds.height"), area = 80 + settings.number("birds.radius") * 5;
        // Anzahl gilt je 100 x 100 Blöcke: so ist in jeder Richtung etwas zu sehen, egal wie groß das Gebiet ist
        int count = (int) Math.min(150, settings.number("birds.amount") * Math.max(1, area * area / 10_000));
        double speed = 6 * settings.number("birds.speed") / 100.0, flapRate = settings.number("birds.flapspeed") / 100.0;
        double time = (now % 3_600_000L) / 1000.0;
        buffer = consumers.getBuffer(RenderLayers.entityTranslucent(GLOW));
        try {
            for (int i = 0; i < count; i++) {
                int flock = i / 3, member = i % 3;
                BirdKind kind = BIRDS.get(species.equals("mix") ? BIRD_ORDER.get(flock % BIRD_ORDER.size()) : species);
                if (kind == null) kind = BIRDS.get("ravens");
                double heading = hash(flock, 201) * Math.PI * 2, pace = speed * (0.75 + 0.5 * hash(flock, 202));
                double turn = 0.10 + 0.08 * hash(flock, 203), swing = pace * 0.9 / turn, phase = hash(flock, 204) * 20 - member * 0.25;
                // geradeaus entlang heading, dazu eine weite Schlangenlinie quer dazu; deren Steigung ergibt die Blickrichtung
                double run = pace * time, side = swing * Math.sin(time * turn + phase), slope = swing * turn * Math.cos(time * turn + phase) / pace;
                double cos = Math.cos(heading), sin = Math.sin(heading);
                double back = member * 1.7 + hash(i, 205), wide = (member == 0 ? 0 : member == 1 ? 1.6 : -1.7) + hash(i, 206) * 0.8;
                double x = hash(flock, 207) * area + cos * (run - back) - sin * (side + wide), z = hash(flock, 208) * area + sin * (run - back) + cos * (side + wide);
                double dx = Math.floorMod((long) Math.floor((x - player.x + area / 2) * 1024), (long) (area * 1024)) / 1024.0 - area / 2;
                double dz = Math.floorMod((long) Math.floor((z - player.z + area / 2) * 1024), (long) (area * 1024)) / 1024.0 - area / 2;
                double edge = Math.min(1, (area / 2 - Math.max(Math.abs(dx), Math.abs(dz))) / 10); // am Rand klein werden statt aufzuploppen
                double lift = height * (0.65 + 0.7 * hash(flock, 209)) + Math.sin(time * 0.35 + flock * 2.1) * 2.5 + hash(i, 210) * 1.2;
                Vec3d at = player.add(dx, lift, dz);
                double scale = 1.4 * kind.size() * (0.9 + 0.2 * hash(i, 211)) * edge;
                if (scale < 0.05 || at.squaredDistanceTo(eye) > 200 * 200 || outside(at.x, at.y, at.z, scale * kind.span())) continue;
                Vec3d forwardDir = new Vec3d(cos - sin * slope, Math.cos(time * 0.35 + flock * 2.1) * 0.12, sin + cos * slope).normalize();
                double bank = -0.55 * Math.sin(time * turn + phase); // in die Kurve legen
                // Flügelschlag; Gleiter schlagen nur zeitweise und segeln dazwischen
                double beat = time * flapRate * kind.flap() * Math.PI * 2 * 1.6 + i;
                double amount = !flapping ? 0 : kind.glide() ? Math.max(0.06, smooth(0.5 + 0.5 * Math.sin(time * 0.25 + i * 1.3))) : 1;
                double wing = amount * 0.75 * Math.sin(beat) + 0.08, outer = wing + amount * 0.45 * Math.sin(beat - 0.9);
                bird(kind, mono, monoColor, at, forwardDir, bank, scale, wing, outer);
            }
        } finally {
            // neu holen statt merken: Schichtwechsel (und die Geisterfigur) schließen den alten Puffer ab
            if (recording == null) buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        }
    }

    private static double smooth(double x) {
        return x * x * (3 - 2 * x);
    }

    /** Ein Vogel aus Dreiecken: spindelförmiger Körper, Schnabel, Schwanzfächer, Flügel aus Innen- und Außenteil */
    private void bird(BirdKind kind, boolean mono, int monoColor, Vec3d at, Vec3d fwd, double bank, double scale, double wing, double outer) {
        Vec3d side = fwd.crossProduct(new Vec3d(0, 1, 0)).normalize(), upDir = side.crossProduct(fwd).normalize();
        Vec3d s = side.multiply(Math.cos(bank)).add(upDir.multiply(Math.sin(bank))), u = upDir.multiply(Math.cos(bank)).subtract(side.multiply(Math.sin(bank)));
        int back = mono ? monoColor : kind.back(), wingColor = mono ? Ui.mix(monoColor, 0, 0.15f) : kind.wing(), belly = mono ? Ui.mix(monoColor, 0xFFFFFF, 0.2f) : kind.belly();
        int beak = mono ? Ui.mix(monoColor, 0, 0.4f) : kind.beak(), tip = mono ? Ui.mix(monoColor, 0, 0.3f) : kind.tip();
        birdAt = at;
        birdX = fwd.multiply(scale);
        birdY = u.multiply(scale);
        birdZ = s.multiply(scale);
        WorldFx p = this;
        double nose = kind.nose();
        Vec3d head = p.at(nose, 0.02, 0), tail = p.at(-0.34, 0, 0), top = p.at(0.06, 0.11, 0), bottom = p.at(0.06, -0.1, 0), left = p.at(0.06, 0, -0.1), right = p.at(0.06, 0, 0.1);
        tri(head, top, right, back); tri(head, left, top, back); tri(head, right, bottom, belly); tri(head, bottom, left, belly);
        tri(tail, right, top, back); tri(tail, top, left, back); tri(tail, bottom, right, belly); tri(tail, left, bottom, belly);
        Vec3d beakTip = p.at(nose + 0.11, -0.005, 0);
        tri(p.at(nose - 0.01, 0.035, 0), p.at(nose - 0.01, -0.02, -0.025), beakTip, beak);
        tri(p.at(nose - 0.01, 0.035, 0), beakTip, p.at(nose - 0.01, -0.02, 0.025), beak);
        // Schwanz: Fächer nach hinten
        double tl = kind.tail();
        tri(p.at(-0.3, 0.01, -0.035), p.at(-0.3 - tl, 0.0, -0.11), p.at(-0.3 - tl, 0.0, 0.11), back);
        tri(p.at(-0.3, 0.01, -0.035), p.at(-0.3 - tl, 0.0, 0.11), p.at(-0.3, 0.01, 0.035), back);
        // Flügel: Schulter am Körper, Ellbogen (gehoben um wing), Spitze (gehoben um outer, nach hinten gezogen)
        double inner = kind.span() * 0.42, rest = kind.span() * 0.5;
        for (int sign : new int[] {-1, 1}) {
            double ez = 0.08 + Math.cos(wing) * inner, ey = Math.sin(wing) * inner;
            double tz = ez + Math.cos(outer) * rest, ty = ey + Math.sin(outer) * rest;
            Vec3d rootFront = p.at(0.14, 0.03, sign * 0.07), rootBack = p.at(-0.14, 0.03, sign * 0.07);
            Vec3d elbowFront = p.at(0.1, ey + 0.03, sign * ez), elbowBack = p.at(-0.18, ey + 0.03, sign * ez);
            Vec3d tipFront = p.at(kind.tipFront(), ty + 0.03, sign * tz), tipBack = p.at(kind.tipBack(), ty + 0.03, sign * (tz - 0.04));
            tri(rootFront, elbowFront, elbowBack, wingColor);
            tri(rootFront, elbowBack, rootBack, wingColor);
            tri(elbowFront, tipFront, tipBack, tip);
            tri(elbowFront, tipBack, elbowBack, Ui.mix(wingColor, tip, 0.35f));
        }
    }

    private Vec3d birdAt = Vec3d.ZERO, birdX = Vec3d.ZERO, birdY = Vec3d.ZERO, birdZ = Vec3d.ZERO;

    /** Ort im Vogel: x nach vorn, y nach oben, z zur Seite (in Vogelgrößen) */
    private Vec3d at(double x, double y, double z) {
        return birdAt.add(birdX.multiply(x)).add(birdY.multiply(y)).add(birdZ.multiply(z));
    }

    /** Dreieck mit Schattierung aus der Richtung zum Himmel (oben hell, unten dunkel) */
    private void tri(Vec3d a, Vec3d b, Vec3d c, int rgb) {
        Vec3d n = b.subtract(a).crossProduct(c.subtract(a));
        double len = n.length();
        float light = len < 1e-9 ? 0.8f : (float) (0.55 + 0.45 * Math.abs(n.y / len));
        int shaded = Ui.mix(0, rgb, light);
        quad(a, b, c, c, shaded, 1f, 1f);
    }

    /* ---------- Zeichenhilfen (Weltkoordinaten) ---------- */

    /**
     * Alles wird in der Augen-Ebene gezeichnet (leuchtet ohne Licht, durchscheinend, Tiefentest) mit einer
     * weichen Textur: links ein runder Schein, in der Mitte ein Linienprofil mit glatten Kanten, rechts weiß für Flächen.
     * So bleiben Kanten auch mit Shaderpacks sauber, und kein Rand um die Lichter wird sichtbar.
     */
    private static final net.minecraft.util.Identifier GLOW = net.minecraft.util.Identifier.of("whitevisuals", "textures/effect/glow.png");

    /** Aufnahme statt Zeichnen (für feste Himmelskörper): x, y, z relativ zum Auge, Farbe, Deckkraft, u, v */
    private float[] recording;
    /** Iris-Shaderpack mit eigenem Bloom aktiv: unser künstliches Leuchten weglassen */
    private boolean bloomByShader;
    /** Der Himmel hat eigene, abgestimmte Helligkeiten */
    private boolean inSky;
    private int recorded;

    /** Farbabstimmung des Himmels (Tönung, Sättigung): gilt nur, solange skyPreset zeichnet */
    private boolean skyGraded;
    private int skyTint;
    private float skyTintStrength, skySaturation;

    /** Sättigung um die Helligkeit, dann Richtung Tönung (in der Helligkeit des Punkts) */
    private int skyGrade(int rgb) {
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float l = 0.2126f * r + 0.7152f * g + 0.0722f * b;
        r = l + (r - l) * skySaturation;
        g = l + (g - l) * skySaturation;
        b = l + (b - l) * skySaturation;
        // Ziel: Tönungsfarbe in der Helligkeit des Punkts (helles Weiß wird ganz zur Tönung, Schwarz bleibt schwarz)
        float tr = ((skyTint >> 16) & 255) / 255f, tg = ((skyTint >> 8) & 255) / 255f, tb = (skyTint & 255) / 255f, lift = Math.min(1, l * 1.25f);
        r += (tr * lift - r) * skyTintStrength;
        g += (tg * lift - g) * skyTintStrength;
        b += (tb * lift - b) * skyTintStrength;
        return (Math.round(Math.max(0, Math.min(1, r)) * 255) << 16) | (Math.round(Math.max(0, Math.min(1, g)) * 255) << 8) | Math.round(Math.max(0, Math.min(1, b)) * 255);
    }

    private void vertex(Vec3d p, int rgb, float alpha, float u, float v) {
        vertex(p.x, p.y, p.z, rgb, alpha, u, v);
    }

    /** Ecke in Weltkoordinaten (ohne neues Vec3d: viele tausend je Bild) */
    private void vertex(double px, double py, double pz, int rgb, float alpha, float u, float v) {
        if (skyGraded && recording == null) rgb = skyGrade(rgb);
        float x = (float) (px - eye.x), y = (float) (py - eye.y), z = (float) (pz - eye.z);
        if (recording != null) {
            if (recorded + 7 > recording.length) recording = java.util.Arrays.copyOf(recording, recording.length * 2);
            recording[recorded++] = x;
            recording[recorded++] = y;
            recording[recorded++] = z;
            recording[recorded++] = Float.intBitsToFloat(rgb);
            recording[recorded++] = alpha;
            recording[recorded++] = u;
            recording[recorded++] = v;
            return;
        }
        // Shaderpacks rechnen blasse Leuchtschichten fast weg (Tonwertkurve, Bloom): dort alles Zarte deutlich anheben
        if (bloomByShader && !inSky && alpha < 1) alpha = 1 - (1 - alpha) * (1 - alpha) * (1 - 0.45f * alpha);
        buffer.vertex(entry, x, y, z)
            .color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Math.round(Math.max(0, Math.min(1, alpha)) * 255))
            .texture(u, v).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0, 1, 0);
        if (depthCapture && depthOk) {
            if (depthCount + 7 > depthVertices.length) depthVertices = java.util.Arrays.copyOf(depthVertices, depthVertices.length * 2);
            depthVertices[depthCount++] = x;
            depthVertices[depthCount++] = y;
            depthVertices[depthCount++] = z;
            depthVertices[depthCount++] = Float.intBitsToFloat(rgb);
            depthVertices[depthCount++] = alpha;
            depthVertices[depthCount++] = u;
            depthVertices[depthCount++] = v;
        }
    }

    /** Fläche: weißer Teil der Textur */
    private void vertex(Vec3d p, int rgb, float alpha) {
        vertex(p, rgb, alpha, 0.906f, 0.5f);
    }

    /**
     * Liegt die Kugel (Mitte, Radius) ganz außerhalb des Sichtkegels? Dann wäre sie nicht zu sehen: nicht zeichnen.
     * Beim Aufnehmen für gebackene Texturen (Saturn) wird nie verworfen.
     */
    private boolean outside(double cx, double cy, double cz, double radius) {
        if (recording != null || halfView >= Math.PI) return false;
        double dx = cx - eye.x, dy = cy - eye.y, dz = cz - eye.z, d2 = dx * dx + dy * dy + dz * dz;
        if (d2 <= radius * radius) return false;
        double d = Math.sqrt(d2), s = radius / d;
        if (halfView >= Math.PI / 2 && s >= viewSin) return false; // = halfView + asin(s) >= PI, ohne asin
        double dot = (dx * forward.x + dy * forward.y + dz * forward.z) / d;
        return dot < viewCos * Math.sqrt(1 - s * s) - viewSin * s; // cos(halber Kegel + Winkelradius)
    }

    /** Viereck von beiden Seiten sichtbar, mit Deckkraft je Kante (a–b und c–d) */
    private void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, float first, float second) {
        first *= fxAlpha;
        second *= fxAlpha;
        if (first <= 0.002f && second <= 0.002f) return;
        double cx = (a.x + b.x + c.x + d.x) / 4, cy = (a.y + b.y + c.y + d.y) / 4, cz = (a.z + b.z + c.z + d.z) / 4;
        double r2 = Math.max(Math.max(sq(a, cx, cy, cz), sq(b, cx, cy, cz)), Math.max(sq(c, cx, cy, cz), sq(d, cx, cy, cz)));
        if (outside(cx, cy, cz, Math.sqrt(r2))) return;
        // Die Rückseite würde das Spiel ohnehin wegschneiden: nur die zur Kamera zeigende Reihenfolge senden
        depthOk = Math.max(first, second) >= 0.25f;
        if (facing(a, b, c, d)) {
            vertex(a, rgb, first); vertex(b, rgb, first); vertex(c, rgb, second); vertex(d, rgb, second);
        } else {
            vertex(d, rgb, second); vertex(c, rgb, second); vertex(b, rgb, first); vertex(a, rgb, first);
        }
    }

    private static double sq(Vec3d p, double x, double y, double z) {
        return (p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) + (p.z - z) * (p.z - z);
    }

    /** Zeigt das Viereck a-b-c-d mit seiner Vorderseite zur Kamera? Kreuz der Diagonalen, auch bei a = b */
    private boolean facing(Vec3d a, Vec3d b, Vec3d c, Vec3d d) {
        double ux = c.x - a.x, uy = c.y - a.y, uz = c.z - a.z, vx = d.x - b.x, vy = d.y - b.y, vz = d.z - b.z;
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        return nx * (eye.x - a.x) + ny * (eye.y - a.y) + nz * (eye.z - a.z) >= 0;
    }

    /** Wie textured mit Vec3d, nur mit Koordinaten (für orb und line, die sehr oft laufen) */
    private void textured(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                          double dx, double dy, double dz, int rgb, float alpha, float u0, float v0, float u1, float v1) {
        double ux = cx - ax, uy = cy - ay, uz = cz - az, vx = dx - bx, vy = dy - by, vz = dz - bz;
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        if (nx * (eye.x - ax) + ny * (eye.y - ay) + nz * (eye.z - az) >= 0) {
            vertex(ax, ay, az, rgb, alpha, u0, v1); vertex(bx, by, bz, rgb, alpha, u1, v1); vertex(cx, cy, cz, rgb, alpha, u1, v0); vertex(dx, dy, dz, rgb, alpha, u0, v0);
        } else {
            vertex(dx, dy, dz, rgb, alpha, u0, v0); vertex(cx, cy, cz, rgb, alpha, u1, v0); vertex(bx, by, bz, rgb, alpha, u1, v1); vertex(ax, ay, az, rgb, alpha, u0, v1);
        }
    }

    /** Viereck mit Texturausschnitt (u0..u1, v0..v1), von beiden Seiten */
    private void textured(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, float alpha, float u0, float v0, float u1, float v1) {
        if (facing(a, b, c, d)) {
            vertex(a, rgb, alpha, u0, v1); vertex(b, rgb, alpha, u1, v1); vertex(c, rgb, alpha, u1, v0); vertex(d, rgb, alpha, u0, v0);
        } else {
            vertex(d, rgb, alpha, u0, v0); vertex(c, rgb, alpha, u1, v0); vertex(b, rgb, alpha, u1, v1); vertex(a, rgb, alpha, u0, v1);
        }
    }

    /** Weicher, runder Leuchtpunkt zur Kamera gedreht: ein Viereck, Rundung und Auslauf kommen aus der Textur */
    private void orb(Vec3d centre, double radius, int rgb, float alpha) {
        orb(centre.x, centre.y, centre.z, radius, rgb, alpha);
    }

    /** Faktoren für einen ganzen Effekt (z. B. Kristall-Deckkraft): Deckkraft aller Teile, Linienbreite, Schein */
    private float fxAlpha = 1, fxGlow = 1, fxLineAlpha = 1;
    private double fxLine = 1;

    private void orb(double x, double y, double z, double radius, int rgb, float alpha) {
        alpha *= fxAlpha * fxGlow;
        if (alpha <= 0.002f || outside(x, y, z, radius * 1.42)) return;
        depthOk = alpha > 0.25f && !halo;
        double ax = right.x * radius, ay = right.y * radius, az = right.z * radius, bx = up.x * radius, by = up.y * radius, bz = up.z * radius;
        textured(x - ax - bx, y - ay - by, z - az - bz, x + ax - bx, y + ay - by, z + az - bz,
            x + ax + bx, y + ay + by, z + az + bz, x - ax + bx, y - ay + by, z - az + bz, rgb, alpha, 0f, 0f, 0.5f, 1f);
    }

    /**
     * Die letzten Linienstücke: Ende (3), Seitenvektor (3), Richtung (3), Breite. Setzt ein Stück genau am Ende eines vorigen an, übernimmt es
     * dessen Kante. Kurven werden so ein durchgehendes Band; sonst überlappen sich die Stücke und durchscheinende Ringe wirken gezackt.
     */
    private final double[][] joints = new double[24][11];
    private int joint; // nächster Platz im Kreis

    private boolean joined(Vec3d from, Vec3d to, double width, double lx, double ly, double lz, double sx, double sy, double sz, int rgb, float alpha) {
        double length = Math.sqrt(lx * lx + ly * ly + lz * lz);
        double[] found = null;
        for (double[] j : joints) {
            if (j[0] == from.x && j[1] == from.y && j[2] == from.z && Math.abs(j[9] - width) < width * 0.35 && (j[6] * lx + j[7] * ly + j[8] * lz) > length * 0.5) found = j;
        }
        if (found != null) {
            double ax = found[3], ay = found[4], az = found[5];
            if (ax * sx + ay * sy + az * sz < 0) found = null;
            else ribbon(from.x + ax, from.y + ay, from.z + az, to.x + sx, to.y + sy, to.z + sz, to.x - sx, to.y - sy, to.z - sz,
                from.x - ax, from.y - ay, from.z - az, rgb, (float) found[10], alpha);
        }
        double[] next = found != null ? found : joints[joint++ % joints.length];
        next[0] = to.x; next[1] = to.y; next[2] = to.z;
        next[3] = sx; next[4] = sy; next[5] = sz;
        next[6] = lx / length; next[7] = ly / length; next[8] = lz / length;
        next[9] = width;
        next[10] = alpha;
        return found != null;
    }

    /** Linienstück, dessen Deckkraft von a–d (first) nach b–c (second) gleitet: Schweife ohne sichtbare Stufen */
    private void ribbon(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                        double dx, double dy, double dz, int rgb, float first, float second) {
        double ux = cx - ax, uy = cy - ay, uz = cz - az, vx = dx - bx, vy = dy - by, vz = dz - bz;
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        if (nx * (eye.x - ax) + ny * (eye.y - ay) + nz * (eye.z - az) >= 0) {
            vertex(ax, ay, az, rgb, first, lineU, 1); vertex(bx, by, bz, rgb, second, lineU, 1); vertex(cx, cy, cz, rgb, second, lineU, 0); vertex(dx, dy, dz, rgb, first, lineU, 0);
        } else {
            vertex(dx, dy, dz, rgb, first, lineU, 0); vertex(cx, cy, cz, rgb, second, lineU, 0); vertex(bx, by, bz, rgb, second, lineU, 1); vertex(ax, ay, az, rgb, first, lineU, 1);
        }
    }

    /** Zieleffekte als Neonröhre: jede Linie bekommt farbigen Schein, milchigen Mantel und einen fast weißen Kern */
    private boolean neon;
    /** Gerade läuft der Schein einer Neonlinie: nicht in den Tiefendurchgang, sonst stanzt er Löcher in Wolken */
    private boolean halo;

    /** Grundweite des Scheins einer Neonlinie (Blöcke) */
    private double neonWide = 0.13;
    /** Spalte der Textur für den Querschnitt einer Linie */
    private float lineU = 0.656f;

    /** Milchiger Dunst entlang einer Strecke: dicht gesetzte runde Leuchtpunkte. Anders als breite Bänder ohne eckige Enden und ohne Zacken in engen Kurven. */
    private void mist(Vec3d from, Vec3d to, double radius, int rgb, float alpha) {
        double length = from.distanceTo(to);
        int count = (int) Math.max(1, Math.min(80, Math.round(length / (radius * 0.4))));
        float each = (float) Math.min(alpha, 1.5 * alpha * length / count / radius); // zusammen etwa alpha, egal wie dicht
        for (int i = 0; i < count; i++) {
            double k = (i + 0.5) / count;
            orb(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k, from.z + (to.z - from.z) * k, radius, rgb, each);
        }
    }

    /** Linie mit glatten Kanten: quer zur Linie blendet die Textur weich aus (wirkt wie Kantenglättung) */
    private void line(Vec3d from, Vec3d to, double width, int rgb, float alpha) {
        if (neon) {
            neon = false;
            halo = true;
            if (!bloomByShader) mist(from, to, width * 1.9 + neonWide, rgb, 0.3f * alpha); // Shaderpacks legen selbst einen weiten Schein darum
            mist(from, to, width * 1.1 + neonWide * 0.4, Ui.mix(rgb, 0xFFFFFF, bloomByShader ? 0 : 0.35f), (bloomByShader ? 0.35f : 0.55f) * alpha);
            halo = false;
            rgb = Ui.mix(rgb, 0xFFFFFF, bloomByShader ? 0.15f : 0.88f);
            lineU = 0.25f; // Querschnitt des runden Leuchtpunkts: weich statt mit klarer Kante
            swapCores();
            line(from, to, width * 1.5, rgb, alpha);
            swapCores();
            lineU = 0.656f;
            neon = true;
            return;
        }
        alpha *= fxAlpha * fxLineAlpha;
        width *= fxLine;
        if (alpha <= 0.002f) return;
        double lx = to.x - from.x, ly = to.y - from.y, lz = to.z - from.z;
        if (outside((from.x + to.x) / 2, (from.y + to.y) / 2, (from.z + to.z) / 2, Math.sqrt(lx * lx + ly * ly + lz * lz) / 2 + width)) return;
        // quer zur Linie und zur Blickrichtung: (to - from) × (from - eye)
        double ex = from.x - eye.x, ey = from.y - eye.y, ez = from.z - eye.z;
        if (fineLines || bloomByShader && !inSky) {
            double least = Math.sqrt(ex * ex + ey * ey + ez * ez) * pixelSize * 1.5;
            if (width < least) {
                alpha *= (float) Math.max(0.3, width / least); // dünner geht nicht, also blasser
                width = least;
            }
        }
        double sx = ly * ez - lz * ey, sy = lz * ex - lx * ez, sz = lx * ey - ly * ex, length2 = sx * sx + sy * sy + sz * sz;
        if (length2 < 1e-9) return;
        double k = width * 0.8 / Math.sqrt(length2); // etwas breiter, weil der Rand ausläuft
        sx *= k;
        sy *= k;
        sz *= k;
        depthOk = !halo;
        if ((recording == null || late) && joined(from, to, width, lx, ly, lz, sx, sy, sz, rgb, alpha)) return;
        textured(from.x + sx, from.y + sy, from.z + sz, to.x + sx, to.y + sy, to.z + sz, to.x - sx, to.y - sy, to.z - sz,
            from.x - sx, from.y - sy, from.z - sz, rgb, alpha, lineU, 0f, lineU, 1f);
    }

    /** Umriss einer Gestalt als Kapsel in der Ebene durch ihre Mitte, zur Kamera gedreht; Punkte und Außenrichtungen */
    private List<Vec3d[]> capsule(Vec3d centre, double half, double height) {
        Vec3d toEye = eye.subtract(centre);
        Vec3d side = new Vec3d(toEye.z, 0, -toEye.x);
        List<Vec3d[]> path = new ArrayList<>();
        if (side.lengthSquared() < 1e-6) return path;
        side = side.normalize();
        Vec3d upward = new Vec3d(0, 1, 0);
        double straight = Math.max(0, height / 2 - half);
        for (int end = 0; end < 2; end++) {
            for (int i = 0; i <= 16; i++) {
                double a = Math.PI * end + Math.PI * i / 16;
                Vec3d n = side.multiply(Math.cos(a)).add(upward.multiply(Math.sin(a)));
                path.add(new Vec3d[] {centre.add(upward.multiply(end == 0 ? straight : -straight)).add(n.multiply(half)), n});
            }
        }
        path.add(path.get(0));
        return path;
    }

    /* ---------- Farbmodi (Treffer- und Welt-Partikel) ---------- */

    /**
     * Farbe je Partikel. mode 0 = eine Farbe (bisheriges Aussehen), 1 = Regenbogen, der über Zeit und Ort fließt,
     * 2 = eigene Farbe je Partikel, 3 = eigene Palette aus drei Farben. Sättigung und Helligkeit wirken in jedem Modus (100 = unverändert).
     */
    record Paint(int mode, float saturation, float lightness, double flow, int first, int second, int third) {
        int of(int base, float tone) {
            int rgb = switch (mode) {
                case 1 -> java.awt.Color.HSBtoRGB((float) ((flow * 0.12 + tone * 0.35) % 1.0), 0.82f, 1f);
                case 2 -> java.awt.Color.HSBtoRGB((float) ((tone + flow * 0.02) % 1.0), 0.78f, 1f);
                case 3 -> {
                    double at = tone * 3 + flow * 0.25;
                    int i = (int) Math.floor(at);
                    float k = (float) (at - i);
                    int[] palette = {first, second, third};
                    yield Ui.mix(palette[Math.floorMod(i, 3)], palette[Math.floorMod(i + 1, 3)], k * k * (3 - 2 * k));
                }
                default -> base;
            };
            return adjust(rgb & 0xFFFFFF, saturation, lightness);
        }
    }

    /** Sättigung und Helligkeit ändern (1 = unverändert) */
    static int adjust(int rgb, float saturation, float lightness) {
        if (Math.abs(saturation - 1) < 0.005f && Math.abs(lightness - 1) < 0.005f) return rgb;
        float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
        return java.awt.Color.HSBtoRGB(hsb[0], Math.min(1, hsb[1] * saturation), Math.min(1, hsb[2] * lightness)) & 0xFFFFFF;
    }

    /** Einmal je Bild lesen statt je Partikel */
    private Paint paint(String module, long now) {
        int mode = switch (settings.get(module + ".colormode")) {
            case "rainbow" -> 1;
            case "perparticle" -> 2;
            case "palette" -> 3;
            default -> 0;
        };
        double flow = (now % 3_600_000L) / 1000.0 * settings.number(module + ".colorspeed") / 100.0;
        return new Paint(mode, settings.number(module + ".saturation") / 100f, settings.number(module + ".brightness") / 100f, flow,
            settings.color(module + ".color"), settings.color(module + ".color2"), settings.color(module + ".color3"));
    }

    /** Fester Farbton je Welt-Partikel (aus Ort und Geburt, ohne eigenes Feld) */
    private static float tone(Mote mote) {
        long h = Double.doubleToLongBits(mote.at.x) * 31 + Double.doubleToLongBits(mote.at.z) * 17 + mote.born;
        h ^= h >>> 29;
        h *= 0x9E3779B97F4A7C15L;
        return ((h >>> 40) & 1023) / 1023f;
    }

    /* ---------- Zeichen: Musiknoten und chinesische Schriftzeichen ---------- */

    /** Musiknoten im Einheitsquadrat (y nach oben): Striche (x1, y1, x2, y2 …) und Notenköpfe (x, y …) */
    private static final float[][][] NOTES = {
        {{0.53f, 0.22f, 0.53f, 0.92f}, {0.38f, 0.18f}},                                                       // Viertel
        {{0.53f, 0.22f, 0.53f, 0.92f, 0.53f, 0.92f, 0.72f, 0.72f, 0.72f, 0.72f, 0.70f, 0.52f}, {0.38f, 0.18f}}, // Achtel
        {{0.53f, 0.22f, 0.53f, 0.92f, 0.53f, 0.92f, 0.72f, 0.72f, 0.72f, 0.72f, 0.70f, 0.56f, 0.53f, 0.76f, 0.72f, 0.56f, 0.72f, 0.56f, 0.70f, 0.40f},
            {0.38f, 0.18f}},                                                                                    // Sechzehntel
        {{0.37f, 0.24f, 0.37f, 0.90f, 0.85f, 0.16f, 0.85f, 0.82f}, {0.22f, 0.20f, 0.70f, 0.12f}},               // zwei Achtel mit Balken
    };

    /** Kuratierte Schriftzeichen aus geraden Strichen: 十 王 大 天 人 山 日 中 木 火 月 力 风 心 */
    private static final float[][] HANZI = {
        {0.1f, 0.55f, 0.9f, 0.55f, 0.5f, 0.95f, 0.5f, 0.05f},
        {0.15f, 0.9f, 0.85f, 0.9f, 0.2f, 0.5f, 0.8f, 0.5f, 0.1f, 0.08f, 0.9f, 0.08f, 0.5f, 0.9f, 0.5f, 0.08f},
        {0.1f, 0.62f, 0.9f, 0.62f, 0.5f, 0.95f, 0.48f, 0.6f, 0.48f, 0.6f, 0.1f, 0.05f, 0.52f, 0.6f, 0.9f, 0.05f},
        {0.2f, 0.88f, 0.8f, 0.88f, 0.1f, 0.55f, 0.9f, 0.55f, 0.5f, 0.88f, 0.48f, 0.52f, 0.48f, 0.52f, 0.1f, 0.05f, 0.52f, 0.5f, 0.9f, 0.05f},
        {0.5f, 0.95f, 0.45f, 0.55f, 0.45f, 0.55f, 0.1f, 0.05f, 0.5f, 0.6f, 0.9f, 0.05f},
        {0.5f, 0.95f, 0.5f, 0.1f, 0.15f, 0.65f, 0.15f, 0.1f, 0.85f, 0.65f, 0.85f, 0.1f, 0.15f, 0.1f, 0.85f, 0.1f},
        {0.25f, 0.95f, 0.25f, 0.05f, 0.25f, 0.95f, 0.75f, 0.95f, 0.75f, 0.95f, 0.75f, 0.05f, 0.25f, 0.05f, 0.75f, 0.05f, 0.25f, 0.5f, 0.75f, 0.5f},
        {0.15f, 0.75f, 0.15f, 0.3f, 0.15f, 0.75f, 0.85f, 0.75f, 0.85f, 0.75f, 0.85f, 0.3f, 0.15f, 0.3f, 0.85f, 0.3f, 0.5f, 0.98f, 0.5f, 0.02f},
        {0.1f, 0.7f, 0.9f, 0.7f, 0.5f, 0.98f, 0.5f, 0.02f, 0.48f, 0.66f, 0.12f, 0.2f, 0.52f, 0.66f, 0.88f, 0.2f},
        {0.25f, 0.75f, 0.15f, 0.5f, 0.75f, 0.75f, 0.85f, 0.55f, 0.5f, 0.98f, 0.48f, 0.55f, 0.48f, 0.55f, 0.1f, 0.05f, 0.52f, 0.5f, 0.9f, 0.05f},
        {0.25f, 0.95f, 0.25f, 0.3f, 0.25f, 0.3f, 0.1f, 0.05f, 0.25f, 0.95f, 0.8f, 0.95f, 0.8f, 0.95f, 0.8f, 0.1f, 0.8f, 0.1f, 0.68f, 0.05f,
            0.25f, 0.65f, 0.8f, 0.65f, 0.25f, 0.4f, 0.8f, 0.4f},
        {0.15f, 0.7f, 0.8f, 0.7f, 0.8f, 0.7f, 0.78f, 0.12f, 0.78f, 0.12f, 0.65f, 0.05f, 0.48f, 0.98f, 0.45f, 0.45f, 0.45f, 0.45f, 0.12f, 0.02f},
        {0.25f, 0.9f, 0.8f, 0.9f, 0.25f, 0.9f, 0.22f, 0.25f, 0.22f, 0.25f, 0.08f, 0.05f, 0.8f, 0.9f, 0.82f, 0.15f, 0.82f, 0.15f, 0.95f, 0.05f,
            0.38f, 0.68f, 0.65f, 0.3f, 0.65f, 0.68f, 0.38f, 0.3f},
        {0.12f, 0.45f, 0.18f, 0.25f, 0.35f, 0.7f, 0.35f, 0.15f, 0.35f, 0.15f, 0.8f, 0.12f, 0.8f, 0.12f, 0.82f, 0.35f, 0.5f, 0.8f, 0.58f, 0.62f,
            0.82f, 0.6f, 0.9f, 0.45f},
    };

    /**
     * Zeichen aus Strichen, zur Kamera gedreht (angle = Drehung in der Bildebene): weicher Schein als Kontur, darauf ein heller,
     * scharfer Strich. Linien statt Schrift-Textur: bleibt in jeder Größe scharf, ohne Pixel.
     */
    private void glyph(float[] strokes, float[] heads, Vec3d centre, double size, double angle, int color, float alpha) {
        Vec3d a = right.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle))), b = up.multiply(Math.cos(angle)).subtract(right.multiply(Math.sin(angle)));
        int core = Ui.mix(color, 0xFFFFFF, 0.3f); // kräftige Farbe, heller Kern
        for (int i = 0; i + 3 < strokes.length; i += 4) {
            Vec3d from = centre.add(a.multiply((strokes[i] - 0.5) * size)).add(b.multiply((strokes[i + 1] - 0.5) * size));
            Vec3d to = centre.add(a.multiply((strokes[i + 2] - 0.5) * size)).add(b.multiply((strokes[i + 3] - 0.5) * size));
            line(from, to, size * 0.11, color, alpha * 0.35f);
            line(from, to, size * 0.045, core, alpha);
        }
        if (heads == null) return;
        for (int h = 0; h + 1 < heads.length; h += 2) { // Notenkopf: gefüllte, schräge Ellipse mit heller Kante
            Vec3d c = centre.add(a.multiply((heads[h] - 0.5) * size)).add(b.multiply((heads[h + 1] - 0.5) * size));
            Vec3d previous = null;
            for (int i = 0; i <= 16; i++) {
                double t = Math.PI * 2 * i / 16, x = Math.cos(t) * 0.17, y = Math.sin(t) * 0.11;
                double rx = x * 0.94 - y * -0.34, ry = x * -0.34 + y * 0.94; // um -20° gekippt
                Vec3d point = c.add(a.multiply(rx * size)).add(b.multiply(ry * size));
                if (previous != null) {
                    quad(c, c, point, previous, color, 0.8f * alpha, 0.6f * alpha);
                    line(previous, point, size * 0.03, core, alpha);
                }
                previous = point;
            }
        }
    }

    /** Zeichen je Partikel: variant wählt Note oder Schriftzeichen */
    private void symbol(boolean notes, int variant, Vec3d centre, double size, double angle, int color, float alpha) {
        if (notes) {
            float[][] note = NOTES[Math.floorMod(variant, NOTES.length)];
            glyph(note[0], note[1], centre, size, angle, color, alpha);
            if (note[1].length == 4) { // Balken der zwei Achtel: kräftiger Strich
                Vec3d a = right.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle))), b = up.multiply(Math.cos(angle)).subtract(right.multiply(Math.sin(angle)));
                Vec3d from = centre.add(a.multiply(-0.13 * size)).add(b.multiply(0.40 * size)), to = centre.add(a.multiply(0.35 * size)).add(b.multiply(0.32 * size));
                line(from, to, size * 0.16, color, alpha * 0.35f);
                line(from, to, size * 0.08, Ui.mix(color, 0xFFFFFF, 0.55f), alpha);
            }
        } else {
            glyph(HANZI[Math.floorMod(variant, HANZI.length)], null, centre, size, angle, color, alpha);
        }
    }

    /* ---------- Effekte ---------- */

    private double targetClock;
    private long targetClockAt;
    private LivingEntity fxTarget;
    private float fxFade, fxHeat;
    private long fxFadeAt;

    private void target(LivingEntity target, float tickDelta, long now) {
        double passed = targetClockAt == 0 ? 0 : Math.min(0.1, (now - targetClockAt) / 1000.0);
        fxHeat += (Stats.hitFade() - fxHeat) * (1 - (float) Math.exp(-passed / 0.07)); // Farbe, Tempo und Größe gleiten beim Treffer, statt zu springen
        float heat = fxHeat;
        int color = Ui.mix(settings.color("targetfx.color"), settings.color("targetfx.hit"), heat);
        int second = Ui.mix(settings.color("targetfx.color2"), Ui.mix(color, 0xFFFFFF, 0.45f), heat);
        double speed = settings.number("targetfx.speed") / 100.0 * (1 + 1.6 * heat);
        double size = settings.number("targetfx.size") / 100.0 * (0.82 + 0.18 * fxAlpha); // wächst beim Einblenden
        Vec3d base = target.getLerpedPos(tickDelta);
        double height = target.getHeight(), wide = bodyWidth(target), radius = Math.max(0.45, wide * 0.95) * size;
        // eigene Uhr, die mit dem Tempo weiterläuft: Regler und Treffer ändern nur die Geschwindigkeit, ohne Sprung
        targetClock += passed * speed;
        targetClockAt = now;
        double time = targetClock;
        Vec3d chest = base.add(0, height * 0.55, 0);
        String mode = settings.get("targetfx.mode");
        double shine = size * Math.sqrt(Math.max(1, Math.max(wide / 0.9, height / 2.1))); // Lichter wachsen mit großen Wesen
        Runnable draw = () -> {
            neon = !mode.equals("ghosts") && !mode.equals("cards"); // die beiden bringen ihr Leuchten selbst mit
            if (!settings.on("targetfx.glow")) neonWide = 0.06; // ohne Schein: milchig bleibt es, nur der weite Hof fehlt
            try {
                targetShape(target, mode, base, chest, height, wide, radius, time, shine, color, second, heat, now);
            } finally {
                neon = false;
                neonWide = 0.13;
            }
        };
        // Shaderpacks rechnen Himmel und Nebel selbst; im Wasser läge das Licht hinter der schon gezeichneten Oberfläche; Karten haben ihre eigene Schicht
        if (bloomByShader || target.isTouchingWater() || mode.equals("cards")) draw.run();
        else later(draw);
    }

    /** Breite der sichtbaren Gestalt: Große Wesen (Warden, Verwüster) ragen weit über ihre Hitbox hinaus, sonst steckt der Effekt im Körper */
    private double bodyWidth(LivingEntity target) {
        double box = target.getWidth();
        if (target instanceof net.minecraft.entity.player.PlayerEntity || box <= 1 && target.getHeight() <= 2.1) return box;
        if (!target.getUuid().equals(measured)) {
            measured = target.getUuid();
            measuredReach = 0;
            for (Body.Piece piece : Body.capture(target, context.worldState().cameraRenderState))
                measuredReach = Math.max(measuredReach, Math.hypot(Math.abs(piece.centre().x) + piece.half().x, Math.abs(piece.centre().z) + piece.half().z));
        }
        return Math.max(box, measuredReach * 1.1);
    }

    private java.util.UUID measured;
    private double measuredReach;

    private void targetShape(LivingEntity target, String mode, Vec3d base, Vec3d chest, double height, double wide, double radius, double time, double size, int color, int second, float heat, long now) {
        switch (mode) {
            case "ring" -> { // 3D-Zylinder: gläsernes Band um den Körper, gleitet auf und ab
                double wave = (Math.sin(time * 1.8) + 1) / 2;
                double y = base.y + 0.08 + wave * Math.max(0.1, height - 0.55);
                double band = 0.36 * size;
                for (int i = 0; i < 64; i++) {
                    double a = Math.PI * 2 * i / 64, b = Math.PI * 2 * (i + 1) / 64;
                    Vec3d p = new Vec3d(base.x + Math.cos(a) * radius, y, base.z + Math.sin(a) * radius);
                    Vec3d q = new Vec3d(base.x + Math.cos(b) * radius, y, base.z + Math.sin(b) * radius);
                    int tone = Ui.mix(color, second, (float) (0.5 + 0.5 * Math.sin(a * 2 + time)));
                    quad(p, q, q.add(0, band, 0), p.add(0, band, 0), tone, 0.3f, 0.02f); // unten kräftig, oben weich
                    line(p, q, 0.035 * size, Ui.mix(color, 0xFFFFFF, 0.55f), 0.95f);
                    line(p.add(0, band, 0), q.add(0, band, 0), 0.018 * size, second, 0.35f);
                }
            }
            case "orbits" -> { // leuchtende Bögen: drei Lichtschweife auf gekippten Bahnen
                for (int k = 0; k < 3; k++) {
                    double tilt = 0.45 + k * 0.38, turn = k * 1.1, phase = time * 2.2 + k * 2.094;
                    Vec3d previous = null;
                    for (int s = 0; s <= 30; s++) {
                        double angle = phase - s * 0.06;
                        Vec3d p = chest.add(new Vec3d(Math.cos(angle) * radius * 1.55, 0, Math.sin(angle) * radius * 1.55).rotateX((float) tilt).rotateY((float) turn));
                        float fade = 1 - s / 30f;
                        if (previous != null) line(previous, p, (0.16 * fade + 0.03) * size * Math.sqrt(Math.min(1, (s + 1) / 8.0)), Ui.mix(color, second, 1 - fade), fade); // vorn rund statt abgeschnitten
                        if (s == 0) {
                            orb(p, 0.26 * size, color, 0.55f);
                            orb(p, 0.08 * size, 0xFFFFFF, 0.95f);
                        }
                        previous = p;
                    }
                }
            }
            case "pointers" -> { // Dreiecke im Kreis, die Spitzen zeigen auf das Ziel
                int count = 6;
                double far = radius * 1.4, y = chest.y + Math.sin(time * 2) * 0.08;
                for (int k = 0; k < count; k++) {
                    double a = time * 0.9 + Math.PI * 2 * k / count;
                    Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a)), across = new Vec3d(-Math.sin(a), 0, Math.cos(a));
                    Vec3d centre = new Vec3d(base.x, y, base.z);
                    Vec3d tip = centre.add(out.multiply(far - 0.3 * size)), back = centre.add(out.multiply(far + 0.04 * size));
                    Vec3d left = back.add(across.multiply(0.17 * size)), rightPoint = back.subtract(across.multiply(0.17 * size));
                    int tone = Ui.mix(color, second, (float) k / count);
                    quad(tip, left, rightPoint, rightPoint, tone, 0.6f, 0.35f);
                    line(tip, left, 0.03 * size, 0xFFFFFF, 0.9f);
                    line(left, rightPoint, 0.03 * size, 0xFFFFFF, 0.7f);
                    line(rightPoint, tip, 0.03 * size, 0xFFFFFF, 0.9f);
                    orb(tip, 0.12 * size, tone, 0.6f);
                }
            }
            case "contour" -> { // Kontur-Ringe: Umrisse um die Gestalt, die nach außen wandern und verblassen
                double half = wide * 0.6;
                for (int ring = 0; ring < 3; ring++) {
                    double phase = (time * 0.55 + ring / 3.0) % 1.0;
                    double offset = (0.03 + phase * 0.34) * size;
                    float alpha = (float) ((1 - phase) * smooth(Math.min(1, phase / 0.22))) * 0.9f; // taucht weich auf, sonst springt jede Runde
                    List<Vec3d[]> path = capsule(base.add(0, height / 2, 0), half + offset, height + offset * 2);
                    for (int i = 0; i < path.size() - 1; i++) {
                        line(path.get(i)[0], path.get(i + 1)[0], 0.035 * size, Ui.mix(color, second, (float) phase), alpha);
                    }
                }
            }
            case "orbitcrystals" -> { // facettierte Splitter auf gekippten Bahnen, drehen sich selbst, mit Schein und Funkeln
                int count = Math.round(settings.number("targetfx.count"));
                double reach = settings.number("targetfx.height") / 100.0, spin = settings.number("targetfx.spin") / 100.0;
                boolean glow = settings.on("targetfx.glow");
                for (int i = 0; i < count; i++) {
                    double lane = (i * 0.618) % 1, tilt = 0.25 + lane * 0.5, a = time * (0.55 + lane * 0.35) + i * Math.PI * 2 / count;
                    double far = radius * (1.35 + 0.35 * lane);
                    Vec3d orbit = new Vec3d(Math.cos(a) * far, Math.sin(a * 2 + i) * 0.12, Math.sin(a) * far).rotateX((float) (tilt * (i % 2 == 0 ? 1 : -1)));
                    Vec3d centre = base.add(0, height * (0.15 + 0.75 * lane) * reach, 0).add(orbit);
                    double turn = time * 1.7 * spin + i;
                    Vec3d axis = new Vec3d(Math.sin(turn) * 0.35, 1, Math.cos(turn) * 0.35).normalize();
                    int tone = Ui.mix(color, second, (float) lane);
                    shard(centre, axis, turn, (0.2 + 0.12 * ((i * 0.37) % 1)) * size, tone, true);
                    if (glow) orb(centre.add(axis.multiply(0.25 * size)), 0.12 * size, 0xFFFFFF, 0.9f * (float) Math.pow(Math.max(0, Math.sin(time * 2.1 + i * 1.9)), 16)); // Funkeln
                }
            }
            case "cards" -> { // Spielkarten kreisen auf mehreren Höhen um den Körper und taumeln dabei
                int count = Math.round(settings.number("targetfx.count")) * 2;
                double reach = settings.number("targetfx.height") / 100.0, spin = settings.number("targetfx.spin") / 100.0;
                for (int i = 0; i < count; i++) {
                    double lane = (i * 0.618034) % 1, a = time * (1.1 + 0.35 * ((i * 0.37) % 1)) + i * 2.399963;
                    double far = radius * (1.35 + 0.4 * ((i * 0.29) % 1)) * (1 - 0.15 * heat);
                    Vec3d p = base.add(Math.cos(a) * far, height * (0.08 + 0.92 * lane) * reach + Math.sin(time * 1.7 + i) * 0.07, Math.sin(a) * far);
                    card(p, new org.joml.Quaternionf().rotateY((float) (-a + Math.PI / 2 + Math.sin(time * spin + i) * 0.7)).rotateZ((float) (i * 1.3 + time * 0.9 * spin)).rotateX((float) (Math.sin(time * 1.3 * spin + i * 2) * 0.8)),
                        0.19 * size, i, fxAlpha);
                    if (settings.on("targetfx.glow")) orb(p, 0.3 * size, Ui.mix(color, second, (float) lane * 0.5f), 0.2f);
                }
                if (settings.on("targetfx.glow")) { // Lichtkreis am Boden
                    Vec3d floor = base.add(0, 0.03, 0);
                    double r = radius * 1.7;
                    textured(floor.add(-r, 0, -r), floor.add(r, 0, -r), floor.add(r, 0, r), floor.add(-r, 0, r), color, 0.7f * fxAlpha, 0f, 0f, 0.5f, 1f);
                    circle(floor, radius * 1.35, 0.04 * size, Ui.mix(color, 0xFFFFFF, 0.5f), 0.8f * fxAlpha);
                }
            }
            case "eclipse", "starfall" -> {
                boolean rain = mode.equals("starfall");
                int pieces = Math.round(settings.number("targetfx.count")) * 2;
                for (int i = 0; i < pieces; i++) {
                    double phase = i * 2.399963 + time * (rain ? 0.35 : 1.65);
                    double life = (i * 0.618034 + time * 0.72) % 1;
                    double lift = rain ? height * (0.55 - life) : Math.sin(phase * 2) * height * 0.19;
                    Vec3d axis = new Vec3d(Math.cos(phase), 0, Math.sin(phase));
                    Vec3d at = chest.add(axis.multiply(radius * (1.2 + heat * 0.35))).add(0, lift, 0);
                    double scale = size * (rain ? Math.sin(Math.PI * life) : 0.8 + 0.2 * Math.cos(phase * 3));
                    int tone = Ui.mix(color, second, (float) (rain ? life : 0.5 + 0.5 * Math.cos(Math.PI * 2 * life)));
                    crystal(at, rain ? new Vec3d(0, 1, 0) : axis, 0.16 * scale, tone);
                    if (settings.on("targetfx.glow")) orb(at, 0.36 * scale, tone, 0.22f);
                }
            }
            case "nova" -> nova(wide, base, chest, height, radius, time, size, color, second, now);
            case "crystalrelay" -> {
                int count = Math.round(settings.number("targetfx.count"));
                double orbit = radius * 1.65;
                for (int i = 0; i < count; i++) {
                    double angle = i * Math.PI * 2 / count + time * 0.8;
                    Vec3d radial = new Vec3d(Math.cos(angle), 0, Math.sin(angle));
                    for (int band = -1; band <= 1; band += 2) {
                        double slope = Math.sin(angle * 2 + time) * height * 0.2 * band;
                        Vec3d at = chest.add(radial.multiply(orbit)).add(0, slope + band * height * 0.13, 0);
                        int tone = band < 0 ? color : second;
                        crystal(at, radial.add(0, 0.75 * band, 0).normalize(), 0.13 * size, tone);
                        Vec3d tangent = new Vec3d(-radial.z, 0, radial.x);
                        line(at, at.subtract(tangent.multiply(0.18 * size)), 0.018 * size, tone, 0.65f);
                        if (settings.on("targetfx.glow")) orb(at, 0.24 * size, tone, 0.25f);
                    }
                }
            }
            case "crystals" -> {
                for (int i = 0; i < 8; i++) {
                    double a = time * 0.7 + i * Math.PI * 2 / 8;
                    double y = base.y + height * (0.12 + 0.86 * ((i * 0.43) % 1)) + Math.sin(time * 1.6 + i) * 0.07;
                    double far = radius * (1.4 + 0.25 * (i % 3));
                    Vec3d centre = new Vec3d(base.x + Math.cos(a) * far, y, base.z + Math.sin(a) * far);
                    int tone = Ui.mix(color, second, (i % 4) / 3f);
                    crystal(centre, chest.subtract(centre).normalize(), 0.27 * size, tone);
                    orb(centre, 0.35 * size, tone, 0.18f);
                }
            }
            case "marker" -> { // Eck-Klammern um den Körper, Spitzen zeigen zur Mitte, ziehen sich beim Treffer zusammen
                Vec3d centre = chest.add(eye.subtract(chest).normalize().multiply(wide * 0.6));
                double pulse = 1 - 0.06 * Math.sin(time * 3) - 0.12 * heat, plain = radius / Math.max(0.45, wide * 0.95); // Größe ohne Zuschlag für große Wesen
                double halfX = Math.max(0.6, wide * 1.05) * plain * pulse, halfY = Math.max(0.7, height * 0.62) * plain * pulse;
                double arm = Math.min(halfX, halfY) * 0.5;
                for (int corner = 0; corner < 4; corner++) {
                    double sx = (corner & 1) == 0 ? -1 : 1, sy = (corner & 2) == 0 ? -1 : 1;
                    Vec3d p = centre.add(right.multiply(sx * halfX)).add(up.multiply(sy * halfY));
                    Vec3d alongX = p.add(right.multiply(-sx * arm)), alongY = p.add(up.multiply(-sy * arm));
                    int tone = Ui.mix(color, second, corner / 3f);
                    for (Vec3d end : new Vec3d[] {alongX, alongY}) {
                        line(p, end, 0.05 * size, Ui.mix(tone, 0xFFFFFF, 0.3f), 1f);
                    }
                    orb(p, 0.08 * size, Ui.mix(tone, 0xFFFFFF, 0.3f), 0.9f); // runde Ecke
                    // kleiner Pfeil innen an der Ecke, zur Mitte gerichtet
                    Vec3d inward = right.multiply(-sx).add(up.multiply(-sy)).normalize();
                    Vec3d tip = p.add(inward.multiply(arm * 1.15)), back = p.add(inward.multiply(arm * 0.6));
                    Vec3d across = right.multiply(sy).add(up.multiply(-sx)).normalize().multiply(arm * 0.25);
                    quad(tip, back.add(across), back.subtract(across), back.subtract(across), tone, 0.85f, 0.5f);
                }
                // Zielpunkt in der Mitte
                orb(centre, 0.09 * size, 0xFFFFFF, 0.9f);
                orb(centre, 0.3 * size, color, 0.25f);
            }
            case "halo" -> { // Heiligenschein über dem Kopf, schwebt und leuchtet, darunter ein feiner Lichtkegel
                double y = base.y + height + 0.35 + Math.sin(time * 2) * 0.06, r = radius * 0.62;
                for (int k = 0; k < 2; k++) {
                    Vec3d previous = null;
                    for (int i = 0; i <= 48; i++) {
                        double a = Math.PI * 2 * i / 48 + time * 0.8;
                        Vec3d point = new Vec3d(base.x + Math.cos(a) * r * (1 - k * 0.12), y + k * 0.02, base.z + Math.sin(a) * r * (1 - k * 0.12));
                        if (previous != null) line(previous, point, k == 0 ? 0.06 : 0.025, k == 0 ? color : Ui.mix(second, 0xFFFFFF, 0.5f), k == 0 ? 0.9f : 1f);
                        previous = point;
                    }
                }
                orb(new Vec3d(base.x, y, base.z), r * 1.4, color, 0.18f);
            }
            case "spiral" -> { // Doppelhelix, die ununterbrochen am Körper hochläuft
                for (int strand = 0; strand < 2; strand++) {
                    Vec3d previous = null;
                    for (int i = 0; i <= 60; i++) {
                        double u = i / 60.0, a = u * Math.PI * 4.5 + time * 2.4 + strand * Math.PI;
                        double twistRadius = radius * (0.86 + 0.16 * Math.sin(u * Math.PI) + heat * 0.28);
                        Vec3d point = base.add(Math.cos(a) * twistRadius, u * height, Math.sin(a) * twistRadius);
                        if (previous != null) line(previous, point, 0.022 * size, Ui.mix(color, second, (float) (strand == 0 ? u : 1 - u)), (float) Math.pow(Math.sin(Math.PI * u), 0.7)); // Enden laufen aus
                        previous = point;
                    }
                }
            }
            case "brackets" -> { // vier Eckklammern um die Gestalt, zur Kamera gedreht, ziehen sich im Takt zusammen
                double pulse = 1 + Math.sin(time * 3) * 0.06, hw = radius * 1.05 * pulse, hh = height * 0.58 * pulse, arm = Math.min(hw, hh) * 0.45;
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sy = -1; sy <= 1; sy += 2) {
                        Vec3d corner = chest.add(right.multiply(sx * hw)).add(up.multiply(sy * hh));
                        line(corner, corner.subtract(right.multiply(sx * arm)), 0.05, color, 1f);
                        line(corner, corner.subtract(up.multiply(sy * arm)), 0.05, color, 1f);
                        orb(corner, 0.08, second, 0.9f);
                    }
                }
            }
            case "cube" -> { // leuchtender Drahtwürfel, der sich um das Ziel dreht und leicht kippt
                double half = Math.max(radius * 1.05, height * 0.55);
                double yaw = time * 0.9, tilt = 0.45 + Math.sin(time * 0.7) * 0.15;
                Vec3d centre = chest.add(0, Math.sin(time * 1.3) * 0.06, 0);
                Vec3d[] corners = new Vec3d[8];
                for (int i = 0; i < 8; i++) {
                    Vec3d c = new Vec3d((i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half);
                    corners[i] = centre.add(c.rotateX((float) tilt).rotateY((float) yaw));
                }
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit < 8; bit <<= 1) {
                        if ((i & bit) != 0) continue; // jede Kante einmal: von der Ecke ohne dieses Bit zur Ecke mit
                        line(corners[i], corners[i | bit], 0.045 * size, Ui.mix(color, second, i / 7f), 0.95f);
                    }
                    orb(corners[i], 0.12 * size, color, 0.75f);
                }
            }
            default -> {
                halo = true; // keine Tiefe: sonst färbt das Wasser nur den Schein und der Kern bleibt als harte Scheibe
                try {
                    ghosts(base, chest, height, radius, time, size, color, second);
                } finally {
                    halo = false;
                }
            }
        }
    }

    /** Drei kurze, dicke Kometen aus weißem Neonlicht: erst alle farbigen Höfe, dann die Körper, damit die Farbe nie über dem Weiß liegt */
    private void ghosts(Vec3d base, Vec3d chest, double height, double radius, double time, double size, int color, int second) {
        int low = Math.min((color >> 16) & 255, Math.min((color >> 8) & 255, color & 255));
        int glow = Ui.mix(color, 0x8F8CFF, Math.max(0, low - 200) / 55f * 0.75f); // weißes Licht bekommt einen kühlen Hof, sonst sähe man auf hellem Grund keinen
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) swapCores();
            for (int ghost = 0; ghost < 3; ghost++) {
                for (int step = 47; step >= 0; step--) { // vom Schweif zum Kopf
                    if (pass == 0 && step % 3 != 0) continue; // wenige kräftige Lagen: viele blasse runden am Rand zu einem Ring
                    double t = time * 3.1 - step * 0.034 + ghost * Math.PI * 2 / 3;
                    double y = chest.y + Math.sin(t * 0.8 + ghost * 2.1) * height * 0.36;
                    double x = base.x + Math.cos(t) * radius * 1.1, z = base.z + Math.sin(t) * radius * 1.1;
                    float fade = 1 - step / 48f;
                    double fat = size * (0.3 + 0.7 * Math.sqrt(fade));
                    if (pass == 0) orb(x, y, z, 0.6 * fat, Ui.mix(glow, second, (1 - fade) * 0.5f), 0.4f * fade);
                    else orb(x, y, z, 0.39 * fat, Ui.mix(color, 0xFFFFFF, 0.9f), 0.5f * (float) Math.sqrt(fade));
                }
            }
            if (pass == 1) swapCores();
        }
    }

    /** Dauer eines Kill-Effekts in ms */
    private long killLife(String style) {
        return Math.round(switch (style) {
            case "ghost" -> 2600;
            case "grave" -> 3600;
            case "confetti" -> 2000;
            case "cards" -> 4600;
            case "icestatue" -> 5200;
            default -> 1400;
        } * settings.number("killfx.duration") / 100.0);
    }

    private void kills(long now) {
        int color = settings.color("killfx.color"), color2 = settings.color("killfx.color2");
        String style = settings.get("killfx.style");
        long scaled = killLife(style);
        double size = settings.number("killfx.size") / 100.0;
        kills.removeIf(kill -> now - kill.born > scaled);
        for (Kill original : kills) {
            Kill kill = size == 1 ? original : new Kill(original.base(), original.height() * size, original.width() * size, original.yaw(), original.humanoid(), original.born(), original.entity());
            if ("cards".equals(style) || "icestatue".equals(style)) {
                remains(original, style, (now - kill.born) / (double) scaled, size, color, color2);
                continue;
            }
            if ("wave".equals(style)) {
                wave(kill, (now - kill.born) / (double) scaled, color, color2);
                continue;
            }
            if ("frag".equals(style)) {
                frag(kill, (now - kill.born) / (double) scaled, color, color2);
                continue;
            }
            double phase = (now - kill.born) / (double) scaled;
            float fade = (float) (1 - phase);
            switch (style) {
                case "pillar" -> pillar(kill, phase, fade, color);
                case "shatter" -> shatter(kill, phase, fade, color, color2);
                case "cubes" -> cubeBurst(kill, phase, fade, color, color2);
                case "vortex" -> vortex(kill, phase, fade, color, color2);
                case "lightning" -> lightning(kill, phase, fade, color, color2);
                case "nova" -> nova(kill, phase, fade, color, color2);
                case "soul" -> soul(kill, phase, fade, color, color2);
                case "risingrings" -> risingRings(kill, phase, fade, color, color2);
                case "dissolve" -> dissolve(kill, phase, fade, color, color2);
                case "grave" -> grave(kill, phase, color);
                case "confetti" -> confetti(kill, phase, fade, color, color2);
                case "implode" -> implode(kill, phase, fade, color, color2);
                default -> ghost(kill, phase, color, color2);
            }
        }
    }

    /** „Keine Mobs“: nur Spieler bekommen einen Todes-Effekt */
    private boolean killShown(LivingEntity living) {
        return !settings.on("killfx.nomobs") || living instanceof net.minecraft.entity.player.PlayerEntity;
    }

    /** Kill-Effekt auch beim Totem-Pop eines anderen (killfx.totem) */
    void killTotem(LivingEntity living) {
        if (settings.enabled("killfx") && settings.on("killfx.totem") && killShown(living)) kills.add(kill(living));
    }

    /** Frag: die Gestalt zerspringt in Splitter, die auseinanderfliegen, sich drehen und fallen (Menge = killfx.density) */
    private void frag(Kill kill, double phase, int color, int color2) {
        int count = Math.round(12 + settings.number("killfx.density") / 100f * 24);
        Random seed = new Random(kill.born);
        float fade = (float) (1 - phase);
        for (int i = 0; i < count; i++) {
            Vec3d start = kill.base().add((seed.nextDouble() - 0.5) * kill.width(), seed.nextDouble() * kill.height(), (seed.nextDouble() - 0.5) * kill.width());
            Vec3d vel = new Vec3d(seed.nextGaussian(), 0.6 + seed.nextDouble(), seed.nextGaussian()).normalize().multiply(2 + seed.nextDouble() * 2);
            double t = phase * 1.4;
            Vec3d p = start.add(vel.multiply(t)).add(0, -4.5 * t * t, 0);
            if (p.y < kill.base().y) p = new Vec3d(p.x, kill.base().y + 0.02, p.z);
            double s = 0.08 + seed.nextDouble() * 0.12, spin = t * (4 + seed.nextDouble() * 6);
            Vec3d a = new Vec3d(Math.cos(spin), Math.sin(spin * 0.7), Math.sin(spin)).normalize().multiply(s);
            Vec3d b = a.crossProduct(new Vec3d(0.3, 1, 0.2)).normalize().multiply(s);
            int tone = Ui.mix(color, color2, seed.nextFloat());
            quad(p.add(a), p.add(b), p.subtract(a), p.subtract(a), tone, 0.6f * fade, 0.6f * fade);
            line(p.add(a), p.add(b), 0.012, Ui.mix(tone, 0xFFFFFF, 0.6f), fade);
        }
        orb(kill.base().add(0, kill.height() * 0.5, 0), kill.height() * 0.9, color, 0.4f * fade * fade);
    }

    /** Welle: Druckringe laufen über den Boden, ein Lichtring steigt auf */
    private void wave(Kill kill, double phase, int color, int color2) {
        float fade = (float) (1 - phase);
        for (int k = 0; k < 3; k++) {
            double p = phase - k * 0.12;
            if (p <= 0) continue;
            double r = (0.4 + (1 - Math.pow(1 - p, 3)) * 3.2) * Math.max(0.6, kill.width() * 1.6);
            circle(kill.base().add(0, 0.05, 0), r, 0.06, Ui.mix(color, color2, (float) k / 3), (float) (1 - p) * fade);
        }
        circle(kill.base().add(0, kill.height() * Math.min(1, phase * 1.6), 0), kill.width() * 0.9 + 0.3, 0.04, Ui.mix(color, 0xFFFFFF, 0.5f), fade);
        orb(kill.base().add(0, kill.height() * 0.5, 0), kill.height() * 0.8, color, 0.35f * fade * fade);
    }

    /**
     * Grab: ein Erdhügel und ein Grabstein steigen aus dem Boden, die echte Gestalt des Wesens liegt davor und sinkt langsam
     * in die Erde (der Boden verdeckt sie dabei von selbst). Am Ende versinkt auch der Stein. Deckend gezeichnet und schattiert.
     */
    private void grave(Kill kill, double phase, int color) {
        double yaw = Math.toRadians(kill.yaw);
        Vec3d forwardDir = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        double rise = smooth(Math.min(1, phase / 0.16)), out = smooth(Math.max(0, (phase - 0.84) / 0.16));
        double lift = (rise - out) - 1; // -1 = ganz im Boden, 0 = steht
        double scale = Math.max(0.7, Math.min(1.4, kill.height / 1.8));
        Vec3d stone = kill.base.add(forwardDir.multiply(-0.55 * scale)).add(0, lift * 1.05 * scale, 0);
        // Der Körper liegt vor dem Stein und sinkt zwischen 25 % und 75 % der Zeit ein
        double sink = smooth(Math.max(0, Math.min(1, (phase - 0.22) / 0.5)));
        float bodyAlpha = (float) (0.75 * Math.min(1, phase / 0.1) * (1 - out));
        if (recording == null) Ghost.draw(context, kill.entity, kill.base.add(forwardDir.multiply(0.35 * scale)).add(0, -sink * (kill.width + 0.25), 0), kill.yaw,
            Ui.mix(0xD8D8DE, color, 0.2f), bodyAlpha, true);
        if (recording == null) buffer = consumers.getBuffer(RenderLayers.entityTranslucent(GLOW));
        try {
            // Erdhügel (flach, etwas breiter als der Körper)
            double mound = Math.min(1, phase / 0.12) * (1 - out);
            box(kill.base.add(forwardDir.multiply(0.3 * scale)).add(0, -0.12 + 0.14 * mound, 0), side, forwardDir, 0.42 * scale, 0.07, 0.95 * scale, 0x4B3A2A);
            box(kill.base.add(forwardDir.multiply(0.3 * scale)).add(0, -0.05 + 0.14 * mound, 0), side, forwardDir, 0.34 * scale, 0.02, 0.85 * scale, 0x5E8A3A);
            // Grabstein: Sockel, Platte, abgerundeter Kopf aus Stufen
            int rock = 0x8E8E96, dark = 0x6A6A72;
            box(stone.add(0, 0.06 * scale, 0), side, forwardDir, 0.36 * scale, 0.06 * scale, 0.14 * scale, dark);
            box(stone.add(0, 0.5 * scale, 0), side, forwardDir, 0.28 * scale, 0.38 * scale, 0.08 * scale, rock);
            box(stone.add(0, 0.92 * scale, 0), side, forwardDir, 0.22 * scale, 0.04 * scale, 0.08 * scale, rock);
            box(stone.add(0, 0.98 * scale, 0), side, forwardDir, 0.14 * scale, 0.03 * scale, 0.08 * scale, rock);
            // Eingelassenes Kreuz auf der Vorderseite, hell in der Akzentfarbe
            Vec3d face = stone.add(forwardDir.multiply(0.085 * scale));
            box(face.add(0, 0.6 * scale, 0), side, forwardDir, 0.025 * scale, 0.17 * scale, 0.006, Ui.mix(0xE8E8EE, color, 0.35f));
            box(face.add(0, 0.66 * scale, 0), side, forwardDir, 0.1 * scale, 0.025 * scale, 0.006, Ui.mix(0xE8E8EE, color, 0.35f));
        } finally {
            // neu holen statt merken: Schichtwechsel (und die Geisterfigur) schließen den alten Puffer ab
            buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        }
        // Staub beim Auftauchen
        if (phase < 0.2) {
            float dust = (float) (1 - phase / 0.2);
            for (int i = 0; i < 8; i++) {
                double a = i * 0.785 + kill.born % 7, r = 0.3 + phase * 3;
                orb(stone.add(Math.cos(a) * r, 0.1 + phase, Math.sin(a) * r).subtract(0, lift * 1.05 * scale, 0), 0.12, 0x9A8A78, 0.25f * dust);
            }
        }
    }

    /** Quader um centre (halbe Maße entlang side, oben, forward), schattiert wie die Vögel */
    private void box(Vec3d centre, Vec3d side, Vec3d fwd, double hx, double hy, double hz, int rgb) {
        Vec3d x = side.multiply(hx), y = new Vec3d(0, hy, 0), z = fwd.multiply(hz);
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) c[i] = centre.add((i & 1) == 0 ? x.negate() : x).add((i & 2) == 0 ? y.negate() : y).add((i & 4) == 0 ? z.negate() : z);
        int[][] faces = {{2, 3, 7, 6}, {0, 4, 5, 1}, {4, 6, 7, 5}, {0, 1, 3, 2}, {1, 5, 7, 3}, {0, 2, 6, 4}};
        for (int[] q : faces) { // beide Drehrichtungen: die Ebene verwirft Rückseiten
            tri(c[q[0]], c[q[1]], c[q[2]], rgb);
            tri(c[q[0]], c[q[2]], c[q[3]], rgb);
            tri(c[q[2]], c[q[1]], c[q[0]], rgb);
            tri(c[q[3]], c[q[2]], c[q[0]], rgb);
        }
    }

    /** Konfetti: bunte Blättchen platzen nach oben, drehen sich im Fallen und flattern seitlich */
    private void confetti(Kill kill, double phase, float fade, int color, int color2) {
        Random rnd = new Random(kill.born);
        Vec3d centre = kill.base.add(0, kill.height * 0.7, 0);
        double t = phase * 2.0; // Sekunden
        for (int i = 0; i < 70; i++) {
            Vec3d v = new Vec3d(rnd.nextGaussian() * 1.6, 3.5 + rnd.nextDouble() * 3, rnd.nextGaussian() * 1.6);
            double drag = 1 - Math.exp(-t * 2.2);
            Vec3d p = centre.add(v.multiply(drag / 2.2)).add(Math.sin(t * 6 + i) * 0.15, -2.2 * t * t * 0.5 * (0.6 + rnd.nextDouble() * 0.4), Math.cos(t * 5 + i) * 0.15);
            int rgb = i % 3 == 0 ? color : i % 3 == 1 ? color2 : java.awt.Color.HSBtoRGB(rnd.nextFloat(), 0.7f, 1f) & 0xFFFFFF;
            double spin = t * (6 + rnd.nextDouble() * 8) + i, s = 0.07 + rnd.nextDouble() * 0.04;
            Vec3d a = right.multiply(Math.cos(spin) * s).add(up.multiply(Math.sin(spin) * s * 0.5)), b = up.multiply(Math.cos(spin * 0.7) * s).subtract(right.multiply(Math.sin(spin) * s * 0.4));
            quad(p.subtract(a).subtract(b), p.add(a).subtract(b), p.add(a).add(b), p.subtract(a).add(b), rgb, Math.min(1f, fade * 1.6f), Math.min(1f, fade * 1.6f));
        }
        if (phase < 0.15) orb(centre, 0.6 + phase * 4, Ui.mix(color, 0xFFFFFF, 0.5f), (float) (0.5 * (1 - phase / 0.15)));
    }

    /** Implosion: Lichtfunken stürzen in einen dunklen Kern, der kurz vor dem Ende hell aufblitzt */
    private void implode(Kill kill, double phase, float fade, int color, int color2) {
        Random rnd = new Random(kill.born);
        Vec3d centre = kill.base.add(0, kill.height * 0.5, 0);
        double pull = Math.pow(Math.min(1, phase / 0.8), 2.2);
        for (int i = 0; i < 40; i++) {
            Vec3d dir = new Vec3d(rnd.nextGaussian(), rnd.nextGaussian() * 0.7, rnd.nextGaussian()).normalize();
            double r = (kill.height + 1.2) * (1 - pull) * (0.7 + rnd.nextDouble() * 0.5), swirl = pull * 3 + i;
            Vec3d at = centre.add(dir.rotateY((float) swirl).multiply(r)), tail = centre.add(dir.rotateY((float) (swirl - 0.4)).multiply(r * 1.25 + 0.2));
            line(tail, at, 0.03, Ui.mix(color, color2, (float) rnd.nextDouble()), (float) (0.9 * (1 - pull * 0.6)));
        }
        double core = 0.15 + 0.35 * (1 - pull);
        orb(centre, core * 2.2, color, 0.3f * fade);
        if (phase > 0.78) { // Blitz
            float flash = (float) Math.sin(Math.min(1, (phase - 0.78) / 0.22) * Math.PI);
            orb(centre, 0.4 + (phase - 0.78) * 9, 0xFFFFFF, 0.8f * flash);
            orb(centre, 1.2 + (phase - 0.78) * 12, color2, 0.3f * flash);
        }
    }

    /** Wirbel: drei Lichtarme drehen sich spiralförmig nach oben und ziehen sich zusammen */
    private void vortex(Kill kill, double phase, float fade, int color, int color2) {
        Vec3d base = kill.base;
        for (int arm = 0; arm < 3; arm++) {
            Vec3d previous = null;
            for (int i = 0; i <= 36; i++) {
                double u = i / 36.0, h = u * (kill.height + 1.5) * Math.min(1, phase * 2.2);
                double r = (kill.width * 0.9 + 0.5) * (1 - u * 0.7) * (1 - phase * 0.5), a = arm * 2.094 + u * 9 + phase * 8;
                Vec3d point = base.add(Math.cos(a) * r, h, Math.sin(a) * r);
                if (previous != null) line(previous, point, 0.05 * (1 - u * 0.6), Ui.mix(color, color2, (float) u), fade * (float) (1 - u * 0.5));
                previous = point;
            }
        }
        orb(base.add(0, kill.height * 0.5, 0), kill.width + 0.4, color, 0.3f * fade);
    }

    /** Blitz: gezackter Strahl aus dem Himmel, Lichtblitz am Körper, Nachglühen am Boden */
    private void lightning(Kill kill, double phase, float fade, int color, int color2) {
        Random rnd = new Random(kill.born);
        float flash = (float) (phase < 0.35 ? 1 : (1 - phase) / 0.65);
        Vec3d top = kill.base.add(0, 14, 0), previous = top;
        for (int i = 1; i <= 14; i++) {
            double u = i / 14.0;
            Vec3d point = top.add((rnd.nextDouble() - 0.5) * 1.2 * (1 - u * 0.6), -14 * u + kill.height * u * 0.5, (rnd.nextDouble() - 0.5) * 1.2 * (1 - u * 0.6));
            if (i == 14) point = kill.base.add(0, kill.height * 0.5, 0);
            line(previous, point, 0.22, color, 0.35f * flash);
            line(previous, point, 0.06, Ui.mix(color2, 0xFFFFFF, 0.6f), flash);
            if (i % 4 == 0) { // Seitenarm
                Vec3d branch = point.add((rnd.nextDouble() - 0.5) * 2.5, -1.2, (rnd.nextDouble() - 0.5) * 2.5);
                line(point, branch, 0.035, color2, 0.7f * flash);
            }
            previous = point;
        }
        orb(kill.base.add(0, kill.height * 0.5, 0), 1.6, Ui.mix(color, 0xFFFFFF, 0.5f), 0.6f * flash);
        orb(kill.base.add(0, 0.05, 0), 1.2 + phase, color, 0.35f * fade);
    }

    /** Nova: eine Lichtkugel dehnt sich aus, drei Ringe in allen Achsen, heller Kern */
    private void nova(Kill kill, double phase, float fade, int color, int color2) {
        Vec3d centre = kill.base.add(0, kill.height * 0.5, 0);
        double r = 0.3 + (1 - Math.pow(1 - phase, 3)) * (kill.height + 1.2);
        for (int axis = 0; axis < 3; axis++) {
            Vec3d previous = null;
            for (int i = 0; i <= 48; i++) {
                double a = Math.PI * 2 * i / 48, x = Math.cos(a) * r, y = Math.sin(a) * r;
                Vec3d point = centre.add(axis == 0 ? new Vec3d(x, y, 0) : axis == 1 ? new Vec3d(x, 0, y) : new Vec3d(0, x, y));
                if (previous != null) line(previous, point, 0.06, axis == 1 ? color : color2, fade);
                previous = point;
            }
        }
        orb(centre, r * 1.1, color, 0.25f * fade);
        orb(centre, 0.6 * (1 - phase), 0xFFFFFF, fade);
    }

    /** Seele: ein Lichtball löst sich aus der Brust und steigt mit Schweif schwankend auf */
    private void soul(Kill kill, double phase, float fade, int color, int color2) {
        Vec3d start = kill.base.add(0, kill.height * 0.6, 0);
        Vec3d previous = null;
        for (int j = 0; j <= 16; j++) {
            double back = Math.max(0, phase - j * 0.012);
            Vec3d point = start.add(Math.sin(back * 14) * 0.35, Math.pow(back, 0.8) * 5, Math.cos(back * 11) * 0.25);
            if (previous != null) line(previous, point, 0.16 * (1 - j / 16.0), Ui.mix(color, color2, j / 16f), fade * (1 - j / 16f));
            previous = point;
        }
        Vec3d head = start.add(Math.sin(phase * 14) * 0.35, Math.pow(phase, 0.8) * 5, Math.cos(phase * 11) * 0.25);
        orb(head, 0.5, color, 0.5f * fade);
        orb(head, 0.16, 0xFFFFFF, fade);
    }

    /** Aufsteigende Ringe: vier Lichtringe lösen sich nacheinander vom Boden und steigen am Körper hoch */
    private void risingRings(Kill kill, double phase, float fade, int color, int color2) {
        for (int k = 0; k < 4; k++) {
            double p = Math.max(0, Math.min(1, phase * 1.6 - k * 0.15));
            if (p <= 0) continue;
            double y = p * (kill.height + 1.2), r = (kill.width * 0.8 + 0.35) * (1 + p * 0.4);
            float a = (float) (1 - p) * fade + 0.15f * fade;
            Vec3d previous = null;
            for (int i = 0; i <= 40; i++) {
                double t = Math.PI * 2 * i / 40;
                Vec3d point = kill.base.add(Math.cos(t) * r, y, Math.sin(t) * r);
                if (previous != null) line(previous, point, 0.05, k % 2 == 0 ? color : color2, a);
                previous = point;
            }
        }
    }

    /** Auflösen: der Körper zerfällt in kleine Lichtquadrate, die nach oben und außen treiben */
    private void dissolve(Kill kill, double phase, float fade, int color, int color2) {
        Random rnd = new Random(kill.born);
        double half = kill.width * 0.5;
        for (int i = 0; i < 70; i++) {
            double x = (rnd.nextDouble() - 0.5) * 2 * half, y = rnd.nextDouble() * kill.height, z = (rnd.nextDouble() - 0.5) * 2 * half;
            double delay = rnd.nextDouble() * 0.35, p = Math.max(0, (phase - delay) / (1 - delay));
            Vec3d at = kill.base.add(x * (1 + p * 1.5), y + p * p * 2.5 + p * rnd.nextDouble(), z * (1 + p * 1.5));
            double s = 0.07 * (1 - p * 0.6);
            float a = (float) (p <= 0 ? 0.9 : (1 - p)) * fade + 0.05f;
            int tone = Ui.mix(color, color2, rnd.nextFloat());
            Vec3d r = right.multiply(s), u = up.multiply(s);
            quad(at.subtract(r).subtract(u), at.add(r).subtract(u), at.add(r).add(u), at.subtract(r).add(u), tone, a, a);
        }
    }

    /** Geist: die Gestalt steigt als leuchtender, gläserner Umriss auf, wiegt sich und verblasst; darunter ein Ring */
    private void ghost(Kill kill, double phase, int color, int color2) {
        double rise = Math.pow(phase, 0.8) * 2.8, sway = Math.sin(phase * 9) * 0.12 * phase;
        float fade = (float) (Math.min(1, phase * 6) * Math.pow(1 - phase, 1.3));
        double s = kill.height / 1.8; // Maßstab gegenüber einem Spieler
        double yaw = Math.toRadians(kill.yaw);
        Vec3d forwardDir = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3d base = kill.base.add(0, rise, 0).add(side.multiply(sway));
        int tone = Ui.mix(color, color2, (float) phase);
        // Echte Gestalt des Wesens (jedes Mob mit eigenem Modell); nur ohne Modell die Blöcke unten
        if (recording == null && Ghost.draw(context, kill.entity, base, kill.yaw, Ui.mix(tone, 0xFFFFFF, 0.35f), 0.55f * fade)) {
            // Leuchtender Kern hinter der Figur, damit sie wie ein Geist strahlt
            orb(base.add(0, kill.height * 0.55, 0), Math.max(kill.height, kill.width) * 0.8, tone, 0.18f * fade);
        } else if (kill.humanoid) {
            // Körperteile wie beim Spielermodell (Blöcke): Kopf, Rumpf, Arme, Beine; die Arme heben sich langsam
            double lift = Math.toRadians(-20 - 60 * Math.min(1, phase * 1.5));
            part(base, side, forwardDir, 0, 1.5 * s, 0, 0.25 * s, 0.25 * s, 0.25 * s, 0, tone, fade);              // Kopf
            part(base, side, forwardDir, 0, 1.125 * s, 0, 0.25 * s, 0.375 * s, 0.125 * s, 0, tone, fade);          // Rumpf
            part(base, side, forwardDir, 0.375 * s, 1.375 * s, 0, 0.125 * s, 0.375 * s, 0.125 * s, lift, tone, fade); // Arm rechts (Drehpunkt Schulter)
            part(base, side, forwardDir, -0.375 * s, 1.375 * s, 0, 0.125 * s, 0.375 * s, 0.125 * s, lift, tone, fade); // Arm links
            double trail = 0.25 * Math.sin(phase * 6);
            part(base, side, forwardDir, 0.125 * s, 0.75 * s, 0, 0.125 * s, 0.375 * s, 0.125 * s, trail, tone, fade * 0.8f);  // Bein rechts
            part(base, side, forwardDir, -0.125 * s, 0.75 * s, 0, 0.125 * s, 0.375 * s, 0.125 * s, -trail, tone, fade * 0.8f); // Bein links
        } else {
            part(base, side, forwardDir, 0, kill.height / 2, 0, kill.width / 2, kill.height / 2, kill.width / 2, 0, tone, fade);
        }
        orb(base.add(0, kill.height * 0.55, 0), kill.height * 0.7, tone, 0.22f * fade);
        // kleine Lichter, die mit aufsteigen
        for (int i = 0; i < 8; i++) {
            double a = i * 0.785 + phase * 5, r = 0.5 + 0.2 * Math.sin(i * 1.7);
            orb(base.add(Math.cos(a) * r, kill.height * (0.2 + 0.1 * i) - phase * 0.6, Math.sin(a) * r), 0.06, 0xFFFFFF, fade);
        }
        // Ring am Boden, der nach außen läuft
        double r = 0.4 + Math.pow(phase, 0.5) * 1.6;
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
            line(kill.base.add(Math.cos(a) * r, 0.04, Math.sin(a) * r), kill.base.add(Math.cos(b) * r, 0.04, Math.sin(b) * r), 0.04, color, (float) (1 - phase) * 0.8f);
        }
    }

    /** Ein gläserner Block der Geist-Gestalt; Mitte (x, y, z) in Körperrichtung, halbe Maße, Neigung um die Querachse am oberen Ende */
    private void part(Vec3d base, Vec3d side, Vec3d forwardDir, double x, double y, double z, double hx, double hy, double hz, double swing, int color, float alpha) {
        Vec3d[] c = new Vec3d[8];
        Vec3d pivot = base.add(side.multiply(x)).add(0, y + hy, 0).add(forwardDir.multiply(z));
        for (int i = 0; i < 8; i++) {
            double lx = (i & 1) == 0 ? -hx : hx, ly = ((i & 2) == 0 ? -hy : hy) - hy, lz = (i & 4) == 0 ? -hz : hz;
            // Drehung um die Querachse (für Arme und Beine) am Drehpunkt oben
            double ry = ly * Math.cos(swing) - lz * Math.sin(swing), rz = ly * Math.sin(swing) + lz * Math.cos(swing);
            c[i] = pivot.add(side.multiply(lx)).add(0, ry, 0).add(forwardDir.multiply(rz));
        }
        for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, 0.16f * alpha, 0.26f * alpha);
        for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.022, Ui.mix(color, 0xFFFFFF, 0.6f), 0.85f * alpha);
    }

    /** Lichtsäule nach oben und drei Ringe (der bisherige Effekt) */
    private void pillar(Kill kill, double phase, float fade, int color) {
        double top = kill.height + phase * 6;
        for (int side = 0; side < 4; side++) {
            double a = side * Math.PI / 2;
            Vec3d off = new Vec3d(Math.cos(a), 0, Math.sin(a)).multiply(0.12 * (1 - phase));
            quad(kill.base.add(off), kill.base.subtract(off), kill.base.subtract(off).add(0, top, 0), kill.base.add(off).add(0, top, 0), color, 0.8f * fade, 0);
        }
        for (int ring = 0; ring < 3; ring++) {
            double r = (0.3 + ring * 0.35) + phase * 2.2;
            double y = kill.base.y + 0.05 + ring * kill.height * 0.35;
            for (int i = 0; i < 48; i++) {
                double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
                line(new Vec3d(kill.base.x + Math.cos(a) * r, y, kill.base.z + Math.sin(a) * r), new Vec3d(kill.base.x + Math.cos(b) * r, y, kill.base.z + Math.sin(b) * r), 0.05, color, fade * (1 - ring * 0.25f));
            }
        }
        orb(kill.base.add(0, kill.height * 0.6, 0), 0.6 * (1 - phase) + 0.2, color, 0.5f * fade);
    }

    /** Zerspringen: Splitter fliegen aus der Gestalt nach außen und fallen */
    private void shatter(Kill kill, double phase, float fade, int color, int color2) {
        Random seed = new Random(kill.born);
        double time = phase * 1.4;
        for (int i = 0; i < 26; i++) {
            Vec3d dir = new Vec3d(seed.nextGaussian(), seed.nextDouble() * 1.2 + 0.2, seed.nextGaussian()).normalize().multiply(1.5 + seed.nextDouble() * 2);
            Vec3d start = kill.base.add((seed.nextDouble() - 0.5) * kill.width, seed.nextDouble() * kill.height, (seed.nextDouble() - 0.5) * kill.width);
            Vec3d p = start.add(dir.multiply(time)).add(0, -3.5 * time * time, 0);
            double turn = time * 8 + i, s = 0.09 + seed.nextDouble() * 0.1;
            Vec3d along = new Vec3d(Math.cos(turn), Math.sin(turn * 0.7), Math.sin(turn)).normalize(), across = along.crossProduct(new Vec3d(0, 1, 0.3)).normalize();
            Vec3d tip = p.add(along.multiply(s * 2)), l = p.subtract(along.multiply(s)).add(across.multiply(s)), r = p.subtract(along.multiply(s)).subtract(across.multiply(s));
            int tone = Ui.mix(color, color2, seed.nextFloat());
            quad(tip, l, r, r, tone, 0.6f * fade, 0.35f * fade);
            line(tip, l, 0.015, 0xFFFFFF, fade);
            line(r, tip, 0.015, 0xFFFFFF, fade);
        }
        orb(kill.base.add(0, kill.height * 0.5, 0), kill.height * (0.4 + phase), color, 0.4f * fade);
    }

    /** Würfel-Explosion: Glaswürfel springen hoch, drehen sich und fallen */
    private void cubeBurst(Kill kill, double phase, float fade, int color, int color2) {
        Random seed = new Random(kill.born);
        double time = phase * 1.4;
        for (int i = 0; i < 14; i++) {
            Vec3d dir = new Vec3d(seed.nextGaussian() * 0.8, 1.6 + seed.nextDouble() * 1.4, seed.nextGaussian() * 0.8);
            Vec3d p = kill.base.add(0, kill.height * 0.5, 0).add(dir.multiply(time)).add(0, -4 * time * time, 0);
            glassCube(p, 0.1 + seed.nextDouble() * 0.12, time * 4 + i, time * 3, Ui.mix(color, color2, seed.nextFloat()), fade);
        }
        orb(kill.base.add(0, kill.height * 0.5, 0), kill.height * 0.6, color, 0.3f * fade);
    }

    /** Gezündetes TNT: ruhiges Zeichen mit Restzeit im HUD (TntMarks), am Boden zieht sich ein Ring zu; nur was man sieht */
    private void tnt(MinecraftClient client, float tickDelta) {
        for (Entity entity : near) {
            if (!(entity instanceof net.minecraft.entity.TntEntity tnt) || tnt.isRemoved() || tnt.squaredDistanceTo(client.player) > 48 * 48 || !Visuals.visible(client, tnt)) continue;
            double seconds = Math.max(0, (tnt.getFuse() - tickDelta) / 20.0);
            float left = (float) Math.min(1, seconds / 4.0);
            int color = tntColor(left);
            Vec3d at = tnt.getLerpedPos(tickDelta);
            groundRing(at, 0.75 + 0.55 * left, 0.035, color, 0.85f);
            groundRing(at, 0.75, 0.018, color, 0.35f);
            WaypointMarks.tnt(at.add(0, 1.55, 0), at.distanceTo(eye), color, seconds, left);
        }
    }

    /** Von Weiß über warmes Gelb nach Rot, je näher die Explosion */
    static int tntColor(float left) {
        return left > 0.5f ? Ui.mix(0xFFC861, 0xF2F4F8, (left - 0.5f) * 2) : Ui.mix(0xFF4B4B, 0xFFC861, left * 2);
    }

    /** Eigene Wegpunkte (nur mit dem Modul) und die aus der Gruppe (gleiche Dimension, gleicher Server, falls mitgeschickt) */
    private void beacons(MinecraftClient client, long now) {
        int color = settings.color("waypoints.color");
        boolean labels = settings.on("waypoints.labels");
        String waypoint = net.minecraft.text.Text.translatable("whitevisuals.waypoint").getString();
        String style = settings.get("waypoints.style");
        boolean own = settings.enabled("waypoints");
        if (own) for (Waypoints.Point point : waypoints.list(client)) {
            beacon(style, point.pos(), point.color(), Waypoints.icon(point.type()), labels ? point.label() : null, now, 1);
        }
        // schnelle Wegpunkte: eigenes Ping-Design (Wellen am Boden statt Lichtsäule), blenden in der letzten Sekunde aus
        if (own) for (Waypoints.Quick quick : waypoints.quick(client)) {
            float left = Math.min(1, (Waypoints.QUICK_MS - (now - quick.at())) / 1000f);
            ping(quick.point().pos(), color, labels ? waypoint : null, now, now - quick.at(), left);
        }
        int friends = settings.color("waypoints.friendcolor");
        for (Online.Waypoint shared : OnlineClient.groupPoints(client)) {
            Vec3d at = Vec3d.ofBottomCenter(new net.minecraft.util.math.BlockPos(shared.x(), shared.y(), shared.z()));
            long age = now - shared.at();
            if (shared.quick()) {
                ping(at, friends, shared.name(), now, age, Math.min(1, (Waypoints.QUICK_MS - age) / 1000f));
                continue;
            }
            boolean typed = java.util.Arrays.asList(Waypoints.TYPES).contains(shared.label());
            String kind = typed ? net.minecraft.text.Text.translatable("whitevisuals.waypoint." + shared.label()).getString() : shared.label();
            beacon(style, at, typed ? new Waypoints.Point(0, 0, 0, shared.label()).color() : friends, typed ? Waypoints.icon(shared.label()) : Ui.Icon.PERSON, labels ? (kind.isEmpty() ? shared.name() : age < 6000 ? shared.name() + " · " + kind : kind) : null, now, 1);
        }
    }

    /**
     * Schneller Wegpunkt („Ping“): zwei Wellen laufen am Boden nach außen, darüber ein heller Punkt auf kurzem Stiel und der Name.
     * Bewusst anders als der lange Wegpunkt (Lichtsäule und Raute), damit man beide sofort auseinanderhält.
     */
    private void ping(Vec3d base, int color, String label, long now, long age, float fade) {
        if (fade <= 0) return;
        double distance = base.distanceTo(eye), scale = Math.max(1, distance / 24);
        for (int wave = 0; wave < 2; wave++) {
            double t = ((age + wave * 600) % 1200) / 1200.0, r = (0.3 + t * 1.6) * scale;
            float a = (float) (1 - t) * fade;
            for (int i = 0; i < 40; i++) {
                double p = Math.PI * 2 * i / 40, q = Math.PI * 2 * (i + 1) / 40;
                line(base.add(Math.cos(p) * r, 0.04, Math.sin(p) * r), base.add(Math.cos(q) * r, 0.04, Math.sin(q) * r), 0.07 * scale, color, a);
            }
            orb(base.add(0, 0.05, 0), r * 0.9, color, 0.06f * (float) (1 - t) * fade); // weicher Schein in der Welle
        }
        double pop = Math.min(1, age / 180.0); // kurzes Aufploppen beim Setzen
        Vec3d head = base.add(0, (0.9 + Math.sin(now / 300.0) * 0.05) * scale * pop, 0);
        line(base, head, 0.03 * scale, Ui.mix(color, 0xFFFFFF, 0.4f), 0.8f * fade);
        orb(head, 0.22 * scale * (1.2 - 0.2 * pop), color, 0.35f * fade);
        orb(head, 0.07 * scale, 0xFFFFFF, 0.8f * fade);
        WaypointMarks.add(settings.get("waypoints.style"), head.add(0, 0.35 * scale, 0), distance, Ui.Icon.PIN, label, fade);
    }

    /** Langer Wegpunkt: je Stil ein anderes Zeichen in der Welt, das Schild dazu zeichnet WaypointMarks im HUD */
    private void beacon(String style, Vec3d base, int color, Ui.Icon icon, String label, long now, float fade) {
        double distance = base.distanceTo(eye), scale = Math.max(1, distance / 24), t = now % 1_000_000L / 1000.0; // weit weg nicht winzig
        if (distance < 2.5) fade *= (float) Math.max(0, (distance - 1) / 1.5); // steht man darauf, stört nichts im Gesicht
        int light = Ui.mix(color, 0xFFFFFF, 0.6f);
        double lift = 1.4;
        boolean near = distance <= 256; // weiter weg liegt der Punkt hinter der Sichtweite: nur noch das Schild
        switch (style) {
            case "compact", "minimal" -> { }
            case "wppin" -> { // Nadel steckt im Boden: kleiner, pulsierender Fleck
                lift = 0.2;
                double r = (0.25 + 0.25 * (t * 0.8 % 1)) * scale;
                if (near) groundRing(base, r, 0.03 * scale, color, fade * (float) (1 - t * 0.8 % 1));
            }
            case "wpcrystal" -> { // schwebender Kristall aus Glas, dreht sich
                double s = 0.34 * scale, h = s * 1.7;
                lift = 1.5 * scale + h + 0.35 * scale;
                if (!near) break;
                Vec3d centre = base.add(0, 1.5 * scale + Math.sin(t * 1.6) * 0.08 * scale, 0), top = centre.add(0, h, 0), low = centre.add(0, -h, 0);
                orb(centre, s * 3.2, color, 0.2f * fade);
                for (int k = 0; k < 4; k++) {
                    double a = t * 0.9 + k * Math.PI / 2, b = a + Math.PI / 2;
                    Vec3d p = centre.add(Math.cos(a) * s, 0, Math.sin(a) * s), q = centre.add(Math.cos(b) * s, 0, Math.sin(b) * s);
                    quad(top, top, p, q, k % 2 == 0 ? light : color, 0.75f * fade, 0.35f * fade);
                    quad(low, low, p, q, k % 2 == 0 ? color : light, 0.5f * fade, 0.25f * fade);
                    line(top, p, 0.025 * scale, light, 0.9f * fade);
                    line(low, p, 0.025 * scale, light, 0.6f * fade);
                    line(p, q, 0.025 * scale, light, 0.9f * fade);
                }
                groundRing(base, 0.4 * scale, 0.03 * scale, color, 0.6f * fade);
            }
            case "wpring" -> { // Landeplatz: Ringe am Boden, Pfeile laufen von oben auf den Punkt zu
                lift = 2.6 * scale;
                if (!near) break;
                groundRing(base, 0.8 * scale, 0.05 * scale, color, 0.95f * fade);
                double wave = t * 0.7 % 1;
                groundRing(base, (0.8 + wave * 0.9) * scale, 0.04 * scale, color, (float) (1 - wave) * 0.7f * fade);
                for (int k = 0; k < 8; k++) { // Marken auf dem Ring
                    double a = t * 0.5 + k * Math.PI / 4;
                    Vec3d dir = new Vec3d(Math.cos(a), 0, Math.sin(a));
                    line(base.add(dir.multiply(0.5 * scale)).add(0, 0.03, 0), base.add(dir.multiply(0.66 * scale)).add(0, 0.03, 0), 0.05 * scale, light, 0.9f * fade);
                }
                for (int k = 0; k < 3; k++) {
                    double p = (t * 0.6 + k / 3.0) % 1, y = (2.1 - p * 1.7) * scale;
                    float a = (float) Math.sin(Math.PI * p) * fade;
                    Vec3d tip = base.add(0, y, 0), up2 = new Vec3d(0, 0.26 * scale, 0), out = new Vec3d(right.x, 0, right.z).normalize().multiply(0.3 * scale);
                    line(tip.add(up2).add(out), tip, 0.06 * scale, light, a);
                    line(tip, tip.add(up2).subtract(out), 0.06 * scale, light, a);
                }
            }
            default -> { // beacon: eine feine Lichtlinie und ein Ring am Boden
                lift = 2.2 * scale;
                if (!near) break;
                Vec3d previous = base;
                for (int i = 1; i <= 12; i++) {
                    Vec3d next = base.add(0, i * i * 0.35 * Math.min(2, scale), 0);
                    float a = (float) Math.pow(1 - (i - 1) / 12.0, 1.4) * fade;
                    line(previous, next, 0.03 * scale, light, 0.8f * a);
                    previous = next;
                }
                groundRing(base, 0.4 * scale, 0.025 * scale, light, 0.8f * fade);
            }
        }
        Vec3d mark = base.add(0, lift, 0);
        if (!near) mark = eye.add(mark.subtract(eye).multiply(200 / distance));
        WaypointMarks.add(style, mark, distance, icon, label, fade);
    }

    /** Liegender Ring auf dem Boden */
    private void groundRing(Vec3d base, double r, double width, int color, float alpha) {
        if (alpha <= 0.01f) return;
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
            line(base.add(Math.cos(a) * r, 0.04, Math.sin(a) * r), base.add(Math.cos(b) * r, 0.04, Math.sin(b) * r), width, color, alpha);
        }
    }

    /** Schrift in der Welt, zur Kamera gedreht, auch hinter Blöcken sichtbar; height = Höhe in Blöcken */
    private void tag(Vec3d at, String label, int color, double height) {
        var font = MinecraftClient.getInstance().textRenderer;
        net.minecraft.text.Text text = Ui.styled(label, true, HP_FONT);
        float scale = (float) (height / HP_FONT), width = font.getWidth(text);
        org.joml.Matrix4f matrix = new org.joml.Matrix4f(entry.getPositionMatrix())
            .translate((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z))
            .rotate(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation()).scale(scale, -scale, scale);
        font.draw(text, -width / 2, -HP_FONT * 0.65f, 0xFF000000 | Ui.mix(color, 0xFFFFFF, 0.75f), false, matrix, consumers,
            net.minecraft.client.font.TextRenderer.TextLayerType.SEE_THROUGH, 0x66000000, 0xF000F0);
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW)); // die Schrift hat den Puffer abgeschlossen
    }

    /** Schriftgröße der Lebens-Anzeigen in der Welt: groß gerastert, dann klein gezeichnet, damit die Kanten scharf bleiben */
    private static final int HP_FONT = 48;

    /**
     * Lebensänderung als ruhige Zahl in der WhiteVisuals-Schrift („−3.5“, „+2“): kurz eingeblendet, steigt sanft auf und läuft aus.
     * Darunter ein feiner Strich, dessen Länge der Menge entspricht. Keine Umrisse, kein Leuchten.
     */
    private void damages(long now) {
        int hurt = settings.color("damagenumbers.color"), healColor = settings.color("damagenumbers.healcolor");
        damages.removeIf(damage -> now - damage.born > 1300);
        var font = MinecraftClient.getInstance().textRenderer;
        org.joml.Quaternionf facing = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        for (Damage damage : damages) {
            double age = (now - damage.born) / 1300.0, ease = 1 - Math.pow(1 - age, 3);
            float alpha = (float) (Math.min(1, age / 0.06) * Math.min(1, (1 - age) / 0.4));
            double amount = Double.parseDouble(damage.text), grow = 1 + Math.min(0.45, amount / 24);
            double height = 0.17 * grow * (age < 0.1 ? 1.12 - 0.12 * age / 0.1 : 1); // kurzer Anschlag, dann ruhig
            // Etwas zur Kamera hin, damit Feuer und Rüstung die Zahl nicht verdecken
            Vec3d base = damage.at.add(0, ease * 0.45, 0);
            base = base.add(eye.subtract(base).normalize().multiply(0.6));
            int color = damage.heal ? healColor : hurt;
            String label = (damage.heal ? "+" : "\u2013") + damage.text; // Halbgeviertstrich als Minus
            net.minecraft.text.Text text = Ui.styled(label, true, HP_FONT);
            float scale = (float) (height / HP_FONT), width = font.getWidth(text);
            org.joml.Matrix4f matrix = new org.joml.Matrix4f(entry.getPositionMatrix())
                .translate((float) (base.x - eye.x), (float) (base.y - eye.y), (float) (base.z - eye.z)).rotate(facing).scale(scale, -scale, scale);
            int a = Math.max(4, Math.round(alpha * 255)) << 24;
            // Schatten der Schrift (eine Rasterzeile versetzt, dunkel): auch vor hellem Himmel lesbar
            font.draw(text, -width / 2, -HP_FONT * 0.65f, a | (color & 0xFFFFFF), true, matrix, consumers,
                net.minecraft.client.font.TextRenderer.TextLayerType.NORMAL, 0, 0xF000F0);
            // Die Schrift hat den Leucht-Puffer abgeschlossen: neu holen, sonst „Not building!“
            buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
            // Mengenstrich unter der Zahl, wächst mit dem Alter von der Mitte nach außen
            double bar = Math.min(0.5, 0.06 + amount * 0.02) * Math.min(1, age / 0.25), y = -height * 0.55;
            Vec3d mid = base.add(up.multiply(y));
            line(mid.subtract(right.multiply(bar)), mid.add(right.multiply(bar)), 0.012, color, alpha * 0.8f);
        }
    }

    private void digit(Vec3d corner, int mask, double size, int color, float alpha) {
        double w = size * 0.8, h = size * 1.6;
        Vec3d[] p = {corner.add(up.multiply(h)), corner.add(right.multiply(w)).add(up.multiply(h)), corner.add(up.multiply(h / 2)),
            corner.add(right.multiply(w)).add(up.multiply(h / 2)), corner, corner.add(right.multiply(w))};
        int[][] lines = {{0, 1}, {1, 3}, {3, 5}, {4, 5}, {2, 4}, {0, 2}, {2, 3}};
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << (6 - i))) == 0) continue;
            line(p[lines[i][0]], p[lines[i][1]], size * 0.22, color, alpha * 0.35f);
            line(p[lines[i][0]], p[lines[i][1]], size * 0.1, 0xFFFFFF, alpha);
        }
    }

    /** Welt-Partikel nahe beim Spieler: Art (kind 0 und 3…10) mit eigener Höhe, Drift und Größe */
    private Mote ambient(MinecraftClient client, String style, long now) {
        Vec3d feet = client.player.getEntityPos();
        double spread = Math.max(24, moteRange * 0.44); // Standard 55 → 24 Blöcke wie bisher
        double x = (random.nextDouble() - 0.5) * spread, z = (random.nextDouble() - 0.5) * spread;
        double gx = random.nextGaussian(), gz = random.nextGaussian();
        return switch (style) {
            case "polardrift" -> {
                int kind = random.nextInt(9);
                double size = settings.number("worldparticles.size") / 100.0 * (0.10 + random.nextDouble() * 0.14);
                double spreadHeight = Math.min(20, moteRange * 0.4);
                Vec3d at = feet.add(x * 1.35, 0.7 + random.nextDouble() * spreadHeight, z * 1.35);
                Vec3d drift = new Vec3d(0.18 + gx * 0.14, -0.025 + random.nextDouble() * 0.12, gz * 0.12);
                long life = Math.round(settings.number("worldparticles.lifetime") * 1000 * (0.78 + random.nextDouble() * 0.44));
                yield new Mote(at, drift, now, life, kind < 2 ? 1 : kind < 6 ? 36 : 37, size);
            }
            case "fallbig", "fallsmall" -> {
                boolean big = style.equals("fallbig");
                yield new Mote(feet.add(x, 1.5 + random.nextDouble() * 11, z),
                    new Vec3d(gx * 0.12, (big ? -1.1 : -0.75) - random.nextDouble() * 0.5, gz * 0.12), now, 3500 + random.nextInt(3500), big ? 39 : 38,
                    settings.number("worldparticles.size") / 100.0 * (big ? 0.075 : 0.035) * (0.8 + random.nextDouble() * 0.4));
            }
            case "glassdust" -> new Mote(feet.add(x, 0.5 + random.nextDouble() * 5, z),
                new Vec3d(gx * 0.12, -0.18 - random.nextDouble() * 0.30, gz * 0.12), now,
                Math.round(settings.number("worldparticles.lifetime") * 1000 * (0.8 + random.nextDouble() * 0.4)), 35,
                settings.number("worldparticles.size") / 100.0 * (0.05 + random.nextDouble() * 0.11));
            case "lineglyphs" -> new Mote(feet.add(x, 0.3 + random.nextDouble() * 4.5, z),
                new Vec3d(gx * 0.04, 0.12 + random.nextDouble() * 0.12, gz * 0.04), now,
                Math.round(settings.number("worldparticles.lifetime") * 1000 * (0.8 + random.nextDouble() * 0.4)), 34,
                settings.number("worldparticles.size") / 100.0 * (0.14 + random.nextDouble() * 0.13));
            case "snow" -> new Mote(feet.add(x, 2 + random.nextDouble() * 10, z), new Vec3d(gx * 0.05, -0.35 - random.nextDouble() * 0.2, gz * 0.05), now, 6000 + random.nextInt(4000), 3, 0.07 + random.nextDouble() * 0.06);
            case "fireflies" -> new Mote(feet.add(x, random.nextDouble() * 4, z), new Vec3d(gx * 0.12, random.nextGaussian() * 0.05, gz * 0.12), now, 5000 + random.nextInt(6000), 4, 0.05);
            case "embers" -> new Mote(feet.add(x, random.nextDouble() * 3 - 1, z), new Vec3d(gx * 0.05, 0.45 + random.nextDouble() * 0.4, gz * 0.05), now, 3000 + random.nextInt(3000), 5, 0.03 + random.nextDouble() * 0.03);
            case "bubbles" -> new Mote(feet.add(x, random.nextDouble() * 4 - 1, z), new Vec3d(gx * 0.03, 0.22 + random.nextDouble() * 0.2, gz * 0.03), now, 4000 + random.nextInt(4000), 6, 0.06 + random.nextDouble() * 0.08);
            case "leaves" -> new Mote(feet.add(x, 3 + random.nextDouble() * 8, z), new Vec3d(gx * 0.1, -0.22 - random.nextDouble() * 0.1, gz * 0.1), now, 7000 + random.nextInt(5000), 7, 0.13 + random.nextDouble() * 0.06);
            case "petals" -> new Mote(feet.add(x, 3 + random.nextDouble() * 8, z), new Vec3d(gx * 0.12, -0.15 - random.nextDouble() * 0.08, gz * 0.12), now, 8000 + random.nextInt(5000), 8, 0.09 + random.nextDouble() * 0.05);
            case "wpfrost" -> { // Frost: rosa Blütenstaub, Funkelsterne und kleine Glaswürfel
                int roll = random.nextInt(20);
                Vec3d at = feet.add(x, random.nextDouble() * 9 - 0.5, z), wind = new Vec3d(gx * 0.12, -0.12 - random.nextDouble() * 0.12, gz * 0.12);
                if (roll < 11) yield new Mote(at, wind, now, 6000 + random.nextInt(5000), 8, 0.035 + random.nextDouble() * 0.035);
                if (roll < 18) yield new Mote(at, wind.multiply(0.3), now, 4000 + random.nextInt(4000), 9, 0.09 + random.nextDouble() * 0.1);
                yield new Mote(at.add(0, 1, 0), wind.multiply(0.25), now, 7000 + random.nextInt(5000), 1, 0.1 + random.nextDouble() * 0.2);
            }
            case "souls" -> new Mote(feet.add(x, random.nextDouble() * 3, z), new Vec3d(gx * 0.04, 0.12 + random.nextDouble() * 0.12, gz * 0.04), now, 5000 + random.nextInt(4000), 13, 0.07 + random.nextDouble() * 0.05);
            case "lanterns" -> new Mote(feet.add(x, random.nextDouble() * 4, z), new Vec3d(gx * 0.03, 0.18 + random.nextDouble() * 0.1, gz * 0.03), now, 9000 + random.nextInt(5000), 14, 0.11 + random.nextDouble() * 0.05);
            case "meteors" -> new Mote(feet.add(x, 14 + random.nextDouble() * 10, z), new Vec3d(6 + gx, -4 - random.nextDouble() * 2, 3 + gz), now, 900 + random.nextInt(700), 15, 0.05);
            case "sparkles" -> new Mote(feet.add(x, random.nextDouble() * 5, z), new Vec3d(gx * 0.02, 0.02, gz * 0.02), now, 3000 + random.nextInt(4000), 9, 0.08 + random.nextDouble() * 0.08);
            case "notes", "hanzi" -> new Mote(feet.add(x, random.nextDouble() * 4, z), new Vec3d(gx * 0.04, 0.08 + random.nextDouble() * 0.1, gz * 0.04), now,
                5000 + random.nextInt(4000), style.equals("notes") ? 11 : 12, 0.28 + random.nextDouble() * 0.16);
            case "dust" -> new Mote(feet.add(x, random.nextDouble() * 5, z), new Vec3d(gx * 0.03, random.nextGaussian() * 0.02, gz * 0.03), now, 6000 + random.nextInt(6000), 10, 0.035 + random.nextDouble() * 0.03);
            case "hearts", "crowns", "dollars", "bolts", "diamonds", "triangles", "flakes", "lines", "cubeburst", "stars", "stars2", "glows", "twinkles", "swords", "mixed" -> { // Formen: schweben in Augenhöhe um dich
                int kind = switch (style) {
                    case "cubeburst" -> 28;
                    case "stars" -> 29;
                    case "stars2" -> 30;
                    case "glows" -> 31;
                    case "twinkles" -> 32;
                    case "swords" -> 33;
                    case "hearts" -> 20;
                    case "crowns" -> 21;
                    case "dollars" -> 22;
                    case "bolts" -> 23;
                    case "diamonds" -> 24;
                    case "triangles" -> 25;
                    case "flakes" -> 26;
                    case "lines" -> 27;
                    default -> 20 + random.nextInt(14);
                };
                boolean physics = settings.on("worldparticles.physics");
                long life = Math.round(settings.number("worldparticles.lifetime") * 1000 * (0.7 + random.nextDouble() * 0.6));
                double size = 0.12 * settings.number("worldparticles.size") / 100.0 * (0.7 + random.nextDouble() * 0.6);
                yield new Mote(feet.add(x, (physics ? 3 : 0.3) + random.nextDouble() * 3.5, z),
                    physics ? new Vec3d(gx * 0.05, -0.45 - random.nextDouble() * 0.3, gz * 0.05) : new Vec3d(gx * 0.04, random.nextGaussian() * 0.03, gz * 0.04), now, life, kind, size);
            }
            default -> new Mote(feet.add(x, random.nextDouble() * 8 - 1, z), new Vec3d(gx * 0.08, 0.05 + random.nextDouble() * 0.12, gz * 0.08), now, 4000 + random.nextInt(5000), 0, 0);
        };
    }

    private String lastMoteStyle = "";
    /** Reichweite der Welt-Partikel in Blöcken (worldparticles.range) */
    private double moteRange = 55;

    private boolean crowded(Vec3d at, double size, long now) {
        for (Mote other : motes) {
            if (other.kind != 1) continue;
            Vec3d p = other.at.add(other.drift.multiply((now - other.born) / 1000.0));
            double gap = (size + other.size) * 2.4 + 2.5;
            if (p.squaredDistanceTo(at) < gap * gap) return true;
        }
        return false;
    }

    private static RenderLayer moteDepth;
    /**
     * Tiefen-Durchgang: blasse Flächen und Scheine schreiben ohnehin nichts. Beim Zeichnen der Farbe werden nur die
     * kräftigen Teile (Flächen und Scheine ab 0.25, alle Linien) als fertige Ecken gemerkt und danach in die Tiefe gesendet.
     */
    private boolean depthCapture, depthOk = true;
    private float[] depthVertices = new float[7 * 4096];
    private int depthCount;

    /**
     * Nur Tiefe, keine Farbe: kräftige Teile der Welt-Partikel (Deckkraft ab 0.25) schreiben Tiefe wie die Partikel des
     * Spiels, weiche Ränder nicht. Gezeichnet nach der Farbe, damit sich die Partikel nicht selbst verdecken. Mit
     * Shaderpack nicht nötig (das Pack zeichnet die Wolken selbst, eigene Shader ersetzt Iris).
     */
    private static RenderLayer moteDepth() {
        if (moteDepth == null) {
            var pipeline = com.mojang.blaze3d.pipeline.RenderPipeline.builder(de.whitevisuals.mixin.PipelinesAccessor.whitevisuals$fogSnippet())
                .withLocation(net.minecraft.util.Identifier.of("whitevisuals", "pipeline/world_motes_depth"))
                .withVertexShader("core/entity").withFragmentShader("core/entity")
                .withShaderDefine("ALPHA_CUTOUT", 0.25f).withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                .withSampler("Sampler0").withColorWrite(false, false).withCull(false).withDepthWrite(true)
                .withVertexFormat(net.minecraft.client.render.VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, com.mojang.blaze3d.vertex.VertexFormat.DrawMode.QUADS)
                .build();
            var setup = net.minecraft.client.render.RenderSetup.builder(pipeline).texture("Sampler0", GLOW).useLightmap().useOverlay().build();
            moteDepth = de.whitevisuals.mixin.RenderLayerInvoker.whitevisuals$of("whitevisuals_world_motes_depth", setup);
        }
        return moteDepth;
    }

    /** Größe eines Bildpunkts je Block Entfernung; in clear() wird keine Linie dünner als gut ein Bildpunkt (sonst zerfällt sie in Punkte) */
    private double pixelSize;
    private boolean fineLines;

    /** Zeichnet ohne Weltnebel: der färbt helle, durchscheinende Teile sonst dunkel, in der Ferne bis schwarz */
    private void clear(Runnable draw) {
        var layer = RenderLayers.eyes(GLOW);
        fineLines = true;
        if (!(consumers instanceof net.minecraft.client.render.VertexConsumerProvider.Immediate immediate)) {
            draw.run();
            fineLines = false;
            return;
        }
        immediate.draw(layer); // Bisheriges noch mit Nebel
        buffer = consumers.getBuffer(layer);
        var fog = com.mojang.blaze3d.systems.RenderSystem.getShaderFog();
        com.mojang.blaze3d.systems.RenderSystem.setShaderFog(((de.whitevisuals.mixin.GameRendererAccessor) MinecraftClient.getInstance().gameRenderer)
            .whitevisuals$fogRenderer().getFogBuffer(net.minecraft.client.render.fog.FogRenderer.FogType.NONE));
        try {
            draw.run();
            immediate.draw(layer);
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFog(fog);
            fineLines = false;
            buffer = consumers.getBuffer(layer);
        }
    }

    private static Vec3d moteAt(Mote mote, double age) {
        return mote.at.add(mote.drift.multiply(age)).add(Math.sin(age * 1.3 + mote.born % 97) * 0.15, 0, Math.cos(age * 1.1 + mote.born % 53) * 0.15);
    }

    private void motes(long now) {
        int color = settings.color("worldparticles.color"), color2 = settings.color("worldparticles.color2");
        boolean starfield = settings.enabled("worldparticles") && settings.get("worldparticles.style").equals("starfield");
        Paint paint = paint("worldparticles", now);
        if (paint.mode() == 0) { // eine Farbe: wie bisher, nur Sättigung und Helligkeit
            color = adjust(color, paint.saturation(), paint.lightness());
            color2 = adjust(color2, paint.saturation(), paint.lightness());
        }
        for (Mote mote : motes) {
            double age = (now - mote.born) / 1000.0;
            float life = (float) ((now - mote.born) / (double) mote.life);
            float fade = Math.min(1, Math.min(life * 5, (1 - life) * 3));
            Vec3d p = moteAt(mote, age);
            Vec3d toward = p.subtract(eye);
            if (toward.lengthSquared() > moteRange * moteRange * 2.6 || outside(p.x, p.y, p.z, Math.max(0.6, mote.size * 3))) continue; // nicht sichtbar: nicht zeichnen
            // dicht vor der Kamera verzerrt die Perspektive einen Würfel zum riesigen Keil: dort weich ausblenden
            double near = toward.length() - mote.size * 2;
            if (near < 1.5) continue;
            fade *= (float) Math.min(1, (near - 1.5) / 3);
            // in der Ferne färbt der Nebel die zarten Flächen dunkel ein (wirkt wie schwarzer Müll): vorher weich ausblenden
            if (fade < 0.02f) continue;
            int tint = paint.mode() == 0 ? -1 : paint.of(color, tone(mote));
            if (mote.kind == 1) {
                classicCube(p, mote.size, age * 0.4 + mote.born % 360, age * 0.27 + mote.born % 17, tint >= 0 ? tint : Ui.mix(color, color2, (float) Math.min(1, mote.size / 0.8)), fade);
            } else if (mote.kind == 2) { // Sternchen: vier lange Strahlen, vier kurze, Kern und Schein; funkelt
                float twinkle = fade * (float) Math.pow(0.5 + 0.5 * Math.sin(age * 3.2 + mote.born % 31), 1.5);
                double s = mote.size * (1.2 + 0.6 * twinkle), turn = Math.sin(age * 0.6 + mote.born % 13) * 0.3;
                Vec3d a = right.multiply(Math.cos(turn)).add(up.multiply(Math.sin(turn))), b = up.multiply(Math.cos(turn)).subtract(right.multiply(Math.sin(turn)));
                int tone = tint >= 0 ? tint : Ui.mix(color, color2, (float) ((mote.born % 100) / 100.0));
                // Sternenhimmel: Strahlen in der Partikelfarbe und kräftiger Schein, damit sie auch am Taghimmel leuchten
                int ray = starfield ? Ui.mix(tone, 0xFFFFFF, 0.35f) : 0xFFFFFF;
                line(p.subtract(a.multiply(s)), p.add(a.multiply(s)), 0.02, ray, 0.9f * twinkle);
                line(p.subtract(b.multiply(s)), p.add(b.multiply(s)), 0.02, ray, 0.9f * twinkle);
                if (starfield) orb(p, s * 2.2, tone, 0.22f * fade);
                Vec3d c = a.add(b).normalize(), d = a.subtract(b).normalize();
                line(p.subtract(c.multiply(s * 0.4)), p.add(c.multiply(s * 0.4)), 0.014, tone, 0.6f * twinkle);
                line(p.subtract(d.multiply(s * 0.4)), p.add(d.multiply(s * 0.4)), 0.014, tone, 0.6f * twinkle);
                orb(p, s * 0.9, tone, 0.3f * fade);
                orb(p, s * 0.18, 0xFFFFFF, fade);
            } else if (mote.kind >= 3) {
                ambientMote(mote, p, age, fade, tint >= 0 ? tint : color, tint >= 0 ? tint : color2, tint);
            } else {
                orb(p, 0.05, 0xFFFFFF, 0.8f * fade);
                orb(p, 0.16, tint >= 0 ? tint : color, 0.25f * fade);
            }
        }
    }

    /** Zeichnet die nahen Welt-Partikel (Schnee, Glühwürmchen, Glut, Blasen, Blätter, Blüten, Funkeln, Staub) */
    /** tint: Farbe aus dem Farbmodus, -1 = eigene Farben der Art (bisheriges Aussehen) */
    private void ambientMote(Mote mote, Vec3d p, double age, float fade, int color, int color2, int tint) {
        double s = mote.size, spin = age * 1.7 + mote.born % 360;
        switch (mote.kind) {
            case 11, 12 -> { // Musiknoten, Schriftzeichen: steigen langsam auf, pendeln und pulsieren leicht
                double pulse = 1 + 0.06 * Math.sin(age * 2.2 + mote.born % 23);
                symbol(mote.kind == 11, (int) (mote.born % 9973), p, s * pulse, Math.sin(age * 1.2 + mote.born % 17) * 0.3, tint >= 0 ? tint : Ui.mix(color, color2, tone(mote)), fade);
            }
            case 38, 39 -> { // Sternschnuppe: heller Kern mit Schein; dahinter bleiben nur kleinere Funken in der Luft zurück und verglühen
                int tone = tint >= 0 ? tint : Ui.mix(color, color2, tone(mote)), seed = (int) (mote.born ^ Double.doubleToLongBits(mote.at.x));
                double step = mote.kind == 39 ? 0.06 : 0.09, stay = step * 14;
                int last = (int) (age / step);
                halo = true; // keine Tiefe: Nebel und Atmosphäre färben den Himmel, und wo Tiefe steht, bliebe ein dunkler Streifen
                try {
                    for (int i = last; i > last - 14 && i >= 0; i--) {
                        double old = age - i * step, gone = old / stay;
                        if (gone >= 1) break;
                        Vec3d spark = moteAt(mote, i * step).add(new Vec3d(hash(seed, i * 3) - 0.5, hash(seed, i * 3 + 1) - 0.7, hash(seed, i * 3 + 2) - 0.5).multiply(old * 0.45 + s * 0.6));
                        float light = fade * (float) ((1 - gone) * (0.65 + 0.35 * Math.sin(age * 14 + i * 2.1)));
                        double r = s * (0.55 - 0.3 * gone) * (0.6 + 0.7 * hash(seed, i));
                        orb(spark, r * 2.6, tone, 0.3f * light);
                        orb(spark, r, Ui.mix(tone, 0xFFFFFF, 0.6f), light);
                    }
                    orb(p, s * 3.4, tone, 0.32f * fade);
                    orb(p, s * 1.7, Ui.mix(tone, 0xFFFFFF, 0.5f), 0.6f * fade);
                    orb(p, s, 0xFFFFFF, fade);
                } finally {
                    halo = false;
                }
            }
            case 36, 37 -> {
                int tone = tint >= 0 ? tint : Ui.mix(color, color2, tone(mote));
                float pulse = (0.55f + 0.45f * (float) Math.sin(age * 3.4 + mote.at().x * 1.1)) * fade;
                if (mote.kind == 36) {
                    double w = s * (0.72 + 0.4 * pulse);
                    Vec3d x = right.multiply(w), y = up.multiply(w * 1.3);
                    line(p.subtract(x), p.add(x), s * 0.13, tone, pulse);
                    line(p.subtract(y), p.add(y), s * 0.095, Ui.mix(tone, 0xFFFFFF, 0.68f), pulse);
                    orb(p, s * 2.5, tone, pulse * 0.43f);
                } else {
                    double wing = s * (0.65 + 0.21 * Math.sin(age * 8 + mote.at().z));
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3d edge = p.add(right.multiply(sign * wing)).add(up.multiply(s * 0.36));
                        Vec3d tip = p.add(right.multiply(sign * wing * 0.55)).add(up.multiply(s * 0.72));
                        quad(p, tip, edge, p.subtract(up.multiply(s * 0.48)), tone, pulse * 0.76f, pulse * 0.43f);
                    }
                    orb(p, s * 1.75, tone, pulse * 0.31f);
                }
            }
            case 35 -> {
                double roll = age * 0.72 + mote.at().x * 1.7;
                Vec3d longAxis = right.multiply(Math.cos(roll)).add(up.multiply(Math.sin(roll))).multiply(s * 1.65);
                Vec3d shortAxis = up.multiply(Math.cos(roll)).subtract(right.multiply(Math.sin(roll)))
                    .multiply(s * (0.35 + 0.32 * Math.sin(2 * roll)));
                int tone = tint >= 0 ? tint : Ui.mix(color, color2, tone(mote));
                Vec3d top = p.add(longAxis), low = p.subtract(longAxis), left = p.add(shortAxis), rightEdge = p.subtract(shortAxis);
                quad(top, left, low, rightEdge, tone, fade * 0.68f, fade * 0.38f);
                line(top, left, s * 0.1, Ui.mix(tone, 0xFFFFFF, 0.5f), fade * 0.86f);
                line(top, rightEdge, s * 0.065, tone, fade * 0.65f);
                orb(top, s * 0.9, tone, fade * 0.27f);
            }
            case 34 -> {
                int seed = (int) (mote.born() ^ Double.doubleToLongBits(mote.at().x));
                double turn = Math.sin(age * 1.6 + hash(seed, 8) * 6) * 0.7;
                Vec3d horizontal = right.multiply(Math.cos(turn)).add(up.multiply(Math.sin(turn))).multiply(s);
                Vec3d vertical = up.multiply(Math.cos(turn)).subtract(right.multiply(Math.sin(turn))).multiply(s);
                int tone = tint >= 0 ? tint : Ui.mix(color, color2, (float) hash(seed, 7));
                Vec3d head = p.add(vertical.multiply(0.72)), tail = p.subtract(vertical.multiply(0.72));
                line(tail, head, s * 0.09, tone, fade);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3d outer = p.add(horizontal.multiply(sign * 0.64));
                    Vec3d tip = outer.add(vertical.multiply(0.34 + 0.22 * hash(seed, sign)));
                    line(tail, outer, s * 0.08, tone, fade * 0.82f);
                    line(outer, tip, s * 0.08, Ui.mix(tone, 0xFFFFFF, 0.4f), fade);
                }
                orb(head, s * 0.8, tone, 0.35f * fade);
            }
            case 13 -> { // Seelen: blasse Flamme mit hellem Kern, die nach oben ausfranst
                float flick = fade * (0.7f + 0.3f * (float) Math.sin(age * 9 + mote.born % 41));
                int tone = tint >= 0 ? tint : Ui.mix(0x7FE8FF, color, 0.3f);
                orb(p, s * 3, tone, 0.18f * flick);
                line(p, p.add(Math.sin(age * 3 + mote.born % 13) * 0.05, s * 4, 0), s * 0.9, tone, 0.45f * flick);
                orb(p, s * 0.7, 0xFFFFFF, 0.9f * flick);
            }
            case 14 -> { // Himmelslaternen: warmes Licht in einem kleinen Papierkörper, steigen ruhig auf
                int tone = tint >= 0 ? tint : Ui.mix(0xFFB24A, color, 0.15f);
                float glow = fade * (0.8f + 0.2f * (float) Math.sin(age * 2 + mote.born % 17));
                orb(p, s * 3.2, tone, 0.2f * glow);
                Vec3d w = right.multiply(s * 0.55), h = up.multiply(s * 0.8);
                quad(p.subtract(w).subtract(h), p.subtract(w).add(h), p.add(w).add(h), p.add(w).subtract(h), tone, 0.75f * glow, 0.75f * glow);
                orb(p.subtract(h.multiply(0.5)), s * 0.4, 0xFFF2C0, glow);
            }
            case 15 -> { // Meteore: heller Kopf mit langem Schweif quer über den Himmel
                meteor(p, mote.drift().normalize(), 3.4, 0.045, tint >= 0 ? tint : Ui.mix(0x9CC4FF, color, 0.35f), fade);
            }
            case 3 -> { // Schnee
                orb(p, s * 2.2, tint >= 0 ? tint : 0xE8F2FF, 0.35f * fade);
                orb(p, s, 0xFFFFFF, 0.95f * fade);
            }
            case 4 -> { // Glühwürmchen: blinken langsam
                float blink = fade * (float) Math.pow(0.5 + 0.5 * Math.sin(age * 2.4 + mote.born % 29), 2);
                orb(p, 0.28, tint >= 0 ? tint : Ui.mix(0xC8FF6A, color, 0.3f), 0.35f * blink);
                orb(p, 0.06, 0xFFFFD0, blink);
            }
            case 5 -> { // Glut: steigt auf, von Gelb nach Rot
                float heat = (float) Math.min(1, age / 2.5);
                int tone = tint >= 0 ? Ui.mix(tint, 0xFFFFFF, 0.3f * (1 - heat)) : Ui.mix(0xFFD24A, 0xFF4A1F, heat);
                line(p.subtract(0, 0.12, 0), p, s, tone, fade);
                orb(p, s * 3, tone, 0.3f * fade);
            }
            case 6 -> { // Blasen: Ring mit Glanzpunkt
                Vec3d previous = null;
                for (int i = 0; i <= 16; i++) {
                    double t = Math.PI * 2 * i / 16;
                    Vec3d point = p.add(right.multiply(Math.cos(t) * s)).add(up.multiply(Math.sin(t) * s));
                    if (previous != null) line(previous, point, 0.012, Ui.mix(color, 0xFFFFFF, 0.5f), 0.8f * fade);
                    previous = point;
                }
                orb(p.add(right.multiply(-s * 0.4)).add(up.multiply(s * 0.4)), s * 0.25, 0xFFFFFF, 0.9f * fade);
            }
            case 7, 8 -> { // Blätter und Blüten: kleines, drehendes Plättchen, das im Wind pendelt
                int tone = tint >= 0 ? tint : mote.kind == 7 ? Ui.mix(0x6FBF3A, 0xE08A2A, (mote.born % 100) / 100f) : Ui.mix(0xFFB3D1, 0xFFFFFF, (mote.born % 100) / 200f);
                Vec3d a = new Vec3d(Math.cos(spin), Math.sin(spin * 0.7) * 0.6, Math.sin(spin)).normalize().multiply(s);
                Vec3d b = a.crossProduct(new Vec3d(0.2, 1, 0.1)).normalize().multiply(s * (mote.kind == 7 ? 0.55 : 0.8));
                quad(p.add(a), p.add(b), p.subtract(a), p.subtract(b), tone, 0.9f * fade, 0.9f * fade);
            }
            case 9 -> { // Funkeln: kleine Sterne, die auf- und abglimmen
                float twinkle = fade * (float) Math.pow(0.5 + 0.5 * Math.sin(age * 4 + mote.born % 37), 3);
                double r = s * (0.6 + twinkle);
                line(p.subtract(right.multiply(r)), p.add(right.multiply(r)), 0.015, 0xFFFFFF, twinkle);
                line(p.subtract(up.multiply(r)), p.add(up.multiply(r)), 0.015, 0xFFFFFF, twinkle);
                orb(p, r * 0.8, Ui.mix(color, color2, 0.5f), 0.35f * twinkle);
            }
            case 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33 -> shapeMote(mote, p, age, fade, tint >= 0 ? tint : settings.on("worldparticles.randomcolor")
                ? java.awt.Color.HSBtoRGB((float) ((mote.born % 1000) / 1000.0), 0.55f, 1f) & 0xFFFFFF : Ui.mix(color, color2, tone(mote)));
            default -> orb(p, s * 1.5, tint >= 0 ? tint : Ui.mix(0xD8D0C0, color2, 0.3f), 0.5f * fade); // Staub
        }
    }

    /**
     * Form-Partikel der Welt-Partikel: Herz, Krone, Dollar, Blitz, Raute, Dreieck, Flocke, Linie; Bewegung nach
     * worldparticles.animation (schweben, pendeln, taumeln, pulsieren), auf Wunsch blinkend (animiertes Alpha) und mit Schein.
     */
    private void shapeMote(Mote mote, Vec3d p, double age, float fade, int color) {
        double speed = settings.number("worldparticles.animspeed") / 100.0, strength = settings.number("worldparticles.animstrength") / 100.0;
        double t = age * speed + mote.born % 97, s = mote.size, turn = 0;
        switch (settings.get("worldparticles.animation")) {
            case "pendulum" -> turn = Math.sin(t * 1.8) * 0.6 * strength;
            case "tumble" -> turn = t * 2.2 * strength;
            case "pulse" -> s *= 1 + 0.25 * strength * Math.sin(t * 3);
            default -> p = p.add(0, Math.sin(t * 1.4) * 0.12 * strength, 0); // schweben
        }
        if (settings.on("worldparticles.animalpha")) fade *= (float) (0.55 + 0.45 * Math.sin(t * 2.3));
        Vec3d a = right.multiply(Math.cos(turn)).add(up.multiply(Math.sin(turn))), b = up.multiply(Math.cos(turn)).subtract(right.multiply(Math.sin(turn)));
        double glow = settings.number("worldparticles.glowsize") / 100.0;
        if (glow > 0.01) {
            if (settings.get("worldparticles.glowtype").equals("type2")) { // Typ 2: scharfer Kreuzschein statt weicher Wolke
                line(p.subtract(a.multiply(s * 3.5 * glow)), p.add(a.multiply(s * 3.5 * glow)), 0.04 * s / 0.12, color, 0.45f * fade);
                line(p.subtract(b.multiply(s * 3.5 * glow)), p.add(b.multiply(s * 3.5 * glow)), 0.04 * s / 0.12, color, 0.45f * fade);
                orb(p, s * 1.6 * glow, color, 0.3f * fade);
            } else orb(p, s * 3.2 * glow, color, 0.22f * fade);
        }
        int light = Ui.mix(color, 0xFFFFFF, 0.45f);
        if (mote.kind == 28) { // Würfel-Explosion: kleine Würfel fliegen pulsierend auseinander und kommen zurück
            double spread = (0.5 + 0.5 * Math.sin(t * 1.7)) * s * 2.2;
            for (int i = 0; i < 6; i++) {
                double an = i * Math.PI / 3 + t * 0.5;
                glassCube(p.add(a.multiply(Math.cos(an) * spread)).add(b.multiply(Math.sin(an) * spread)), s * 0.28, t + i, t * 0.7 + i, color, fade);
            }
            return;
        }
        int cell = switch (mote.kind) { // Feld in particles.png
            case 20 -> 1; // Herz
            case 21 -> 7; // Krone
            case 22 -> 8; // Dollar
            case 23 -> 9; // Blitz
            case 24 -> 2; // Raute
            case 25 -> 5; // Dreieck
            case 26 -> 10; // Schneeflocke
            case 29 -> 0; // Stern
            case 30, 32 -> 11; // vierstrahliges Funkeln
            default -> -1;
        };
        if (cell >= 0) {
            sprite(cell, p, s * (mote.kind == 32 ? 1.25 : 1), turn, color, fade, (float) glow);
            return;
        }
        if (mote.kind == 33) { // Schwert: dunkle Klinge mit hellem Leuchtrand, schräg wie ein Symbol
            Vec3d d1 = a.add(b).normalize(), d2 = a.subtract(b).normalize();
            Vec3d tip = p.add(d1.multiply(s * 1.1)), base = p.subtract(d1.multiply(s * 0.45)), end = p.subtract(d1.multiply(s * 0.95));
            int rim = Ui.mix(color, 0xFFFFFF, 0.35f);
            orb(p, s * 2.2, color, 0.25f * fade);
            line(tip, base, 0.26 * s / 0.12 * 0.12, rim, 0.55f * fade); // Schein der Klinge
            line(tip, base, 0.1 * s / 0.12 * 0.12, Ui.mix(color, 0x101828, 0.75f), fade);
            line(base.add(d2.multiply(s * 0.38)), base.subtract(d2.multiply(s * 0.38)), 0.11 * s / 0.12 * 0.12, rim, fade); // Parierstange
            line(base, end, 0.08 * s / 0.12 * 0.12, Ui.mix(color, 0x101828, 0.6f), fade); // Griff
            orb(end, s * 0.12, rim, fade);
            return;
        }
        if (mote.kind == 31) { // Leuchten: nur ein heller Kern mit Schein
            orb(p, s * 0.5, Ui.mix(color, 0xFFFFFF, 0.6f), fade);
            orb(p, s * 1.6, color, 0.4f * fade);
            return;
        }
        if (mote.kind == 27) line(p.subtract(a.multiply(s)), p.add(a.multiply(s)), 0.035 * s / 0.12, light, fade);
    }

    /** Durchscheinender Würfel: zarte Flächen, helle Kanten und ein weicher Schein */
    /** Würfel der Welt-Partikel: genau der Look aus 0.4.x (Glasflächen, feine helle Kanten, Schein) */
    private void classicCube(Vec3d p, double size, double yaw, double tilt, int color, float fade) {
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            Vec3d local = new Vec3d((i & 1) == 0 ? -size : size, (i & 2) == 0 ? -size : size, (i & 4) == 0 ? -size : size);
            c[i] = p.add(local.rotateX((float) tilt).rotateY((float) yaw));
        }
        for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, 0.2f * fade, 0.3f * fade);
        double width = Math.max(size < 0.12 ? 0.004 : 0.008, size * 0.05); // kleine Würfel: feinere Kanten, bleiben scharf
        // weit weg sieht man die Kanten kaum: dort nur Flächen und Schein (spart 12 Linien je Würfel)
        if (p.squaredDistanceTo(eye) < 48 * 48) {
            for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], width, Ui.mix(color, 0xFFFFFF, 0.6f), 0.9f * fade);
        }
        orb(p, size * 2.6, color, 0.22f * fade);
    }

    private void glassCube(Vec3d p, double size, double yaw, double tilt, int color, float fade) {
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            Vec3d local = new Vec3d((i & 1) == 0 ? -size : size, (i & 2) == 0 ? -size : size, (i & 4) == 0 ? -size : size);
            c[i] = p.add(local.rotateX((float) tilt).rotateY((float) yaw));
        }
        double distance = Math.max(0.1, p.distanceTo(eye));
        Vec3d view = eye.subtract(p).multiply(1 / distance);
        int light = Ui.mix(color, 0xFFFFFF, 0.7f), deep = Ui.mix(color, 0x0A1430, 0.35f);
        double width = Math.max(size < 0.12 ? 0.004 : 0.007, size * 0.04); // kleine Würfel: feinere Kanten, bleiben scharf
        boolean detail = size / distance > 6 * pixelSize; // nur ein paar Bildpunkte groß: Innenleben sieht niemand
        orb(p, size * 3.4, color, 0.1f * fade); // weiter, leiser Hof und engerer Schein
        orb(p, size * 2.1, color, 0.16f * fade);
        boolean[] front = new boolean[8];
        float[] facing = new float[CUBE_FACES.length];
        Vec3d[] normal = new Vec3d[CUBE_FACES.length];
        for (int n = 0; n < CUBE_FACES.length; n++) {
            int[] f = CUBE_FACES[n];
            normal[n] = c[f[0]].add(c[f[2]]).multiply(0.5).subtract(p).multiply(1 / size);
            facing[n] = (float) normal[n].dotProduct(view);
            if (facing[n] > 0) for (int k : f) front[k] = true;
        }
        // Rückseite: dunkler getönt, mit leisen Kanten, die durch das Glas scheinen
        for (int n = 0; n < CUBE_FACES.length; n++) if (facing[n] <= 0) face(c, CUBE_FACES[n], deep, 0.1f * fade, 0.16f * fade);
        if (detail) for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0 && !(front[i] && front[i | bit])) line(c[i], c[i | bit], width * 0.8, color, 0.4f * fade);
        // Vorderseite: streifender Blick spiegelt stärker (Fresnel), oben fällt mehr Licht ein
        for (int n = 0; n < CUBE_FACES.length; n++) {
            if (facing[n] <= 0) continue;
            float rim = (float) Math.pow(1 - Math.min(1, facing[n]), 2.2), sun = (float) Math.max(0, normal[n].y);
            face(c, CUBE_FACES[n], Ui.mix(color, 0xFFFFFF, 0.25f + 0.45f * rim), (0.1f + 0.34f * rim + 0.1f * sun) * fade, (0.05f + 0.2f * rim + 0.16f * sun) * fade);
            if (detail) { // Lichtstreif wandert beim Drehen schräg über die Fläche
                int[] f = CUBE_FACES[n];
                double at = 0.5 + 0.75 * Math.sin(yaw * 1.3 + tilt + n * 1.9), half = 0.09;
                if (at > half && at < 1 - half) {
                    double skew = 0.22 * (0.5 - Math.abs(at - 0.5));
                    quad(c[f[0]].lerp(c[f[1]], at - half), c[f[0]].lerp(c[f[1]], at + half), c[f[3]].lerp(c[f[2]], at + half - skew), c[f[3]].lerp(c[f[2]], at - half - skew), 0xFFFFFF, 0.2f * fade, 0.05f * fade);
                }
            }
        }
        // Kanten: weicher farbiger Saum, darin ein heller Kern
        for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0 && front[i] && front[i | bit]) {
            if (detail) line(c[i], c[i | bit], width * 4.5, color, 0.22f * fade);
            line(c[i], c[i | bit], width, light, 0.95f * fade);
        }
        if (!detail) return;
        // Glanzpunkt auf der höchsten vorderen Ecke, glimmt im Takt der Drehung auf
        int top = -1;
        for (int i = 0; i < 8; i++) if (front[i] && (top < 0 || c[i].y > c[top].y)) top = i;
        float glint = (float) Math.pow(0.5 + 0.5 * Math.sin(yaw * 2.1 + tilt * 1.7), 6) * fade;
        orb(c[top], size * 0.28, 0xFFFFFF, 0.35f * fade + 0.5f * glint);
        if (glint > 0.05f) {
            line(c[top].subtract(right.multiply(size * 0.9 * glint)), c[top].add(right.multiply(size * 0.9 * glint)), width * 0.8, 0xFFFFFF, glint);
            line(c[top].subtract(up.multiply(size * 1.2 * glint)), c[top].add(up.multiply(size * 1.2 * glint)), width * 0.8, 0xFFFFFF, glint);
        }
    }

    private void face(Vec3d[] c, int[] f, int color, float first, float second) {
        quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, first, second);
    }

    /* ---------- Himmel ---------- */

    /** Mehrfarbige Verläufe vom Horizont zum Zenit (Farben unten → oben) */
    private static final java.util.Map<String, int[]> SKY_GRADIENTS = java.util.Map.of(
        "sunsetfade", new int[] {0xFF8A3D, 0xFF3D7A, 0x7A3DFF, 0x10103A},
        "ocean", new int[] {0x7FF0FF, 0x0096FF, 0x0A2A8A, 0x020820},
        "candy", new int[] {0xFFB3E0, 0xC79AFF, 0x8FD8FF, 0x1A1440},
        "toxic", new int[] {0xD4FF3A, 0x2FBF6A, 0x0A4A3A, 0x02100C},
        "ember", new int[] {0xFFD23F, 0xFF5A1F, 0x8A0A2A, 0x100208},
        "polar", new int[] {0xE0FFFC, 0x4FE3FF, 0x5A3AC8, 0x040418},
        "pearl", new int[] {0xFFE4F2, 0xE6D8FF, 0xCFF5EC, 0xBFD8FF},
        "frostdawn", new int[] {0xD2D6F4, 0xA8B2EC, 0x8392DE, 0x6A7CD4},
        "juice", new int[] {0xFFD23F, 0xFF8A3D, 0xFF4F8A, 0x5A1A6A});

    /**
     * Kuppel aus schmalen Ringen, jeder in seiner Farbe des Verlaufs; die Grenzen wogen langsam um den Horizont, damit der
     * Himmel lebt. Unter dem Horizont blendet er aus, oben in den Nachthimmel.
     */
    private static final int DOME_RINGS = 28, DOME_SEGMENTS = 40;
    /** Richtungen der Kuppel-Ecken (Ring × Segment), einmal berechnet: spart je Bild tausende Sinus und Kosinus */
    private static final Vec3d[][] DOME = new Vec3d[DOME_RINGS + 1][DOME_SEGMENTS + 1];
    static {
        for (int ring = 0; ring <= DOME_RINGS; ring++) for (int seg = 0; seg <= DOME_SEGMENTS; seg++) {
            double el = Math.toRadians(-6 + ring * 96.0 / DOME_RINGS), az = Math.toRadians(seg * 360.0 / DOME_SEGMENTS);
            DOME[ring][seg] = new Vec3d(Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
        }
    }

    private void gradientDome(int[] colors, double r, double time, java.util.function.DoubleUnaryOperator a) {
        for (int ring = 0; ring < DOME_RINGS; ring++) {
            double e0 = -6 + ring * 96.0 / DOME_RINGS, e1 = -6 + (ring + 1) * 96.0 / DOME_RINGS;
            for (int seg = 0; seg < DOME_SEGMENTS; seg++) {
                Vec3d mid = DOME[ring][seg].add(DOME[ring + 1][seg + 1]).multiply(0.5 * r);
                if (outside(eye.x + mid.x, eye.y + mid.y, eye.z + mid.z, r * 0.12)) continue; // hinter der Kamera
                double az0 = seg * 360.0 / DOME_SEGMENTS;
                double wave = 0.05 * Math.sin(Math.toRadians(az0) * 2 + time * 0.12);
                double t = Math.max(0, Math.min(1, (e0 + e1) / 2 / 90.0 + wave));
                int color = ramp(colors, t);
                float low = (float) a.applyAsDouble(0.5 * Math.min(1, (e0 + 6) / 10) * (1 - 0.6 * t));
                float high = (float) a.applyAsDouble(0.5 * Math.min(1, (e1 + 6) / 10) * (1 - 0.6 * t));
                quad(eye.add(DOME[ring][seg].multiply(r)), eye.add(DOME[ring][seg + 1].multiply(r)), eye.add(DOME[ring + 1][seg + 1].multiply(r)),
                    eye.add(DOME[ring + 1][seg].multiply(r)), color, low, high);
            }
        }
    }

    private static int ramp(int[] colors, double t) {
        double k = Math.min(0.999, t) * (colors.length - 1);
        int i = (int) k;
        return Ui.mix(colors[i], colors[i + 1], (float) (k - i));
    }

    private Vec3d sky(double azimuth, double elevation, double distance) {
        double az = Math.toRadians(azimuth), el = Math.toRadians(elevation);
        return eye.add(Math.cos(el) * Math.cos(az) * distance, Math.sin(el) * distance, Math.cos(el) * Math.sin(az) * distance);
    }

    /** Kleiner, runder Lichtpunkt (ein Viereck mit weichem Schein, günstig für viele Sterne) */
    private void star(Vec3d p, double size, int rgb, float alpha) {
        orb(p, size * 1.8, rgb, alpha);
    }

    /** Funkelstern: zwei feine Strahlen (waagrecht länger) und ein weicher Kern, zur Kamera gedreht */
    private void sparkle(Vec3d p, double size, int rgb, float alpha) {
        if (alpha < 0.02f) return;
        star(p, size * 2, 0, Ui.mix(rgb, 0xFFFFFF, 0.35f), alpha);
        orb(p, size * 1.4, rgb, 0.55f * alpha);
    }

    /** Himmel-Presets: Polarlicht, Saturn und Milchstraße, Dämmerung, Nebel-Galaxie; weit entfernt, Gelände verdeckt sie */
    /** Sternschnuppe: glühender Kopf, Schweif läuft spitz aus und kühlt von Weiß zur Farbe ab; along zeigt in Flugrichtung */
    private void meteor(Vec3d head, Vec3d along, double length, double width, int color, float alpha) {
        final int parts = 14;
        for (int j = 0; j < parts; j++) {
            double k0 = j / (double) parts, k1 = (j + 1) / (double) parts, fall = Math.pow(1 - k0, 1.6);
            Vec3d from = head.subtract(along.multiply(length * k0)), to = head.subtract(along.multiply(length * k1));
            line(to, from, width * 3.4 * (1 - k0 * 0.75), color, (float) (0.13 * fall * alpha));
            line(to, from, width * (0.15 + 0.85 * fall), Ui.mix(0xFFFFFF, color, (float) Math.min(1, k0 * 1.5)), (float) (0.95 * fall * alpha));
        }
        orb(head, width * 5.5, color, 0.32f * alpha);
        orb(head, width * 1.9, 0xFFFFFF, alpha);
    }

    /** Sternschnuppe am Himmel: Bahn von (az, el) schräg nach unten, k = 0…1 über ihr Leben */
    private void skyMeteor(double az, double el, double k, double R, double scale, int color, float alpha) {
        Vec3d head = sky(az + k * 30, el - k * 20, R), next = sky(az + k * 30 + 0.5, el - k * 20 - 0.333, R);
        double grown = Math.min(1, k * 4); // Schweif wächst beim Eintritt
        meteor(head, next.subtract(head).normalize(), 15 * scale * grown, 0.13 * scale, color, alpha * (float) Math.min(1, Math.sin(Math.PI * k) * 1.8));
    }

    private void skyPreset(long now) {
        String preset = Visuals.skyPreset();
        if (!preset.equals(skyShown)) {
            skyShown = preset;
            skyChanged = now;
        }
        if (preset.equals("none")) return;
        if (NeonSky.is(preset)) { // mit Shaderpack erst am fertigen Bild (Visuals.beforeHandClear)
            if (!HandShader.irisPack()) NeonSky.render(settings, Math.min(1, (now - skyChanged) / Math.max(1f, settings.number("sky.fade"))));
            return;
        }
        float fade = Math.min(1, (now - skyChanged) / Math.max(1f, settings.number("sky.fade"))); // weicher Übergang beim Wechsel
        float bright = settings.number("sky.brightness") / 100f * fade;
        double contrast = 1.5 - settings.number("sky.contrast") / 100.0;
        double time = (now % 3_600_000L) / 1000.0 * settings.number("sky.speed") / 100.0;
        final double R = 60; // näher als der Nebelbeginn, sonst blendet der Nebel alles aus
        // Standard-Kontrast (1): ohne Potenz, das spart je Stern und Band eine teure Rechnung
        java.util.function.DoubleUnaryOperator a = Math.abs(contrast - 1) < 1e-6 ? value -> Math.max(0, Math.min(1, value * bright))
            : value -> Math.pow(Math.max(0, Math.min(1, value * bright)), contrast);
        boolean custom = settings.on("sky.custom");
        int primary = settings.color("sky.primary"), secondary = settings.color("sky.secondary");
        // Finsternis: keine Sterne hinter der dunklen Scheibe
        Vec3d planetDir = sky(140, 34, 1).subtract(eye).normalize();
        double planetCos = Math.cos(Math.asin(Math.min(0.95, 6.2 * settings.number("sky.size") / 100.0 / R)));
        boolean hidesStars = preset.equals("eclipse");
        int starCount = switch (preset) {
            case "ionveil", "magnetstorm" -> 300;
            case "twilight" -> 160;
            case "skglass" -> 90;
            case "golden" -> 40;
            case "cyber" -> 220;
            case "void" -> 260;
            case "storm" -> 0;
            case "rift", "pulsar" -> 420;
            default -> STARS.length;
        };
        // Sterne: Menge und Größe frei einstellbar; über 100 % werden auch die Sterne der ruhigen Himmel aufgefüllt
        double starAmount = settings.number("sky.stars") / 100.0, starSize = settings.number("sky.starsize") / 100.0;
        starCount = (int) Math.min(STARS.length, Math.round(starAmount <= 1 ? starCount * starAmount : starCount + (STARS.length - starCount) * (starAmount - 1)));
        for (int i = 0; i < starCount; i++) {
            Vec3d dir = STARS[i];
            if (dir.y < 0.02 || hidesStars && dir.dotProduct(planetDir) > planetCos || outside(eye.x + dir.x * R, eye.y + dir.y * R, eye.z + dir.z * R, 1)) continue; // hinter der Kamera: gar nicht erst rechnen
            float twinkle = (float) (0.65 + 0.35 * Math.sin(time * 2.1 + i * 1.7));
            orb(eye.x + dir.x * R, eye.y + dir.y * R, eye.z + dir.z * R, (0.09 + STAR_LIGHT[i] * 0.15) * starSize * 1.8, 0xFFFFFF, (float) a.applyAsDouble((0.25 + STAR_LIGHT[i] * 0.75) * twinkle));
        }
        int[] gradient = SKY_GRADIENTS.get(preset);
        if (gradient != null) gradientDome(custom ? new int[] {primary, Ui.mix(primary, secondary, 0.5f), secondary} : gradient, R, time, a);
        switch (preset) {
            case "frostdawn" -> { // Frostdämmerung: lavendelblauer Himmel, auf einer Seite glüht die Sonne orange am Horizont durch den Dunst
                int warm = custom ? secondary : 0xFF9A5C;
                for (int i = 0; i < 48; i++) {
                    double az = 200 + (hash(i, 1) - 0.5) * 70, el = -2 + hash(i, 2) * hash(i, 2) * 26;
                    Vec3d p = sky(az, el, R);
                    orb(p.x, p.y, p.z, 10 + hash(i, 3) * 14, Ui.mix(warm, 0xFFD2B0, (float) (el / 26)), (float) a.applyAsDouble(0.16 * (1 - el / 30)));
                }
            }
            case "storm" -> { // Sturmhimmel: dunkle, ziehende Wolkenbänder, ab und zu ein Wetterleuchten
                gradientDome(new int[] {0x2A2E36, 0x1C1F26, 0x0E1014, 0x08090C}, R, time, a);
                for (int band = 0; band < 5; band++) {
                    double el = 8 + band * 7, drift = time * (0.6 + band * 0.15);
                    for (int i = 0; i < 36; i++) {
                        double az = i * 10 + drift * 4 + band * 13, wobble = Math.sin(i * 1.7 + band + time * 0.3) * 2.5;
                        orb(sky(az, el + wobble, R).x, sky(az, el + wobble, R).y, sky(az, el + wobble, R).z, 7 + (i * 7 + band * 3) % 5, 0x3A3F4A, (float) a.applyAsDouble(0.35));
                    }
                }
                double flash = (time * 0.7) % 4.0;
                if (flash < 0.25) { // kurzes Wetterleuchten hinter den Wolken
                    double az = (Math.floor(time * 0.7 / 4.0) * 97) % 360;
                    Vec3d at = sky(az, 18, R);
                    orb(at.x, at.y, at.z, 40, 0xC8D8FF, (float) a.applyAsDouble(0.6 * (1 - flash / 0.25)));
                }
            }
            case "rift" -> { // Lichtriss: gezackter, leuchtender Spalt quer über den Himmel
                int core = custom ? primary : 0xE8D8FF, glow = custom ? secondary : 0x9B5CFF;
                Vec3d previous = null;
                for (int i = 0; i <= 60; i++) {
                    double f = i / 60.0, az = 40 + f * 140, el = 20 + Math.sin(f * Math.PI) * 45 + Math.sin(f * 37 + time * 0.2) * 2.2;
                    Vec3d point = sky(az, el, R);
                    if (previous != null) {
                        float pulse = (float) (0.75 + 0.25 * Math.sin(time * 1.5 + f * 9));
                        line(previous, point, 3.2, glow, (float) a.applyAsDouble(0.18 * pulse));
                        line(previous, point, 1.0, Ui.mix(glow, core, 0.6f), (float) a.applyAsDouble(0.5 * pulse));
                        line(previous, point, 0.3, core, (float) a.applyAsDouble(0.95));
                    }
                    previous = point;
                }
            }
            case "pulsar" -> { // Pulsar: heller Kern, zwei kreisende Lichtkegel, pulsierende Hülle
                int core = custom ? primary : 0xBFE8FF, beam = custom ? secondary : 0x6FB8FF;
                Vec3d centre = sky(200, 38, R);
                double spin = time * 1.3, size = settings.number("sky.size") / 100.0;
                orb(centre.x, centre.y, centre.z, 6 * size * (1 + 0.15 * Math.sin(time * 6)), beam, (float) a.applyAsDouble(0.35));
                orb(centre.x, centre.y, centre.z, 2.2 * size, core, (float) a.applyAsDouble(0.95));
                for (int side = -1; side <= 1; side += 2) {
                    Vec3d dir = new Vec3d(Math.cos(spin) * side, 0.35 * side, Math.sin(spin) * side).normalize();
                    for (int k = 1; k <= 12; k++) {
                        Vec3d p = centre.add(dir.multiply(k * 2.2 * size));
                        orb(p.x, p.y, p.z, (1.2 + k * 0.45) * size, beam, (float) a.applyAsDouble(0.28 * (1 - k / 13.0)));
                    }
                }
            }
            case "pearl" -> { // Perlmutt: schimmernde Lichtbänder ziehen über den pastellfarbenen Verlauf
                for (int k = 0; k < 6; k++) {
                    double el = 15 + k * 11 + Math.sin(time * 0.3 + k) * 3;
                    Vec3d previous = null;
                    for (int i = 0; i <= 72; i++) {
                        Vec3d point = sky(i * 5 + time * 2 * (k % 2 == 0 ? 1 : -1), el + Math.sin(i * 0.3 + time * 0.5 + k) * 2, R);
                        if (previous != null) line(previous, point, 1.4, Ui.mix(0xFFFFFF, k % 2 == 0 ? 0xFFB8E0 : 0xB8FFE8, 0.5f), (float) a.applyAsDouble(0.12));
                        previous = point;
                    }
                }
            }
            case "cloudyhorizon" -> { // Wolkenhorizont: Dämmerung, über dem Horizont ein Band weicher Wolken
                gradientDome(new int[] {0xFFB070, 0xC86A8A, 0x3A3A6A, 0x0A0A1A}, R, time, a);
                for (int i = 0; i < 90; i++) {
                    double az = i * 4 + time * 0.8, el = 3 + hash(i, 1) * 9;
                    Vec3d p = sky(az, el, R);
                    orb(p.x, p.y, p.z, 4 + hash(i, 2) * 5, Ui.mix(0xFFD8B0, 0x8A7AA8, (float) hash(i, 3)), (float) a.applyAsDouble(0.35));
                }
            }
            case "juice" -> { // Saft: leuchtende Farbtropfen treiben über den warmen Verlauf
                for (int i = 0; i < 26; i++) {
                    double az = hash(i, 1) * 360 + time * (2 + hash(i, 2) * 3), el = 10 + hash(i, 3) * 60 + Math.sin(time * 0.4 + i) * 4;
                    Vec3d p = sky(az, el, R);
                    orb(p.x, p.y, p.z, 3 + hash(i, 4) * 6, i % 3 == 0 ? 0xFFF0A0 : i % 3 == 1 ? 0xFF7AA8 : 0xFFA850, (float) a.applyAsDouble(0.35));
                }
            }
            case "origin" -> { // Ursprung: Strahlen brechen aus einem hellen Punkt hervor und drehen sich langsam
                int core = custom ? primary : 0xFFF4D8, ray = custom ? secondary : 0xFF9A4A;
                Vec3d centre = sky(160, 30, R);
                orb(centre.x, centre.y, centre.z, 3, core, (float) a.applyAsDouble(1));
                orb(centre.x, centre.y, centre.z, 12, ray, (float) a.applyAsDouble(0.35));
                for (int k = 0; k < 24; k++) {
                    double az = 160 + Math.cos(k * 0.2618 + time * 0.05) * (20 + 40 * hash(k, 1)), el = 30 + Math.sin(k * 0.2618 + time * 0.05) * (20 + 40 * hash(k, 1));
                    line(centre, sky(az, el, R), 0.5 + hash(k, 2), ray, (float) a.applyAsDouble(0.25 * (0.6 + 0.4 * Math.sin(time * 2 + k))));
                }
            }
            case "cloudnebula" -> { // Wolken-Nebel: große farbige Nebelwolken mit Sternen dazwischen
                for (int i = 0; i < 70; i++) {
                    double az = 100 + hash(i, 1) * 160 + Math.sin(time * 0.1 + i) * 2, el = 15 + hash(i, 2) * 55;
                    Vec3d p = sky(az, el, R);
                    int tone = custom ? Ui.mix(primary, secondary, (float) hash(i, 3)) : Ui.mix(0x8A4AFF, 0xFF5AA8, (float) hash(i, 3));
                    orb(p.x, p.y, p.z, 5 + hash(i, 4) * 9, tone, (float) a.applyAsDouble(0.22));
                }
            }
            case "moonlit" -> { // Mondnacht: großer Mond mit Hof, tiefblauer Himmel
                gradientDome(new int[] {0x1A2A4A, 0x0E1830, 0x060A18, 0x020308}, R, time, a);
                Vec3d moon = sky(220, 40, R);
                double size = settings.number("sky.size") / 100.0;
                orb(moon.x, moon.y, moon.z, 18 * size, 0x9AB8FF, (float) a.applyAsDouble(0.18));
                orb(moon.x, moon.y, moon.z, 7 * size, 0xE8EEFF, (float) a.applyAsDouble(0.5));
                orb(moon.x, moon.y, moon.z, 4 * size, 0xFFFFFF, (float) a.applyAsDouble(1));
            }
            case "magnetstorm" -> {
                int cyan = custom ? primary : 0x55C6FF, lilac = custom ? secondary : 0xA48AED;
                gradientDome(new int[] {0x17244F, 0x101B42, 0x080D29, 0x040616}, R, time, a);
                double scale = settings.number("sky.size") / 100.0;
                double softness = settings.number("sky.softness") / 100.0;
                for (int band = 0; band < 3; band++) {
                    Vec3d previous = null;
                    for (int j = 0; j <= 56; j++) {
                        double t = j / 56.0, drift = time * (0.8 + band * 0.32);
                        double azimuth = 25 + t * 360 + drift + band * 48;
                        double elevation = 13 + band * 12 + Math.sin(t * Math.PI * 4 - time * 0.25 + band) * 8 * scale;
                        Vec3d at = sky(azimuth, elevation, R);
                        float pulse = (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 6 + time * 0.4 + band));
                        int tone = Ui.mix(cyan, lilac, band * 0.24f + pulse * 0.28f);
                        if (previous != null) {
                            float light = (float) a.applyAsDouble(0.12 + 0.26 * pulse);
                            line(previous, at, (1.8 + softness * 2.4) * scale, tone, light * 0.45f);
                            line(previous, at, 0.16 * scale, Ui.mix(tone, 0xFFFFFF, 0.23f), light * 0.75f);
                        }
                        if (j % 7 == 0) orb(at, (4.5 + 4 * softness) * scale, tone, (float) a.applyAsDouble(0.08 + 0.2 * pulse));
                        previous = at;
                    }
                }
            }
            case "ionveil" -> {
                int teal = custom ? primary : 0x49E8DD;
                int violet = custom ? secondary : 0xA276FF;
                double width = settings.number("sky.size") / 100.0;
                double softness = settings.number("sky.softness") / 100.0;
                gradientDome(new int[] {0x112A38, 0x14203B, 0x0B122A, 0x080B1B}, R, time, a);
                for (int band = 0; band < 3; band++) {
                    Vec3d previous = null, previousTop = null;
                    float previousAlpha = 0;
                    for (int segment = 0; segment <= 72; segment++) {
                        double fraction = segment / 72.0;
                        double azimuth = segment * 5 + band * 35 + time * (0.8 + band * 0.3);
                        double wave = Math.sin(fraction * Math.PI * 4 + time * 0.24 + band);
                        double elevation = 13 + band * 13 + wave * 7 * width;
                        double bandHeight = (5 + 6 * (0.5 + 0.5 * Math.sin(segment * 0.29 - time))) * width;
                        Vec3d bottom = sky(azimuth, elevation, R), top = sky(azimuth, elevation + bandHeight, R);
                        int tone = Ui.mix(teal, violet, (float) (0.5 + 0.5 * Math.sin(fraction * Math.PI * 2 + band)));
                        float alpha = (float) a.applyAsDouble((0.18 + 0.25 * (1 - softness)) * (0.75 + 0.25 * wave));
                        if (previous != null) {
                            quad(previous, bottom, top, previousTop, tone, (previousAlpha + alpha) * 0.5f, 0);
                            line(previous, bottom, 0.22 * width, tone, alpha * 0.9f);
                        }
                        previous = bottom;
                        previousTop = top;
                        previousAlpha = alpha;
                    }
                }
            }
            case "skglass" -> { // Glas-Aurora: heller Pastellhimmel, hohe Lichtvorhänge rundum, schwebende Glaswürfel, Lichtkugeln und Sternschnuppen
                int ice = custom ? primary : 0xA9C8FF, lilac = custom ? secondary : 0xC3AEFF, mint = Ui.mix(ice, 0xB8FFF0, 0.6f);
                gradientDome(custom ? new int[] {Ui.mix(primary, 0xFFFFFF, 0.75f), primary, secondary, secondary} : new int[] {0xEEF2FF, 0xB6C6FF, 0x9FA4F2, 0x8E9CE8}, R, time, v -> a.applyAsDouble(v * 0.85));
                for (int layer = 0; layer < 3; layer++) {
                    int steps = 120, tint = layer == 0 ? lilac : layer == 1 ? ice : mint;
                    double[] light = new double[steps + 1], low = new double[steps + 1];
                    for (int j = 0; j <= steps; j++) { // Anfang und Ende gleich, damit der Kreis schließt
                        double w = Math.PI * 2 * (j % steps) / steps;
                        light[j] = Math.pow(0.5 + 0.5 * Math.sin(w * (5 + layer * 2) + time * 0.18 + Math.sin(w * 3 - time * 0.13) * 2), 2) * (0.55 + 0.45 * Math.sin(w * 17 + time * 0.5 + layer));
                        low[j] = 14 + layer * 9 + 7 * Math.sin(w * 4 + time * 0.12 + layer * 2);
                    }
                    for (int j = 0; j < steps; j++) {
                        double az0 = j * 360.0 / steps, az1 = (j + 1) * 360.0 / steps;
                        float g0 = (float) a.applyAsDouble(0.6 * Math.max(0, light[j])), g1 = (float) a.applyAsDouble(0.6 * Math.max(0, light[j + 1]));
                        if (g0 + g1 < 0.02f) continue;
                        Vec3d m0 = sky(az0, low[j] + 16, R), m1 = sky(az1, low[j + 1] + 16, R);
                        corners(sky(az0, low[j], R), sky(az1, low[j + 1], R), m1, m0, tint, tint, tint, tint, 0, 0, g1, g0);
                        corners(m0, m1, sky(az1, 84, R), sky(az0, 84, R), tint, tint, tint, tint, g0, g1, 0, 0);
                    }
                }
                for (int i = 0; i < 46; i++) { // Lichtkugeln
                    Vec3d at = sky(hash(i, 81) * 360 + time * 0.25, 8 + 70 * hash(i, 82), R * 0.97);
                    double light = 0.45 + 0.55 * Math.sin(time * (0.5 + hash(i, 83)) + i * 2.1);
                    if (light <= 0) continue;
                    orb(at, 0.7 + 2.1 * hash(i, 84), i % 3 == 0 ? mint : 0xE4EEFF, (float) a.applyAsDouble(0.5 * light));
                    orb(at, 0.25 + 0.5 * hash(i, 84), 0xFFFFFF, (float) a.applyAsDouble(0.9 * light));
                }
                for (int i = 0; i < 30; i++) // Glaswürfel taumeln langsam
                    glassCube(sky(hash(i, 85) * 360 + time * (0.15 + 0.2 * hash(i, 86)), 9 + 58 * hash(i, 87) + 1.5 * Math.sin(time * 0.3 + i), 41), (0.35 + 0.95 * Math.pow(hash(i, 88), 2)) * settings.number("sky.size") / 100.0,
                        time * 0.12 + i, time * 0.08 + i * 2, i % 2 == 0 ? ice : lilac, (float) a.applyAsDouble(0.75));
                for (int i = 0; i < 3; i++) { // wenige Sternschnuppen, jede mit Schweif
                    double life = time * (0.09 + 0.03 * i) + i * 0.37, k = (life % 1) / 0.3;
                    int turn = (int) Math.floor(life) * 19 + i;
                    if (k < 1) skyMeteor(hash(turn, 91) * 360, 34 + 34 * hash(turn, 92), k, R * 0.95, 0.7 + 0.5 * hash(turn, 93), i == 1 ? lilac : ice, (float) a.applyAsDouble(1));
                }
            }
            case "starlight" -> { // dichtes Sternenfeld in den Farben echter Sterne, dazu ab und zu eine Sternschnuppe
                for (int i = 0; i < DEEP.length; i++) {
                    if (DEEP[i].y < 0.02) continue;
                    float twinkle = (float) (0.6 + 0.4 * Math.sin(time * 3.1 + i * 2.3));
                    int tint = custom ? Ui.mix(primary, secondary, (i % 7) / 6f) : STAR_TINTS[i % STAR_TINTS.length];
                    Vec3d dir = DEEP[i];
                    orb(eye.x + dir.x * R, eye.y + dir.y * R, eye.z + dir.z * R, (0.06 + DEEP_LIGHT[i] * 0.11) * 1.8, tint, (float) a.applyAsDouble((0.3 + 0.7 * DEEP_LIGHT[i]) * twinkle));
                }
                double cycle = time / 4.5, phase = cycle - Math.floor(cycle);
                if (phase < 0.35) {
                    Random shot = new Random((long) Math.floor(cycle) * 7919L);
                    skyMeteor(shot.nextDouble() * 360, 35 + shot.nextDouble() * 35, phase / 0.35, R, 1, custom ? secondary : 0x9CC4FF, (float) a.applyAsDouble(1));
                }
            }
            case "twilight" -> { // blaue Stunde: tiefes Blau über violettem Horizont, schmale Mondsichel
                for (int i = 0; i < 72; i++) {
                    double az0 = i * 5, az1 = (i + 1) * 5;
                    double west = 0.55 + 0.45 * Math.pow((Math.cos(Math.toRadians(az0 - 270)) + 1) / 2, 2);
                    quad(sky(az0, -4, R), sky(az1, -4, R), sky(az1, 14, R), sky(az0, 14, R), custom ? primary : 0xB06AFF, (float) a.applyAsDouble(0.42 * west), 0);
                    quad(sky(az0, 8, R), sky(az1, 8, R), sky(az1, 50, R), sky(az0, 50, R), custom ? secondary : 0x3A5CFF, (float) a.applyAsDouble(0.22 * west), 0);
                    quad(sky(az0, -2, R), sky(az1, -2, R), sky(az1, 3, R), sky(az0, 3, R), 0xFFD6F0, (float) a.applyAsDouble(0.1 * west), 0);
                }
                Vec3d moon = sky(250, 26, R);
                Vec3d dir = moon.subtract(eye).normalize();
                Vec3d mu = dir.crossProduct(new Vec3d(0, 1, 0)).normalize(), mv = mu.crossProduct(dir).normalize();
                double r = 2.6 * settings.number("sky.size") / 100.0;
                orb(moon, r * 3, 0xD8E4FF, (float) a.applyAsDouble(0.14));
                for (int i = 0; i < 24; i++) { // Sichel: zwischen äußerem Kreis und innerer, gestauchter Kante
                    double t0 = -Math.PI / 2 + Math.PI * i / 24, t1 = -Math.PI / 2 + Math.PI * (i + 1) / 24;
                    Vec3d o0 = moon.add(mu.multiply(Math.cos(t0) * r)).add(mv.multiply(Math.sin(t0) * r)), o1 = moon.add(mu.multiply(Math.cos(t1) * r)).add(mv.multiply(Math.sin(t1) * r));
                    Vec3d n0 = moon.add(mu.multiply(Math.cos(t0) * r * 0.42)).add(mv.multiply(Math.sin(t0) * r)), n1 = moon.add(mu.multiply(Math.cos(t1) * r * 0.42)).add(mv.multiply(Math.sin(t1) * r));
                    quad(o0, o1, n1, n0, 0xF4F7FF, (float) a.applyAsDouble(0.9), (float) a.applyAsDouble(0.75));
                    line(o0, o1, 0.08, 0xFFFFFF, (float) a.applyAsDouble(0.8));
                }
            }
            case "golden" -> { // goldene Stunde: tief stehende Sonne mit weichem Hof, warme Schichten und Lichtstrahlen
                double sunAz = 200 + Math.sin(time * 0.01) * 2, sunEl = 7;
                int warmColor = custom ? primary : 0xFFB040, roseColor = custom ? secondary : 0xFF7A50;
                for (int i = 0; i < 72; i++) {
                    double az0 = i * 5, az1 = (i + 1) * 5;
                    double warm = Math.pow((Math.cos(Math.toRadians(az0 - sunAz)) + 1) / 2, 3);
                    quad(sky(az0, -4, R), sky(az1, -4, R), sky(az1, 18, R), sky(az0, 18, R), warmColor, (float) a.applyAsDouble(0.55 * (0.25 + 0.75 * warm)), 0);
                    quad(sky(az0, 10, R), sky(az1, 10, R), sky(az1, 42, R), sky(az0, 42, R), roseColor, (float) a.applyAsDouble(0.18 * (0.2 + 0.8 * warm)), 0);
                }
                Vec3d sun = sky(sunAz, sunEl, R);
                for (int i = 0; i < 9; i++) { // Strahlen fächern nach oben auf und atmen langsam
                    double spread = -48 + i * 12 + Math.sin(time * 0.15 + i) * 2, el = sunEl + 40 + (i % 3) * 6;
                    float pulse = (float) (0.7 + 0.3 * Math.sin(time * 0.4 + i * 1.9));
                    quad(sun, sun, sky(sunAz + spread + 2.2, el, R), sky(sunAz + spread - 2.2, el, R), warmColor, (float) a.applyAsDouble(0.13 * pulse), 0);
                }
                orb(sun, 15, 0xFF9A30, (float) a.applyAsDouble(0.22));
                orb(sun, 6, 0xFFD27A, (float) a.applyAsDouble(0.5));
                orb(sun, 2.8, 0xFFF6E0, (float) a.applyAsDouble(0.95));
            }
            case "cyber" -> { // Neon-Horizont: Sonne aus Streifen, leuchtende Horizontlinie, Raster am Himmel, das langsam zieht
                int neon = custom ? primary : 0xFF3DCB, cyan = custom ? secondary : 0x3DF2FF;
                for (int i = 0; i < 72; i++) {
                    double az0 = i * 5, az1 = (i + 1) * 5;
                    quad(sky(az0, -3, R), sky(az1, -3, R), sky(az1, 12, R), sky(az0, 12, R), neon, (float) a.applyAsDouble(0.3), 0);
                    line(sky(az0, 0.6, R), sky(az1, 0.6, R), 0.2, cyan, (float) a.applyAsDouble(0.8));
                }
                double shift = (time * 2) % 15;
                for (int k = 0; k < 24; k++) { // Längslinien
                    double az = k * 15 + shift;
                    for (int s = 0; s < 4; s++) line(sky(az, s * 10, R), sky(az, (s + 1) * 10, R), 0.05, cyan, (float) a.applyAsDouble(0.2 * (1 - s / 4.0)));
                }
                for (double el : new double[] {6, 13, 22, 34}) { // Breitenlinien, nach oben schwächer
                    for (int i = 0; i < 72; i++) line(sky(i * 5, el, R), sky((i + 1) * 5, el, R), 0.05, cyan, (float) a.applyAsDouble(0.16 * (1 - el / 45)));
                }
                Vec3d c = sky(180, 14, R);
                Vec3d dir = c.subtract(eye).normalize();
                Vec3d su = dir.crossProduct(new Vec3d(0, 1, 0)).normalize(), sv = su.crossProduct(dir).normalize();
                double r = 9 * settings.number("sky.size") / 100.0;
                int bands = 18;
                for (int k = 0; k < bands; k++) { // unten breite Lücken, nach oben geschlossen
                    double y0 = -r + 2 * r * k / bands, full = 2 * r / bands;
                    double y1 = y0 + full * (k < bands * 0.55 ? 0.35 + 0.65 * k / (bands * 0.55) : 1);
                    double w0 = Math.sqrt(Math.max(0, r * r - y0 * y0)), w1 = Math.sqrt(Math.max(0, r * r - y1 * y1));
                    int tone = Ui.mix(neon, 0xFFD84D, k / (float) bands);
                    quad(c.add(su.multiply(-w0)).add(sv.multiply(y0)), c.add(su.multiply(w0)).add(sv.multiply(y0)), c.add(su.multiply(w1)).add(sv.multiply(y1)),
                        c.add(su.multiply(-w1)).add(sv.multiply(y1)), tone, (float) a.applyAsDouble(0.85), (float) a.applyAsDouble(0.85));
                }
                orb(c, r * 2.2, neon, (float) a.applyAsDouble(0.16));
            }
            case "void" -> { // monochrome Leere: nur Weiß – Lichtringe im Zenit, ziehende Bögen, ein feiner Horizont
                int white = custom ? primary : 0xFFFFFF;
                float pulse = (float) (0.75 + 0.25 * Math.sin(time * 0.6));
                for (int k = 0; k < 4; k++) {
                    double el = 62 + k * 7;
                    for (int i = 0; i < 96; i++) line(sky(i * 3.75, el, R), sky((i + 1) * 3.75, el, R), 0.05 + 0.03 * k, white, (float) a.applyAsDouble((0.35 - k * 0.07) * pulse));
                }
                for (int k = 0; k < 5; k++) {
                    double begin = (time * (4 + k) + k * 72) % 360, el = 20 + k * 8;
                    for (int i = 0; i < 20; i++) {
                        float taper = (float) Math.sin(Math.PI * (i + 0.5) / 20);
                        line(sky(begin + i * 2.5, el, R), sky(begin + (i + 1) * 2.5, el, R), 0.06, custom ? secondary : white, (float) a.applyAsDouble(0.4 * taper));
                    }
                }
                for (int i = 0; i < 72; i++) line(sky(i * 5, 0.3, R), sky((i + 1) * 5, 0.3, R), 0.08, white, (float) a.applyAsDouble(0.25));
            }
            case "eclipse" -> { // Sonnenfinsternis: dunkle Scheibe, Korona mit wehenden Strahlen und ein Diamantring
                Vec3d c = sky(140, 34, R);
                Vec3d dir = c.subtract(eye).normalize();
                Vec3d eu = dir.crossProduct(new Vec3d(0, 1, 0)).normalize(), ev = eu.crossProduct(dir).normalize();
                double r = 6 * settings.number("sky.size") / 100.0;
                int corona = custom ? primary : 0xFFFFFF, glowColor = custom ? secondary : 0xCFE0FF;
                orb(c, r * 3.4, glowColor, (float) a.applyAsDouble(0.14));
                for (int i = 0; i < 64; i++) {
                    double angle = Math.PI * 2 * i / 64, width = Math.PI / 64;
                    double length = r * (1.35 + 0.55 * (0.5 + 0.5 * Math.sin(i * 2.7 + time * 0.3)) * (0.6 + 0.4 * Math.sin(i * 0.9 - time * 0.17)));
                    Vec3d p0 = c.add(eu.multiply(Math.cos(angle - width) * r)).add(ev.multiply(Math.sin(angle - width) * r));
                    Vec3d p1 = c.add(eu.multiply(Math.cos(angle + width) * r)).add(ev.multiply(Math.sin(angle + width) * r));
                    Vec3d tip = c.add(eu.multiply(Math.cos(angle) * length)).add(ev.multiply(Math.sin(angle) * length));
                    quad(p0, p1, tip, tip, corona, (float) a.applyAsDouble(0.45), 0);
                }
                for (int i = 0; i < 64; i++) {
                    double t0 = Math.PI * 2 * i / 64, t1 = Math.PI * 2 * (i + 1) / 64;
                    line(c.add(eu.multiply(Math.cos(t0) * r)).add(ev.multiply(Math.sin(t0) * r)), c.add(eu.multiply(Math.cos(t1) * r)).add(ev.multiply(Math.sin(t1) * r)),
                        0.22, corona, (float) a.applyAsDouble(0.9));
                }
                float sparkle = (float) (0.6 + 0.4 * Math.sin(time * 1.3));
                Vec3d diamond = c.add(eu.multiply(Math.cos(0.7) * r)).add(ev.multiply(Math.sin(0.7) * r));
                orb(diamond, r * 0.55, corona, (float) a.applyAsDouble(0.5 * sparkle));
                orb(diamond, r * 0.13, 0xFFFFFF, (float) a.applyAsDouble(sparkle));
            }
            default -> { }
        }
    }

    private static Vec3d ring(Vec3d centre, Vec3d ru, Vec3d rv, double radius, double angle, double tilt) {
        // Ellipse in der Bildebene, leicht gekippt: wirkt wie ein schräg gesehener Ring
        double x = Math.cos(angle) * radius, y = Math.sin(angle) * radius * 0.28;
        double rx = x * Math.cos(tilt) - y * Math.sin(tilt), ry = x * Math.sin(tilt) + y * Math.cos(tilt);
        return centre.add(ru.multiply(rx)).add(rv.multiply(ry));
    }

    /* ---------- Jahreszeiten ---------- */

    private static final int[] FALL_COLORS = {0xFF8A2A, 0xD9481C, 0xFFB23F, 0xBE6327};
    private final Ground ground = new Ground();
    private String lastSeason = "off";
    private java.lang.ref.WeakReference<net.minecraft.client.world.ClientWorld> seasonWorld = new java.lang.ref.WeakReference<>(null);

    private void seasonTick(MinecraftClient client, long now) {
        String season = Visuals.season();
        if (seasonWorld.get() != client.world || !season.equals(lastSeason)) {
            flakes.clear();
            ground.clear();
            seasonWorld = new java.lang.ref.WeakReference<>(client.world);
            lastSeason = season;
        }
        flakes.removeIf(flake -> now - flake.born > flake.life || flake.at.squaredDistanceTo(client.player.getEntityPos()) > 50 * 50);
        if (season.equals("off")) return;
        if (season.equals("winter") && settings.number("seasons.winterground") > 0) ground.walk(client.world, client.player, near, now);
        int kind = switch (season) {
            case "spring" -> 1;
            case "summer" -> 2;
            case "autumn" -> 3;
            case "halloween" -> 4;
            default -> 0;
        };
        float quality = switch (settings.get("seasons.quality")) {
            case "low" -> 0.5f;
            case "high" -> 1.5f;
            default -> 1f;
        };
        int wanted = Math.round(settings.number("seasons." + season + "particles") * 8.5f * quality); // weites Feld (64 Blöcke), gleiche Dichte nah
        if (flakes.size() > wanted) flakes.subList(wanted, flakes.size()).clear();
        for (int i = 0; i < 30 && flakes.size() < wanted; i++) {
            Vec3d base = client.player.getEntityPos();
            if (kind == 2 || kind == 4) { // Pollen schweben langsam nach oben
                Vec3d at = base.add((random.nextDouble() - 0.5) * 60, random.nextDouble() * 8 - 1, (random.nextDouble() - 0.5) * 60);
                flakes.add(new Flake(at, new Vec3d(random.nextGaussian() * 0.05, 0.08 + random.nextDouble() * 0.08, random.nextGaussian() * 0.05), now, 7000 + random.nextInt(5000), kind, random.nextDouble() * 6));
            } else {
                double fall = kind == 0 ? 0.9 : kind == 1 ? 0.55 : 0.75;
                double span = random.nextBoolean() ? 22 : 64;
                Vec3d at = base.add((random.nextDouble() - 0.5) * span, random.nextDouble() * (span == 24 ? 10 : 16) - 2, (random.nextDouble() - 0.5) * span);
                flakes.add(new Flake(at, new Vec3d(0.25 + random.nextGaussian() * 0.12, -fall * (0.8 + random.nextDouble() * 0.4), random.nextGaussian() * 0.12), now, 14000, kind, random.nextDouble() * 6));
            }
        }
    }

    /** lights: leuchtende Teile (Schein, Pollen, Funken), sonst die festen (Kristalle, Blätter, Fledermäuse) */
    private void flakes(MinecraftClient client, long now, boolean lights) {
        boolean dark = daylight(client) < 0.35f;
        String season = Visuals.season();
        double wind = settings.number("seasons." + season + "wind") / 100.0;
        int tint = settings.color("seasons." + season + "tint");
        for (Flake flake : flakes) {
            boolean glowing = flake.kind == 2 || flake.kind == 4 && flake.spin < 5.3;
            if (glowing != lights && flake.kind != 0) continue;
            double age = (now - flake.born) / 1000.0;
            float fade = (float) Math.min(1, Math.min(age * 1.5, (flake.life / 1000.0 - age) * 0.8));
            double wave = Math.sin(age * 1.4 + flake.spin);
            Vec3d p = flake.at.add(flake.velocity.multiply(age).multiply(wind * 2, 1, wind * 2))
                    .add(wave * wind, 0.12 * wave, Math.cos(age * 1.1 + flake.spin) * wind);
            if (outside(p.x, p.y, p.z, 0.5)) continue;
            int surface = client.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING,
                    (int) Math.floor(p.x), (int) Math.floor(p.z));
            if (p.y <= surface) continue;
            fade *= (float) Math.min(1, (p.y - surface) * 3);
            Vec3d toward = p.subtract(eye);
            if (toward.dotProduct(forward) < -1 || toward.lengthSquared() > 52 * 52) continue;
            double range = toward.length();
            if (range < 0.9) continue;
            fade *= (float) Math.min(1.0, (range - 0.9) / 1.8);
            switch (flake.kind) {
                case 0 -> { // Schnee: dicke weiche Flocken, dazwischen Kristalle
                    boolean soft = flake.spin < 3 || toward.lengthSquared() > 350;
                    if (lights) {
                        orb(p, soft ? 0.075 + 0.03 * flake.spin : 0.11, 0xF4FAFF, (soft ? 0.8f : 0.4f) * fade);
                        if (soft) orb(p, 0.05, 0xFFFFFF, 0.9f * fade);
                    } else if (!soft) snowCrystal(p, age * 0.55 + flake.spin, flake.spin > 4, fade);
                }
                case 4 -> {
                    if (flake.spin < 5.3) {
                        orb(p, 0.17, 0xFF530B, 0.45f * fade);
                        star(p, 0.038, 0xFFB557, fade);
                    } else {
                        Vec3d flap = up.multiply(0.13 * Math.sin(age * 11 + flake.spin));
                        for (int side = -1; side <= 1; side += 2) {
                            Vec3d span = right.multiply(side * 0.31);
                            quad(p, p.add(span.multiply(0.4)).add(up.multiply(0.09)), p.add(span).add(flap),
                                    p.add(span.multiply(0.43)).subtract(up.multiply(0.05)), 0x4C275F, fade, fade);
                        }
                    }
                }
                case 2 -> { // Pollen / Sonnenstaub, nachts Glühwürmchen
                    if (dark) {
                        float pulse = (float) Math.pow(0.5 + 0.5 * Math.sin(age * 1.7 + flake.spin * 5), 3) * fade;
                        orb(p, 0.42, 0xB6F23A, 0.4f * pulse);
                        orb(p, 0.09, 0xF3FFB0, pulse);
                        continue;
                    }
                    orb(p, 0.09, Ui.mix(tint, 0xFFFFFF, 0.3f), 0.35f * fade);
                    star(p, 0.02, 0xFFFFFF, 0.8f * fade);
                }
                default -> { // Blüte oder Blatt: drehendes, flaches Blättchen
                    double turn = age * (flake.kind == 3 ? 2.2 : 3.0) + flake.spin;
                    Vec3d x = new Vec3d(Math.cos(turn), Math.sin(turn * 0.7) * 0.6, Math.sin(turn)).normalize().multiply(flake.kind == 3 ? 0.22 : 0.14);
                    Vec3d z = new Vec3d(-Math.sin(turn), Math.cos(turn * 0.5) * 0.5, Math.cos(turn)).normalize().multiply(flake.kind == 3 ? 0.12 : 0.1);
                    int color = flake.kind == 1 ? Ui.mix(0xFFB8D8, 0xFFFFFF, (float) ((flake.spin % 1))) : FALL_COLORS[(int) (flake.spin * 10) % 4];
                    Vec3d ridge = p.add(0, 0.025, 0);
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3d wing = z.multiply(side);
                        int facet = side > 0 ? color : Ui.mix(color, 0xFFFFFF, 0.32f);
                        quad(p.subtract(x), p.add(wing), p.add(x), ridge, facet, 0.8f * fade, fade);
                    }
                    if (flake.kind == 3) line(p.subtract(x.multiply(1.3)), ridge, 0.009, 0xFFCE78, fade);
                }
            }
        }
    }

    private void snowCrystal(Vec3d centre, double spin, boolean branched, float alpha) {
        double radius = branched ? 0.097 : 0.062;
        for (int arm = 0; arm < 6; arm++) {
            double angle = spin + arm * Math.PI / 3;
            Vec3d axis = right.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle))).multiply(radius);
            line(centre, centre.add(axis), 0.009, 0xF5FCFF, alpha);
            if (branched) {
                Vec3d side = up.multiply(Math.cos(angle)).subtract(right.multiply(Math.sin(angle))).multiply(radius * 0.2);
                Vec3d knot = centre.add(axis.multiply(0.5)), tip = centre.add(axis.multiply(0.72));
                line(knot, tip.add(side), 0.006, 0xD4EEFF, alpha);
                line(knot, tip.subtract(side), 0.006, 0xD4EEFF, alpha);
            }
        }
    }

    private static float daylight(MinecraftClient client) {
        return (float) Math.clamp(0.5 + Math.sin((client.world.getTimeOfDay() % 24000L) * Math.PI / 12000.0) * 2, 0, 1);
    }

    private int groundRadius() {
        return switch (settings.get("seasons.quality")) {
            case "low" -> 12;
            case "high" -> 30;
            default -> 21;
        };
    }

    private void seasonalGround(MinecraftClient client, long now) {
        String season = Visuals.season();
        float density = settings.number("seasons." + season + "ground") / 100f, light = daylight(client);
        if (density <= 0) return;
        double wind = settings.number("seasons." + season + "wind") / 100.0, time = now % 1_000_000L / 1000.0;
        int radius = groundRadius(), cx = (int) Math.floor(eye.x), cz = (int) Math.floor(eye.z);
        for (int x = cx - radius; x <= cx + radius; x++) for (int z = cz - radius; z <= cz + radius; z++) {
            double distance = Math.hypot(x + 0.5 - eye.x, z + 0.5 - eye.z);
            if (distance >= radius) continue;
            Ground.Patch patch = ground.at(client.world, x, z, now);
            if (patch == null || outside(x + 0.5, patch.top, z + 0.5, 0.9)) continue;
            float fade = (float) Math.min(1, (radius - distance) / 5);
            switch (season) {
                case "winter" -> snow(patch, x, z, distance, density, fade, light);
                case "spring" -> litter(patch, x, z, distance, density, fade, light, wind, time, false);
                case "summer" -> daisies(patch, x, z, distance, density, light, wind, time);
                default -> litter(patch, x, z, distance, season.equals("autumn") ? density : density * 0.45f, fade, light, wind, time, true);
            }
        }
    }

    private final float[] snowLevel = new float[(Ground.N + 1) * (Ground.N + 1)];
    private final int[] snowTone = new int[(Ground.N + 1) * (Ground.N + 1)];

    /** Schneepolster eines Blocks: nah fein und mit Spuren, fern grob */
    private void snow(Ground.Patch patch, int x, int z, double distance, float density, float fade, float light) {
        float[] dent = ground.dent(x, z);
        int step = distance < 4.5 || dent != null && distance < 12 ? 1 : distance < 10 ? 3 : Ground.N, points = Ground.N + 1;
        float alpha = Math.min(1, density * 1.35f) * fade, base = patch.top + 0.008f;
        for (int i = 0; i <= Ground.N; i += step) for (int j = 0; j <= Ground.N; j += step) {
            int at = i * points + j;
            float glow = patch.glow[at], bright = Math.max(light, glow * 0.9f);
            snowLevel[at] = patch.height[at] * density * (dent == null ? 1 : 1 - 0.88f * dent[at]);
            int white = Ui.mix(Ui.mix(0x6F87BC, 0xFFFFFF, bright), 0xFFE3BC, glow * (1 - light) * 0.8f); // Laternenschein
            snowTone[at] = Ui.mix(Ui.mix(0x2C3F70, 0x9DB8E2, bright), white, Math.max(0, Math.min(1, patch.tone[at] - (dent == null ? 0 : 0.62f * dent[at]))));
        }
        depthOk = alpha >= 0.25f;
        double size = step / (double) Ground.N;
        for (int i = 0; i < Ground.N; i += step) for (int j = 0; j < Ground.N; j += step) {
            int a = i * points + j, b = (i + step) * points + j, c = b + step, d = a + step;
            float ya = snowLevel[a], yb = snowLevel[b], yc = snowLevel[c], yd = snowLevel[d];
            double x0 = x + i / (double) Ground.N, z0 = z + j / (double) Ground.N;
            // Rückseite sieht nur, wer unter dem Schnee steht
            if ((ya + yb - yc - yd) * (eye.z - z0 - size / 2) + (ya + yd - yb - yc) * (eye.x - x0 - size / 2) + 2 * size * (eye.y - base - (ya + yc) / 2) < 0) continue;
            vertex(x0, base + yd, z0 + size, snowTone[d], alpha, 0.906f, 0.5f);
            vertex(x0 + size, base + yc, z0 + size, snowTone[c], alpha, 0.906f, 0.5f);
            vertex(x0 + size, base + yb, z0, snowTone[b], alpha, 0.906f, 0.5f);
            vertex(x0, base + ya, z0, snowTone[a], alpha, 0.906f, 0.5f);
        }
        // Wo feines und grobes Netz aneinanderstoßen, passen die Kanten nicht genau: eine Schürze nach unten schließt die Spalten
        if (dent == null && (distance < 2.9 || distance > 12.6)) return;
        for (int side = 0; side < 4; side++) for (int k = 0; k < Ground.N; k += step) {
            int far = (side & 1) * Ground.N, i0 = side < 2 ? far : k, j0 = side < 2 ? k : far, i1 = side < 2 ? far : k + step, j1 = side < 2 ? k + step : far;
            int a = i0 * points + j0, b = i1 * points + j1;
            if (snowLevel[a] + snowLevel[b] < 0.01f) continue; // ausgelaufene Kante
            Vec3d from = new Vec3d(x + i0 / (double) Ground.N, base, z + j0 / (double) Ground.N), to = new Vec3d(x + i1 / (double) Ground.N, base, z + j1 / (double) Ground.N);
            quad(from.add(0, snowLevel[a], 0), to.add(0, snowLevel[b], 0), to, from, snowTone[a], alpha, alpha);
        }
    }

    /** Blütenblätter oder Laub: in Nestern, leicht gewölbt; ab und zu hebt eine Böe eines an */
    private void litter(Ground.Patch patch, int x, int z, double distance, float density, float fade, float light, double wind, double time, boolean leaves) {
        double nest = Ground.smooth(x * 0.31, z * 0.31);
        int count = (int) (density * (0.4 + 3.6 * nest * nest) * (leaves ? 1.5 : 2) + Ground.noise(x, z));
        if (distance > 13) count = Math.min(count, 2);
        float bright = 0.3f + 0.7f * Math.max(light, patch.lit * 0.9f);
        for (int i = 0; i < count; i++) {
            double a = Ground.noise(x + i * 97, z), b = Ground.noise(x, z + i * 89 + 7), turn = a * 40;
            double gust = Math.max(0, Math.sin(time * 0.9 + x * 0.35 + z * 0.2 + b * 2) - 0.86) / 0.14 * wind;
            double size = (leaves ? 0.13 : 0.065) * (0.75 + 0.5 * b), lift = gust * 0.12 * a;
            turn += gust * 1.4;
            Vec3d centre = new Vec3d(x + 0.08 + a * 0.84, patch.low + 0.012 + i * 0.002 + lift, z + 0.08 + b * 0.84);
            Vec3d axis = new Vec3d(Math.cos(turn), (a - 0.5) * 0.35 + gust * 0.3, Math.sin(turn)).multiply(size), side = new Vec3d(-Math.sin(turn), 0, Math.cos(turn)).multiply(size * (leaves ? 0.55 : 0.7));
            int color = leaves ? FALL_COLORS[(int) (a * 97) % 4] : Ui.mix(0xFFA9CB, 0xFFF1F7, (float) b);
            if (leaves && Visuals.season().equals("halloween")) color = Ui.mix(color, 0x3A1C33, 0.55f);
            double curl = size * (leaves ? 0.32 : 0.25);
            for (int half = -1; half <= 1; half += 2)
                quad(centre.subtract(axis).add(0, Math.max(0, axis.y), 0), centre.add(side.multiply(half)).add(0, curl, 0), centre.add(axis).add(0, Math.max(0, -axis.y), 0), centre,
                    Ui.mix(0x05060C, half > 0 ? color : Ui.mix(color, 0xFFFFFF, 0.22f), bright), 0.96f * fade, 0.96f * fade);
        }
    }

    /** Gänseblümchen auf Gras, wiegen sich im Wind */
    private void daisies(Ground.Patch patch, int x, int z, double distance, float density, float light, double wind, double time) {
        double nest = Ground.smooth(x * 0.27 + 9, z * 0.27);
        if (!patch.grass || distance > 16) return;
        int count = (int) (density * 5 * Math.max(0, nest - 0.35) + Ground.noise(x, z) * 0.8);
        float bright = 0.3f + 0.7f * Math.max(light, patch.lit * 0.9f), fade = (float) Math.min(1, (16 - distance) / 3);
        for (int i = 0; i < count; i++) {
            double a = Ground.noise(x + i * 97, z), b = Ground.noise(x, z + i * 89 + 7), high = 0.12 + 0.12 * b, sway = Math.sin(time * 1.6 + x * 0.6 + z * 0.4 + a * 3) * 0.05 * wind;
            Vec3d foot = new Vec3d(x + 0.1 + a * 0.8, patch.top, z + 0.1 + b * 0.8), head = foot.add(sway, high, sway * 0.6);
            line(foot, head, 0.012, Ui.mix(0x05060C, 0x4E9A2E, bright), fade);
            int petal = Ui.mix(0x05060C, a < 0.7 ? 0xFFFFFF : 0xFFE79A, bright);
            for (int k = 0; k < 6; k++) {
                double t = k * Math.PI / 3 + a * 6, r = 0.055;
                Vec3d tip = head.add(Math.cos(t) * r, 0.012, Math.sin(t) * r), one = head.add(Math.cos(t - 0.42) * r * 0.65, 0.008, Math.sin(t - 0.42) * r * 0.65), two = head.add(Math.cos(t + 0.42) * r * 0.65, 0.008, Math.sin(t + 0.42) * r * 0.65);
                quad(head, one, tip, two, petal, fade, fade);
            }
            double c = 0.016;
            quad(head.add(-c, 0.014, -c), head.add(c, 0.014, -c), head.add(c, 0.014, c), head.add(-c, 0.014, c), Ui.mix(0x05060C, 0xFFC21F, bright), fade, fade);
        }
    }

    /** Licht am Boden: Glitzern und aufgewirbelter Schnee im Winter, Bodennebel zu Halloween */
    private void groundLights(MinecraftClient client, long now) {
        String season = Visuals.season();
        float density = settings.number("seasons." + season + "ground") / 100f, light = daylight(client);
        double time = now % 1_000_000L / 1000.0;
        int cx = (int) Math.floor(eye.x), cz = (int) Math.floor(eye.z);
        if (season.equals("winter") && density > 0) {
            for (Ground.Puff puff : ground.puffs) {
                double t = (now - puff.born()) / 800.0;
                orb(puff.x() + puff.vx() * t * 0.8, puff.y() + puff.vy() * t - 0.7 * t * t, puff.z() + puff.vz() * t * 0.8, 0.05 + 0.11 * t, Ui.mix(0x8FA6D6, 0xFFFFFF, light), (float) (0.55 * (1 - t)));
            }
            for (int x = cx - 9; x <= cx + 9; x++) for (int z = cz - 9; z <= cz + 9; z++) for (int i = 0; i < 2; i++) {
                double a = Ground.noise(x + i * 131, z), b = Ground.noise(x, z + i * 71 + 3);
                float spark = (float) Math.pow(Math.max(0, Math.sin(time * (0.7 + a) + b * 40 + (eye.x + eye.z) * 2.2)), 24); // blitzt je nach Blickwinkel auf
                if (spark < 0.05f) continue;
                Ground.Patch patch = ground.at(client.world, x, z, now);
                if (patch == null || ground.dent(x, z) != null) continue;
                int i0 = 1 + (int) (a * (Ground.N - 1)), j0 = 1 + (int) (b * (Ground.N - 1)), at = i0 * (Ground.N + 1) + j0;
                Vec3d p = new Vec3d(x + i0 / (double) Ground.N, patch.top + 0.02 + patch.height[at] * density, z + j0 / (double) Ground.N);
                orb(p, 0.05, 0xBFE2FF, 0.5f * spark);
                orb(p, 0.018, 0xFFFFFF, spark);
            }
        } else if (season.equals("halloween") && density > 0) {
            int cell = 4, reach = Math.min(groundRadius(), 24) / cell;
            for (int gx = Math.floorDiv(cx, cell) - reach; gx <= Math.floorDiv(cx, cell) + reach; gx++) for (int gz = Math.floorDiv(cz, cell) - reach; gz <= Math.floorDiv(cz, cell) + reach; gz++) {
                double a = Ground.noise(gx, gz), b = Ground.noise(gz + 5, gx);
                double x = (gx + a) * cell + Math.sin(time * 0.11 + b * 6) * 2.2, z = (gz + b) * cell + Math.cos(time * 0.09 + a * 6) * 2.2, distance = Math.hypot(x - eye.x, z - eye.z);
                Ground.Patch patch = ground.at(client.world, (int) Math.floor(x), (int) Math.floor(z), now);
                if (patch == null || distance > reach * cell) continue;
                float alpha = (float) (density * 0.5 * (0.7 + 0.3 * Math.sin(time * 0.5 + a * 9)) * Math.min(1, (reach * cell - distance) / 6)) * (0.45f + 0.55f * light);
                int color = b < 0.22 ? 0x59B84A : Ui.mix(0x7A4FC0, 0xB45A8C, (float) a);
                for (int layer = 0; layer < 3; layer++) {
                    double r = 2.6 + a * 1.4 - layer * 0.5, y = patch.top + 0.1 + layer * 0.22 + 0.05 * Math.sin(time * 0.7 + b * 8 + layer);
                    if (outside(x, y, z, r * 1.42)) continue;
                    textured(new Vec3d(x - r, y, z - r), new Vec3d(x + r, y, z - r), new Vec3d(x + r, y, z + r), new Vec3d(x - r, y, z + r), color, alpha, 0f, 0f, 0.5f, 1f);
                }
            }
        }
    }

    /* ---------- Flugbahn-Vorschau ---------- */

    /** radius = Wirkung um den Landepunkt in Blöcken, 0 = keine */
    private record Throw(double speed, double gravity, double drag, float pitchOffset, double radius) {
        Throw(double speed, double gravity, double drag, float pitchOffset) {
            this(speed, gravity, drag, pitchOffset, 0);
        }
    }

    /** Was gerade geworfen oder geschossen würde; null = nichts */
    private Throw throwOf(MinecraftClient client) {
        var player = client.player;
        for (var hand : net.minecraft.util.Hand.values()) {
            var stack = player.getStackInHand(hand);
            var item = stack.getItem();
            boolean using = player.isUsingItem() && player.getActiveHand() == hand;
            if (item instanceof net.minecraft.item.BowItem) {
                if (!using || !settings.on("trajectories.bow")) continue;
                float pull = net.minecraft.item.BowItem.getPullProgress(player.getItemUseTime());
                if (pull >= 0.1f) return new Throw(pull * 3.0, 0.05, 0.99, 0);
            } else if (item instanceof net.minecraft.item.CrossbowItem) {
                if (net.minecraft.item.CrossbowItem.isCharged(stack) && settings.on("trajectories.crossbow")) return new Throw(3.15, 0.05, 0.99, 0);
            } else if (item instanceof net.minecraft.item.TridentItem) {
                if (using && player.getItemUseTime() >= 10 && settings.on("trajectories.trident")) return new Throw(2.5, 0.05, 0.99, 0);
            } else if (item == net.minecraft.item.Items.ENDER_PEARL) {
                if (settings.on("trajectories.pearl")) return new Throw(1.5, 0.03, 0.99, 0);
            } else if (item == net.minecraft.item.Items.SNOWBALL || item == net.minecraft.item.Items.EGG
                || item == net.minecraft.item.Items.BLUE_EGG || item == net.minecraft.item.Items.BROWN_EGG) {
                if (settings.on("trajectories.throwables")) return new Throw(1.5, 0.03, 0.99, 0, Zones.radius(Zones.module(), stack));
            } else if (item == net.minecraft.item.Items.WIND_CHARGE) {
                if (settings.on("trajectories.windcharge")) return new Throw(1.5, 0.0, 1.0, 0, 2.4); // fliegt gerade, ohne Schwerkraft; Stoß bis 2 × Stärke 1,2
            } else if (item == net.minecraft.item.Items.SPLASH_POTION || item == net.minecraft.item.Items.LINGERING_POTION) {
                if (settings.on("trajectories.potions")) return new Throw(0.5, 0.05, 0.99, -20, item == net.minecraft.item.Items.SPLASH_POTION ? 4 : 3); // Wolke der Verweiltränke startet mit 3
            } else if (item == net.minecraft.item.Items.EXPERIENCE_BOTTLE) {
                if (settings.on("trajectories.xp")) return new Throw(0.7, 0.07, 0.99, -20);
            } else if (item == net.minecraft.item.Items.FISHING_ROD && player.fishHook == null) {
                if (settings.on("trajectories.rod")) return new Throw(0.95, 0.03, 0.92, 0);
            }
        }
        return null;
    }

    /** Bahn wie im Spiel Schritt für Schritt (Tempo, Luftwiderstand, Schwerkraft); endet an Block oder Wesen */
    private void trajectory(MinecraftClient client, float tickDelta) {
        if (client.options.hudHidden) return;
        Throw shot = throwOf(client);
        if (shot == null) return;
        var player = client.player;
        String key = client.world.getTime() + ":" + Math.round(player.getYaw(tickDelta) * 4) + ":" + Math.round(player.getPitch(tickDelta) * 4) + ":" + shot;
        if (!key.equals(pathKey)) {
            pathKey = key;
            simulate(client, shot, tickDelta);
        }
        if (pathLanded != null && pathPoints.size() > 1) {
            Visuals.trajectoryDistance = player.getEntityPos().distanceTo(pathPoints.get(pathPoints.size() - 1));
            Visuals.trajectorySeconds = (pathPoints.size() - 1) / 20.0;
        }
        drawPath();
        // berührt eine Hitbox den Ring, wirkt der Wurf dort noch
        if (pathLanded != null && shot.radius > 0 && settings.on("trajectories.radius")) {
            Vec3d end = pathPoints.get(pathPoints.size() - 1);
            int color = settings.color("trajectories.color2");
            groundRing(end, shot.radius, 0.16, color, 0.25f);
            groundRing(end, shot.radius, 0.05, color, 0.95f);
        }
    }

    private String pathKey;
    private List<Vec3d> pathPoints = List.of();
    private net.minecraft.util.hit.HitResult pathLanded;

    private void simulate(MinecraftClient client, Throw shot, float tickDelta) {
        var player = client.player;
        double yaw = Math.toRadians(player.getYaw(tickDelta)), pitch = Math.toRadians(player.getPitch(tickDelta) + shot.pitchOffset);
        Vec3d velocity = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)).multiply(shot.speed);
        Vec3d own = player.getVelocity();
        velocity = velocity.add(own.x, player.isOnGround() ? 0 : own.y, own.z);
        Vec3d position = player.getLerpedPos(tickDelta).add(0, player.getStandingEyeHeight() - 0.1, 0);
        List<Vec3d> points = new ArrayList<>();
        points.add(position);
        net.minecraft.util.hit.HitResult landed = null;
        for (int tick = 0; tick < 200 && landed == null; tick++) {
            Vec3d next = position.add(velocity);
            var block = client.world.raycast(new net.minecraft.world.RaycastContext(position, next, net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, player));
            if (block.getType() != HitResult.Type.MISS) {
                next = block.getPos();
                landed = block;
            }
            Box sweep = new Box(position, next).expand(0.3);
            for (Entity other : client.world.getOtherEntities(player, sweep, e -> e.isAlive() && e.canHit() && !e.isSpectator())) {
                var crossing = other.getBoundingBox().expand(0.3).raycast(position, next);
                if (crossing.isPresent()) {
                    next = crossing.get();
                    landed = new net.minecraft.util.hit.EntityHitResult(other, next);
                    break;
                }
            }
            points.add(next);
            position = next;
            velocity = velocity.multiply(shot.drag).add(0, -shot.gravity, 0);
            if (position.y < client.world.getBottomY() - 8) break;
        }
        pathPoints = points;
        pathLanded = landed;
    }

    private void drawPath() {
        List<Vec3d> points = pathPoints;
        var landed = pathLanded;
        if (points.size() < 2) return;
        int first = settings.color("trajectories.color"), last = settings.color("trajectories.color2");
        // Linie: ab etwa 1,2 Blöcken vor dem Auge, damit nichts direkt vor der Kamera liegt
        double travelled = 0;
        for (int i = 1; i < points.size(); i++) {
            Vec3d a = points.get(i - 1), b = points.get(i);
            travelled += a.distanceTo(b);
            if (travelled < 2.5) continue;
            float k = i / (float) points.size();
            int tone = Ui.mix(first, last, k);
            // nah an der Kamera dünner, sonst wirkt die Linie wie ein breiter Lichtkegel
            double near = Math.min(1, a.distanceTo(eye) / 8);
            float appear = (float) Math.min(1, (travelled - 2.5) / 2);
            line(a, b, 0.08 * near + 0.01, tone, 0.2f * appear);
            line(a, b, 0.022 * near + 0.006, Ui.mix(tone, 0xFFFFFF, 0.4f), 0.9f * appear);
        }
        if (landed == null || !settings.on("trajectories.marker")) return;
        Vec3d end = points.get(points.size() - 1);
        Vec3d normal = landed instanceof net.minecraft.util.hit.BlockHitResult blockHit
            ? Vec3d.of(blockHit.getSide().getVector()) : eye.subtract(end).normalize();
        Vec3d u = normal.crossProduct(Math.abs(normal.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize(), v = normal.crossProduct(u).normalize();
        Vec3d centre = end.add(normal.multiply(0.02));
        double pulse = 0.35 + 0.05 * Math.sin(System.currentTimeMillis() / 180.0);
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40, b = Math.PI * 2 * (i + 1) / 40;
            line(centre.add(u.multiply(Math.cos(a) * pulse)).add(v.multiply(Math.sin(a) * pulse)),
                centre.add(u.multiply(Math.cos(b) * pulse)).add(v.multiply(Math.sin(b) * pulse)), 0.035, last, 0.95f);
        }
        orb(centre, 0.45, last, 0.35f);
        orb(centre, 0.1, 0xFFFFFF, 0.95f);
        if (landed instanceof net.minecraft.util.hit.EntityHitResult entityHit) {
            Box box = entityHit.getEntity().getBoundingBox().expand(0.05);
            Vec3d[] c = new Vec3d[8];
            for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
            for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.025, last, 0.8f);
        }
    }

    /* ---------- Kristall-Aura (End-Kristalle) ---------- */

    private void crystals(MinecraftClient client, float tickDelta, long now) {
        String style = settings.get("crystalaura.style");
        int first = settings.color("crystalaura.color"), second = settings.color("crystalaura.color2");
        double size = settings.number("crystalaura.size") / 100.0, time = (now % 1_000_000L) / 1000.0;
        int shown = 0;
        for (Entity entity : near) {
            if (!(entity instanceof net.minecraft.entity.decoration.EndCrystalEntity crystal) || crystal.isRemoved() || crystal.squaredDistanceTo(client.player) > 48 * 48) continue;
            if (++shown > 24) break; // Grenze für viele Kristalle auf einmal
            double phase = time + crystal.getId() * 0.37;
            Vec3d centre = crystal.getLerpedPos(tickDelta).add(0, 1.2 + Math.sin(phase * 2.2) * 0.12, 0);
            if (!bloomByShader) crystalBloom(crystal.getLerpedPos(tickDelta), centre, phase, size, first, second);
            switch (style) {
                case "prism" -> { // gläsernes Prisma, das sich dreht, mit leuchtendem Kern
                    glassCube(centre, 0.55 * size, phase * 0.8, 0.6 + Math.sin(phase) * 0.2, first, 1f);
                    glassCube(centre, 0.32 * size, -phase * 1.3, 0.3, second, 0.8f);
                    orb(centre, 0.7 * size, first, 0.35f);
                    orb(centre, 0.2 * size, 0xFFFFFF, 0.9f);
                }
                case "pulse" -> { // Lichtringe, die vom Boden nach außen laufen
                    Vec3d ground = crystal.getLerpedPos(tickDelta).add(0, 0.03, 0);
                    for (int k = 0; k < 3; k++) {
                        double p = (phase * 0.8 + k / 3.0) % 1.0, r = (0.4 + p * 2.2) * size;
                        for (int i = 0; i < 40; i++) {
                            double a = Math.PI * 2 * i / 40, b = Math.PI * 2 * (i + 1) / 40;
                            line(ground.add(Math.cos(a) * r, 0, Math.sin(a) * r), ground.add(Math.cos(b) * r, 0, Math.sin(b) * r), 0.06 * size, Ui.mix(first, second, (float) p), (float) (1 - p) * 0.9f);
                        }
                    }
                    orb(centre, 0.9 * size, first, 0.3f);
                    orb(centre, 0.25 * size, 0xFFFFFF, 0.9f);
                }
                case "cryorbit" -> { // Kreiselkompass: drei Ringe um drei Achsen, auf jedem läuft ein Licht
                    for (int k = 0; k < 3; k++) {
                        double r = (0.7 + k * 0.2) * size, turn = phase * (0.9 - k * 0.25) * (k == 1 ? -1 : 1), tilt = k * 1.05 + phase * 0.3;
                        int tone = k == 1 ? second : first;
                        Vec3d last = null;
                        for (int i = 0; i <= 56; i++) {
                            double a = Math.PI * 2 * i / 56;
                            Vec3d p = centre.add(new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r).rotateX((float) tilt).rotateY((float) turn));
                            if (last != null) {
                                line(last, p, 0.13 * size, tone, 0.16f);
                                line(last, p, 0.035 * size, Ui.mix(tone, 0xFFFFFF, 0.4f), 0.95f);
                            }
                            last = p;
                        }
                        double a = phase * (2.2 + k * 0.5);
                        Vec3d node = centre.add(new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r).rotateX((float) tilt).rotateY((float) turn));
                        orb(node, 0.2 * size, tone, 0.6f);
                        orb(node, 0.07 * size, 0xFFFFFF, 1f);
                    }
                    orb(centre, 0.6 * size, first, 0.3f);
                }
                case "crysigil" -> { // magischer Kreis am Boden, darüber steigen Zeichen auf
                    Vec3d ground = crystal.getLerpedPos(tickDelta).add(0, 0.03, 0);
                    groundSigil(ground, 1.5 * size, phase * 0.4, first, second, 0.95f);
                    for (int k = 0; k < 9; k++) {
                        double p = (phase * 0.28 + k / 9.0) % 1, a = k * 2.4 + phase * 0.3;
                        rune(ground.add(Math.cos(a) * 1.1 * size, p * 2.6 * size, Math.sin(a) * 1.1 * size), 0.26 * size, k % 2 == 0 ? first : second, (float) Math.sin(Math.PI * p), k * 5, 0);
                    }
                    orb(centre, 0.7 * size, first, 0.28f);
                }
                case "cryaurora" -> { // Lichtvorhang schwingt um den Kristall
                    Vec3d ground = crystal.getLerpedPos(tickDelta).add(0, 0.05, 0);
                    for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 48; i++) {
                        double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48, sway = layer * 2.1 + phase * (layer == 0 ? 0.9 : -0.7);
                        double ra = (1.05 + layer * 0.3 + 0.12 * Math.sin(a * 4 + sway)) * size, rb = (1.05 + layer * 0.3 + 0.12 * Math.sin(b * 4 + sway)) * size;
                        double ha = (1.3 + 0.7 * Math.sin(a * 3 - sway * 1.3)) * size, hb = (1.3 + 0.7 * Math.sin(b * 3 - sway * 1.3)) * size;
                        float g = (float) (0.3 + 0.25 * Math.sin(a * 7 + sway * 2));
                        Vec3d p = ground.add(Math.cos(a) * ra, 0, Math.sin(a) * ra), q = ground.add(Math.cos(b) * rb, 0, Math.sin(b) * rb);
                        quad(p, q, q.add(0, hb, 0), p.add(0, ha, 0), layer == 0 ? first : second, g, 0);
                        line(p, q, 0.05 * size, Ui.mix(layer == 0 ? first : second, 0xFFFFFF, 0.5f), 0.7f);
                    }
                    orb(centre, 0.7 * size, first, 0.3f);
                }
                case "crybloom" -> { // Lotus: Blätter aus Glas öffnen und schließen sich unter dem Kristall
                    double open = 0.65 + 0.2 * Math.sin(phase * 0.9);
                    for (int row = 0; row < 2; row++) for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4 + row * Math.PI / 8 + phase * 0.15, lean = open + row * 0.35, len = (1.25 - row * 0.3) * size;
                        Vec3d dir = new Vec3d(Math.cos(a), 0, Math.sin(a)), wide = new Vec3d(-Math.sin(a), 0, Math.cos(a)).multiply(0.3 * size), foot = centre.add(0, -0.75 * size, 0);
                        Vec3d mid = foot.add(dir.multiply(Math.cos(lean * 0.75) * len * 0.55)).add(0, Math.sin(lean * 0.75) * len * 0.4, 0), tip = foot.add(dir.multiply(Math.cos(lean) * len)).add(0, Math.sin(lean) * len, 0);
                        int tone = row == 0 ? first : second;
                        quad(foot, foot, mid.add(wide), mid, tone, 0.2f, 0.45f);
                        quad(foot, foot, mid, mid.subtract(wide), tone, 0.2f, 0.45f);
                        quad(mid.add(wide), mid, tip, tip, Ui.mix(tone, 0xFFFFFF, 0.3f), 0.5f, 0.7f);
                        quad(mid, mid.subtract(wide), tip, tip, tone, 0.5f, 0.7f);
                        line(mid.add(wide), tip, 0.022 * size, 0xFFFFFF, 0.75f);
                        line(mid.subtract(wide), tip, 0.022 * size, 0xFFFFFF, 0.75f);
                    }
                    orb(centre, 0.8 * size, first, 0.3f);
                }
                case "cryhelix" -> { // Doppelhelix steigt um den Kristall auf
                    Vec3d ground = crystal.getLerpedPos(tickDelta);
                    for (int s = 0; s < 2; s++) {
                        Vec3d last = null;
                        for (int i = 0; i <= 60; i++) {
                            double q = i / 60.0, a = q * Math.PI * 5 + phase * 1.5 + s * Math.PI, r = 0.85 * size * (1 - 0.25 * q);
                            Vec3d p = ground.add(Math.cos(a) * r, q * 2.6 * size, Math.sin(a) * r);
                            float alpha = (float) Math.pow(Math.sin(Math.PI * Math.min(1, q * 0.92 + 0.08)), 0.7);
                            if (last != null) {
                                line(last, p, 0.15 * size, s == 0 ? first : second, 0.18f * alpha);
                                line(last, p, 0.04 * size, Ui.mix(s == 0 ? first : second, 0xFFFFFF, 0.4f), 0.95f * alpha);
                            }
                            if (i % 6 == 0 && s == 0) line(p, ground.add(-Math.cos(a) * r, q * 2.6 * size, -Math.sin(a) * r), 0.018 * size, Ui.mix(first, second, 0.5f), 0.4f * alpha);
                            last = p;
                        }
                    }
                    orb(centre, 0.7 * size, first, 0.28f);
                }
                case "crystar" -> { // Stern: lange weiche Strahlen, zur Kamera gedreht, atmend
                    for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4 + phase * 0.12, len = (k % 2 == 0 ? 2.1 : 1.1) * size * (0.9 + 0.1 * Math.sin(phase * 2 + k));
                        Vec3d tip = polar(centre, len, a), sideA = polar(centre, 0.16 * size, a + Math.PI / 2), sideB = polar(centre, 0.16 * size, a - Math.PI / 2);
                        quad(sideA, sideB, tip, tip, k % 2 == 0 ? first : second, 0.6f, 0f);
                    }
                    facingRing(centre, 1.25 * size, 0.03 * size, second, 0.5f, 0);
                    orb(centre, 1.2 * size, first, 0.35f);
                    orb(centre, 0.4 * size, 0xFFFFFF, 0.9f);
                }
                default -> { // halo: zwei gekippte Lichtringe, Lichtsäule, Funken
                    for (int ring = 0; ring < 2; ring++) {
                        double tilt = ring == 0 ? 0.5 : -0.9, turn = phase * (ring == 0 ? 1.1 : -0.8);
                        Vec3d previous = null;
                        for (int i = 0; i <= 48; i++) {
                            double a = Math.PI * 2 * i / 48;
                            Vec3d point = centre.add(new Vec3d(Math.cos(a) * 0.85 * size, 0, Math.sin(a) * 0.85 * size).rotateX((float) tilt).rotateY((float) turn));
                            if (previous != null) line(previous, point, 0.05 * size, ring == 0 ? first : second, 0.85f);
                            previous = point;
                        }
                    }
                    Vec3d top = centre.add(0, 3.5 * size, 0), bottom = crystal.getLerpedPos(tickDelta);
                    line(bottom, centre, 0.22 * size, first, 0.25f);
                    for (int k = 0; k < 8; k++) line(centre.lerp(top, k / 8.0), centre.lerp(top, (k + 1) / 8.0), 0.22 * size, first, 0.2f * (1 - k / 8f));
                    for (int s = 0; s < 6; s++) {
                        double a = phase * 1.7 + s * Math.PI / 3, r = 1.1 * size;
                        orb(centre.add(Math.cos(a) * r, Math.sin(phase * 3 + s) * 0.4, Math.sin(a) * r), 0.07 * size, second, 0.9f);
                    }
                    orb(centre, 1.0 * size, first, 0.28f);
                    orb(centre, 0.25 * size, 0xFFFFFF, 0.9f);
                }
            }
        }
    }

    /**
     * Ohne Shaderpack fehlt das Leuchten (Bloom), das Complementary dem Kristall gibt: weiche Lichthöfe in drei Größen,
     * langsam drehende Lichtstrahlen und ein Lichtfleck auf dem Block darunter.
     */
    private void crystalBloom(Vec3d base, Vec3d centre, double phase, double size, int first, int second) {
        float breathe = (float) (0.85 + 0.15 * Math.sin(phase * 2.6));
        int warm = Ui.mix(first, 0xFFFFFF, 0.35f);
        orb(centre, 2.8 * size, first, 0.15f * breathe);
        orb(centre, 1.7 * size, first, 0.28f * breathe);
        orb(centre, 0.95 * size, warm, 0.48f * breathe);
        orb(centre, 0.45 * size, 0xFFFFFF, 0.55f * breathe);
        for (int i = 0; i < 8; i++) { // Strahlen in der Bildebene, wie Licht durch Glas
            double a = phase * 0.35 + i * Math.PI / 4, len = (1.4 + 0.5 * Math.sin(phase * 1.3 + i * 2.1)) * size;
            Vec3d tip = polar(centre, len, a); // läuft spitz und durchsichtig aus
            quad(polar(centre, 0.1 * size, a + Math.PI / 2), polar(centre, 0.1 * size, a - Math.PI / 2), tip, tip, i % 2 == 0 ? first : second, 0.26f * breathe, 0);
        }
        // Lichtfleck oben auf dem Block unter dem Kristall
        double r = 1.3 * size, y = base.y + 0.02; // Kristall steht auf der Blockoberseite
        textured(new Vec3d(base.x - r, y, base.z - r), new Vec3d(base.x + r, y, base.z - r), new Vec3d(base.x + r, y, base.z + r), new Vec3d(base.x - r, y, base.z + r),
            first, 0.45f * breathe, 0f, 0f, 0.5f, 1f);
    }

    /**
     * Langer Kristall-Splitter: sechseckige Doppelpyramide, Flächen je nach Lage heller oder dunkler, helle Kanten,
     * innen ein Kern; dreht sich um die eigene Achse (turn)
     */
    private void shard(Vec3d centre, Vec3d axis, double turn, double size, int color, boolean glow) {
        neon = false; // feine Kanten statt Röhren, die Milch kommt aus den runden Lichtern
        if (glow) {
            for (int i = -1; i <= 3; i++) orb(centre.add(axis.multiply(size * i * 0.42)), size * (0.75 - 0.09 * Math.abs(i - 0.5)), Ui.mix(color, 0xFFFFFF, 0.4f), bloomByShader ? 0.08f : 0.2f);
            color = Ui.mix(color, 0xFFFFFF, 0.3f);
        }
        Vec3d side = axis.crossProduct(new Vec3d(0, 0, 1));
        if (side.lengthSquared() < 1e-6) side = new Vec3d(1, 0, 0);
        side = side.normalize();
        Vec3d other = axis.crossProduct(side).normalize();
        Vec3d tip = centre.add(axis.multiply(size * 1.6)), tail = centre.subtract(axis.multiply(size * 0.9));
        Vec3d[] ring = new Vec3d[6];
        for (int k = 0; k < 6; k++) {
            double a = turn + Math.PI * k / 3, r = size * (k % 2 == 0 ? 0.36 : 0.3);
            ring[k] = centre.add(side.multiply(Math.cos(a) * r)).add(other.multiply(Math.sin(a) * r));
        }
        Vec3d light = up.add(right).normalize();
        for (int k = 0; k < 6; k++) {
            Vec3d a = ring[k], b = ring[(k + 1) % 6];
            Vec3d facing = a.add(b).multiply(0.5).subtract(centre).normalize();
            float shade = 0.35f + 0.45f * (float) Math.max(0, facing.dotProduct(light)); // Licht von oben rechts
            quad(tip, tip, a, b, Ui.mix(color, 0xFFFFFF, shade * 0.4f), 0.55f + shade * 0.3f, 0.3f);
            quad(tail, tail, b, a, color, 0.45f, 0.25f);
            line(a, tip, size * 0.035, Ui.mix(color, 0xFFFFFF, 0.7f), 0.85f);
            line(a, b, size * 0.025, Ui.mix(color, 0xFFFFFF, 0.5f), 0.6f);
        }
        orb(centre.add(axis.multiply(size * 0.3)), size * 0.35, 0xFFFFFF, 0.45f); // heller Kern
        if (glow) orb(centre.add(axis.multiply(size * 0.3)), size * 2.4, color, 0.2f);
        neon = glow;
    }

    /**
     * Nova: Schwarm flacher Kristall-Rauten auf einer Kugel um das Ziel (zeigen nach außen, drehen langsam mit),
     * in der Mitte ein drehender Wirbel, dazu Lava-Flimmern rund um das Ziel (Bildschirm-Shader in Visuals).
     */
    private void nova(double wide, Vec3d base, Vec3d chest, double height, double radius, double time, double size, int color, int second, long now) {
        int count = Math.round(settings.number("targetfx.crystals"));
        String style = settings.get("targetfx.crystalstyle");
        boolean glow = settings.on("targetfx.glow");
        double burst = 1 + 0.35 * fxHeat; // beim Treffer springen die Kristalle kurz nach außen
        double spin = settings.number("targetfx.spin") / 100.0;
        Vec3d toEye = eye.subtract(chest).normalize();
        for (int i = 0; i < count; i++) {
            // gleichmäßig auf der Kugel (Fibonacci), dann langsam um die Hochachse gedreht
            double y = 1 - 2 * (i + 0.5) / count, ring = Math.sqrt(1 - y * y), a = i * 2.39996 + time * 0.6 * spin, grow = 1;
            if (style.equals("prismhelix")) {
                y = 2 * ((i / (double) count + time * 0.16 * spin) % 1) - 1;
                ring = 1;
                grow = smooth(Math.min(1, (1 - Math.abs(y)) * 4)); // wächst unten heraus und schrumpft oben weg
                a = y * 4.7 + (i % 2) * Math.PI + time * spin;
            } else if (style.equals("corona")) {
                a = i * Math.PI * 2 / count + time * spin;
                y = Math.sin(a * 3 + time) * 0.23;
                ring = 1;
            }
            double far = radius * 1.45 * burst * (1 + 0.06 * Math.sin(time * 2 + i));
            Vec3d out = new Vec3d(Math.cos(a) * ring, y * Math.max(0.9, height * 0.55 / Math.max(0.3, radius)), Math.sin(a) * ring).normalize();
            Vec3d centre = chest.add(out.x * far, out.y * height * 0.6 * burst, out.z * far);
            double length = (0.16 + 0.07 * ((i * 0.618) % 1)) * size * grow;
            int tone = Ui.mix(color, second, (float) ((i * 0.37) % 1) * 0.6f);
            if (style.equals("shards") || style.equals("prismhelix") || style.equals("corona")) {
                crystal(centre, out, length * 1.3, tone);
                if (glow) orb(centre, length * 2.4, tone, 0.16f);
                continue;
            }
            Vec3d side = out.crossProduct(toEye);
            if (side.lengthSquared() < 1e-6) side = right;
            side = side.normalize().multiply(length * 0.42);
            Vec3d tip = centre.add(out.multiply(length)), tail = centre.subtract(out.multiply(length * 0.75));
            switch (style) {
                case "glass" -> {
                    quad(tip, centre.add(side), tail, centre.subtract(side), tone, 0.32f, 0.2f);
                    line(tip, centre.add(side), 0.012 * size, Ui.mix(tone, 0xFFFFFF, 0.6f), 0.9f);
                    line(centre.add(side), tail, 0.012 * size, Ui.mix(tone, 0xFFFFFF, 0.6f), 0.9f);
                    line(tail, centre.subtract(side), 0.012 * size, Ui.mix(tone, 0xFFFFFF, 0.6f), 0.9f);
                    line(centre.subtract(side), tip, 0.012 * size, Ui.mix(tone, 0xFFFFFF, 0.6f), 0.9f);
                }
                case "solid" -> quad(tip, centre.add(side), tail, centre.subtract(side), tone, 0.95f, 0.85f);
                default -> { // Neon: farbiger Schein, darin ein fast weißer Kern
                    orb(centre, length * 1.25, Ui.mix(tone, 0xFFFFFF, 0.3f), 0.5f);
                    quad(tip, centre.add(side), tail, centre.subtract(side), Ui.mix(tone, 0xFFFFFF, 0.75f), 1f, 0.9f);
                }
            }
            if (glow) orb(centre, length * 2.2, tone, style.equals("solid") ? 0.08f : 0.18f);
        }
        String whirlMode = settings.get("targetfx.whirl");
        if (!whirlMode.equals("off")) {
            float show = 1;
            if (whirlMode.equals("onhit")) { // nur nach einem Schlag, dann weich aus
                float k = (now - Stats.lastHitTime()) / Math.max(1f, settings.number("targetfx.whirlduration"));
                show = k >= 1 ? 0 : (1 - k * k) * Math.min(1, (now - Stats.lastHitTime()) / 120f);
            }
            if (show > 0.01f) whirl(chest.add(toEye.multiply(Math.max(0.3, wide * 0.6))), toEye, radius * settings.number("targetfx.whirlsize") / 100.0 * (0.6 + 0.4 * show),
                time * settings.number("targetfx.whirlspeed") / 100.0, size, settings.color("targetfx.whirlcolor"), color, Math.round(settings.number("targetfx.whirlarms")), show);
        }
        if (settings.on("targetfx.heat")) Visuals.heatAt(chest, radius * 2.4 * size, settings.number("targetfx.heatstrength") / 100f);
    }

    /** Wirbel zur Kamera hin: gebogene Arme drehen um einen hellen Kern, außen weich auslaufend */
    private void whirl(Vec3d centre, Vec3d normal, double radius, double time, double size, int color, int second, int arms, float alpha) {
        Vec3d u = normal.crossProduct(new Vec3d(0, 1, 0));
        if (u.lengthSquared() < 1e-6) u = right;
        u = u.normalize();
        Vec3d v = u.crossProduct(normal).normalize();
        double reach = radius * 0.85 * size;
        int steps = 12;
        for (int arm = 0; arm < arms; arm++) {
            Vec3d previous = centre;
            for (int s = 1; s <= steps; s++) {
                double k = s / (double) steps, angle = -time * 3.2 + arm * Math.PI * 2 / arms + k * 1.9; // Krümmung nach außen
                Vec3d p = centre.add(u.multiply(Math.cos(angle) * reach * k)).add(v.multiply(Math.sin(angle) * reach * k));
                float fade = (float) (1 - k);
                line(previous, p, (0.05 * fade + 0.01) * size, Ui.mix(color, second, (float) k), (0.25f + 0.7f * fade) * alpha);
                previous = p;
            }
        }
        orb(centre, 0.22 * size, Ui.mix(color, 0xFFFFFF, 0.6f), 0.8f * alpha);
        orb(centre, 0.55 * size, second, 0.25f * alpha);
    }

    private void crystal(Vec3d centre, Vec3d axis, double size, int color) {
        Vec3d side = axis.crossProduct(new Vec3d(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vec3d(1, 0, 0);
        side = side.normalize().multiply(size * 0.34);
        Vec3d other = axis.crossProduct(side).normalize().multiply(size * 0.34);
        Vec3d tip = centre.add(axis.multiply(size)), tail = centre.subtract(axis.multiply(size * 0.7));
        Vec3d[] ring = {centre.add(side), centre.add(other), centre.subtract(side), centre.subtract(other)};
        if (neon) { // milchiges Glas: heller Körper, weicher Kern
            orb(centre, size * 0.95, Ui.mix(color, 0xFFFFFF, 0.55f), bloomByShader ? 0.15f : 0.4f);
            color = Ui.mix(color, 0xFFFFFF, 0.32f);
        }
        for (int i = 0; i < 4; i++) {
            Vec3d a = ring[i], b = ring[(i + 1) % 4];
            float shade = 0.5f + 0.12f * i;
            quad(tip, tip, a, b, color, shade, shade * 0.75f);
            quad(tail, tail, b, a, color, shade * 0.7f, shade * 0.6f);
        }
        if (neon) orb(centre, size * 1.7, color, bloomByShader ? 0.12f : 0.3f);
    }

    private void jumpRings(long now) {
        int color = settings.color("jump.color"), color2 = settings.color("jump.color2");
        double max = settings.number("jump.radius") / 10.0;
        String style = settings.get("jump.style"), easing = settings.get("jump.animation"), colors = settings.get("jump.colormode");
        long duration = jumpLife();
        Visuals.jumpWaves.clear();
        rings.removeIf(ring -> now - ring.born > duration);
        for (Ring ring : rings) {
            double phase = (now - ring.born) / (double) duration;
            double grow = switch (easing) { // Wachsen: weich, federnd oder mit Überschwingen
                case "elastic" -> phase >= 1 ? 1 : 1 - Math.pow(2, -10 * phase) * Math.cos(phase * 10 * Math.PI / 1.5) ;
                case "back" -> 1 + 2.70158 * Math.pow(phase - 1, 3) + 1.70158 * Math.pow(phase - 1, 2);
                default -> 1 - Math.pow(1 - phase, 3);
            };
            double radius = max * grow;
            float alpha = (float) (1 - phase);
            Vec3d c = ring.centre.add(0, 0.03, 0);
            int tone = switch (colors) {
                case "single" -> color;
                case "rainbow" -> java.awt.Color.HSBtoRGB((float) ((now / 2000.0 + phase * 0.6) % 1), 0.6f, 1f) & 0xFFFFFF;
                default -> Ui.mix(color, color2, (float) phase);
            };
            if (settings.on("jump.glow")) orb(c.add(0, 0.05, 0), radius * 1.1, tone, 0.18f * alpha);
            double thick = settings.number("jump.thickness") / 100.0, turbulence = settings.number("jump.turbulence") / 100.0;
            switch (style) {
                case "neonring" -> neonRing(c, radius, thick, tone, alpha);
                case "starburst" -> starburst(ring, c, phase, max, thick, tone);
                case "ringburst" -> {
                    neonRing(c, radius, thick, tone, alpha);
                    starburst(ring, c, phase, max, thick, tone);
                }
                case "blockwave" -> blockWave(c, phase, max, thick, tone);
                case "shaderwave" -> Visuals.jumpWaves.add(new Visuals.JumpWave(c, (float) phase, (float) (max * 6), tone));
                case "hoarfrost", "lotus" -> { // Schein und Funken; das Bild selbst folgt unten in einem Zug
                    float hold = (float) Math.min(1, (1 - phase) / 0.35);
                    boolean lotus = style.equals("lotus");
                    double r = radius * 1.5;
                    textured(c.add(-r, -0.01, -r), c.add(r, -0.01, -r), c.add(r, -0.01, r), c.add(-r, -0.01, r), tone, (lotus ? 0.35f : 0.55f) * hold, 0f, 0f, 0.5f, 1f);
                    if (lotus) for (int k = 0; k < 2; k++) circle(c, radius * (1.05 + 0.16 * k), 0.018 * thick, Ui.mix(tone, 0xFFFFFF, 0.5f), 0.5f * hold);
                    Random seed = new Random(ring.born);
                    for (int i = 0; i < 26; i++) {
                        double a = seed.nextDouble() * Math.PI * 2, far = radius * (0.25 + 0.95 * seed.nextDouble()), climb = (0.15 + 0.75 * seed.nextDouble()) * phase * (lotus ? 1.5 : 0.8);
                        float blink = (float) (0.55 + 0.45 * Math.sin(phase * 22 + i * 1.7));
                        orb(c.add(Math.cos(a) * far, climb, Math.sin(a) * far), 0.035 + 0.03 * seed.nextDouble(), Ui.mix(tone, 0xFFFFFF, 0.6f), blink * hold);
                    }
                }
                case "circle2" -> { // Doppelring: innerer und äußerer Ring laufen gegeneinander
                    double inner = radius * settings.number("jump.radius2") / 100.0;
                    for (int ringNo = 0; ringNo < 2; ringNo++) {
                        double rr = ringNo == 0 ? radius : inner, spin = (ringNo == 0 ? 1 : -1) * phase * 2;
                        Vec3d previous = null;
                        for (int i = 0; i <= 64; i++) {
                            double a = Math.PI * 2 * i / 64 + spin;
                            Vec3d point = c.add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                            if (previous != null) line(previous, point, 0.05 * thick, ringNo == 0 ? tone : Ui.mix(tone, 0xFFFFFF, 0.4f), alpha * (i % 8 < 6 ? 1 : 0.3f));
                            previous = point;
                        }
                    }
                }
                case "flexible" -> { // flexibler Ring: wabert wie eine weiche Blase
                    Vec3d previous = null;
                    for (int i = 0; i <= 72; i++) {
                        double a = Math.PI * 2 * i / 72;
                        double wobble = 1 + 0.12 * (1 + turbulence) * Math.sin(a * 5 + phase * 9) * (1 - phase) + 0.06 * turbulence * Math.sin(a * 11 - phase * 13);
                        Vec3d point = c.add(Math.cos(a) * radius * wobble, 0, Math.sin(a) * radius * wobble);
                        if (previous != null) {
                            line(previous, point, 0.14 * thick, tone, 0.25f * alpha);
                            line(previous, point, 0.045 * thick, Ui.mix(tone, 0xFFFFFF, 0.5f), alpha);
                        }
                        previous = point;
                    }
                }
                case "leeches" -> { // Egel: kleine Würmchen kriechen im Kreis nach außen
                    double speed = settings.number("jump.filings") / 100.0;
                    for (int n = 0; n < 14; n++) {
                        double base = Math.PI * 2 * n / 14 + phase * 2 * speed, rr = radius * (0.5 + 0.5 * hash(n, (int) (ring.born % 997)));
                        Vec3d previous = null;
                        for (int seg = 0; seg <= 6; seg++) {
                            double a = base - seg * 0.06, wig = Math.sin(phase * 30 * speed + seg + n) * 0.04 * (1 + turbulence);
                            Vec3d point = c.add(Math.cos(a) * (rr + wig), 0.01, Math.sin(a) * (rr + wig));
                            if (previous != null) line(previous, point, 0.05 * thick * (1 - seg / 7.0), Ui.mix(tone, 0xFFFFFF, 0.3f), alpha);
                            previous = point;
                        }
                    }
                }
                case "wave" -> { // Lichtwelle: Ring mit aufsteigendem Schein (Höhe und Deckkraft einstellbar)
                    double height = settings.number("jump.glowheight") / 100.0 * 0.8;
                    float glowAlpha = settings.number("jump.glowopacity") / 100f;
                    int wave = settings.get("jump.wavecolor").equals("second") ? color2 : tone;
                    for (int i = 0; i < 48; i++) {
                        double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
                        double ta = 1 + 0.05 * turbulence * Math.sin(a * 7 + phase * 20), tb = 1 + 0.05 * turbulence * Math.sin(b * 7 + phase * 20);
                        Vec3d p = c.add(Math.cos(a) * radius * ta, 0, Math.sin(a) * radius * ta), q = c.add(Math.cos(b) * radius * tb, 0, Math.sin(b) * radius * tb);
                        quad(p, q, q.add(0, height, 0), p.add(0, height, 0), wave, 0.4f * alpha * glowAlpha, 0);
                        line(p, q, 0.05 * thick, Ui.mix(wave, 0xFFFFFF, 0.5f), alpha);
                    }
                }
                case "diamond" -> { // Raute flach am Boden mit innerer Raute
                    for (int k = 0; k < 2; k++) {
                        double r = radius * (k == 0 ? 1 : 0.55);
                        Vec3d[] d = {c.add(r, 0, 0), c.add(0, 0, r), c.add(-r, 0, 0), c.add(0, 0, -r)};
                        for (int i = 0; i < 4; i++) {
                            if (k == 0) quad(c, c, d[(i + 1) % 4], d[i], tone, 0.25f * alpha, 0.06f * alpha);
                            line(d[i], d[(i + 1) % 4], k == 0 ? 0.05 : 0.03, Ui.mix(tone, 0xFFFFFF, 0.4f), alpha);
                        }
                    }
                }
                case "lightning" -> { // gezackte Blitze laufen vom Sprungpunkt nach außen
                    Random seed = new Random(ring.born);
                    for (int b = 0; b < 7; b++) {
                        double a = b * Math.PI * 2 / 7 + seed.nextDouble() * 0.4;
                        Vec3d previous = c;
                        for (int s2 = 1; s2 <= 5; s2++) {
                            double r = radius * s2 / 5, jag = (seed.nextDouble() - 0.5) * 0.6;
                            Vec3d point = c.add(Math.cos(a + jag) * r, 0, Math.sin(a + jag) * r);
                            line(previous, point, 0.09, tone, 0.25f * alpha);
                            line(previous, point, 0.025, Ui.mix(tone, 0xFFFFFF, 0.6f), alpha);
                            previous = point;
                        }
                    }
                }
                case "star" -> { // fünfzackiger Stern am Boden, dreht sich beim Wachsen
                    double turn = phase * 1.6;
                    Vec3d[] points = new Vec3d[11];
                    for (int i = 0; i <= 10; i++) {
                        double a = turn + Math.PI * i / 5 - Math.PI / 2, r = (i % 2 == 0 ? 1 : 0.42) * radius;
                        points[i] = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    }
                    for (int i = 0; i < 10; i++) {
                        quad(c, c, points[i + 1], points[i], tone, 0.35f * alpha, 0.12f * alpha);
                        line(points[i], points[i + 1], 0.05, Ui.mix(tone, 0xFFFFFF, 0.4f), alpha);
                    }
                }
                case "cube" -> { // Glaswürfel springt aus dem Boden und kippt; darunter ein Quadrat
                    double half = radius * 0.32, lift = Math.sin(phase * Math.PI) * 0.5;
                    glassCube(c.add(0, half + lift, 0), half, phase * 2.4, phase * 1.2, tone, alpha);
                    Vec3d[] sq = new Vec3d[5];
                    for (int i = 0; i <= 4; i++) {
                        double a = phase * 1.5 + Math.PI / 2 * i + Math.PI / 4;
                        sq[i] = c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                    }
                    for (int i = 0; i < 4; i++) line(sq[i], sq[i + 1], 0.05, tone, alpha);
                }
                case "hexagon" -> { // zwei Sechsecke, gegeneinander gedreht
                    for (int k = 0; k < 2; k++) {
                        double r = radius * (k == 0 ? 1 : 0.7), turn = (k == 0 ? 1 : -1) * phase * 1.2;
                        for (int i = 0; i < 6; i++) {
                            double a = turn + Math.PI / 3 * i, b = turn + Math.PI / 3 * (i + 1);
                            Vec3d p = c.add(Math.cos(a) * r, 0, Math.sin(a) * r), q = c.add(Math.cos(b) * r, 0, Math.sin(b) * r);
                            if (k == 0) quad(c, c, q, p, tone, 0.2f * alpha, 0.05f * alpha);
                            line(p, q, 0.05, k == 0 ? tone : color2, alpha);
                        }
                    }
                }
                case "ripples" -> { // drei Wellen nacheinander, wie ein Tropfen im Wasser
                    for (int k = 0; k < 3; k++) {
                        double p = Math.max(0, phase * 1.4 - k * 0.2);
                        if (p <= 0 || p >= 1) continue;
                        double r = max * (1 - Math.pow(1 - p, 2));
                        for (int i = 0; i < 48; i++) {
                            double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
                            line(c.add(Math.cos(a) * r, 0, Math.sin(a) * r), c.add(Math.cos(b) * r, 0, Math.sin(b) * r), 0.04, Ui.mix(color, color2, k / 2f), (float) (1 - p));
                        }
                    }
                }
                case "wavy" -> { // Ring mit welligem Rand, der sich beim Wachsen dreht
                    Vec3d previous = null;
                    for (int i = 0; i <= 72; i++) {
                        double t = Math.PI * 2 * i / 72, r = radius * (1 + 0.08 * Math.sin(t * 8 + phase * 12));
                        Vec3d point = c.add(Math.cos(t) * r, 0, Math.sin(t) * r);
                        if (previous != null) line(previous, point, 0.05, Ui.mix(color, color2, (float) (0.5 + 0.5 * Math.sin(t * 2))), alpha);
                        previous = point;
                    }
                }
                case "fountain" -> { // Funken springen im Bogen nach außen und fallen zurück
                    for (int i = 0; i < 16; i++) {
                        double t = Math.PI * 2 * i / 16 + 0.3, d = radius * phase, h = Math.sin(Math.PI * phase) * 0.8 * (0.6 + (i % 3) * 0.2);
                        Vec3d point = c.add(Math.cos(t) * d, h, Math.sin(t) * d);
                        line(point, point.add(Math.cos(t) * 0.12, -0.08, Math.sin(t) * 0.12), 0.035, i % 2 == 0 ? color : color2, alpha);
                        orb(point, 0.07, 0xFFFFFF, alpha);
                    }
                    orb(c, radius * 0.4, tone, 0.25f * alpha);
                }
                case "flower" -> { // acht Blütenblätter öffnen sich und drehen sich
                    for (int k = 0; k < 8; k++) {
                        double t = Math.PI * 2 * k / 8 + phase * 1.2;
                        Vec3d tip = c.add(Math.cos(t) * radius, 0, Math.sin(t) * radius);
                        Vec3d side = new Vec3d(-Math.sin(t), 0, Math.cos(t)).multiply(radius * 0.22);
                        Vec3d mid = c.add(Math.cos(t) * radius * 0.5, 0, Math.sin(t) * radius * 0.5);
                        quad(c, mid.add(side), tip, mid.subtract(side), k % 2 == 0 ? color : color2, 0.3f * alpha, 0.3f * alpha);
                        line(mid.add(side), tip, 0.03, Ui.mix(tone, 0xFFFFFF, 0.4f), alpha);
                        line(mid.subtract(side), tip, 0.03, Ui.mix(tone, 0xFFFFFF, 0.4f), alpha);
                    }
                }
                case "grid" -> { // quadratisches Raster, das vom Fuß aus aufleuchtet und verblasst
                    int n = 4;
                    double cell = radius * 2 / n;
                    for (int k = 0; k <= n; k++) {
                        double o = -radius + k * cell;
                        float edge = alpha * (float) (1 - Math.abs(o) / (radius * 1.2));
                        line(c.add(o, 0, -radius), c.add(o, 0, radius), 0.035, tone, edge);
                        line(c.add(-radius, 0, o), c.add(radius, 0, o), 0.035, tone, edge);
                    }
                    orb(c, radius * 0.5, color, 0.2f * alpha);
                }
                case "burst" -> { // Lichtstrahlen fliegen am Boden nach außen, mit Funken
                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * 2 * i / 12 + 0.2;
                        Vec3d dir = new Vec3d(Math.cos(a), 0, Math.sin(a));
                        Vec3d from = c.add(dir.multiply(radius * 0.45)), to = c.add(dir.multiply(radius));
                        line(from, to, 0.05, i % 2 == 0 ? color : color2, alpha);
                        orb(to, 0.09, 0xFFFFFF, alpha);
                    }
                    orb(c, radius * 0.35, tone, 0.3f * alpha);
                }
                default -> { // Ring
                    for (int i = 0; i < 56; i++) {
                        double a = Math.PI * 2 * i / 56, b = Math.PI * 2 * (i + 1) / 56;
                        Vec3d p = c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), q = c.add(Math.cos(b) * radius, 0, Math.sin(b) * radius);
                        Vec3d pi = c.add(Math.cos(a) * radius * 0.68, 0, Math.sin(a) * radius * 0.68), qi = c.add(Math.cos(b) * radius * 0.68, 0, Math.sin(b) * radius * 0.68);
                        quad(p, q, qi, pi, tone, alpha * 0.85f, 0);
                    }
                }
            }
        }
        if (rings.isEmpty() || !style.equals("hoarfrost") && !style.equals("lotus")) return;
        // wie die Karten: erst fest, dann leuchtend darüber, sonst verschwimmen die Blätter zu Licht
        for (boolean solid : new boolean[] {true, false}) for (Ring ring : rings) {
            boolean lotus = style.equals("lotus");
            if (solid && !lotus) continue; // der weiche Schein des Raureifs bekäme in der festen Ebene harte Ränder
            buffer = consumers.getBuffer(solid ? RenderLayers.entityTranslucent(JUMP) : RenderLayers.eyes(JUMP));
            double phase = (now - ring.born) / (double) duration;
            int tone = colors.equals("single") ? color : colors.equals("rainbow") ? java.awt.Color.HSBtoRGB((float) ((now / 2000.0 + phase * 0.6) % 1), 0.6f, 1f) & 0xFFFFFF : Ui.mix(color, color2, (float) phase);
            jumpPicture(ring, lotus, phase, max, tone, solid || !lotus ? 1 : 0.5f);
        }
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
    }

    private static final net.minecraft.util.Identifier JUMP = net.minecraft.util.Identifier.of("whitevisuals", "textures/effect/jump.png");

    /** Raureif, Lotus und Shader-Welle laufen doppelt so lang wie ein Ring, sonst sieht man sie kaum */
    private long jumpLife() {
        String style = settings.get("jump.style");
        return Math.round(settings.number("jump.duration") * (style.equals("hoarfrost") || style.equals("lotus") || style.equals("shaderwave") ? 2 : 1));
    }

    /** Neonring: weißer Kern, farbiges Band, weicher Schein nach außen und innen */
    private void neonRing(Vec3d c, double r, double thick, int tone, float alpha) {
        double[] at = {-0.42, -0.12, 0, 0.16, 0.55};
        float[] light = {0, 0.2f, 0.6f, 0.26f, 0};
        Vec3d[] before = null;
        for (int i = 0; i <= 72; i++) {
            double a = Math.PI * 2 * i / 72;
            Vec3d[] now = new Vec3d[5];
            for (int k = 0; k < 5; k++) {
                double far = Math.max(0, r + at[k] * thick * Math.min(1, r));
                now[k] = c.add(Math.cos(a) * far, 0, Math.sin(a) * far);
            }
            if (before != null) {
                for (int k = 0; k < 4; k++) quad(before[k], now[k], now[k + 1], before[k + 1], tone, light[k] * alpha, light[k + 1] * alpha);
                line(before[2], now[2], 0.1 * thick, tone, 0.75f * alpha);
                line(before[2], now[2], 0.04 * thick, Ui.mix(tone, 0xFFFFFF, 0.8f), alpha);
            }
            before = now;
        }
    }

    /** Vierzackige Funkelsterne platzen aus dem Sprungpunkt, bremsen ab und sinken blinkend */
    private void starburst(Ring ring, Vec3d c, double phase, double max, double thick, int tone) {
        Random seed = new Random(ring.born);
        float flash = (float) Math.max(0, 1 - phase * 5);
        orb(c.add(0, 0.1, 0), 0.5 + max * 0.4 * phase, Ui.mix(tone, 0xFFFFFF, 0.7f), flash);
        double out = 1 - Math.pow(1 - phase, 3);
        for (int i = 0; i < 46; i++) {
            double a = seed.nextDouble() * Math.PI * 2, far = max * (0.35 + 1.15 * seed.nextDouble()) * out, rise = max * 0.85 * seed.nextDouble() * out - 0.7 * phase * phase;
            double size = (0.07 + 0.1 * seed.nextDouble()) * thick * (1 - 0.6 * phase);
            float blink = (float) ((0.65 + 0.35 * Math.sin(phase * 26 + i * 2.1)) * Math.min(1, (1 - phase) * 2.2));
            Vec3d p = c.add(Math.cos(a) * far, Math.max(0.03, rise), Math.sin(a) * far);
            orb(p, size * 1.7, tone, 0.5f * blink);
            star(p, size * 1.5, 0, Ui.mix(tone, 0xFFFFFF, 0.8f), blink);
        }
    }

    /** Blöcke heben sich als Milchglas-Kacheln, wenn die Welle unter ihnen durchläuft; folgt dem Gelände */
    private void blockWave(Vec3d c, double phase, double max, double thick, int tone) {
        var world = MinecraftClient.getInstance().world;
        double reach = max * 3.4, band = 1.7, front = phase * (reach + band);
        int feet = (int) Math.floor(c.y + 0.01), span = (int) Math.ceil(front) + 1, x0 = (int) Math.floor(c.x), z0 = (int) Math.floor(c.z);
        for (int x = x0 - span; x <= x0 + span; x++) {
            for (int z = z0 - span; z <= z0 + span; z++) {
                double far = Math.hypot(x + 0.5 - c.x, z + 0.5 - c.z), k = (front - far) / band;
                if (k <= 0 || k >= 1 || far > reach) continue;
                int top = standHeight(world, x, feet, z);
                if (top == Integer.MIN_VALUE) continue;
                double wave = Math.sin(Math.PI * k), y = top + 0.012 + 0.22 * wave;
                float show = (float) (wave * (1 - 0.65 * far / reach));
                Vec3d[] tile = {new Vec3d(x + 0.02, y, z + 0.02), new Vec3d(x + 0.98, y, z + 0.02), new Vec3d(x + 0.98, y, z + 0.98), new Vec3d(x + 0.02, y, z + 0.98)};
                quad(tile[0], tile[1], tile[2], tile[3], Ui.mix(tone, 0xFFFFFF, 0.35f), 0.34f * show, 0.34f * show);
                for (int i = 0; i < 4; i++) {
                    Vec3d p = tile[i], q = tile[(i + 1) % 4], drop = new Vec3d(0, top + 0.01 - y, 0);
                    quad(p, q, q.add(drop), p.add(drop), tone, 0.4f * show, 0.05f * show);
                    line(p, q, 0.09 * thick, tone, 0.3f * show);
                    line(p, q, 0.028 * thick, Ui.mix(tone, 0xFFFFFF, 0.7f), show);
                }
            }
        }
    }

    /** Raureif-Kristall flach am Boden oder aufgehender Lotus; eigene Textur (links Kristall, rechts Blütenblatt) */
    private void jumpPicture(Ring ring, boolean lotus, double phase, double max, int tone, float strength) {
        depthOk = false; // eigene Textur: nicht in den Tiefendurchgang von solid()
        double turn = (ring.born % 628) / 100.0;
        float fade = (float) Math.min(1, (1 - phase) / 0.3), hold = fade * strength;
        Vec3d c = ring.centre.add(0, 0.04, 0);
        if (!lotus) {
            double r = max * 1.15 * (1 - Math.pow(1 - Math.min(1, phase * 2.2), 3)), a = turn + phase * 0.35;
            Vec3d u = new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r), v = new Vec3d(-Math.sin(a) * r, 0, Math.cos(a) * r);
            textured(c.subtract(u).subtract(v), c.add(u).subtract(v), c.add(u).add(v), c.subtract(u).add(v), Ui.mix(tone, 0xFFFFFF, 0.72f), hold, 0f, 0f, 0.5f, 1f);
            return;
        }
        double open = 1 - Math.pow(1 - Math.min(1, phase * 2.4), 3), size = max * (0.35 + 0.65 * open) * (0.55 + 0.45 * fade);
        int[] count = {8, 8, 7, 5};
        double[] length = {1.05, 0.86, 0.62, 0.38}, pitch = {0.12, 0.5, 0.88, 1.2};
        int steps = 6;
        for (int layer = 0; layer < 4; layer++) { // außen flach, innen steil
            int color = Ui.mix(tone, 0xFFFFFF, 0.25f + 0.16f * layer);
            for (int i = 0; i < count[layer]; i++) {
                double a = turn + phase * 0.5 + (i + layer * 0.5) * Math.PI * 2 / count[layer];
                Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a)), side = new Vec3d(-out.z, 0, out.x).multiply(size * length[layer] * 0.22);
                Vec3d spine = c.add(out.multiply(size * 0.03));
                double step = size * length[layer] / steps;
                for (int s = 0; s < steps; s++) {
                    double lean = 1.5 + (pitch[layer] - 1.5) * open + 0.09 * (s - 1); // geschlossen steil, Spitze leicht hochgebogen
                    Vec3d next = spine.add(out.multiply(Math.cos(lean) * step)).add(0, Math.sin(lean) * step, 0);
                    // Blatt als Rinne: Ränder etwas höher als die Mitte
                    Vec3d cup0 = new Vec3d(0, size * 0.07 * Math.sin(Math.PI * s / steps), 0), cup1 = new Vec3d(0, size * 0.07 * Math.sin(Math.PI * (s + 1) / steps), 0);
                    float v1 = 1 - s / (float) steps, v0 = 1 - (s + 1) / (float) steps;
                    textured(spine.subtract(side).add(cup0), spine, next, next.subtract(side).add(cup1), color, hold, 0.5f, v0, 0.75f, v1);
                    textured(spine, spine.add(side).add(cup0), next.add(side).add(cup1), next, color, hold, 0.75f, v0, 1f, v1);
                    spine = next;
                }
            }
        }
    }

    /* ---------- Breadcrumbs und Hitboxen ---------- */

    /**
     * Dauerhafter Weg mit weicher Kurve (Catmull-Rom zwischen den gemerkten Punkten); ältere Teile werden blasser.
     * Stile: Linie, Band am Boden, Punkte, Pfeile, Striche, Fußspuren, Welle, Funkeln.
     */
    private void breadcrumbs() {
        int color = settings.color("breadcrumbs.color");
        String style = settings.get("breadcrumbs.style");
        long now = System.currentTimeMillis(), life = Math.max(1, Math.round(settings.number("breadcrumbs.lifetime") * 1000));
        double walked = 0, nextMark = 0;
        int step = 0;
        Vec3d flatUp = new Vec3d(0, 1, 0);
        for (int i = 1; i < crumbs.size(); i++) {
            Vec3d a = crumbs.get(i - 1), b = crumbs.get(i);
            if (a.squaredDistanceTo(b) > 16 || b.squaredDistanceTo(eye) > 96 * 96) { // Teleport oder weit weg
                walked += 4;
                continue;
            }
            // verblasst langsam mit dem Alter, im letzten Drittel bis ganz unsichtbar
            float age = Math.min(1, (now - crumbTimes.get(i)) / (float) life);
            float fade = (age < 0.66f ? 1 : (1 - age) / 0.34f) * (0.25f + 0.75f * (1 - age));
            Vec3d before = i >= 2 ? crumbs.get(i - 2) : a, after = i + 1 < crumbs.size() ? crumbs.get(i + 1) : b;
            int parts = b.squaredDistanceTo(eye) < 48 * 48 ? 4 : 1; // weich nur in der Nähe
            Vec3d from = a;
            for (int k = 1; k <= parts; k++) {
                Vec3d to = k == parts ? b : spline(before, a, b, after, k / (double) parts);
                Vec3d dir = to.subtract(from);
                double length = dir.length();
                if (length < 1e-4) continue;
                Vec3d along = dir.multiply(1 / length), side = along.crossProduct(flatUp);
                side = side.lengthSquared() < 1e-6 ? right : side.normalize();
                switch (style) {
                    case "ribbon" -> {
                        Vec3d w = side.multiply(0.11);
                        quad(from.subtract(w), from.add(w), to.add(w), to.subtract(w), color, 0.32f * fade, 0.32f * fade);
                        line(from.add(w), to.add(w), 0.012, color, 0.8f * fade);
                        line(from.subtract(w), to.subtract(w), 0.012, color, 0.8f * fade);
                    }
                    case "dashes" -> {
                        if ((int) (walked / 0.45) % 2 == 0) line(from, to, 0.05, color, 0.9f * fade);
                    }
                    case "wave" -> {
                        double t0 = walked * 2.2 - now / 260.0, t1 = (walked + length) * 2.2 - now / 260.0;
                        line(from.add(0, 0.12 + Math.sin(t0) * 0.1, 0), to.add(0, 0.12 + Math.sin(t1) * 0.1, 0), 0.035, color, 0.9f * fade);
                        line(from, to, 0.015, color, 0.3f * fade);
                    }
                    case "dots", "arrows", "footsteps", "sparkle" -> {
                        double gap = style.equals("dots") ? 0.6 : style.equals("arrows") ? 1.2 : style.equals("footsteps") ? 0.55 : 0.8;
                        while (nextMark <= walked + length) {
                            Vec3d at = from.add(along.multiply(Math.max(0, nextMark - walked)));
                            mark(style, at, along, side, step++, color, fade, now);
                            nextMark += gap;
                        }
                    }
                    default -> line(from, to, 0.05, color, 0.9f * fade);
                }
                walked += length;
                from = to;
            }
        }
    }

    /** Punkt zwischen b und c auf der Catmull-Rom-Kurve durch a, b, c, d */
    private static Vec3d spline(Vec3d a, Vec3d b, Vec3d c, Vec3d d, double t) {
        double t2 = t * t, t3 = t2 * t;
        return a.multiply(-0.5 * t3 + t2 - 0.5 * t).add(b.multiply(1.5 * t3 - 2.5 * t2 + 1)).add(c.multiply(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(d.multiply(0.5 * t3 - 0.5 * t2));
    }

    /** Einzelnes Zeichen auf dem Weg: Punkt, Pfeil am Boden, Fußabdruck (links/rechts im Wechsel), funkelnder Stern */
    private void mark(String style, Vec3d at, Vec3d along, Vec3d side, int index, int color, float fade, long now) {
        switch (style) {
            case "arrows" -> {
                Vec3d tip = at.add(along.multiply(0.18)), l = at.subtract(along.multiply(0.08)).add(side.multiply(0.16)), r = at.subtract(along.multiply(0.08)).subtract(side.multiply(0.16));
                line(l, tip, 0.04, color, 0.95f * fade);
                line(r, tip, 0.04, color, 0.95f * fade);
            }
            case "footsteps" -> {
                Vec3d foot = at.add(side.multiply(index % 2 == 0 ? 0.13 : -0.13)).add(0, -0.08, 0);
                Vec3d heel = foot.subtract(along.multiply(0.08)), toe = foot.add(along.multiply(0.09)), w = side.multiply(0.05);
                quad(heel.subtract(w), heel.add(w), toe.add(w.multiply(1.3)), toe.subtract(w.multiply(1.3)), color, 0.55f * fade, 0.55f * fade);
            }
            case "sparkle" -> {
                double size = 0.07 + 0.05 * Math.max(0, Math.sin(now / 180.0 + index * 1.7));
                Vec3d c = at.add(0, 0.15, 0);
                line(c.subtract(right.multiply(size)), c.add(right.multiply(size)), 0.015, Ui.mix(color, 0xFFFFFF, 0.5f), fade);
                line(c.subtract(up.multiply(size)), c.add(up.multiply(size)), 0.015, Ui.mix(color, 0xFFFFFF, 0.5f), fade);
                orb(c, size * 0.8, color, 0.35f * fade);
            }
            default -> orb(at.add(0, 0.05, 0), 0.07, color, 0.85f * fade);
        }
    }

    /**
     * Hitboxen im eigenen Stil: Rahmen (Stil, Stärke, Farbe), durchscheinende Füllung, Augenhöhe und Blick; das Ziel unter
     * dem Fadenkreuz in eigener Farbe. Wie die Hitboxen des Spiels mit Tiefentest, also nie durch Wände. Ohne F3 + B
     * bleiben unsichtbare Wesen unsichtbar.
     */
    private void hitboxes(MinecraftClient client, float tickDelta, long now) {
        boolean debug = now - Visuals.hitboxFrame < 250;
        String targets = settings.get("hitboxes.targets"), style = settings.get("hitboxes.style");
        Entity aimed = client.targetedEntity;
        double t = (now % 1_000_000L) / 1000.0, width = 0.005 * settings.number("hitboxes.thickness");
        int color = settings.color("hitboxes.color"), color2 = settings.color("hitboxes.color2"), targetColor = settings.color("hitboxes.targetcolor");
        int fill = settings.color("hitboxes.fillcolor");
        float fillAlpha = settings.on("hitboxes.fill") ? settings.number("hitboxes.fillopacity") / 100f : 0;
        for (Entity entity : near) {
            if (entity.isRemoved() || recording == null && entity == client.player && client.options.getPerspective().isFirstPerson() || entity.squaredDistanceTo(client.player) > 48 * 48) continue;
            if (!debug && entity.isInvisibleTo(client.player)) continue;
            boolean isTarget = entity == aimed;
            boolean wanted = staging || switch (targets) {
                case "players" -> entity instanceof net.minecraft.entity.player.PlayerEntity;
                case "mobs" -> entity instanceof LivingEntity && !(entity instanceof net.minecraft.entity.player.PlayerEntity);
                case "target" -> isTarget;
                default -> true;
            };
            if (!wanted) continue;
            Vec3d at = entity.getLerpedPos(tickDelta);
            Box box = entity.getBoundingBox().offset(at.subtract(entity.getEntityPos()));
            hitbox(box, style, t, entity.getId(), isTarget ? targetColor : color, isTarget ? Ui.mix(targetColor, 0xFFFFFF, 0.4f) : color2, width, isTarget ? targetColor : fill, fillAlpha);
            if (!settings.on("hitboxes.eyes") || !(entity instanceof LivingEntity)) continue;
            double eyeY = at.y + entity.getStandingEyeHeight();
            Vec3d[] e = {new Vec3d(box.minX, eyeY, box.minZ), new Vec3d(box.maxX, eyeY, box.minZ), new Vec3d(box.maxX, eyeY, box.maxZ), new Vec3d(box.minX, eyeY, box.maxZ)};
            for (int i = 0; i < 4; i++) line(e[i], e[(i + 1) % 4], width * 0.75, 0xFF4D5E, 0.9f);
            Vec3d look = entity.getRotationVec(tickDelta);
            Vec3d from = new Vec3d(at.x, eyeY, at.z);
            line(from, from.add(look.multiply(2)), width, 0x4FA3FF, 0.9f);
        }
    }

    /**
     * Reichweite als Ring am Boden: berührt die Hitbox des anderen den Ring, ist sie auf gleicher Höhe in Schlagweite.
     * Gegner sind sichtbare Spieler ohne Freunde und Gruppe, nie durch Wände.
     */
    private void hitRange(MinecraftClient client, float tickDelta) {
        if (settings.on("hitrange.hrown")) rangeRing(client.player, client.player.getLerpedPos(tickDelta), "hrown");
        if (!settings.on("hitrange.hrenemy")) return;
        boolean onlyTarget = settings.get("hitrange.targets").equals("target");
        for (Entity entity : near) {
            if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player) || player == client.player || player.isSpectator() || !player.isAlive()) continue;
            if (onlyTarget && player != Stats.target() || player.squaredDistanceTo(client.player) > 24 * 24) continue;
            if (player.isInvisibleTo(client.player) || Visuals.friend(player) || Visuals.grouped(player) || !Visuals.visible(client, player)) continue;
            rangeRing(player, player.getLerpedPos(tickDelta), "hrenemy");
        }
    }

    /** Wirkungsbereich der Falle oder des Spezialgegenstands in deiner Hand (Zones); Geworfenes zeigt ihn am Landepunkt der Flugbahn */
    private void itemZone(MinecraftClient client, float tickDelta) {
        String module = Zones.module();
        if (module == null || client.options.hudHidden) return;
        for (var hand : net.minecraft.util.Hand.values()) {
            var stack = client.player.getStackInHand(hand);
            double radius = stack.isOf(net.minecraft.item.Items.SNOWBALL) ? 0 : Zones.radius(module, stack);
            if (radius <= 0) continue;
            int color = settings.color(module + ".color");
            groundRing(client.player.getLerpedPos(tickDelta), radius, 0.16, color, 0.25f);
            groundRing(client.player.getLerpedPos(tickDelta), radius, 0.05, color, 0.95f);
            return;
        }
    }

    // shortcut: Waffen mit eigener Reichweite (Speer) zählen nicht mit, nachrüsten, wenn sie im PvP wichtig werden
    private void rangeRing(net.minecraft.entity.player.PlayerEntity player, Vec3d feet, String who) {
        groundRing(feet, player.getEntityInteractionRange(), 0.01 * settings.number("hitrange.thickness"), settings.color("hitrange." + who + "color"), settings.number("hitrange.opacity") / 100f);
    }

    /**
     * Chunk-Grenzen (F3 + G) im eigenen Stil: Pfosten an den Ecken des eigenen Chunks und der Nachbarn, dazu je nach Stil
     * ein Raster an den Wänden, durchscheinende Wände, nur Ecken oder leuchtende Linien. Nur um die Augenhöhe, blendet
     * nach oben und unten aus.
     */
    private void chunkBorders(MinecraftClient client, long now) {
        String style = settings.get("chunkborders.style");
        int color = settings.color("chunkborders.color"), post = settings.color("chunkborders.color2");
        float alpha = settings.number("chunkborders.opacity") / 100f;
        double x0 = (client.player.getBlockX() >> 4) * 16, z0 = (client.player.getBlockZ() >> 4) * 16;
        double low = Math.floor(eye.y) - 24, high = Math.floor(eye.y) + 24;
        // Ecken der Nachbar-Chunks: schmale Pfosten, die eigenen kräftiger
        for (int i = -1; i <= 2; i++) for (int k = -1; k <= 2; k++) {
            boolean own = (i == 0 || i == 1) && (k == 0 || k == 1);
            if (!own && style.equals("walls")) continue;
            Vec3d a = new Vec3d(x0 + i * 16, low, z0 + k * 16), b = new Vec3d(x0 + i * 16, high, z0 + k * 16);
            if (style.equals("glow") && own) line(a, b, 0.09, post, 0.25f * alpha);
            line(a, b, own ? 0.03 : 0.022, post, (own ? 0.85f : 0.5f) * alpha);
        }
        double t = (now % 1_000_000L) / 1000.0;
        Vec3d[] corner = {new Vec3d(x0, 0, z0), new Vec3d(x0 + 16, 0, z0), new Vec3d(x0 + 16, 0, z0 + 16), new Vec3d(x0, 0, z0 + 16)};
        for (int w = 0; w < 4; w++) {
            Vec3d a = corner[w], b = corner[(w + 1) % 4], along = b.subtract(a).multiply(1 / 16.0);
            switch (style) {
                case "walls" -> { // Wand als weicher Vorhang: an der Augenhöhe am kräftigsten
                    double mid = eye.y;
                    quad(a.add(0, mid, 0), b.add(0, mid, 0), b.add(0, high, 0), a.add(0, high, 0), color, 0.22f * alpha, 0);
                    quad(a.add(0, mid, 0), b.add(0, mid, 0), b.add(0, low, 0), a.add(0, low, 0), color, 0.22f * alpha, 0);
                    line(a.add(0, Math.floor(eye.y), 0), b.add(0, Math.floor(eye.y), 0), 0.02, color, 0.8f * alpha);
                }
                case "corners" -> { } // nur die Pfosten
                default -> { // grid und glow: Raster alle zwei Blöcke, zur Augenhöhe hin deutlicher
                    for (int step = 2; step < 16; step += 2) {
                        Vec3d p = a.add(along.multiply(step));
                        line(p.add(0, low, 0), p.add(0, high, 0), 0.02, color, 0.4f * alpha);
                    }
                    for (double y = low; y <= high; y += 2) {
                        float near = (float) Math.max(0, 1 - Math.abs(y - eye.y) / 24);
                        if (style.equals("glow")) near *= 0.7f + 0.3f * (float) Math.sin(t * 2 + y * 0.4);
                        if (style.equals("glow")) line(a.add(0, y, 0), b.add(0, y, 0), 0.05, color, 0.18f * near * alpha);
                        line(a.add(0, y, 0), b.add(0, y, 0), 0.024, color, 0.8f * near * alpha);
                    }
                }
            }
        }
    }

    /** Ein Kasten im gewählten Stil; seed versetzt die Animation je Wesen */
    private void hitbox(Box box, String style, double t, int seed, int color, int color2, double width, int fill, float fillAlpha) {
        double phase = t + seed * 0.37;
        if (style.equals("pulse")) {
            double grow = 0.015 * Math.sin(phase * 4);
            box = box.expand(grow);
            fillAlpha *= (float) (0.65 + 0.35 * Math.sin(phase * 4));
        }
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
        // Füllung: oben etwas kräftiger, wirkt wie Glas statt flacher Farbe
        if (fillAlpha > 0) {
            int tone = style.equals("rainbow") ? rainbow(phase * 0.15) : fill;
            for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], tone, fillAlpha * 0.8f, fillAlpha * 1.15f);
        }
        int edge = 0;
        for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) {
            if ((i & bit) != 0) continue;
            Vec3d a = c[i], b = c[i | bit];
            switch (style) {
                case "softglow" -> { // breiter, weicher Schein unter einer feinen Linie
                    line(a, b, width * 3.5, color2, 0.28f);
                    line(a, b, width, color, 0.95f);
                }
                case "neon" -> { // Röhre: Schein in der zweiten Farbe, heller Kern
                    line(a, b, width * 2.6, color2, 0.55f);
                    line(a, b, width * 0.55, Ui.mix(color, 0xFFFFFF, 0.7f), 1f);
                }
                case "pulse" -> line(a, b, width * (1 + 0.35 * Math.sin(phase * 4)), color, 0.75f + 0.25f * (float) Math.sin(phase * 4));
                case "corners" -> { // nur Winkel an den Ecken
                    line(a, a.add(b.subtract(a).multiply(0.25)), width * 1.3, color, 1f);
                    line(b, b.add(a.subtract(b).multiply(0.25)), width * 1.3, color, 1f);
                }
                case "dashed" -> { // Striche laufen die Kanten entlang
                    double length = a.distanceTo(b), dash = 0.18, offset = (phase * 0.6) % (dash * 2);
                    for (double s0 = -offset; s0 < length; s0 += dash * 2) {
                        double from = Math.max(0, s0), to = Math.min(length, s0 + dash);
                        if (to > from) line(a.lerp(b, from / length), a.lerp(b, to / length), width, color, 0.95f);
                    }
                }
                case "rainbow" -> line(a, b, width, rainbow(phase * 0.15 + edge / 12.0), 0.95f);
                case "gradient" -> { // senkrechte Kanten laufen von Farbe zu zweiter Farbe, oben die zweite
                    if (bit == 2) for (int k = 0; k < 4; k++) line(a.lerp(b, k / 4.0), a.lerp(b, (k + 1) / 4.0), width, Ui.mix(color, color2, (k + 0.5f) / 4), 0.95f);
                    else line(a, b, width, (i & 2) == 0 ? color : color2, 0.95f);
                }
                default -> line(a, b, width, color, style.equals("hologram") ? 0.55f : 0.95f); // lines, scan, hologram
            }
            edge++;
        }
        if (style.equals("scan")) { // Lichtband läuft von unten nach oben
            double y = box.minY + (box.maxY - box.minY) * (phase * 0.6 % 1.0);
            boxRing(box, y, width * 2, Ui.mix(color2, 0xFFFFFF, 0.3f), 0.95f);
            boxRing(box, y - 0.05, width, color2, 0.35f);
        } else if (style.equals("hologram")) { // feine Zeilen wandern nach oben und flackern leicht
            float flicker = 0.75f + 0.25f * (float) Math.sin(phase * 23) * (float) Math.sin(phase * 7);
            double gap = 0.16, start = (phase * 0.25) % gap;
            for (double y = box.minY + start; y < box.maxY; y += gap) boxRing(box, y, width * 0.45, color2, 0.5f * flicker);
        }
    }

    private void boxRing(Box box, double y, double width, int color, float alpha) {
        Vec3d[] r = {new Vec3d(box.minX, y, box.minZ), new Vec3d(box.maxX, y, box.minZ), new Vec3d(box.maxX, y, box.maxZ), new Vec3d(box.minX, y, box.maxZ)};
        for (int i = 0; i < 4; i++) line(r[i], r[(i + 1) % 4], width, color, alpha);
    }

    private static int rainbow(double hue) {
        return java.awt.Color.HSBtoRGB((float) (hue % 1.0), 0.7f, 1f) & 0xFFFFFF;
    }

    /* ---------- Lebensbalken ---------- */

    /** Kompakter Balken über dem Kopf: Ziel oder alle Spieler in der Nähe; Tiefentest wie die Welt, also nie durch Wände */
    private void healthBars(MinecraftClient client, float tickDelta) {
        int color = settings.color("healthbar.color");
        if (settings.get("healthbar.show").equals("players")) {
            for (Entity entity : near) {
                if (entity instanceof net.minecraft.entity.player.PlayerEntity player && player != client.player && !player.isInvisible()
                    && player.squaredDistanceTo(client.player) < 32 * 32) healthBar(player, tickDelta, color);
            }
        } else {
            LivingEntity target = Stats.target();
            if (target != null && target != client.player && !target.isInvisible()) healthBar(target, tickDelta, color);
        }
    }

    private void healthBar(LivingEntity entity, float tickDelta, int color) {
        Vec3d top = entity.getLerpedPos(tickDelta).add(0, entity.getHeight() + 0.28, 0);
        double width = 0.8;
        float share = Math.max(0, Math.min(1, entity.getHealth() / Math.max(1, entity.getMaxHealth())));
        float extra = Math.min(1, entity.getAbsorptionAmount() / Math.max(1, entity.getMaxHealth()));
        Vec3d left = top.subtract(right.multiply(width / 2)), end = left.add(right.multiply(width));
        line(left, end, 0.09, 0x101014, 0.75f);
        line(left, left.add(right.multiply(width * share)), 0.06, color, 1f);
        if (extra > 0) line(left, left.add(right.multiply(width * extra)), 0.03, 0xFFD23F, 1f);
        orb(left.add(right.multiply(width * share)), 0.08, Ui.mix(color, 0xFFFFFF, 0.5f), 0.8f);
    }

    /* ---------- Block abbauen / setzen ---------- */

    private record Burst(BlockPos pos, long born, boolean broken) {}
    private final List<Burst> bursts = new ArrayList<>();

    void blockBurst(BlockPos pos, boolean broken) {
        bursts.add(new Burst(pos, System.currentTimeMillis(), broken));
        if (bursts.size() > 24) bursts.remove(0);
    }

    /**
     * Abbauen: Kanten weiten sich (edges), Glaswürfel zerspringen (shatter), Kanten fallen in sich zusammen (implode),
     * Ringe laufen aus (rings), weicher Staub (dust). Setzen: Kanten ziehen sich zusammen (edges), Block fällt ein (fall),
     * Wellen am Boden (ripple), Aufleuchten (flash), Lichtebene fährt hoch (scan).
     */
    private void blockBursts(long now) {
        int color = settings.color("blockfx.color");
        String breaking = settings.get("blockfx.breakstyle"), placing = settings.get("blockfx.placestyle");
        bursts.removeIf(b -> now - b.born > 600);
        for (Burst burst : bursts) {
            double p = Math.min(1, (now - burst.born) / (burst.broken && !breaking.equals("edges") || !burst.broken && !placing.equals("edges") ? 600.0 : 450.0));
            float fade = (float) (1 - p);
            Vec3d centre = Vec3d.ofCenter(burst.pos);
            Random rnd = new Random(burst.pos.asLong());
            switch (burst.broken ? "b:" + breaking : "p:" + placing) {
                case "b:shatter" -> {
                    for (int i = 0; i < 8; i++) {
                        Vec3d corner = new Vec3d((i & 1) == 0 ? -0.25 : 0.25, (i & 2) == 0 ? -0.25 : 0.25, (i & 4) == 0 ? -0.25 : 0.25);
                        Vec3d fly = corner.multiply(2.4 + rnd.nextDouble()).add(0, 0.8 + rnd.nextDouble(), 0);
                        Vec3d at = centre.add(corner).add(fly.multiply(p)).add(0, -2.2 * p * p, 0);
                        glassCube(at, 0.22 * (1 - p * 0.5), p * 6 + i, p * 4 + i, color, fade);
                    }
                    orb(centre, 0.8 * (1 - p), 0xFFFFFF, 0.25f * fade);
                }
                case "b:implode" -> {
                    double half = 0.5 * Math.pow(1 - p, 2);
                    cube(centre, half, color, fade);
                    if (p > 0.7) orb(centre, 0.9 * (p - 0.7) / 0.3, Ui.mix(color, 0xFFFFFF, 0.5f), 0.6f * fade);
                }
                case "b:rings" -> {
                    for (int ring = 0; ring < 3; ring++) {
                        double q = Math.min(1, p * 1.4 - ring * 0.15);
                        if (q <= 0) continue;
                        circle(centre.add(0, -0.4 + ring * 0.4, 0), 0.4 + q * 1.1, 0.03, color, (float) (1 - q) * 0.9f);
                    }
                }
                case "b:dust" -> {
                    for (int i = 0; i < 26; i++) {
                        Vec3d dir = new Vec3d(rnd.nextGaussian(), rnd.nextDouble() * 0.6, rnd.nextGaussian()).normalize();
                        double travel = 1 - Math.pow(1 - p, 3);
                        Vec3d at = centre.add(dir.multiply(0.3 + travel * 0.9)).add(0, -0.35 * p, 0);
                        orb(at, 0.12 + 0.16 * p, Ui.mix(color, 0xFFFFFF, rnd.nextFloat() * 0.5f), 0.6f * fade);
                    }
                }
                case "p:fall" -> {
                    double fall = Math.min(1, p / 0.55), land = Math.max(0, (p - 0.55) / 0.45);
                    double y = (1 - fall * fall) * 0.7 + Math.sin(land * Math.PI) * 0.05; // fällt, landet mit kleinem Federn
                    cube(centre.add(0, y, 0), 0.505, color, (float) Math.min(1, (1 - land) * 1.5));
                    if (land > 0) circle(centre.add(0, -0.48, 0), 0.6 + land * 0.8, 0.03, color, (float) (1 - land) * 0.9f);
                }
                case "p:ripple" -> {
                    for (int ring = 0; ring < 3; ring++) {
                        double q = Math.min(1, p * 1.5 - ring * 0.2);
                        if (q > 0) circle(centre.add(0, -0.48, 0), 0.5 + q * 1.4, 0.025, color, (float) (1 - q) * 0.85f);
                    }
                }
                case "p:flash" -> {
                    double half = 0.505 + p * 0.12;
                    Vec3d[] c = corners(centre, half);
                    for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, 0.35f * fade, 0.35f * fade);
                    cube(centre, half, Ui.mix(color, 0xFFFFFF, 0.5f), fade);
                }
                case "p:scan" -> {
                    double y = -0.5 + p * 1.0;
                    Vec3d[] ring = {centre.add(-0.52, y, -0.52), centre.add(0.52, y, -0.52), centre.add(0.52, y, 0.52), centre.add(-0.52, y, 0.52)};
                    quad(ring[0], ring[1], ring[2], ring[3], color, 0.25f * fade, 0.25f * fade);
                    for (int i = 0; i < 4; i++) line(ring[i], ring[(i + 1) % 4], 0.03, Ui.mix(color, 0xFFFFFF, 0.5f), fade);
                    cube(centre, 0.505, color, 0.35f * fade);
                }
                default -> { // edges: weiten sich beim Abbauen, ziehen sich beim Setzen zusammen
                    double half = burst.broken ? 0.5 + p * 0.25 : 0.5 + (1 - p) * 0.18;
                    cube(centre, half, color, 0.9f * fade);
                    if (!burst.broken) {
                        orb(centre, 0.9, color, 0.18f * fade);
                        continue;
                    }
                    for (int i = 0; i < 10; i++) {
                        Vec3d dir = new Vec3d(rnd.nextGaussian(), Math.abs(rnd.nextGaussian()) + 0.4, rnd.nextGaussian()).normalize();
                        Vec3d at = centre.add(dir.multiply(0.3 + p * 1.1)).add(0, -p * p * 0.8, 0);
                        line(at, at.subtract(dir.multiply(0.12)), 0.03, Ui.mix(color, 0xFFFFFF, 0.4f), fade);
                    }
                    orb(centre, 0.7 * (1 - p * 0.5), color, 0.25f * fade);
                }
            }
        }
    }

    private static Vec3d[] corners(Vec3d centre, double half) {
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) c[i] = centre.add((i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half);
        return c;
    }

    /** Kanten eines Würfels */
    private void cube(Vec3d centre, double half, int color, float alpha) {
        Vec3d[] c = corners(centre, half);
        for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.025, color, alpha);
    }

    /** Waagrechter Kreis */
    private void circle(Vec3d centre, double r, double width, int color, float alpha) {
        for (int i = 0; i < 36; i++) {
            double a = Math.PI * 2 * i / 36, b = Math.PI * 2 * (i + 1) / 36;
            line(centre.add(Math.cos(a) * r, 0, Math.sin(a) * r), centre.add(Math.cos(b) * r, 0, Math.sin(b) * r), width, color, alpha);
        }
    }

    /* ---------- Eigene Enderperlen im Flug: Landepunkt und Countdown ---------- */

    private record Pearl(Entity entity, Vec3d landing, int ticks) {}
    private final List<Pearl> pearls = new ArrayList<>();

    /** Pro Tick: eigene Perlen (nur die vom Spieler geworfenen) mit derselben Physik weiterrechnen wie das Spiel */
    private void trackPearls(MinecraftClient client) {
        pearls.clear();
        if (!settings.enabled("trajectories") || !settings.on("trajectories.info")) return;
        for (Entity entity : near) {
            if (!(entity instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pearl) || pearl.getOwner() != client.player) continue;
            Vec3d position = pearl.getEntityPos(), velocity = pearl.getVelocity();
            int ticks = 0;
            Vec3d landing = null;
            while (ticks < 200 && landing == null) {
                Vec3d next = position.add(velocity);
                var hit = client.world.raycast(new net.minecraft.world.RaycastContext(position, next, net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, pearl));
                if (hit.getType() != HitResult.Type.MISS) landing = hit.getPos();
                position = next;
                velocity = velocity.multiply(0.99).add(0, -0.03, 0);
                ticks++;
            }
            if (landing != null) pearls.add(new Pearl(pearl, landing, ticks));
        }
    }

    private void pearls(MinecraftClient client, float tickDelta) {
        int color = settings.color("trajectories.color2");
        for (Pearl pearl : pearls) {
            if (pearl.entity.isRemoved()) continue;
            double seconds = Math.max(0, (pearl.ticks - tickDelta) / 20.0);
            String text = String.format(java.util.Locale.ROOT, "%.1f", seconds);
            Vec3d at = pearl.entity.getLerpedPos(tickDelta).add(0, 0.45, 0);
            double size = 0.12, total = 0;
            for (char ch : text.toCharArray()) total += ch == '.' ? 0.35 : 1.25;
            double cursor = -total * size / 2;
            for (char ch : text.toCharArray()) {
                if (ch == '.') {
                    orb(at.add(right.multiply(cursor + size * 0.15)), size * 0.12, 0xFFFFFF, 1f);
                    cursor += 0.35 * size;
                    continue;
                }
                digit(at.add(right.multiply(cursor)), DIGITS[ch - '0'], size, color, 1f);
                cursor += 1.25 * size;
            }
            // Landepunkt: pulsierender Ring
            double r = 0.35 + 0.05 * Math.sin(System.currentTimeMillis() / 150.0);
            Vec3d ground = pearl.landing.add(0, 0.03, 0);
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32, b = Math.PI * 2 * (i + 1) / 32;
                line(ground.add(Math.cos(a) * r, 0, Math.sin(a) * r), ground.add(Math.cos(b) * r, 0, Math.sin(b) * r), 0.035, color, 0.95f);
            }
            orb(ground, 0.4, color, 0.3f);
        }
    }

    /* ---------- Flugspuren: Dreizack, Enderperle, Pfeil, Elytra ---------- */

    /** Schlüssel (Wesen, bei Elytra je Flügelspitze) → letzte Punkte, neueste zuletzt */
    private final java.util.Map<Integer, java.util.ArrayDeque<Vec3d>> flights = new java.util.HashMap<>();

    /** Spuren von Elytra-Fliegern: sie dürfen einen eigenen Stil haben */
    private final java.util.Set<Integer> gliders = new java.util.HashSet<>();

    private void flightTrails(MinecraftClient client, float tickDelta) {
        String style = settings.get("flighttrails.style");
        int first = settings.color("flighttrails.color"), second = settings.color("flighttrails.color2");
        int length = Math.round(settings.number("flighttrails.length"));
        boolean firstPerson = client.options.getPerspective().isFirstPerson();
        java.util.Set<Integer> live = new java.util.HashSet<>();
        boolean projectiles = settings.on("flighttrails.projectiles"); // Hauptschalter für alle Geschosse und Würfe
        for (net.minecraft.entity.Entity e : client.world.getEntities()) {
            if (e.squaredDistanceTo(eye) > 96 * 96) continue;
            if (!projectiles && !(e instanceof net.minecraft.entity.player.PlayerEntity)) continue;
            Vec3d at = e.getLerpedPos(tickDelta);
            boolean flying = e.getVelocity().lengthSquared() > 0.004; // steckt oder liegt: keine neue Spur
            if (e instanceof net.minecraft.entity.projectile.TridentEntity) {
                if (settings.on("flighttrails.trident") && flying) record(live, e.getId() * 2, at, length);
            } else if (e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity) {
                if (settings.on("flighttrails.pearl") && flying) record(live, e.getId() * 2, at.add(0, 0.12, 0), length);
            } else if (e instanceof net.minecraft.entity.projectile.AbstractWindChargeEntity) {
                if (settings.on("flighttrails.windcharge") && flying) record(live, e.getId() * 2, at.add(0, 0.15, 0), length);
            } else if (e instanceof net.minecraft.entity.projectile.PersistentProjectileEntity) {
                if (settings.on("flighttrails.arrow") && flying) record(live, e.getId() * 2, at, length);
            } else if (e instanceof net.minecraft.entity.projectile.thrown.ThrownItemEntity) { // Schneeball, Ei, Tränke, Erfahrungsfläschchen
                if (settings.on("flighttrails.thrown") && flying) record(live, e.getId() * 2, at.add(0, 0.12, 0), length);
            } else if (e instanceof net.minecraft.entity.projectile.ProjectileEntity && !(e instanceof net.minecraft.entity.projectile.FishingBobberEntity)) {
                // alles andere Geworfene oder Geschossene: Feuerwerk, Feuerbälle, Shulker-Geschosse …
                if (settings.on("flighttrails.other") && flying) record(live, e.getId() * 2, at.add(0, e.getHeight() / 2, 0), length);
            } else if (e instanceof net.minecraft.entity.player.PlayerEntity player && player.isGliding() && settings.on("flighttrails.elytra")
                && !(player == client.player && firstPerson)) {
                // zwei Spuren an den Flügelspitzen, quer zur Flugrichtung
                double yaw = Math.toRadians(player.getLerpedYaw(tickDelta));
                Vec3d side = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw)).multiply(0.85);
                Vec3d centre = at.add(0, 0.35, 0);
                gliders.add(e.getId() * 2);
                gliders.add(e.getId() * 2 + 1);
                record(live, e.getId() * 2, centre.add(side), length);
                record(live, e.getId() * 2 + 1, centre.subtract(side), length);
            }
        }
        // Spuren gelandeter oder verschwundener Geschosse laufen aus statt abzureißen
        for (var it = flights.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            if (!live.contains(entry.getKey())) {
                entry.getValue().pollFirst();
                if (entry.getValue().size() < 2) it.remove();
            }
        }
        gliders.retainAll(flights.keySet());
        shedAt.keySet().retainAll(flights.keySet());
        String wings = settings.get("flighttrails.elytrastyle");
        for (var entry : flights.entrySet()) flight(gliders.contains(entry.getKey()) && !wings.equals("fxsame") ? wings : style, entry.getValue(), first, second, entry.getKey());
    }

    /**
     * Glimmer: feiner, fast weißer Leuchtstrahl mit weichem Schein, daran funkelnde Sterne mit langem waagrechten Streif, die sich
     * langsam von der Bahn lösen, und am Kopf ein kleiner Schwarm weicher Lichtpunkte in der zweiten Farbe.
     */
    private void glimmer(Vec3d previous, Vec3d at, float k, boolean head, int first, int second, double time, int key) {
        if (previous != null) {
            line(previous, at, 0.008 + 0.018 * k, Ui.mix(first, 0xFFFFFF, 0.4f), 0.95f * k);
            line(previous, at, 0.1 * k, first, 0.12f * k);
        }
        // Stern an jedem vierten Punkt: Ort aus der Position, damit er beim Weiterwachsen der Spur nicht springt
        long seed = Double.doubleToLongBits(Math.floor(at.x * 8) * 31 + Math.floor(at.y * 8) * 17 + Math.floor(at.z * 8)) ^ key;
        java.util.Random r = new java.util.Random(seed);
        if (r.nextInt(4) == 0) {
            double drift = 0.08 + (1 - k) * 0.45;
            Vec3d star = at.add(new Vec3d(r.nextDouble() - 0.5, r.nextDouble() - 0.5, r.nextDouble() - 0.5).multiply(drift));
            float twinkle = (float) (0.55 + 0.45 * Math.sin(time * 9 + r.nextDouble() * 6.28)) * k;
            double size = 0.05 + r.nextDouble() * 0.06;
            line(star.subtract(right.multiply(size * 3)), star.add(right.multiply(size * 3)), 0.012, 0xFFFFFF, 0.8f * twinkle); // Streif
            line(star.subtract(up.multiply(size)), star.add(up.multiply(size)), 0.012, 0xFFFFFF, 0.8f * twinkle);
            orb(star, size * 1.6, Ui.mix(first, 0xFFFFFF, 0.5f), 0.6f * twinkle);
        }
        if (head) {
            orb(at, 0.45, Ui.mix(first, 0xFFFFFF, 0.4f), 0.25f);
            orb(at, 0.12, 0xFFFFFF, 0.9f);
            java.util.Random swarm = new java.util.Random(key);
            for (int j = 0; j < 7; j++) { // weiche Punkte kreisen langsam um den Kopf und pulsieren
                double a = swarm.nextDouble() * 6.28 + time * (0.6 + swarm.nextDouble()), rr = 0.25 + swarm.nextDouble() * 0.35;
                Vec3d dot = at.add(right.multiply(Math.cos(a) * rr)).add(up.multiply(Math.sin(a) * rr * 0.8));
                orb(dot, 0.09 + swarm.nextDouble() * 0.06, second, (float) (0.35 + 0.3 * Math.sin(time * 5 + j)));
            }
        }
    }

    private void record(java.util.Set<Integer> live, int key, Vec3d at, int length) {
        live.add(key);
        var points = flights.computeIfAbsent(key, k -> new java.util.ArrayDeque<>());
        if (points.isEmpty() || points.peekLast().squaredDistanceTo(at) > 0.04) points.addLast(at);
        while (points.size() > length) points.pollFirst();
        String style = settings.get("flighttrails.style"), wings = settings.get("flighttrails.elytrastyle");
        if ((gliders.contains(key) && !wings.equals("fxsame") ? wings : style).equals("fxhits")) shed(key, at);
    }

    /** Flugstil „Trefferpartikel“: bis hierher hat jedes Geschoss schon Partikel verloren */
    private final java.util.Map<Integer, Vec3d> shedAt = new java.util.HashMap<>();

    /** Aus dem Fliegenden fallen Partikel wie bei Treffern (Form, Farbe, Größe aus Hit particles), gleich dicht bei jeder Bildrate */
    private void shed(int key, Vec3d at) {
        Vec3d before = shedAt.putIfAbsent(key, at);
        if (before == null) return;
        double gap = 0.55, way = before.distanceTo(at);
        if (way > 12) { // Teleport oder neue Welt
            shedAt.put(key, at);
            return;
        }
        for (double d = gap; d <= way; d += gap) {
            before = before.lerp(at, gap / before.distanceTo(at));
            burst(before, 1, 0.45);
            shedAt.put(key, before);
        }
    }

    private void flight(String style, java.util.ArrayDeque<Vec3d> points, int first, int second, int key) {
        int n = points.size(), i = 0;
        double time = (System.currentTimeMillis() % 1_000_000L) / 1000.0;
        Vec3d previous = null, jagged = null;
        for (Vec3d at : points) {
            float k = (float) i / Math.max(1, n - 1); // 0 = ältester, 1 = neuester Punkt
            int color = Ui.mix(second, first, k);
            double age = 1 - k;
            // neue Stile haben große Teilchen: dicht vor der Kamera ausblenden, sonst füllen sie das Bild
            if (style.equals("fxhits")) { // die Partikel fliegen selbst (shed), hier nur der leuchtende Kopf
                if (i == n - 1) orb(at, 0.16, settings.color("particles.color"), 0.5f);
                i++;
                continue;
            }
            if (style.startsWith("fx")) k *= (float) Math.max(0, Math.min(1, (Math.sqrt(at.squaredDistanceTo(eye)) - 1.6) / 1.6));
            // Zufall aus dem Ort, damit Teilchen beim Weiterwachsen der Spur nicht springen
            java.util.Random rnd = new java.util.Random(Double.doubleToLongBits(Math.floor(at.x * 8) * 31 + Math.floor(at.y * 8) * 17 + Math.floor(at.z * 8)) ^ key);
            boolean head = i == n - 1;
            switch (style) {
                case "fxrunes" -> { // Zaubertisch-Zeichen lösen sich von einem feinen Faden und steigen auf
                    if (previous != null) line(previous, at, 0.008 + 0.012 * k, Ui.mix(first, 0xFFFFFF, 0.4f), 0.6f * k);
                    if (rnd.nextInt(2) == 0) {
                        Vec3d off = new Vec3d(rnd.nextDouble() - 0.5, rnd.nextDouble() * 0.8, rnd.nextDouble() - 0.5).multiply(0.25 + 0.9 * age);
                        rune(at.add(off), 0.15 + 0.12 * rnd.nextDouble(), rnd.nextBoolean() ? first : second, (float) Math.min(1, 1.6 * k) * (float) (0.75 + 0.25 * Math.sin(time * 5 + rnd.nextDouble() * 6.28)),
                            rnd.nextInt(26), (float) ((rnd.nextDouble() - 0.5) * 0.8));
                    }
                    if (head) orb(at, 0.25, first, 0.3f);
                }
                case "fxpetals" -> { // Blütenblätter taumeln herab
                    if (previous != null) line(previous, at, 0.05 * k, first, 0.18f * k);
                    for (int j = 0; j < 2; j++) {
                        double spin = time * (1.5 + rnd.nextDouble() * 2) + rnd.nextDouble() * 6.28, big = 0.07 + 0.05 * rnd.nextDouble();
                        Vec3d leaf = at.add((rnd.nextDouble() - 0.5) * (0.2 + age) + Math.sin(spin * 0.5) * 0.12, -1.1 * age * rnd.nextDouble(), (rnd.nextDouble() - 0.5) * (0.2 + age));
                        Vec3d longer = right.multiply(Math.cos(spin) * big).add(up.multiply(Math.sin(spin) * big)), wide = right.multiply(-Math.sin(spin)).add(up.multiply(Math.cos(spin))).multiply(big * 0.5 * Math.abs(Math.cos(spin * 0.7)) + 0.008);
                        quad(leaf.subtract(longer), leaf.add(wide), leaf.add(longer), leaf.subtract(wide), rnd.nextBoolean() ? first : second, 0.85f * k, 0.85f * k);
                    }
                }
                case "fxfeathers" -> { // Federn schaukeln langsam nach unten
                    if (previous != null) line(previous, at, 0.01 * k, Ui.mix(first, 0xFFFFFF, 0.6f), 0.4f * k);
                    if (rnd.nextInt(3) == 0) {
                        double rock = Math.sin(time * 1.8 + rnd.nextDouble() * 6.28) * 0.7 + rnd.nextDouble() - 0.5, big = 0.16 + 0.1 * rnd.nextDouble();
                        Vec3d mid = at.add((rnd.nextDouble() - 0.5) * 0.8 * age, -0.7 * age * rnd.nextDouble(), (rnd.nextDouble() - 0.5) * 0.8 * age);
                        Vec3d axis = right.multiply(Math.cos(rock)).add(up.multiply(Math.sin(rock))), across = right.multiply(-Math.sin(rock)).add(up.multiply(Math.cos(rock)));
                        int tone = Ui.mix(rnd.nextBoolean() ? first : second, 0xFFFFFF, 0.5f);
                        line(mid.subtract(axis.multiply(big)), mid.add(axis.multiply(big)), 0.008, 0xFFFFFF, 0.9f * k);
                        for (int b = -3; b <= 3; b++) { // Äste, zur Spitze kürzer
                            Vec3d root = mid.add(axis.multiply(big * b / 3.6));
                            double len = big * 0.42 * (1 - Math.abs(b + 0.8) / 4.6);
                            for (int s = -1; s <= 1; s += 2) line(root, root.add(across.multiply(s * len)).add(axis.multiply(len * 0.8)), 0.022, tone, 0.55f * k);
                        }
                    }
                }
                case "fxbubbles" -> { // Seifenblasen: heller Rand, Glanzpunkt, steigen auf und platzen am Ende
                    if (rnd.nextInt(2) == 0) {
                        double big = (0.05 + 0.11 * rnd.nextDouble()) * (0.5 + 0.5 * Math.min(1, age * 4));
                        Vec3d mid = at.add((rnd.nextDouble() - 0.5) * 0.7 * age + Math.sin(time * 2 + rnd.nextDouble() * 6.28) * 0.05, 0.8 * age * rnd.nextDouble(), (rnd.nextDouble() - 0.5) * 0.7 * age);
                        int tone = Ui.mix(first, second, (float) rnd.nextDouble());
                        orb(mid, big * 1.1, tone, 0.12f * k);
                        Vec3d last = null;
                        for (int s = 0; s <= 14; s++) {
                            Vec3d edge = mid.add(right.multiply(Math.cos(s * Math.PI / 7) * big)).add(up.multiply(Math.sin(s * Math.PI / 7) * big));
                            if (last != null) line(last, edge, 0.012, Ui.mix(tone, 0xFFFFFF, 0.35f), 0.75f * k);
                            last = edge;
                        }
                        orb(mid.add(right.multiply(-big * 0.4)).add(up.multiply(big * 0.4)), big * 0.2, 0xFFFFFF, 0.9f * k);
                    }
                }
                case "fxnebula" -> { // Nebel: große weiche Schwaden in zwei Farben, darin Sterne
                    orb(at.add((rnd.nextDouble() - 0.5) * 0.4, (rnd.nextDouble() - 0.5) * 0.4, (rnd.nextDouble() - 0.5) * 0.4), 0.25 + 0.5 * age, rnd.nextBoolean() ? first : second, 0.2f * (float) Math.sqrt(k));
                    if (previous != null) line(previous, at, 0.02 * k, 0xFFFFFF, 0.35f * k);
                    if (rnd.nextInt(3) == 0) sparkle(at.add((rnd.nextDouble() - 0.5) * 0.7, (rnd.nextDouble() - 0.5) * 0.7, (rnd.nextDouble() - 0.5) * 0.7), 0.05 + 0.04 * rnd.nextDouble(), 0xFFFFFF, (float) (0.5 + 0.5 * Math.sin(time * 8 + rnd.nextDouble() * 6.28)) * k);
                }
                case "fairy" -> { // Feenstaub: feiner Faden, glitzernder Staub rieselt herab
                    if (previous != null) line(previous, at, 0.006 + 0.012 * k, Ui.mix(first, 0xFFFFFF, 0.5f), 0.7f * k);
                    for (int j = 0; j < 2; j++) {
                        Vec3d dust = at.add((rnd.nextDouble() - 0.5) * 0.5 * age, -0.9 * age * age - rnd.nextDouble() * 0.2 * age, (rnd.nextDouble() - 0.5) * 0.5 * age);
                        float twinkle = (float) (0.5 + 0.5 * Math.sin(time * 11 + rnd.nextDouble() * 6.28)) * k;
                        if (rnd.nextInt(3) == 0) sparkle(dust, 0.06 + rnd.nextDouble() * 0.04, 0xFFFFFF, twinkle);
                        else orb(dust, 0.05 + rnd.nextDouble() * 0.05, rnd.nextBoolean() ? first : second, 0.9f * twinkle);
                    }
                    if (head) {
                        orb(at, 0.3, first, 0.3f);
                        sparkle(at, 0.12, 0xFFFFFF, 0.95f);
                    }
                }
                case "flames" -> { // Feuer: heißer Kern, Glutfunken steigen auf
                    if (previous != null) {
                        line(previous, at, 0.16 * k, color, 0.22f * k);
                        line(previous, at, 0.025 + 0.04 * k, Ui.mix(first, 0xFFF2A0, 0.65f * k), 0.9f * k);
                    }
                    if (rnd.nextInt(3) != 0) {
                        double sway = Math.sin(time * 6 + rnd.nextDouble() * 6.28) * 0.06 * age;
                        Vec3d ember = at.add(sway + (rnd.nextDouble() - 0.5) * 0.15, 0.55 * age + rnd.nextDouble() * 0.1, (rnd.nextDouble() - 0.5) * 0.15);
                        float flick = (float) (0.6 + 0.4 * Math.sin(time * 17 + rnd.nextDouble() * 6.28)) * k;
                        orb(ember, 0.04 + 0.04 * rnd.nextDouble() * k, Ui.mix(first, 0xFFD24A, (float) rnd.nextDouble()), flick);
                    }
                    if (head) orb(at, 0.4, Ui.mix(first, 0xFFD24A, 0.4f), 0.35f);
                }
                case "electric" -> { // Strom: zuckender Zickzack-Blitz, kurze Abzweige
                    java.util.Random jolt = new java.util.Random(rnd.nextLong() ^ (long) (time * 14));
                    Vec3d spark = at.add(new Vec3d(jolt.nextDouble() - 0.5, jolt.nextDouble() - 0.5, jolt.nextDouble() - 0.5).multiply(0.22 * Math.min(1, k * 2)));
                    if (jagged != null) {
                        line(jagged, spark, 0.12 * k, first, 0.22f * k);
                        line(jagged, spark, 0.012 + 0.012 * k, Ui.mix(first, 0xFFFFFF, 0.75f), 0.95f * k);
                        if (jolt.nextInt(5) == 0) {
                            Vec3d tip = spark.add(new Vec3d(jolt.nextDouble() - 0.5, jolt.nextDouble() - 0.5, jolt.nextDouble() - 0.5).multiply(0.45));
                            line(spark, tip, 0.008, second, 0.8f * k);
                        }
                    }
                    jagged = spark;
                    if (head) {
                        orb(at, 0.35, first, 0.35f);
                        orb(at, 0.1, 0xFFFFFF, 0.95f);
                    }
                }
                case "blizzard" -> { // Frost: eisiger Strahl, kleine Kristalle und Schneeflocken
                    if (previous != null) {
                        line(previous, at, 0.1 * k, first, 0.14f * k);
                        line(previous, at, 0.01 + 0.02 * k, Ui.mix(first, 0xFFFFFF, 0.7f), 0.85f * k);
                    }
                    if (rnd.nextInt(3) == 0) {
                        Vec3d axis = new Vec3d(rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5);
                        if (axis.lengthSquared() > 1e-4) crystal(at.add(axis.multiply(0.35 * age)), axis.normalize(), 0.13 * (0.4 + 0.6 * k), Ui.mix(first, 0xFFFFFF, 0.4f));
                    } else if (rnd.nextInt(2) == 0) {
                        Vec3d flake = at.add((rnd.nextDouble() - 0.5) * 0.3 * age, -0.3 * age, (rnd.nextDouble() - 0.5) * 0.3 * age);
                        sparkle(flake, 0.07, 0xFFFFFF, 0.9f * k);
                    }
                }
                case "cosmos" -> { // Kosmos: wirbelnde Nebelwolken in beiden Farben, dazwischen Sterne
                    double a = i * 0.7 + time * 2.2;
                    Vec3d swirl = right.multiply(Math.cos(a) * 0.14 * k).add(up.multiply(Math.sin(a) * 0.14 * k));
                    orb(at.add(swirl), 0.18 + 0.28 * age, i % 2 == 0 ? first : second, 0.24f * k);
                    if (rnd.nextInt(2) == 0) {
                        Vec3d star = at.add(new Vec3d(rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5).multiply(0.5 * age + 0.1));
                        float twinkle = (float) (0.55 + 0.45 * Math.sin(time * 8 + rnd.nextDouble() * 6.28)) * k;
                        if (rnd.nextInt(3) == 0) sparkle(star, 0.08, 0xFFFFFF, twinkle);
                        else orb(star, 0.035, 0xFFFFFF, twinkle);
                    }
                    if (head) orb(at, 0.12, 0xFFFFFF, 0.9f);
                }
                case "hearts" -> { // Herzen steigen von der Bahn auf
                    if (previous != null) line(previous, at, 0.008 + 0.012 * k, Ui.mix(first, 0xFFFFFF, 0.4f), 0.5f * k);
                    if (rnd.nextInt(3) == 0) {
                        Vec3d rise = at.add((rnd.nextDouble() - 0.5) * 0.2 * age, 0.45 * age, (rnd.nextDouble() - 0.5) * 0.2 * age);
                        heart(rise, 0.06 + 0.06 * k, rnd.nextBoolean() ? first : second, 0.9f * k);
                    }
                }
                case "sparks" -> {
                    if (previous != null) line(previous, at, 0.012, color, 0.5f * k);
                    if (i % 2 == 0) orb(at, 0.08 + 0.1 * k, color, 0.55f * k);
                }
                case "stars" -> {
                    if (previous != null) line(previous, at, 0.01, color, 0.35f * k);
                    if (i % 3 == 0) {
                        double s = 0.05 + 0.08 * k;
                        line(at.add(up.multiply(s)), at.subtract(up.multiply(s)), 0.012, 0xFFFFFF, k);
                        line(at.add(right.multiply(s)), at.subtract(right.multiply(s)), 0.012, 0xFFFFFF, k);
                        orb(at, s * 1.6, color, 0.4f * k);
                    }
                }
                case "smoke" -> orb(at, 0.05 + 0.25 * (1 - k), Ui.mix(color, 0x8A8A94, 0.5f), 0.22f * k);
                case "glimmer" -> glimmer(previous, at, k, i == n - 1, first, second, time, key);
                case "spiral" -> { // zwei Fäden winden sich um die Bahn
                    if (previous != null) {
                        Vec3d dir = at.subtract(previous);
                        if (dir.lengthSquared() > 1e-6) {
                            Vec3d side = dir.crossProduct(new Vec3d(0, 1, 0));
                            side = side.lengthSquared() < 1e-6 ? right : side.normalize();
                            Vec3d lift = side.crossProduct(dir).normalize();
                            for (int strand = 0; strand < 2; strand++) {
                                double a = i * 0.9 + strand * Math.PI + time * 4;
                                Vec3d off = side.multiply(Math.cos(a) * 0.16 * k).add(lift.multiply(Math.sin(a) * 0.16 * k));
                                orb(at.add(off), 0.04 + 0.05 * k, strand == 0 ? first : second, 0.8f * k);
                            }
                        }
                    }
                }
                case "pixels" -> { // kleine Würfel lösen sich von der Bahn, fallen und werden kleiner (Pixel-Stil)
                    if (i % 2 == 0) {
                        java.util.Random r = new java.util.Random(key * 31L + i);
                        Vec3d drift = new Vec3d(r.nextDouble() - 0.5, r.nextDouble() * 0.5 - age, r.nextDouble() - 0.5).multiply(0.35 * age);
                        double half = 0.05 * (0.35 + 0.65 * k);
                        box(at.add(drift), right, up.crossProduct(right), half, half, half, r.nextBoolean() ? first : second);
                    }
                }
                case "rainbow" -> {
                    int hue = java.awt.Color.HSBtoRGB((float) ((i * 0.04 + time * 0.3) % 1.0), 0.7f, 1f) & 0xFFFFFF;
                    if (previous != null) line(previous, at, 0.015 + 0.05 * k, hue, 0.85f * k);
                }
                case "comet" -> { // heller Kopf, langer weicher Schweif
                    if (previous != null) line(previous, at, 0.1 * k, color, 0.18f * k);
                    if (i == n - 1) {
                        orb(at, 0.35, first, 0.5f);
                        orb(at, 0.12, 0xFFFFFF, 0.9f);
                    }
                }
                default -> { // ribbon: Band, zum Ende schmal und durchsichtig
                    if (previous != null) {
                        line(previous, at, 0.015 + 0.06 * k, color, 0.85f * k);
                        line(previous, at, 0.15 * k, color, 0.08f * k);
                    }
                }
            }
            previous = at;
            i++;
        }
    }

    /* ---------- Krit ---------- */

    private static final long CRIT_LIFE = 700;

    /** Zeichen in der Ebene zur Kamera, mitten in der Hitbox, leicht nach vorn, damit es nicht im Körper steckt */
    private void crits(long now, float tickDelta) {
        crits.removeIf(c -> now - c.born > CRIT_LIFE);
        String style = settings.get("critfx.style");
        int color = settings.color("critfx.color"), color2 = settings.color("critfx.color2");
        double size = settings.number("critfx.size") / 100.0;
        for (Crit crit : crits) {
            Entity entity = crit.entity;
            Vec3d centre = entity.isRemoved() ? crit.last : entity.getLerpedPos(tickDelta).add(0, entity.getHeight() / 2, 0);
            Vec3d toEye = eye.subtract(centre);
            if (toEye.lengthSquared() < 1e-4) continue;
            centre = centre.add(toEye.normalize().multiply(entity.getWidth() * 0.6));
            double p = (now - crit.born) / (double) CRIT_LIFE;
            float fade = (float) (p < 0.6 ? 1 : (1 - p) / 0.4);
            double scale = size * Math.max(0.5, Math.min(1.4, entity.getHeight() / 1.8));
            // leicht gedreht um die Blickachse, jeder Krit etwas anders
            double turn = crit.tilt;
            Vec3d ax = right.multiply(Math.cos(turn)).add(up.multiply(Math.sin(turn))), ay = up.multiply(Math.cos(turn)).subtract(right.multiply(Math.sin(turn)));
            switch (style) {
                case "claws" -> claws(centre, ax, ay, p, fade, scale, color, color2);
                case "slash" -> slash(centre, ax, ay, p, fade, scale, color, color2);
                case "burst" -> burst(centre, ax, ay, p, fade, scale, color, color2);
                case "cross" -> critCross(centre, ax, ay, p, fade, scale, color, color2);
                case "bolt" -> critBolt(centre, ax, ay, p, fade, scale, color, color2, crit.born);
                case "shards" -> critShards(centre, ax, ay, p, fade, scale, color, color2, crit.born);
                case "flare" -> critFlare(centre, ax, ay, p, fade, scale, color, color2);
                case "spiral" -> critSpiral(centre, ax, ay, p, fade, scale, color, color2);
                case "comic" -> critComic(centre, ax, ay, p, fade, scale, color, color2);
                default -> critStar(centre, ax, ay, p, fade, scale, color, color2);
            }
        }
    }

    private static double easeOutBack(double x) {
        double c = 1.70158;
        return 1 + (c + 1) * Math.pow(x - 1, 3) + c * Math.pow(x - 1, 2);
    }

    /** Fünfzackiger Stern springt auf, dreht sich und verglüht; kleine Funken fliegen davon */
    private void critStar(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double r = 0.42 * scale * easeOutBack(Math.min(1, p * 3.2)) * (1 - 0.15 * p), spin = p * 1.4;
        orb(c, r * 2.2, color, 0.35f * fade);
        Vec3d[] rim = new Vec3d[11];
        for (int i = 0; i <= 10; i++) {
            double a = spin + Math.PI * i / 5 - Math.PI / 2, k = (i % 2 == 0 ? 1 : 0.44) * r;
            rim[i] = c.add(ax.multiply(Math.cos(a) * k)).add(ay.multiply(-Math.sin(a) * k));
        }
        int core = Ui.mix(color, color2, 0.3f);
        for (int i = 0; i < 10; i++) {
            quad(c, c, rim[i + 1], rim[i], core, fade, 0.95f * fade);
            line(rim[i], rim[i + 1], 0.018 * scale, color2, 0.9f * fade);
        }
        for (int i = 0; i < 6; i++) { // Funken nach außen
            double a = i * Math.PI / 3 + 0.3, d = r * (1.1 + p * 1.6);
            orb(c.add(ax.multiply(Math.cos(a) * d)).add(ay.multiply(Math.sin(a) * d)), 0.05 * scale * (1 - p), color2, fade);
        }
    }

    /** Drei Krallen-Kratzer schräg über die Hitbox, nacheinander gezogen, spitz an beiden Enden */
    private void claws(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double ms = p * CRIT_LIFE;
        Vec3d dir = ax.multiply(-0.45).add(ay.multiply(-0.89)).normalize(); // von oben rechts nach unten links
        Vec3d side = ax.multiply(0.89).add(ay.multiply(-0.45)).normalize();
        double length = 0.95 * scale;
        for (int k = 0; k < 3; k++) {
            double grow = Math.min(1, Math.max(0, (ms - k * 45) / 110));
            if (grow <= 0) continue;
            double off = (k - 1) * 0.2 * scale, bend = (k - 1) * 0.04 * scale;
            Vec3d start = c.add(side.multiply(off - bend)).subtract(dir.multiply(length / 2));
            Vec3d lastLeft = null, lastRight = null, lastMid = null;
            int parts = 10;
            for (int i = 0; i <= parts; i++) {
                double u = i / (double) parts * grow;
                double width = Math.pow(Math.sin(Math.PI * u), 0.7) * 0.055 * scale * (k == 1 ? 1.15 : 1);
                Vec3d at = start.add(dir.multiply(length * u)).add(side.multiply(Math.sin(Math.PI * u) * bend * 2));
                Vec3d left = at.add(side.multiply(width)), rightEdge = at.subtract(side.multiply(width));
                if (lastLeft != null) {
                    line(lastMid, at, 0.1 * scale, color, 0.35f * fade); // Schein
                    quad(lastLeft, left, rightEdge, lastRight, Ui.mix(color, 0xFFFFFF, 0.55f), fade, fade);
                }
                lastLeft = left;
                lastRight = rightEdge;
                lastMid = at;
            }
            orb(start.add(dir.multiply(length * grow)), 0.07 * scale, color2, fade * (float) (1 - grow * 0.6));
        }
    }

    /** Ein sichelförmiger Schnitt, der durch die Hitbox fegt */
    private void slash(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double sweep = Math.min(1, p * 4), r = 0.55 * scale;
        Vec3d lastOut = null, lastIn = null;
        int parts = 24;
        for (int i = 0; i <= parts; i++) {
            double u = i / (double) parts;
            if (u > sweep) break;
            double a = 2.4 - u * 2.6, thick = Math.sin(Math.PI * u) * 0.16 * scale;
            Vec3d d = ax.multiply(Math.cos(a)).add(ay.multiply(Math.sin(a)));
            Vec3d out = c.add(d.multiply(r)), in = c.add(d.multiply(r - thick));
            if (lastOut != null) quad(lastOut, out, in, lastIn, Ui.mix(color, color2, (float) u), fade, 0.25f * fade);
            lastOut = out;
            lastIn = in;
        }
        orb(c, r * 1.4, color, 0.25f * fade);
    }

    /** Kreuz: zwei Lichtschnitte im X, die von der Mitte aus aufblitzen */
    private void critCross(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double len = 0.6 * scale * Math.min(1, p * 5);
        for (int k = 0; k < 2; k++) {
            Vec3d d = (k == 0 ? ax.add(ay) : ax.subtract(ay)).normalize().multiply(len);
            line(c.subtract(d), c.add(d), 0.16 * scale, color, 0.35f * fade);
            line(c.subtract(d), c.add(d), 0.045 * scale, Ui.mix(color2, 0xFFFFFF, 0.5f), fade);
        }
        orb(c, 0.35 * scale, color, 0.5f * fade);
    }

    /** Blitz: gezackter Strahl quer durch die Hitbox mit hellem Kern */
    private void critBolt(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2, long seed) {
        Random rnd = new Random(seed);
        Vec3d start = c.add(ax.multiply(-0.3 * scale)).add(ay.multiply(0.65 * scale)), previous = start;
        float flash = (float) (p < 0.3 ? 1 : (1 - p) / 0.7);
        for (int i = 1; i <= 7; i++) {
            double u = i / 7.0;
            Vec3d point = start.add(ax.multiply((0.6 * u + (rnd.nextDouble() - 0.5) * 0.3) * scale)).add(ay.multiply(-1.3 * u * scale));
            line(previous, point, 0.14 * scale, color, 0.35f * flash);
            line(previous, point, 0.04 * scale, Ui.mix(color2, 0xFFFFFF, 0.6f), flash);
            previous = point;
        }
    }

    /** Splitter: helle Dreiecke fliegen auseinander und drehen sich */
    private void critShards(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2, long seed) {
        Random rnd = new Random(seed);
        for (int i = 0; i < 9; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = (0.15 + p * (0.6 + rnd.nextDouble() * 0.5)) * scale, spin = a + p * 6, s = 0.12 * scale * (1 - p * 0.5);
            Vec3d at = c.add(ax.multiply(Math.cos(a) * d)).add(ay.multiply(Math.sin(a) * d));
            Vec3d[] k = new Vec3d[3];
            for (int j = 0; j < 3; j++) k[j] = at.add(ax.multiply(Math.cos(spin + j * 2.094) * s * (j == 0 ? 1.8 : 1))).add(ay.multiply(Math.sin(spin + j * 2.094) * s * (j == 0 ? 1.8 : 1)));
            quad(k[0], k[1], k[2], k[2], i % 2 == 0 ? color : color2, 0.7f * fade, 0.4f * fade);
        }
    }

    /** Lichtreflex: heller Kern, lange waagerechte Linse und Ringe wie bei einer Kamera */
    private void critFlare(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double grow = Math.min(1, p * 4);
        line(c.subtract(ax.multiply(1.1 * scale * grow)), c.add(ax.multiply(1.1 * scale * grow)), 0.06 * scale, Ui.mix(color2, 0xFFFFFF, 0.5f), fade);
        line(c.subtract(ay.multiply(0.4 * scale * grow)), c.add(ay.multiply(0.4 * scale * grow)), 0.04 * scale, color2, 0.8f * fade);
        orb(c, 0.7 * scale, color, 0.35f * fade);
        orb(c, 0.22 * scale, 0xFFFFFF, fade);
        for (int k = 1; k <= 3; k++) orb(c.add(ax.multiply(k * 0.35 * scale)).add(ay.multiply(-k * 0.12 * scale)), 0.08 * scale * k, color, 0.25f * fade);
    }

    /** Spirale: ein Lichtfaden dreht sich von außen nach innen und verglüht */
    private void critSpiral(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        Vec3d previous = null;
        int parts = 40;
        for (int i = 0; i <= parts; i++) {
            double u = i / (double) parts;
            if (u > Math.min(1, p * 3)) break;
            double a = u * Math.PI * 4 + p * 3, r = (0.7 - 0.6 * u) * scale;
            Vec3d point = c.add(ax.multiply(Math.cos(a) * r)).add(ay.multiply(Math.sin(a) * r));
            if (previous != null) line(previous, point, 0.04 * scale, Ui.mix(color, color2, (float) u), fade);
            previous = point;
        }
        orb(c, 0.25 * scale, 0xFFFFFF, 0.8f * fade);
    }

    /** Comic: gezackter Stern wie eine Sprechblase „POW“, springt auf und wackelt */
    private void critComic(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double r = 0.5 * scale * easeOutBack(Math.min(1, p * 3.5)), wobble = Math.sin(p * 30) * 0.06 * (1 - p);
        Vec3d[] rim = new Vec3d[17];
        for (int i = 0; i <= 16; i++) {
            double a = Math.PI * 2 * i / 16 + wobble, k = (i % 2 == 0 ? 1 : 0.62) * r;
            rim[i] = c.add(ax.multiply(Math.cos(a) * k)).add(ay.multiply(Math.sin(a) * k));
        }
        for (int i = 0; i < 16; i++) {
            quad(c, c, rim[i + 1], rim[i], color, fade, fade);
            line(rim[i], rim[i + 1], 0.03 * scale, 0x111111, fade);
        }
        // innerer Stern in der zweiten Farbe
        for (int i = 0; i < 16; i++) {
            Vec3d a = c.add(rim[i].subtract(c).multiply(0.55)), b = c.add(rim[i + 1].subtract(c).multiply(0.55));
            quad(c, c, b, a, color2, fade, fade);
        }
    }

    /** Ring, der aufgeht, mit acht Strahlen und hellem Kern */
    private void burst(Vec3d c, Vec3d ax, Vec3d ay, double p, float fade, double scale, int color, int color2) {
        double r = 0.25 * scale + 0.5 * scale * (1 - Math.pow(1 - p, 3));
        for (int i = 0; i < 32; i++) {
            double a = Math.PI * 2 * i / 32, b = Math.PI * 2 * (i + 1) / 32;
            line(c.add(ax.multiply(Math.cos(a) * r)).add(ay.multiply(Math.sin(a) * r)), c.add(ax.multiply(Math.cos(b) * r)).add(ay.multiply(Math.sin(b) * r)), 0.03 * scale, color, fade);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + 0.2;
            Vec3d d = ax.multiply(Math.cos(a)).add(ay.multiply(Math.sin(a)));
            line(c.add(d.multiply(r * 0.35)), c.add(d.multiply(r * 0.9)), 0.035 * scale, i % 2 == 0 ? color : color2, fade);
        }
        orb(c, 0.3 * scale * (1 - p * 0.5), color2, 0.8f * fade);
    }

    /* ---------- Vorschau im Modulmenü ---------- */

    /**
     * Welt-Cosmetics des eigenen Spielers (Aura, Hut, Kopfhörer-Funken) für die Vorschau, die sonst nur in der Welt erscheinen:
     * einmal je Bild als Vierecke aufnehmen (previewQuads), gesehen aus der Blickrichtung der Vorschau. Je Ecke 7 Werte: x nach rechts,
     * y nach oben (Blöcke ab den Füßen), Tiefe (positiv = hinter dem Spieler), rgb, alpha, u, v. Nichts wird in die Welt gezeichnet.
     */
    /** Flugvorschau: Dauer einer Runde und Zündung der Rakete (Sekunden) */
    static final double FLIGHT = 7.6, LAUNCH = 0.8;

    /** Stand des Vorschau-Flugs relativ zur Kamera, die weich folgt: voraus und hoch (Blöcke), Steigwinkel, Tempo; dazu der Weg der Mitte */
    record Flight(double ahead, double up, double lift, double speed, double camAhead, double camUp, List<double[]> path) {}

    /** Rakete zünden, steil steigen, dann in den Geradeausflug kippen; aus der Zeit allein berechnet, darum immer derselbe Weg */
    static Flight flightAt(double t) {
        double ahead = 0, up = 0, camAhead = 0, camUp = 0, lift = Math.PI / 2, speed = 0, next = 0, way = 0, dt = 1 / 120.0;
        List<double[]> path = new ArrayList<>();
        for (int i = 0; i * dt <= t; i++) {
            double s = i * dt - LAUNCH;
            lift = Math.PI / 2 - Math.toRadians(8) * smooth(Math.min(1, Math.max(0, s / 0.4))) - Math.toRadians(82) * smooth(Math.min(1, Math.max(0, (s - 1.3) / 1.3)));
            speed = 11 * smooth(Math.min(1, Math.max(0, s / 0.35))) - 3 * smooth(Math.min(1, Math.max(0, (s - 1.6) / 1.2)));
            ahead += Math.cos(lift) * speed * dt;
            up += Math.sin(lift) * speed * dt;
            way += speed * dt;
            if (speed > 0 && way >= next) {
                path.add(new double[] {ahead, up});
                next += 0.2;
            }
            camAhead += (ahead - camAhead) * (1 - Math.exp(-dt / 0.09));
            camUp += (up - camUp) * (1 - Math.exp(-dt / 0.09));
        }
        return new Flight(ahead, up, lift, speed, camAhead, camUp, path);
    }

    /** Spuren der Flügelspitzen, Raketenfeuer und vorbeiziehende Lichtstriche; feet = Ursprung des Wegs, kein Boden */
    private void previewFlight(MinecraftClient client, Vec3d feet, double t) {
        double yaw = Math.toRadians(client.player.getYaw());
        Vec3d ahead = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw)), top = new Vec3d(0, 1, 0);
        Flight f = flightAt(t);
        Vec3d body = feet.add(ahead.multiply(f.ahead())).add(0, f.up(), 0), camera = feet.add(ahead.multiply(f.camAhead())).add(0, f.camUp(), 0);
        Vec3d axis = ahead.multiply(Math.cos(f.lift())).add(top.multiply(Math.sin(f.lift())));
        double time = System.currentTimeMillis() % 1_000_000L / 1000.0;
        // Striche in einem mitlaufenden Kasten: ohne Boden zeigen nur sie das Tempo
        Random seed = new Random(11);
        double box = 9;
        for (int i = 0; i < 46; i++) {
            double x = Math.floorMod(Math.round((seed.nextDouble() * box - f.camAhead()) * 1000), Math.round(box * 1000)) / 1000.0 - box / 2;
            double y = Math.floorMod(Math.round((seed.nextDouble() * box - f.camUp()) * 1000), Math.round(box * 1000)) / 1000.0 - box / 2;
            double z = (seed.nextDouble() - 0.5) * 6;
            float edge = (float) Math.min(1, (box / 2 - Math.max(Math.abs(x), Math.abs(y))) / 1.2) * (0.12f + 0.3f * seed.nextFloat());
            Vec3d p = camera.add(ahead.multiply(x)).add(0, y, 0).add(side.multiply(z));
            line(p, p.subtract(axis.multiply(0.03 + f.speed() * 0.05)), 0.014, 0xFFFFFF, edge);
        }
        if (settings.on("flighttrails.elytra") && f.path().size() > 1) {
            String wings = settings.get("flighttrails.elytrastyle"), style = wings.equals("fxsame") ? settings.get("flighttrails.style") : wings;
            int from = Math.max(0, f.path().size() - Math.round(settings.number("flighttrails.length")));
            double span = 0.45 + 0.5 * wingSpread(f.lift());
            for (int s = -1; s <= 1; s += 2) {
                Vec3d tip = side.multiply(s * span).subtract(axis.multiply(0.15));
                java.util.ArrayDeque<Vec3d> points = new java.util.ArrayDeque<>();
                for (int i = from; i < f.path().size(); i++) points.addLast(feet.add(ahead.multiply(f.path().get(i)[0])).add(0, f.path().get(i)[1], 0).add(tip));
                points.addLast(body.add(tip));
                flight(style, points, settings.color("flighttrails.color"), settings.color("flighttrails.color2"), s);
            }
        }
        double burn = t - LAUNCH;
        if (burn < 0 || burn > 1.7) return;
        float power = (float) Math.min(1, (1.7 - burn) / 0.4);
        Vec3d tail = body.subtract(axis.multiply(0.95));
        for (int i = 0; i < 22; i++) { // Funken der Rakete: nach hinten, kühlen von Weiß nach Orange ab
            double age = (time * 3.2 + i / 22.0) % 1, wide = 0.1 + age * 0.35, a = i * 2.4;
            Vec3d p = tail.subtract(axis.multiply(age * 1.5)).add(side.multiply(Math.cos(a) * wide)).add(ahead.crossProduct(side).multiply(Math.sin(a) * wide));
            orb(p, 0.13 * (1 - age * 0.6), Ui.mix(0xFFF6E0, 0xFF9A3D, (float) age), power * (float) (1 - age) * 0.9f);
        }
        orb(tail, 0.45, 0xFFD9A0, 0.5f * power);
    }

    /** Flügel: beim Steigen angelegt (0), im Geradeausflug ganz offen (1) */
    static double wingSpread(double lift) {
        return smooth(Math.min(1, Math.max(0, 1 - lift / (Math.PI / 2 * 0.85))));
    }

    /** Effekte, die in der Vorschau in einer Schleife an der Figur ablaufen, mit der Länge einer Runde (ms); 0 = Dauer-Effekt, -1 = keine Vorschau */
    long stageLoop(String id) {
        return switch (id) {
            case "hiteffect" -> settings.get("hiteffect.mode").equals("shader") ? -1 : 1700;
            case "critfx" -> 1300;
            case "killfx" -> 1200 + killLife(settings.get("killfx.style"));
            case "jump" -> 500 + Math.max(700, jumpLife());
            case "particles" -> 500 + Math.round(settings.number("particles.life"));
            case "totempop" -> 2700;
            case "targetfx", "trails", "hitboxes", "hitrange", "healthbar", "playerglow", "fireaura", "playerstyle", "stardust" -> 0;
            default -> -1;
        };
    }

    private final List<Spark> stageSparks = new ArrayList<>();
    private long stageBorn;

    /** Echte Ereignisse kurz beiseitelegen, das der Vorschau zeichnen, danach zurücklegen */
    private static <T> void staged(java.util.Collection<T> live, java.util.Collection<T> stage, Runnable draw) {
        List<T> keep = new ArrayList<>(live);
        live.clear();
        live.addAll(stage);
        try {
            draw.run();
        } finally {
            live.clear();
            live.addAll(keep);
        }
    }

    private void stage(MinecraftClient client, String id, Vec3d feet, float tickDelta, long now, long born) {
        var player = client.player;
        double height = player.getHeight();
        switch (id) {
            case "hiteffect" -> staged(hitFx, List.of(new HitFx(player, feet.add(0, height * 0.55, 0), born, false,
                settings.color(settings.get("hiteffect.colormode").equals("accent") ? Catalog.ACCENT.key() : "hiteffect.color"))), () -> hitEffects(now));
            case "critfx" -> staged(crits, List.of(new Crit(player, feet.add(0, height / 2, 0), born, 0.2)), () -> crits(now, tickDelta));
            case "killfx" -> staged(kills, List.of(new Kill(feet, height, player.getWidth(), player.getBodyYaw(), true, born, player)), () -> kills(now));
            case "jump" -> staged(rings, List.of(new Ring(feet, born)), () -> jumpRings(now));
            case "totempop" -> staged(pops, List.of(new Pop(feet, height, born, born, false)), () -> totemPops(now));
            case "particles" -> {
                if (born != stageBorn) staged(sparks, List.of(), () -> {
                    burst(feet.add(0, height * 0.62, 0), Math.round(settings.number("particles.amount") * 1.4f), 1);
                    stageSparks.clear();
                    for (Spark s : sparks) stageSparks.add(new Spark(s.start, s.velocity, born, s.kind, s.size, s.spin, s.tone));
                });
                stageBorn = born;
                staged(sparks, stageSparks, () -> particles(now));
            }
            case "targetfx" -> target(player, tickDelta, now);
            case "hitrange" -> rangeRing(player, feet, "hrown");
            case "healthbar" -> healthBar(player, tickDelta, settings.color("healthbar.color"));
            case "hitboxes" -> {
                List<Entity> keep = near;
                near = List.of(player);
                try {
                    hitboxes(client, tickDelta, now);
                } finally {
                    near = keep;
                }
            }
            case "trails" -> { // gerader Weg hinter der Figur, der im Lauftempo wegzieht
                double yaw = Math.toRadians(player.getYaw()), odometer = trailOdometer;
                Vec3d behind = new Vec3d(Math.sin(yaw), 0, -Math.cos(yaw));
                List<Vec3d> way = new ArrayList<>();
                for (int i = 0; i < settings.number("trails.length"); i++) way.add(feet.add(behind.multiply(0.216 * i)));
                trailOdometer = now % 1_000_000L / 1000.0 * 4.3;
                try {
                    staged(trail, way, () -> trails(client, tickDelta));
                } finally {
                    trailOdometer = odometer;
                }
            }
            default -> { }
        }
    }

    /** yaw und tilt = Blickrichtung (Grad); flight = Sekunden im Vorschau-Flug */
    float[] previewQuads(MinecraftClient client, float yaw, float tilt, double flight) {
        if (client.player == null) return new float[0];
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d feet = client.player.getLerpedPos(tickDelta), savedEye = eye, savedRight = right, savedUp = up, savedForward = forward;
        boolean savedGraded = skyGraded;
        double a = Math.toRadians(yaw), p = Math.toRadians(tilt), heading = Math.toRadians(client.player.getYaw());
        forward = new Vec3d(-Math.sin(a) * Math.cos(p), -Math.sin(p), Math.cos(a) * Math.cos(p));
        right = new Vec3d(-Math.cos(a), 0, -Math.sin(a));
        up = new Vec3d(-Math.sin(a) * Math.sin(p), Math.cos(p), Math.cos(a) * Math.sin(p));
        Flight f = flightAt(flight);
        Vec3d centre = feet.add(-Math.sin(heading) * f.camAhead(), f.camUp(), Math.cos(heading) * f.camAhead());
        eye = centre.subtract(forward.multiply(30)); // Kamera weit vor der Figur: Linien und Punkte drehen sich zu ihr
        recording = new float[1 << 12];
        recorded = 0;
        skyGraded = false;
        try {
            previewFlight(client, feet, flight);
            float[] out = java.util.Arrays.copyOf(recording, recorded);
            for (int i = 0; i < recorded; i += 7) {
                double x = recording[i] + eye.x - centre.x, y = recording[i + 1] + eye.y - centre.y, z = recording[i + 2] + eye.z - centre.z;
                out[i] = (float) (x * right.x + z * right.z);
                out[i + 1] = (float) (x * up.x + y * up.y + z * up.z);
                out[i + 2] = (float) (x * forward.x + z * forward.z + y * forward.y);
            }
            return out;
        } finally {
            recording = null;
            eye = savedEye;
            right = savedRight;
            up = savedUp;
            forward = savedForward;
            skyGraded = savedGraded;
        }
    }

    /* ---------- Aura (Cosmetic) ---------- */

    /** Aura um den eigenen Spieler; Sterne und Schnee wie auf der Website (28 Punkte, Maße in Pixeln / 16) */
    private void aura(MinecraftClient client, float tickDelta, long now) {
        Vec3d feet = client.player.getLerpedPos(tickDelta);
        String style = settings.get("aura.style");
        int first = settings.color("aura.color"), second = settings.color("aura.color2");
        double t = (now % 1_000_000L) / 1000.0;
        java.util.Random rnd = new java.util.Random(5);
        switch (style) {
            case "orbit" -> { // drei geneigte Bahnen mit je zwei leuchtenden Kugeln
                for (int ring = 0; ring < 3; ring++) {
                    double tilt = 0.5 + ring * 0.35, spin = t * (0.9 + ring * 0.3) + ring * 2.1, r = 0.75 + ring * 0.08;
                    Vec3d centre = feet.add(0, 0.95, 0);
                    Vec3d previous = null;
                    for (int i = 0; i <= 40; i++) {
                        double a = Math.PI * 2 * i / 40 + ring;
                        Vec3d at = centre.add(Math.cos(a) * r, Math.sin(a) * r * Math.sin(tilt) * 0.5, Math.sin(a) * r * Math.cos(tilt));
                        if (previous != null) line(previous, at, 0.012, ring % 2 == 0 ? first : second, 0.35f);
                        previous = at;
                    }
                    for (int k = 0; k < 2; k++) {
                        double a = spin + Math.PI * k;
                        Vec3d at = centre.add(Math.cos(a) * r, Math.sin(a) * r * Math.sin(tilt) * 0.5, Math.sin(a) * r * Math.cos(tilt));
                        orb(at, 0.12, ring % 2 == 0 ? first : second, 0.7f);
                    }
                }
            }
            case "embers" -> { // Glut steigt auf, flackert und verglüht
                for (int i = 0; i < 26; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 0.35 + rnd.nextDouble() * 0.45, speed = 0.5 + rnd.nextDouble() * 0.6;
                    double life = (t * speed + rnd.nextDouble()) % 1;
                    Vec3d at = feet.add(Math.sin(a + life * 2) * r, life * 2.2, Math.cos(a + life * 2) * r);
                    float glow = (float) ((1 - life) * (0.6 + 0.4 * Math.sin(t * 12 + i)));
                    orb(at, 0.05 + 0.04 * (1 - life), Ui.mix(second, first, (float) life), glow);
                }
            }
            case "runes" -> { // Kreis mit Zeichen am Boden, langsam drehend, dazu ein zweiter gegenläufig
                Vec3d ground = feet.add(0, 0.04, 0);
                circle(ground, 0.95, 0.02, first, 0.8f);
                circle(ground, 0.75, 0.012, second, 0.6f);
                for (int i = 0; i < 12; i++) {
                    double a = t * 0.4 + Math.PI * 2 * i / 12;
                    Vec3d at = ground.add(Math.cos(a) * 0.85, 0, Math.sin(a) * 0.85), dir = new Vec3d(Math.cos(a), 0, Math.sin(a)), side = new Vec3d(-dir.z, 0, dir.x);
                    float pulse = 0.5f + 0.5f * (float) Math.sin(t * 3 + i);
                    line(at.subtract(dir.multiply(0.06)), at.add(dir.multiply(0.06)), 0.015, first, pulse);
                    line(at.add(side.multiply(0.05)), at.add(dir.multiply(0.06)), 0.015, first, pulse);
                }
                for (int i = 0; i < 3; i++) {
                    double a = -t * 0.7 + Math.PI * 2 * i / 3, b = a + Math.PI * 2 / 3;
                    line(ground.add(Math.cos(a) * 0.75, 0, Math.sin(a) * 0.75), ground.add(Math.cos(b) * 0.75, 0, Math.sin(b) * 0.75), 0.012, second, 0.7f);
                }
            }
            case "hearts" -> { // kleine Herzen steigen auf und wiegen sich
                for (int i = 0; i < 10; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 0.5 + rnd.nextDouble() * 0.35, life = (t * 0.35 + rnd.nextDouble()) % 1;
                    Vec3d at = feet.add(Math.sin(a) * r + Math.sin(t * 2 + i) * 0.08, 0.3 + life * 2, Math.cos(a) * r);
                    heart(at, 0.09 * Math.sin(Math.PI * life), i % 2 == 0 ? first : second, (float) Math.sin(Math.PI * life));
                }
            }
            case "galaxy" -> { // Spiralarme aus Punkten um die Hüfte
                Vec3d centre = feet.add(0, 0.85, 0);
                for (int arm = 0; arm < 3; arm++) {
                    for (int i = 0; i < 14; i++) {
                        double d = i / 14.0, a = t * 0.8 + arm * Math.PI * 2 / 3 + d * 3.2, r = 0.25 + d * 0.75;
                        orb(centre.add(Math.cos(a) * r, Math.sin(d * 6 + t) * 0.05, Math.sin(a) * r), 0.06 * (1 - d * 0.6), Ui.mix(first, second, (float) d), 0.7f * (float) (1 - d * 0.7));
                    }
                }
                orb(centre, 0.35, Ui.mix(first, 0xFFFFFF, 0.5f), 0.12f);
            }
            case "petals" -> { // Blütenblätter trudeln um den Körper herab, kippen dabei hin und her
                for (int i = 0; i < 16; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2 + t * 0.4, r = 0.55 + rnd.nextDouble() * 0.3, life = (t * (0.2 + rnd.nextDouble() * 0.1) + rnd.nextDouble()) % 1;
                    Vec3d at = feet.add(Math.cos(a) * r, 2.2 - life * 2.2, Math.sin(a) * r);
                    double tilt = Math.sin(t * 3 + i) * 0.6, size = 0.07;
                    Vec3d along = right.multiply(Math.cos(tilt) * size).add(up.multiply(Math.sin(tilt) * size * 0.5));
                    float alpha = (float) Math.min(1, Math.min(life * 6, (1 - life) * 4));
                    quad(at.subtract(along), at.add(up.multiply(size * 0.6)), at.add(along), at.subtract(up.multiply(size * 0.6)), i % 2 == 0 ? first : second, 0.8f * alpha, 0.8f * alpha);
                }
            }
            case "lightning" -> { // kurze Blitze springen vom Körper weg, jeder neu verzweigt
                Vec3d centre = feet.add(0, 1, 0);
                long beat = (long) (t * 7);
                java.util.Random bolt = new java.util.Random(beat);
                for (int i = 0; i < 3; i++) {
                    double a = bolt.nextDouble() * Math.PI * 2, height = bolt.nextDouble() * 1.2 - 0.6;
                    Vec3d from = centre.add(Math.cos(a) * 0.35, height, Math.sin(a) * 0.35);
                    float alpha = (float) (1 - (t * 7 - beat)); // jeder Blitz verblasst bis zum nächsten
                    for (int k = 0; k < 4; k++) {
                        Vec3d to = from.add(Math.cos(a) * 0.18 + (bolt.nextDouble() - 0.5) * 0.15, (bolt.nextDouble() - 0.5) * 0.3, Math.sin(a) * 0.18 + (bolt.nextDouble() - 0.5) * 0.15);
                        line(from, to, 0.02, 0xFFFFFF, alpha);
                        line(from, to, 0.09, i % 2 == 0 ? first : second, 0.35f * alpha);
                        from = to;
                    }
                }
            }
            case "rings" -> { // drei Lichtringe gleiten am Körper auf und ab
                for (int i = 0; i < 3; i++) {
                    double h = 0.1 + 1.7 * (0.5 + 0.5 * Math.sin(t * 1.2 + i * 2.1)), r = 0.55 + 0.08 * Math.sin(t * 2 + i);
                    Vec3d centre = feet.add(0, h, 0), previous = null;
                    for (int k = 0; k <= 36; k++) {
                        double ang = Math.PI * 2 * k / 36 + t * (i % 2 == 0 ? 1 : -1);
                        Vec3d at = centre.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
                        if (previous != null) line(previous, at, 0.025, i == 1 ? second : first, 0.75f);
                        previous = at;
                    }
                }
            }
            case "aetheris" -> { // das Aetheris-Zeichen: vierzackiger Stern mit Stern darin, schwebt über dem Kopf und dreht sich
                Vec3d head = feet.add(0, client.player.getHeight() + 0.55 + Math.sin(t * 1.6) * 0.06, 0);
                double spin = t * 0.9, size = 0.34;
                orb(head, size * 1.3, first, 0.16f);
                star(head, size, spin, first, 0.95f);
                star(head, size * 0.58, spin, 0x0E0F14, 0.85f); // Aussparung
                star(head, size * 0.34, spin, second, 1f);
                for (int i = 0; i < 4; i++) { // kleine Funken kreisen darum
                    double a = -t * 1.4 + i * Math.PI / 2;
                    star(head.add(Math.cos(a) * 0.55, Math.sin(t * 2 + i) * 0.08, Math.sin(a) * 0.55), 0.06, -spin * 2, second, 0.8f);
                }
            }
            case "starcrown" -> { // Krone aus kleinen Sternen, die um den Kopf kreisen und funkeln
                Vec3d head = feet.add(0, client.player.getHeight() + 0.12, 0);
                for (int i = 0; i < 8; i++) {
                    double a = t * 0.8 + i * Math.PI / 4;
                    float twinkle = 0.55f + 0.45f * (float) Math.sin(t * 4 + i * 1.7);
                    star(head.add(Math.cos(a) * 0.42, Math.sin(a * 2 + t) * 0.04, Math.sin(a) * 0.42), 0.075 + 0.02 * twinkle, t * 2 + i, i % 2 == 0 ? first : second, twinkle);
                }
                circle(head, 0.42, 0.008, first, 0.3f);
            }
            case "comets" -> { // drei Kometen ziehen Schweife um den Körper
                Vec3d centre = feet.add(0, 1.0, 0);
                for (int c = 0; c < 3; c++) {
                    double tilt = c * 0.9, speed = 1.3 + c * 0.25;
                    Vec3d previous = null;
                    for (int k = 0; k < 14; k++) {
                        double a = t * speed + c * 2.1 - k * 0.09, r = 0.75;
                        Vec3d at = centre.add(Math.cos(a) * r, Math.sin(a + tilt) * 0.45, Math.sin(a) * r * Math.cos(tilt * 0.5));
                        float fade = 1 - k / 14f;
                        if (previous != null) line(previous, at, 0.03 * fade, c % 2 == 0 ? first : second, 0.7f * fade);
                        if (k == 0) {
                            orb(at, 0.09, 0xFFFFFF, 0.9f);
                            orb(at, 0.2, c % 2 == 0 ? first : second, 0.35f);
                        }
                        previous = at;
                    }
                }
            }
            case "constellation" -> { // Sternbild: helle Punkte um den Körper, verbunden durch feine Linien, die ein- und ausblenden
                Vec3d[] points = new Vec3d[9];
                for (int i = 0; i < points.length; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2 + t * 0.15, r = 0.6 + rnd.nextDouble() * 0.35, h = 0.2 + rnd.nextDouble() * 1.9;
                    points[i] = feet.add(Math.cos(a) * r, h + Math.sin(t + i) * 0.05, Math.sin(a) * r);
                }
                for (int i = 0; i < points.length; i++) {
                    float twinkle = 0.5f + 0.5f * (float) Math.sin(t * 3 + i * 2.3);
                    star(points[i], 0.05 + 0.03 * twinkle, 0, i % 3 == 0 ? second : first, 0.6f + 0.4f * twinkle);
                    if (i > 0) line(points[i - 1], points[i], 0.008, first, 0.25f + 0.25f * (float) Math.sin(t * 1.5 + i));
                }
            }
            case "halolight" -> { // Lichtkranz über dem Kopf, pulsiert; feine Strahlen fallen nach unten
                Vec3d head = feet.add(0, client.player.getHeight() + 0.28 + Math.sin(t * 1.8) * 0.03, 0);
                float pulse = 0.75f + 0.25f * (float) Math.sin(t * 2.4);
                circle(head, 0.3, 0.05, first, 0.25f * pulse);
                circle(head, 0.3, 0.018, Ui.mix(first, 0xFFFFFF, 0.6f), 0.95f);
                for (int i = 0; i < 12; i++) {
                    double a = t * 0.5 + i * Math.PI / 6;
                    Vec3d from = head.add(Math.cos(a) * 0.3, 0, Math.sin(a) * 0.3);
                    float ray = 0.15f + 0.15f * (float) Math.sin(t * 3 + i * 1.3);
                    line(from, from.add(Math.cos(a) * 0.25, -0.9, Math.sin(a) * 0.25), 0.012, second, ray);
                }
            }
            case "vortex" -> { // Wirbelsturm aus Funken: Spirale steigt um den Körper, oben weiter
                for (int i = 0; i < 46; i++) {
                    double life = (t * 0.45 + i / 46.0) % 1, a = life * Math.PI * 7 + t * 2.2 + (i % 2) * Math.PI, r = 0.3 + life * 0.6;
                    Vec3d at = feet.add(Math.cos(a) * r, life * 2.3, Math.sin(a) * r);
                    float alpha = (float) Math.sin(Math.PI * life);
                    orb(at, 0.045 + life * 0.03, Ui.mix(first, second, (float) life), 0.85f * alpha);
                }
            }
            case "wisps" -> { // Seelenlichter: weiche Kugeln schweben um dich und ziehen einen kurzen Schweif
                for (int w = 0; w < 5; w++) {
                    Vec3d previous = null;
                    for (int k = 0; k < 10; k++) {
                        double tt = t * 0.7 - k * 0.06 + w * 1.3, a = tt * (0.8 + w * 0.13) + w * 1.25;
                        Vec3d at = feet.add(Math.cos(a) * (0.7 + 0.15 * Math.sin(tt * 1.7)), 0.6 + 0.9 * (0.5 + 0.5 * Math.sin(tt * 0.9 + w)), Math.sin(a) * (0.7 + 0.15 * Math.sin(tt * 1.7)));
                        float fade = 1 - k / 10f;
                        int tone = w % 2 == 0 ? first : second;
                        if (k == 0) { orb(at, 0.16, tone, 0.3f); orb(at, 0.05, 0xFFFFFF, 0.9f); }
                        else if (previous != null) line(previous, at, 0.035 * fade, tone, 0.45f * fade);
                        previous = at;
                    }
                }
            }
            case "feathers" -> { // helle Federn schweben vom Rücken herab und schaukeln dabei
                for (int i = 0; i < 12; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 0.4 + rnd.nextDouble() * 0.5, life = (t * (0.16 + rnd.nextDouble() * 0.08) + rnd.nextDouble()) % 1;
                    double sway = Math.sin(t * 2.2 + i) * 0.18;
                    Vec3d at = feet.add(Math.cos(a) * r + sway, 2.3 - life * 2.3, Math.sin(a) * r);
                    Vec3d along = right.multiply(Math.cos(sway * 3) * 0.11).add(up.multiply(Math.sin(sway * 3) * 0.11));
                    float alpha = (float) Math.min(1, Math.min(life * 5, (1 - life) * 4));
                    line(at.subtract(along), at.add(along), 0.045, i % 3 == 0 ? second : first, 0.8f * alpha); // Fahne
                    line(at.subtract(along.multiply(1.25)), at.add(along), 0.008, 0xFFFFFF, 0.9f * alpha); // Kiel
                }
            }
            case "pulse" -> { // Energiewellen laufen vom Boden nach außen, darüber ein ruhiger Kern
                Vec3d ground = feet.add(0, 0.05, 0);
                for (int i = 0; i < 3; i++) {
                    double life = (t * 0.6 + i / 3.0) % 1;
                    circle(ground, 0.2 + life * 1.4, 0.03 * (1 - life) + 0.008, i % 2 == 0 ? first : second, (float) (1 - life) * 0.85f);
                }
                orb(feet.add(0, 0.9, 0), 0.55, first, 0.06f + 0.04f * (float) Math.sin(t * 2.4));
            }
            case "bubbles" -> { // Blasen steigen auf, schwanken, zerplatzen oben
                for (int i = 0; i < 18; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 0.4 + rnd.nextDouble() * 0.45, life = (t * (0.25 + rnd.nextDouble() * 0.2) + rnd.nextDouble()) % 1;
                    Vec3d at = feet.add(Math.sin(a) * r + Math.sin(t * 3 + i) * 0.06, life * 2.3, Math.cos(a) * r);
                    double size = 0.05 + rnd.nextDouble() * 0.06;
                    float alpha = (float) Math.min(1, (1 - life) * 4);
                    ring(at, size, i % 2 == 0 ? first : second, 0.8f * alpha);
                    orb(at.add(up.multiply(size * 0.4)).add(right.multiply(size * 0.3)), size * 0.3, 0xFFFFFF, 0.6f * alpha);
                }
            }
            default -> {
                boolean snow = style.equals("snow");
                for (int i = 0; i < 28; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2 + t * 0.12, r = (10 + rnd.nextDouble() * 9) / 16, y = rnd.nextDouble() * 36, fall = 2 + rnd.nextDouble() * 3;
                    if (snow) {
                        double height = (36 - ((36 - y + t * fall) % 36)) / 16;
                        orb(feet.add(Math.sin(a) * r, height, Math.cos(a) * r), 0.045, 0xD8ECFF, 0.9f);
                    } else {
                        double size = Math.max(0, Math.sin(t * 1.6 + i)) * 0.12;
                        if (size < 0.01) continue;
                        int color = i % 2 == 1 ? first : second;
                        Vec3d at = feet.add(Math.sin(a) * r, y / 16, Math.cos(a) * r);
                        line(at.subtract(right.multiply(size)), at.add(right.multiply(size)), 0.02, color, 1f);
                        line(at.subtract(up.multiply(size)), at.add(up.multiply(size)), 0.02, color, 1f);
                        orb(at, size * 0.6, color, 0.5f);
                    }
                }
            }
        }
    }

    /** Herz zur Kamera gedreht (Herzkurve, 20 Stücke) */
    private void heart(Vec3d at, double size, int color, float alpha) {
        if (size < 0.005) return;
        Vec3d previous = null;
        for (int i = 0; i <= 20; i++) {
            double a = Math.PI * 2 * i / 20, x = 16 * Math.pow(Math.sin(a), 3) / 16, y = (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a)) / 16;
            Vec3d point = at.add(right.multiply(x * size)).add(up.multiply(y * size));
            if (previous != null) {
                quad(at, at, point, previous, color, 0.45f * alpha, 0.45f * alpha);
                line(previous, point, size * 0.18, Ui.mix(color, 0xFFFFFF, 0.3f), alpha);
            }
            previous = point;
        }
    }

    /** Kreis zur Kamera gedreht */
    /** Vierzackiger Stern zur Kamera gedreht: vier Spitzen, jede als schmales Viereck von der Mitte aus */
    private void star(Vec3d at, double size, double spin, int color, float alpha) {
        for (int k = 0; k < 4; k++) {
            double a = spin + k * Math.PI / 2;
            Vec3d tip = right.multiply(Math.cos(a) * size).add(up.multiply(Math.sin(a) * size));
            Vec3d sideA = right.multiply(Math.cos(a + Math.PI / 4) * size * 0.3).add(up.multiply(Math.sin(a + Math.PI / 4) * size * 0.3));
            Vec3d sideB = right.multiply(Math.cos(a - Math.PI / 4) * size * 0.3).add(up.multiply(Math.sin(a - Math.PI / 4) * size * 0.3));
            quad(at, at.add(sideA), at.add(tip), at.add(sideB), color, alpha, alpha);
        }
    }

    private void ring(Vec3d at, double r, int color, float alpha) {
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16, b = Math.PI * 2 * (i + 1) / 16;
            line(at.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r)), at.add(right.multiply(Math.cos(b) * r)).add(up.multiply(Math.sin(b) * r)), 0.01, color, alpha);
        }
    }

    /* ---------- Totem-Pop ---------- */

    /**
     * Weitere Totem-Stile: halo (Heiligenschein steigt auf und weitet sich), shards (goldene Splitter fliegen weg und fallen),
     * spiral (zwei Lichtfäden winden sich nach oben), stars (Sternenregen um die Figur), wings (zwei Lichtflügel schlagen einmal)
     */
    private void popStyle(String style, Pop pop, double age, double t, float fade, Vec3d centre, int gold, int green, boolean own) {
        java.util.Random r = new java.util.Random(pop.born);
        switch (style) {
            case "halo" -> {
                double y = pop.base.y + pop.height + age * 1.2, rad = 0.35 + age * 0.9;
                Vec3d c = new Vec3d(pop.base.x, y, pop.base.z), prev = null;
                for (int i = 0; i <= 48; i++) {
                    double a = Math.PI * 2 * i / 48;
                    Vec3d at = c.add(Math.cos(a) * rad, 0, Math.sin(a) * rad);
                    if (prev != null) line(prev, at, 0.05, i % 2 == 0 ? gold : green, 0.9f * fade);
                    prev = at;
                }
                if (!own) orb(c, rad * 1.4, gold, 0.18f * fade);
            }
            case "shards" -> {
                for (int i = 0; i < 26; i++) {
                    Vec3d dir = new Vec3d(r.nextDouble() - 0.5, r.nextDouble() * 0.8, r.nextDouble() - 0.5).normalize();
                    double speed = 2.2 + r.nextDouble() * 2;
                    Vec3d at = centre.add(dir.multiply(speed * age)).add(0, -4.9 * age * age * 0.6, 0);
                    double s = 0.08 * (1 - t);
                    quad(at.add(up.multiply(s)), at.add(right.multiply(s * 0.6)), at.subtract(up.multiply(s)), at.subtract(right.multiply(s * 0.6)), i % 3 == 0 ? green : gold, 0.95f * fade, 0.6f * fade);
                }
            }
            case "spiral" -> {
                for (int strand = 0; strand < 2; strand++) {
                    Vec3d prev = null;
                    for (int i = 0; i <= 40; i++) {
                        double k = i / 40.0, a = k * Math.PI * 5 + strand * Math.PI + age * 6, rad = 0.7 * (1 - k * 0.5);
                        Vec3d at = pop.base.add(Math.cos(a) * rad, k * pop.height * 1.6 * Math.min(1, age * 2.5), Math.sin(a) * rad);
                        if (prev != null) line(prev, at, 0.04, strand == 0 ? gold : green, (float) (0.9 * fade * (1 - k * 0.5)));
                        prev = at;
                    }
                }
            }
            case "stars" -> {
                for (int i = 0; i < 22; i++) {
                    double a = r.nextDouble() * Math.PI * 2, rad = 0.5 + r.nextDouble() * 0.8;
                    double y = pop.height * (0.2 + r.nextDouble()) + 1.2 - age * (0.6 + r.nextDouble());
                    Vec3d at = pop.base.add(Math.cos(a) * rad, y, Math.sin(a) * rad);
                    double s = 0.12 * (0.5 + 0.5 * Math.sin(age * 12 + i));
                    line(at.subtract(right.multiply(s)), at.add(right.multiply(s)), 0.02, 0xFFFFFF, fade);
                    line(at.subtract(up.multiply(s)), at.add(up.multiply(s)), 0.02, 0xFFFFFF, fade);
                    orb(at, s * 2, i % 2 == 0 ? gold : green, 0.6f * fade);
                }
            }
            case "tpnova" -> { // Lichtkugel dehnt sich als Schale aus, Strahlen schießen heraus
                double e = 1 - Math.pow(1 - Math.min(1, t * 1.3), 3), rad = 0.3 + e * 2.6;
                float a = (float) Math.pow(1 - Math.min(1, t * 1.3), 1.5);
                if (!own) orb(centre, 1.8 * (1 - t), 0xFFFFFF, a * a);
                for (int k = 0; k < 3; k++) for (int i = 0; i < 48; i++) {
                    double u = Math.PI * 2 * i / 48, v = Math.PI * 2 * (i + 1) / 48, tilt = k * Math.PI / 3 + age * 0.4;
                    line(centre.add(new Vec3d(Math.cos(u) * rad, Math.sin(u) * rad, 0).rotateY((float) tilt)), centre.add(new Vec3d(Math.cos(v) * rad, Math.sin(v) * rad, 0).rotateY((float) tilt)), 0.06 * (1 - t) + 0.01, k == 1 ? green : gold, a);
                }
                for (int i = 0; i < 28; i++) {
                    Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
                    double from = rad * (0.75 + 0.3 * r.nextDouble()), len = 0.7 * (1 - t);
                    line(centre.add(dir.multiply(from)), centre.add(dir.multiply(from + len)), 0.035, i % 3 == 0 ? green : gold, a);
                }
            }
            case "tpphoenix" -> { // Feuervogel: zwei Flammenschwingen steigen aus einem Feuerring auf
                double rise = Math.min(1, age * 1.4), beat = Math.sin(Math.min(1, age * 0.9) * Math.PI * 2) * 0.35;
                Vec3d back = pop.base.add(0, pop.height * 0.7 + rise * 0.9, 0);
                for (int side = -1; side <= 1; side += 2) for (int f = 0; f < 11; f++) {
                    double q = f / 10.0, ang = 1.25 - q * 1.35 + beat, len = (1.0 + 1.1 * Math.sin(Math.PI * (0.25 + q * 0.6))) * rise;
                    Vec3d last = back;
                    for (int k = 1; k <= 7; k++) {
                        double p = k / 7.0, bend = ang - p * p * 0.55 + Math.sin(age * 9 + f + p * 5) * 0.05 * p;
                        Vec3d next = back.add(right.multiply(side * Math.cos(bend) * len * p)).add(0, Math.sin(bend) * len * p, 0);
                        line(last, next, 0.2 * (1 - p * 0.8), gold, 0.3f * fade * (float) (1 - p * 0.5));
                        line(last, next, 0.07 * (1 - p * 0.85), Ui.mix(green, 0xFFFFFF, (float) (0.5 * (1 - p))), 0.9f * fade * (float) (1 - p * 0.6));
                        last = next;
                    }
                }
                if (!own) orb(back, 0.9, gold, 0.35f * fade);
                groundRing(pop.base, 0.4 + age * 1.3, 0.09 * (1 - t), gold, fade);
                for (int i = 0; i < 34; i++) {
                    double a = r.nextDouble() * 6.28, d = r.nextDouble() * 1.5, y = age * (0.8 + r.nextDouble() * 1.8);
                    orb(pop.base.add(Math.cos(a) * d + Math.sin(age * 3 + i) * 0.1, y, Math.sin(a) * d), 0.05 * (1 - t), i % 2 == 0 ? gold : green, fade);
                }
            }
            case "tpgalaxy" -> { // Spiralarme aus Sternen drehen sich um den Spieler und fliegen auseinander
                double open = 0.6 + (1 - Math.pow(1 - Math.min(1, t * 1.2), 3)) * 2.2;
                Vec3d mid = pop.base.add(0, pop.height * 0.5, 0);
                for (int arm = 0; arm < 3; arm++) for (int i = 0; i < 34; i++) {
                    double q = i / 34.0, a = q * 4.2 + arm * Math.PI * 2 / 3 - age * 2.6, d = (0.25 + q) * open, j = r.nextGaussian() * 0.07;
                    Vec3d at = mid.add(Math.cos(a) * d + j, Math.sin(q * 5 + arm) * 0.12 + j, Math.sin(a) * d - j);
                    orb(at, 0.16 * (1.2 - q), arm == 1 ? green : gold, 0.22f * fade);
                    orb(at, 0.035 + 0.03 * r.nextDouble(), 0xFFFFFF, (float) (0.6 + 0.4 * Math.sin(age * 8 + i)) * fade);
                }
                if (!own) orb(mid, 0.8, Ui.mix(gold, 0xFFFFFF, 0.5f), 0.5f * fade);
            }
            case "tpsakura" -> { // Blütensturm: Blätter wirbeln hoch und segeln herab
                for (int i = 0; i < 64; i++) {
                    double a = r.nextDouble() * 6.28 + age * (2.6 - t * 1.6), d = 0.4 + r.nextDouble() * 1.7 * Math.min(1, age * 1.6), top = 0.6 + r.nextDouble() * 2.4;
                    double y = top * Math.sin(Math.min(1, t * (0.8 + r.nextDouble() * 0.4)) * Math.PI) + r.nextDouble() * 0.3;
                    Vec3d at = pop.base.add(Math.cos(a) * d, y, Math.sin(a) * d);
                    if (at.squaredDistanceTo(eye) > 0.8) petal(at, age * 4 + i, 0.09 + r.nextDouble() * 0.05, i % 4 == 0 ? green : gold, fade);
                }
                groundRing(pop.base, 0.3 + age * 1.5, 0.05 * (1 - t), gold, 0.8f * fade);
            }
            case "tpsigil" -> { // Siegel am Boden, eine Säule aus Zeichen steigt auf
                double grown = Math.min(1, age * 3);
                groundSigil(pop.base, 1.5 * grown, age * 0.8, gold, green, fade);
                for (int i = 0; i < 30; i++) {
                    double p = (age * 0.6 + r.nextDouble()) % 1, a = r.nextDouble() * 6.28 + age * 0.6, d = 0.8 + 0.5 * r.nextDouble();
                    rune(pop.base.add(Math.cos(a) * d, p * (pop.height + 1), Math.sin(a) * d), 0.24, i % 2 == 0 ? gold : green, (float) Math.sin(Math.PI * p) * fade, i * 3, 0);
                }
                for (int i = 0; i < 40; i++) {
                    double a = Math.PI * 2 * i / 40, b = Math.PI * 2 * (i + 1) / 40, d = 1.17 * grown;
                    Vec3d p = pop.base.add(Math.cos(a) * d, 0.04, Math.sin(a) * d), q = pop.base.add(Math.cos(b) * d, 0.04, Math.sin(b) * d);
                    quad(p, q, q.add(0, 1.3 * grown, 0), p.add(0, 1.3 * grown, 0), green, 0.28f * fade, 0);
                }
            }
            case "tpfrost" -> { // Eisspitzen brechen im Kreis aus dem Boden
                double grown = 1 - Math.pow(1 - Math.min(1, age * 3.2), 3);
                for (int i = 0; i < 18; i++) {
                    double a = i * Math.PI * 2 / 18 + r.nextDouble() * 0.2, d = 0.75 + r.nextDouble() * 0.7, h = (0.5 + r.nextDouble() * 1.0) * grown * Math.min(1, (1 - t) * 3), s = 0.09 + r.nextDouble() * 0.06;
                    Vec3d dir = new Vec3d(Math.cos(a), 0, Math.sin(a)), foot = pop.base.add(dir.multiply(d)), tip = foot.add(dir.multiply(h * 0.35)).add(0, h, 0);
                    for (int k = 0; k < 4; k++) {
                        double u = k * Math.PI / 2, v = u + Math.PI / 2;
                        Vec3d p = foot.add(Math.cos(u) * s, 0, Math.sin(u) * s), q = foot.add(Math.cos(v) * s, 0, Math.sin(v) * s);
                        quad(p, q, tip, tip, k % 2 == 0 ? gold : Ui.mix(gold, 0xFFFFFF, 0.6f), 0.5f * fade, 0.85f * fade);
                        line(p, tip, 0.014, 0xFFFFFF, 0.8f * fade);
                    }
                }
                groundRing(pop.base, 0.4 + 1.6 * grown, 0.06, green, 0.8f * fade);
                for (int i = 0; i < 20; i++) sparkle(pop.base.add((r.nextDouble() - 0.5) * 3, r.nextDouble() * 2.2 - age * 0.3, (r.nextDouble() - 0.5) * 3), 0.05, 0xFFFFFF, (float) Math.max(0, Math.sin(age * 5 + i)) * fade);
            }
            case "tpglitch" -> { // Pixel lösen sich in Schichten vom Körper, Bildzeilen laufen hoch
                for (int i = 0; i < 90; i++) {
                    double y = r.nextDouble() * pop.height, a = r.nextDouble() * 6.28, start = y / pop.height * 0.5, k = Math.max(0, age - start);
                    double d = 0.35 + k * (0.5 + r.nextDouble()), s = 0.045 + r.nextDouble() * 0.05, snap = Math.floor(k * 9) / 9;
                    Vec3d at = pop.base.add(Math.cos(a) * d, y + snap * (0.5 + r.nextDouble()), Math.sin(a) * d);
                    if (k <= 0) continue;
                    Vec3d x = right.multiply(s), v = up.multiply(s);
                    quad(at.subtract(x).subtract(v), at.add(x).subtract(v), at.add(x).add(v), at.subtract(x).add(v), i % 3 == 0 ? green : i % 7 == 0 ? 0xFFFFFF : gold, 0.95f * fade, 0.95f * fade);
                }
                for (int k = 0; k < 4; k++) {
                    double y = (age * 1.6 + k * 0.25) % 1 * pop.height, half = 0.55;
                    Vec3d c = pop.base.add(right.multiply((r.nextDouble() - 0.5) * 0.2)).add(0, y, 0);
                    line(c.subtract(right.multiply(half)), c.add(right.multiply(half)), 0.035, k % 2 == 0 ? gold : green, 0.8f * fade);
                }
            }
            case "tpsoul" -> { // Seelen steigen als geschwungene Schleier auf
                for (int i = 0; i < 9; i++) {
                    double a = i * Math.PI * 2 / 9 + r.nextDouble(), d = 0.5 + r.nextDouble() * 0.6, speed = 0.9 + r.nextDouble() * 0.8;
                    Vec3d last = null;
                    for (int k = 0; k <= 14; k++) {
                        double q = k / 14.0, y = age * speed * 1.6 - q * 1.3;
                        if (y < 0) break;
                        Vec3d p = pop.base.add(Math.cos(a + y * 0.9) * (d + Math.sin(y * 3 + i) * 0.14), y, Math.sin(a + y * 0.9) * (d + Math.sin(y * 3 + i) * 0.14));
                        if (last == null) {
                            orb(p, 0.24, i % 2 == 0 ? gold : green, 0.55f * fade);
                            orb(p, 0.09, 0xFFFFFF, 0.95f * fade);
                        } else {
                            line(last, p, 0.2 * (1 - q), i % 2 == 0 ? gold : green, 0.22f * fade * (float) (1 - q));
                            line(last, p, 0.055 * (1 - q), Ui.mix(gold, 0xFFFFFF, 0.6f), 0.8f * fade * (float) (1 - q));
                        }
                        last = p;
                    }
                }
                if (!own) orb(centre, 1.1, gold, 0.16f * fade);
            }
            default -> { // wings: zwei gefiederte Lichtflügel schlagen auf und zu
                double flap = Math.sin(Math.min(1, age * 0.75) * Math.PI * 2) * 0.35, open = Math.min(1, age * 2.5);
                Vec3d back = centre.add(0, 0.3, 0);
                for (int side = -1; side <= 1; side += 2) for (int f = 0; f < 10; f++) {
                    double q = f / 9.0, ang = 1.15 - q * 1.7 + flap, len = (1.55 - q * 0.75) * open, wide = 0.13 * (1.2 - q * 0.4);
                    Vec3d dir = right.multiply(side * Math.cos(ang)).add(0, Math.sin(ang), 0), across = right.multiply(-side * Math.sin(ang)).add(0, Math.cos(ang), 0);
                    Vec3d foot = back.add(dir.multiply(0.12)), mid = foot.add(dir.multiply(len * 0.65)), tip = foot.add(dir.multiply(len)).subtract(across.multiply(0.12));
                    int tone = f % 2 == 0 ? gold : Ui.mix(gold, green, 0.6f);
                    quad(foot, foot, mid.add(across.multiply(wide)), mid.subtract(across.multiply(wide)), tone, 0.15f * fade, 0.5f * fade);
                    quad(mid.add(across.multiply(wide)), mid.subtract(across.multiply(wide)), tip, tip, tone, 0.5f * fade, 0.8f * fade);
                    line(foot, tip, 0.018, 0xFFFFFF, 0.75f * fade);
                }
            }
        }
    }

    /** Passender Pop zum Totem-Design: Stil, Farbe, zweite Farbe */
    private static final java.util.Map<String, Object[]> POP_MATCH = java.util.Map.ofEntries(
        java.util.Map.entry("shades", new Object[] {"stars", 0x4FE3FF, 0xFF7AC8}), java.util.Map.entry("mono", new Object[] {"tpnova", 0xFFFFFF, 0xB8BCC8}),
        java.util.Map.entry("neon", new Object[] {"tpglitch", 0x4FE3FF, 0xFF3BD0}), java.util.Map.entry("crystal", new Object[] {"tpfrost", 0xA6E4FF, 0xFFFFFF}),
        java.util.Map.entry("royal", new Object[] {"halo", 0xFFD23F, 0xD81F45}), java.util.Map.entry("ghost", new Object[] {"tpsoul", 0xC9D4FF, 0xFFFFFF}),
        java.util.Map.entry("pixel", new Object[] {"tpglitch", 0xC06CFF, 0x4FE3FF}), java.util.Map.entry("aetheris", new Object[] {"tpsigil", 0xE8F4FB, 0x4DFFB5}),
        java.util.Map.entry("phoenix", new Object[] {"tpphoenix", 0xFF7A2A, 0xFFD98A}), java.util.Map.entry("sakura", new Object[] {"tpsakura", 0xFFB7D0, 0xFFFFFF}),
        java.util.Map.entry("galaxy", new Object[] {"tpgalaxy", 0x8E7BFF, 0x7FE7FF}), java.util.Map.entry("frost", new Object[] {"tpfrost", 0x8FD8FF, 0xFFFFFF}),
        java.util.Map.entry("emerald", new Object[] {"tpnova", 0x35E08A, 0xD8FFE9}), java.util.Map.entry("obsidian", new Object[] {"tpsoul", 0x9B5CFF, 0x3BE0D0}),
        java.util.Map.entry("angel", new Object[] {"wings", 0xFFFFFF, 0xFFE9A8}), java.util.Map.entry("copper", new Object[] {"shards", 0xE0885A, 0x63C6A8}),
        java.util.Map.entry("candy", new Object[] {"tpsakura", 0xFF8FC0, 0x9FF0FF}), java.util.Map.entry("knight", new Object[] {"shards", 0xC7D0DC, 0xE24B4B}));

    private void totemPops(long now) {
        pops.removeIf(p -> now - p.born > 2200);
        for (Pop pop : pops) {
            int gold = pop.crystal ? settings.color("crystalaura.color") : settings.color("totempop.color");
            int green = pop.crystal ? settings.color("crystalaura.color2") : settings.color("totempop.color2");
            double age = (now - pop.born) / 1000.0, t = age / 2.2;
            float fade = (float) Math.min(1, (1 - t) * 2);
            Vec3d centre = pop.base.add(0, pop.height * 0.55, 0);
            boolean own = centre.squaredDistanceTo(eye) < 4; // eigener Pop: nichts direkt vor die Augen
            String style = settings.get("totempop.style");
            if (!pop.crystal && style.equals("tpmatch")) { // Totem-Design gibt Stil und Farben vor
                Object[] match = POP_MATCH.get(settings.enabled("totemskin") ? settings.get("totemskin.design") : "");
                style = match == null ? "classic" : (String) match[0];
                if (match != null) {
                    gold = (int) match[1];
                    green = (int) match[2];
                }
            }
            if (!pop.crystal && !style.equals("classic")) {
                popStyle(style, pop, age, t, fade, centre, gold, green, own);
                continue;
            }
            // Blitz in der Mitte und Lichtsäule
            if (age < 0.35 && !own) orb(centre, pop.height * (0.8 + age * 4), 0xFFFFFF, (float) (0.7 * (1 - age / 0.35)));
            if (!own) orb(centre, pop.height * 0.9, gold, 0.25f * fade);
            if (!own) line(pop.base, pop.base.add(0, pop.height + 6 * Math.min(1, t * 3), 0), 0.35 * (1 - t), gold, 0.25f * fade);
            // drei Ringe in verschiedenen Höhen, die schnell nach außen laufen
            for (int ring = 0; ring < 3; ring++) {
                double p = Math.min(1, age * (1.6 - ring * 0.3));
                double r = 0.3 + Math.pow(p, 0.6) * (2.6 + ring * 0.6);
                float a = (float) (1 - p) * 0.9f;
                if (a <= 0.01f) continue;
                double y = pop.base.y + 0.1 + ring * pop.height * 0.4;
                for (int i = 0; i < 48; i++) {
                    double a0 = Math.PI * 2 * i / 48, a1 = Math.PI * 2 * (i + 1) / 48;
                    line(new Vec3d(pop.base.x + Math.cos(a0) * r, y, pop.base.z + Math.sin(a0) * r),
                        new Vec3d(pop.base.x + Math.cos(a1) * r, y, pop.base.z + Math.sin(a1) * r), 0.06, ring == 1 ? green : gold, a);
                }
            }
            // viele Teile fliegen heraus, drehen sich und fallen: Splitter, Glaswürfel, Funken
            Random seed = new Random(pop.seed);
            int pieces = pop.crystal ? 140 : 90; // Explosion: mehr und weiter
            double power = pop.crystal ? 1.5 : 1;
            for (int i = 0; i < pieces; i++) {
                Vec3d dir = new Vec3d(seed.nextGaussian(), 0.6 + seed.nextDouble() * 1.4, seed.nextGaussian()).normalize().multiply((2.5 + seed.nextDouble() * 3.5) * power);
                double drag = 1 - Math.exp(-age * 2.2);
                Vec3d p = centre.add(dir.multiply(drag / 2.2)).add(0, -2.2 * age * age, 0);
                int tone = seed.nextBoolean() ? gold : green;
                double s = 0.06 + seed.nextDouble() * 0.08, turn = age * 7 + i;
                if (p.squaredDistanceTo(eye) < 1.5 * 1.5) continue;
                int kind = i % 3;
                if (kind == 0) {
                    glassCube(p, s * 1.2, turn, turn * 0.6, tone, fade);
                } else if (kind == 1) {
                    Vec3d along = new Vec3d(Math.cos(turn), Math.sin(turn * 0.7), Math.sin(turn)).normalize(), across = along.crossProduct(new Vec3d(0, 1, 0.3)).normalize();
                    Vec3d tip = p.add(along.multiply(s * 2.2)), l = p.subtract(along.multiply(s)).add(across.multiply(s)), r = p.subtract(along.multiply(s)).subtract(across.multiply(s));
                    quad(tip, l, r, r, tone, 0.7f * fade, 0.4f * fade);
                    line(tip, l, 0.015, 0xFFFFFF, fade);
                    line(r, tip, 0.015, 0xFFFFFF, fade);
                } else {
                    Vec3d back = centre.add(dir.multiply(Math.max(0, drag - 0.08) / 2.2)).add(0, -2.2 * Math.max(0, age - 0.04) * Math.max(0, age - 0.04), 0);
                    line(back, p, 0.03, Ui.mix(tone, 0xFFFFFF, 0.4f), fade);
                    orb(p, 0.08, tone, 0.5f * fade);
                }
            }
        }
    }

    /* ---------- Block-Animation ---------- */

    /** Ein leuchtender Glaskörper senkt sich auf den neuen Block, zieht sich auf seine Größe zusammen und verblasst */
    private void placedBlocks(long now) {
        int color = settings.color("blockanim.color");
        double length = settings.number("blockanim.duration");
        for (Placed p : placed) {
            double t = Math.min(1, (now - p.born) / length);
            double grow = 1 - Math.pow(1 - t, 3) + Math.sin(t * Math.PI) * 0.08; // federt leicht über
            float fade = (float) (1 - t);
            Vec3d centre = Vec3d.ofCenter(p.pos);
            // außen um den Block (innen verdeckt ihn der Block selbst): beginnt groß und schwebend, setzt sich auf den Block
            double half = 0.505 + (1 - grow) * 0.35;
            Vec3d[] c = new Vec3d[8];
            for (int i = 0; i < 8; i++) c[i] = centre.add((i & 1) == 0 ? -half : half, ((i & 2) == 0 ? -half : half) + (1 - grow) * 0.3, (i & 4) == 0 ? -half : half);
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, 0.22f * fade, 0.22f * fade);
            for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.03, Ui.mix(color, 0xFFFFFF, 0.6f), fade);
        }
    }

    /** Bewegungs-Modus der Partikel (particles.mode), einmal je Bild gelesen */
    private String sparkMode = "normal";

    private Vec3d sparkAt(Spark spark, double age, double life, double gravity) {
        double t = Math.min(1, age / life);
        double travel = life * (1 - Math.pow(1 - t, 2)) * 0.6; // weich abbremsen
        return switch (sparkMode) {
            case "explode" -> spark.start.add(spark.velocity.multiply(travel * 1.9)).add(0, -gravity * age * age * 0.6, 0); // kräftig auseinander
            case "dissolve" -> spark.start.add(spark.velocity.multiply(travel * 0.35)).add(0, age * 0.55, 0); // zerfällt langsam nach oben
            case "soul" -> spark.start.add(Math.cos(age * 6 + spark.spin) * 0.25 * t, age * 1.25, Math.sin(age * 6 + spark.spin) * 0.25 * t); // steigt schraubend auf
            case "ash" -> spark.start.add(spark.velocity.multiply(travel * 0.5)).add(Math.sin(age * 3 + spark.spin) * 0.15, -age * 0.35, 0); // rieselt wie Asche
            default -> spark.start.add(spark.velocity.multiply(travel)).add(0, -gravity * age * age * 0.6, 0);
        };
    }

    private void particles(long now) {
        int first = settings.color("particles.color"), last = settings.color("particles.color2");
        double life = settings.number("particles.life") / 1000.0, gravity = 1.6 * settings.number("particles.gravity") / 100.0;
        sparkMode = settings.get("particles.mode");
        boolean ash = sparkMode.equals("ash");
        float glow = settings.number("particles.glow") / 100f;
        Paint paint = paint("particles", now);
        neonWide = 0.045;
        try {
            sparks.removeIf(spark -> (now - spark.born) / 1000.0 > life);
            for (Spark spark : sparks) spark(spark, (now - spark.born) / 1000.0, life, gravity, first, last, ash, glow, paint);
        } finally {
            neon = false;
            neonWide = 0.13;
        }
    }

    private void spark(Spark spark, double age, double life, double gravity, int first, int last, boolean ash, float glow, Paint paint) {
        double t = age / life;
        neon = glow > 0 && (spark.kind == 5 || spark.kind == 7 || spark.kind == 16); // Striche als milchige Neonröhre
        int color = paint.of(Ui.mix(first, last, spark.tone), spark.tone);
        if (ash) color = Ui.mix(color, 0x6A6A70, 0.55f + 0.3f * (float) (age / life)); // Asche: ergraut beim Fallen
        Vec3d p = sparkAt(spark, age, life, gravity);
        float fade = (float) Math.min(1, (1 - t) * 1.8) * (float) Math.min(1, t * 12 + 0.3);
        double s = 0.075 * spark.size * (0.55 + 0.45 * (1 - t));
        double turn = age * 5 + spark.spin;
        if (spark.kind == 17) { // Spielkarte, taumelt im Flug
            card(p, new org.joml.Quaternionf().rotateY((float) (turn * 0.8)).rotateX((float) (turn * 1.1 + spark.tone * 6)), 0.13 * spark.size, (int) (spark.tone * 7), fade);
            if (glow > 0) orb(p, 0.2 * spark.size, color, 0.22f * fade * glow);
            return;
        }
        int sprite = switch (spark.kind) { // Feld in particles.png (mod/tools/sprites.py)
            case 1 -> 2; // Raute
            case 2 -> 0; // Stern
            case 3, 18 -> 3; // Kreis, Staub
            case 4 -> 4; // Splitter
            case 6 -> 1; // Herz
            case 8 -> 6; // Ring
            case 9 -> 5; // Dreieck
            case 12 -> 7; // Krone
            case 13 -> 8; // Dollar
            case 14 -> 9; // Blitz
            case 15 -> 10; // Schneeflocke
            default -> -1;
        };
        if (sprite >= 0) {
            boolean round = spark.kind == 3 || spark.kind == 18;
            double sway = spark.kind == 6 || spark.kind == 12 || spark.kind == 13 || spark.kind == 14 ? Math.sin(age * 2.4 + spark.spin) * 0.45 : round ? 0 : spark.spin + age * (spark.tone < 0.5f ? 1.5 : -1.5);
            double pop = 1 - Math.pow(1 - Math.min(1, age / 0.14), 3); // ploppt weich auf
            sprite(sprite, p, 0.115 * spark.size * pop * (0.45 + 0.55 * Math.min(1, (1 - t) * 1.7)), sway, color, fade, glow);
            return;
        }
        switch (spark.kind) {
            case 0 -> glassCube(p, s * 0.95, turn * 0.5, 0.5 + turn * 0.3, color, fade);
            case 7 -> { // Funkenstrich: kurzer, sehr heller Strich in Flugrichtung
                Vec3d back = sparkAt(spark, Math.max(0, age - 0.09), life, gravity);
                line(back, p, 0.02 + s * 0.35, color, fade);
            }
            case 16 -> { // Linie: kurze Neonröhre
                Vec3d along = right.multiply(Math.cos(turn * 0.3)).add(up.multiply(Math.sin(turn * 0.3))).multiply(s * 1.5);
                line(p.subtract(along), p.add(along), 0.03 * spark.size, color, fade);
            }
            case 10, 11 -> { // Musiknote oder Schriftzeichen: schwebt, pendelt sanft, ohne Leuchtpunkt in der Mitte
                symbol(spark.kind == 10, (int) (spark.spin * 1000), p, s * 4.2, Math.sin(age * 3 + spark.spin) * 0.35, color, fade);
                if (glow > 0) orb(p, s * 3.2, color, 0.22f * glow * fade);
                return;
            }
            default -> { // Lichtbogen: leuchtender Schweif entlang der Flugbahn
                Vec3d previous = p;
                for (int j = 1; j <= 12; j++) {
                    double back = age - j * 0.016;
                    if (back < 0) break;
                    Vec3d point = sparkAt(spark, back, life, gravity);
                    float k = 1 - j / 12f;
                    line(previous, point, s * 0.55 * k + 0.008, Ui.mix(color, 0xFFFFFF, 0.3f * k), fade * k);
                    previous = point;
                }
            }
        }
        if (glow > 0) orb(p, s * 2.6, color, 0.28f * glow * fade);
    }

    /** Gesamtweg (Blöcke) bis zum neuesten Trail-Punkt: Elemente haften damit an der Welt, statt mit dem Spieler mitzuwandern */
    private double trailOdometer;

    /** Abstand der Einzel-Elemente je Stil (Blöcke); 0 = durchgehendes Band */
    private static double trailGap(String style) {
        return switch (style) {
            case "dots" -> 0.45;
            case "stars", "cubes" -> 0.7;
            case "circles" -> 0.6;
            case "notes" -> 0.9;
            case "hanzi", "hoops" -> 1.0;
            case "sparkle" -> 0.22;
            default -> 0;
        };
    }

    /**
     * Trails: aus den Tick-Positionen wird eine glatte Kurve (zentripetale Catmull-Rom, ohne Schleifen und Überschwinger),
     * die am weich mitlaufenden Kopf beginnt. Bänder laufen spitz und durchsichtig aus; Einzel-Elemente stehen in festen
     * Abständen in der Welt. Farbe nach Farbmodus (eine Farbe, Verlauf, Regenbogen, Palette).
     */
    private void trails(MinecraftClient client, float tickDelta) {
        if (trail.size() < 2) return;
        boolean firstPerson = recording == null && client.options.getPerspective().isFirstPerson();
        if (firstPerson && !settings.on("trails.firstperson")) return;
        long now = System.currentTimeMillis();
        Paint paint = paint("trails", now);
        int first = settings.color("trails.color"), second = settings.color("trails.color2");
        String style = settings.get("trails.style");
        double time = (now % 1_000_000L) / 1000.0, width = settings.number("trails.width") / 100.0;
        String position = settings.get("trails.position");
        boolean hands = position.equals("hands"), feet = position.equals("feet");
        // In der Ego-Ansicht nur knapp über dem Boden, damit nichts die Sicht verdeckt; Hände hängen auf etwa 0,7 Blöcken Höhe
        double low = 0.05, high = firstPerson ? 0.22 : 0.9, middle = firstPerson ? 0.12 : 0.5;
        if (feet) {
            high = 0.28;
            middle = 0.12;
        } else if (hands) {
            low = 0.62;
            high = 0.86;
            middle = 0.74;
        }
        Vec3d head = client.player.getLerpedPos(tickDelta);
        double headOdo = trailOdometer + Math.min(2, head.distanceTo(trail.peekFirst()));
        double yaw = Math.toRadians(client.player.getYaw(tickDelta));
        Vec3d handSide = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw)).multiply(0.38);
        double gap = trailGap(style);
        for (int pass = 0; pass < (hands ? 2 : 1); pass++) {
            Vec3d shift = hands ? handSide.multiply(pass == 0 ? 1 : -1) : Vec3d.ZERO;
            List<Vec3d> path = smoothTrail(head.add(shift), shift);
            int n = path.size();
            if (n < 2) continue;
            double[] s = new double[n];
            for (int k = 1; k < n; k++) s[k] = s[k - 1] + path.get(k).distanceTo(path.get(k - 1));
            double total = s[n - 1];
            if (total < 0.05) continue;
            for (int k = 1; k < n; k++) {
                Vec3d a = path.get(k - 1), b = path.get(k);
                if (firstPerson && s[k] < 1.1) continue; // nicht direkt unter der Kamera
                double shareA = s[k - 1] / total, shareB = s[k] / total;
                float fadeA = trailFade(shareA), fadeB = trailFade(shareB);
                double odoA = headOdo - s[k - 1], odoB = headOdo - s[k];
                int color = paint.of(Ui.mix(first, second, (float) shareA), (float) (odoA * 0.08 % 1.0 + 1) % 1f);
                Vec3d dir = b.subtract(a);
                Vec3d side = dir.horizontalLengthSquared() > 1e-8 ? new Vec3d(-dir.z, 0, dir.x).normalize() : right;
                if (gap > 0) {
                    // Elemente an festen Weg-Marken zwischen a und b
                    for (long m = (long) Math.ceil(odoB / gap); m * gap <= odoA; m++) {
                        double k2 = (odoA - m * gap) / Math.max(1e-9, odoA - odoB), share = shareA + (shareB - shareA) * k2;
                        Vec3d p = a.add(dir.multiply(k2));
                        float fade = trailFade(share);
                        int c = paint.of(Ui.mix(first, second, (float) share), (float) ((m * 0.618034) % 1.0 + 1) % 1f);
                        trailItem(style, m, p, middle, side, share, fade, width, time, c);
                    }
                    continue;
                }
                trailBand(style, a, b, side, low, high, middle, shareA, shareB, fadeA, fadeB, odoA, odoB, width, time, color, paint, second);
            }
            if (style.equals("comet") && !firstPerson) { // heller Kopf am Anfang
                Vec3d p = path.get(0).add(0, middle, 0);
                int c = paint.of(first, (float) (headOdo * 0.08 % 1.0));
                orb(p, 0.2 * width, c, 0.35f);
                orb(p, 0.07 * width, 0xFFFFFF, 0.9f);
            }
        }
    }

    /** Ausblenden zum Ende hin: lange voll, dann weich (kein harter Schnitt) */
    private static float trailFade(double share) {
        double x = Math.max(0, Math.min(1, share));
        return (float) ((1 - x) * (1 - x) * (1 + 2 * x));
    }

    /** Glatte Kurve: Kopf, dann die Tick-Punkte (zu nahe Punkte zusammengefasst), je Abschnitt in kurze Stücke unterteilt */
    private List<Vec3d> smoothTrail(Vec3d head, Vec3d shift) {
        List<Vec3d> control = new ArrayList<>();
        control.add(head);
        for (Vec3d raw : trail) {
            Vec3d point = raw.add(shift);
            Vec3d last = control.get(control.size() - 1);
            double d2 = last.squaredDistanceTo(point);
            if (d2 > 25) break; // nach Teleport abbrechen
            if (d2 > 0.0025) control.add(point);
        }
        List<Vec3d> path = new ArrayList<>();
        int c = control.size();
        if (c < 2) return path;
        path.add(control.get(0));
        for (int i = 0; i < c - 1; i++) {
            Vec3d p1 = control.get(i), p2 = control.get(i + 1);
            Vec3d p0 = i > 0 ? control.get(i - 1) : p1.add(p1.subtract(p2)), p3 = i + 2 < c ? control.get(i + 2) : p2.add(p2.subtract(p1));
            int sub = (int) Math.max(1, Math.min(6, Math.ceil(p1.distanceTo(p2) / 0.1)));
            for (int j = 1; j <= sub; j++) path.add(catmull(p0, p1, p2, p3, j / (double) sub));
        }
        return path;
    }

    /** Zentripetale Catmull-Rom (Barry-Goldman): t = 0 bei p1, t = 1 bei p2 */
    private static Vec3d catmull(Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, double t) {
        double t1 = Math.sqrt(Math.max(1e-6, p0.distanceTo(p1))), t2 = t1 + Math.sqrt(Math.max(1e-6, p1.distanceTo(p2))), t3 = t2 + Math.sqrt(Math.max(1e-6, p2.distanceTo(p3)));
        double u = t1 + (t2 - t1) * t;
        Vec3d a1 = blend(p0, p1, u / t1), a2 = blend(p1, p2, (u - t1) / (t2 - t1)), a3 = blend(p2, p3, (u - t2) / (t3 - t2));
        Vec3d b1 = blend(a1, a2, u / t2), b2 = blend(a2, a3, (u - t1) / (t3 - t1));
        return blend(b1, b2, (u - t1) / (t2 - t1));
    }

    private static Vec3d blend(Vec3d a, Vec3d b, double k) {
        return new Vec3d(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k);
    }

    /** Durchgehende Stile: ein Stück Band zwischen a und b */
    private void trailBand(String style, Vec3d a, Vec3d b, Vec3d side, double low, double high, double middle, double shareA, double shareB,
                           float fadeA, float fadeB, double odoA, double odoB, double width, double time, int color, Paint paint, int second) {
        double taperA = 1 - shareA * 0.65, taperB = 1 - shareB * 0.65; // läuft spitz aus
        switch (style) {
            case "dash" -> { // Striche mit Lücken, fest an der Welt (laufen nicht mit)
                if ((odoA * 1.6) % 1.0 > 0.55) return;
                Vec3d p = a.add(0, middle, 0), q = b.add(0, middle, 0);
                line(p, q, 0.12 * width * taperA, color, 0.25f * fadeA);
                line(p, q, 0.04 * width * taperA, Ui.mix(color, 0xFFFFFF, 0.55f), fadeA);
            }
            case "ghosts" -> { // Geister: leuchtende Umrisse deiner Gestalt in Abständen hinter dir
                if (Math.floor(odoA / 1.1) == Math.floor(odoB / 1.1)) return;
                List<Vec3d[]> outline = capsule(a.add(0, 0.9, 0), 0.32, 1.8);
                for (int k = 1; k < outline.size(); k++) line(outline.get(k - 1)[0], outline.get(k)[0], 0.03 * width, color, 0.75f * fadeA);
                orb(a.add(0, 0.9, 0), 0.9, color, 0.12f * fadeA);
            }
            case "line" -> {
                Vec3d p = a.add(0, middle, 0), q = b.add(0, middle, 0);
                line(p, q, 0.1 * width * taperA, color, 0.22f * fadeA);
                line(p, q, 0.028 * width * taperA, Ui.mix(color, 0xFFFFFF, 0.45f), fadeA);
            }
            case "aether" -> { // Lichtströme: drei leuchtende Fäden winden sich umeinander, dazwischen funkeln Sterne
                for (int strand = 0; strand < 3; strand++) {
                    double phase = strand * Math.PI * 2 / 3;
                    double a0 = time * 2.6 - odoA * 1.8 + phase, a1 = time * 2.6 - odoB * 1.8 + phase;
                    double r0 = 0.16 * width * taperA, r1 = 0.16 * width * taperB;
                    Vec3d p = a.add(0, middle + Math.sin(a0) * r0 * 0.7, 0).add(side.multiply(Math.cos(a0) * r0));
                    Vec3d q = b.add(0, middle + Math.sin(a1) * r1 * 0.7, 0).add(side.multiply(Math.cos(a1) * r1));
                    int tone = strand == 1 ? paint.of(second, 0.5f) : color;
                    line(p, q, 0.2 * width * taperA, tone, 0.09f * fadeA); // weicher Schein
                    line(p, q, 0.06 * width * taperA, tone, 0.4f * fadeA);
                    line(p, q, 0.016 * width, Ui.mix(tone, 0xFFFFFF, 0.7f), 0.9f * fadeA); // heller Kern
                }
                long mark = (long) Math.floor(odoA * 3);
                if (mark != (long) Math.floor(odoB * 3) && Math.floorMod(mark * 2654435761L, 5) < 2) { // an der Welt verankert, nicht jedes Stück
                    double jitter = (Math.floorMod(mark * 40503L, 100) / 100.0 - 0.5) * 0.5 * width;
                    Vec3d at = a.add(0, middle + jitter * 0.8, 0).add(side.multiply(jitter));
                    star(at, 0.09 * width * (0.6 + 0.4 * Math.sin(time * 6 + mark)), time * 1.5 + mark, Ui.mix(color, 0xFFFFFF, 0.6f), 0.9f * fadeA);
                }
            }
            case "comet" -> { // dünner heller Kern mit weichem Schweif
                Vec3d p = a.add(0, middle, 0), q = b.add(0, middle, 0);
                line(p, q, 0.22 * width * taperA * taperA, color, 0.16f * fadeA);
                line(p, q, 0.05 * width * taperA, color, 0.55f * fadeA);
                line(p, q, 0.016 * width, 0xFFFFFF, 0.9f * fadeA);
            }
            case "wave" -> { // Band, das sich wie eine Welle hebt und senkt (an der Welt verankert)
                double w0 = Math.sin(time * 5 - odoA * 2.2) * 0.16, w1 = Math.sin(time * 5 - odoB * 2.2) * 0.16, h0 = 0.11 * width * taperA, h1 = 0.11 * width * taperB;
                Vec3d p = a.add(0, middle + w0, 0), q = b.add(0, middle + w1, 0);
                quad(p.add(0, h0, 0), p.add(0, -h0, 0), q.add(0, -h1, 0), q.add(0, h1, 0), color, 0.42f * fadeA, 0.42f * fadeB);
                line(p, q, 0.022 * width, Ui.mix(color, 0xFFFFFF, 0.5f), fadeA);
            }
            case "helix" -> { // zwei Lichtfäden umeinander gewunden
                for (int strand = 0; strand < 2; strand++) {
                    double a0 = time * 4 - odoA * 3 + strand * Math.PI, a1 = time * 4 - odoB * 3 + strand * Math.PI, r0 = 0.18 * width * taperA, r1 = 0.18 * width * taperB;
                    Vec3d p = a.add(0, middle + Math.sin(a0) * r0, 0).add(side.multiply(Math.cos(a0) * r0)), q = b.add(0, middle + Math.sin(a1) * r1, 0).add(side.multiply(Math.cos(a1) * r1));
                    line(p, q, 0.06 * width, strand == 0 ? color : paint.of(second, 0.5f), 0.25f * fadeA);
                    line(p, q, 0.02 * width, Ui.mix(strand == 0 ? color : second, 0xFFFFFF, 0.5f), fadeA);
                }
            }
            case "flame" -> { // Flammenzungen über dem Boden
                double f0 = (0.25 + 0.2 * Math.sin(time * 9 + odoA * 7)) * taperA * width, f1 = (0.25 + 0.2 * Math.sin(time * 9 + odoB * 7)) * taperB * width;
                int hot = Ui.mix(0xFFD24A, color, (float) shareA);
                quad(a.add(0, low, 0), a.add(0, low + f0 + 0.1, 0), b.add(0, low + f1 + 0.1, 0), b.add(0, low, 0), hot, 0.55f * fadeA, 0.55f * fadeB);
                quad(a.add(0, low, 0), a.add(0, low + (f0 + 0.1) * 0.45, 0), b.add(0, low + (f1 + 0.1) * 0.45, 0), b.add(0, low, 0), 0xFFF2C0, 0.5f * fadeA, 0.5f * fadeB);
            }
            case "rainbow" -> { // drei farbige Bahnen übereinander, Farben an der Welt verankert
                for (int band = 0; band < 3; band++) {
                    int rgb = java.awt.Color.HSBtoRGB((float) ((odoA * 0.08 + time * 0.1 + band * 0.12) % 1.0), 0.72f, 1f) & 0xFFFFFF;
                    double y0 = low + 0.08 + band * 0.12 * width, hh = 0.1 * width;
                    quad(a.add(0, y0 + hh, 0), a.add(0, y0, 0), b.add(0, y0, 0), b.add(0, y0 + hh, 0), rgb, 0.6f * fadeA, 0.6f * fadeB);
                }
            }
            case "double" -> { // zwei schmale Bänder links und rechts
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3d o0 = side.multiply(sign * 0.22 * width * taperA), o1 = side.multiply(sign * 0.22 * width * taperB);
                    double h0 = 0.07 * width * taperA, h1 = 0.07 * width * taperB;
                    Vec3d p = a.add(o0).add(0, middle, 0), q = b.add(o1).add(0, middle, 0);
                    quad(p.add(0, h0, 0), p.add(0, -h0, 0), q.add(0, -h1, 0), q.add(0, h1, 0), sign < 0 ? color : paint.of(second, 0.5f), 0.5f * fadeA, 0.5f * fadeB);
                }
            }
            default -> { // Band: von unten bis zur Kante, Kante als feine helle Linie
                double top0 = low + (high - low) * (0.35 + 0.65 * taperA) * width, top1 = low + (high - low) * (0.35 + 0.65 * taperB) * width;
                quad(a.add(0, top0, 0), a.add(0, low, 0), b.add(0, low, 0), b.add(0, top1, 0), color, 0.5f * fadeA, 0.5f * fadeB);
                line(a.add(0, top0, 0), b.add(0, top1, 0), 0.02, Ui.mix(color, 0xFFFFFF, 0.4f), fadeA);
            }
        }
    }

    /** Einzel-Element m (feste Weg-Marke) an p */
    private void trailItem(String style, long m, Vec3d at, double middle, Vec3d side, double share, float fade, double width, double time, int color) {
        double seed = Math.abs(Math.sin(m * 12.9898) * 43758.5453) % 1;
        double size = (0.75 + 0.5 * seed) * width * (1 - share * 0.5);
        Vec3d p = at.add(0, middle + Math.sin(time * 2.5 + m) * 0.06, 0);
        switch (style) {
            case "dots" -> {
                orb(p, 0.17 * size, color, 0.32f * fade);
                orb(p, 0.05 * size, 0xFFFFFF, fade);
            }
            case "stars" -> { // vierzackiger Stern, dreht sich langsam
                double s = 0.15 * size, turn = time * 1.5 + m;
                Vec3d a = right.multiply(Math.cos(turn)).add(up.multiply(Math.sin(turn))), b = up.multiply(Math.cos(turn)).subtract(right.multiply(Math.sin(turn)));
                line(p.subtract(a.multiply(s)), p.add(a.multiply(s)), 0.016, Ui.mix(color, 0xFFFFFF, 0.6f), fade);
                line(p.subtract(b.multiply(s)), p.add(b.multiply(s)), 0.016, Ui.mix(color, 0xFFFFFF, 0.6f), fade);
                orb(p, s * 0.7, color, 0.35f * fade);
            }
            case "cubes" -> glassCube(p, 0.09 * size, time * 1.6 + m, time * 0.8 + m * 0.3, color, fade);
            case "circles" -> { // feiner Ring zur Kamera, wächst beim Altern
                double r = (0.1 + share * 0.2) * size;
                Vec3d last = null;
                for (int k = 0; k <= 24; k++) {
                    double t = Math.PI * 2 * k / 24;
                    Vec3d q = p.add(right.multiply(Math.cos(t) * r)).add(up.multiply(Math.sin(t) * r));
                    if (last != null) line(last, q, 0.014, color, fade);
                    last = q;
                }
            }
            case "notes", "hanzi" -> symbol(style.equals("notes"), (int) Math.floorMod(m, 64L), p.add(0, 0.12, 0), 0.32 * size, Math.sin(time * 1.2 + m) * 0.25, color, fade);
            case "sparkle" -> { // kleine Glitzer, versetzt um die Bahn, blinken
                Vec3d q = p.add(side.multiply((seed - 0.5) * 0.5)).add(0, (Math.abs(Math.sin(m * 7.13)) - 0.5) * 0.4, 0);
                float blink = (float) Math.max(0, Math.sin(time * 6 + m * 2.4));
                double s = 0.06 * size * (0.4 + blink);
                line(q.subtract(right.multiply(s)), q.add(right.multiply(s)), 0.01, 0xFFFFFF, fade * blink);
                line(q.subtract(up.multiply(s)), q.add(up.multiply(s)), 0.01, 0xFFFFFF, fade * blink);
                orb(q, s * 0.8, color, 0.4f * fade * blink);
            }
            default -> { // Reifen: aufrecht quer zur Bahn
                double r = 0.32 * size + 0.06;
                Vec3d last = null;
                for (int k = 0; k <= 20; k++) {
                    double t = Math.PI * 2 * k / 20;
                    Vec3d q = p.add(side.multiply(Math.cos(t) * r)).add(0, Math.sin(t) * r, 0);
                    if (last != null) line(last, q, 0.026, color, fade);
                    last = q;
                }
            }
        }
    }

    /**
     * Headset: Noten steigen aus beiden Muscheln, drehen sich leicht und verblassen; dazu ein leiser Schein an den Muscheln
     * im Takt. Farbe aus der Einstellung, der Schein in der Leuchtfarbe des Headsets.
     */
    private void headset(MinecraftClient client, float tickDelta, long now) {
        String design = settings.get("headwear.design");
        int accent = Cosmetics.hatLight(design);
        if (accent == 0 || client.player.isInvisible() || !Owned.has(design)) return;
        int color = settings.color("headwear.color");
        double yaw = Math.toRadians(client.player.getYaw(tickDelta)), t = (now % 1_000_000L) / 1000.0;
        Vec3d side = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw)); // nach links
        Vec3d head = client.player.getLerpedPos(tickDelta).add(0, client.player.getStandingEyeHeight() - 0.12, 0);
        float beat = (float) Math.pow(0.5 + 0.5 * Math.sin(t * Math.PI * 2 * 1.1), 3);
        for (int s = -1; s <= 1; s += 2) {
            Vec3d cup = head.add(side.multiply(s * 0.48));
            orb(cup, 0.11 + 0.03 * beat, accent, 0.18f + 0.22f * beat);
            for (int i = 0; i < 3; i++) {
                double phase = (t * 0.45 + i / 3.0 + (s > 0 ? 0.17 : 0)) % 1;
                float fade = (float) Math.sin(Math.PI * phase);
                Vec3d at = cup.add(side.multiply(s * (0.08 + 0.18 * phase))).add(0, 0.05 + 0.55 * phase, 0)
                    .add(Math.sin(t * 2 + i * 2.1) * 0.05, 0, Math.cos(t * 1.7 + i) * 0.05);
                symbol(true, (int) Math.floorMod((long) (t * 0.45 + i / 3.0) * 3 + i + (s > 0 ? 7 : 0), 64L), at, 0.13, Math.sin(t * 1.3 + i) * 0.35, color, 0.9f * fade);
            }
        }
    }

    /** Hut für dich (nicht in der Ich-Sicht, außer „immer zeigen“) und auf Wunsch für Freunde oder alle Spieler */
    private void hats(MinecraftClient client, float tickDelta) {
        boolean first = client.options.getPerspective().isFirstPerson();
        for (Entity e : near) if (e instanceof net.minecraft.entity.player.PlayerEntity p && p != client.player) hatOn(p, tickDelta, false);
        if (!first || settings.on("hat.always")) hatOn(client.player, tickDelta, first);
    }

    private boolean wearsHat(net.minecraft.entity.player.PlayerEntity p) {
        String who = settings.get("hat.display");
        return settings.enabled("hat") && (p == MinecraftClient.getInstance().player || !who.equals("self")
            && (!who.equals("friends") || Visuals.friends != null && Visuals.friends.isFriend(p.getName().getString())));
    }

    private void hatOn(net.minecraft.entity.player.PlayerEntity p, float tickDelta, boolean ownView) {
        if (!wearsHat(p) || fallen(p)) return; // den Hut eines Gefallenen zeichnet der Kill-Effekt
        hat(p, p.getLerpedPos(tickDelta).add(0, p.getHeight() + (p.isSneaking() ? 0.02 : 0.08) + settings.number("hat.padding") / 100.0 + (ownView ? 0.25 : 0), 0), 1, ownView);
    }

    /** Kegel über dem Kopf: schlicht, mit drehendem Verlauf, nur Umriss oder mit nachziehenden Geister-Kegeln */
    private void hat(LivingEntity wearer, Vec3d head, float shown, boolean ownView) {
        if (wearer.isInvisible()) return;
        int color = settings.color("hat.color"), color2 = settings.color("hat.color2");
        double radius = settings.number("hat.size") / 100.0, height = settings.number("hat.height") / 100.0;
        float opacity = settings.number("hat.opacity") / 100f * (ownView ? 0.5f : 1) * shown;
        double spin = System.currentTimeMillis() / 1000.0 * settings.number("hat.speed") / 100.0;
        String mode = settings.get("hat.mode");
        double offset = settings.number("hat.coloroffset") / 100.0 * Math.PI * 2;
        int trail = Math.round(settings.number("hat.trail"));
        int layers = mode.startsWith("ghosts") ? Math.max(2, trail) : 1;
        Vec3d drift = wearer.getVelocity().multiply(-4); // Geister 3: Kegel ziehen gegen die Bewegung nach
        for (int g = layers - 1; g >= 0; g--) {
            Vec3d base = switch (mode) {
                case "ghosts2" -> g == 0 ? head : head.add(Math.cos(spin * 2 + g * Math.PI * 2 / (layers - 1)) * radius * 1.6, 0.1, Math.sin(spin * 2 + g * Math.PI * 2 / (layers - 1)) * radius * 1.6);
                case "ghosts3" -> head.add(drift.multiply(g / (double) layers));
                default -> head.add(0, g * 0.12, 0);
            };
            Vec3d apex = base.add(0, radius * height, 0);
            float fade = opacity * (g == 0 ? 1 : 0.45f / g);
            double r = radius * (mode.equals("ghosts2") && g > 0 ? 0.35 : 1 - g * 0.12), turn = spin - g * 0.5 + offset;
            for (int i = 0; i < 40; i++) {
                double a = Math.PI * 2 * i / 40, b = Math.PI * 2 * (i + 1) / 40;
                Vec3d p = base.add(Math.cos(a) * r, -0.03, Math.sin(a) * r);
                Vec3d q = base.add(Math.cos(b) * r, -0.03, Math.sin(b) * r);
                int tone = mode.equals("normal") ? color : Ui.mix(color, color2, (float) (0.5 + 0.5 * Math.sin(a + turn)));
                if (!mode.equals("outline")) quad(apex, apex, q, p, tone, 0.55f * fade, 0.3f * fade);
                else if (i % 5 == 0) line(apex, p, 0.012, tone, 0.8f * fade); // Rippen
                line(p, q, 0.02, tone, fade);
            }
        }
    }

    private void block(MinecraftClient client, BlockPos pos, long now) {
        var state = client.world.getBlockState(pos);
        var shape = state.getOutlineShape(client.world, pos);
        if (shape.isEmpty()) return;
        Box box = shape.getBoundingBox().offset(pos).expand(0.004);
        if (state.getCollisionShape(client.world, pos).isEmpty()) { // Pflanzen, Gras, Blumen: Rahmen eng um die Pflanze statt um den ganzen Block
            box = box.contract(box.getLengthX() * 0.18, 0, box.getLengthZ() * 0.18);
            box = new Box(box.minX, box.minY, box.minZ, box.maxX, box.minY + (box.maxY - box.minY) * 0.88, box.maxZ);
        }
        int color = settings.color("blockoverlay.color");
        String style = settings.get("blockoverlay.style");
        if (GLASS_BLOCKS.contains(style)) {
            glassBlock(style, box, color, settings.color("blockoverlay.color2"), now);
            return;
        }
        double t = (now % 1_000_000L) / 1000.0;
        float base = settings.number("blockoverlay.opacity") / 100f;
        if (style.equals("pulse")) box = box.expand(0.01 + 0.012 * Math.sin(t * 4)); // atmet sichtbar
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
        if (style.startsWith("bo")) {
            pattern(client, style, box, c, color, settings.color("blockoverlay.color2"), base, (now % 10_000_000L) / 1000.0 * settings.number("blockoverlay.speed") / 100.0);
            return;
        }
        switch (style) {
            case "glass" -> { // Glas: oben heller, unten klar, kräftige weiße Kanten
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], Ui.mix(color, 0xFFFFFF, 0.35f), base * 0.35f, base * 1.2f);
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.016, 0xFFFFFF, 0.9f);
            }
            case "pulse" -> {
                float a = base * (float) (0.6 + 0.4 * Math.sin(t * 4));
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, a, a);
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.014, color, 0.95f);
            }
            case "corners" -> { // nur kurze Winkel an den Ecken und ein Hauch Fläche
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, base * 0.4f, base * 0.4f);
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) {
                    Vec3d other = c[i ^ bit];
                    line(c[i], c[i].add(other.subtract(c[i]).multiply(0.28)), 0.02, color, 1f);
                }
            }
            case "lightning" -> { // Blitze zucken über jede Seite, springen alle 90 ms neu; helle Kanten
                long step = now / 90;
                for (int f = 0; f < CUBE_FACES.length; f++) {
                    int[] q = CUBE_FACES[f];
                    quad(c[q[0]], c[q[1]], c[q[2]], c[q[3]], color, base * 0.4f, base * 0.4f);
                    Vec3d o = c[q[0]], du = c[q[1]].subtract(o), dv = c[q[3]].subtract(o);
                    for (int k = 0; k < 2; k++) {
                        Random jag = new Random(step * 31 + f * 7 + k);
                        double u = 0.28 + k * 0.44 + (jag.nextDouble() - 0.5) * 0.12;
                        Vec3d previous = o.add(du.multiply(u)).add(dv.multiply(0.06));
                        for (int s = 1; s <= 7; s++) {
                            u = Math.max(0.08, Math.min(0.92, u + (jag.nextDouble() - 0.5) * 0.22));
                            Vec3d point = o.add(du.multiply(u)).add(dv.multiply(0.06 + 0.88 * s / 7));
                            line(previous, point, 0.05, color, 0.22f);
                            line(previous, point, 0.012, Ui.mix(color, 0xFFFFFF, 0.7f), 0.95f);
                            previous = point;
                        }
                    }
                }
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.014, 0xFFFFFF, 0.95f);
            }
            case "scan" -> { // ein Lichtband läuft von unten nach oben über den Block
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, base * 0.5f, base * 0.5f);
                double y = box.minY + (box.maxY - box.minY) * (t * 0.7 % 1.0);
                Vec3d[] ring = {new Vec3d(box.minX, y, box.minZ), new Vec3d(box.maxX, y, box.minZ), new Vec3d(box.maxX, y, box.maxZ), new Vec3d(box.minX, y, box.maxZ)};
                for (int i = 0; i < 4; i++) line(ring[i], ring[(i + 1) % 4], 0.03, Ui.mix(color, 0xFFFFFF, 0.5f), 0.95f);
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.01, color, 0.7f);
            }
            default -> { // fill
                float alpha = base * (float) (0.85 + 0.15 * Math.sin(now / 260.0));
                for (int[] f : CUBE_FACES) quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, alpha, alpha);
                for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.012, color, 0.95f);
            }
        }
    }

    /**
     * Muster-Overlays: jede zur Kamera zeigende Seite wird in feine Streifen geteilt, deren Farbe und Deckkraft aus dem Ort in der Welt
     * folgt. So laufen die Wellen ohne Sprung über die Kanten des Blocks.
     */
    private void pattern(MinecraftClient client, String style, Box box, Vec3d[] c, int color, int second, float base, double t) {
        Vec3d hit = client.crosshairTarget.getPos(), middle = box.getCenter();
        final int n = 28;
        for (int[] f : CUBE_FACES) {
            Vec3d o = c[f[0]], du = c[f[1]].subtract(o), dv = c[f[3]].subtract(o), centre = o.add(du.multiply(0.5)).add(dv.multiply(0.5));
            if (eye.subtract(centre).dotProduct(centre.subtract(middle)) <= 0) continue; // Rückseite
            if (style.equals("borunes") || style.equals("bohex")) {
                quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, base * 0.45f, base * 0.45f);
                if (style.equals("bohex")) honeycomb(o, du, dv, color, second, base, t);
                continue;
            }
            float[] before = null;
            int[] tones = null;
            for (int i = 0; i <= n; i++) {
                float[] now = new float[n + 1];
                int[] tone = new int[n + 1];
                for (int j = 0; j <= n; j++) {
                    Vec3d p = o.add(du.multiply(i / (double) n)).add(dv.multiply(j / (double) n));
                    double v;
                    switch (style) {
                        case "boripple" -> { // Ringe laufen vom angesehenen Punkt weg
                            double d = p.distanceTo(hit);
                            v = Math.pow(0.5 + 0.5 * Math.sin(d * 20 - t * 6), 4) * Math.exp(-d * 1.3) * 2.6 + 0.15;
                        }
                        case "boplasma" -> v = 0.75 + 0.25 * Math.sin((p.x + p.z) * 5 + t) ;
                        case "boliquid" -> { // Füllstand hebt und senkt sich, die Oberfläche schwappt
                            double level = box.minY + (box.maxY - box.minY) * (0.55 + 0.2 * Math.sin(t * 0.8)) + 0.05 * Math.sin((p.x + p.z) * 8 + t * 3);
                            v = p.y > level ? 0.12 : 1.1 + 1.6 * Math.max(0, 1 - (level - p.y) * 14);
                        }
                        case "bogalaxy" -> v = 0.9 + 0.5 * Math.sin(p.x * 4 + Math.sin(p.y * 5 + t * 0.6) * 1.5) * Math.cos(p.z * 4 - t * 0.4);
                        default -> v = 0.25 + 1.9 * Math.pow(0.5 + 0.5 * Math.sin((p.x + p.z) * 6 + p.y * 7 + Math.sin(p.x * 5 - p.z * 4 + t) * 0.9 - t * 3), 3); // Wellen
                    }
                    double blend = switch (style) {
                        case "boplasma" -> 0.5 + 0.5 * Math.sin(p.x * 6 + t * 1.3 + Math.sin(p.y * 7 - t) * 1.4 + Math.cos(p.z * 6 + t * 0.7));
                        case "bogalaxy" -> 0.5 + 0.5 * Math.sin(p.y * 4 + p.x * 3 - p.z * 3 + t * 0.5);
                        default -> Math.min(1, Math.max(0, v - 0.9));
                    };
                    now[j] = (float) Math.min(0.95, base * v);
                    tone[j] = Ui.mix(color, second, (float) blend);
                }
                if (before != null) for (int j = 0; j < n; j++) {
                    Vec3d a = o.add(du.multiply((i - 1) / (double) n)).add(dv.multiply(j / (double) n)), step = du.multiply(1.0 / n), rise = dv.multiply(1.0 / n);
                    quad(a, a.add(step), a.add(step).add(rise), a.add(rise), Ui.mix(tones[j], tone[j + 1], 0.5f), (before[j] + now[j]) / 2, (before[j + 1] + now[j + 1]) / 2);
                }
                before = now;
                tones = tone;
            }
            if (style.equals("bogalaxy")) for (int s = 0; s < 12; s++) { // funkelnde Sterne auf der Seite
                int key = (int) Math.round(centre.x * 97 + centre.y * 31 + centre.z * 13) * 16 + s;
                Vec3d star = o.add(du.multiply(0.08 + 0.84 * hash(key, 71))).add(dv.multiply(0.08 + 0.84 * hash(key, 72)));
                float light = (float) Math.pow(0.5 + 0.5 * Math.sin(t * (1 + 2 * hash(key, 73)) + hash(key, 74) * 6.28), 2);
                if (s % 4 == 0) sparkle(star, 0.035, 0xFFFFFF, light);
                else orb(star, 0.018, 0xFFFFFF, 0.9f * light);
            }
        }
        if (style.equals("borunes")) for (int i = 0; i < 16; i++) { // Zeichen steigen rund um den Block auf
            double life = t * 0.35 + i / 16.0, k = life % 1;
            int turn = (int) Math.floor(life) * 17 + i;
            double a = hash(turn, 75) * Math.PI * 2, r = 0.62 + 0.18 * hash(turn, 76);
            rune(middle.add(Math.cos(a) * r * box.getLengthX() * 1.15, (k - 0.5) * 1.3 * box.getLengthY(), Math.sin(a) * r * box.getLengthZ() * 1.15), 0.13 + 0.07 * hash(turn, 77), Ui.mix(color, second, (float) hash(turn, 78)),
                (float) Math.min(1, Math.sin(Math.PI * k) * 1.7), (int) (hash(turn, 79) * 26), 0);
        }
        if (settings.on("blockoverlay.boedges")) for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) line(c[i], c[i | bit], 0.013, Ui.mix(color, 0xFFFFFF, 0.45f), 0.95f);
    }

    static final java.util.Set<String> GLASS_BLOCKS = java.util.Set.of("boaurora", "boveins", "bostripes", "bogrid", "bofill");
    /** Gleitender Kasten des Overlays: aktuelle Lage, Einblenden und Zeitpunkt des letzten Bildes */
    private Box glassBox;
    private float glassShown;
    private long glassFrame;

    /**
     * Glas-Overlays: weiches, bewegtes Muster auf den sichtbaren Seiten (Farbe und Deckkraft je Ecke, dadurch stufenlos) und leuchtende
     * Kanten. Wechselt der Blick den Block, gleitet der Kasten hinüber; beim ersten Anvisieren blendet er ein.
     */
    private void glassBlock(String style, Box goal, int color, int second, long now) {
        double dt = Math.min(0.1, (now - glassFrame) / 1000.0);
        boolean fresh = glassBox == null || now - glassFrame > 160 || glassBox.getCenter().squaredDistanceTo(goal.getCenter()) > 16;
        if (fresh) glassShown = settings.on("blockoverlay.bosmooth") ? 0 : 1;
        glassFrame = now;
        double k = settings.on("blockoverlay.bosmooth") ? 1 - Math.exp(-dt * 22) : 1;
        Box b = glassBox;
        glassBox = fresh ? goal : new Box(b.minX + (goal.minX - b.minX) * k, b.minY + (goal.minY - b.minY) * k, b.minZ + (goal.minZ - b.minZ) * k,
            b.maxX + (goal.maxX - b.maxX) * k, b.maxY + (goal.maxY - b.maxY) * k, b.maxZ + (goal.maxZ - b.maxZ) * k);
        glassShown += (1 - glassShown) * (float) (fresh ? 0 : 1 - Math.exp(-dt * 12));
        b = glassBox;
        float base = settings.number("blockoverlay.opacity") / 100f * glassShown;
        double t = (now % 10_000_000L) / 1000.0 * settings.number("blockoverlay.speed") / 100.0, zoom = 100.0 / settings.number("blockoverlay.boscale");
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
        Vec3d middle = b.getCenter();
        boolean veins = style.equals("boveins");
        final int n = veins ? 30 : 20;
        for (int[] f : CUBE_FACES) {
            Vec3d o = c[f[0]], du = c[f[1]].subtract(o), dv = c[f[3]].subtract(o), centre = o.add(du.multiply(0.5)).add(dv.multiply(0.5));
            if (eye.subtract(centre).dotProduct(centre.subtract(middle)) <= 0) continue; // Rückseite
            switch (style) {
                case "bofill" -> quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, base * 0.85f, base * 0.85f);
                case "bogrid" -> {
                    quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, base * 0.3f, base * 0.3f);
                    int cells = (int) Math.max(2, Math.min(12, Math.round(5 * zoom)));
                    for (int i = 1; i < cells; i++) for (int axis = 0; axis < 2; axis++) for (int part = 0; part < 6; part++) { // Stücke, damit der Lichtschein über die Linien läuft
                        Vec3d along = axis == 0 ? du : dv, across = axis == 0 ? dv : du, from = o.add(across.multiply(i / (double) cells));
                        float light = (float) Math.pow(0.5 + 0.5 * Math.sin((part / 6.0 + i / (double) cells) * 5 - t * 2.4), 3);
                        line(from.add(along.multiply(part / 6.0)), from.add(along.multiply((part + 1) / 6.0)), 0.009 + 0.006 * light, Ui.mix(color, second, light), Math.min(1, base * (0.7f + 1.5f * light)));
                    }
                }
                default -> {
                    float[] before = null;
                    int[] tones = null;
                    for (int i = 0; i <= n; i++) {
                        float[] row = new float[n + 1];
                        int[] tone = new int[n + 1];
                        for (int j = 0; j <= n; j++) {
                            double x = o.x + du.x * i / n + dv.x * j / n, y = o.y + du.y * i / n + dv.y * j / n, z = o.z + du.z * i / n + dv.z * j / n, v;
                            if (style.equals("bostripes")) {
                                double bend = noise3(x * 2 * zoom, y * 2 * zoom + t * 0.3, z * 2 * zoom) * 2.4;
                                v = Math.pow(0.5 + 0.5 * Math.sin(((x + z) * 7 + y * 9) * zoom + bend - t * 2.2), 2.2);
                            } else if (veins) { // Adern: schmale Grate, wo das Rauschen durch die Mitte geht
                                double bend = (noise3(x * 5 * zoom, y * 5 * zoom - t * 0.3, z * 5 * zoom) - 0.5) * 0.55;
                                v = 1 - Math.abs(2 * noise3(x * 1.9 * zoom + bend + t * 0.12, y * 1.1 * zoom + t * 0.1, z * 1.9 * zoom - bend) - 1);
                                v = 0.5 * Math.pow(v, 7) + 0.95 * Math.pow(v, 20);
                            } else { // Aurora: zweimal verbogenes Rauschen, wie ziehende Schwaden
                                double w = noise3(x * 2.2 * zoom + t * 0.22, y * 2.2 * zoom - t * 0.16, z * 2.2 * zoom) * 1.9;
                                v = noise3(x * 2.6 * zoom + w, y * 2.6 * zoom + w * 0.7 + t * 0.2, z * 2.6 * zoom - w) * 0.75 + noise3(x * 6.5 * zoom - w, y * 6.5 * zoom, z * 6.5 * zoom + t * 0.35) * 0.25;
                                v = smooth(Math.max(0, Math.min(1, (v - 0.32) / 0.32)));
                            }
                            row[j] = (float) Math.min(0.95, base * (0.32 + (veins ? 1.7 : 1.05) * v));
                            tone[j] = veins && v > 0.8 ? Ui.mix(second, 0xFFFFFF, (float) Math.min(0.75, (v - 0.8) * 1.3)) : Ui.mix(color, second, (float) Math.min(1, v * 1.1));
                        }
                        if (before != null) {
                            Vec3d left = o.add(du.multiply((i - 1) / (double) n)), right2 = o.add(du.multiply(i / (double) n));
                            for (int j = 0; j < n; j++) {
                                Vec3d lo = dv.multiply(j / (double) n), hi = dv.multiply((j + 1) / (double) n), p0 = left.add(lo), p1 = right2.add(lo), p2 = right2.add(hi), p3 = left.add(hi);
                                corners(p0, p1, p2, p3, tones[j], tone[j], tone[j + 1], tones[j + 1], before[j], row[j], row[j + 1], before[j + 1]);
                            }
                        }
                        before = row;
                        tones = tone;
                    }
                }
            }
        }
        if (settings.on("blockoverlay.boedges")) for (int i = 0; i < 8; i++) for (int bit : CUBE_BITS) if ((i & bit) == 0) {
            line(c[i], c[i | bit], 0.085, color, 0.2f * glassShown);
            line(c[i], c[i | bit], 0.036, Ui.mix(color, 0xFFFFFF, 0.3f), 0.5f * glassShown);
            line(c[i], c[i | bit], 0.013, 0xFFFFFF, glassShown);
        }
    }

    /** Viereck mit eigener Farbe und Deckkraft je Ecke, dazwischen stufenlos */
    private void corners(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd, float fa, float fb, float fc, float fd) {
        if (facing(a, b, c, d)) {
            vertex(a, ca, fa); vertex(b, cb, fb); vertex(c, cc, fc); vertex(d, cd, fd);
        } else {
            vertex(d, cd, fd); vertex(c, cc, fc); vertex(b, cb, fb); vertex(a, ca, fa);
        }
    }

    private static double lattice(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Weiches Rauschen im Raum, 0 … 1 */
    private static double noise3(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz), low = 0, high = 0;
        for (int k = 0; k < 2; k++) {
            double a = lattice(ix, iy, iz + k) * (1 - fx) + lattice(ix + 1, iy, iz + k) * fx, b = lattice(ix, iy + 1, iz + k) * (1 - fx) + lattice(ix + 1, iy + 1, iz + k) * fx;
            if (k == 0) low = a * (1 - fy) + b * fy;
            else high = a * (1 - fy) + b * fy;
        }
        return low * (1 - fz) + high * fz;
    }

    /* ---------- Leuchtstern, Raute und Sternenstaub ---------- */

    /** Vierzackiger Stern mit hellem Kern und weitem Schein, zur Kamera gedreht */
    private void glowStar(Vec3d p, double size, int rgb, float alpha) {
        if (alpha < 0.02f || outside(p.x, p.y, p.z, size * 1.6)) return;
        double waist = size * 0.12;
        orb(p, size * 1.5, rgb, 0.4f * alpha);
        orb(p, size * 0.55, Ui.mix(rgb, 0xFFFFFF, 0.6f), 0.75f * alpha);
        quad(p.add(right.multiply(size)), p.add(up.multiply(waist)), p.subtract(right.multiply(size)), p.subtract(up.multiply(waist)), 0xFFFFFF, alpha, alpha);
        quad(p.add(up.multiply(size)), p.add(right.multiply(waist)), p.subtract(up.multiply(size)), p.subtract(right.multiply(waist)), 0xFFFFFF, alpha, alpha);
    }

    /** Flache Raute, zur Kamera gedreht: Länge, Breite und Drehung frei */
    private void rhomb(Vec3d p, double length, double wide, double turn, int rgb, float alpha) {
        Vec3d a = right.multiply(Math.cos(turn) * length).add(up.multiply(Math.sin(turn) * length)), b = up.multiply(Math.cos(turn) * wide).subtract(right.multiply(Math.sin(turn) * wide));
        quad(p.add(a), p.add(b), p.subtract(a), p.subtract(b), rgb, alpha, alpha);
    }

    private record Dust(Vec3d at, Vec3d speed, double floor, long born, long life, double size, float tone) {}
    private final java.util.ArrayDeque<Dust> dust = new java.util.ArrayDeque<>();

    /** Sternenstaub: beim Gehen fallen Sterne aus dem Schritt, bleiben am Boden liegen und glimmen aus; im Stand nur wenige */
    private void dustTick(MinecraftClient client, long now) {
        dust.removeIf(d -> now - d.born() > d.life());
        boolean moving = client.player.getVelocity().horizontalLengthSquared() > 0.003 || !client.player.isOnGround() || "stardust".equals(PreviewCam.stage);
        if (!moving && !settings.on("stardust.sdidle")) return;
        double rate = settings.number("stardust.amount") / 20.0 * (moving ? 1 : 0.2);
        for (; rate > 0 && dust.size() < 220; rate--) {
            if (random.nextDouble() > rate) break;
            Vec3d feet = client.player.getEntityPos();
            double a = random.nextDouble() * Math.PI * 2, r = 0.25 + random.nextDouble() * (moving ? 0.7 : 1.3);
            dust.add(new Dust(feet.add(Math.cos(a) * r, 0.2 + random.nextDouble() * 1.1, Math.sin(a) * r), new Vec3d(random.nextGaussian() * 0.25, 0.3 + random.nextDouble() * 0.7, random.nextGaussian() * 0.25),
                client.player.isOnGround() ? feet.y + 0.07 : feet.y - 30, now, Math.round(settings.number("stardust.lifetime") * 1000 * (0.6 + random.nextDouble() * 0.7)),
                0.1 * Math.pow(0.5 + random.nextDouble(), 1.6) * settings.number("stardust.size") / 100.0, random.nextFloat()));
        }
    }

    private void dust(long now) {
        int first = settings.color("stardust.color"), second = settings.color("stardust.color2");
        for (Dust d : dust) {
            double age = (now - d.born()) / 1000.0, t = age / (d.life() / 1000.0), slide = Math.min(age, 1.2);
            Vec3d p = new Vec3d(d.at().x + d.speed().x * slide, Math.max(d.floor(), d.at().y + d.speed().y * age - 1.7 * age * age), d.at().z + d.speed().z * slide);
            float alpha = (float) (Math.min(1, age * 6) * Math.min(1, (1 - t) * 2.2) * (0.62 + 0.38 * Math.sin(age * (4 + 4 * d.tone()) + d.tone() * 20)));
            double near = p.distanceTo(eye);
            if (near < 0.7) continue; // dicht vor der Kamera nur ein weißer Fleck
            glowStar(p, d.size() * (0.8 + 0.2 * alpha), Ui.mix(first, second, d.tone() * 0.6f), alpha * (float) Math.min(1, (near - 0.7) * 1.5));
        }
    }

    /** Waben auf einer Seite; ein Lichtschein läuft schräg darüber */
    private void honeycomb(Vec3d o, Vec3d du, Vec3d dv, int color, int second, float base, double t) {
        double size = 0.125, wide = size * Math.sqrt(3);
        for (int row = -1; row * size * 1.5 < 1.1; row++) for (int col = -1; col * wide < 1.1; col++) {
            double cu = col * wide + (Math.floorMod(row, 2) == 0 ? 0 : wide / 2), cv = row * size * 1.5;
            float light = (float) Math.pow(0.5 + 0.5 * Math.sin((cu + cv) * 5 - t * 3), 3);
            for (int s = 0; s < 3; s++) { // drei Kanten je Wabe genügen, die anderen zeichnen die Nachbarn
                double a = Math.PI / 6 + s * Math.PI / 3, b = a + Math.PI / 3;
                double u0 = cu + Math.cos(a) * size, v0 = cv + Math.sin(a) * size, u1 = cu + Math.cos(b) * size, v1 = cv + Math.sin(b) * size;
                if (Math.min(Math.min(u0, u1), Math.min(v0, v1)) < -0.001 || Math.max(Math.max(u0, u1), Math.max(v0, v1)) > 1.001) continue;
                line(o.add(du.multiply(u0)).add(dv.multiply(v0)), o.add(du.multiply(u1)).add(dv.multiply(v1)), 0.012 + 0.01 * light, Ui.mix(color, second, light), Math.min(1, 0.35f + base + 0.6f * light));
            }
        }
    }

    /**
     * Rahmen entlang jeder Kante der Form (Treppe = zwei Kästen). Stile: Linie, Energie (Farbverlauf läuft die Kanten
     * entlang, Flächen schimmern innen), Neon (doppelter Schein), Striche (wandern), Ecken, Puls, Regenbogen.
     */
    private void outline(MinecraftClient client, BlockPos pos) {
        var shape = client.world.getBlockState(pos).getOutlineShape(client.world, pos);
        if (shape.isEmpty()) return;
        String style = settings.get("blockoutline.style");
        int first = settings.color("blockoutline.color"), second = settings.color("blockoutline.color2");
        double width = 0.0075 * settings.number("blockoutline.width") / 100;
        boolean glow = settings.on("blockoutline.glow");
        double t = (System.currentTimeMillis() % 1_000_000L) / 1000.0;
        Vec3d centre = Vec3d.ofCenter(pos);
        // nur die angesehene Seite (Ziel „face“) und eine feine Tönung innen
        net.minecraft.util.math.Direction side = settings.get("blockoutline.target").equals("face") && client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit ? hit.getSide() : null;
        Box local = shape.getBoundingBox();
        double plane = side == null ? 0 : side.getDirection() == net.minecraft.util.math.Direction.AxisDirection.POSITIVE ? local.getMax(side.getAxis()) : local.getMin(side.getAxis());
        float tint = settings.number("blockoutline.tint") / 100f;
        if (tint > 0) {
            Box box = local.offset(pos).expand(0.003);
            Vec3d[] c = new Vec3d[8];
            for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
            if (side == null) for (int[] q : CUBE_FACES) quad(c[q[0]], c[q[1]], c[q[2]], c[q[3]], first, tint, tint);
            else {
                int axis = side.getAxis() == net.minecraft.util.math.Direction.Axis.X ? 1 : side.getAxis() == net.minecraft.util.math.Direction.Axis.Y ? 2 : 4;
                int b1 = axis == 1 ? 2 : 1, b2 = axis == 4 ? 2 : 4, base = side.getDirection() == net.minecraft.util.math.Direction.AxisDirection.POSITIVE ? axis : 0;
                quad(c[base], c[base | b1], c[base | b1 | b2], c[base | b2], first, tint, tint);
            }
        }
        if (style.equals("energy")) { // Flächen leicht nach innen versetzt, schimmern im Takt
            Box box = shape.getBoundingBox().offset(pos).expand(0.002);
            Vec3d[] c = new Vec3d[8];
            for (int i = 0; i < 8; i++) c[i] = new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
            for (int f = 0; f < CUBE_FACES.length; f++) {
                int[] q = CUBE_FACES[f];
                float shimmer = 0.06f + 0.05f * (float) Math.sin(t * 2.6 + f * 1.1);
                quad(c[q[0]], c[q[1]], c[q[2]], c[q[3]], Ui.mix(first, second, 0.5f + 0.5f * (float) Math.sin(t + f)), shimmer, shimmer * 0.5f);
            }
        }
        int[] index = {0};
        shape.forEachEdge((x1, y1, z1, x2, y2, z2) -> {
            if (side != null) {
                var axis = side.getAxis();
                if (Math.abs(axis.choose(x1, y1, z1) - plane) > 1e-4 || Math.abs(axis.choose(x2, y2, z2) - plane) > 1e-4) return;
            }
            Vec3d a = new Vec3d(pos.getX() + x1, pos.getY() + y1, pos.getZ() + z1), b = new Vec3d(pos.getX() + x2, pos.getY() + y2, pos.getZ() + z2);
            Vec3d out = a.add(b).multiply(0.5).subtract(centre).multiply(0.004); // minimal nach außen gegen Flimmern
            a = a.add(out);
            b = b.add(out);
            int edge = index[0]++;
            switch (style) {
                case "energy" -> { // Abschnitte mit wanderndem Farbverlauf, heller Kern, breiter Schein
                    int parts = 8;
                    for (int k = 0; k < parts; k++) {
                        Vec3d from = a.lerp(b, k / (double) parts), to = a.lerp(b, (k + 1) / (double) parts);
                        float wave = 0.5f + 0.5f * (float) Math.sin((k / (double) parts + edge * 0.37) * Math.PI * 2 - t * 3.2);
                        int color = Ui.mix(first, second, wave);
                        line(from, to, width * 5, color, 0.14f + 0.1f * wave);
                        line(from, to, width * 1.3, Ui.mix(color, 0xFFFFFF, 0.35f * wave), 0.95f);
                    }
                }
                case "neon" -> {
                    line(a, b, width * 7, first, 0.09f);
                    line(a, b, width * 3.5, first, 0.25f);
                    line(a, b, width * 0.9, Ui.mix(first, 0xFFFFFF, 0.6f), 1f);
                }
                case "dashed" -> { // Striche laufen die Kante entlang
                    double length = a.distanceTo(b), dash = 0.12, shift = (t * 0.35) % (dash * 2);
                    for (double d = -shift; d < length; d += dash * 2) {
                        double from = Math.max(0, d), to = Math.min(length, d + dash);
                        if (to > from) line(a.lerp(b, from / length), a.lerp(b, to / length), width * 1.2, first, 1f);
                    }
                }
                case "corners" -> { // nur Ecken: je Kante ein Stück an beiden Enden
                    double length = a.distanceTo(b), part = Math.min(0.22, length * 0.3) / Math.max(1e-4, length);
                    line(a, a.lerp(b, part), width * 1.6, first, 1f);
                    line(b, b.lerp(a, part), width * 1.6, first, 1f);
                    if (glow) {
                        line(a, a.lerp(b, part), width * 5, first, 0.15f);
                        line(b, b.lerp(a, part), width * 5, first, 0.15f);
                    }
                }
                case "breathe" -> {
                    float beat = 0.5f + 0.5f * (float) Math.sin(t * 4);
                    line(a, b, width * (3 + 4 * beat), first, 0.1f + 0.15f * beat);
                    line(a, b, width, Ui.mix(first, 0xFFFFFF, 0.3f * beat), 1f);
                }
                case "gradient", "pastel" -> { // Farbverlauf über den Block (Ecke zu Ecke), wandert langsam; Pastell: weiche Regenbogentöne
                    boolean pastel = style.equals("pastel");
                    for (int k = 0; k < 6; k++) {
                        Vec3d from = a.lerp(b, k / 6.0), to = a.lerp(b, (k + 1) / 6.0), mid = from.lerp(to, 0.5).subtract(Vec3d.of(pos));
                        double along = (mid.x + mid.y + mid.z) / 3 + t * 0.15;
                        int color = pastel ? java.awt.Color.HSBtoRGB((float) (along % 1), 0.38f, 1f) & 0xFFFFFF
                            : Ui.mix(first, second, 0.5f + 0.5f * (float) Math.sin(along * Math.PI * 2));
                        if (glow) line(from, to, width * 4, color, 0.14f);
                        line(from, to, width, color, 1f);
                    }
                }
                case "rainbow" -> {
                    int color = java.awt.Color.HSBtoRGB((float) ((t * 0.25 + edge * 0.08) % 1), 0.75f, 1f) & 0xFFFFFF;
                    if (glow) line(a, b, width * 4, color, 0.16f);
                    line(a, b, width, color, 1f);
                }
                default -> {
                    if (glow) line(a, b, width * 4, first, 0.16f);
                    line(a, b, width, Ui.mix(first, 0xFFFFFF, 0.15f), 1f);
                }
            }
        });
    }

    /** Die gerade geöffnete Truhe: sanft atmender Rahmen und Schein, solange das Fenster offen ist */
    private void chest(MinecraftClient client, long now) {
        BlockPos pos = ChestView.opened();
        if (pos == null) return;
        var shape = client.world.getBlockState(pos).getOutlineShape(client.world, pos);
        if (shape.isEmpty()) return;
        int color = settings.color("chestview.color");
        float breathe = 0.6f + 0.4f * (float) Math.sin(now / 320.0);
        shape.forEachEdge((x1, y1, z1, x2, y2, z2) -> {
            Vec3d a = new Vec3d(pos.getX() + x1, pos.getY() + y1, pos.getZ() + z1), b = new Vec3d(pos.getX() + x2, pos.getY() + y2, pos.getZ() + z2);
            line(a, b, 0.04, color, 0.18f * breathe);
            line(a, b, 0.012, Ui.mix(color, 0xFFFFFF, 0.5f), 0.9f * breathe);
        });
        orb(Vec3d.ofCenter(pos).add(0, 0.3, 0), 0.9, color, 0.12f * breathe);
    }

    /* ---------- Umgebung: Würfelfeld, schwebende Formen, Neonlinien, Glühwürmchen, Schmetterlinge ---------- */

    /** Farbe je Modul: Akzent (Thema), eigene Farbe oder zufällig je Teil */
    private int themed(String module, int index) {
        String mode = settings.get(module + ".colormode");
        if (mode.equals("random")) return java.awt.Color.HSBtoRGB(((index * 0.6180339f) % 1f), 0.55f, 1f) & 0xFFFFFF;
        return mode.equals("accent") ? settings.color(Catalog.ACCENT.key()) : settings.color(module + ".color");
    }

    /** Zufallszahl 0..1 je Teil (fest, ohne Speicher) */
    private static double hash(int i, int salt) {
        long h = (i * 0x9E3779B97F4A7C15L) ^ (salt * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Ein schwebender Würfel: Ort beim Erscheinen, Drift je Sekunde, Größe, Drehachse und -tempo, Lebensdauer */
    private record SkyCube(Vec3d at, Vec3d drift, double size, double spin, double tilt, long born, long life, int seed) {}
    private final List<SkyCube> skyCubes = new ArrayList<>();
    private long skyCubeSpawned;

    /**
     * Würfelfeld „Himmel“: weiche, gläserne Würfel verteilt in der Luft und am Himmel um dich, verschieden groß. Sie tauchen
     * nach und nach auf (wachsen und blenden ein), treiben langsam, drehen sich gemächlich und vergehen wieder.
     */
    private void skyCubes(MinecraftClient client, float tickDelta, long now) {
        Vec3d base = client.player.getLerpedPos(tickDelta);
        int wanted = Math.max(1, Math.round(settings.number("cubefield.count")));
        double range = settings.number("cubefield.cfrange"), scale = settings.number("cubefield.size") / 100.0;
        skyCubes.removeIf(c -> now - c.born() > c.life() || horizontal(c.at(), base) > range + 8);
        if (skyCubes.size() < wanted && now - skyCubeSpawned > 180) { // einzeln nachfüllen, nie eine ganze Welle auf einmal
            skyCubeSpawned = now;
            double a = random.nextDouble() * Math.PI * 2, r = 3 + Math.sqrt(random.nextDouble()) * (range - 3);
            Vec3d at = base.add(Math.cos(a) * r, 1.5 + random.nextDouble() * (4 + range * 0.5), Math.sin(a) * r);
            Vec3d drift = new Vec3d(random.nextGaussian() * 0.08, 0.02 + random.nextDouble() * 0.05, random.nextGaussian() * 0.08);
            double size = (0.2 + Math.pow(random.nextDouble(), 1.4) * 0.6) * scale;
            skyCubes.add(new SkyCube(at, drift, size, (random.nextDouble() - 0.5) * 0.7, random.nextDouble() * Math.PI, now,
                7000 + random.nextInt(8000), random.nextInt(100000)));
        }
        for (SkyCube c : skyCubes) {
            double age = (now - c.born()) / 1000.0, life = c.life() / 1000.0;
            float in = (float) Math.min(1, age / 1.4), out = (float) Math.min(1, (life - age) / 1.8);
            float fade = in * in * (3 - 2 * in) * out;
            double grow = 0.55 + 0.45 * (1 - Math.pow(1 - Math.min(1, age / 1.1), 3)); // wächst beim Erscheinen sanft auf
            Vec3d p = c.at().add(c.drift().multiply(age)).add(0, Math.sin(age * 0.8 + c.seed() % 7) * 0.12, 0);
            double near = p.distanceTo(eye) - c.size() * 2;
            if (near < 1) continue;
            fade *= (float) Math.min(1, (near - 1) / 2.5); // ganz nah nicht vor der Kamera
            int tone = themed("cubefield", c.seed());
            glassCube(p, c.size() * grow, age * c.spin() + c.seed(), c.tilt() + age * c.spin() * 0.4, tone, fade);
        }
    }

    private static double horizontal(Vec3d a, Vec3d b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** Würfelfeld: gläserne Würfel springen und drehen sich in einem Ring um den Spieler */
    private void cubeField(MinecraftClient client, float tickDelta, long now) {
        if (!settings.get("cubefield.layout").equals("cfring")) {
            skyCubes(client, tickDelta, now);
            return;
        }
        Vec3d base = client.player.getLerpedPos(tickDelta);
        int count = Math.max(1, Math.round(settings.number("cubefield.count")));
        double size = settings.number("cubefield.size") / 100.0 * 0.22, t = now / 1000.0;
        // ruhiger Ring: gleicher Abstand, gleiche Größe, eine weiche Welle läuft reihum, alle drehen im selben Takt
        for (int i = 0; i < count; i++) {
            double slot = Math.PI * 2 * i / count, angle = slot + t * 0.25;
            Vec3d p = base.add(Math.cos(angle) * 2.6, 0.9 + Math.sin(t * 1.4 - slot * 2) * 0.22 + size, Math.sin(angle) * 2.6);
            double near = p.distanceTo(eye) - size * 2;
            if (near < 1.2) continue;
            glassCube(p, size, t * 0.9 + slot, 0.55, themed("cubefield", i), (float) Math.min(1, (near - 1.2) / 2.5));
        }
    }

    private record Firefly(Vec3d home, long born, long life, int seed) {}
    private final List<Firefly> fireflies = new ArrayList<>();
    private long fireflySpawned;

    /** Glühwürmchen: tauchen nach und nach um den Spieler auf, schwirren weich umher, blinken und verglühen */
    private void fireflies(MinecraftClient client, float tickDelta, long now) {
        Vec3d base = client.player.getLerpedPos(tickDelta);
        long delay = Math.round(settings.number("fireflies.spawndelay"));
        if (now - fireflySpawned > delay && fireflies.size() < 80) {
            fireflySpawned = now;
            fireflies.add(new Firefly(base.add((random.nextDouble() - 0.5) * 12, random.nextDouble() * 3, (random.nextDouble() - 0.5) * 12), now, 4000 + random.nextInt(4000), random.nextInt(100000)));
        }
        fireflies.removeIf(f -> now - f.born() > f.life() || f.home().squaredDistanceTo(base) > 30 * 30);
        boolean glow = settings.on("fireflies.glow"), trail = settings.on("fireflies.darktrail");
        for (Firefly f : fireflies) {
            double age = (now - f.born()) / 1000.0;
            float fade = (float) Math.min(1, Math.min(age * 2, (f.life() / 1000.0 - age) * 1.5));
            float blink = fade * (float) (0.55 + 0.45 * Math.sin(age * 3.1 + f.seed() % 17));
            int tone = themed("fireflies", f.seed());
            if (trail) { // kurzer, dunkler Schweif aus den vorigen Stellen der Flugbahn
                Vec3d previous = fireflyAt(f, age);
                for (int k = 1; k <= 6; k++) {
                    Vec3d point = fireflyAt(f, age - k * 0.07);
                    line(previous, point, 0.02 * (1 - k / 7.0), Ui.mix(tone, 0x000000, 0.65f), 0.5f * fade * (1 - k / 7f));
                    previous = point;
                }
            }
            Vec3d p = fireflyAt(f, age);
            if (glow) orb(p, 0.45, tone, 0.4f * blink);
            orb(p, 0.1, Ui.mix(tone, 0xFFFFFF, 0.6f), blink);
        }
    }

    private static Vec3d fireflyAt(Firefly f, double age) {
        int s = f.seed();
        return f.home().add(Math.sin(age * 0.9 + s % 13) * 0.9 + Math.sin(age * 2.1 + s % 7) * 0.25, Math.sin(age * 1.3 + s % 11) * 0.35,
            Math.cos(age * 0.8 + s % 19) * 0.9 + Math.cos(age * 1.9 + s % 5) * 0.25);
    }

    /**
     * Schmetterlinge der Leere: jeder hat seinen festen Platz auf einem Block. Läuft man weiter, verblassen die zu weit
     * entfernten und am Rand der Reichweite tauchen neue auf (vorher wurden alle 2 s alle Plätze neu gewürfelt: sie sprangen).
     */
    private record Butterfly(Vec3d spot, long born, int seed) {}
    private final List<Butterfly> butterflyList = new ArrayList<>();
    private long butterflyScan;
    private String previousButterflyStyle = "";
    private static final net.minecraft.util.Identifier WING = net.minecraft.util.Identifier.of("whitevisuals", "textures/effect/wing.png");

    /** Oberkante des nächsten festen Blocks mit Luft darüber, bis 7 Blöcke über und unter der eigenen Höhe (auch in Höhlen und Häusern) */
    private static int standHeight(net.minecraft.client.world.ClientWorld world, int x, int feet, int z) {
        for (int k = 0; k < 15; k++) {
            int y = feet + (k % 2 == 0 ? -k / 2 : k / 2 + 1);
            BlockPos below = new BlockPos(x, y - 1, z);
            if (world.getBlockState(below).isSideSolidFullSquare(world, below, net.minecraft.util.math.Direction.UP) && world.getBlockState(below.up()).getCollisionShape(world, below.up()).isEmpty()
                && world.getFluidState(below.up()).isEmpty()) return y;
        }
        return Integer.MIN_VALUE;
    }

    private void butterflies(MinecraftClient client, long now) {
        int radius = Math.round(settings.number("butterflies.radius")), wanted = Math.round(settings.number("butterflies.density"));
        Vec3d feet = client.player.getEntityPos();
        String style = settings.get("butterflies.style");
        if (!style.equals(previousButterflyStyle)) {
            butterflyList.clear();
            butterflyScan = 0;
            previousButterflyStyle = style;
        }
        boolean aura = style.equals("aura"), prism = style.equals("bfprismatic");
        boolean glass = style.equals("bfglass") || prism;
        double rate = settings.number("butterflies.spawnrate") / 100.0;
        if (!aura && now - butterflyScan > 250 / rate) {
            butterflyScan = now;
            butterflyList.removeIf(b -> b.spot().squaredDistanceTo(feet) > (radius + 4.0) * (radius + 4.0));
            // nach und nach auffüllen (je Suche höchstens 4), damit beim Laufen keine Welle auf einmal erscheint
            for (int tries = 0; tries < Math.max(1, Math.round(12 * rate)) && butterflyList.size() < wanted; tries++) {
                int x = (int) Math.floor(feet.x) + random.nextInt(radius * 2 + 1) - radius, z = (int) Math.floor(feet.z) + random.nextInt(radius * 2 + 1) - radius;
                int y = glass ? 0 : standHeight(client.world, x, (int) Math.floor(feet.y), z);
                if (y == Integer.MIN_VALUE || (x - feet.x) * (x - feet.x) + (z - feet.z) * (z - feet.z) > radius * radius) continue;
                Vec3d spot = new Vec3d(x + 0.2 + random.nextDouble() * 0.6, y + 0.02, z + 0.2 + random.nextDouble() * 0.6);
                if (glass) { // Glasfalter fliegen frei in der Luft, auch in Höhlen
                    spot = new Vec3d(spot.x, feet.y + 0.4 + random.nextDouble() * 5, spot.z);
                    if (!client.world.getBlockState(BlockPos.ofFloored(spot)).isAir()) continue;
                }
                boolean taken = false;
                for (Butterfly b : butterflyList) if (b.spot().squaredDistanceTo(spot) < 1.2) taken = true;
                if (!taken) butterflyList.add(new Butterfly(spot, now, random.nextInt(1 << 20)));
            }
            while (butterflyList.size() > wanted) butterflyList.remove(butterflyList.size() - 1);
        }
        boolean voidLook = !settings.get("butterflies.style").equals("normal");
        int color = voidLook ? Ui.mix(settings.color("butterflies.color"), 0x9FD8FF, 0.6f) : settings.color("butterflies.color");
        double t = now / 1000.0, size = settings.number("butterflies.size") / 100.0 * (aura ? 1.6 : 1); // Aura-Falter nah am Spieler: größer
        if (glass) {
            glassButterflies(client, now, size, settings.color("butterflies.color"), feet, radius, prism);
            return;
        }
        VertexConsumer wings = consumers.getBuffer(RenderLayers.entityTranslucentEmissive(WING));
        List<Vec3d[]> bodies = new ArrayList<>(); // Körper und Schein danach in der Leuchtschicht (Schichtwechsel beendet den Flügel-Puffer)
        List<float[]> bodyStyle = new ArrayList<>();
        // Aura: feste Zahl Falter kreist um dich (Radius auraradius), jeder auf eigener Bahn und Höhe; sonst sitzen sie in der Welt
        List<double[]> poses = new ArrayList<>(); // x, y, z, yaw, flap, fade, seed
        if (aura) {
            Vec3d centre = client.player.getLerpedPos(client.getRenderTickCounter().getTickProgress(true));
            int count = Math.max(2, wanted / 5);
            double ring = settings.number("butterflies.auraradius") / 10.0;
            for (int i = 0; i < count; i++) {
                double dir = i % 2 == 0 ? 1 : -1, speed = 0.55 + hash(i, 5) * 0.4;
                double an = t * speed * dir + i * Math.PI * 2 / count, r = ring * (0.8 + 0.35 * hash(i, 6)) * (1 + 0.1 * Math.sin(t * 1.3 + i));
                double y = centre.y + 0.4 + 1.4 * hash(i, 7) + 0.25 * Math.sin(t * 1.7 + i * 2);
                double yaw = an + dir * Math.PI / 2;
                Vec3d spot = new Vec3d(centre.x + Math.cos(an) * r, y, centre.z + Math.sin(an) * r);
                double close = Math.max(0, Math.min(1, (spot.distanceTo(eye) - 0.9) / 0.6)); // nichts direkt vor den Augen
                if (close > 0) poses.add(new double[] {spot.x, spot.y, spot.z, yaw, 0.15 + 0.38 * (1 - Math.cos(t * (12 + hash(i, 3) * 3) + i)), close, i * 7919});
            }
        } else for (Butterfly b : butterflyList) {
            if (b.spot().squaredDistanceTo(eye) > 56 * 56) continue;
            int i = b.seed();
            double dist = Math.sqrt(b.spot().squaredDistanceTo(feet.x, b.spot().y, feet.z));
            float fade = (float) Math.min(Math.min(1, (now - b.born()) / 900.0), Math.min(1, (radius + 4 - dist) / 3)); // weich ein- und ausblenden
            if (fade <= 0.01f) continue;
            // sitzt meist mit langsamem Flügelatmen, hebt ab und zu ab und flattert im Kreis über seinem Platz
            double cycle = (t / (7 + hash(i, 1) * 6) + hash(i, 2)) % 1.0, lift = cycle > 0.78 ? Math.sin((cycle - 0.78) / 0.22 * Math.PI) : 0;
            double circle = t * 2.2 + i;
            Vec3d spot = b.spot().add(Math.cos(circle) * lift * 0.5, lift * 0.9 + 0.03, Math.sin(circle) * lift * 0.5);
            double yaw = lift > 0 ? circle + Math.PI / 2 : hash(i, 3) * Math.PI * 2;
            double flap = lift > 0 ? 0.15 + 0.75 * Math.abs(Math.sin(t * 16 + i)) : 0.75 + 0.45 * Math.sin(t * 1.6 + i); // sitzend: Flügel öffnen und schließen ruhig (ganz zu wären sie von oben unsichtbar)
            poses.add(new double[] {spot.x, spot.y, spot.z, yaw, flap, fade, i});
        }
        for (double[] pose : poses) {
            int i = (int) pose[6];
            float fade = (float) pose[5];
            double yaw = pose[3], flap = pose[4];
            Vec3d p = new Vec3d(pose[0], pose[1], pose[2]);
            Vec3d along = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw)), side = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
            double w = 0.22 * size, h = 0.2 * size;
            int tone = Ui.mix(color, settings.color("butterflies.color2"), (float) hash(i, 4));
            for (int s2 = -1; s2 <= 1; s2 += 2) {
                Vec3d out = side.multiply(s2 * Math.cos(flap) * w).add(0, Math.sin(flap) * w, 0);
                Vec3d front = p.add(along.multiply(h)), back = p.add(along.multiply(-h));
                wingQuad(wings, front, front.add(out), back.add(out), back, tone, fade);
            }
            Vec3d[] body = {p, p.add(along.multiply(h * 0.7)), p.add(along.multiply(-h * 0.8)), null, null, null, null};
            for (int s2 = -1, n = 3; s2 <= 1; s2 += 2, n += 2) { // Flügelspitzen für den Leuchtrand („void“)
                Vec3d out = side.multiply(s2 * Math.cos(flap) * w).add(0, Math.sin(flap) * w, 0);
                body[n] = p.add(along.multiply(h)).add(out);
                body[n + 1] = p.add(along.multiply(-h)).add(out);
            }
            bodies.add(body);
            bodyStyle.add(new float[] {fade, Float.intBitsToFloat(tone)});
        }
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
        for (int k = 0; k < bodies.size(); k++) {
            Vec3d[] body = bodies.get(k);
            float fade = bodyStyle.get(k)[0];
            line(body[1], body[2], 0.011 * size, 0x14101C, 0.9f * fade); // Körper
            int tone = Float.floatToRawIntBits(bodyStyle.get(k)[1]);
            orb(body[0], 0.18 * size, tone, 0.14f * fade);
            if (voidLook) { // Leere-Falter: jeder Flügel leuchtet von innen, weiter Schein
                int rim = Ui.mix(tone, 0xFFFFFF, 0.75f);
                for (int n = 3; n <= 5; n += 2) {
                    Vec3d wing = body[0].add(body[n]).add(body[n + 1]).multiply(1 / 3.0);
                    orb(wing, 0.16 * size, rim, 0.45f * fade);
                }
                orb(body[0], 0.45 * size, tone, 0.18f * fade);
                // Lichtstaub löst sich von den Flügelspitzen und sinkt
                if (settings.on("butterflies.sparks")) for (int n = 3; n <= 5; n += 2) {
                    double p = (t * 0.9 + k * 0.37 + n * 0.21) % 1;
                    orb(body[n].add((hash(k, n) - 0.5) * 0.12, -p * 0.28 * size, (hash(k, n + 9) - 0.5) * 0.12), 0.022 * size * (1 - p * 0.5), rim, (float) (Math.sin(Math.PI * p) * 0.9) * fade);
                }
            }
        }
    }

    /** Umriss eines Flügels (längs, seitlich), oberer und unterer Teil; aus Vierecken gefächert */
    private static final double[][] GLASS_WING = {{0.05, 0, 0.75, 0.2, 1.0, 0.62, 0.8, 1.0, 0.35, 0.9, 0.02, 0.35}, {0, 0.02, -0.1, 0.5, -0.42, 0.72, -0.78, 0.55, -0.72, 0.18, -0.2, 0}};

    /** Glasfalter: leuchtende Flügel aus Eis, darum ein feiner, eckiger Lichtrahmen; jeder zieht seine eigene Schleife durch die Luft */
    private void glassButterflies(MinecraftClient client, long now, double size, int color, Vec3d feet, int radius, boolean prism) {
        double t = now / 1000.0;
        int ice = Ui.mix(color, 0xE8FBFF, 0.55f);
        for (Butterfly b : butterflyList) {
            int i = b.seed();
            double s = 0.2 * size * (0.75 + 0.6 * hash(i, 4)), speed = 0.35 + 0.35 * hash(i, 1), a = t * speed + hash(i, 2) * 20;
            double reach = 1.2 + 1.6 * hash(i, 3);
            Vec3d p = b.spot().add(Math.sin(a) * reach, 0.45 * Math.sin(a * 2.3 + i) + 0.08 * Math.sin(t * 9 + i), Math.cos(a * 0.8) * reach);
            if (prism && !client.world.getBlockState(BlockPos.ofFloored(p)).isAir()) continue;
            double dist = Math.sqrt(b.spot().squaredDistanceTo(feet.x, b.spot().y, feet.z)), close = p.distanceTo(eye);
            float fade = (float) (Math.min(1, (now - b.born()) / 900.0) * Math.max(0, Math.min(1, (radius + 4 - dist) / 3)) * Math.min(1, Math.max(0, (close - 0.8) / 1.2)));
            if (fade < 0.02f || outside(p.x, p.y, p.z, s * 3)) continue;
            Vec3d along = new Vec3d(Math.cos(a) * reach, 0.25, -Math.sin(a * 0.8) * 0.8 * reach).normalize(), side = along.crossProduct(new Vec3d(0, 1, 0)).normalize(), rise = side.crossProduct(along);
            double flap = 0.1 + 1.0 * Math.abs(Math.sin(t * (7 + 3 * hash(i, 5)) + i));
            for (int wing = -1; wing <= 1; wing += 2) {
                Vec3d out = side.multiply(wing * Math.cos(flap)).add(rise.multiply(Math.sin(flap)));
                for (double[] shape : GLASS_WING) {
                    int points = shape.length / 2;
                    Vec3d[] edge = new Vec3d[points], frame = new Vec3d[points];
                    for (int k = 0; k < points; k++) {
                        edge[k] = p.add(along.multiply(shape[k * 2] * s)).add(out.multiply(shape[k * 2 + 1] * s));
                        frame[k] = p.add(along.multiply(shape[k * 2] * s * 1.45)).add(out.multiply(shape[k * 2 + 1] * s * 1.45));
                    }
                    int wingColor = prism ? Ui.mix(color, settings.color("butterflies.color2"),
                        (float) (0.5 + 0.5 * Math.sin(t * 3 + wing + hash(i, 8) * 6))) : ice;
                    for (int k = 1; k + 1 < points; k++) {
                        int facet = Ui.mix(wingColor, 0xFFFFFF, k / (float) points * (prism ? 0.42f : 1f));
                        quad(edge[0], edge[0], edge[k], edge[k + 1], facet, 0.85f * fade, 0.6f * fade);
                        if (prism && close < 14) line(edge[0], edge[k], 0.009 * size, facet, 0.75f * fade);
                    }
                    if (close < 14) for (int k = 1; k + 1 < points; k++) {
                        line(frame[k], frame[k + 1], 0.011 * size, prism ? wingColor : 0xFFFFFF, 0.55f * fade);
                    }
                }
            }
            line(p.add(along.multiply(s * 0.35)), p.subtract(along.multiply(s * 0.45)), 0.014 * size, 0xFFFFFF, 0.9f * fade);
            orb(p, s * 2.6, color, 0.22f * fade);
            orb(p, s * 1.1, ice, 0.3f * fade);
        }
    }

    /** Flügel mit Textur: a = Ansatz vorn, b = Spitze vorn, c = Spitze hinten, d = Ansatz hinten; beide Seiten sichtbar */
    private void wingQuad(VertexConsumer wings, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, float alpha) {
        Vec3d[] q = {a, b, c, d};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        int al = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        for (int side = 0; side < 2; side++) for (int k = 0; k < 4; k++) {
            int n = side == 0 ? k : 3 - k;
            Vec3d v = q[n];
            wings.vertex(entry, (float) (v.x - eye.x), (float) (v.y - eye.y), (float) (v.z - eye.z)).color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, al)
                .texture(uv[n][0], uv[n][1]).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0, 1, 0);
        }
    }

    /* ---------- Bogen-Spannung: Energiefäden beim Spannen, Lichtstoß beim Loslassen ---------- */

    private record Pulse(Vec3d at, Vec3d dir, long born) {}
    private final List<Pulse> bowPulses = new ArrayList<>();
    private float lastPull;

    private void bowCharge(MinecraftClient client, float tickDelta, long now) {
        boolean first = client.options.getPerspective().isFirstPerson();
        var player = client.player;
        int color = settings.color("bowcharge.color");
        float bright = settings.number("bowcharge.brightness") / 100f;
        double size = settings.number("bowcharge.size") / 100.0;
        int strands = Math.round(settings.number("bowcharge.strands"));
        long pulseTime = Math.round(settings.number("bowcharge.pulseduration"));
        if (settings.on("bowcharge.thirdperson")) {
            for (Entity e : near) {
                if (!(e instanceof net.minecraft.entity.player.PlayerEntity other) || other == player) continue;
                float pull = pull(other);
                if (pull > 0) bowStrands(other.getLerpedPos(tickDelta).add(0, other.getHeight() * 0.78, 0).add(other.getRotationVec(tickDelta).multiply(0.55)),
                    other.getRotationVec(tickDelta), pull, strands, size, color, bright, now);
            }
        }
        float pull = pull(player);
        Vec3d look = player.getRotationVec(tickDelta);
        Vec3d hand = first ? eye.add(forward.multiply(0.7)).add(up.multiply(-0.05))
            : player.getLerpedPos(tickDelta).add(0, player.getHeight() * 0.78, 0).add(look.multiply(0.55));
        // Ich-Sicht: Ring um das Fadenkreuz (Hud.bowRing), hier nur die dritte Person
        if (pull > 0 && !first && settings.on("bowcharge.thirdperson")) bowStrands(hand, look, pull, strands, size, color, bright, now);
        if (pull == 0 && lastPull > 0.2f && !first && settings.on("bowcharge.pulse")) bowPulses.add(new Pulse(hand, look, now));
        lastPull = pull;
        bowPulses.removeIf(p -> now - p.born() > pulseTime);
        for (Pulse p : bowPulses) {
            double k = (now - p.born()) / (double) pulseTime;
            float fade = (float) (1 - k) * bright;
            Vec3d centre = p.at().add(p.dir().multiply(0.4 + k * 2.5));
            Vec3d a = p.dir().crossProduct(new Vec3d(0, 1, 0));
            if (a.lengthSquared() < 1e-6) a = new Vec3d(1, 0, 0);
            a = a.normalize();
            Vec3d b = a.crossProduct(p.dir()).normalize();
            double r = (0.15 + k * 0.9) * size;
            Vec3d previous = null;
            for (int i = 0; i <= 32; i++) {
                double an = Math.PI * 2 * i / 32;
                Vec3d point = centre.add(a.multiply(Math.cos(an) * r)).add(b.multiply(Math.sin(an) * r));
                if (previous != null) {
                    line(previous, point, 0.05 * size, color, 0.25f * fade);
                    line(previous, point, 0.015 * size, Ui.mix(color, 0xFFFFFF, 0.6f), 0.9f * fade);
                }
                previous = point;
            }
            orb(centre, r * 1.4, color, 0.25f * fade);
        }
    }

    /** Spannung 0..1 eines Bogens oder einer Armbrust in der Hand; 0 = nicht gespannt */
    static float pull(LivingEntity entity) {
        if (!entity.isUsingItem()) return 0;
        var stack = entity.getActiveItem();
        int used = entity.getItemUseTime();
        if (stack.isOf(net.minecraft.item.Items.BOW)) return net.minecraft.item.BowItem.getPullProgress(used);
        if (stack.isOf(net.minecraft.item.Items.CROSSBOW)) return Math.min(1, used / 25f);
        return 0;
    }

    private void bowStrands(Vec3d hand, Vec3d look, float pull, int strands, double size, int color, float bright, long now) {
        Vec3d a = look.crossProduct(new Vec3d(0, 1, 0));
        if (a.lengthSquared() < 1e-6) a = new Vec3d(1, 0, 0);
        a = a.normalize();
        Vec3d b = a.crossProduct(look).normalize();
        double t = now / 1000.0, length = 0.6 * size;
        for (int s = 0; s < strands; s++) {
            double offset = Math.PI * 2 * s / strands + t * 3;
            Vec3d previous = null;
            for (int k = 0; k <= 12; k++) {
                double f = k / 12.0, twist = offset + f * 4 + Math.sin(t * 7 + s) * 0.3;
                double r = (0.16 * (1 - f) + 0.02) * size * (0.6 + pull * 0.6);
                Vec3d point = hand.add(look.multiply(-0.15 * size + f * length)).add(a.multiply(Math.cos(twist) * r)).add(b.multiply(Math.sin(twist) * r));
                if (previous != null) line(previous, point, 0.008 * size, Ui.mix(color, 0xFFFFFF, (float) f * 0.6f), pull * bright * (0.3f + 0.7f * (float) f));
                previous = point;
            }
        }
        orb(hand.add(look.multiply(length)), 0.12 * size * (0.5 + pull), color, 0.5f * pull * bright);
    }

    /* ---------- Treffer-Welle: Lichtring läuft vom Treffer über das Gelände ---------- */

    private record Wave(Vec3d at, long born) {}
    private final List<Wave> waves = new ArrayList<>();

    private void hitWaves(MinecraftClient client, long now) {
        double radius = settings.number("hitwave.radius"), speed = settings.number("hitwave.speed") / 100.0 * 14; // Blöcke je Sekunde
        float bright = settings.number("hitwave.brightness") / 100f;
        boolean pulse = settings.on("hitwave.blockpulse"), glow = settings.on("hitwave.glow");
        int color = settings.color("hitwave.color");
        waves.removeIf(w -> (now - w.born()) / 1000.0 * speed > radius);
        for (Wave w : waves) {
            double r = Math.max(0.3, (now - w.born()) / 1000.0 * speed);
            float fade = (float) (1 - r / radius) * bright;
            int segments = (int) Math.min(160, 24 + r * 6);
            Vec3d previous = null;
            for (int i = 0; i <= segments; i++) {
                double a = Math.PI * 2 * i / segments, x = w.at().x + Math.cos(a) * r, z = w.at().z + Math.sin(a) * r;
                int top = client.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
                double y = Math.abs(top - w.at().y) < 6 ? top + 0.04 : w.at().y; // dem Gelände folgen, große Sprünge nicht
                Vec3d point = new Vec3d(x, y, z);
                if (previous != null && previous.squaredDistanceTo(point) < 4) {
                    if (glow) line(previous, point, 0.18, color, 0.2f * fade);
                    line(previous, point, 0.05, Ui.mix(color, 0xFFFFFF, 0.5f), 0.9f * fade);
                }
                if (pulse && i % 3 == 0) { // Blockoberseite am Wellenkamm leuchtet kurz auf
                    double bx = Math.floor(x), bz = Math.floor(z);
                    quad(new Vec3d(bx, y + 0.01, bz), new Vec3d(bx + 1, y + 0.01, bz), new Vec3d(bx + 1, y + 0.01, bz + 1), new Vec3d(bx, y + 0.01, bz + 1), color, 0.16f * fade, 0.16f * fade);
                }
                previous = point;
            }
        }
    }

    /* ---------- TNT-Druckwelle: Ringe und Blitz, wenn TNT in der Nähe explodiert ---------- */

    private final java.util.Map<Integer, Vec3d> tntSeen = new java.util.HashMap<>();
    private final java.util.Map<Integer, Integer> tntFuse = new java.util.HashMap<>();
    private record Blast(Vec3d at, long born) {}
    private final List<Blast> blasts = new ArrayList<>();

    /** Pro Tick: TNT, das mit fast abgelaufener Zündschnur verschwindet, ist explodiert */
    private void tntTick(long now) {
        java.util.Map<Integer, Vec3d> current = new java.util.HashMap<>();
        java.util.Map<Integer, Integer> fuses = new java.util.HashMap<>();
        for (Entity entity : near) {
            if (entity instanceof net.minecraft.entity.TntEntity tnt) {
                current.put(tnt.getId(), tnt.getEntityPos());
                fuses.put(tnt.getId(), tnt.getFuse());
            }
        }
        for (var seen : tntSeen.entrySet()) {
            Integer fuse = tntFuse.get(seen.getKey());
            if (!current.containsKey(seen.getKey()) && fuse != null && fuse <= 3) blasts.add(new Blast(seen.getValue().add(0, 0.5, 0), now));
        }
        tntSeen.clear();
        tntSeen.putAll(current);
        tntFuse.clear();
        tntFuse.putAll(fuses);
        if (blasts.size() > 12) blasts.subList(0, blasts.size() - 12).clear();
    }

    private void blasts(MinecraftClient client, long now) {
        double strength = settings.number("tntwave.strength") / 100.0, radius = settings.number("tntwave.radius");
        long duration = Math.round(settings.number("tntwave.duration"));
        int color = settings.color("tntwave.color");
        blasts.removeIf(b -> now - b.born() > duration);
        for (Blast b : blasts) {
            double k = (now - b.born()) / (double) duration, ease = 1 - Math.pow(1 - k, 3), r = 0.5 + ease * radius;
            float fade = (float) (Math.pow(1 - k, 1.3) * Math.min(1, 0.4 + strength * 0.6));
            int hot = Ui.mix(color, 0xFFFFFF, 0.65f);
            // Blitz im Kern, dann ein nachglühender Feuerball
            orb(b.at(), (1.2 + 4.5 * strength) * (0.6 + ease), hot, (float) (0.95 * Math.pow(1 - k, 5)));
            orb(b.at(), (1 + 2.2 * strength) * (0.7 + ease * 0.6), color, (float) (0.5 * Math.pow(1 - k, 2.5)));
            // Druckfront am Boden: breites Band, innen auslaufend, vorn eine scharfe helle Kante; folgt dem Gelände
            int steps = (int) Math.min(120, 40 + r * 7);
            double band = (0.8 + 1.5 * strength) * (1 - k * 0.4), wall = (0.35 + 0.9 * strength) * Math.sin(Math.PI * Math.min(1, k * 1.15 + 0.12));
            Vec3d outer = null, inner = null;
            for (int i = 0; i <= steps; i++) {
                double a = Math.PI * 2 * i / steps, x = b.at().x + Math.cos(a) * r, z = b.at().z + Math.sin(a) * r;
                int top = standHeight(client.world, (int) Math.floor(x), (int) Math.floor(b.at().y), (int) Math.floor(z));
                double y = top == Integer.MIN_VALUE ? b.at().y - 0.45 : top + 0.05, back = Math.max(0, r - band);
                Vec3d o = new Vec3d(x, y, z), n = new Vec3d(b.at().x + Math.cos(a) * back, y, b.at().z + Math.sin(a) * back);
                if (outer != null && Math.abs(outer.y - y) < 2.5) {
                    quad(outer, o, n, inner, color, 0.5f * fade, 0);
                    quad(outer, o, o.add(0, wall, 0), outer.add(0, wall, 0), color, 0.42f * fade, 0); // aufgeworfene Luftwand
                    line(outer, o, 0.07 * (0.5 + strength * 0.5), hot, fade);
                }
                outer = o;
                inner = n;
            }
            // Kuppel: Längen- und Breitenkreise, am Rand heller (dort schaut man flach auf die Hülle)
            double dome = 0.5 + ease * radius * 0.72;
            float shell = (float) Math.pow(1 - k, 2.2) * 0.55f;
            for (int lat = 0; lat < 5; lat++) for (int i = 0; i < 40; i++) {
                double e0 = lat * Math.PI / 10, e1 = (lat + 1) * Math.PI / 10, a0 = Math.PI * 2 * i / 40, a1 = Math.PI * 2 * (i + 1) / 40;
                Vec3d p = b.at().add(Math.cos(a0) * Math.cos(e0) * dome, Math.sin(e0) * dome, Math.sin(a0) * Math.cos(e0) * dome), q = b.at().add(Math.cos(a1) * Math.cos(e0) * dome, Math.sin(e0) * dome, Math.sin(a1) * Math.cos(e0) * dome);
                Vec3d s = b.at().add(Math.cos(a1) * Math.cos(e1) * dome, Math.sin(e1) * dome, Math.sin(a1) * Math.cos(e1) * dome), u = b.at().add(Math.cos(a0) * Math.cos(e1) * dome, Math.sin(e1) * dome, Math.sin(a0) * Math.cos(e1) * dome);
                double rim = 1 - Math.abs(p.subtract(b.at()).normalize().dotProduct(eye.subtract(p).normalize()));
                float g = (float) (shell * rim * rim * strength);
                quad(p, q, s, u, Ui.mix(color, 0xFFFFFF, 0.35f), g, g);
            }
            // Staub und Funken, fest je Explosion
            Random dust = new Random(b.born());
            for (int i = 0; i < 46; i++) {
                double a = dust.nextDouble() * 6.28, d = r * (0.7 + 0.35 * dust.nextDouble()), lift = dust.nextDouble() * 1.4 * Math.sin(Math.PI * Math.min(1, k * 1.2));
                if (i % 2 == 0) orb(b.at().add(Math.cos(a) * d, lift - 0.3, Math.sin(a) * d), 0.35 + 0.6 * k, Ui.mix(color, 0xD8D2C8, 0.6f), 0.16f * fade);
                else {
                    Vec3d dir = new Vec3d(Math.cos(a), 0.3 + dust.nextDouble() * 0.9, Math.sin(a)).normalize(), head = b.at().add(dir.multiply(ease * radius * (0.5 + 0.5 * dust.nextDouble()))).add(0, -3.5 * k * k, 0);
                    line(head.subtract(dir.multiply(0.5 * (1 - k))), head, 0.05 * (1 - k) + 0.01, hot, fade);
                }
            }
        }
    }

    /* ---------- Eigenes Wetter: Niederschlag, Boden-Effekte, Blitze, Wolken ---------- */

    private record GroundHit(Vec3d at, long born, boolean snow) {}
    private final List<GroundHit> groundHits = new ArrayList<>();
    private record Bolt(Vec3d ground, long born, long seed) {}
    private final List<Bolt> bolts = new ArrayList<>();
    private long nextBolt;

    /** Regen oder Schnee selbst zeichnen: Säule um die Kamera, nur wo der Himmel frei ist, mit Wind und Spritzern am Boden */
    private void customWeather(MinecraftClient client, long now) {
        float rain = client.world.getRainGradient(1);
        if (rain <= 0.01f) return;
        int mode = Visuals.weather();
        boolean snow = mode == 3 || mode == 4 || mode < 0 && client.world.getBiome(client.player.getBlockPos()).value().getPrecipitation(client.player.getBlockPos(), client.world.getSeaLevel())
            == net.minecraft.world.biome.Biome.Precipitation.SNOW;
        double range = settings.number("weather.range"), fall = settings.number("weather.fallspeed") / 100.0 * (snow ? 2.5 : 14);
        double size = settings.number("weather.size") / 100.0, wind = settings.number("weather.windspeed") / 100.0 * (mode == 4 ? 3 : 1);
        double dirRad = Math.toRadians(settings.number("weather.winddir"));
        Vec3d windDir = new Vec3d(Math.cos(dirRad), 0, Math.sin(dirRad));
        int color = settings.color(snow ? "weather.snowcolor" : "weather.raincolor");
        boolean comet = !snow && settings.get("weather.rainlook").equals("raincomet");
        int count = (int) Math.round(range * range * (comet ? 0.9 : 1.6) * rain * Visuals.weatherIntensity());
        double t = now / 1000.0, height = 24;
        boolean ground = settings.on("weather.ground");
        for (int i = 0; i < count; i++) {
            double gx = Math.floor(eye.x) + (hash(i, 1) - 0.5) * range * 2, gz = Math.floor(eye.z) + (hash(i, 2) - 0.5) * range * 2;
            int top = client.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(gx), (int) Math.floor(gz));
            double phase = (t * fall / height + hash(i, 3)) % 1.0, y = eye.y + height / 2 - phase * height;
            if (y < top) { // gerade aufgekommen: Spritzer merken (je Tropfen höchstens einmal pro Fall)
                if (ground && phase - fall * 0.016 / height < (eye.y + height / 2 - top) / height && groundHits.size() < 300 && hash(i, 6) < 0.25)
                    groundHits.add(new GroundHit(new Vec3d(gx, top + 0.02, gz), now, snow));
                continue;
            }
            Vec3d drift = windDir.multiply(wind * (1 - phase) * 3);
            Vec3d p = new Vec3d(gx, y, gz).add(drift);
            if (snow) {
                p = p.add(Math.sin(t * 1.3 + i) * 0.3, 0, Math.cos(t * 1.1 + i) * 0.3);
                orb(p, 0.13 * size, color, 0.9f);
                orb(p, 0.05 * size, 0xFFFFFF, 1f);
            } else {
                Vec3d tail = p.add(windDir.multiply(-wind * 0.25)).add(0, 0.55 * size, 0);
                if (comet) {
                    Vec3d streak = p.lerp(tail, 1.6);
                    line(streak, p, 0.035 * size, color, 0.32f);
                    line(tail, p, 0.014 * size, Ui.mix(color, 0xFFFFFF, 0.65f), 0.72f);
                    if (hash(i, 8) < 0.22 && p.squaredDistanceTo(eye) < 144) orb(p, 0.13 * size, color, 0.28f);
                } else line(tail, p, 0.02 * size, color, 0.6f);
            }
        }
        long groundTime = Math.round(settings.number("weather.groundtime"));
        double groundSize = settings.number("weather.groundsize") / 100.0;
        groundHits.removeIf(g -> now - g.born() > groundTime);
        for (GroundHit g : groundHits) {
            double k = (now - g.born()) / (double) groundTime;
            if (g.snow()) orb(g.at().add(0, 0.03, 0), 0.08 * groundSize * (1 + k), 0xFFFFFF, (float) (0.6 * (1 - k)));
            else circle(g.at(), (0.05 + k * 0.3) * groundSize, 0.01, color, (float) (0.6 * (1 - k)));
        }
    }

    /** Blitze: zackige Linien vom Himmel in der Ferne, heller Blitz am Himmel, Donner mit Verzögerung nach Entfernung */
    private void lightning(MinecraftClient client, long now) {
        if (client.world.getRainGradient(1) <= 0.2f) return;
        long interval = Math.round(9000 / Math.max(0.1, settings.number("weather.lightningspeed") / 100.0));
        int max = Math.round(settings.number("weather.lightningcount"));
        if (now >= nextBolt && bolts.size() < max) {
            nextBolt = now + interval / 2 + random.nextInt((int) Math.max(1, interval));
            double a = random.nextDouble() * Math.PI * 2, d = 40 + random.nextDouble() * 90;
            int x = (int) Math.floor(eye.x + Math.cos(a) * d), z = (int) Math.floor(eye.z + Math.sin(a) * d);
            Vec3d ground = new Vec3d(x + 0.5, client.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, x, z), z + 0.5);
            bolts.add(new Bolt(ground, now, random.nextLong()));
        }
        bolts.removeIf(b -> now - b.born() > 450);
        for (Bolt b : bolts) {
            double k = (now - b.born()) / 450.0;
            float fade = (float) (k < 0.1 ? 1 : (1 - k) * (0.6 + 0.4 * Math.sin(k * 40))); // flackert
            Random seed = new Random(b.seed());
            Vec3d previous = b.ground().add(0, 90, 0);
            for (int s2 = 1; s2 <= 14; s2++) {
                Vec3d point = b.ground().add((seed.nextDouble() - 0.5) * 8 * (1 - s2 / 14.0), 90 - s2 * 90 / 14.0, (seed.nextDouble() - 0.5) * 8 * (1 - s2 / 14.0));
                line(previous, point, 1.4, 0x9DB8FF, 0.35f * fade);
                line(previous, point, 0.35, 0xFFFFFF, fade);
                previous = point;
            }
            orb(b.ground().add(0, 70, 0), 40, 0xB8C8FF, 0.25f * fade);
        }
    }

    /** Eigene Wolken: weiche Wolkenballen aus Licht, die mit dem Wind ziehen; Menge, Tempo und Qualität (Ballen je Wolke) */
    private void clouds(MinecraftClient client, long now) {
        int amount = Math.round(settings.number("weather.cloudamount"));
        int quality = switch (settings.get("weather.cloudquality")) {
            case "low" -> 4;
            case "high" -> 12;
            default -> 7;
        };
        double speed = settings.number("weather.cloudspeed") / 100.0 * 3, t = now / 1000.0, dirRad = Math.toRadians(settings.number("weather.winddir"));
        double cloudY = Math.max(eye.y + 60, 190), area = 320;
        int tone = client.world.getRainGradient(1) > 0.2f ? 0x9AA0AA : 0xF4F6FA;
        for (int i = 0; i < amount; i++) {
            double ox = (hash(i, 1) * area + t * speed * Math.cos(dirRad)) % area, oz = (hash(i, 2) * area + t * speed * Math.sin(dirRad)) % area;
            if (ox < 0) ox += area;
            if (oz < 0) oz += area;
            double cx = Math.floor(eye.x / area) * area + ox - area / 2, cz = Math.floor(eye.z / area) * area + oz - area / 2;
            if (cx < eye.x - area / 2) cx += area;
            if (cz < eye.z - area / 2) cz += area;
            double scale = 8 + hash(i, 3) * 14;
            for (int q = 0; q < quality; q++) {
                double px = cx + (hash(i * 31 + q, 4) - 0.5) * scale * 2.2, pz = cz + (hash(i * 31 + q, 5) - 0.5) * scale * 1.4, py = cloudY + hash(i * 31 + q, 6) * scale * 0.4;
                orb(px, py, pz, scale * (0.6 + hash(i * 31 + q, 7) * 0.6), tone, 0.22f);
            }
        }
    }

    /* ---------- Regen-Spritzer der nassen Welt ---------- */

    private final List<Wave> splashes = new ArrayList<>();

    private void splashes(long now) {
        long life = Math.round(settings.number("wetworld.wavelife") * 1000);
        double strength = settings.number("wetworld.splashstrength") / 100.0;
        splashes.removeIf(w -> now - w.born() > life);
        for (Wave w : splashes) {
            double k = (now - w.born()) / (double) life;
            circle(w.at(), (0.08 + k * 0.45) * strength, 0.012, 0xDDEBFF, (float) (0.7 * (1 - k)));
            if (k < 0.3) for (int i = 0; i < 4; i++) { // kleine Tropfen springen hoch
                double a = i * Math.PI / 2 + w.born() % 7, h = Math.sin(k / 0.3 * Math.PI) * 0.15;
                orb(w.at().add(Math.cos(a) * k * 0.6, h, Math.sin(a) * k * 0.6), 0.03, 0xFFFFFF, 0.8f * (float) (1 - k / 0.3));
            }
        }
    }

    /* ---------- Treffer-Effekt: Blase, Kugel, Markierung, Spirale, Bruch, Schrumpfen (Shader-Stile in Visuals) ---------- */

    private record HitFx(Entity entity, Vec3d at, long born, boolean crit, int color) {}
    private final List<HitFx> hitFx = new ArrayList<>();

    private void addHitFx(Entity entity, boolean crit) {
        if (settings.on("hiteffect.critsonly") && !crit) return;
        int color = switch (settings.get("hiteffect.colormode")) {
            case "accent" -> settings.color(Catalog.ACCENT.key());
            case "enemy" -> entity instanceof LivingEntity living && living.getHealth() / Math.max(1, living.getMaxHealth()) < 0.35f ? 0xFF4D5E : settings.color("hiteffect.color");
            default -> settings.color("hiteffect.color");
        };
        if (crit) color = settings.color("hiteffect.color2");
        Vec3d at = entity.getEntityPos().add(0, entity.getHeight() * 0.55, 0);
        hitFx.add(new HitFx(entity, at, System.currentTimeMillis(), crit, color));
        if (hitFx.size() > 8) hitFx.remove(0);
        if (settings.get("hiteffect.mode").equals("shader")) Visuals.lensHit(at, color);
    }

    private void hitEffects(long now) {
        // Phasen: erscheinen, stehen, verblassen (ms); zusammen die Dauer
        long appear = Math.round(settings.number("hiteffect.appear")), hold = Math.round(settings.number("hiteffect.display")), vanish = Math.round(settings.number("hiteffect.disappear"));
        long duration = Math.max(50, appear + hold + vanish);
        double size = settings.number("hiteffect.size") / 100.0;
        boolean glow = settings.on("hiteffect.glow"), scaleAnim = settings.on("hiteffect.scaleanim");
        float maxAlpha = settings.number("hiteffect.alpha") / 100f;
        String mode = settings.get("hiteffect.mode");
        long extra = Math.max(Math.round(settings.number("hiteffect.slashtime")), Math.round(settings.number("hiteffect.ringtime")));
        boolean crystals = mode.equals("hecrystals");
        long burst = Math.max(700, duration * 2);
        hitFx.removeIf(h -> now - h.born() > Math.max(crystals || settings.on("hiteffect.hecracks") ? Math.max(burst, duration) : duration, extra));
        for (HitFx h : hitFx) extraHit(h, now, size);
        if (settings.on("hiteffect.hecracks")) for (HitFx h : hitFx) cracks(h, Math.min(1, (now - h.born()) / (double) burst), size, maxAlpha);
        if (crystals) for (HitFx h : hitFx) crystalHit(h, Math.min(1, (now - h.born()) / (double) burst), size, maxAlpha);
        if (crystals || mode.equals("shader")) return;
        for (HitFx h : hitFx) {
            long age = now - h.born();
            if (age > duration) continue;
            double k = age / (double) duration;
            double ease = scaleAnim ? (age < appear ? 1 - Math.pow(1 - age / (double) Math.max(1, appear), 3) : 1) * (0.6 + 0.4 * k) : 1;
            float fade = maxAlpha * (float) (age < appear ? age / (double) Math.max(1, appear) : age < appear + hold ? 1 : 1 - (age - appear - hold) / (double) Math.max(1, vanish));
            Vec3d c = h.entity().isAlive() ? h.entity().getEntityPos().add(0, h.entity().getHeight() * 0.55, 0) : h.at();
            int color = h.color(), light = Ui.mix(color, 0xFFFFFF, 0.55f);
            double r = (0.35 + ease * 0.9) * size * (h.crit() ? 1.25 : 1);
            switch (mode) {
                case "impactnova" -> {
                    Vec3d origin = h.at();
                    double front = (0.2 + 1.3 * (1 - (1 - k) * (1 - k))) * size;
                    for (int ring = 0; ring < 2; ring++) {
                        double reach = front * (1 - ring * 0.29);
                        for (int j = 0; j < 18; j++) {
                            if ((j + ring) % 3 == 2) continue;
                            double a = j * Math.PI / 9 + k * (ring == 0 ? 1 : -1);
                            double b = a + Math.PI / 9;
                            Vec3d from = origin.add(Math.cos(a) * reach, Math.sin(a) * reach * 0.26, Math.sin(a) * reach);
                            Vec3d to = origin.add(Math.cos(b) * reach, Math.sin(b) * reach * 0.26, Math.sin(b) * reach);
                            line(from, to, 0.016 * size, ring == 0 ? light : color, fade * (ring == 0 ? 1 : 0.6f));
                            if (glow) line(from, to, 0.07 * size, color, 0.21f * fade);
                        }
                    }
                    if (glow) orb(origin, 0.54 * size, light, 0.52f * fade * (float) (1 - k));
                }
                case "bubble" -> { // Blase: wächst, schimmert und platzt in Tropfen
                    if (k < 0.75) {
                        orb(c, r * 1.6, color, 0.22f * fade);
                        circleFacing(c, r, 0.02 * size, light, 0.8f * fade);
                        orb(c.add(right.multiply(-r * 0.35)).add(up.multiply(r * 0.35)), r * 0.18, 0xFFFFFF, 0.7f * fade);
                    } else {
                        double p = (k - 0.75) / 0.25;
                        for (int i = 0; i < 10; i++) {
                            double a = i * Math.PI / 5;
                            orb(c.add(right.multiply(Math.cos(a) * r * (1 + p))).add(up.multiply(Math.sin(a) * r * (1 + p))), 0.05 * size, light, (float) (1 - p));
                        }
                    }
                }
                case "sphere" -> { // Drahtkugel aus drei Ringen
                    for (int ring = 0; ring < 3; ring++) {
                        double tilt = ring * Math.PI / 3 + k * 2;
                        Vec3d previous = null;
                        for (int i = 0; i <= 36; i++) {
                            double a = Math.PI * 2 * i / 36, x = Math.cos(a) * r, y = Math.sin(a) * r;
                            Vec3d point = c.add(x * Math.cos(tilt), y, x * Math.sin(tilt));
                            if (previous != null) {
                                if (glow) line(previous, point, 0.12 * size, color, 0.25f * fade);
                                line(previous, point, 0.035 * size, light, 0.95f * fade);
                            }
                            previous = point;
                        }
                    }
                }
                case "crescent" -> { // Mondsichel: heller Bogen schwingt um das Ziel
                    double turn = k * Math.PI * 1.4 + h.born() % 7;
                    Vec3d previous = null;
                    for (int i = 0; i <= 28; i++) {
                        double f = i / 28.0, a = turn + f * Math.PI * 1.1, rr = r * (1 + 0.15 * Math.sin(f * Math.PI));
                        Vec3d point = c.add(right.multiply(Math.cos(a) * rr)).add(up.multiply(Math.sin(a) * rr));
                        if (previous != null) {
                            float thick = (float) Math.sin(f * Math.PI);
                            if (glow) line(previous, point, 0.16 * size * thick, color, 0.25f * fade);
                            line(previous, point, 0.05 * size * thick + 0.01, light, fade);
                        }
                        previous = point;
                    }
                }
                case "bloom" -> { // weißes Aufblühen: weiter weicher Schein, heller Kern, vierzackige Sterne fliegen heraus
                    orb(c, r * (2.0 + ease * 2.2), Ui.mix(color, 0xFFFFFF, 0.85f), 0.55f * fade);
                    orb(c, r * 1.1, 0xFFFFFF, 0.9f * fade * (float) (1 - k));
                    Random seed = new Random(h.born());
                    for (int i = 0; i < 7; i++) {
                        double a = seed.nextDouble() * Math.PI * 2, d = r * (0.5 + ease * (1.2 + seed.nextDouble()));
                        Vec3d at = c.add(right.multiply(Math.cos(a) * d)).add(up.multiply(Math.sin(a) * d));
                        double s = (0.12 + seed.nextDouble() * 0.14) * size * (1 - k * 0.5);
                        line(at.subtract(right.multiply(s)), at.add(right.multiply(s)), s * 0.12, 0xFFFFFF, fade);
                        line(at.subtract(up.multiply(s * 1.3)), at.add(up.multiply(s * 1.3)), s * 0.12, 0xFFFFFF, fade);
                        orb(at, s * 1.8, light, 0.45f * fade);
                    }
                }
                case "claws" -> { // Krallen: drei schräge Risse quer über das Ziel
                    for (int q = -1; q <= 1; q++) {
                        double grow = Math.min(1, k * 4);
                        Vec3d from = c.add(right.multiply(-r * 0.9 + q * r * 0.35)).add(up.multiply(r * 0.9)), to = from.add(right.multiply(r * 1.4 * grow)).add(up.multiply(-r * 1.8 * grow));
                        if (glow) line(from, to, 0.16 * size, color, 0.25f * fade);
                        line(from, to, 0.045 * size, light, fade);
                    }
                }
                case "marker" -> { // vier Winkel um das Ziel, drehen sich und ziehen sich zusammen
                    double m = r * (1.2 - ease * 0.5) * settings.number("hiteffect.markersize") / 100.0, turn = k * Math.PI / 2;
                    for (int q = 0; q < 4; q++) {
                        double a = turn + q * Math.PI / 2 + Math.PI / 4;
                        Vec3d corner = c.add(right.multiply(Math.cos(a) * m)).add(up.multiply(Math.sin(a) * m));
                        Vec3d along1 = right.multiply(-Math.cos(a)).add(up.multiply(0)).multiply(m * 0.4), along2 = up.multiply(-Math.sin(a)).multiply(m * 0.4);
                        if (glow) {
                            line(corner, corner.add(along1), 0.14 * size, color, 0.3f * fade);
                            line(corner, corner.add(along2), 0.14 * size, color, 0.3f * fade);
                        }
                        line(corner, corner.add(along1), 0.045 * size, light, fade);
                        line(corner, corner.add(along2), 0.045 * size, light, fade);
                    }
                }
                case "spiral" -> { // Lichtpunkte schrauben sich nach oben
                    for (int i = 0; i < 24; i++) {
                        double f = i / 24.0, a = f * Math.PI * 4 + k * 6, rr = r * (1 - f * 0.6);
                        orb(c.add(Math.cos(a) * rr, (f - 0.3) * r * 2 + ease * 0.4, Math.sin(a) * rr), 0.06 * size, i % 2 == 0 ? color : light, fade * (float) (1 - f * 0.5));
                    }
                }
                case "fracture" -> { // Bruchlinien strahlen gezackt nach außen
                    Random seed = new Random(h.born());
                    for (int i = 0; i < 9; i++) {
                        double a = i * Math.PI * 2 / 9 + seed.nextDouble() * 0.4;
                        Vec3d previous = c;
                        for (int s = 1; s <= 4; s++) {
                            double len = r * s / 4 * (0.7 + seed.nextDouble() * 0.6), jag = (seed.nextDouble() - 0.5) * 0.5;
                            Vec3d point = c.add(right.multiply(Math.cos(a + jag) * len)).add(up.multiply(Math.sin(a + jag) * len));
                            if (glow) line(previous, point, 0.1 * size, color, 0.25f * fade);
                            line(previous, point, 0.03 * size, light, fade);
                            previous = point;
                        }
                    }
                    orb(c, r * 0.5, color, 0.4f * fade);
                }
                default -> { // Schrumpfen: Ring zieht sich zum Treffpunkt zusammen
                    double rr = r * (1.6 - ease * 1.4);
                    if (glow) circleFacing(c, rr, 0.08 * size, color, 0.25f * fade);
                    circleFacing(c, rr, 0.022 * size, light, fade);
                    orb(c, 0.25 * size * ease, color, 0.5f * (float) ease * fade);
                }
            }
        }
    }

    /** Kristall-Treffer: Rauten platzen rund um den Körper auf und färben sich von Rot über Weiß in deine Farbe, dazu Schnittfunken, Sterne und ein Lichtstoß am Boden */
    private void crystalHit(HitFx h, double k, double size, float strength) {
        Entity entity = h.entity();
        Vec3d feet = entity.isAlive() ? entity.getEntityPos() : h.at().subtract(0, entity.getHeight() * 0.55, 0);
        double tall = entity.getHeight(), wide = Math.max(0.4, entity.getWidth()), out = 1 - Math.pow(1 - k, 3);
        float fade = strength * (float) (Math.min(1, k * 12) * (k < 0.45 ? 1 : 1 - (k - 0.45) / 0.55));
        if (fade < 0.01f) return;
        int color = h.color(), now = k < 0.22 ? Ui.mix(0xFF3A48, 0xFFE4E6, (float) (k / 0.22)) : Ui.mix(0xFFFFFF, color, (float) Math.min(1, (k - 0.22) / 0.5) * 0.55f);
        boolean glow = settings.on("hiteffect.glow");
        Random seed = new Random(h.born());
        for (int i = 0; i < (h.crit() ? 46 : 32); i++) {
            double a = seed.nextDouble() * Math.PI * 2, up2 = seed.nextDouble(), far = wide * 0.55 + (0.15 + 0.75 * seed.nextDouble()) * out * size, big = (0.05 + 0.13 * Math.pow(seed.nextDouble(), 2)) * size * (1 - 0.35 * k);
            Vec3d p = feet.add(Math.cos(a) * far, tall * (0.05 + 0.95 * up2) + (seed.nextDouble() - 0.3) * 0.5 * out - 0.35 * k * k, Math.sin(a) * far);
            double turn = Math.PI / 2 + (seed.nextDouble() - 0.5) * 1.3 + k * (seed.nextDouble() - 0.5) * 2;
            if (glow) orb(p, big * 2.4, now, 0.32f * fade);
            rhomb(p, big * 1.25, big * 0.72, turn, now, 0.9f * fade);
            rhomb(p, big * 0.7, big * 0.38, turn, 0xFFFFFF, 0.6f * fade);
        }
        Vec3d c = feet.add(0, tall * 0.58, 0), chest = c.add(eye.subtract(c).normalize().multiply(wide * 0.75));
        float quick = strength * (float) Math.max(0, 1 - k * 2.2);
        for (int i = 0; i < 12 && quick > 0.02f; i++) { // kurze weiße Schnittfunken laufen vom Treffpunkt weg
            double a = Math.PI * 2 * i / 12 + seed.nextDouble() * 0.5, from = (0.1 + 0.5 * out) * size * (0.6 + 0.6 * seed.nextDouble()), length = (0.08 + 0.1 * seed.nextDouble()) * size;
            rhomb(chest.add(right.multiply(Math.cos(a) * from)).add(up.multiply(Math.sin(a) * from)), length, length * 0.16, a + 0.35, 0xFFFFFF, quick);
        }
        if (glow) {
            orb(chest, 0.75 * size * (0.6 + out), now, 0.38f * quick);
            orb(feet.add(0, 0.25, 0), 1.25 * size * (0.5 + 0.5 * out), color, 0.5f * fade);
            orb(feet.add(0, 0.2, 0), 0.6 * size * (0.5 + 0.5 * out), 0xFFFFFF, 0.55f * fade);
        }
        for (int i = 0; i < 14; i++) { // Sterne fliegen weiter weg und sinken
            double a = seed.nextDouble() * Math.PI * 2, far = (0.4 + 1.5 * seed.nextDouble()) * out * size + wide * 0.5;
            glowStar(feet.add(Math.cos(a) * far, Math.max(0.08, 0.3 + tall * 0.8 * seed.nextDouble() - 1.1 * k * k), Math.sin(a) * far), (0.06 + 0.09 * seed.nextDouble()) * size, color, fade);
        }
    }

    /** Leuchtende Risse laufen am Boden vom Ziel weg und verzweigen sich */
    private void cracks(HitFx h, double k, double size, float strength) {
        float fade = strength * (float) (k < 0.5 ? 1 : 1 - (k - 0.5) / 0.5);
        if (fade < 0.01f) return;
        Vec3d feet = (h.entity().isAlive() ? h.entity().getEntityPos() : h.at().subtract(0, h.entity().getHeight() * 0.55, 0)).add(0, 0.03, 0);
        double grown = Math.min(1, k * 5);
        Random seed = new Random(h.born() * 31);
        for (int arm = 0; arm < 8; arm++) {
            double a = Math.PI * 2 * arm / 8 + seed.nextDouble() * 0.6, length = (0.9 + 0.9 * seed.nextDouble()) * size;
            Vec3d previous = feet.add(Math.cos(a) * 0.25, 0, Math.sin(a) * 0.25);
            for (int part = 1; part <= 6; part++) {
                double turn = (seed.nextDouble() - 0.5) * 1.1, side = seed.nextDouble();
                if (part / 6.0 > grown + 0.01) break;
                a += turn;
                Vec3d next = previous.add(Math.cos(a) * length / 6, 0, Math.sin(a) * length / 6);
                crack(previous, next, h.color(), fade * (1 - part / 8f), size);
                if (side > 0.45) crack(next, next.add(Math.cos(a + (side - 0.72) * 5) * length / 5, 0, Math.sin(a + (side - 0.72) * 5) * length / 5), h.color(), fade * 0.6f * (1 - part / 8f), size);
                previous = next;
            }
        }
    }

    private void crack(Vec3d from, Vec3d to, int color, float alpha, double size) {
        line(from, to, 0.12 * size, color, 0.28f * alpha);
        line(from, to, 0.022 * size, 0xFFFFFF, 0.95f * alpha);
    }

    /** Zusätzliche Treffer-Effekte: Schnitt quer über das Ziel und ein Ring, der sich ausbreitet (unabhängig vom Modus) */
    private void extraHit(HitFx h, long now, double size) {
        long age = now - h.born();
        Vec3d c = h.entity().isAlive() ? h.entity().getEntityPos().add(0, h.entity().getHeight() * 0.55, 0) : h.at();
        if (settings.on("hiteffect.slash")) {
            long time = Math.round(settings.number("hiteffect.slashtime"));
            if (age < time) {
                double k = age / (double) time, len = settings.number("hiteffect.slashsize") / 100.0 * 1.6;
                double a = (h.born() % 5) * 0.4 - 0.8;
                Vec3d dir = right.multiply(Math.cos(a)).add(up.multiply(Math.sin(a)));
                Vec3d from = c.subtract(dir.multiply(len / 2)), to = from.add(dir.multiply(len * Math.min(1, k * 3)));
                float fade = (float) (1 - k);
                line(from, to, 0.18 * size, h.color(), 0.3f * fade);
                line(from, to, 0.04 * size, 0xFFFFFF, fade);
            }
        }
        if (settings.on("hiteffect.ring")) {
            long time = Math.round(settings.number("hiteffect.ringtime"));
            if (age < time) {
                double k = age / (double) time, r = settings.number("hiteffect.ringradius") / 100.0 * (0.3 + k * 1.2);
                int ring = settings.color("hiteffect.ringcolor");
                float fade = (float) (1 - k), glowRing = settings.number("hiteffect.ringglow") / 100f;
                circleFacing(c, r, 0.14 * size, ring, 0.3f * fade * glowRing);
                circleFacing(c, r, 0.035 * size, Ui.mix(ring, 0xFFFFFF, 0.5f), fade);
            }
        }
    }

    /** Kreis zur Kamera gedreht */
    private void circleFacing(Vec3d c, double r, double width, int color, float alpha) {
        Vec3d previous = null;
        for (int i = 0; i <= 32; i++) {
            double a = Math.PI * 2 * i / 32;
            Vec3d point = c.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r));
            if (previous != null) line(previous, point, width, color, alpha);
            previous = point;
        }
    }

    /* ---------- Todesmarke: wo Spieler oder Mobs gestorben sind ---------- */

    private record DeathMark(Vec3d at, String name, long born, boolean player) {}
    private final List<DeathMark> deathMarks = new ArrayList<>();
    private final java.util.Set<Integer> markedDead = new java.util.HashSet<>();

    private void deathMarkTick(MinecraftClient client, long now) {
        boolean players = settings.on("deathmark.players"), mobs = settings.on("deathmark.mobs");
        for (Entity entity : near) {
            if (!(entity instanceof LivingEntity living) || living.deathTime <= 0 || !markedDead.add(living.getId())) continue;
            boolean player = living instanceof net.minecraft.entity.player.PlayerEntity;
            if (player ? !players : !mobs) continue;
            deathMarks.add(new DeathMark(living.getEntityPos(), living.getName().getString(), now, player));
        }
        if (markedDead.size() > 512) markedDead.clear();
        long life = Math.round(settings.number("deathmark.lifetime") * 1000);
        deathMarks.removeIf(m -> now - m.born() > life);
        if (deathMarks.size() > 40) deathMarks.subList(0, deathMarks.size() - 40).clear();
    }

    private void deathMarks(long now) {
        long life = Math.round(settings.number("deathmark.lifetime") * 1000);
        int color = settings.color("deathmark.color");
        for (DeathMark m : deathMarks) {
            double age = (now - m.born()) / 1000.0;
            float fade = (float) Math.min(1, Math.min(age * 3, (life / 1000.0 - age) * 0.8));
            Vec3d base = m.at().add(0, 0.02, 0);
            circle(base, 0.6, 0.03, color, 0.7f * fade);
            circle(base, 0.6 + (age % 1.5) / 1.5 * 0.6, 0.02, color, 0.5f * fade * (float) (1 - (age % 1.5) / 1.5));
            // Kreuz, das sanft schwebt
            Vec3d top = base.add(0, 1.4 + Math.sin(age * 1.6) * 0.06, 0);
            line(top.add(0, -0.55, 0), top.add(0, 0.25, 0), 0.05, Ui.mix(color, 0xFFFFFF, 0.5f), 0.9f * fade);
            line(top.add(right.multiply(-0.22)), top.add(right.multiply(0.22)), 0.05, Ui.mix(color, 0xFFFFFF, 0.5f), 0.9f * fade);
            orb(top, 0.55, color, 0.2f * fade);
            if (m.player()) tag(top.add(0, 0.45, 0), m.name(), color, 0.22);
        }
    }

    /** Shulker-Inhalt in der Welt: über liegenden Shulkerkisten und über Spielern, die eine in der Hand halten */
    private void shulkerTags(MinecraftClient client, float tickDelta) {
        for (Entity e : near) {
            net.minecraft.item.ItemStack stack = null;
            double lift = 0.6;
            if (e instanceof net.minecraft.entity.ItemEntity item && settings.on("shulker.ground")) stack = item.getStack();
            else if (e instanceof net.minecraft.entity.player.PlayerEntity p && p != client.player && settings.on("shulker.hands")) {
                stack = p.getMainHandStack();
                lift = p.getHeight() + 0.75;
            }
            if (stack == null || e.squaredDistanceTo(client.player) > 24 * 24) continue;
            var container = stack.get(net.minecraft.component.DataComponentTypes.CONTAINER);
            if (container == null) continue;
            java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
            for (var inside : container.iterateNonEmpty()) counts.merge(inside.getName().getString(), inside.getCount(), Integer::sum);
            if (counts.isEmpty()) continue;
            Vec3d at = e.getLerpedPos(tickDelta).add(0, lift, 0);
            int line = 0;
            for (var entry : counts.entrySet()) {
                if (line == 4) {
                    tag(at.add(0, -line * 0.2, 0), "…", 0xFFFFFF, 0.16);
                    break;
                }
                tag(at.add(0, -line * 0.2, 0), entry.getValue() + "× " + entry.getKey(), 0xFFFFFF, 0.16);
                line++;
            }
        }
    }

    /** Runder Fleck flach auf dem Boden */
    private void orbFlat(Vec3d c, double r, int color, float alpha) {
        quad(c.add(-r, 0, -r), c.add(r, 0, -r), c.add(r, 0, r), c.add(-r, 0, r), color, alpha * 0.6f, alpha * 0.6f);
    }

    /* ---------- Bild über dem Kopf ---------- */

    private void pictures(MinecraftClient client, float tickDelta, long now) {
        net.minecraft.util.Identifier texture = Pictures.texture(settings.get("picture.image"));
        if (texture == null) return;
        String who = settings.get("picture.target");
        double size = settings.number("picture.size") / 100.0 * 0.8, height = settings.number("picture.height") / 100.0;
        boolean spin = settings.on("picture.spin");
        float aspect = Pictures.aspect(settings.get("picture.image")); // lange Seite = Größe
        double wide = size * Math.min(1, aspect), high = size * Math.min(1, 1 / aspect);
        VertexConsumer pic = consumers.getBuffer(RenderLayers.text(texture)); // ohne Schattierung, sonst wird das Bild je nach Blick dunkel
        List<Entity> shown = new ArrayList<>();
        if (!client.options.getPerspective().isFirstPerson()) shown.add(client.player);
        if (!who.equals("self")) for (Entity e : near) {
            if (!(e instanceof net.minecraft.entity.player.PlayerEntity p) || p == client.player || p.isInvisible()) continue;
            if (who.equals("friends") && !(Visuals.friends != null && Visuals.friends.isFriend(p.getName().getString()))) continue;
            shown.add(p);
        }
        for (Entity e : shown) {
            Vec3d c = e.getLerpedPos(tickDelta).add(0, e.getHeight() + 0.35 + height + Math.sin(now / 600.0) * 0.05, 0);
            Vec3d a, b;
            if (spin) {
                double turn = now / 1000.0 * 1.4;
                a = new Vec3d(Math.cos(turn), 0, Math.sin(turn)).multiply(wide / 2);
            } else a = right.multiply(wide / 2);
            b = new Vec3d(0, high / 2, 0);
            Vec3d[] q = {c.subtract(a).subtract(b), c.add(a).subtract(b), c.add(a).add(b), c.subtract(a).add(b)};
            float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
            for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
                int k = side == 0 ? i : 3 - i;
                Vec3d p = q[k];
                pic.vertex(entry, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z)).color(255, 255, 255, 255)
                    .texture(uv[k][0], uv[k][1]).light(0xF000F0);
            }
        }
        buffer = consumers.getBuffer(RenderLayers.eyes(GLOW));
    }

    /* ---------- Spuren anderer Spieler (trails.who: Freunde oder alle) ---------- */

    private final java.util.Map<Integer, java.util.ArrayDeque<Vec3d>> otherTrails = new java.util.HashMap<>();

    /** Pro Tick: Wegpunkte sichtbarer Spieler in Reichweite merken */
    private void otherTrailTick(MinecraftClient client) {
        boolean friendsOnly = settings.get("trails.who").equals("friends");
        double max = settings.number("trails.distance");
        int length = Math.round(settings.number("trails.length"));
        java.util.Set<Integer> live = new java.util.HashSet<>();
        for (Entity e : near) {
            if (!(e instanceof net.minecraft.entity.player.PlayerEntity p) || p == client.player || p.isInvisible() || p.squaredDistanceTo(client.player) > max * max) continue;
            if (friendsOnly && !(Visuals.friends != null && Visuals.friends.isFriend(p.getName().getString()))) continue;
            live.add(p.getId());
            var points = otherTrails.computeIfAbsent(p.getId(), id -> new java.util.ArrayDeque<>());
            Vec3d here = p.getEntityPos();
            if (points.isEmpty() || points.peekFirst().squaredDistanceTo(here) > 0.04) points.addFirst(here);
            while (points.size() > length) points.removeLast();
        }
        otherTrails.keySet().removeIf(id -> !live.contains(id));
    }

    private void otherTrails(MinecraftClient client, float tickDelta) {
        long now = System.currentTimeMillis();
        Paint paint = paint("trails", now);
        int first = settings.color("trails.color"), second = settings.color("trails.color2");
        double width = settings.number("trails.width") / 100.0;
        for (var entry : otherTrails.entrySet()) {
            Entity owner = client.world.getEntityById(entry.getKey());
            if (owner == null) continue;
            List<Vec3d> path = new ArrayList<>();
            path.add(owner.getLerpedPos(tickDelta));
            path.addAll(entry.getValue());
            for (int k = 1; k < path.size(); k++) {
                float share = (float) k / path.size(), fade = 1 - share;
                int color = paint.of(Ui.mix(first, second, share), share);
                Vec3d a = path.get(k - 1).add(0, 0.9, 0), b = path.get(k).add(0, 0.9, 0);
                line(a, b, 0.12 * width * fade + 0.02, color, 0.25f * fade);
                line(a, b, 0.035 * width * fade + 0.008, Ui.mix(color, 0xFFFFFF, 0.5f), 0.9f * fade);
            }
        }
    }

    /* ---------- Schneesturm: dichte, schräg vorbeiziehende Flocken um die Kamera ---------- */

    private void blizzard(MinecraftClient client, long now) {
        double t = now / 1000.0;
        float strength = Visuals.weatherIntensity();
        int count = Math.round(260 * strength);
        for (int i = 0; i < count; i++) {
            double period = 1.6 + hash(i, 1) * 1.4, phase = (t / period + hash(i, 2)) % 1.0;
            // jede Flocke fliegt quer durch einen Würfel um die Kamera (Wind von Westen, leicht nach unten)
            double x = (phase * 2 - 1) * 14, y = (hash(i, 3) - 0.5) * 12 - phase * 4, z = (hash(i, 4) - 0.5) * 28;
            Vec3d p = eye.add(x + Math.sin(t * 2 + i) * 0.3, y, z);
            float fade = (float) Math.min(1, Math.min(phase * 6, (1 - phase) * 6)) * 0.85f;
            Vec3d tail = p.add(-0.45, 0.12, 0);
            line(tail, p, 0.035 + hash(i, 5) * 0.03, 0xF4F8FF, fade * 0.85f);
        }
    }
}
