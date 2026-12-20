package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.AttackEvent;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.List;
import java.util.Locale;

/**
 * Aim assist / aimbot heuristics, using the rotations the server relays (which include "silent" cheat rotations).
 * <ul>
 *   <li><b>Tracking</b>: while fighting a moving target, a human's crosshair wobbles around the hitbox;
 *       aim assist keeps the yaw locked on the target's centre tick after tick.</li>
 *   <li><b>Snap</b>: a huge single-tick rotation that lands almost exactly on the target's centre, right before a hit.</li>
 * </ul>
 */
public final class AimCheck extends Check {
    public AimCheck(Engine engine) {
        super(engine, "Aim", 4.0, 0.08);
        setting("samples", 20, "Tracking samples (ticks of active aiming at a moving target) per evaluation.");
        setting("precision", 1.6, "Yaw error to the target centre (degrees) that counts as 'locked on'. Packets quantize yaw to 1.4 degrees.");
        setting("lockedRatio", 0.9, "Fraction of samples that must be locked on to flag.");
        setting("snapDegrees", 75, "Single tick yaw change that counts as a snap.");
        setting("snapPrecision", 3.0, "Max yaw error to the target centre right after a snap.");
    }

    private static final class State {
        long victimId = -1;
        int samples;
        int locked;
        double errSum;
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
        if (engine.tick() - p.lastAttackTick > 40) {
            reset(st);
            return;
        }
        if (st.victimId != p.lastVictimId) {
            reset(st);
            st.victimId = p.lastVictimId;
        }
        TrackedPlayer v = engine.player(p.lastVictimId);
        if (v == null || v.size() < 2 || p.size() < 2) return;
        PlayerSnapshot s0 = p.snap(0), s1 = p.snap(1), v0 = v.snap(0), v1 = v.snap(1);
        double dist = MathUtil.hypot(v0.x - s0.x, v0.z - s0.z);
        if (dist < 1.2 || dist > 6) return; // too close: tiny moves swing the angle wildly
        double req0 = MathUtil.yawTo(s0.x, s0.z, v0.x, v0.z);
        double req1 = MathUtil.yawTo(s1.x, s1.z, v1.x, v1.z);
        double targetMove = Math.abs(MathUtil.wrap(req0 - req1));
        double rotation = Math.abs(MathUtil.wrap(s0.yaw - s1.yaw));
        if (targetMove < 1.5 || rotation < 1.0) return; // only judge active tracking of a moving target
        double err = Math.abs(MathUtil.wrap(s0.yaw - req0));
        st.samples++;
        st.errSum += err;
        if (err <= cfg().getDouble("aim.precision")) st.locked++;
        int need = cfg().getInt("aim.samples");
        if (st.samples >= need) {
            double ratio = st.locked / (double) st.samples;
            if (ratio >= cfg().getDouble("aim.lockedRatio")) {
                flag(p, 1, String.format(Locale.ROOT, "tracking locked %.0f%%, avg error %.2f\u00b0", ratio * 100, st.errSum / st.samples));
            }
            reset(st);
            st.victimId = p.lastVictimId;
        }
    }

    private static void reset(State st) {
        st.victimId = -1;
        st.samples = 0;
        st.locked = 0;
        st.errSum = 0;
    }

    @Override
    public void onAttack(AttackEvent e, List<AttackEvent> all) {
        TrackedPlayer a = e.attacker;
        double snapDeg = cfg().getDouble("aim.snapDegrees");
        double precision = cfg().getDouble("aim.snapPrecision");
        double cx = e.victimBox.centerX(), cz = e.victimBox.centerZ();
        for (int k = 0; k <= 2; k++) {
            PlayerSnapshot after = a.snap(k), before = a.snap(k + 1);
            if (after == null || before == null) return;
            double rot = Math.abs(MathUtil.wrap(after.yaw - before.yaw));
            if (rot < snapDeg) continue;
            if (MathUtil.hypot(cx - after.x, cz - after.z) < 1.2) return;
            double err = Math.abs(MathUtil.wrap(after.yaw - MathUtil.yawTo(after.x, after.z, cx, cz)));
            if (err <= precision) {
                flag(a, 1.5, String.format(Locale.ROOT, "snapped %.0f\u00b0 onto target (%.1f\u00b0 off centre)", rot, err));
            }
            return;
        }
    }
}
