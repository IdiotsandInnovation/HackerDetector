package com.hackerdetecter.legacy.mixin;

import com.hackerdetecter.legacy.LegacyClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own attacks: lets the anti-knockback check judge players you hit. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void hackerdetecter$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
        LegacyClient.onLocalAttack(target);
    }
}
