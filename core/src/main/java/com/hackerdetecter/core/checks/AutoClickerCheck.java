package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.List;
import java.util.Locale;

/**
 * Click rate and click timing, from arm swing packets.
 * <ul>
 *   <li><b>CPS</b>: sustained click rate above a configurable limit.</li>
 *   <li><b>Consistency</b>: the server relays swings on its 50ms tick, so human intervals jump between
 *       multiples of 50ms; a fixed-delay clicker produces near identical intervals.</li>
 * </ul>
 */
public final class AutoClickerCheck extends Check {
    private static final long MS = 1_000_000L;

    public AutoClickerCheck(Engine engine) {
        super(engine, "AutoClicker", 3.0, 0.1);
        setting("maxCps", 20, "Sustained clicks per second above this are flagged (drag/butterfly clicking can legitimately exceed ~15).");
        setting("consistencySamples", 30, "Consecutive click intervals analysed for consistency.");
        setting("consistencyStdMs", 8, "Interval standard deviation (ms) below which clicking is considered machine-perfect.");
    }

    private static final class State {
        long lastCpsFlag = Long.MIN_VALUE / 2;
        long lastConsistencyFlag = Long.MIN_VALUE / 2;
    }

    @Override
    public void onSwing(TrackedPlayer p, long now) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        List<Long> swings = p.swings();
        int n = swings.size();

        // --- CPS over the last 2 seconds (span based so lag bursts do not inflate it)
        int first = n - 1;
        while (first > 0 && now - swings.get(first - 1) <= 2000 * MS) first--;
        int count = n - first;
        long span = swings.get(n - 1) - swings.get(first);
        if (count >= 10 && span >= 1000 * MS && now - st.lastCpsFlag > 1000 * MS) {
            double cps = (count - 1) / (span / 1e9);
            double max = cfg().getDouble("autoclicker.maxCps");
            if (cps > max) {
                st.lastCpsFlag = now;
                flag(p, 1 + (cps - max) / 5, String.format(Locale.ROOT, "%.1f CPS", cps));
            }
        }

        // --- consistency
        int samples = cfg().getInt("autoclicker.consistencySamples");
        if (n < samples + 1 || now - st.lastConsistencyFlag < 3000 * MS) return;
        double sum = 0, sumSq = 0;
        for (int i = n - samples; i < n; i++) {
            double ms = (swings.get(i) - swings.get(i - 1)) / (double) MS;
            if (ms > 250 || ms < 1) return; // pause or same-packet burst: not a clicking streak
            sum += ms;
            sumSq += ms * ms;
        }
        double mean = sum / samples;
        double std = Math.sqrt(Math.max(0, sumSq / samples - mean * mean));
        if (std < cfg().getDouble("autoclicker.consistencyStdMs")) {
            st.lastConsistencyFlag = now;
            flag(p, 1.5, String.format(Locale.ROOT, "%.1f CPS with %.1fms deviation", 1000 / mean, std));
        }
    }
}
