package com.hackerdetecter.modern;

import com.hackerdetecter.core.AlertSink;
import com.hackerdetecter.core.BlockKind;
import com.hackerdetecter.core.Box;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.HDConfig;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.WorldView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Minecraft 26.x client glue (Mojang names), shared by the Fabric and NeoForge entry points.
 * Everything runs on the client thread.
 */
public final class ModernClient {
    public static final Logger LOG = LoggerFactory.getLogger("HackerDetecter");
    private static final String[] RANGED = {"bow", "fishing_rod", "snowball", "egg", "trident", "ender_pearl", "wind_charge", "spear", "potion"};

    private static HDConfig config;
    private static Engine engine;
    private static Path configFile;
    private static ClientLevel lastLevel;

    private ModernClient() {}

    public static void init(Path configDir) {
        configFile = configDir.resolve("hackerdetecter.properties");
        config = new HDConfig();
        engine = new Engine(config, new AlertSink() {
            @Override
            public void alert(String player, String check, String detail, double vl) {
                ModernClient.alert(player, check, detail, vl);
            }
        });
        config.load(configFile.toFile()); // after Engine so every check's keys are written
        LOG.info("HackerDetecter loaded with {} checks", engine.checks().size());
    }

    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return engine != null && mc.level != null && mc.level == lastLevel && mc.isSameThread();
    }

    // ------------------------------------------------------------------ tick

    public static void onClientTick() {
        if (engine == null) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            if (lastLevel != null) {
                engine.reset();
                lastLevel = null;
            }
            return;
        }
        if (level != lastLevel) {
            config.load(configFile.toFile());
            engine.reset();
            lastLevel = level;
        }
        engine.beginTick(new LevelView(level));
        engine.updateLocal(snapshot(mc.player));
        for (AbstractClientPlayer p : level.players()) {
            if (p != mc.player && !p.isRemoved()) engine.update(snapshot(p));
        }
        engine.endTick();
    }

    static PlayerSnapshot snapshot(Player p) {
        PlayerSnapshot s = new PlayerSnapshot();
        s.entityId = p.getId();
        s.name = p.getPlainTextName();
        // use the latest server-sent position/rotation rather than the smoothed render position
        InterpolationHandler interp = p.getInterpolation();
        if (interp != null && interp.hasActiveInterpolation()) {
            PositionAndRotation t = interp.target();
            Vec3 pos = t.position();
            s.x = pos.x;
            s.y = pos.y;
            s.z = pos.z;
            s.yaw = t.yRot();
            s.pitch = t.xRot();
        } else {
            s.x = p.getX();
            s.y = p.getY();
            s.z = p.getZ();
            s.yaw = p.getYRot();
            s.pitch = p.getXRot();
        }
        s.width = p.getBbWidth();
        s.height = p.getBbHeight();
        s.eyeHeight = p.getEyeHeight();
        s.onGround = p.onGround();
        s.sprinting = p.isSprinting();
        s.sneaking = p.isCrouching();
        s.usingItem = p.isUsingItem();
        s.gliding = p.isFallFlying();
        s.spinAttack = p.isAutoSpinAttack();
        s.riding = p.isPassenger();
        s.sleeping = p.isSleeping();
        s.swimming = p.isSwimming();
        s.heldItem = BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        for (String r : RANGED) {
            if (s.heldItem.contains(r)) s.holdingRangedItem = true;
        }
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null ? null : conn.getPlayerInfo(p.getUUID());
        s.gameMode = info == null || info.getGameMode() == null ? PlayerSnapshot.GAMEMODE_UNKNOWN : info.getGameMode().getId();
        return s;
    }

    // ------------------------------------------------------------------ packets (called from mixins)

    public static void onSwing(ClientboundSwingAnimationPacket packet) {
        if (!ready()) return;
        if (packet.hand() == InteractionHand.MAIN_HAND) engine.onSwing(packet.entityId());
    }

    public static void onDamage(ClientboundDamageEventPacket packet) {
        if (!ready()) return;
        Entity victim = lastLevel.getEntity(packet.entityId());
        if (victim == null) return;
        int cause = packet.sourceCauseId();
        boolean melee = cause >= 0 && cause == packet.sourceDirectId()
                && packet.sourceType().is(DamageTypes.PLAYER_ATTACK)
                && lastLevel.getEntity(cause) instanceof Player;
        AABB b = victim.getBoundingBox();
        engine.onHurt(victim.getId(), new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ), melee ? cause : -1, melee);
    }

    public static void onMotion(ClientboundSetEntityMotionPacket packet) {
        if (!ready()) return;
        Vec3 v = packet.movement();
        engine.onVelocity(packet.id(), v.x, v.y, v.z);
    }

    /** Called before the block update is applied, so the old state is still in the level. */
    public static void onBlockUpdate(BlockPos pos, BlockState newState) {
        if (!ready()) return;
        BlockKind before = classify(lastLevel, pos, lastLevel.getBlockState(pos));
        BlockKind after = classify(lastLevel, pos, newState);
        if (!before.isSupport() && after.isSupport()) engine.onBlockPlaced(pos.getX(), pos.getY(), pos.getZ());
    }

    // ------------------------------------------------------------------ world + chat

    static BlockKind classify(ClientLevel level, BlockPos pos, BlockState state) {
        if (state.isAir()) return BlockKind.AIR;
        Block b = state.getBlock();
        if (!state.getFluidState().isEmpty() || b == Blocks.BUBBLE_COLUMN) return BlockKind.LIQUID;
        if (state.is(BlockTags.CLIMBABLE) || b == Blocks.SCAFFOLDING) return BlockKind.CLIMBABLE;
        if (b == Blocks.COBWEB || b == Blocks.SWEET_BERRY_BUSH || b == Blocks.POWDER_SNOW) return BlockKind.WEB;
        if (state.is(BlockTags.ICE)) return BlockKind.ICE;
        if (b == Blocks.SLIME_BLOCK || state.is(BlockTags.BEDS)) return BlockKind.BOUNCY;
        if (b == Blocks.HONEY_BLOCK || b == Blocks.SOUL_SAND || b == Blocks.MUD) return BlockKind.STICKY;
        return state.getCollisionShape(level, pos).isEmpty() ? BlockKind.AIR : BlockKind.SOLID;
    }

    private static final class LevelView implements WorldView {
        private final ClientLevel level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        LevelView(ClientLevel level) {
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

    static void alert(String player, String check, String detail, double vl) {
        LOG.info("[alert] {} failed {} ({}) VL {}", player, check, detail, vl);
        Component msg = Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal("HD").withStyle(ChatFormatting.RED))
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(player).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" failed ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(check).withStyle(ChatFormatting.RED))
                .append(Component.literal(" (" + detail + ")").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.format(Locale.ROOT, " VL %.1f", vl)).withStyle(ChatFormatting.DARK_GRAY));
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(msg);
    }
}
