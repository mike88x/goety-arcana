package com.goetyarcana.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚空镰刀客户端动作状态机（零第三方库，支持多人同步本地插值）。
 * - 平A回旋斩：独立 14 tick 计时器（脱离原版 6 tick attackAnim 限制），连击自动左右交替
 * - 右键蓄力：平滑淡入 + 进度追踪（MIN=5, FULL=30）
 * - 松手前劈：自动捕获蓄力松手瞬间，跑 13 tick 重武器斜劈+低位顿滞+沉稳回位
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class ScytheAnimationState {

    public static final ResourceLocation VOID_SCYTHE_ID = new ResourceLocation("goetyarcana", "void_scythe");

    public static final float SPIN_DURATION = 14.0F;     // 平A 360° 重武器回旋斩总时长（0.70s，沉稳有力）
    public static final float RELEASE_DURATION = 13.0F;  // 满蓄松手前劈总时长（0.65s：爆发斜斩+顿滞+回位）
    public static final float MIN_CHARGE_TICKS = 5.0F;
    public static final float FULL_CHARGE_TICKS = 30.0F;

    /** 仅在 RenderPlayerEvent.Pre..Post 期间为 true，确保 HumanoidModelMixin 绝不干扰第一人称手臂 */
    private static final ThreadLocal<Boolean> RENDERING_THIRD_PERSON = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final Map<Integer, PlayerAnimData> STATES = new ConcurrentHashMap<>();

    private ScytheAnimationState() {}

    public static void setRenderingThirdPerson(boolean rendering) {
        RENDERING_THIRD_PERSON.set(rendering);
    }

    public static boolean isRenderingThirdPerson() {
        return Boolean.TRUE.equals(RENDERING_THIRD_PERSON.get());
    }

    /** 按注册名识别虚空镰刀（也可按需替换为 instanceof VoidScytheItem） */
    public static boolean isVoidScythe(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return VOID_SCYTHE_ID.equals(key);
    }

    /** 返回持镰的手：主手优先，其次副手；未持镰返回 null */
    public static InteractionHand getScytheHand(LivingEntity entity) {
        if (isVoidScythe(entity.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (isVoidScythe(entity.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    /** 手性系数：右手持镰 +1，左手持镰 -1 */
    public static float getHandSign(LivingEntity entity, InteractionHand hand) {
        HumanoidArm mainArm = entity.getMainArm();
        boolean isRight = (hand == InteractionHand.MAIN_HAND)
                ? (mainArm == HumanoidArm.RIGHT)
                : (mainArm == HumanoidArm.LEFT);
        return isRight ? 1.0F : -1.0F;
    }

    public static boolean isChargingScythe(LivingEntity entity) {
        return entity.isUsingItem() && isVoidScythe(entity.getUseItem());
    }

    public static PlayerAnimData get(LivingEntity entity) {
        return STATES.computeIfAbsent(entity.getId(), id -> new PlayerAnimData());
    }

    /** 兼容旧调用：如果服务端/物品类显式通知松手，也可直接触发前劈 */
    public static void triggerRelease(Player player) {
        if (player == null) return;
        PlayerAnimData data = get(player);
        data.releaseTicks = 0.0F;
        data.releasing = true;
        data.spinning = false;
        data.releasePower = Mth.clamp(data.lastChargeProgress, 0.35F, 1.0F);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;

        long now = mc.level.getGameTime();
        for (Player player : mc.level.players()) {
            updatePlayer(player, now);
        }

        // 清理离开视野或已离线的玩家状态
        Iterator<Map.Entry<Integer, PlayerAnimData>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, PlayerAnimData> entry = it.next();
            if (now - entry.getValue().lastSeenGameTime > 40L) {
                it.remove();
            }
        }
    }

    private static void updatePlayer(Player player, long gameTime) {
        PlayerAnimData data = get(player);
        data.lastSeenGameTime = gameTime;

        InteractionHand scytheHand = getScytheHand(player);
        boolean holding = (scytheHand != null);
        boolean charging = isChargingScythe(player);
        data.prevChargeBlend = data.chargeBlend;

        // 1. 蓄力淡入/淡出与松手检测
        if (charging) {
            float useTicks = (float) player.getTicksUsingItem();
            data.chargeProgress = Mth.clamp(useTicks / FULL_CHARGE_TICKS, 0.0F, 1.0F);
            data.lastChargeProgress = data.chargeProgress;
            data.chargeBlend = Mth.clamp(data.chargeBlend + 0.34F, 0.0F, 1.0F); // 约 3 tick 淡入
            // 进入蓄力时打断正在进行的回旋斩
            data.spinning = false;
            data.releasing = false;
            // 蓄满瞬间触发 1 次短促视觉脉冲
            if (!data.wasFullCharge && data.chargeProgress >= 0.999F) {
                data.fullChargePulse = 1.0F;
                data.wasFullCharge = true;
            }
        } else {
            // 刚从有效蓄力松开且仍手持虚空镰刀 -> 自动进入 9 tick 前劈
            if (data.wasCharging && holding && data.lastChargeTicks >= MIN_CHARGE_TICKS) {
                data.releasing = true;
                data.releaseTicks = 0.0F;
                data.releasePower = Mth.clamp(data.lastChargeProgress, 0.40F, 1.0F);
                data.spinning = false;
            }
            data.chargeBlend = Mth.clamp(data.chargeBlend - 0.34F, 0.0F, 1.0F);
            data.chargeProgress = 0.0F;
            data.wasFullCharge = false;
        }
        data.wasCharging = charging;
        data.lastChargeTicks = charging ? (float) player.getTicksUsingItem() : 0.0F;
        data.fullChargePulse = Math.max(0.0F, data.fullChargePulse - 0.35F);

        // 2. 平A 触发检测（监听 attackAnim 跳升或 swingTime 归零）
        float curAttack = player.attackAnim;
        boolean swingTriggered = holding && !charging && !data.releasing
                && ((player.swinging && player.swingTime == 0 && !data.lastSwinging)
                || (curAttack > 0.01F && curAttack < data.lastAttackAnim - 0.25F)
                || (curAttack > 0.01F && data.lastAttackAnim <= 0.001F));

        if (swingTriggered) {
            // 连续平A（距离上次开始 24 tick 内）自动交替左右挥砍方向
            if (gameTime - data.lastSpinStartTick <= 24L) {
                data.comboDir = -data.comboDir;
            } else {
                data.comboDir = 1.0F;
            }
            data.spinning = true;
            data.spinTicks = 0.0F;
            data.lastSpinStartTick = gameTime;
        }
        data.lastAttackAnim = curAttack;
        data.lastSwinging = player.swinging;

        // 3. 推进计时器（切武器或死亡时立刻中止）
        if (!holding || !player.isAlive()) {
            data.spinning = false;
            data.releasing = false;
            data.chargeBlend = 0.0F;
            return;
        }

        if (data.spinning) {
            data.spinTicks += 1.0F;
            if (data.spinTicks >= SPIN_DURATION) {
                data.spinning = false;
                data.spinTicks = 0.0F;
            }
        }
        if (data.releasing) {
            data.releaseTicks += 1.0F;
            if (data.releaseTicks >= RELEASE_DURATION) {
                data.releasing = false;
                data.releaseTicks = 0.0F;
            }
        }
    }

    // ===================== 缓动工具函数 =====================

    public static float easeOutExpo(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -9.0 * x);
    }

    public static float easeOutCubic(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    public static float smoothstep(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    public static final class PlayerAnimData {
        public long lastSeenGameTime = 0L;
        public long lastSpinStartTick = -100L;

        public boolean spinning = false;
        public float spinTicks = 0.0F;
        public float comboDir = 1.0F; // +1 右向回旋 / -1 左向回旋

        public boolean wasCharging = false;
        public boolean wasFullCharge = false;
        public float chargeBlend = 0.0F;
        public float prevChargeBlend = 0.0F;
        public float chargeProgress = 0.0F;
        public float lastChargeProgress = 0.0F;
        public float lastChargeTicks = 0.0F;
        public float fullChargePulse = 0.0F;

        public boolean releasing = false;
        public float releaseTicks = 0.0F;
        public float releasePower = 1.0F;

        public float lastAttackAnim = 0.0F;
        public boolean lastSwinging = false;

        /** 归一化平A进度 [0..1]（含 partialTick 插值） */
        public float getSpinProgress(float partialTick) {
            if (!spinning) return 0.0F;
            return Mth.clamp((spinTicks + partialTick) / SPIN_DURATION, 0.0F, 1.0F);
        }

        /** 归一化松手前劈进度 [0..1]（含 partialTick 插值） */
        public float getReleaseProgress(float partialTick) {
            if (!releasing) return 0.0F;
            return Mth.clamp((releaseTicks + partialTick) / RELEASE_DURATION, 0.0F, 1.0F);
        }
    }
}
