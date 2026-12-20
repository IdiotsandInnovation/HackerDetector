//#if MC >= 1.13
//$$ package com.hackerdetecter.legacy.mixin;
//$$
//$$ import net.minecraft.entity.LivingEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Accessor;
//$$
//$$ /**
//$$  * 1.13 moved the interpolation target into LivingEntity. Note the legacy yarn names are scrambled:
//$$  * serverPitch holds x and serverX holds pitch (see LivingEntity#updateTrackedPositionAndAngles).
//$$  */
//$$ @Mixin(LivingEntity.class)
//$$ public interface LivingEntityTrackedAccessor {
//$$     @Accessor("bodyTrackingIncrements")
//$$     int hackerdetecter$getSteps();
//$$
//$$     @Accessor("serverPitch")
//$$     double hackerdetecter$getTargetX();
//$$
//$$     @Accessor("serverY")
//$$     double hackerdetecter$getTargetY();
//$$
//$$     @Accessor("serverZ")
//$$     double hackerdetecter$getTargetZ();
//$$
//$$     @Accessor("serverYaw")
//$$     double hackerdetecter$getTargetYaw();
//$$
//$$     @Accessor("serverX")
//$$     double hackerdetecter$getTargetPitch();
//$$ }
//#endif
