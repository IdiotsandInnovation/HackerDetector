package com.hackerdetecter.neoforge;

import com.hackerdetecter.mc.McClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
//#if MC < 1.20.5
//$$ import net.neoforged.fml.loading.FMLEnvironment;
//#endif

/** Ticks and packets are hooked with mixins (shared with Fabric), so the entrypoint only loads the config. */
//#if MC >= 1.20.5
@Mod(value = "hackerdetecter", dist = Dist.CLIENT)
//#else
//$$ @Mod("hackerdetecter")
//#endif
public final class HackerDetecterNeoForge {
    public HackerDetecterNeoForge() {
        //#if MC < 1.20.5
        //$$ if (FMLEnvironment.dist != Dist.CLIENT) return;
        //#endif
        McClient.init(FMLPaths.CONFIGDIR.get().toFile());
    }
}
