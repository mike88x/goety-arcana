package com.goetyarcana.dev.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 客户端侧入口（只有 dev jar 有这个类）。 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DevClientHooks {

    private DevClientHooks() {
    }

    public static void openPanel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setScreen(new DevToolScreen());
        }
    }

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (mc.player.isUsingItem()
                && mc.player.getUseItem().getItem() instanceof com.goetyarcana.item.ShriekmawItem
                && mc.options.keyAttack.consumeClick()) {
            com.goetyarcana.network.ModNetwork.sendShriekmawBash();
        }
    }

    /** F8 呼出/关闭面板。 */
    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() != org.lwjgl.glfw.GLFW.GLFW_PRESS) {
            return;
        }
        if (event.getKey() == org.lwjgl.glfw.GLFW.GLFW_KEY_F8) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                return;
            }
            if (mc.screen instanceof DevToolScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                openPanel();
            }
        }
    }
}
