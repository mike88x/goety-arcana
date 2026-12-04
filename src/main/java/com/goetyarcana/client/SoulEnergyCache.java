package com.goetyarcana.client;

import net.minecraft.client.Minecraft;

/** 灵魂能量客户端缓存：由 SoulEnergySyncPacket 更新，避免依赖 Goety 的同步时机。 */
public final class SoulEnergyCache {

    private static int value = -1;

    public static void set(int souls) {
        value = Math.max(0, souls);
    }

    /** 返回同步到的值；未同步过则回退到本地 capability。 */
    public static int get() {
        if (value >= 0) {
            return value;
        }
        var player = Minecraft.getInstance().player;
        return player == null ? 0 : com.goetyarcana.combat.SoulArmor.soulEnergy(player);
    }

    public static void clear() {
        value = -1;
    }

    private SoulEnergyCache() {
    }
}
