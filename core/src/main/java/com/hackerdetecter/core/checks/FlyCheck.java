package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/**
 * Staying in the air without falling. Every vanilla jump (even with Jump Boost) has come back down
 * within two seconds; hovering or climbing through air for that long is flight.
 * Known false positives: Levitation effect, server-granted /fly.
 */
public final class FlyCheck extends Check {
    public FlyCheck(Engine engine) {
        super(engine, "Fly", 2.0, 0.05);
        setting("airTicks", 40, "Ticks with no ground/liquid/ladder nearby before judging.");
        setting("minDrop", 1.0, "A legit player in the air for airTicks has fallen at least this far (blocks).");
    }

    private static final class State {
        long lastFlag = Long.MIN_VALUE / 2;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        int air = Math.max(10, Math.min(TrackedPlayer.HISTORY, cfg().getInt("fly.airTicks")));
        if (p.airTicks < air || p.size() < air) return;
        if (Movement.exempt(engine, p, 60, air + 5) || Movement.within(engine, p.lastBouncyTick, 100)) return;
        if (engine.tick() - st.lastFlag < air) return;
        double dy = p.snap(0).y - p.snap(air - 1).y;
        if (dy > -cfg().getDouble("fly.minDrop")) {
            st.lastFlag = engine.tick();
            flag(p, 1, String.format(Locale.ROOT, "airborne %.1fs, height change %+.2f", p.airTicks / 20.0, dy));
        }
    }
}
