package com.hackerdetecter.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChecksTest {

    // ------------------------------------------------------------------ combat

    private static void fight(Sim sim, double distance, boolean lookAway, int hits) {
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Victim", 0.5, 64, 0.5 + distance);
        sim.ticks(15);
        for (int i = 0; i < hits; i++) {
            Sim.aim(a, v);
            if (lookAway) a.yaw += 120;
            sim.tick();
            sim.hitExact(a, v);
            sim.ticks(12);
        }
    }

    @Test
    void reachFlagsLongHits() {
        Sim sim = new Sim(false);
        fight(sim, 4.6, false, 4);
        assertTrue(sim.flagged("Reach"), sim.alerts.toString());
    }

    @Test
    void reachFlagsAnythingOver2point9() {
        Sim sim = new Sim(true);
        fight(sim, 3.3, false, 1); // centre 3.3 away -> hitbox ~3.0 away
        assertTrue(sim.flagged("Reach"), sim.alerts.toString());
    }

    @Test
    void reachOnlyCountsHitsWithin5DegreesOfTheCrosshair() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Victim", 0.5, 64, 4.6);
        Sim.aim(a, v);
        a.yaw += 20; // hitbox well outside 5 degrees of the crosshair, the whole time
        sim.ticks(15);
        sim.hitExact(a, v);
        sim.ticks(5);
        assertFalse(sim.flagged("Reach"), sim.alerts.toString());
    }

    @Test
    void reachIgnoresLegitHits() {
        Sim sim = new Sim(true);
        fight(sim, 3.0, false, 10); // centre 3.0 away -> hitbox ~2.7 away
        assertFalse(sim.flagged("Reach"), sim.alerts.toString());
        assertFalse(sim.flagged("KillAura"), sim.alerts.toString());
    }

    @Test
    void killAuraFlagsOffTargetHits() {
        Sim sim = new Sim(false);
        fight(sim, 2.5, true, 5);
        assertTrue(sim.flagged("KillAura"), sim.alerts.toString());
        assertFalse(sim.flagged("Reach"), sim.alerts.toString());
    }

    @Test
    void killAuraFlagsFarApartTargets() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v1 = sim.player(2, "V1", 2.5, 64, 0.5);
        PlayerSnapshot v2 = sim.player(3, "V2", -1.5, 64, 0.5);
        sim.ticks(15);
        for (int i = 0; i < 4; i++) {
            Sim.aim(a, v1);
            sim.tick();
            sim.hitExact(a, v1);
            Sim.aim(a, v2);
            sim.tick();
            sim.hitExact(a, v2);
            sim.ticks(20);
        }
        assertTrue(sim.flagged("KillAura"), sim.alerts.toString());
    }

    @Test
    void legacyAttributionPicksTheOnlySwinger() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot b = sim.player(3, "Bystander", 5.5, 64, 5.5);
        PlayerSnapshot v = sim.player(2, "Victim", 0.5, 64, 5.0);
        sim.ticks(15);
        Engine.PendingHurt h = new Engine.PendingHurt(2, v.box(), sim.engine.tick(), sim.nanos);
        sim.engine.onSwing(1);
        assertSame(sim.engine.player(1), sim.engine.attribute(h));
    }

    @Test
    void legacyAttributionPrefersWhoIsLookingAndDropsAmbiguousHits() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot b = sim.player(3, "Bystander", 4.5, 64, 4.5);
        PlayerSnapshot v = sim.player(2, "Victim", 0.5, 64, 3.0);
        Sim.aim(a, v);
        b.yaw = 0; // looking away (+z)
        sim.ticks(15);
        Engine.PendingHurt h = new Engine.PendingHurt(2, v.box(), sim.engine.tick(), sim.nanos);
        sim.engine.onSwing(1);
        sim.engine.onSwing(3);
        assertSame(sim.engine.player(1), sim.engine.attribute(h));
        Sim.aim(b, v); // now both are looking at the victim
        sim.tick();
        assertNull(sim.engine.attribute(new Engine.PendingHurt(2, v.box(), sim.engine.tick(), sim.nanos)));
    }

    @Test
    void legacyReachEndToEnd() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Victim", 0.5, 64, 5.2);
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            Sim.aim(a, v);
            sim.tick();
            sim.hitLegacy(a, v); // no velocity packet: vanilla never sends PvP knockback to bystanders
            sim.ticks(15);
        }
        assertTrue(sim.flagged("Reach"), sim.alerts.toString());
    }

    @Test
    void autoClickerFlagsMachineTiming() {
        Sim sim = new Sim(false);
        sim.player(1, "Clicker", 0.5, 64, 0.5);
        sim.ticks(5);
        for (int i = 0; i < 120; i++) {
            sim.nanos += 100_000_000L + (i % 2) * 1_000_000L; // 10 CPS +-1ms
            sim.millis += 100;
            sim.engine.onSwing(1);
        }
        assertTrue(sim.flagged("AutoClicker"), sim.alerts.toString());
    }

    @Test
    void autoClickerFlagsHighCps() {
        Sim sim = new Sim(false);
        sim.player(1, "Clicker", 0.5, 64, 0.5);
        sim.ticks(5);
        Random r = new Random(1);
        for (int i = 0; i < 200; i++) {
            sim.nanos += (25 + r.nextInt(30)) * 1_000_000L; // ~25 CPS, irregular
            sim.millis += 40;
            sim.engine.onSwing(1);
        }
        assertTrue(sim.flagged("AutoClicker"), sim.alerts.toString());
    }

    @Test
    void autoClickerIgnoresHumanClicking() {
        Sim sim = new Sim(true);
        sim.player(1, "Human", 0.5, 64, 0.5);
        sim.ticks(5);
        Random r = new Random(7);
        for (int i = 0; i < 300; i++) {
            sim.nanos += (50 + 50 * r.nextInt(3)) * 1_000_000L + r.nextInt(6_000_000); // tick-quantized ~10 CPS
            sim.millis += 100;
            sim.engine.onSwing(1);
        }
        assertFalse(sim.flagged("AutoClicker"), sim.alerts.toString());
    }

    /** A target circling at {@code radius}; {@code lockedTicks} of every 40 ticks the watcher's sight is on it. */
    private static void watch(Sim sim, double radius, int lockedTicks, int totalTicks) {
        PlayerSnapshot a = sim.player(1, "Watcher", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Target", 0.5, 64, 0.5 + radius);
        a.yaw = 180; // facing away during setup
        sim.ticks(15);
        for (int t = 0; t < totalTicks; t++) {
            double ang = t * 0.02;
            v.x = 0.5 + Math.sin(ang) * radius;
            v.z = 0.5 + Math.cos(ang) * radius;
            Sim.aim(a, v);
            if (t % 40 >= lockedTicks) a.yaw += 60; // looking elsewhere
            sim.tick();
        }
    }

    @Test
    void aimFlagsSightLockedOnAPlayerForOver2Seconds() {
        Sim sim = new Sim(true);
        watch(sim, 12, 40, 200); // never looks away, target 12 blocks out
        assertTrue(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresStaringAtAStillPlayer() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Watcher", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Target", 0.5, 64, 8.5);
        Sim.aim(a, v); // locked on for 10s, but the view never turns
        sim.ticks(200);
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresLooksShorterThan2Seconds() {
        Sim sim = new Sim(true);
        watch(sim, 12, 30, 400); // 1.5s on target, then looks away
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresPlayersBeyond20Blocks() {
        Sim sim = new Sim(true);
        watch(sim, 25, 40, 200);
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresSightThroughWalls() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Watcher", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Target", 0.5, 64, 10.5);
        for (int y = 64; y <= 67; y++) for (int x = -3; x <= 3; x++) sim.set(x, y, 5, BlockKind.SOLID);
        Sim.aim(a, v);
        sim.ticks(200);
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    /** {@code onTarget} of every 10 attack swings have the crosshair on the target; sight never stays locked. */
    private static void swingAt(Sim sim, int onTarget, int swings) {
        PlayerSnapshot a = sim.player(1, "Fighter", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Target", 0.5, 64, 3.0);
        sim.ticks(15);
        for (int i = 0; i < swings; i++) {
            Sim.aim(a, v);
            if (i % 10 >= onTarget) a.yaw += 40;
            sim.tick();
            sim.tick();
            sim.engine.onSwing(1);
            a.yaw += 90; // look away between swings so the 2-second sight rule can't fire
            sim.tick();
            sim.tick();
        }
    }

    @Test
    void aimFlagsOver85PercentMeleeAccuracy() {
        Sim sim = new Sim(true);
        swingAt(sim, 10, 60);
        assertTrue(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresHumanMeleeAccuracy() {
        Sim sim = new Sim(true);
        swingAt(sim, 7, 60); // 70%
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void aimIgnoresSwingsWithNobodyNearby() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Bridger", 0.5, 64, 0.5);
        sim.player(2, "FarAway", 0.5, 64, 15.0);
        sim.ticks(15);
        for (int i = 0; i < 100; i++) {
            a.pitch = 80;
            sim.tick();
            sim.engine.onSwing(1);
        }
        assertFalse(sim.flagged("Aim"), sim.alerts.toString());
    }

    @Test
    void velocityFlagsIgnoredKnockback() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "NoKB", 0.5, 64, 3.0);
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            Sim.aim(a, v);
            sim.tick();
            sim.hitExact(a, v);
            sim.ticks(25);
        }
        assertTrue(sim.flagged("Velocity"), sim.alerts.toString());
    }

    @Test
    void velocityIgnoresTakenKnockback() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Legit", 0.5, 64, 3.0);
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            Sim.aim(a, v);
            sim.tick();
            sim.hitExact(a, v);
            sim.ticks(3); // latency
            double vz = 0.42, vy = 0.36;
            for (int t = 0; t < 8; t++) {
                v.z += vz;
                v.y = Math.max(64, v.y + vy);
                vy = (vy - 0.08) * 0.98;
                vz *= 0.91;
                sim.tick();
            }
            v.y = 64;
            sim.ticks(10);
            a.z = v.z - 2.5;
        }
        assertFalse(sim.flagged("Velocity"), sim.alerts.toString());
    }

    @Test
    void velocityFlagsIgnoredKnockbackOnLegacyServers() {
        Sim sim = new Sim(false);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "NoKB", 0.5, 64, 3.0);
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            Sim.aim(a, v);
            sim.tick();
            sim.hitLegacy(a, v);
            sim.ticks(12);
        }
        assertTrue(sim.flagged("Velocity"), sim.alerts.toString());
    }

    @Test
    void velocityFlagsIgnoredKnockbackFromYourOwnHits() {
        Sim sim = new Sim(false);
        PlayerSnapshot v = sim.player(2, "NoKB", sim.local.x, 64, sim.local.z + 2.5);
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            sim.engine.onLocalAttack(2);
            sim.engine.onHurt(2, v.box(), Engine.UNKNOWN_ATTACKER);
            sim.ticks(12);
        }
        assertTrue(sim.flagged("Velocity"), sim.alerts.toString());
    }

    @Test
    void velocityIgnoresNetheriteKnockbackResistance() {
        Sim sim = new Sim(true);
        PlayerSnapshot a = sim.player(1, "Attacker", 0.5, 64, 0.5);
        PlayerSnapshot v = sim.player(2, "Tank", 0.5, 64, 3.0);
        v.knockbackResistance = 1.0; // e.g. modded / attribute-boosted: no knockback expected at all
        sim.ticks(15);
        for (int i = 0; i < 5; i++) {
            Sim.aim(a, v);
            sim.tick();
            sim.hitExact(a, v);
            sim.ticks(12);
        }
        assertFalse(sim.flagged("Velocity"), sim.alerts.toString());
    }

    // ------------------------------------------------------------------ fake lag

    private static void fakeLag(Sim sim, boolean everyoneFreezes) {
        PlayerSnapshot p = sim.player(1, "Lagger", 0.5, 64, 0.5);
        PlayerSnapshot other = sim.player(2, "Walker", 20.5, 64, 0.5);
        sim.ticks(15);
        for (int round = 0; round < 6; round++) {
            for (int t = 0; t < 20; t++) {
                p.x += 0.28;
                other.z += 0.2;
                sim.tick();
            }
            double held = 0;
            for (int t = 0; t < 8; t++) { // packets held back: position frozen for 8 ticks
                held += 0.28;
                if (!everyoneFreezes) other.z += 0.2;
                sim.tick();
            }
            p.x += held + 0.28; // burst release
            other.z += everyoneFreezes ? 8 * 0.2 : 0.2;
            sim.tick();
        }
    }

    @Test
    void fakeLagFlagsFreezeThenJump() {
        Sim sim = new Sim(false);
        fakeLag(sim, false);
        assertTrue(sim.flagged("FakeLag"), sim.alerts.toString());
    }

    @Test
    void fakeLagIgnoresServerLagSpikes() {
        Sim sim = new Sim(true);
        fakeLag(sim, true);
        assertFalse(sim.flagged("FakeLag"), sim.alerts.toString());
    }

    @Test
    void fakeLagIgnoresStopAndGo() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Walker", 0.5, 64, 0.5);
        sim.player(2, "Other", 20.5, 64, 0.5);
        sim.ticks(15);
        for (int round = 0; round < 6; round++) {
            for (int t = 0; t < 20; t++) {
                p.x += 0.28;
                sim.players.get(2).z += 0.2;
                sim.tick();
            }
            for (int t = 0; t < 10; t++) {
                sim.players.get(2).z += 0.2;
                sim.tick(); // standing still
            }
        }
        assertFalse(sim.flagged("FakeLag"), sim.alerts.toString());
    }

    // ------------------------------------------------------------------ lagger (their hits lag your client)

    /** Settles past the join grace period, then lets {@code a} hit you {@code hits} times, running {@code after} after each. */
    private static void hitsOnYou(Sim sim, PlayerSnapshot a, int hits, Runnable after) {
        sim.ticks(260);
        for (int i = 0; i < hits; i++) {
            Sim.aim(a, sim.local);
            sim.tick();
            sim.hitExact(a, sim.local);
            after.run();
            sim.ticks(80);
        }
    }

    private static PlayerSnapshot attackerNextToYou(Sim sim) {
        return sim.player(1, "Lagger", sim.local.x, 64, sim.local.z + 2.5);
    }

    @Test
    void laggerFlagsPacketFloodsRightAfterTheirHits() {
        final Sim sim = new Sim(false);
        hitsOnYou(sim, attackerNextToYou(sim), 3, new Runnable() {
            @Override
            public void run() {
                sim.packetsPerTick = 400; // ~8000 packets/s
                sim.ticks(10);
                sim.packetsPerTick = 20;
            }
        });
        assertTrue(sim.flagged("Lagger"), sim.alerts.toString());
    }

    @Test
    void laggerFlagsFreezesRightAfterTheirHits() {
        final Sim sim = new Sim(false);
        hitsOnYou(sim, attackerNextToYou(sim), 4, new Runnable() {
            @Override
            public void run() {
                sim.nanos += 800_000_000L; // your game stops for 0.8s
                sim.tick();
            }
        });
        assertTrue(sim.flagged("Lagger"), sim.alerts.toString());
    }

    @Test
    void laggerFlagsAbsurdKnockback() {
        final Sim sim = new Sim(false);
        hitsOnYou(sim, attackerNextToYou(sim), 2, new Runnable() {
            @Override
            public void run() {
                sim.engine.onVelocity(sim.local.entityId, 30, 10, 0);
                sim.tick();
            }
        });
        assertTrue(sim.flagged("Lagger"), sim.alerts.toString());
    }

    @Test
    void laggerIgnoresLagWithoutHits() {
        Sim sim = new Sim(true);
        attackerNextToYou(sim);
        sim.ticks(260);
        for (int i = 0; i < 5; i++) {
            sim.packetsPerTick = 400;
            sim.ticks(10);
            sim.packetsPerTick = 20;
            sim.nanos += 800_000_000L;
            sim.ticks(80);
        }
        assertFalse(sim.flagged("Lagger"), sim.alerts.toString());
    }

    @Test
    void laggerIgnoresNormalHits() {
        final Sim sim = new Sim(true);
        hitsOnYou(sim, attackerNextToYou(sim), 6, new Runnable() {
            @Override
            public void run() {
                sim.engine.onVelocity(sim.local.entityId, 0.4, 0.36, 0); // vanilla knockback
            }
        });
        assertFalse(sim.flagged("Lagger"), sim.alerts.toString());
    }

    // ------------------------------------------------------------------ movement

    @Test
    void speedFlagsFastMovement() {
        Sim sim = new Sim(false);
        PlayerSnapshot p = sim.player(1, "Speedy", 0.5, 64, 0.5);
        sim.ticks(15);
        for (int i = 0; i < 100; i++) {
            p.x += 0.9;
            sim.tick();
        }
        assertTrue(sim.flagged("Speed"), sim.alerts.toString());
    }

    @Test
    void speedIgnoresSprintJumping() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Runner", 0.5, 64, 0.5);
        sim.ticks(15);
        for (int i = 0; i < 200; i++) {
            p.x += (i % 12 == 0) ? 0.6 : 0.33;
            sim.tick();
        }
        assertFalse(sim.flagged("Speed"), sim.alerts.toString());
    }

    @Test
    void flyFlagsHovering() {
        Sim sim = new Sim(false);
        PlayerSnapshot p = sim.player(1, "Flyer", 0.5, 70, 0.5);
        sim.ticks(15);
        for (int i = 0; i < 200; i++) {
            p.x += 0.2;
            p.y += Math.sin(i * 0.3) * 0.05;
            sim.tick();
        }
        assertTrue(sim.flagged("Fly"), sim.alerts.toString());
    }

    @Test
    void flyIgnoresJumpingAndFalling() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Jumper", 0.5, 64, 0.5);
        sim.ticks(15);
        for (int j = 0; j < 10; j++) {
            double vy = 0.42 + 0.3; // jump boost
            do {
                p.y += vy;
                vy = (vy - 0.08) * 0.98;
                p.x += 0.3;
                sim.tick();
            } while (p.y > 64);
            p.y = 64;
            sim.ticks(2);
        }
        // fall off a 60 block tower
        p.y = 124;
        sim.ticks(1);
        double vy = 0;
        while (p.y > 64) {
            p.y = Math.max(64, p.y + vy);
            vy = (vy - 0.08) * 0.98;
            sim.tick();
        }
        assertFalse(sim.flagged("Fly"), sim.alerts.toString());
    }

    @Test
    void noSlowFlagsFastEating() {
        Sim sim = new Sim(false);
        PlayerSnapshot p = sim.player(1, "Eater", 0.5, 64, 0.5);
        sim.ticks(15);
        p.usingItem = true;
        for (int i = 0; i < 100; i++) {
            p.x += 0.28;
            sim.tick();
        }
        assertTrue(sim.flagged("NoSlow"), sim.alerts.toString());
    }

    @Test
    void noSlowIgnoresSlowEating() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Eater", 0.5, 64, 0.5);
        sim.ticks(15);
        p.usingItem = true;
        for (int i = 0; i < 100; i++) {
            p.x += 0.065;
            sim.tick();
        }
        assertFalse(sim.flagged("NoSlow"), sim.alerts.toString());
    }

    @Test
    void sprintFlagsBackwardsSprinting() {
        Sim sim = new Sim(false);
        PlayerSnapshot p = sim.player(1, "Omni", 0.5, 64, 0.5);
        sim.ticks(15);
        p.sprinting = true;
        p.yaw = 0; // facing +z
        for (int i = 0; i < 100; i++) {
            p.z -= 0.28;
            sim.tick();
        }
        assertTrue(sim.flagged("Sprint"), sim.alerts.toString());
    }

    @Test
    void sprintIgnoresForwardSprinting() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Runner", 0.5, 64, 0.5);
        sim.ticks(15);
        p.sprinting = true;
        p.yaw = 0;
        for (int i = 0; i < 100; i++) {
            p.z += 0.28;
            sim.tick();
        }
        assertFalse(sim.flagged("Sprint"), sim.alerts.toString());
    }

    private static void bridge(Sim sim, float pitch, float yaw) {
        PlayerSnapshot p = sim.player(1, "Bridger", 0.5, 64, 0.5);
        sim.ticks(15);
        p.pitch = pitch;
        p.yaw = yaw;
        sim.ticks(2); // turned around before the first placement, like a real player
        for (int i = 1; i < 25; i++) {
            int bz = i;
            sim.set(0, 63, bz, BlockKind.SOLID);
            sim.engine.onBlockPlaced(0, 63, bz);
            for (int t = 0; t < 4; t++) {
                p.z += 0.25;
                sim.tick();
            }
        }
    }

    @Test
    void scaffoldFlagsPlacingWithoutLooking() {
        Sim sim = new Sim(false);
        for (int z = 1; z < 30; z++) sim.set(0, 63, z, BlockKind.AIR);
        bridge(sim, -10f, 0f); // looking forward and slightly up
        assertTrue(sim.flagged("Scaffold"), sim.alerts.toString());
    }

    @Test
    void scaffoldIgnoresBackwardsBridging() {
        Sim sim = new Sim(true);
        for (int z = 1; z < 30; z++) sim.set(0, 63, z, BlockKind.AIR);
        bridge(sim, 78f, 180f); // classic: facing backwards, looking down at the edge
        assertFalse(sim.flagged("Scaffold"), sim.alerts.toString());
    }

    private static void hover(Sim sim, PlayerSnapshot p, int ticks) {
        for (int i = 0; i < ticks; i++) {
            p.x += 0.2;
            sim.tick();
        }
    }

    @Test
    void movementChecksWaitForACombatWorld() {
        Sim sim = new Sim(true);
        sim.config.set("movement.onlyInCombatWorlds", "true");
        PlayerSnapshot p = sim.player(1, "LobbyFlyer", 0.5, 70, 0.5);
        PlayerSnapshot q = sim.player(2, "Other", 30.5, 64, 0.5);
        sim.ticks(15);
        hover(sim, p, 200); // a lobby: flying is allowed and nobody ever takes damage
        assertTrue(sim.alerts.isEmpty(), sim.alerts.toString());
        sim.engine.onHurt(2, q.box(), Engine.NOT_MELEE); // first damage: now it's a PvP world
        hover(sim, p, 200);
        assertTrue(sim.flagged("Fly"), sim.alerts.toString());
    }

    @Test
    void invisiblePlayersAreExemptFromMovement() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Spectator", 0.5, 70, 0.5);
        p.invisible = true;
        sim.ticks(15);
        hover(sim, p, 200);
        assertTrue(sim.alerts.isEmpty(), sim.alerts.toString());
    }

    @Test
    void ignoredPlayersAreNeverFlagged() {
        Sim sim = new Sim(true);
        sim.config.set("ignore.players", "speedy, other");
        PlayerSnapshot p = sim.player(1, "Speedy", 0.5, 64, 0.5);
        sim.ticks(15);
        for (int i = 0; i < 100; i++) {
            p.x += 0.9;
            sim.tick();
        }
        assertTrue(sim.alerts.isEmpty(), sim.alerts.toString());
    }

    @Test
    void creativePlayersAreExemptFromMovement() {
        Sim sim = new Sim(true);
        PlayerSnapshot p = sim.player(1, "Builder", 0.5, 80, 0.5);
        p.gameMode = PlayerSnapshot.CREATIVE;
        sim.ticks(15);
        for (int i = 0; i < 100; i++) {
            p.x += 0.9;
            sim.tick();
        }
        assertTrue(sim.alerts.isEmpty(), sim.alerts.toString());
    }
}
