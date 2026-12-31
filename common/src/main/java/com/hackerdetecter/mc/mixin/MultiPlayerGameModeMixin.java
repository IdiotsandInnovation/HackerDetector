package com.hackerdetecter.mc.mixin;

import com.hackerdetecter.mc.McClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own attacks: lets the anti-knockback check judge players you hit, and keeps your hits from being blamed on others. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void hackerdetecter$attack(Player player, Entity target, CallbackInfo ci) {
        McClient.onLocalAttack(target);
    }
}
