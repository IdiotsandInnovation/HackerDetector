package com.hackerdetecter.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything the engine remembers about one player while they are loaded. */
public final class TrackedPlayer {
    public static final int HISTORY = 60;
    private static final int SWINGS = 64;

    public final int entityId;
    public final boolean local;
    public String name;

    private final PlayerSnapshot[] snaps = new PlayerSnapshot[HISTORY];
    private final Env[] envs = new Env[HISTORY];
    private int head = -1;
    private int size = 0;

    private final long[] swings = new long[SWINGS];
    private int swingHead = -1;
    private int swingCount = 0;

    /** Tick of the last snapshot update; players not updated for a while are dropped. */
    public long lastSeenTick;
    public long firstSeenTick;
    public long lastTeleportTick = Long.MIN_VALUE / 2;
    public long lastHurtTick = Long.MIN_VALUE / 2;
    public long lastVelocityTick = Long.MIN_VALUE / 2;
    public double[] lastVelocity = new double[3];
    public long lastBouncyTick = Long.MIN_VALUE / 2;
    public long lastSpecialTick = Long.MIN_VALUE / 2;
    public long lastExemptTick = Long.MIN_VALUE / 2;
    /** Last tick this player was the (attributed) attacker in a melee hit. */
    public long lastAttackTick = Long.MIN_VALUE / 2;
    public int lastVictimId = -1;
    /** Bit i set = this player's position/rotation changed i ticks ago (bit 0 = this tick). */
    public long moveBits;
    /** Tick of the latest and the previous position/rotation change. */
    public long lastMoveTick = Long.MIN_VALUE / 2;
    public long prevMoveTick = Long.MIN_VALUE / 2;
    /** Consecutive ticks with no support block below. */
    public int airTicks;

    private final Map<Object, Object> checkData = new HashMap<Object, Object>();

    TrackedPlayer(int entityId, boolean local, String name, long tick) {
        this.entityId = entityId;
        this.local = local;
        this.name = name;
        this.firstSeenTick = tick;
        this.lastSeenTick = tick;
    }

    void push(PlayerSnapshot s, Env e) {
        head = (head + 1) % HISTORY;
        snaps[head] = s;
        envs[head] = e;
        if (size < HISTORY) size++;
    }

    void clearHistory() {
        size = 0;
        head = -1;
    }

    /** Number of snapshots in history. */
    public int size() {
        return size;
    }

    /** @param back 0 = this tick, 1 = previous tick, ... ; null if not available. */
    public PlayerSnapshot snap(int back) {
        if (back < 0 || back >= size) return null;
        return snaps[(head - back + HISTORY) % HISTORY];
    }

    public Env env(int back) {
        if (back < 0 || back >= size) return null;
        return envs[(head - back + HISTORY) % HISTORY];
    }

    public PlayerSnapshot current() {
        return snap(0);
    }

    void recordSwing(long nanos) {
        swingHead = (swingHead + 1) % SWINGS;
        swings[swingHead] = nanos;
        if (swingCount < SWINGS) swingCount++;
    }

    /** Swing timestamps (System.nanoTime) oldest first. */
    public List<Long> swings() {
        List<Long> out = new ArrayList<Long>(swingCount);
        for (int i = swingCount - 1; i >= 0; i--) {
            out.add(swings[(swingHead - i + SWINGS) % SWINGS]);
        }
        return out;
    }

    /** True if this player swung within {@code window} nanos of {@code nanos} (before or after). */
    public boolean swungNear(long nanos, long window) {
        for (int i = 0; i < swingCount; i++) {
            long t = swings[(swingHead - i + SWINGS) % SWINGS];
            if (Math.abs(t - nanos) <= window) return true;
            if (t < nanos - window) break;
        }
        return false;
    }

    public long lastSwingNanos() {
        return swingCount == 0 ? Long.MIN_VALUE / 2 : swings[swingHead];
    }

    /** Per-check scratch state. */
    @SuppressWarnings("unchecked")
    public <T> T data(Object key, Factory<T> factory) {
        Object o = checkData.get(key);
        if (o == null) {
            o = factory.create();
            checkData.put(key, o);
        }
        return (T) o;
    }

    public interface Factory<T> {
        T create();
    }
}
