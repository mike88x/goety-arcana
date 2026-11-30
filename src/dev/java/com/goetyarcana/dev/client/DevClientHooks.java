package com.goetyarcana.dev.client;

import net.minecraft.client.Minecraft;

/** 客户端侧入口（只有 dev jar 有这个类）。 */
public final class DevClientHooks {

    private DevClientHooks() {
    }

    public static void openPanel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setScreen(new DevToolScreen());
        }
    }
}
