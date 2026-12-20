package com.hackerdetecter.modern.mixin;

import com.hackerdetecter.modern.ModernClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Packet hooks. Handlers first bounce themselves from the network thread to the client thread;
 * {@link ModernClient} ignores calls that are not on the client thread, so each packet is seen once.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleSwingAnimation", at = @At("RETURN"))
    private void hackerdetecter$swing(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        ModernClient.onSwing(packet);
    }

    @Inject(method = "handleDamageEvent", at = @At("RETURN"))
    private void hackerdetecter$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        ModernClient.onDamage(packet);
    }

    @Inject(method = "handleSetEntityMotion", at = @At("RETURN"))
    private void hackerdetecter$motion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        ModernClient.onMotion(packet);
    }

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void hackerdetecter$block(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        ModernClient.onBlockUpdate(packet.getPos(), packet.getBlockState());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void hackerdetecter$blocks(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        packet.runUpdates((pos, state) -> ModernClient.onBlockUpdate(pos, state));
    }
}
