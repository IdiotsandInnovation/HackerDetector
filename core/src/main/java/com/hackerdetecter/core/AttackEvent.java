package com.hackerdetecter.core;

/** A melee hit by a remote player that the engine attributed with reasonable confidence. */
public final class AttackEvent {
    public final TrackedPlayer attacker;
    public final int victimId;
    /** Null if the victim is not a player (mob, armor stand, ...). */
    public final TrackedPlayer victim;
    /** Victim hitbox at the time the hurt packet arrived. */
    public final Box victimBox;
    public final long tick;
    /** True if the server told us who the attacker was (1.19.4+), false if inferred. */
    public final boolean exact;

    private double reach = Double.NaN;
    private double angle = Double.NaN;

    public AttackEvent(TrackedPlayer attacker, int victimId, TrackedPlayer victim, Box victimBox, long tick, boolean exact) {
        this.attacker = attacker;
        this.victimId = victimId;
        this.victim = victim;
        this.victimBox = victimBox;
        this.tick = tick;
        this.exact = exact;
    }

    /**
     * Smallest eye-to-hitbox distance over the last few ticks of both players' history,
     * which compensates for interpolation and network jitter (always errs low).
     */
    public double reach() {
        if (Double.isNaN(reach)) {
            double best = Double.MAX_VALUE;
            for (int a = 0; a <= 3; a++) {
                PlayerSnapshot s = attacker.snap(a);
                if (s == null) break;
                for (Box b : victimBoxes()) {
                    best = Math.min(best, b.distanceTo(s.x, s.eyeY(), s.z));
                }
            }
            reach = best == Double.MAX_VALUE ? 0 : best;
        }
        return reach;
    }

    /** Smallest angle (deg) between the attacker's crosshair and the victim hitbox over the last few ticks. */
    public double angleOff() {
        if (Double.isNaN(angle)) {
            double best = Double.MAX_VALUE;
            for (int a = 0; a <= 3; a++) {
                PlayerSnapshot s = attacker.snap(a);
                if (s == null) break;
                for (Box b : victimBoxes()) {
                    best = Math.min(best, MathUtil.angleOffBox(s, b.expand(0.1)));
                }
            }
            angle = best == Double.MAX_VALUE ? 0 : best;
        }
        return angle;
    }

    private Box[] victimBoxes() {
        if (victim == null || victim.size() == 0) return new Box[]{victimBox};
        int n = Math.min(4, victim.size());
        Box[] out = new Box[n + 1];
        for (int i = 0; i < n; i++) out[i] = victim.snap(i).box();
        out[n] = victimBox;
        return out;
    }
}
