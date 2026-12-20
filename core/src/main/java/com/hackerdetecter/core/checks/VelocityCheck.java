package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;
import com.hackerdetecter.core.WorldView;

import java.util.Locale;

/**
 * Anti-knockback. When a player is hit the server tells everyone the knockback velocity; the victim's
 * own client is supposed to apply it. If they barely move along the knockback direction, they cancelled it.
 */
public final class VelocityCheck extends Check {
    public VelocityCheck(Engine engine) {
        super(engine, "Velocity", 3.0, 0.08);
        setting("minRatio", 0.3, "Fraction of the expected knockback distance a player must travel.");
        setting("observeTicks", 10, "Ticks observed after the knockback (covers interpolation delay).");
    }

    private static final class State {
        boolean active;
        long start;
        double x0, z0, dirX, dirZ, expected, best;
    }

    @Override
    public void onKnockback(TrackedPlayer p, double vx, double vy, double vz) {
        State st = state(p);
        double h = MathUtil.hypot(vx, vz);
        PlayerSnapshot s = p.current();
        st.active = false;
        if (h < 0.2 || s == null || s.exemptFromMovement()) return;
        st.active = true;
        st.start = engine.tick();
        st.x0 = s.x;
        st.z0 = s.z;
        st.dirX = vx / h;
        st.dirZ = vz / h;
        // ~1 tick at full speed then air friction 0.91 for a few ticks; deliberately conservative
        st.expected = h * 3.5;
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
            st.active = false;
            double ratio = st.best / st.expected;
            if (ratio < cfg().getDouble("velocity.minRatio")) {
                flag(p, 1, String.format(Locale.ROOT, "took %.0f%% knockback", Math.max(0, ratio) * 100));
            }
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
