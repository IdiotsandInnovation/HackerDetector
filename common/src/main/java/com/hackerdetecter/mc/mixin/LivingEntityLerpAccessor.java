//#if MC < 1.21.5
//$$ package com.hackerdetecter.mc.mixin;
//$$
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Accessor;
//$$
//$$ /** The interpolation target LivingEntity#lerpTo stores before 1.21.5 introduced InterpolationHandler. */
//$$ @Mixin(LivingEntity.class)
//$$ public interface LivingEntityLerpAccessor {
//$$     @Accessor("lerpSteps")
//$$     int hackerdetecter$lerpSteps();
//$$
//$$     @Accessor("lerpX")
//$$     double hackerdetecter$lerpX();
//$$
//$$     @Accessor("lerpY")
//$$     double hackerdetecter$lerpY();
//$$
//$$     @Accessor("lerpZ")
//$$     double hackerdetecter$lerpZ();
//$$
//$$     @Accessor("lerpYRot")
//$$     double hackerdetecter$lerpYRot();
//$$
//$$     @Accessor("lerpXRot")
//$$     double hackerdetecter$lerpXRot();
//$$ }
//#endif
