package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/**
 * Vanilla only sprints forwards. Sprinting while moving sideways/backwards relative to the
 * server-side yaw means omni-sprint, or silent rotations from KillAura/Scaffold.
 */
public final class SprintCheck extends Check {
    public SprintCheck(Engine engine) {
        super(engine, "Sprint", 3.0, 0.1);
        setting("maxAngle", 100, "Degrees between movement and facing direction that cannot be sprinted.");
        setting("window", 20, "Ticks examined.");
        setting("ratio", 0.8, "Fraction of the window that must be invalid sprinting.");
    }

    private static final class State {
        int n, bad;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        PlayerSnapshot s = p.current(), prev = p.snap(1);
        double d = Movement.horizontal(p, 0);
        if (prev == null || !s.sprinting || s.swimming || Double.isNaN(d) || d < 0.18
                || Movement.exempt(engine, p, 20, 10)) {
            st.n = 0;
            st.bad = 0;
            return;
        }
        double moveYaw = MathUtil.yawTo(prev.x, prev.z, s.x, s.z);
        st.n++;
        if (Math.abs(MathUtil.wrap(moveYaw - s.yaw)) > cfg().getDouble("sprint.maxAngle")) st.bad++;
        if (st.n >= cfg().getInt("sprint.window")) {
            double ratio = st.bad / (double) st.n;
            if (ratio >= cfg().getDouble("sprint.ratio")) {
                flag(p, 1, String.format(Locale.ROOT, "sprinting against facing direction %.0f%% of the time", ratio * 100));
            }
            st.n = 0;
            st.bad = 0;
        }
    }
}
