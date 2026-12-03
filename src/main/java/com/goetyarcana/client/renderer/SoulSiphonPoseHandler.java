package com.goetyarcana.client.renderer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * 群魂汲取（Soul Siphon）纯原生姿态处理器（MC 1.20.1 / Forge，零第三方动作库）：
 *
 * 1) 玩家施法姿态（只改身体模型，不抢第一人称鼠标视角！）：
 *    - 头部微微向上抬起（约 16° 仰首承魂）；
 *    - 双臂先向前伸展抓取（progress 0.0 -> 0.25），再缓慢向胸口回拉聚拢（progress 0.25 -> 1.0），
 *      伴随极轻的灵力呼吸微颤。
 * 2) 被摄魂怪物姿态：
 *    - 头部平滑向天抬起（约 38°~42° 仰头失神），伴随灵魂被抽离时的轻微高频震颤。
 *
 * 接入方式（在客户端初始化时注入状态判定回调即可）：
 *   SoulSiphonPoseHandler.setCasterProgressProvider(player -> SoulSiphonClientData.getCasterProgress(player));
 *   SoulSiphonPoseHandler.setVictimPredicate(entity -> entity.hasEffect(ModEffects.SOUL_SIPHON.get()));
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulSiphonPoseHandler {

    /** 返回 < 0 表示未在施法；返回 0.0~1.0 表示当前引导进度 */
    private static ToDoubleFunction<AbstractClientPlayer> casterProgressProvider = p -> -1.0;
    /** 判断某生物当前是否正处于被摄魂定身状态 */
    private static Predicate<LivingEntity> victimPredicate = e -> false;

    private SoulSiphonPoseHandler() {}

    public static void setCasterProgressProvider(ToDoubleFunction<AbstractClientPlayer> provider) {
        casterProgressProvider = provider != null ? provider : (p -> -1.0);
    }

    public static void setVictimPredicate(Predicate<LivingEntity> predicate) {
        victimPredicate = predicate != null ? predicate : (e -> false);
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
        double prog = casterProgressProvider.applyAsDouble(player);
        if (prog < 0.0) return;

        float p = (float) Mth.clamp(prog, 0.0, 1.0);
        float age = player.tickCount + event.getPartialTick();
        float tremor = Mth.sin(age * 0.75F) * 0.03F;

        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();

        // 1) 玩家头微微抬起（MC 中负的 xRot 为向上抬头；-0.28 rad ≈ 16°）
        float headLift = -0.28F * Mth.sin(Mth.clamp(p * 3.5F, 0.0F, 1.0F) * Mth.HALF_PI);
        model.head.xRot = headLift;
        model.hat.xRot = headLift;

        // 2) 双臂拉取动作：前 25% 前伸微张抓魂 -> 后 75% 缓慢向胸口回拉收拢
        float reachX, spreadY, flareZ;
        if (p < 0.25F) {
            float u = p / 0.25F;
            float ease = u * u * (3.0F - 2.0F * u);
            reachX = Mth.lerp(ease, -0.45F, -1.62F); // 高举前伸
            spreadY = Mth.lerp(ease, 0.05F, 0.34F);  // 微张抓握
            flareZ = Mth.lerp(ease, 0.05F, 0.24F);
        } else {
            float u = (p - 0.25F) / 0.75F;
            float ease = u * u * (3.0F - 2.0F * u);
            reachX = Mth.lerp(ease, -1.62F, -1.08F); // 向胸口缓缓回拉
            spreadY = Mth.lerp(ease, 0.34F, -0.32F); // 双掌向胸前聚拢
            flareZ = Mth.lerp(ease, 0.24F, 0.08F);
        }

        model.rightArm.xRot = reachX + tremor;
        model.rightArm.yRot = -spreadY;
        model.rightArm.zRot = flareZ;
        model.rightSleeve.copyFrom(model.rightArm);

        model.leftArm.xRot = reachX - tremor;
        model.leftArm.yRot = spreadY;
        model.leftArm.zRot = -flareZ;
        model.leftSleeve.copyFrom(model.leftArm);
    }

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<LivingEntity, EntityModel<LivingEntity>> event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof AbstractClientPlayer) return;
        if (!victimPredicate.test(entity)) return;

        float age = entity.tickCount + event.getPartialTick();
        float shake = Mth.sin(age * 1.35F + entity.getId()) * 0.045F;
        // 怪物痛苦/失神仰天（-0.70 rad ≈ 40° 抬头）
        float liftRot = -0.70F + shake;

        EntityModel<LivingEntity> model = event.getRenderer().getModel();
        if (model instanceof HumanoidModel<?> humanoid) {
            humanoid.head.xRot = liftRot;
            humanoid.hat.xRot = liftRot;
            // 双臂微垂僵直，呈现被抽魂失神感
            humanoid.rightArm.xRot = -0.25F + shake;
            humanoid.leftArm.xRot = -0.25F - shake;
            humanoid.rightArm.zRot = 0.22F;
            humanoid.leftArm.zRot = -0.22F;
        }
    }
}
