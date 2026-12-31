package com.hackerdetecter.legacy.mixin;

import com.hackerdetecter.legacy.LegacyClient;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts every packet your client receives, for the Lagger check (packet floods). Runs on the network thread. */
@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;)V", at = @At("HEAD"))
    private void hackerdetecter$read(ChannelHandlerContext ctx, Packet packet, CallbackInfo ci) {
        LegacyClient.onPacketReceived((ClientConnection) (Object) this);
    }
}
