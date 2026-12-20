package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.AttackEvent;
import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;
import com.hackerdetecter.core.WorldView;

import java.util.Locale;

/**
 * Anti-knockback (Velocity). Vanilla sends player-vs-player knockback only to the victim, so we can't
 * read it from a packet. Instead we predict it: every melee hit pushes the victim at least 0.4 blocks/tick
 * directly away from the attacker (less only with knockback resistance, e.g. netherite armor). The victim's
 * own client is supposed to apply that. If they barely move away over the next few ticks, they cancelled it.
 * <p>
 * Works for hits by anyone, including your own hits on a cheater.
 */
public final class VelocityCheck extends Check {
    /** Vanilla base melee knockback strength (1.8 through 26.x). */
    private static final double BASE_KNOCKBACK = 0.4;

    public VelocityCheck(Engine engine) {
        super(engine, "Velocity", 3.0, 0.08);
        setting("minRatio", 0.35, "Fraction of the expected knockback distance a player must travel away from the attacker.");
        setting("observeTicks", 8, "Ticks observed after the hit (covers the victim's and your latency).");
    }

    private static final class State {
        boolean active;
        long start;
        double x0, z0, dirX, dirZ, expected, best;
    }

    @Override
    public void onPlayerHit(AttackEvent e) {
        TrackedPlayer p = e.victim;
        PlayerSnapshot v = p.current(), a = e.attacker.current();
        if (v == null || a == null) return;
        double dx = v.x - a.x, dz = v.z - a.z;
        double d = MathUtil.hypot(dx, dz);
        if (d < 0.1) return;
        double strength = BASE_KNOCKBACK * (1 - Math.max(0, Math.min(1, v.knockbackResistance)));
        start(p, v, dx / d, dz / d, strength);
    }

    @Override
    public void onKnockback(TrackedPlayer p, double vx, double vy, double vz) {
        // a real velocity packet (rare in PvP) is better than our prediction
        double h = MathUtil.hypot(vx, vz);
        PlayerSnapshot v = p.current();
        if (h < 0.2 || v == null) return;
        State st = state(p);
        if (st.active && engine.tick() - st.start <= 2) {
            st.dirX = vx / h;
            st.dirZ = vz / h;
            st.expected = h * 3.5;
        } else {
            start(p, v, vx / h, vz / h, h);
        }
    }

    private void start(TrackedPlayer p, PlayerSnapshot v, double dirX, double dirZ, double strength) {
        State st = state(p);
        // combo hits arrive every ~10 ticks: judge the previous hit first if we saw enough of it
        if (st.active && engine.tick() - st.start >= 6) evaluate(p, st);
        st.active = false;
        if (strength < 0.15 || v.exemptFromMovement()) return;
        st.active = true;
        st.start = engine.tick();
        st.x0 = v.x;
        st.z0 = v.z;
        st.dirX = dirX;
        st.dirZ = dirZ;
        // ~1 tick at full speed then air friction 0.91 for a few ticks, minus the victim's own input; conservative
        st.expected = strength * 3.5;
        st.best = 0;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = state(p);
        if (!st.active) return;
        PlayerSnapshot s = p.current();
        if (s.exemptFromMovement() || p.lastTeleportTick >= st.start || p.env(0).liquid || p.env(0).web
                || p.env(0).climbable || blocked(engine.world(), s, st)) {
            st.active = false;
            return;
        }
        st.best = Math.max(st.best, (s.x - st.x0) * st.dirX + (s.z - st.z0) * st.dirZ);
        if (engine.tick() - st.start >= cfg().getInt("velocity.observeTicks")) {
            evaluate(p, st);
        }
    }

    private void evaluate(TrackedPlayer p, State st) {
        st.active = false;
        double ratio = st.best / st.expected;
        if (ratio < cfg().getDouble("velocity.minRatio")) {
            flag(p, 1, String.format(Locale.ROOT, "took %.0f%% knockback", Math.max(0, ratio) * 100));
        }
    }

    /** A wall in the knockback direction legitimately stops the player. */
    private static boolean blocked(WorldView w, PlayerSnapshot s, State st) {
        if (w == null) return true;
        double px = s.x + st.dirX * (s.width / 2 + 0.4), pz = s.z + st.dirZ * (s.width / 2 + 0.4);
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        for (int dy = 0; dy <= 1; dy++) {
            BlockKind k = w.blockAt(bx, (int) Math.floor(s.y + 0.1) + dy, bz);
            if (k != null && k != BlockKind.AIR && k != BlockKind.LIQUID) return true;
        }
        return false;
    }

    private State state(TrackedPlayer p) {
        return p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
    }
}
