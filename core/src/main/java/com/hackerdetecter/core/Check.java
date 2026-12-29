package com.hackerdetecter.core;

import java.util.List;
import java.util.Locale;

/** Base class for all detections. Only remote, non-ignored players are ever passed in. */
public abstract class Check {
    protected final Engine engine;
    private final String name;
    private final String key;

    protected Check(Engine engine, String name, double threshold, double decayPerSecond) {
        this.engine = engine;
        this.name = name;
        this.key = name.toLowerCase(Locale.ROOT).replace(" ", "");
        HDConfig c = engine.config();
        c.define(key + ".enabled", "true", null);
        c.define(key + ".threshold", String.valueOf(threshold), null);
        c.define(key + ".decay", String.valueOf(decayPerSecond), null);
    }

    public final String name() {
        return name;
    }

    public final String key() {
        return key;
    }

    public boolean enabled() {
        return cfg().getBool(key + ".enabled");
    }

    protected HDConfig cfg() {
        return engine.config();
    }

    /** Defines and reads a check-specific setting: {@code <check>.<sub>}. */
    protected double setting(String sub, double def, String comment) {
        cfg().define(key + "." + sub, String.valueOf(def), comment);
        return cfg().getDouble(key + "." + sub);
    }

    protected void flag(TrackedPlayer p, double amount, String detail) {
        engine.violations().flag(p, this, amount, detail);
    }

    public void onTick(TrackedPlayer p) {}

    /**
     * @param primary the hit with the smallest reach of this attacker in this tick
     * @param all     every hit this attacker landed this tick (sweep attacks hit several)
     */
    public void onAttack(AttackEvent primary, List<AttackEvent> all) {}

    /**
     * Any melee hit (by anyone, including you) on a tracked, checkable player. Used to judge how the victim reacts.
     * Called after {@link #onAttack}.
     */
    public void onPlayerHit(AttackEvent e) {}

    public void onSwing(TrackedPlayer p, long nanos) {}

    /** Once per client tick, after all player checks and hits (client-level checks). */
    public void onClientTick() {}

    /**
     * Server-sent velocity for a player that was hurt within the last few ticks. Rare in PvP: vanilla sends
     * player-vs-player knockback only to the victim, so other clients normally never get this.
     */
    public void onKnockback(TrackedPlayer p, double vx, double vy, double vz) {}

    /** A non-solid block just became solid, directly under {@code p}'s feet. */
    public void onBlockPlacedUnder(TrackedPlayer p, int x, int y, int z) {}
}
