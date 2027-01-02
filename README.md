# HackerDetecter

A client-side mod that watches other players on a multiplayer server and warns you in chat when they look like they are cheating. No server plugin is needed, and other players can't see it.

```
[HD] SomePlayer failed Reach (3.87 blocks) VL 4.2
```

## Checks (12)



- **Reach** Reach / hitbox expansion | Flags any hit from more than **2.9 blocks** away, measured from the attacker's eyes to the victim's hitbox. A hit only counts as an attack if the victim's hitbox was within **5°** of the attacker's crosshair. Vanilla allows 3.0 blocks, so hits between 2.9 and 3.0 can be legit. The distance uses the closest position from the last few ticks, so latency works in the attacker's favour. Tune with `reach.max` and `reach.maxAngle`. |
- **KillAura** Kill aura, multi-aura | Flags hits landed while the crosshair is far from the victim, and hits on two targets far apart within a few ticks. Sweep attacks are allowed for. |
- **Aim** Aim assist, aimbot | Two rules. **Locked sight:** their line of sight hits another player within **20 blocks**, not through walls, for more than **2 seconds** in a row, while their view turns more than **10°** in total. That means tracking a moving target; staring at someone standing still doesn't count. **Melee accuracy:** over **85%** of their attack swings had the crosshair on a player. A swing counts as an attack only if a player is within 4 blocks, so bridging and mining swings don't count. Judged over their last 30 attack swings. Tune with `aim.sightRange`, `aim.sightSeconds`, `aim.sightRotation`, `aim.accuracy` and `aim.meleeRange`. |
- **AutoClicker** Autoclickers | Flags sustained CPS above a limit, and click intervals too regular for a human. |
- **Velocity** Anti-knockback | Every melee hit pushes the victim at least 0.4 blocks/tick away from the attacker. Netherite armor reduces this. The check flags players who barely move away afterwards. Walls are taken into account. It works for hits by other players and for your own hits. |
- **Speed** Speed hacks | Flags 1-second average horizontal speed above sprint-jumping with Speed II. |
- **Fly** Fly, hover | Flags players who stay in the air for 2+ seconds without falling. |
- **NoSlow** NoSlow | Flags full-speed walking while eating, blocking or drawing a bow. |
- **Sprint** Omni-sprint, silent rotations | Flags sprinting sideways or backwards relative to the rotation the server sees. |
- **Scaffold** Scaffold | Flags blocks placed under the player's feet while their crosshair is nowhere near them. |
- **FakeLag** Fake lag, blink | Flags a moving player whose updates stop for 250 ms+ and then jump the whole distance in one tick, while other players kept moving normally. A server lag spike, or your own lag, freezes everyone at once and is ignored. |
- **Lagger** Laggers / client crashers | Your client watches for symptoms right after someone hits you: a packet flood far above your normal rate, your game freezing for 300 ms or more, or knockback faster than any vanilla hit. The symptom is blamed on whoever just hit you. Your own PC stutters sometimes too, so it needs this to line up with their hits more than once. |


## Limitations

This is a client. It only sees what the server sends it, so:

- **Potion effects of other players aren't sent to clients.** Speed and Fly limits leave room for Speed II and Jump Boost. Levitation and server-granted `/fly` can cause false Fly and Speed flags, so use `ignore.players`.
- Positions come from the server's relay, so very laggy players (or a laggy server) can look odd. Every check needs several violations before it alerts.
- FakeLag can't tell a cheat from a genuinely terrible connection. It only alerts after repeated freeze-then-jump patterns.
- Alerts are evidence, not proof. Record a clip and report players through the server's own system.

## Building

Requires a JDK 25. Gradle uses it as the toolchain and downloads the JDK 17/21 that NeoForge's setup needs for older versions.

```bash
./build-all.sh                    # core tests + every platform x every version -> dist/
./build-all.sh fabric 1.20.1      # one platform, chosen versions
./gradlew -p core test            # just the detection logic tests
./gradlew -p fabric runClient -Pmc=1.21.1   # dev client for a version (also legacyfabric, neoforge)
```

The first full build downloads and sets up about 70 Minecraft versions, which takes a while and several GB in `~/.gradle`. Per-version logs go to `build-logs/`.

If NeoForge's setup fails with `release version N not supported`, point `JAVA_HOME` at a full JDK 25 (not a JRE).

## Project layout

```
core/          Detection engine + all checks. Pure Java 8, no Minecraft classes, unit tested
               with a simulated world (core/src/test). Compiled into every jar.
common/        Mojang-named client glue + mixins for 1.14.4-26.x, shared by Fabric and NeoForge
fabric/        Fabric entrypoint + build (-Pmc=<version>)
neoforge/      NeoForge entrypoint + build (-Pmc=<version>; versions.properties maps to NeoForge builds)
legacyfabric/  1.8.9-1.13.2 glue + mixins (Legacy Fabric yarn names)
gradle/        preprocessor and shared build logic
tools/         version list, build matrix, mixin verifier, packager
```

Each platform adapter does only four things:

1. Every client tick, it builds a `PlayerSnapshot` for each player (using the latest server-sent position, not the smoothed render position).
2. It forwards four packet types to the `Engine`: arm swings, hurt/damage, entity velocity, and block changes.
3. It maps blocks onto `BlockKind`.
4. It prints alerts to chat.

The tick and packet hooks are mixins, so the same code runs on Fabric and NeoForge.

### Adding a new Minecraft version

Add it to `tools/versions.sh` (and `neoforge/versions.properties`), then run `./build-all.sh fabric <version>`. Compile errors and missing mixin targets point at the API that moved. Wrap the new variant in `//#if MC >= <version>`.
