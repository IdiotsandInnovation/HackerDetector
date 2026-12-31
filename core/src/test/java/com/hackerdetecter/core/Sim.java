package com.hackerdetecter.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tiny fake client: flat ground (solid below y=64), controllable clocks, captured alerts. */
final class Sim {
    final List<String> alerts = new ArrayList<String>();
    final Map<Long, BlockKind> blocks = new LinkedHashMap<Long, BlockKind>();
    final HDConfig config = new HDConfig();
    final Engine engine;
    long nanos = 1_000_000_000L;
    long millis = 1_000_000L;
    final Map<Integer, PlayerSnapshot> players = new LinkedHashMap<Integer, PlayerSnapshot>();
    PlayerSnapshot local;
    /** Packets your client receives per tick (~400/s is a busy server). */
    int packetsPerTick = 20;

    final WorldView world = new WorldView() {
        @Override
        public BlockKind blockAt(int x, int y, int z) {
            BlockKind k = blocks.get(key(x, y, z));
            if (k != null) return k;
            return y < 64 ? BlockKind.SOLID : BlockKind.AIR;
        }
    };

    Sim(boolean debug) {
        engine = new Engine(config, new AlertSink() {
            @Override
            public void alert(String playerName, String checkName, String detail, double vl, boolean belowThreshold) {
                alerts.add(checkName + ":" + playerName + ":" + detail);
            }
        });
        engine.setNanoClock(new Engine.NanoClock() {
            @Override
            public long nanos() {
                return nanos;
            }
        });
        engine.violations().setClock(new Violations.Clock() {
            @Override
            public long millis() {
                return millis;
            }
        });
        config.set("alerts.debug", String.valueOf(debug));
        local = player(0, "Me", 1000, 64, 1000);
        players.remove(0);
    }

    static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    void set(int x, int y, int z, BlockKind k) {
        blocks.put(key(x, y, z), k);
    }

    PlayerSnapshot player(int id, String name, double x, double y, double z) {
        PlayerSnapshot s = new PlayerSnapshot();
        s.entityId = id;
        s.name = name;
        s.x = x;
        s.y = y;
        s.z = z;
        s.gameMode = PlayerSnapshot.SURVIVAL;
        s.onGround = true;
        players.put(id, s);
        return s;
    }

    void tick() {
        engine.beginTick(world);
        engine.reportPackets(packetsPerTick);
        engine.updateLocal(local);
        for (PlayerSnapshot s : players.values()) engine.update(s);
        engine.endTick();
        nanos += 50_000_000L;
        millis += 50;
    }

    void ticks(int n) {
        for (int i = 0; i < n; i++) tick();
    }

    /** Points {@code s}'s yaw/pitch at the centre of {@code t}. */
    static void aim(PlayerSnapshot s, PlayerSnapshot t) {
        s.yaw = (float) MathUtil.yawTo(s.x, s.z, t.x, t.z);
        s.pitch = (float) MathUtil.pitchTo(s.x, s.eyeY(), s.z, t.x, t.y + t.height / 2, t.z);
    }

    void hitExact(PlayerSnapshot attacker, PlayerSnapshot victim) {
        engine.onSwing(attacker.entityId);
        engine.onHurt(victim.entityId, victim.box(), attacker.entityId);
    }

    /** Pre-1.19.4 style: swing + anonymous hurt, no knockback packet (what observers really get in PvP). */
    void hitLegacy(PlayerSnapshot attacker, PlayerSnapshot victim) {
        engine.onSwing(attacker.entityId);
        engine.onHurt(victim.entityId, victim.box(), Engine.UNKNOWN_ATTACKER);
    }

    boolean flagged(String check) {
        for (String a : alerts) if (a.startsWith(check + ":")) return true;
        return false;
    }
}
