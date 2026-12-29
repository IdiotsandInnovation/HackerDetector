package com.hackerdetecter.mc;

import com.hackerdetecter.core.AlertSink;
import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Box;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.HDConfig;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.WorldView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
//#if MC >= 1.16
import net.minecraft.tags.BlockTags;
//#endif
//#if MC >= 1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//#else
//$$ import net.minecraft.core.Registry;
//#endif
//#if MC >= 1.19.4
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
//#endif
//#if MC >= 1.19
import net.minecraft.network.chat.Component;
//#else
//$$ import net.minecraft.network.chat.TextComponent;
//#endif
//#if MC >= 1.18.2
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//#else
//$$ import org.apache.logging.log4j.LogManager;
//$$ import org.apache.logging.log4j.Logger;
//#endif

import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Locale;

/**
 * Minecraft client glue (Mojang names), shared by every Fabric (1.14.4+) and NeoForge build.
 * Version differences are handled with //#if blocks (see gradle/preprocess.gradle).
 * Everything runs on the client thread.
 */
public final class McClient {
    //#if MC >= 1.18.2
    public static final Logger LOG = LoggerFactory.getLogger("HackerDetecter");
    //#else
    //$$ public static final Logger LOG = LogManager.getLogger("HackerDetecter");
    //#endif
    private static final String[] RANGED = {"bow", "fishing_rod", "snowball", "egg", "trident", "ender_pearl", "wind_charge", "spear", "potion"};
    /** Entity event sent when a living entity is hurt (before 1.19.4 replaced it with the damage event). */
    public static final int EVENT_HURT = 2;

    private static HDConfig config;
    private static Engine engine;
    private static File configFile;
    private static Level lastLevel;
    /** Packets received on the game connection since the last tick (written by the network thread). */
    private static final AtomicInteger PACKETS = new AtomicInteger();

    private McClient() {}

    public static void init(File configDir) {
        configFile = new File(configDir, "hackerdetecter.properties");
        config = new HDConfig();
        engine = new Engine(config, new AlertSink() {
            @Override
            public void alert(String player, String check, String detail, double vl, boolean belowThreshold) {
                McClient.alert(player, check, detail, vl, belowThreshold);
            }

            @Override
            public void info(String message) {
                LOG.info("[info] " + message);
                chat("\u00a78[\u00a77HD\u00b7\u00a78] \u00a77" + message);
            }

            @Override
            public void trace(String message) {
                LOG.info("[trace] " + message);
            }
        });
        config.load(configFile); // after Engine so every check's keys are written
        LOG.info("HackerDetecter loaded with " + engine.checks().size() + " checks");
    }

    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return engine != null && mc.level != null && mc.level == lastLevel && mc.isSameThread();
    }

    // ------------------------------------------------------------------ tick

    public static void onClientTick() {
        if (engine == null) return;
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) {
            if (lastLevel != null) {
                engine.reset();
                lastLevel = null;
            }
            return;
        }
        if (level != lastLevel) {
            config.load(configFile);
            engine.reset();
            lastLevel = level;
        }
        engine.beginTick(new LevelView(level));
        engine.reportPackets(PACKETS.getAndSet(0));
        engine.updateLocal(snapshot(mc.player));
        for (Player p : level.players()) {
            if (p != mc.player && !isRemoved(p)) engine.update(snapshot(p));
        }
        engine.endTick();
    }

    private static boolean isRemoved(Entity e) {
        //#if MC >= 1.17
        return e.isRemoved();
        //#else
        //$$ return e.removed;
        //#endif
    }

    static PlayerSnapshot snapshot(Player p) {
        PlayerSnapshot s = new PlayerSnapshot();
        s.entityId = p.getId();
        s.name = p.getScoreboardName();
        //#if MC >= 1.15
        s.x = p.getX();
        s.y = p.getY();
        s.z = p.getZ();
        //#else
        //$$ s.x = p.x;
        //$$ s.y = p.y;
        //$$ s.z = p.z;
        //#endif
        //#if MC >= 1.17
        s.yaw = p.getYRot();
        s.pitch = p.getXRot();
        //#else
        //$$ s.yaw = p.yRot;
        //$$ s.pitch = p.xRot;
        //#endif
        Interpolation.applyTarget(p, s); // latest server-sent position instead of the smoothed one
        s.width = p.getBbWidth();
        s.height = p.getBbHeight();
        s.eyeHeight = p.getEyeHeight();
        s.sprinting = p.isSprinting();
        //#if MC >= 1.15
        s.sneaking = p.isCrouching();
        //#else
        //$$ s.sneaking = p.isSneaking();
        //#endif
        s.usingItem = p.isUsingItem();
        s.gliding = p.isFallFlying();
        s.spinAttack = p.isAutoSpinAttack();
        s.riding = p.isPassenger();
        s.sleeping = p.isSleeping();
        s.swimming = p.isSwimming();
        s.invisible = p.isInvisible();
        //#if MC >= 1.19.3
        s.heldItem = BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        //#else
        //$$ s.heldItem = Registry.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        //#endif
        for (String r : RANGED) {
            if (s.heldItem.contains(r)) s.holdingRangedItem = true;
        }
        // vanilla knockback resistance from armor: 0.1 per netherite piece (equipment is visible; attributes aren't)
        for (EquipmentSlot slot : ARMOR) {
            if (itemId(p, slot).contains("netherite_")) s.knockbackResistance += 0.1;
        }
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null ? null : conn.getPlayerInfo(p.getUUID());
        s.gameMode = info == null || info.getGameMode() == null ? PlayerSnapshot.GAMEMODE_UNKNOWN : info.getGameMode().getId();
        return s;
    }

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static String itemId(Player p, EquipmentSlot slot) {
        //#if MC >= 1.19.3
        return BuiltInRegistries.ITEM.getKey(p.getItemBySlot(slot).getItem()).toString();
        //#else
        //$$ return Registry.ITEM.getKey(p.getItemBySlot(slot).getItem()).toString();
        //#endif
    }

    // ------------------------------------------------------------------ packets (called from mixins)

    /** Network thread: a packet arrived on some connection; count it if it's the game connection. */
    public static void onPacketReceived(net.minecraft.network.Connection connection) {
        ClientPacketListener l = Minecraft.getInstance().getConnection();
        if (l != null && l.getConnection() == connection) PACKETS.incrementAndGet();
    }

    /** You attacked an entity (sent to the server just now). */
    public static void onLocalAttack(Entity target) {
        if (ready() && target != null) engine.onLocalAttack(target.getId());
    }

    public static void onSwing(int entityId) {
        if (ready()) engine.onSwing(entityId);
    }

    /** Pre-1.19.4: the server only says "this entity was hurt"; the engine infers the attacker. */
    public static void onHurt(Entity victim) {
        if (!ready() || victim == null) return;
        engine.onHurt(victim.getId(), box(victim), Engine.UNKNOWN_ATTACKER);
    }

    //#if MC >= 1.19.4
    /** 1.19.4+: the damage event tells us exactly who hit whom, and with what. */
    public static void onDamage(int victimId, DamageSource source) {
        if (!ready()) return;
        Entity victim = lastLevel.getEntity(victimId);
        if (victim == null) return;
        Entity cause = source.getEntity();
        int attacker;
        if (cause instanceof Player && cause == source.getDirectEntity() && source.is(DamageTypes.PLAYER_ATTACK)) {
            attacker = cause.getId();
        } else if (cause == null) {
            // no source at all: an old server behind ViaVersion/ViaFabricPlus (e.g. Hypixel), which can't say who hit
            attacker = Engine.UNKNOWN_ATTACKER;
        } else {
            attacker = Engine.NOT_MELEE;
        }
        engine.onHurt(victimId, box(victim), attacker);
    }
    //#endif

    public static void onMotion(int entityId, double vx, double vy, double vz) {
        if (ready()) engine.onVelocity(entityId, vx, vy, vz);
    }

    /** Called before the block update is applied, so the old state is still in the level. */
    public static void onBlockUpdate(BlockPos pos, BlockState newState) {
        if (!ready()) return;
        BlockKind before = classify(lastLevel, pos, lastLevel.getBlockState(pos));
        BlockKind after = classify(lastLevel, pos, newState);
        if (!before.isSupport() && after.isSupport()) engine.onBlockPlaced(pos.getX(), pos.getY(), pos.getZ());
    }

    public static Level level() {
        return lastLevel;
    }

    private static Box box(Entity e) {
        AABB b = e.getBoundingBox();
        return new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
    }

    // ------------------------------------------------------------------ world + chat

    static BlockKind classify(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) return BlockKind.AIR;
        Block b = state.getBlock();
        if (!state.getFluidState().isEmpty() || b == Blocks.BUBBLE_COLUMN) return BlockKind.LIQUID;
        //#if MC >= 1.16
        if (state.is(BlockTags.CLIMBABLE) || b == Blocks.SCAFFOLDING) return BlockKind.CLIMBABLE;
        //#else
        //$$ if (b == Blocks.LADDER || b == Blocks.VINE || b == Blocks.SCAFFOLDING) return BlockKind.CLIMBABLE;
        //#endif
        if (b == Blocks.COBWEB || b == Blocks.SWEET_BERRY_BUSH) return BlockKind.WEB;
        //#if MC >= 1.17
        if (b == Blocks.POWDER_SNOW) return BlockKind.WEB;
        //#endif
        if (b == Blocks.ICE || b == Blocks.PACKED_ICE || b == Blocks.BLUE_ICE || b == Blocks.FROSTED_ICE) return BlockKind.ICE;
        if (b == Blocks.SLIME_BLOCK || b instanceof BedBlock) return BlockKind.BOUNCY;
        if (b == Blocks.SOUL_SAND) return BlockKind.STICKY;
        //#if MC >= 1.15
        if (b == Blocks.HONEY_BLOCK) return BlockKind.STICKY;
        //#endif
        //#if MC >= 1.19
        if (b == Blocks.MUD) return BlockKind.STICKY;
        //#endif
        return state.getCollisionShape(level, pos).isEmpty() ? BlockKind.AIR : BlockKind.SOLID;
    }

    private static final class LevelView implements WorldView {
        private final Level level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        LevelView(Level level) {
            this.level = level;
        }

        @Override
        public BlockKind blockAt(int x, int y, int z) {
            pos.set(x, y, z);
            // unloaded chunk: pretend solid so nobody gets flagged for "flying" over missing terrain
            if (!level.hasChunkAt(pos)) return BlockKind.SOLID;
            return classify(level, pos, level.getBlockState(pos));
        }
    }

    static void alert(String player, String check, String detail, double vl, boolean belowThreshold) {
        LOG.info((belowThreshold ? "[flag] " : "[alert] ") + player + " failed " + check + " (" + detail + ") VL " + vl);
        String text = (belowThreshold ? "\u00a78[\u00a77HD?\u00a78] \u00a77" : "\u00a78[\u00a7cHD\u00a78] \u00a7f") + player + " \u00a77failed \u00a7c" + check
                + " \u00a77(" + detail + ")" + String.format(Locale.ROOT, " \u00a78VL %.1f", vl);
        chat(text);
    }

    static void chat(String text) {
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 26.2
        mc.gui.hud.getChat().addClientSystemMessage(Component.literal(text));
        //#elif MC >= 26.1
        //$$ mc.gui.getChat().addClientSystemMessage(Component.literal(text));
        //#elif MC >= 1.19
        mc.gui.getChat().addMessage(Component.literal(text));
        //#else
        //$$ mc.gui.getChat().addMessage(new TextComponent(text));
        //#endif
    }
}
