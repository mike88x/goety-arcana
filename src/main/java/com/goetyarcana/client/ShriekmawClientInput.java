package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.item.ShriekmawItem;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 骸啸裂颚：左键空挥鞭刃 / 举盾左键冲撞。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekmawClientInput {

    private ShriekmawClientInput() {
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (!event.isAttack() || !event.isCancelable()) {
            return;
        }
        if (!(mc.player.getMainHandItem().getItem() instanceof ShriekmawItem)) {
            return;
        }
        if (mc.player.isUsingItem()) {
            com.goetyarcana.network.ModNetwork.sendShriekmawBash();
        } else {
            com.goetyarcana.network.ModNetwork.sendShriekmawWhip();
        }
        event.setCanceled(true);
        event.setSwingHand(true);
    }

    /** 举盾使用物品时补回原版 0.2 移动乘数。 */
    @SubscribeEvent
    public static void onMovementInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (player.isUsingItem()
                && player.getUseItem().getItem() instanceof ShriekmawItem) {
            var input = event.getInput();
            input.forwardImpulse *= 4.2F;
            input.leftImpulse *= 4.2F;
        }
    }

}
