package com.hackerdetecter.mc.mixin;

import com.hackerdetecter.mc.McClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** End of every client tick. A mixin instead of a loader event so the same code works on every loader and version. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void hackerdetecter$tick(CallbackInfo ci) {
        McClient.onClientTick();
    }
}
