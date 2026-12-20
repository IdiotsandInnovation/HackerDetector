# HackerDetecter

A client-side mod that watches other players on a multiplayer server and warns you in chat when they look like they are cheating. No server plugin is needed, and other players can't see it.

```
[HD] SomePlayer failed Reach (3.87 blocks) VL 4.2
```

## Checks

| Check | Catches | How |
|---|---|---|
| **Reach** | Reach / hitbox expansion | Measures the distance from the attacker's eyes to the victim's hitbox at the moment of the hit. It uses the closest position from the last few ticks, so latency works in the attacker's favour. |
| **KillAura** | Kill aura, multi-aura | Flags hits landed while the crosshair is far from the victim, and hits on two targets far apart within a few ticks. Sweep attacks are allowed for. |
| **Aim** | Aim assist, aimbot | Flags yaw that stays locked on the centre of a strafing target tick after tick, and huge single-tick snaps that land exactly on target right before a hit. |
| **AutoClicker** | Autoclickers | Flags sustained CPS above a limit, and click intervals too regular for a human. |
| **Velocity** | Anti-knockback | The server tells every client how much knockback a hit should cause. This flags players who barely move along that direction. Walls are taken into account. |
| **Speed** | Speed hacks | Flags 1-second average horizontal speed above sprint-jumping with Speed II. |
| **Fly** | Fly, hover | Flags players who stay in the air for 2+ seconds without falling. |
| **NoSlow** | NoSlow | Flags full-speed walking while eating, blocking or drawing a bow. |
| **Sprint** | Omni-sprint, silent rotations | Flags sprinting sideways or backwards relative to the rotation the server sees. |
| **Scaffold** | Scaffold | Flags blocks placed under the player's feet while their crosshair is nowhere near them. |

Cheats that use "silent" rotations still get caught. The server relays the rotation the cheat sends, so we see exactly what the server sees.

### Combat attribution

- **1.19.4+ servers** say in the damage packet who hit whom, so combat checks know the attacker for certain.
- **Older servers (1.8.9)** send only "entity was hurt". The mod infers the attacker from who swung their arm in the same instant and which direction the victim was knocked back. If more than one player could have done it, the hit is ignored. Reach gets a small extra margin in this mode.

## Downloads / supported versions

| Jar | Minecraft | Loader |
|---|---|---|
| `hackerdetecter-legacyfabric-*+1.8.9.jar` | 1.8.9 | [Legacy Fabric](https://legacyfabric.net/) loader (no API needed) |
| `hackerdetecter-fabric-*+26.4.1.jar` | 26.4.x | Fabric loader + Fabric API |
| `hackerdetecter-neoforge-*+26.4.1.jar` | 26.4.x | NeoForge |

Fabric and NeoForge themselves don't support 1.8, so the 1.8.9 build targets Legacy Fabric. 1.8.9 servers are still where most PvP cheating happens. Versions in between (1.9 through 26.3) don't have a jar yet. See "Adding a Minecraft version" below.

## Config

`config/hackerdetecter.properties` is created on first launch and reloaded each time you join a world. Every check has:

- `<check>.enabled`
- `<check>.threshold`: the violation level needed before you are alerted
- `<check>.decay`: how much violation level is lost per second

Each check also has its own tuning values, and all of them are commented in the file. Other useful keys:

- `ignore.players=Friend1,Friend2`: never check these players (for example friends with `/fly`)
- `alerts.debug=true`: alert on every single flag (noisy, useful for tuning)

## Limitations

This is a client. It only sees what the server sends it, so:

- **Potion effects of other players aren't sent to clients.** Speed and Fly limits leave room for Speed II and Jump Boost. Levitation and server-granted `/fly` can cause false Fly and Speed flags, so use `ignore.players`.
- Positions come from the server's relay, so very laggy players (or a laggy server) can look odd. Every check needs several violations before it alerts.
- Alerts are evidence, not proof. Record a clip and report players through the server's own system.

## Building

Requires a JDK 25 (Gradle provisions/uses it as a toolchain).

```bash
./build-all.sh          # runs core tests, then builds every jar into dist/
./gradlew -p core test  # just the detection logic tests
./gradlew -p fabric-26.4 runClient   # dev client (also fabric-1.8.9, neoforge-26.4)
```

If NeoForge's setup fails with `release version 25 not supported`, point `JAVA_HOME` at a full JDK 25 (not a JRE).

## Project layout

```
core/            Detection engine + all checks. Pure Java 8, no Minecraft classes, unit tested
                 with a simulated world (core/src/test). Compiled into every platform jar.
modern-common/   Mojang-named client glue + packet mixins for 26.x, shared by Fabric and NeoForge
fabric-26.4/     Fabric entrypoint
neoforge-26.4/   NeoForge entrypoint
fabric-1.8.9/    Legacy Fabric glue + mixins (yarn names)
```

Each platform adapter does only four things:

1. Every client tick, it builds a `PlayerSnapshot` for each player (using the latest server-sent position, not the smoothed render position).
2. It forwards four packet types to the `Engine`: arm swings, hurt/damage, entity velocity, and block changes.
3. It maps blocks onto `BlockKind`.
4. It prints alerts to chat.

### Adding a Minecraft version

Copy the closest adapter, change the versions in its `gradle.properties`, and fix whatever no longer compiles. The packet hooks are the part most likely to move. For example, 26.4 moved arm swings from `ClientboundAnimatePacket` to `ClientboundSwingAnimationPacket`. The core needs no changes. For 1.19.4–1.21.x, pass the attacker id from `ClientboundDamageEventPacket` exactly like `modern-common` does.
