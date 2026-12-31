package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/**
 * Fake lag / blink. These cheats hold back the player's movement packets and release them in a burst,
 * so they can't be hit while "frozen" and land hits from where the server thinks they were.
 * To everyone else that looks like: a moving player stops updating for a while, then jumps the whole
 * distance in a single tick.
 * <p>
 * A server lag spike, or your own connection stalling, freezes everyone at once. So this only counts
 * when at least one other player kept moving during the freeze. A genuinely laggy connection looks
 * identical, so a flag needs several freezes within a short time.
 */
public final class FakeLagCheck extends Check {
    public FakeLagCheck(Engine engine) {
        super(engine, "FakeLag", 3.0, 0.05);
        setting("minFreezeTicks", 5, "Ticks without any position/rotation update (while others update) that count as a freeze.");
        setting("minJump", 1.2, "Blocks covered in the single tick after the freeze.");
    }

    private static final class State {
        /** Average distance per moving tick before the freeze. */
        double speed;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        if (p.lastMoveTick != engine.tick() || p.size() < 2) return;
        long gap = p.lastMoveTick - p.prevMoveTick;
        PlayerSnapshot now = p.snap(0), before = p.snap(1);
        double jump = Math.sqrt(sq(now.x - before.x) + sq(now.y - before.y) + sq(now.z - before.z));
        double prevSpeed = st.speed;
        if (gap <= 2) {
            st.speed = 0.7 * st.speed + 0.3 * MathUtil.hypot(now.x - before.x, now.z - before.z) / gap;
            return;
        }
        st.speed = 0;
        long minFreeze = Math.max(3, cfg().getInt("fakelag.minFreezeTicks"));
        if (gap < minFreeze || gap > 60 || prevSpeed < 0.1) return;
        if (now.exemptFromMovement() || Movement.within(engine, p.lastTeleportTick, 2)) return;
        if (!engine.combatWorld() && cfg().getBool("movement.onlyInCombatWorlds")) return;
        double need = Math.max(cfg().getDouble("fakelag.minJump"), 0.6 * gap * prevSpeed);
        if (jump < need || !othersMovedDuring(p, gap)) return;
        flag(p, 1, String.format(Locale.ROOT, "froze %dms, then jumped %.1f blocks", gap * 50, jump));
    }

    /** True if some other loaded player's updates kept arriving while {@code p} was frozen. */
    private boolean othersMovedDuring(TrackedPlayer p, long gap) {
        // bits 1 .. gap-1 = the ticks strictly inside the freeze
        long mask = ((1L << (gap - 1)) - 1) << 1;
        for (TrackedPlayer q : engine.players()) {
            if (q == p || q.lastSeenTick != engine.tick()) continue;
            if ((q.moveBits & mask) != 0) return true;
        }
        return false;
    }

    private static double sq(double d) {
        return d * d;
    }
}
