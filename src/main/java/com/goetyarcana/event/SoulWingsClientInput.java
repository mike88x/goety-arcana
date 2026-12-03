package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端：检测"空中二段跳"按键，向服务端请求一次强力原地起飞。
 *
 * <p>单次地面跳跃不会触发；必须在跳起后再按一次跳跃（原版鞘翅式操作），
 * 服务端负责强制离地、给升力并进入滑翔，避免"刚起飞就被判定落地取消"。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoulWingsClientInput {

    private static boolean wasJumpDown;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            return;
        }

        boolean jumpDown = mc.options.keyJump.isDown();
        boolean pressed = jumpDown && !wasJumpDown;
        wasJumpDown = jumpDown;
        if (!pressed) {
            return;
        }
        if (!SoulArmor.isFullSet(player) || player.onGround() || player.isInWater() || player.isPassenger()) {
            return;
        }
        // 空中按跳：请求强力起飞（服务端会校验灵魂与冷却）
        ModNetwork.sendSoulWingsTakeoff();
    }

    private SoulWingsClientInput() {
    }
}
