package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * "Laggers": cheats that make your client stutter when they hit you. Your client measures the symptoms
 * directly, and blames the player who hit you at that moment:
 * <ul>
 *   <li><b>Packet flood</b>: incoming packets jump far above your normal rate;</li>
 *   <li><b>Freeze</b>: your game stops ticking for a noticeable time;</li>
 *   <li><b>Absurd knockback</b>: you get launched faster than any vanilla hit can.</li>
 * </ul>
 * Your own PC also stutters sometimes, so this needs the symptom to line up with their hits more than once.
 */
public final class LaggerCheck extends Check {
    /** No judging right after joining a world: chunk loading floods packets and stalls the game legitimately. */
    private static final int JOIN_GRACE_TICKS = 200;

    private final int[] ring = new int[20];
    private int ringPos;
    private double baseline = -1;
    private final List<Anomaly> anomalies = new ArrayList<Anomaly>();
    /** Hit tick an anomaly has already been blamed on, so one hit flags at most once per kind. */
    private long seenKnockbackTick = Long.MIN_VALUE;
    private long floodBlamedHit = Long.MIN_VALUE, freezeBlamedHit = Long.MIN_VALUE, launchBlamedHit = Long.MIN_VALUE;

    public LaggerCheck(Engine engine) {
        super(engine, "Lagger", 2.0, 0.02);
        setting("windowTicks", 30, "An anomaly within this many ticks of a hit on you is blamed on that hit.");
        setting("floodMultiplier", 4, "Packets per second this many times your normal rate count as a flood.");
        setting("floodMin", 1500, "...and at least this many packets per second.");
        setting("freezeMillis", 300, "Your game not ticking for this long counts as a freeze.");
        setting("maxKnockback", 4.0, "Velocity (blocks/tick) applied to you above this is impossible from a vanilla hit.");
    }

    private static final class Anomaly {
        final long tick;
        final int kind; // 0 flood, 1 freeze, 2 launch
        final String detail;

        Anomaly(long tick, int kind, String detail) {
            this.tick = tick;
            this.kind = kind;
            this.detail = detail;
        }
    }

    @Override
    public void onClientTick() {
        long t = engine.tick();
        ring[ringPos] = engine.packetsThisTick();
        ringPos = (ringPos + 1) % ring.length;
        int perSecond = 0;
        for (int n : ring) perSecond += n;
        int window = cfg().getInt("lagger.windowTicks");
        boolean settled = t - engine.worldStartTick() > JOIN_GRACE_TICKS;
        boolean nearHit = t - engine.hitOnYouTick() <= window + 20;

        // --- record anomalies
        boolean anomaly = false;
        if (settled && baseline > 0 && perSecond > Math.max(cfg().getDouble("lagger.floodMin"), baseline * cfg().getDouble("lagger.floodMultiplier"))) {
            anomalies.add(new Anomaly(t, 0, String.format(Locale.ROOT, "packet flood: %d packets/s (your normal ~%.0f)", perSecond, baseline)));
            anomaly = true;
        }
        long gap = engine.tickGapMillis();
        if (settled && gap >= cfg().getDouble("lagger.freezeMillis")) {
            anomalies.add(new Anomaly(t, 1, "your game froze for " + gap + "ms"));
            anomaly = true;
        }
        // velocity packets arrive between ticks: pick up any we haven't looked at yet
        if (engine.localKnockbackTick() > seenKnockbackTick) {
            seenKnockbackTick = engine.localKnockbackTick();
            if (engine.localKnockback() > cfg().getDouble("lagger.maxKnockback")) {
                anomalies.add(new Anomaly(seenKnockbackTick, 2, String.format(Locale.ROOT, "launched you at %.1f blocks/tick", engine.localKnockback())));
            }
        }
        // normal rate, learned while nobody is hitting you and nothing odd is happening
        if (!anomaly && !nearHit) {
            baseline = baseline < 0 ? Math.max(perSecond, 1) : 0.98 * baseline + 0.02 * perSecond;
        }

        // --- blame anomalies that line up with the latest hit on you (attribution can lag the symptom by a tick or two)
        TrackedPlayer attacker = engine.hitOnYouBy();
        long hit = engine.hitOnYouTick();
        Iterator<Anomaly> it = anomalies.iterator();
        while (it.hasNext()) {
            Anomaly a = it.next();
            if (t - a.tick > window + 20) {
                it.remove();
                continue;
            }
            if (attacker == null || !engine.checkable(attacker) || a.tick < hit - 5 || a.tick > hit + window) continue;
            if (a.kind == 0 && floodBlamedHit != hit) {
                floodBlamedHit = hit;
                flag(attacker, 1, a.detail + " right after their hit");
            } else if (a.kind == 1 && freezeBlamedHit != hit) {
                freezeBlamedHit = hit;
                flag(attacker, 0.75, a.detail + " right after their hit");
            } else if (a.kind == 2 && launchBlamedHit != hit) {
                launchBlamedHit = hit;
                flag(attacker, 1.5, a.detail + " with their hit");
            } else {
                continue;
            }
            it.remove();
        }
    }
}
