package com.hackerdetecter.legacy;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class HackerDetecterLegacy implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        LegacyClient.init(FabricLoader.getInstance().getConfigDir().toFile());
    }
}
