package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/** Using an item (eating, blocking, drawing a bow) slows walking to ~20%. Moving at full speed while doing it is NoSlow. */
public final class NoSlowCheck extends Check {
    public NoSlowCheck(Engine engine) {
        super(engine, "NoSlow", 3.0, 0.1);
        setting("maxBps", 4.0, "Max ground speed (blocks/s) while using an item (vanilla ~1.3, with Speed II ~1.8).");
        setting("samples", 10, "Ground ticks averaged while using an item.");
    }

    private static final class State {
        int useTicks;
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
        PlayerSnapshot s = p.current();
        if (!s.usingItem || Movement.exempt(engine, p, 20, 10)) {
            st.useTicks = 0;
            st.sum = 0;
            st.n = 0;
            return;
        }
        st.useTicks++;
        // let sprint momentum decay first, and only judge ground movement (air keeps momentum)
        if (st.useTicks <= 6 || p.airTicks > 0 || p.env(1) == null || !p.env(1).support) return;
        double d = Movement.horizontal(p, 0);
        if (Double.isNaN(d)) return;
        st.sum += d;
        st.n++;
        if (st.n >= cfg().getInt("noslow.samples")) {
            double bps = st.sum / st.n * 20;
            if (bps > cfg().getDouble("noslow.maxBps")) {
                flag(p, 1, String.format(Locale.ROOT, "%.1f blocks/s while using an item", bps));
            }
            st.sum = 0;
            st.n = 0;
        }
    }
}
