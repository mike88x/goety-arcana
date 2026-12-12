package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.item.ShriekmawItem;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 骸啸裂颚：左键空挥鞭刃 / 举盾左键冲撞。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekmawClientInput {

    private ShriekmawClientInput() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        boolean holding = mc.player.getMainHandItem().getItem() instanceof ShriekmawItem;
        if (!holding) {
            return;
        }
        if (mc.options.keyAttack.consumeClick()) {
            if (mc.player.isUsingItem()) {
                com.goetyarcana.network.ModNetwork.sendShriekmawBash();
            } else {
                com.goetyarcana.network.ModNetwork.sendShriekmawWhip();
            }
        }
    }
}
