package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.SoulSiphonFX;
import com.goetyarcana.client.renderer.SoulSiphonPoseHandler;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModParticles;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 群魂汲取客户端：按键、法阵、魂流、姿态回调。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SoulSiphonClient {

    private static final KeyMapping TIME_SLOW = new KeyMapping("key.goetyarcana.usurper_time_slow",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.goetyarcana");

    public static final KeyMapping KEY_ABYSSAL = new KeyMapping(
            "key.goetyarcana.abyssal_collapse",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.goetyarcana");

    public static final KeyMapping KEY_SOUL_SIPHON = new KeyMapping(
            "key.goetyarcana.soul_siphon",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.goetyarcana");

    public static final int DURATION = 60;

    public static String timeSlowKeyName() {
        return TIME_SLOW.getTranslatedKeyMessage().getString();
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_SOUL_SIPHON);
        event.register(KEY_ABYSSAL);
        event.register(TIME_SLOW);
    }

    /** 客户端每 tick：按键施法 + 魂流 + 引导姿态回调。 */
    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Events {

        /** 引导期间直接吞掉攻击/使用按键，连挥空动画都不播。 */
        @SubscribeEvent
        public static void onInteractionKey(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            if (player.hasEffect(ModEffects.SOUL_SIPHON.get())
                    && (event.isAttack() || event.isUseItem())) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null || mc.level == null) {
                return;
            }
            boolean seal = player.getPersistentData().getBoolean(com.goetyarcana.network.OmniforgeLootPacket.SEAL);
            while (TIME_SLOW.consumeClick()) {
                if (seal && mc.screen == null)
                    ModNetwork.CHANNEL.sendToServer(new com.goetyarcana.network.UsurperTimeSlowPacket());
            }
            while (KEY_ABYSSAL.consumeClick()) {
                if (mc.screen == null && !(seal && TIME_SLOW.same(KEY_ABYSSAL))) {
                    ModNetwork.sendAbyssalCollapseCast();
                }
            }
            while (KEY_SOUL_SIPHON.consumeClick()) {
                if (SoulArmor.isFullSet(player) && mc.screen == null) {
                    ModNetwork.sendSoulSiphonCast();
                }
            }

            // 灵魂形态：蒸腾灵火（进入瞬间爆发一次）
            net.minecraft.world.effect.MobEffectInstance form =
                    player.getEffect(ModEffects.SOUL_FORM.get());
            if (form != null) {
                if (form.getDuration() >= 198) {
                    com.goetyarcana.client.fx.SoulFormVisualHandler.triggerEnterBurst(
                            mc.level, player, ModParticles.SOUL_FORM_WISP.get());
                }
                com.goetyarcana.client.fx.SoulFormVisualHandler.tickEvaporateParticles(
                        mc.level, player, ModParticles.SOUL_FORM_WISP.get());
            }

            // 引导中：每 2 tick 给范围内受害者刷魂流 + 保证法阵存在
            MobEffectInstance self = player.getEffect(ModEffects.SOUL_SIPHON.get());
            if (self == null) {
                return;
            }
            SoulSiphonFX.startCircle(player.getId(), Math.max(1, self.getDuration()),
                    ModParticles.SOUL_SIPHON_STREAM.get());
            if (player.tickCount % 2 != 0) {
                return;
            }
            for (LivingEntity victim : mc.level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(9.0D))) {
                if (victim == player || !victim.hasEffect(ModEffects.SOUL_SIPHON.get())) {
                    continue;
                }
                SoulSiphonFX.spawnDrainStream(mc.level, victim, player,
                        ModParticles.SOUL_SIPHON_STREAM.get(),
                        ModParticles.SOUL_SIPHON_LOCK.get());
            }
        }

        private Events() {
        }
    }

    /** 在客户端初始化时注入姿态判定。 */
    public static void initPoseCallbacks() {
        SoulSiphonPoseHandler.setCasterProgressProvider((AbstractClientPlayer p) -> {
            MobEffectInstance effect = p.getEffect(ModEffects.SOUL_SIPHON.get());
            if (effect == null) {
                return -1.0D;
            }
            return 1.0D - Math.min(1.0D, effect.getDuration() / (double) DURATION);
        });
    }

    private SoulSiphonClient() {
    }
}
