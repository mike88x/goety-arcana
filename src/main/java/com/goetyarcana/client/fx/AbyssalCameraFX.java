package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 星渊坍缩的镜头反馈：施放 0.5 秒引力拉镜，领域终结瞬间 0.3 秒轻微震动。
 * 完全不改服务端逻辑，靠玩家身上的 {@code abyssal_collapse} 效果判断起止。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AbyssalCameraFX {

    private static final int FOV_TICKS = 10;
    private static final int SHAKE_TICKS = 6;

    private static boolean hadEffect;
    private static int castTick = -1000;
    private static int shakeUntil = -1000;

    private AbyssalCameraFX() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            hadEffect = false;
            return;
        }
        boolean has = mc.player.hasEffect(ModEffects.ABYSSAL_COLLAPSE.get());
        int now = mc.player.tickCount;
        if (has && !hadEffect) {
            castTick = now;
        }
        if (!has && hadEffect) {
            shakeUntil = now + SHAKE_TICKS;
        }
        hadEffect = has;
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(ModEffects.ABYSSAL_COLLAPSE.get())) {
            return;
        }
        int t = mc.player.tickCount - castTick;
        if (t < 0 || t > FOV_TICKS) {
            return;
        }
        // 1.0 -> 1.12 -> 1.0
        float wave = Mth.sin((float) Math.PI * t / FOV_TICKS);
        event.setNewFovModifier(event.getNewFovModifier() * (1.0F + 0.12F * wave));
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        int now = mc.player.tickCount;
        if (now >= shakeUntil) {
            return;
        }
        float fade = Mth.clamp((shakeUntil - now) / (float) SHAKE_TICKS, 0.0F, 1.0F);
        float amp = 0.55F * fade;
        float t = now + (float) event.getPartialTick();
        event.setYaw(event.getYaw() + Mth.sin(t * 5.7F) * amp);
        event.setPitch(event.getPitch() + Mth.cos(t * 6.3F) * amp * 0.7F);
    }
}
