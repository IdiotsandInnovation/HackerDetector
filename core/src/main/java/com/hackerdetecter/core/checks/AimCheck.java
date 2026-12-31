package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Box;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;
import com.hackerdetecter.core.WorldView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Aim assist / aimbot, using the rotations the server relays (which include "silent" cheat rotations).
 * <ul>
 *   <li><b>Locked sight</b>: their line of sight stays on another player (within {@code aim.sightRange} blocks,
 *       not through walls) for more than {@code aim.sightSeconds} seconds in a row, while their view turned more than
 *       {@code aim.sightRotation} degrees in total (tracking a moving target, not just staring at a still one).</li>
 *   <li><b>Melee accuracy</b>: of their attack swings (a swing with a player within {@code aim.meleeRange}),
 *       more than {@code aim.accuracy} had the crosshair on a player.</li>
 * </ul>
 */
public final class AimCheck extends Check {
    public AimCheck(Engine engine) {
        super(engine, "Aim", 2.0, 0.05);
        setting("sightRange", 20, "Line of sight length (blocks) used for the locked-sight rule.");
        setting("sightSeconds", 2, "Flag when the line of sight stays on a player for longer than this...");
        setting("sightRotation", 10, "...and their view turned more than this many degrees in total during the lock.");
        setting("accuracy", 0.85, "Flag when more than this fraction of attack swings had the crosshair on a player.");
        setting("accuracySamples", 30, "Attack swings per accuracy evaluation.");
        setting("meleeRange", 4, "A swing is an attack attempt if a player is within this many blocks; accurate if the crosshair is on one within it.");
    }

    private static final class State {
        int sightTicks;
        double sightRotation;
        String sightTarget = "";
        int attempts;
        int accurate;
    }

    private State state(TrackedPlayer p) {
        return p.data(this, new TrackedPlayer.Factory<State>() {
            @Override
            public State create() {
                return new State();
            }
        });
    }

    @Override
    public void onTick(TrackedPlayer p) {
        State st = state(p);
        PlayerSnapshot s = p.current();
        TrackedPlayer target = s.gameMode == PlayerSnapshot.SPECTATOR ? null : playerInSight(p, s, cfg().getDouble("aim.sightRange"));
        if (target == null) {
            st.sightTicks = 0;
            st.sightRotation = 0;
            return;
        }
        PlayerSnapshot prev = p.snap(1);
        if (st.sightTicks > 0 && prev != null) st.sightRotation += MathUtil.angle(prev.look(), s.look());
        st.sightTicks++;
        st.sightTarget = target.local ? "you" : target.name;
        int limit = (int) Math.round(cfg().getDouble("aim.sightSeconds") * 20);
        if (st.sightTicks > limit && st.sightRotation > cfg().getDouble("aim.sightRotation")) {
            flag(p, 1, String.format(Locale.ROOT, "line of sight locked on %s for %.1fs while turning %.0f\u00b0",
                    st.sightTarget, st.sightTicks / 20.0, st.sightRotation));
            st.sightTicks = 0; // flag again after another full period
            st.sightRotation = 0;
        }
    }

    @Override
    public void onSwing(TrackedPlayer p, long nanos) {
        PlayerSnapshot s = p.current();
        if (s == null) return;
        double range = cfg().getDouble("aim.meleeRange");
        if (!anyPlayerWithin(p, s, range)) return; // bridging/mining swings aren't attack attempts
        State st = state(p);
        st.attempts++;
        // the swing packet can be a tick ahead of the relayed rotation: accept either of the last two
        PlayerSnapshot prev = p.snap(1);
        if (playerInSight(p, s, range) != null || (prev != null && playerInSight(p, prev, range) != null)) st.accurate++;
        if (st.attempts >= cfg().getInt("aim.accuracySamples")) {
            double ratio = st.accurate / (double) st.attempts;
            if (ratio > cfg().getDouble("aim.accuracy")) {
                flag(p, 1, String.format(Locale.ROOT, "%.0f%% melee accuracy (%d/%d swings on a player)", ratio * 100, st.accurate, st.attempts));
            }
            st.attempts = 0;
            st.accurate = 0;
        }
    }

    private List<TrackedPlayer> others(TrackedPlayer p) {
        List<TrackedPlayer> out = new ArrayList<TrackedPlayer>(engine.players());
        TrackedPlayer local = engine.localPlayer();
        if (local != null) out.add(local);
        out.remove(p);
        return out;
    }

    private boolean anyPlayerWithin(TrackedPlayer p, PlayerSnapshot s, double range) {
        for (TrackedPlayer o : others(p)) {
            PlayerSnapshot t = o.current();
            if (t != null && t.box().distanceTo(s.x, s.eyeY(), s.z) <= range) return true;
        }
        return false;
    }

    /** The nearest player whose hitbox {@code s}'s line of sight hits within {@code range}, not through walls. */
    private TrackedPlayer playerInSight(TrackedPlayer p, PlayerSnapshot s, double range) {
        double[] look = s.look();
        double ex = s.x, ey = s.eyeY(), ez = s.z;
        TrackedPlayer best = null;
        double bestDist = Double.MAX_VALUE;
        for (TrackedPlayer o : others(p)) {
            PlayerSnapshot t = o.current();
            if (t == null) continue;
            Box box = t.box();
            double dist = box.distanceTo(ex, ey, ez);
            if (dist > range || dist >= bestDist) continue;
            if (!box.rayHits(ex, ey, ez, look[0], look[1], look[2], range)) continue;
            if (blocked(engine.world(), ex, ey, ez, look, dist)) continue;
            best = o;
            bestDist = dist;
        }
        return best;
    }

    /** True if a solid block sits on the ray before it reaches {@code dist}. */
    private static boolean blocked(WorldView w, double ex, double ey, double ez, double[] look, double dist) {
        if (w == null) return false;
        for (double d = 0.25; d < dist; d += 0.25) {
            int x = (int) Math.floor(ex + look[0] * d), y = (int) Math.floor(ey + look[1] * d), z = (int) Math.floor(ez + look[2] * d);
            BlockKind k = w.blockAt(x, y, z);
            if (k != null && k.isSupport()) return true;
        }
        return false;
    }
}
