package com.hackerdetecter.legacy;

import com.hackerdetecter.core.AlertSink;
import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Box;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.HDConfig;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.WorldView;
import com.hackerdetecter.legacy.mixin.OtherClientPlayerEntityAccessor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.OtherClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.Locale;

/** Minecraft 1.8.9 client glue (Legacy Fabric yarn names). Everything runs on the client thread. */
public final class LegacyClient {
    public static final Logger LOG = LogManager.getLogger("HackerDetecter");
    private static final String[] RANGED = {"bow", "fishing_rod", "snowball", "egg", "ender_pearl", "potion"};
    /** Entity status sent when a living entity is hurt. */
    private static final int STATUS_HURT = 2;

    private static HDConfig config;
    private static Engine engine;
    private static File configFile;
    private static ClientWorld lastWorld;

    private LegacyClient() {}

    public static void init(File configDir) {
        configFile = new File(configDir, "hackerdetecter.properties");
        config = new HDConfig();
        engine = new Engine(config, new AlertSink() {
            @Override
            public void alert(String player, String check, String detail, double vl) {
                LegacyClient.alert(player, check, detail, vl);
            }
        });
        config.load(configFile);
        LOG.info("HackerDetecter loaded with {} checks", engine.checks().size());
    }

    private static boolean ready() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return engine != null && mc.world != null && mc.world == lastWorld && mc.isOnThread();
    }

    // ------------------------------------------------------------------ tick

    public static void onClientTick() {
        if (engine == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;
        if (world == null || mc.player == null) {
            if (lastWorld != null) {
                engine.reset();
                lastWorld = null;
            }
            return;
        }
        if (world != lastWorld) {
            config.load(configFile);
            engine.reset();
            lastWorld = world;
        }
        engine.beginTick(new LegacyWorldView(world));
        engine.updateLocal(snapshot(mc.player));
        for (PlayerEntity p : world.playerEntities) {
            if (p != mc.player && !p.removed) engine.update(snapshot(p));
        }
        engine.endTick();
    }

    static PlayerSnapshot snapshot(PlayerEntity p) {
        PlayerSnapshot s = new PlayerSnapshot();
        s.entityId = p.getEntityId();
        s.name = p.getGameProfile().getName();
        s.x = p.x;
        s.y = p.y;
        s.z = p.z;
        s.yaw = p.yaw;
        s.pitch = p.pitch;
        // other players are smoothed over a few ticks; use the latest server-sent target instead
        if (p instanceof OtherClientPlayerEntity) {
            OtherClientPlayerEntityAccessor a = (OtherClientPlayerEntityAccessor) p;
            if (a.hackerdetecter$getSteps() > 0) {
                s.x = a.hackerdetecter$getTargetX();
                s.y = a.hackerdetecter$getTargetY();
                s.z = a.hackerdetecter$getTargetZ();
                s.yaw = (float) a.hackerdetecter$getTargetYaw();
                s.pitch = (float) a.hackerdetecter$getTargetPitch();
            }
        }
        s.width = p.width;
        s.height = p.height;
        s.eyeHeight = p.getEyeHeight();
        s.onGround = p.onGround;
        s.sprinting = p.isSprinting();
        s.sneaking = p.isSneaking();
        s.usingItem = p.isUsingItem();
        s.riding = p.vehicle != null;
        s.sleeping = p.isSleeping();
        ItemStack held = p.getStackInHand();
        if (held != null && held.getItem() != null) {
            Object id = Item.REGISTRY.getIdentifier(held.getItem());
            s.heldItem = id == null ? "" : id.toString();
            for (String r : RANGED) {
                if (s.heldItem.contains(r)) s.holdingRangedItem = true;
            }
        }
        ClientPlayNetworkHandler net = MinecraftClient.getInstance().getNetworkHandler();
        PlayerListEntry info = net == null ? null : net.getPlayerListEntry(p.getUuid());
        s.gameMode = info == null || info.getGameMode() == null ? PlayerSnapshot.GAMEMODE_UNKNOWN : info.getGameMode().getId();
        return s;
    }

    // ------------------------------------------------------------------ packets (called from mixins)

    public static void onAnimation(int entityId, int animation) {
        if (!ready()) return;
        if (animation == 0) {
            engine.onSwing(entityId);
        } else if (animation == 1) {
            onHurt(lastWorld.getEntityById(entityId));
        }
    }

    public static void onStatus(Entity entity, int status) {
        if (!ready() || status != STATUS_HURT) return;
        onHurt(entity);
    }

    private static void onHurt(Entity e) {
        if (e == null) return;
        net.minecraft.util.math.Box b = e.getBoundingBox();
        // 1.8 servers do not say who the attacker was; the engine infers it from swings + knockback
        engine.onHurt(e.getEntityId(), new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ), -1, false);
    }

    public static void onVelocity(int entityId, int vx, int vy, int vz) {
        if (!ready()) return;
        engine.onVelocity(entityId, vx / 8000.0, vy / 8000.0, vz / 8000.0);
    }

    /** The local player's own swings, used to avoid blaming others for our hits. */
    public static void onLocalSwing() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ready() && mc.player != null) engine.onSwing(mc.player.getEntityId());
    }

    /** Called before the block update is applied, so the old state is still in the world. */
    public static void onBlockUpdate(BlockPos pos, BlockState newState) {
        if (!ready()) return;
        BlockKind before = classify(lastWorld, pos, lastWorld.getBlockState(pos));
        BlockKind after = classify(lastWorld, pos, newState);
        if (!before.isSupport() && after.isSupport()) engine.onBlockPlaced(pos.getX(), pos.getY(), pos.getZ());
    }

    // ------------------------------------------------------------------ world + chat

    static BlockKind classify(ClientWorld world, BlockPos pos, BlockState state) {
        if (state == null) return BlockKind.AIR;
        Block b = state.getBlock();
        if (b == Blocks.AIR) return BlockKind.AIR;
        if (b.getMaterial().isFluid()) return BlockKind.LIQUID;
        if (b instanceof LadderBlock || b instanceof VineBlock) return BlockKind.CLIMBABLE;
        if (b == Blocks.COBWEB) return BlockKind.WEB;
        if (b == Blocks.ICE || b == Blocks.PACKED_ICE) return BlockKind.ICE;
        if (b == Blocks.SLIME_BLOCK || b == Blocks.BED) return BlockKind.BOUNCY;
        if (b == Blocks.SOULSAND) return BlockKind.STICKY;
        try {
            return b.getCollisionBox(world, pos, state) == null ? BlockKind.AIR : BlockKind.SOLID;
        } catch (RuntimeException e) {
            return BlockKind.SOLID;
        }
    }

    private static final class LegacyWorldView implements WorldView {
        private final ClientWorld world;

        LegacyWorldView(ClientWorld world) {
            this.world = world;
        }

        @Override
        public BlockKind blockAt(int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            // unloaded chunk: pretend solid so nobody gets flagged for "flying" over missing terrain
            if (!world.blockExists(pos)) return BlockKind.SOLID;
            return classify(world, pos, world.getBlockState(pos));
        }
    }

    static void alert(String player, String check, String detail, double vl) {
        LOG.info("[alert] {} failed {} ({}) VL {}", player, check, detail, vl);
        String msg = "\u00a78[\u00a7cHD\u00a78] \u00a7f" + player + " \u00a77failed \u00a7c" + check
                + " \u00a77(" + detail + ")" + String.format(Locale.ROOT, " \u00a78VL %.1f", vl);
        MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(new LiteralText(msg));
    }
}
