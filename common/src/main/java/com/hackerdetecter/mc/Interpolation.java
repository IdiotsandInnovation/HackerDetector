package com.hackerdetecter.mc;

import com.hackerdetecter.core.PlayerSnapshot;
import net.minecraft.world.entity.player.Player;
//#if MC >= 1.21.5
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.phys.Vec3;
//#else
//$$ import com.hackerdetecter.mc.mixin.LivingEntityLerpAccessor;
//#endif
//#if MC >= 26.3
import net.minecraft.core.PositionAndRotation;
//#endif

/**
 * Remote players are rendered smoothly moving towards the last position the server sent.
 * Checks want that server position, not the smoothed one.
 */
final class Interpolation {
    private Interpolation() {}

    static void applyTarget(Player p, PlayerSnapshot s) {
        //#if MC >= 1.21.5
        InterpolationHandler h = p.getInterpolation();
        if (h == null || !h.hasActiveInterpolation()) return;
        //#if MC >= 26.3
        PositionAndRotation t = h.target();
        Vec3 pos = t.position();
        s.yaw = t.yRot();
        s.pitch = t.xRot();
        //#else
        //$$ Vec3 pos = h.position();
        //$$ s.yaw = h.yRot();
        //$$ s.pitch = h.xRot();
        //#endif
        s.x = pos.x;
        s.y = pos.y;
        s.z = pos.z;
        //#else
        //$$ LivingEntityLerpAccessor a = (LivingEntityLerpAccessor) p;
        //$$ if (a.hackerdetecter$lerpSteps() <= 0) return;
        //$$ s.x = a.hackerdetecter$lerpX();
        //$$ s.y = a.hackerdetecter$lerpY();
        //$$ s.z = a.hackerdetecter$lerpZ();
        //$$ s.yaw = (float) a.hackerdetecter$lerpYRot();
        //$$ s.pitch = (float) a.hackerdetecter$lerpXRot();
        //#endif
    }
}
