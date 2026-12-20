package com.hackerdetecter.legacy.mixin;

import com.hackerdetecter.legacy.LegacyClient;
import net.minecraft.entity.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Inject(method = "swingHand", at = @At("HEAD"))
    private void hackerdetecter$swing(CallbackInfo ci) {
        LegacyClient.onLocalSwing();
    }
}
