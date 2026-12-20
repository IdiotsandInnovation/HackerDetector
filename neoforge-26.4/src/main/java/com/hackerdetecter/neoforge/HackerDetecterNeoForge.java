package com.hackerdetecter.neoforge;

import com.hackerdetecter.modern.ModernClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "hackerdetecter", dist = Dist.CLIENT)
public final class HackerDetecterNeoForge {
    public HackerDetecterNeoForge(IEventBus modBus) {
        ModernClient.init(FMLPaths.CONFIGDIR.get());
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ModernClient.onClientTick());
    }
}
