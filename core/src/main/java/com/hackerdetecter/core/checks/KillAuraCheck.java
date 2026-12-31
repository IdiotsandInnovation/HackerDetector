package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.AttackEvent;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Two KillAura giveaways: hitting something the crosshair is nowhere near, and hitting several
 * targets that are far apart within a couple of ticks (sweep attacks only reach ~1 block around the target).
 */
public final class KillAuraCheck extends Check {
    public KillAuraCheck(Engine engine) {
        super(engine, "KillAura", 3.0, 0.1);
        setting("maxAngle", 45, "Degrees between the attacker's crosshair and the victim's hitbox before a hit counts as off-target.");
        setting("multiWindowTicks", 4, "Window for multi-target detection.");
        setting("multiDistance", 3.5, "Victims hit within the window further apart than this (blocks) count as multi-aura.");
    }

    private static final class Hit {
        final long tick;
        final int victim;
        final double x, y, z;

        Hit(long tick, int victim, double x, double y, double z) {
            this.tick = tick;
            this.victim = victim;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    @Override
    public void onAttack(AttackEvent primary, List<AttackEvent> all) {
        TrackedPlayer a = primary.attacker;
        double angle = primary.angleOff();
        if (angle > cfg().getDouble("killaura.maxAngle")) {
            flag(a, 1, String.format(Locale.ROOT, "hit %.0f\u00b0 off-target", angle));
        }

        @SuppressWarnings("unchecked")
        List<Hit> hits = a.data(this, new TrackedPlayer.Factory<List<Hit>>() {
            @Override
            public List<Hit> create() {
                return new ArrayList<Hit>();
            }
        });
        long window = (long) cfg().getDouble("killaura.multiWindowTicks");
        Iterator<Hit> it = hits.iterator();
        while (it.hasNext()) {
            if (primary.tick - it.next().tick > window) it.remove();
        }
        // only the primary (closest) victim counts: other same-tick victims are legit sweep hits
        Hit now = new Hit(primary.tick, primary.victimId, primary.victimBox.centerX(), primary.victimBox.centerY(), primary.victimBox.centerZ());
        double far = cfg().getDouble("killaura.multiDistance");
        for (Hit h : hits) {
            if (h.victim == now.victim) continue;
            double d = Math.sqrt(sq(h.x - now.x) + sq(h.y - now.y) + sq(h.z - now.z));
            if (d > far) {
                flag(a, 1.5, String.format(Locale.ROOT, "hit 2 targets %.1f blocks apart in %d ticks", d, now.tick - h.tick));
                break;
            }
        }
        hits.add(now);
    }

    private static double sq(double d) {
        return d * d;
    }
}
