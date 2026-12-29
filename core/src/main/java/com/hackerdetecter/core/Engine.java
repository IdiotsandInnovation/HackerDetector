package com.hackerdetecter.core;

import com.hackerdetecter.core.checks.AimCheck;
import com.hackerdetecter.core.checks.AutoClickerCheck;
import com.hackerdetecter.core.checks.FakeLagCheck;
import com.hackerdetecter.core.checks.FlyCheck;
import com.hackerdetecter.core.checks.KillAuraCheck;
import com.hackerdetecter.core.checks.LaggerCheck;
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
 * on your own attacks: onLocalAttack
 * on world change:     reset()
 * </pre>
 */
public final class Engine {
    /** Ticks a hurt with an unknown attacker waits for the swing packet that may follow it. */
    private static final int RESOLVE_AFTER_TICKS = 1;
    /** Ticks after a hurt during which a velocity packet for the victim still counts as its knockback. */
    private static final int PENDING_TICKS = 4;
    /** Swing and hurt packets of one hit arrive within a few ms; allow for a few ticks of jitter. */
    private static final long SWING_WINDOW_NANOS = 150_000_000L;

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
    private int localAttackTarget = -1;
    private long localAttackTick = Long.MIN_VALUE / 2;
    /** Someone took damage in this world: it's a PvP world, not a lobby. */
    private boolean combatWorld;
    private long worldStartTick;
    // --- your own client, for the Lagger check
    private long lastBeginNanos;
    private long tickGapMillis = 50;
    private int packetsThisTick;
    private TrackedPlayer hitOnYouBy;
    private long hitOnYouTick = Long.MIN_VALUE / 2;
    private double localKnockback;
    private long localKnockbackTick = Long.MIN_VALUE / 2;
    private boolean announced;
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
        checks.add(new FakeLagCheck(this));
        checks.add(new LaggerCheck(this));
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

    private boolean debug() {
        return config.getBool("alerts.debug");
    }

    private String nameOf(int id) {
        TrackedPlayer p = player(id);
        if (p == null) return "entity #" + id;
        return p.local ? "you" : p.name;
    }

    /** Packets your client received since the last tick (reported by the platform adapter). */
    public synchronized void reportPackets(int count) {
        packetsThisTick += count;
    }

    public int packetsThisTick() { return packetsThisTick; }

    /** Wall-clock time between the last two client ticks (50 normally; more when your game froze). */
    public long tickGapMillis() { return tickGapMillis; }

    /** The last remote player who landed a melee hit on you, and the tick of that hit. */
    public TrackedPlayer hitOnYouBy() { return hitOnYouBy; }

    public long hitOnYouTick() { return hitOnYouTick; }

    /** Speed (blocks/tick) of the last velocity the server applied to you, and when. */
    public double localKnockback() { return localKnockback; }

    public long localKnockbackTick() { return localKnockbackTick; }

    public long worldStartTick() { return worldStartTick; }

    /** False until someone takes damage in this world (lobbies stay false). */
    public boolean combatWorld() { return combatWorld; }

    public TrackedPlayer player(int id) {
        if (local != null && local.entityId == id) return local;
        return players.get(id);
    }

    /** You (never checked, but others can aim at / hit you). */
    public TrackedPlayer localPlayer() {
        return local;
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
        localAttackTarget = -1;
        combatWorld = false;
        worldStartTick = tick;
        announced = false;
        hitOnYouBy = null;
        hitOnYouTick = Long.MIN_VALUE / 2;
        // violation levels survive world changes on purpose (same server, new dimension)
    }

    public synchronized void clearViolations() {
        violations.clear();
    }

    public synchronized void beginTick(WorldView world) {
        this.world = world;
        tick++;
        long now = nanos();
        tickGapMillis = lastBeginNanos == 0 ? 50 : (now - lastBeginNanos) / 1_000_000L;
        lastBeginNanos = now;
        packetsThisTick = 0;
        if (!announced && tick - worldStartTick >= 60 && debug()) {
            announced = true;
            sink.info("Watching " + players.size() + " players. Reach/KillAura/Aim/Velocity run on every hit; "
                    + (combatWorld || !config.getBool("movement.onlyInCombatWorlds") ? "movement checks are on." : "movement checks start when someone takes damage (lobbies stay quiet)."));
        }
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
        boolean moved = prev == null || prev.x != s.x || prev.y != s.y || prev.z != s.z || prev.yaw != s.yaw || prev.pitch != s.pitch;
        long skipped = p.lastSeenTick < tick ? Math.min(63, tick - p.lastSeenTick) : 1;
        p.moveBits = (p.moveBits << skipped) | (moved ? 1 : 0);
        if (moved) {
            p.prevMoveTick = p.lastMoveTick;
            p.lastMoveTick = tick;
        }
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

        // hurts whose attacker the server didn't name: decide now that the matching swing has arrived
        Iterator<PendingHurt> pi = pending.iterator();
        while (pi.hasNext()) {
            PendingHurt h = pi.next();
            if (h.resolved) {
                if (tick - h.tick > PENDING_TICKS) pi.remove();
                continue;
            }
            if (tick - h.tick < RESOLVE_AFTER_TICKS) continue;
            h.resolved = true;
            TrackedPlayer attacker = attribute(h);
            if (debug()) sink.trace("attribution for " + nameOf(h.victimId) + ": " + (attacker == null ? "dropped (" + h.dropReason + ")" : attacker.name));
            if (attacker != null) tickAttacks.add(new AttackEvent(attacker, h.victimId, player(h.victimId), h.box, h.tick, false));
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
                if (debug() && config.getBool("debug.showHits")) {
                    for (AttackEvent e : all) {
                        sink.info(String.format(java.util.Locale.ROOT, "%s hit %s: %.2f blocks, %.1f\u00b0 off crosshair%s",
                                a.local ? "You" : a.name, nameOf(e.victimId), e.reach(), e.angleOff(), e.exact ? "" : " (attacker inferred)"));
                    }
                }
                if (checkable(a)) {
                    for (Check c : checks) {
                        if (c.enabled()) c.onAttack(primary, all);
                    }
                }
                for (AttackEvent e : all) {
                    if (e.victim != null && e.victim.local && !a.local) {
                        hitOnYouBy = a;
                        hitOnYouTick = e.tick;
                    }
                    if (e.victim == null || !checkable(e.victim) || e.victim.lastSeenTick != tick) continue;
                    for (Check c : checks) {
                        if (c.enabled()) c.onPlayerHit(e);
                    }
                }
            }
        }

        for (Check c : checks) {
            if (c.enabled()) c.onClientTick();
        }
    }

    public boolean checkable(TrackedPlayer p) {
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

    /** Attacker id for {@link #onHurt}: the server says the damage was not a player's melee hit (fall, arrow, ...). */
    public static final int NOT_MELEE = -2;
    /** Attacker id for {@link #onHurt}: the server didn't say (pre-1.19.4, or a ViaVersion server). */
    public static final int UNKNOWN_ATTACKER = -1;

    /** You attacked {@code targetId} (called when the attack is sent, before the server answers). */
    public synchronized void onLocalAttack(int targetId) {
        localAttackTarget = targetId;
        localAttackTick = tick;
        if (local != null) local.recordSwing(nanos());
    }

    /**
     * An entity was hurt.
     *
     * @param victimBox  current hitbox of the victim (any entity type)
     * @param attackerId entity id of the melee attacker if the server told us (1.19.4+ damage event),
     *                   {@link #UNKNOWN_ATTACKER} or {@link #NOT_MELEE}
     */
    public synchronized void onHurt(int victimId, Box victimBox, int attackerId) {
        TrackedPlayer victim = player(victimId);
        if (victim != null) {
            victim.lastHurtTick = tick;
            if (!combatWorld && debug() && config.getBool("movement.onlyInCombatWorlds")) {
                sink.info("Someone took damage: movement checks (Speed/Fly/NoSlow/Sprint/FakeLag) are now on.");
            }
            combatWorld = true;
        }
        if (debug()) {
            sink.trace("hurt: " + (victim != null ? victim.name : "entity #" + victimId) + " attacker="
                    + (attackerId >= 0 ? nameOf(attackerId) : attackerId == NOT_MELEE ? "not-melee" : "unknown"));
        }
        if (attackerId == NOT_MELEE) return;
        if (attackerId >= 0) {
            if (attackerId == victimId) return;
            TrackedPlayer attacker = player(attackerId);
            if (attacker == null || attacker.size() == 0) return;
            if (!attacker.local && attacker.current().holdingRangedItem) return;
            tickAttacks.add(new AttackEvent(attacker, victimId, victim, victimBox, tick, true));
            return;
        }
        // our own hit: we know exactly what we attacked
        if (victimId == localAttackTarget && tick - localAttackTick <= 3 && local != null && local.size() > 0) {
            localAttackTarget = -1;
            tickAttacks.add(new AttackEvent(local, victimId, victim, victimBox, tick, true));
            return;
        }
        pending.add(new PendingHurt(victimId, victimBox, tick, nanos()));
    }

    /** Server-sent velocity (already divided by 8000) for any entity. */
    public synchronized void onVelocity(int id, double vx, double vy, double vz) {
        TrackedPlayer p = player(id);
        if (p != null) {
            p.lastVelocityTick = tick;
            p.lastVelocity = new double[]{vx, vy, vz};
            if (p.local) {
                localKnockback = Math.sqrt(vx * vx + vy * vy + vz * vz);
                localKnockbackTick = tick;
            }
        }
        for (PendingHurt h : pending) {
            if (h.victimId == id && !h.resolved) h.knockback = new double[]{vx, vz};
        }
        if (p != null && tick - p.lastHurtTick <= PENDING_TICKS && checkable(p)) {
            for (Check c : checks) {
                if (c.enabled()) c.onKnockback(p, vx, vy, vz);
            }
        }
    }

    /**
     * Pre-1.19.4 servers only say "this entity was hurt". A melee hit makes the attacker swing in the same
     * server tick, so the swing and hurt packets arrive together. Pick the player who swung then:
     * <ul>
     *   <li>if the knockback is known (rare, only for mobs/you), the one it points away from;</li>
     *   <li>if only one player swung, that player;</li>
     *   <li>otherwise the one whose crosshair is clearly the closest to the victim.</li>
     * </ul>
     * Ambiguous hits are dropped rather than guessed.
     */
    TrackedPlayer attribute(PendingHurt h) {
        List<TrackedPlayer> all = new ArrayList<TrackedPlayer>(players.values());
        if (local != null) all.add(local);
        List<TrackedPlayer> candidates = new ArrayList<TrackedPlayer>();
        for (TrackedPlayer c : all) {
            if (c.entityId == h.victimId || c.size() == 0) continue;
            if (!c.swungNear(h.nanos, SWING_WINDOW_NANOS)) continue;
            PlayerSnapshot s = c.current();
            if (s.holdingRangedItem) continue;
            if (h.box.distanceTo(s.x, s.eyeY(), s.z) > 8) continue;
            candidates.add(c);
        }
        if (candidates.isEmpty()) {
            h.dropReason = "nobody swung within 150ms";
            return null;
        }
        if (h.knockback != null) {
            TrackedPlayer byKb = attributeByKnockback(h, candidates);
            if (byKb != null) return byKb;
        }
        if (candidates.size() == 1) return candidates.get(0);
        TrackedPlayer best = null;
        double bestAngle = Double.MAX_VALUE, second = Double.MAX_VALUE;
        for (TrackedPlayer c : candidates) {
            double a = Double.MAX_VALUE;
            for (int k = 0; k <= 2; k++) {
                PlayerSnapshot s = c.snap(k);
                if (s != null) a = Math.min(a, MathUtil.angleOffBox(s, h.box.expand(0.1)));
            }
            if (a < bestAngle) {
                second = bestAngle;
                bestAngle = a;
                best = c;
            } else if (a < second) {
                second = a;
            }
        }
        if (bestAngle <= 45 && second - bestAngle >= 20) return best;
        h.dropReason = candidates.size() + " players swung, none clearly aiming at the victim";
        return null;
    }

    /** Melee knockback pushes the victim directly away from the attacker. */
    private TrackedPlayer attributeByKnockback(PendingHurt h, List<TrackedPlayer> candidates) {
        double vx = h.knockback[0], vz = h.knockback[1];
        double len = MathUtil.hypot(vx, vz);
        if (len < 0.05) return null;
        double kx = vx / len, kz = vz / len;
        TrackedPlayer best = null;
        double bestScore = -2, second = -2;
        for (TrackedPlayer c : candidates) {
            PlayerSnapshot s = c.current();
            double dx = h.box.centerX() - s.x, dz = h.box.centerZ() - s.z;
            double d = MathUtil.hypot(dx, dz);
            if (d < 1e-3) continue;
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
        /** Horizontal knockback (vx, vz) if a velocity packet for the victim arrived; usually null in PvP. */
        double[] knockback;
        boolean resolved;
        String dropReason = "";

        PendingHurt(int victimId, Box box, long tick, long nanos) {
            this.victimId = victimId;
            this.box = box;
            this.tick = tick;
            this.nanos = nanos;
        }
    }
}
