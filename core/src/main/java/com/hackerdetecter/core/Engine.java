package com.hackerdetecter.core;

import com.hackerdetecter.core.checks.AimCheck;
import com.hackerdetecter.core.checks.AutoClickerCheck;
import com.hackerdetecter.core.checks.FlyCheck;
import com.hackerdetecter.core.checks.KillAuraCheck;
import com.hackerdetecter.core.checks.NoSlowCheck;
import com.hackerdetecter.core.checks.ReachCheck;
import com.hackerdetecter.core.checks.ScaffoldCheck;
import com.hackerdetecter.core.checks.SpeedCheck;
import com.hackerdetecter.core.checks.SprintCheck;
import com.hackerdetecter.core.checks.VelocityCheck;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Platform independent detection engine. A platform adapter drives it like this, on the client thread:
 *
 * <pre>
 * every client tick:   beginTick(world); updateLocal(me); update(other)...; endTick();
 * on packets:          onSwing / onHurt / onVelocity / onBlockPlaced
 * on world change:     reset()
 * </pre>
 */
public final class Engine {
    /** How long after a hurt packet we wait for the matching velocity packet (legacy attribution). */
    private static final int PENDING_TICKS = 4;
    /** Swing and hurt packets of one hit arrive within a few ms; allow for a tick of jitter. */
    private static final long SWING_WINDOW_NANOS = 120_000_000L;

    private final HDConfig config;
    private final AlertSink sink;
    private final Violations violations;
    private final List<Check> checks = new ArrayList<Check>();

    private WorldView world;
    private long tick;
    private final Map<Integer, TrackedPlayer> players = new HashMap<Integer, TrackedPlayer>();
    private TrackedPlayer local;
    private final List<PendingHurt> pending = new ArrayList<PendingHurt>();
    private final List<AttackEvent> tickAttacks = new ArrayList<AttackEvent>();
    private NanoClock nanoClock = new NanoClock() {
        @Override
        public long nanos() {
            return System.nanoTime();
        }
    };

    public Engine(HDConfig config, AlertSink sink) {
        this.config = config;
        this.sink = sink;
        this.violations = new Violations(this);
        checks.add(new ReachCheck(this));
        checks.add(new KillAuraCheck(this));
        checks.add(new AimCheck(this));
        checks.add(new AutoClickerCheck(this));
        checks.add(new VelocityCheck(this));
        checks.add(new SpeedCheck(this));
        checks.add(new FlyCheck(this));
        checks.add(new NoSlowCheck(this));
        checks.add(new SprintCheck(this));
        checks.add(new ScaffoldCheck(this));
    }

    public interface NanoClock {
        long nanos();
    }

    public void setNanoClock(NanoClock c) {
        this.nanoClock = c;
    }

    public HDConfig config() { return config; }
    public AlertSink sink() { return sink; }
    public Violations violations() { return violations; }
    public WorldView world() { return world; }
    public long tick() { return tick; }
    public List<Check> checks() { return Collections.unmodifiableList(checks); }
    public long nanos() { return nanoClock.nanos(); }

    public TrackedPlayer player(int id) {
        if (local != null && local.entityId == id) return local;
        return players.get(id);
    }

    public Collection<TrackedPlayer> players() {
        return Collections.unmodifiableCollection(players.values());
    }

    // ------------------------------------------------------------------ lifecycle

    public synchronized void reset() {
        players.clear();
        pending.clear();
        tickAttacks.clear();
        local = null;
        // violation levels survive world changes on purpose (same server, new dimension)
    }

    public synchronized void clearViolations() {
        violations.clear();
    }

    public synchronized void beginTick(WorldView world) {
        this.world = world;
        tick++;
    }

    public synchronized void updateLocal(PlayerSnapshot s) {
        if (local == null || local.entityId != s.entityId) {
            local = new TrackedPlayer(s.entityId, true, s.name, tick);
        }
        ingest(local, s);
    }

    public synchronized void update(PlayerSnapshot s) {
        TrackedPlayer p = players.get(s.entityId);
        if (p == null) {
            p = new TrackedPlayer(s.entityId, false, s.name, tick);
            players.put(s.entityId, p);
        }
        p.name = s.name;
        ingest(p, s);
    }

    private void ingest(TrackedPlayer p, PlayerSnapshot s) {
        PlayerSnapshot prev = p.current();
        s = s.copy();
        if (prev != null) {
            double dx = s.x - prev.x, dy = s.y - prev.y, dz = s.z - prev.z;
            if (dx * dx + dy * dy + dz * dz > 8 * 8) {
                p.clearHistory();
                p.lastTeleportTick = tick;
            }
        }
        Env env = Env.compute(world, s);
        p.push(s, env);
        p.lastSeenTick = tick;
        if (env.special()) p.lastSpecialTick = tick;
        if (env.bouncy) p.lastBouncyTick = tick;
        if (s.exemptFromMovement() || s.gameMode == PlayerSnapshot.GAMEMODE_UNKNOWN) p.lastExemptTick = tick;
        p.airTicks = env.support || env.liquid || env.climbable || env.web ? 0 : p.airTicks + 1;
    }

    public synchronized void endTick() {
        Iterator<TrackedPlayer> it = players.values().iterator();
        while (it.hasNext()) {
            if (tick - it.next().lastSeenTick > 20) it.remove();
        }

        for (TrackedPlayer p : players.values()) {
            if (p.lastSeenTick != tick || !checkable(p)) continue;
            for (Check c : checks) {
                if (c.enabled()) c.onTick(p);
            }
        }

        Iterator<PendingHurt> pi = pending.iterator();
        while (pi.hasNext()) {
            if (tick - pi.next().tick > PENDING_TICKS) pi.remove();
        }

        if (!tickAttacks.isEmpty()) {
            Map<TrackedPlayer, List<AttackEvent>> byAttacker = new LinkedHashMap<TrackedPlayer, List<AttackEvent>>();
            for (AttackEvent e : tickAttacks) {
                List<AttackEvent> l = byAttacker.get(e.attacker);
                if (l == null) {
                    l = new ArrayList<AttackEvent>();
                    byAttacker.put(e.attacker, l);
                }
                l.add(e);
            }
            tickAttacks.clear();
            for (Map.Entry<TrackedPlayer, List<AttackEvent>> en : byAttacker.entrySet()) {
                List<AttackEvent> all = en.getValue();
                AttackEvent primary = all.get(0);
                for (AttackEvent e : all) {
                    if (e.reach() < primary.reach()) primary = e;
                }
                TrackedPlayer a = en.getKey();
                a.lastAttackTick = tick;
                a.lastVictimId = primary.victimId;
                if (!checkable(a)) continue;
                for (Check c : checks) {
                    if (c.enabled()) c.onAttack(primary, all);
                }
            }
        }
    }

    private boolean checkable(TrackedPlayer p) {
        return !p.local && p.size() > 0 && !config.isIgnored(p.name);
    }

    // ------------------------------------------------------------------ packet events

    /** Arm swing animation packet for entity {@code id} (also call this for the local player's own swings). */
    public synchronized void onSwing(int id) {
        TrackedPlayer p = player(id);
        if (p == null) return;
        long now = nanos();
        p.recordSwing(now);
        if (!checkable(p)) return;
        for (Check c : checks) {
            if (c.enabled()) c.onSwing(p, now);
        }
    }

    /**
     * An entity was hurt.
     *
     * @param victimBox  current hitbox of the victim (any entity type)
     * @param attackerId entity id of the attacker if the server told us (1.19.4+ damage event), else -1
     * @param melee      only meaningful if attackerId is known: true if this was a direct player melee hit
     */
    public synchronized void onHurt(int victimId, Box victimBox, int attackerId, boolean melee) {
        TrackedPlayer victim = player(victimId);
        if (victim != null) victim.lastHurtTick = tick;
        if (attackerId >= 0) {
            if (!melee || attackerId == victimId) return;
            TrackedPlayer attacker = players.get(attackerId);
            if (attacker == null || attacker.size() == 0) return;
            PlayerSnapshot a = attacker.current();
            if (a.holdingRangedItem) return;
            tickAttacks.add(new AttackEvent(attacker, victimId, victim, victimBox, tick, true));
        } else {
            pending.add(new PendingHurt(victimId, victimBox, tick, nanos()));
        }
    }

    /** Server-sent velocity (already divided by 8000) for any entity. */
    public synchronized void onVelocity(int id, double vx, double vy, double vz) {
        TrackedPlayer p = player(id);
        if (p != null) {
            p.lastVelocityTick = tick;
            p.lastVelocity = new double[]{vx, vy, vz};
        }
        PendingHurt hurt = null;
        for (PendingHurt h : pending) {
            if (h.victimId == id) hurt = h;
        }
        if (hurt != null) {
            pending.remove(hurt);
            TrackedPlayer attacker = attributeByKnockback(hurt, vx, vz);
            if (attacker != null && !attacker.local) {
                tickAttacks.add(new AttackEvent(attacker, id, p, hurt.box, tick, false));
            }
        }
        if (p != null && tick - p.lastHurtTick <= PENDING_TICKS && checkable(p)) {
            for (Check c : checks) {
                if (c.enabled()) c.onKnockback(p, vx, vy, vz);
            }
        }
    }

    /**
     * Pre-1.19.4 servers do not say who hurt whom. A melee hit makes the attacker swing and
     * knocks the victim directly away from the attacker, so pick the swinging player whose
     * direction best matches the knockback - and give up when it is ambiguous.
     */
    TrackedPlayer attributeByKnockback(PendingHurt h, double vx, double vz) {
        double len = MathUtil.hypot(vx, vz);
        if (len < 0.05) return null;
        double kx = vx / len, kz = vz / len;
        TrackedPlayer best = null;
        double bestScore = -2, second = -2;
        List<TrackedPlayer> candidates = new ArrayList<TrackedPlayer>(players.values());
        if (local != null) candidates.add(local);
        for (TrackedPlayer c : candidates) {
            if (c.entityId == h.victimId || c.size() == 0) continue;
            if (Math.abs(c.lastSwingNanos() - h.nanos) > SWING_WINDOW_NANOS) continue;
            PlayerSnapshot s = c.current();
            if (s.holdingRangedItem) continue;
            double dx = h.box.centerX() - s.x, dz = h.box.centerZ() - s.z;
            double d = MathUtil.hypot(dx, dz);
            if (d > 8 || d < 1e-3) continue;
            double score = (dx * kx + dz * kz) / d;
            if (score > bestScore) {
                second = bestScore;
                bestScore = score;
                best = c;
            } else if (score > second) {
                second = score;
            }
        }
        if (best == null || bestScore < 0.75 || second > bestScore - 0.1) return null;
        return best;
    }

    /** A block changed from non-solid to solid (server update, not local prediction). */
    public synchronized void onBlockPlaced(int x, int y, int z) {
        TrackedPlayer placer = null;
        int found = 0;
        List<TrackedPlayer> candidates = new ArrayList<TrackedPlayer>(players.values());
        if (local != null) candidates.add(local);
        for (TrackedPlayer p : candidates) {
            PlayerSnapshot s = p.current();
            if (s == null) continue;
            int feetBelow = (int) Math.floor(s.y - 0.5);
            if (y != feetBelow && y != feetBelow - 1) continue;
            if (Math.abs(x + 0.5 - s.x) > 1.3 || Math.abs(z + 0.5 - s.z) > 1.3) continue;
            placer = p;
            found++;
        }
        if (found != 1 || !checkable(placer)) return;
        // someone else within reach looking at it (e.g. the local player) could have placed it
        Box block = new Box(x, y, z, x + 1, y + 1, z + 1);
        for (TrackedPlayer p : candidates) {
            PlayerSnapshot s = p.current();
            if (p == placer || s == null) continue;
            if (block.distanceTo(s.x, s.eyeY(), s.z) <= 6 && MathUtil.angleOffBox(s, block.expand(1)) < 15) return;
        }
        for (Check c : checks) {
            if (c.enabled()) c.onBlockPlacedUnder(placer, x, y, z);
        }
    }

    static final class PendingHurt {
        final int victimId;
        final Box box;
        final long tick;
        final long nanos;

        PendingHurt(int victimId, Box box, long tick, long nanos) {
            this.victimId = victimId;
            this.box = box;
            this.tick = tick;
            this.nanos = nanos;
        }
    }
}
