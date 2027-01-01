package de.whitevisuals;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;

/**
 * Boden der Jahreszeiten: welche Blöcke unter freiem Himmel bedeckt werden, wie hoch der Schnee dort liegt und wo er eingetreten ist.
 * Reine Anzeige; gezeichnet wird in WorldFx.
 */
final class Ground {
    /** Punkte je Blockkante minus eins; teilbar durch die groben Stufen 2 und 1 */
    static final int N = 6;
    private static final int P = N + 1;
    private static final double EDGE = 0.42; // so breit rundet der Schnee an offenen Kanten ab
    private static final float HEAL = 0.0009f; // je Tick: ein Fußabdruck schneit in knapp einer Minute zu

    static final class Patch {
        long until;
        /** Höhe der Oberfläche; NaN = hier liegt nichts */
        float top;
        /** wirkliche Oberkante: Weg und Acker liegen ein Sechzehntel tiefer, Schnee deckt sie bündig zu */
        float low;
        float lit;
        boolean grass;
        /** Seite x-, x+, z-, z+: dort fällt das Gelände ab, der Schnee quillt über die Kante */
        final boolean[] ledge = new boolean[4];
        final float[] height = new float[P * P], tone = new float[P * P], glow = new float[P * P]; // glow = Blocklicht, zwischen den Blöcken verlaufend
    }

    record Puff(double x, double y, double z, double vx, double vy, double vz, long born) {}

    private final Long2ObjectOpenHashMap<Patch> patches = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<float[]> dents = new Long2ObjectOpenHashMap<>();
    private final Map<Integer, double[]> steps = new HashMap<>();
    final List<Puff> puffs = new ArrayList<>();
    private final BlockPos.Mutable pos = new BlockPos.Mutable();

    void clear() {
        patches.clear();
        dents.clear();
        steps.clear();
        puffs.clear();
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    /* ---------- Oberfläche ---------- */

    /** Bedeckter Block dieser Säule, alle halbe Sekunde neu gelesen; null = hier liegt nichts */
    Patch at(ClientWorld world, int x, int z, long now) {
        long key = key(x, z);
        Patch patch = patches.get(key);
        if (patch == null || now >= patch.until) {
            if (patch == null) {
                if (patches.size() > 20000) patches.clear();
                patches.put(key, patch = new Patch());
            }
            patch.until = now + 400 + (long) (noise(x, z) * 300); // versetzt, damit nicht alle im selben Bild dran sind
            read(world, patch, x, z);
        }
        return Float.isNaN(patch.top) ? null : patch;
    }

    private void read(ClientWorld world, Patch patch, int x, int z) {
        patch.top = column(world, x, z);
        if (Float.isNaN(patch.top)) return;
        int feet = (int) Math.floor(patch.top + 0.01);
        pos.set(x, (int) Math.ceil(patch.top - 0.01) - 1, z);
        var floor = world.getBlockState(pos);
        patch.grass = floor.isOf(net.minecraft.block.Blocks.GRASS_BLOCK);
        patch.low = floor.isOf(net.minecraft.block.Blocks.DIRT_PATH) || floor.isOf(net.minecraft.block.Blocks.FARMLAND) ? patch.top - 0.0625f : patch.top;
        pos.set(x, feet, z);
        patch.lit = world.getLightLevel(LightType.BLOCK, pos) / 15f;
        // Nachbarn: gleiche Höhe = weiter, Wand = anwehen, sonst offene Kante
        int[] side = new int[9];
        float[] lamp = new float[9];
        java.util.Arrays.fill(lamp, patch.lit);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            float other = column(world, x + dx, z + dz);
            int kind = Math.abs(other - patch.top) < 0.02f ? 0 : 1;
            if (kind == 1) {
                pos.set(x + dx, feet, z + dz);
                if (world.getBlockState(pos).isSideSolidFullSquare(world, pos, net.minecraft.util.math.Direction.UP)) kind = 2;
            }
            if (kind == 1 && !(other > patch.top - 0.3f)) {
                pos.set(x + dx, (int) Math.ceil(patch.top - 0.01) - 1, z + dz); // neben dem Block selbst, auch bei Stufen
                if (!world.getBlockState(pos).isSideSolidFullSquare(world, pos, net.minecraft.util.math.Direction.UP)) kind = 3;
            }
            side[(dx + 1) * 3 + dz + 1] = kind;
            pos.set(x + dx, feet, z + dz);
            lamp[(dx + 1) * 3 + dz + 1] = world.getLightLevel(LightType.BLOCK, pos) / 15f; // in Wänden 0, dort wird es dunkler
        }
        for (int i = 0; i < 4; i++) patch.ledge[i] = side[new int[] {1, 7, 3, 5}[i]] == 3;
        for (int i = 0; i < P; i++) for (int j = 0; j < P; j++) {
            double px = i / (double) N, pz = j / (double) N, open = 1, wall = 1, ledge = 1;
            for (int k = 0; k < 9; k++) {
                if (side[k] == 0) continue;
                double ox = k / 3 == 0 ? px : k / 3 == 2 ? 1 - px : 0, oz = k % 3 == 0 ? pz : k % 3 == 2 ? 1 - pz : 0, d = Math.hypot(ox, oz);
                if (side[k] == 1) open = Math.min(open, d);
                else if (side[k] == 3) ledge = Math.min(ledge, d);
                else wall = Math.min(wall, d);
            }
            float l00 = (lamp[0] + lamp[1] + lamp[3] + lamp[4]) / 4, l01 = (lamp[1] + lamp[2] + lamp[4] + lamp[5]) / 4, l10 = (lamp[3] + lamp[4] + lamp[6] + lamp[7]) / 4, l11 = (lamp[4] + lamp[5] + lamp[7] + lamp[8]) / 4;
            double glow = (l00 * (1 - px) + l10 * px) * (1 - pz) + (l01 * (1 - px) + l11 * px) * pz;
            patch.glow[i * P + j] = (float) (glow * glow);
            double t = Math.min(1, open / EDGE), lip = Math.min(1, ledge / EDGE), drift = Math.max(0, 1 - wall / 0.8);
            double round = Math.sqrt(1 - (1 - t) * (1 - t)) * (0.5 + 0.5 * Math.sqrt(1 - (1 - lip) * (1 - lip))); // am Abhang bleibt ein dicker Wulst stehen
            double wx = x + px, wz = z + pz, e = 0.12;
            patch.height[i * P + j] = (float) ((dune(wx, wz) + 0.2 * drift * drift) * round);
            // Licht von schräg oben: nur aus stetigen Größen, damit an Blockgrenzen keine Naht bleibt
            double slope = (dune(wx - e, wz) - dune(wx + e, wz)) * 0.8 + (dune(wx, wz - e) - dune(wx, wz + e)) * 0.6;
            patch.tone[i * P + j] = (float) Math.max(0, Math.min(1, 0.66 + slope / (2 * e) * 1.9 + (dune(wx, wz) - 0.2) * 0.9 - (1 - round) * 0.45));
        }
    }

    /** Oberkante des Bodens unter freiem Himmel oder NaN: Wasser, Lücken, Zäune und Blöcke, auf denen schon etwas liegt, bleiben frei */
    private float column(ClientWorld world, int x, int z) {
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
        pos.set(x, y - 1, z);
        var state = world.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()) return Float.NaN;
        float top = y;
        if (!state.isSideSolidFullSquare(world, pos, net.minecraft.util.math.Direction.UP)) { // Weg, Platte, Acker, Schneeschicht: eine flache Kiste über den ganzen Block
            var boxes = state.getOutlineShape(world, pos).getBoundingBoxes();
            if (boxes.size() != 1) return Float.NaN;
            var box = boxes.get(0);
            if (box.minX > 0.01 || box.minZ > 0.01 || box.maxX < 0.99 || box.maxZ < 0.99 || box.maxY > 1) return Float.NaN;
            top = box.maxY > 0.9 ? y : (float) (y - 1 + box.maxY);
        }
        pos.set(x, y, z);
        var above = world.getBlockState(pos);
        if (above.getBlock() instanceof net.minecraft.block.SnowBlock) return y + above.get(net.minecraft.block.SnowBlock.LAYERS) / 8f;
        // Teppich, Schiene, Druckplatte und Redstone müssen sichtbar bleiben; Gras und Blumen stehen aus dem Schnee heraus
        return above.isAir() || above.isReplaceable() || above.getBlock() instanceof net.minecraft.block.PlantBlock ? top : Float.NaN;
    }

    /** So weit hängt der Schnee an dieser Stelle über eine Blockkante: unregelmäßige Zungen */
    static double drip(double x, double z) {
        double tongue = smooth(x * 2.3 + 9, z * 2.3);
        return 0.1 + 0.3 * tongue * tongue + 0.09 * smooth(x * 6.1, z * 6.1 + 3);
    }

    private static double dune(double x, double z) {
        return 0.11 + 0.20 * smooth(x * 0.43, z * 0.43) + 0.07 * smooth(x * 1.6 + 40, z * 1.6);
    }

    /** Weiches Rauschen 0..1 */
    static double smooth(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = noise(ix, iz), b = noise(ix + 1, iz), c = noise(ix, iz + 1), d = noise(ix + 1, iz + 1);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    static double noise(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 29) >>> 11) * 0x1.0p-53;
    }

    /* ---------- Spuren ---------- */

    /** Eintritt je Punkt dieses Blocks: 1 = bis zum Boden, unter 0 = aufgeworfener Rand; null = unberührt */
    float[] dent(int x, int z) {
        return dents.get(key(x, z));
    }

    /** Runde Mulde mit kleinem Rand; Punkte auf Blockgrenzen bekommen in beiden Blöcken denselben Wert */
    void press(double x, double z, double radius, float depth) {
        double reach = radius * 1.7;
        for (int bx = (int) Math.floor(x - reach); bx <= Math.floor(x + reach); bx++) for (int bz = (int) Math.floor(z - reach); bz <= Math.floor(z + reach); bz++) {
            float[] dent = null;
            for (int i = 0; i < P; i++) for (int j = 0; j < P; j++) {
                double d = Math.hypot(bx + i / (double) N - x, bz + j / (double) N - z) / radius;
                if (d >= 1.7) continue;
                if (dent == null) dent = dents.computeIfAbsent(key(bx, bz), fresh -> new float[P * P]);
                int at = i * P + j;
                double t = Math.max(0, Math.min(1, (1.2 - d) / 0.6));
                if (t > 0) dent[at] = Math.max(dent[at], (float) (depth * t * t * (3 - 2 * t)));
                else if (dent[at] <= 0) dent[at] = Math.min(dent[at], (float) (-0.35 * depth * Math.sin(Math.PI * (d - 1.2) / 0.5)));
            }
        }
    }

    private void heal() {
        for (var all = dents.values().iterator(); all.hasNext();) {
            boolean left = false;
            float[] dent = all.next();
            for (int i = 0; i < dent.length; i++) {
                if (dent[i] == 0) continue;
                dent[i] = Math.abs(dent[i]) <= HEAL ? 0 : dent[i] - Math.signum(dent[i]) * HEAL;
                left = true;
            }
            if (!left) all.remove();
        }
    }

    /** Je Tick: du und Tiere drücken den Schnee ein. Andere Spieler nicht, sonst verriete die Spur, wohin jemand gelaufen ist */
    void walk(ClientWorld world, PlayerEntity me, List<Entity> near, long now) {
        heal();
        puffs.removeIf(puff -> now - puff.born > 800);
        steps.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (Entity entity : near) {
            if (!(entity instanceof LivingEntity) || entity instanceof PlayerEntity && entity != me || entity.isInvisible() || entity.isSpectator() || entity.squaredDistanceTo(me) > 24 * 24) continue;
            if (!entity.isOnGround()) {
                steps.remove(entity.getId());
                continue;
            }
            double x = entity.getX(), z = entity.getZ();
            double[] last = steps.get(entity.getId());
            double moved = last == null ? 9 : Math.hypot(x - last[0], z - last[1]);
            double foot = Math.max(0.17, Math.min(0.6, entity.getWidth() * 0.34));
            if (moved < foot * 2.4) continue;
            Patch patch = at(world, (int) Math.floor(x), (int) Math.floor(z), now);
            if (patch == null || Math.abs(entity.getY() - patch.top) > 0.3) continue;
            if (entity == me) crunch(world, me, last == null);
            if (last == null) { // gelandet oder neu: beide Füße
                press(x, z, foot * 1.7, 0.9f);
                steps.put(entity.getId(), new double[] {x, z, 1});
            } else {
                double off = entity.getWidth() * 0.2 * last[2], ux = (x - last[0]) / moved, uz = (z - last[1]) / moved;
                press(x - uz * off, z + ux * off, foot * 1.15, 0.9f);
                last[0] = x;
                last[1] = z;
                last[2] = -last[2];
            }
            for (int i = 0; i < (last == null ? 9 : 3) && puffs.size() < 80; i++) {
                double a = Math.random() * Math.PI * 2, speed = 0.3 + Math.random() * 0.5;
                puffs.add(new Puff(x, patch.top + 0.12, z, Math.cos(a) * speed, 0.5 + Math.random() * 0.5, Math.sin(a) * speed, now));
            }
        }
    }

    /** Knirschen unter den eigenen Füßen: die Schneeklänge des Spiels, denn für das Spiel läufst du auf Stein oder Gras */
    private static void crunch(ClientWorld world, PlayerEntity me, boolean landed) {
        float volume = Visuals.settings.number("seasons.wintersound") / 100f * (me.isSneaking() ? 0.35f : 1);
        if (volume <= 0) return;
        world.playSoundClient(me.getX(), me.getY(), me.getZ(), landed ? SoundEvents.BLOCK_SNOW_FALL : SoundEvents.BLOCK_SNOW_STEP, SoundCategory.PLAYERS,
            (landed ? 0.8f : 0.5f) * volume, 0.85f + (float) Math.random() * 0.25f, false);
        if (!landed) world.playSoundClient(me.getX(), me.getY(), me.getZ(), SoundEvents.BLOCK_POWDER_SNOW_STEP, SoundCategory.PLAYERS, 0.3f * volume, 0.95f + (float) Math.random() * 0.2f, false);
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        Ground ground = new Ground();
        ground.press(1.0, 0.5, 0.25, 0.9f); // genau auf der Grenze zweier Blöcke
        float[] left = ground.dent(0, 0), right = ground.dent(1, 0);
        for (int j = 0; j < P; j++) if (left[N * P + j] != right[j]) throw new IllegalStateException("Schnee: Naht");
        if (left[N * P + N / 2] < 0.85f || left[0] != 0) throw new IllegalStateException("Schnee: Mulde");
        for (int i = 0; i < 1100; i++) ground.heal();
        if (!ground.dents.isEmpty()) throw new IllegalStateException("Schnee: schneit nicht zu");
    }
}
