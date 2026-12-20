package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/**
 * Average horizontal speed over one second. Potion effects of other players are not sent to us,
 * so the default limit leaves room for Speed II sprint-jumping (~10 b/s).
 */
public final class SpeedCheck extends Check {
    public SpeedCheck(Engine engine) {
        super(engine, "Speed", 3.0, 0.1);
        setting("maxBps", 11.5, "Max average horizontal speed in blocks/second (sprint-jump ~7.1, with Speed II ~10).");
        setting("windowTicks", 20, "Ticks averaged.");
    }

    private static final class State {
        double sum;
        int n;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        double d = Movement.horizontal(p, 0);
        if (Double.isNaN(d) || Movement.exempt(engine, p, 40, 20) || p.env(0).ceiling) {
            st.sum = 0;
            st.n = 0;
            return;
        }
        st.sum += d;
        st.n++;
        int window = cfg().getInt("speed.windowTicks");
        if (st.n >= window) {
            double bps = st.sum / st.n * 20.0;
            double max = cfg().getDouble("speed.maxBps");
            if (bps > max) {
                flag(p, 1 + (bps - max) / 3, String.format(Locale.ROOT, "%.1f blocks/s", bps));
            }
            st.sum = 0;
            st.n = 0;
        }
    }
}
