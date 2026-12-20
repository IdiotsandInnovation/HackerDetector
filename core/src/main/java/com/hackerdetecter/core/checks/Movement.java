package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

/** Shared helpers for movement checks. */
final class Movement {
    private Movement() {}

    static boolean within(Engine e, long eventTick, int ticks) {
        return e.tick() - eventTick <= ticks;
    }

    /** Horizontal distance moved between history entries {@code back+1} and {@code back}; NaN if unknown. */
    static double horizontal(TrackedPlayer p, int back) {
        PlayerSnapshot a = p.snap(back), b = p.snap(back + 1);
        if (a == null || b == null) return Double.NaN;
        return MathUtil.hypot(a.x - b.x, a.z - b.z);
    }

    /**
     * True if this player's movement right now can't be judged: creative/spectator/unknown mode,
     * vehicles, elytra, recent teleport/knockback/special blocks, or just appeared.
     */
    static boolean exempt(Engine e, TrackedPlayer p, int velocityTicks, int specialTicks) {
        PlayerSnapshot s = p.current();
        return s == null
                || (!e.combatWorld() && e.config().getBool("movement.onlyInCombatWorlds"))
                || s.exemptFromMovement()
                || within(e, p.lastExemptTick, 20)
                || within(e, p.firstSeenTick, 10)
                || within(e, p.lastTeleportTick, 10)
                || within(e, p.lastVelocityTick, velocityTicks)
                // PvP knockback is never sent to us, so treat every hurt as a possible knockback
                || within(e, p.lastHurtTick, velocityTicks)
                || within(e, p.lastSpecialTick, specialTicks);
    }
}
