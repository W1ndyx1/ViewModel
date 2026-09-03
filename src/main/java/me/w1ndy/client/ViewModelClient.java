package me.w1ndy.client;

import me.w1ndy.api.modules.ModuleManager;
import net.fabricmc.api.ClientModInitializer;

public class ViewModelClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ModuleManager.get().init();
    }
}
