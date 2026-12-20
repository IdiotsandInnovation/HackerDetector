package com.hackerdetecter.core;

import java.util.HashMap;
import java.util.Map;

/** Per player, per check violation levels with linear decay and alert throttling. */
public final class Violations {
    private final Engine engine;
    private final Map<String, double[]> levels = new HashMap<String, double[]>(); // {vl, lastUpdateMillis, lastAlertMillis}
    private Clock clock = new Clock() {
        @Override
        public long millis() {
            return System.currentTimeMillis();
        }
    };

    Violations(Engine engine) {
        this.engine = engine;
    }

    public interface Clock {
        long millis();
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public double get(String player, Check check) {
        double[] v = levels.get(player + "|" + check.key());
        return v == null ? 0 : decayed(v, check, clock.millis());
    }

    void flag(TrackedPlayer p, Check check, double amount, String detail) {
        long now = clock.millis();
        String k = p.name + "|" + check.key();
        double[] v = levels.get(k);
        if (v == null) {
            v = new double[]{0, now, -1e18};
            levels.put(k, v);
        }
        v[0] = decayed(v, check, now) + amount;
        v[1] = now;
        HDConfig c = engine.config();
        boolean debug = c.getBool("alerts.debug");
        double threshold = c.getDouble(check.key() + ".threshold");
        long cooldown = (long) (c.getDouble("alerts.cooldownSeconds") * 1000);
        if (!c.getBool("alerts.enabled")) return;
        boolean real = v[0] >= threshold;
        if (real && now - (long) v[2] >= cooldown) {
            v[2] = now;
            engine.sink().alert(p.name, check.name(), detail, Math.round(v[0] * 10) / 10.0, false);
        } else if (debug) {
            // debug: every single flag, no cooldown
            engine.sink().alert(p.name, check.name(), detail, Math.round(v[0] * 10) / 10.0, !real);
        }
    }

    private double decayed(double[] v, Check check, long now) {
        double decay = engine.config().getDouble(check.key() + ".decay");
        return Math.max(0, v[0] - decay * (now - v[1]) / 1000.0);
    }

    void clear() {
        levels.clear();
    }
}
