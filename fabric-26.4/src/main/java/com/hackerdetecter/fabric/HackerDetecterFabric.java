package com.hackerdetecter.fabric;

import com.hackerdetecter.modern.ModernClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class HackerDetecterFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModernClient.init(FabricLoader.getInstance().getConfigDir());
        ClientTickEvents.END_CLIENT_TICK.register(client -> ModernClient.onClientTick());
    }
}
