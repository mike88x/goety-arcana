package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SoulPhoenixEntity;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 凤凰系列效果的行为：
 *
 * <ul>
 *   <li>玩家不能获得「恩赐 / 惩戒」（{@link MobEffectEvent.Applicable} 直接拒绝）；</li>
 *   <li>惩戒：受到的所有伤害转为灵魂伤害；</li>
 *   <li>惩戒：禁止复活（拦截不死图腾）；</li>
 *   <li>恩赐：死亡时 40% 概率复活，并播放涅槃演出。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PhoenixEvents {

    private static final double REVIVE_CHANCE = 0.40D;

    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Player)) {
            return;
        }
        var effect = event.getEffectInstance().getEffect();
        if (effect == ModEffects.PHOENIX_GRACE.get() || effect == ModEffects.PHOENIX_WRATH.get()) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** 惩戒：把即将到来的伤害换成灵魂伤害。 */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.hasEffect(ModEffects.PHOENIX_WRATH.get())) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.typeHolder().unwrapKey().filter(key -> key.equals(ModDamageTypes.SOUL)).isPresent()) {
            return; // 已经是灵魂伤害，避免递归
        }
        if (entity.level().isClientSide) {
            return;
        }
        float amount = event.getAmount();
        event.setCanceled(true);
        entity.hurt(soulSource(entity, source.getEntity()), amount);
    }

    /** 惩戒：禁止复活。 */
    @SubscribeEvent
    public static void onUseTotem(LivingUseTotemEvent event) {
        if (event.getEntity().hasEffect(ModEffects.PHOENIX_WRATH.get())) {
            event.setCanceled(true);
        }
    }

    /** 恩赐：死亡时 40% 复活。 */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player) {
            return;
        }
        MobEffectInstance grace = entity.getEffect(ModEffects.PHOENIX_GRACE.get());
        if (grace == null) {
            return;
        }
        if (entity.getRandom().nextDouble() >= REVIVE_CHANCE) {
            return;
        }
        event.setCanceled(true);
        entity.removeEffect(ModEffects.PHOENIX_GRACE.get());
        entity.setHealth(Math.max(4.0F, entity.getMaxHealth() * 0.5F));
        entity.clearFire();
        if (entity.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    entity.getX(), entity.getY() + 0.8D, entity.getZ(), 42, 0.6D, 1.0D, 0.6D, 0.08D);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                    entity.getX(), entity.getY() + 0.8D, entity.getZ(), 24, 0.5D, 0.9D, 0.5D, 0.05D);
            // 附近玩家若正在看这只生物，也能看到凤凰涅槃的 HUD 演出
            for (ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(entity) < 48.0D * 48.0D) {
                    ModNetwork.sendPhoenixRebirth(player);
                }
            }
            com.goetyarcana.log.ArcanaLog.info(com.goetyarcana.log.ArcanaLog.Cat.ARMOR,
                    "phoenix grace revived %s", entity.getName().getString());
        }
    }

    private static DamageSource soulSource(LivingEntity target, Entity attacker) {
        var registry = target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        return new DamageSource(registry.getHolderOrThrow(ModDamageTypes.SOUL), attacker);
    }

    private PhoenixEvents() {
    }
}
