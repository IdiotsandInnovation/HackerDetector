package com.hackerdetecter.legacy.mixin;

import com.hackerdetecter.legacy.LegacyClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Packet hooks. Each handler first re-schedules itself from the network thread onto the client thread;
 * {@link LegacyClient} ignores calls that are not on the client thread, so each packet is seen once.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onEntityAnimation", at = @At("RETURN"))
    private void hackerdetecter$animation(EntityAnimationS2CPacket packet, CallbackInfo ci) {
        LegacyClient.onAnimation(packet.getId(), packet.getAnimationId());
    }

    @Inject(method = "onEntityStatus", at = @At("RETURN"))
    private void hackerdetecter$status(EntityStatusS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null && mc.isOnThread()) LegacyClient.onStatus(packet.getEntity(mc.world), packet.getStatus());
    }

    @Inject(method = "onVelocityUpdate", at = @At("RETURN"))
    private void hackerdetecter$velocity(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
        LegacyClient.onVelocity(packet.getId(), packet.getVelocityX(), packet.getVelocityY(), packet.getVelocityZ());
    }

    @Inject(method = "onBlockUpdate", at = @At("HEAD"))
    private void hackerdetecter$block(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        LegacyClient.onBlockUpdate(packet.getPos(), packet.getState());
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("HEAD"))
    private void hackerdetecter$blocks(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        for (ChunkDeltaUpdateS2CPacket.ChunkDeltaRecord r : packet.getRecords()) {
            LegacyClient.onBlockUpdate(r.getBlockPos(), r.getState());
        }
    }
}
