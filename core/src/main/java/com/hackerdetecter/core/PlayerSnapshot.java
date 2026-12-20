package com.hackerdetecter.core;

/**
 * State of one player during one client tick. Filled in by the platform adapter;
 * the core never touches Minecraft classes directly.
 */
public final class PlayerSnapshot {
    public static final int GAMEMODE_UNKNOWN = -1;
    public static final int SURVIVAL = 0;
    public static final int CREATIVE = 1;
    public static final int ADVENTURE = 2;
    public static final int SPECTATOR = 3;

    public int entityId;
    public String name = "?";

    /** Feet position. Adapters should prefer the latest server-sent position over the interpolated one. */
    public double x, y, z;
    /** Degrees, Minecraft convention (yaw 0 = +Z, pitch +90 = straight down). */
    public float yaw, pitch;

    public double width = 0.6, height = 1.8, eyeHeight = 1.62;

    public boolean onGround;
    public boolean sprinting;
    public boolean sneaking;
    public boolean usingItem;
    /** Elytra flight. */
    public boolean gliding;
    /** Riptide spin attack. */
    public boolean spinAttack;
    public boolean riding;
    public boolean sleeping;
    public boolean swimming;
    /** Invisibility potion, or a minigame's invisible flying spectators. */
    public boolean invisible;
    /** Holding something that can damage/knock back from range (bow, rod, snowball, spear, ...). */
    public boolean holdingRangedItem;
    /** Registry id of the main hand item, e.g. "minecraft:diamond_sword", or "" if unknown. */
    public String heldItem = "";

    public int gameMode = GAMEMODE_UNKNOWN;
    /** 0..1, e.g. 0.1 per worn netherite armor piece. Knockback is scaled by (1 - this). */
    public double knockbackResistance;

    public Box box() {
        return Box.ofEntity(x, y, z, width, height);
    }

    public double eyeY() {
        return y + eyeHeight;
    }

    /** Unit look vector. */
    public double[] look() {
        return MathUtil.look(yaw, pitch);
    }

    public boolean exemptFromMovement() {
        return gameMode == CREATIVE || gameMode == SPECTATOR || riding || gliding || spinAttack || sleeping || invisible;
    }

    public PlayerSnapshot copy() {
        PlayerSnapshot s = new PlayerSnapshot();
        s.entityId = entityId;
        s.name = name;
        s.x = x; s.y = y; s.z = z;
        s.yaw = yaw; s.pitch = pitch;
        s.width = width; s.height = height; s.eyeHeight = eyeHeight;
        s.onGround = onGround; s.sprinting = sprinting; s.sneaking = sneaking;
        s.usingItem = usingItem; s.gliding = gliding; s.spinAttack = spinAttack;
        s.riding = riding; s.sleeping = sleeping; s.swimming = swimming;
        s.invisible = invisible;
        s.holdingRangedItem = holdingRangedItem; s.heldItem = heldItem;
        s.gameMode = gameMode;
        s.knockbackResistance = knockbackResistance;
        return s;
    }
}
