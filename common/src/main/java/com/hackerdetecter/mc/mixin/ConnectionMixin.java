package com.hackerdetecter.mc.mixin;

import com.hackerdetecter.mc.McClient;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts every packet your client receives, for the Lagger check (packet floods). Runs on the network thread. */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void hackerdetecter$read(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        McClient.onPacketReceived((Connection) (Object) this);
    }
}
