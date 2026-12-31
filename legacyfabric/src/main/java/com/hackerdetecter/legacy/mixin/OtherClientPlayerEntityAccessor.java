//#if MC < 1.13
package com.hackerdetecter.legacy.mixin;

import net.minecraft.entity.player.OtherClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Latest server-sent position/rotation that the client is smoothing towards (set in updateTrackedPositionAndAngles). */
@Mixin(OtherClientPlayerEntity.class)
public interface OtherClientPlayerEntityAccessor {
    @Accessor("field_1770")
    int hackerdetecter$getSteps();

    @Accessor("field_1771")
    double hackerdetecter$getTargetX();

    @Accessor("field_1772")
    double hackerdetecter$getTargetY();

    @Accessor("field_1773")
    double hackerdetecter$getTargetZ();

    @Accessor("field_1774")
    double hackerdetecter$getTargetYaw();

    @Accessor("field_1775")
    double hackerdetecter$getTargetPitch();
}
//#endif
