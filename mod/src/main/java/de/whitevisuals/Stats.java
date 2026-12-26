package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

/** Werte, die über mehrere Ticks entstehen: TPS, Tempo und das aktuelle Ziel. */
public final class Stats {
    private static final long KEEP_TARGET = 5000, FLASH = 450;

    private static long lastTime = -1, lastNanos;
    private static float tps = 20, bps;
    private static Vec3d lastPosition;
    private static LivingEntity target;
    private static long targetSeen, lastHit;
    private static int hits, combo, streak;
    private static boolean wasHurt;
    private static final java.util.ArrayDeque<Long> left = new java.util.ArrayDeque<>(), rightClicks = new java.util.ArrayDeque<>();

    /** Vom Maus-Mixin: 0 = links, 1 = rechts */
    public static void click(int button) {
        if (button == 0) left.add(System.currentTimeMillis());
        else if (button == 1) rightClicks.add(System.currentTimeMillis());
    }

    /** Klicks der letzten Sekunde */
    static int cps(int button) {
        var queue = button == 0 ? left : rightClicks;
        long now = System.currentTimeMillis();
        while (!queue.isEmpty() && now - queue.peekFirst() > 1000) queue.pollFirst();
        return queue.size();
    }

    /** Treffer seit dem letzten eigenen Schaden */
    static int streak() {
        return streak;
    }

    static long lastHitTime() {
        return lastHit;
    }

    private Stats() {}

    /** Vom Mixin bei jedem Zeit-Paket des Servers aufgerufen */
    public static void worldTime(long time) {
        long now = System.nanoTime();
        if (lastTime >= 0 && time > lastTime && time - lastTime <= 400) {
            tps += (Settings.tps(time - lastTime, now - lastNanos) - tps) * 0.4f;
        }
        lastTime = time;
        lastNanos = now;
    }

    static float tps() {
        return tps;
    }

    static float bps() {
        return bps;
    }

    static void tick(MinecraftClient client) {
        if (client.player == null) {
            lastPosition = null;
            lastTime = -1;
            target = null;
            return;
        }
        Vec3d now = client.player.getEntityPos();
        if (lastPosition != null) {
            double moved = Math.hypot(now.x - lastPosition.x, now.z - lastPosition.z) * 20;
            bps += ((float) Math.min(moved, 200) - bps) * 0.35f;
        }
        lastPosition = now;
        boolean hurt = client.player.hurtTime > 0;
        if (hurt && !wasHurt) streak = 0;
        wasHurt = hurt;

        // Ziel: nur was sichtbar ist, nie etwas hinter Wänden
        if (client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living.isAlive() && !living.isInvisible()) {
            target = living;
            targetSeen = System.currentTimeMillis();
        }
        if (target != null && (!target.isAlive() || target.isInvisible() || target.getEntityWorld() != client.world
            || System.currentTimeMillis() - targetSeen > KEEP_TARGET || !client.player.canSee(target))) {
            target = null;
        }
    }

    /** Der letzte eigene Schlag war ein Krit (für Treffermarker) */
    static boolean lastCrit;

    /** Leben des Ziels beim letzten Schlag (für den Treffermarker „Text“) */
    static float healthAtHit = -1;

    static void attacked(Entity entity) {
        if (entity instanceof LivingEntity living && !living.isInvisible()) {
            healthAtHit = Visuals.health(living);
            // Combo zählt Treffer, zwischen denen höchstens 2 Sekunden liegen
            combo = System.currentTimeMillis() - lastHit < 2000 ? combo + 1 : 1;
            hits++;
            streak++;
            target = living;
            targetSeen = lastHit = System.currentTimeMillis();
        }
    }

    private static int blocks;

    /** Abgebaute Blöcke seit dem Start des Spiels */
    static int blocks() {
        return blocks;
    }

    static void blockBroken() {
        blocks++;
    }

    /** Ganze Tage bis zum nächsten Datum; 0 am Tag selbst */
    static long daysUntil(java.time.LocalDate today, int month, int day) {
        java.time.LocalDate next = today.withDayOfMonth(1).withMonth(month).withDayOfMonth(day);
        return java.time.temporal.ChronoUnit.DAYS.between(today, next.isBefore(today) ? next.plusYears(1) : next);
    }

    private static int jumps;

    /** Sprünge seit dem Start des Spiels */
    static int jumps() {
        return jumps;
    }

    static void jumped() {
        jumps++;
    }

    static int hits() {
        return hits;
    }

    static int combo() {
        return System.currentTimeMillis() - lastHit < 2000 ? combo : 0;
    }

    static LivingEntity target() {
        return target;
    }

    /** 1 direkt nach einem Treffer, in 0,7 s weich auf 0 */
    static float hitFade() {
        float t = (System.currentTimeMillis() - lastHit) / 700f;
        return t >= 1 ? 0 : 1 - t * t;
    }

    static boolean recentlyHit() {
        return System.currentTimeMillis() - lastHit < FLASH;
    }
}
