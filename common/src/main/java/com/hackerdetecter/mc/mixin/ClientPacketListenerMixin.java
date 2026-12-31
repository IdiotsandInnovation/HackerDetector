package com.hackerdetecter.mc.mixin;

import com.hackerdetecter.mc.McClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.world.InteractionHand;
//#else
//$$ import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
//#endif
//#if MC >= 1.19.4
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
//#else
//$$ import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
//#endif
//#if MC >= 1.16.2
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
//#else
//$$ import net.minecraft.network.protocol.game.ClientboundChunkBlocksUpdatePacket;
//#endif
//#if MC >= 1.21.9
import net.minecraft.world.phys.Vec3;
//#endif

/**
 * Packet hooks. Handlers first bounce themselves from the network thread to the client thread;
 * {@link McClient} ignores calls that are not on the client thread, so each packet is seen once.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    //#if MC >= 26.3
    @Inject(method = "handleSwingAnimation", at = @At("RETURN"))
    private void hackerdetecter$swing(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        if (packet.hand() == InteractionHand.MAIN_HAND) McClient.onSwing(packet.entityId());
    }
    //#else
    //$$ @Inject(method = "handleAnimate", at = @At("RETURN"))
    //$$ private void hackerdetecter$swing(ClientboundAnimatePacket packet, CallbackInfo ci) {
    //$$     if (packet.getAction() == 0) McClient.onSwing(packet.getId());
    //$$ }
    //#endif

    //#if MC >= 1.19.4
    @Inject(method = "handleDamageEvent", at = @At("RETURN"))
    private void hackerdetecter$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        if (McClient.level() != null) McClient.onDamage(packet.entityId(), packet.getSource(McClient.level()));
    }
    //#else
    //$$ @Inject(method = "handleEntityEvent", at = @At("RETURN"))
    //$$ private void hackerdetecter$entityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
    //$$     if (packet.getEventId() == McClient.EVENT_HURT && McClient.level() != null) {
    //$$         McClient.onHurt(packet.getEntity(McClient.level()));
    //$$     }
    //$$ }
    //#endif

    @Inject(method = "handleSetEntityMotion", at = @At("RETURN"))
    private void hackerdetecter$motion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        // velocity accessors changed shape (and scaling!) several times
        //#if MC >= 26.1
        Vec3 v = packet.movement();
        McClient.onMotion(packet.id(), v.x, v.y, v.z);
        //#elif MC >= 1.21.9
        //$$ Vec3 v = packet.getMovement();
        //$$ McClient.onMotion(packet.getId(), v.x, v.y, v.z);
        //#elif MC >= 1.21
        //$$ McClient.onMotion(packet.getId(), packet.getXa(), packet.getYa(), packet.getZa()); // already blocks/tick
        //#else
        //$$ McClient.onMotion(packet.getId(), packet.getXa() / 8000.0, packet.getYa() / 8000.0, packet.getZa() / 8000.0);
        //#endif
    }

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void hackerdetecter$block(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        McClient.onBlockUpdate(packet.getPos(), packet.getBlockState());
    }

    //#if MC >= 1.16.2
    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void hackerdetecter$blocks(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        packet.runUpdates((pos, state) -> McClient.onBlockUpdate(pos, state));
    }
    //#else
    //$$ @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    //$$ private void hackerdetecter$blocks(ClientboundChunkBlocksUpdatePacket packet, CallbackInfo ci) {
    //$$     for (ClientboundChunkBlocksUpdatePacket.BlockUpdate u : packet.getUpdates()) {
    //$$         McClient.onBlockUpdate(u.getPos(), u.getBlock());
    //$$     }
    //$$ }
    //#endif
}
