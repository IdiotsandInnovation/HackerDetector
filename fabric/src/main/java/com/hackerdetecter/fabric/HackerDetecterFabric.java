package com.hackerdetecter.fabric;

import com.hackerdetecter.mc.McClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class HackerDetecterFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        McClient.init(FabricLoader.getInstance().getConfigDir().toFile());
    }
}
