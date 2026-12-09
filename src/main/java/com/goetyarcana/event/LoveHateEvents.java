package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 一对药酿效果：
 *
 * <ul>
 *   <li><b>爱既是恨</b>：受到的所有治疗都会转化成等量伤害（治疗被取消，改为魔法伤害）。</li>
 *   <li><b>恨既是爱</b>：受到的所有伤害都会转化成等量治疗（伤害被取消，改为回血）。</li>
 * </ul>
 *
 * 两者同时存在时「恨既是爱」优先，避免无限循环。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LoveHateEvents {

    private static final java.util.Map<java.util.UUID, Long> LAST_BURST = new java.util.HashMap<>();
    /** 「恨既是爱」每瓶期间累计转化上限，防站桩无限无敌。 */
    private static final java.util.Map<java.util.UUID, Float> ABSORBED = new java.util.HashMap<>();

    private LoveHateEvents() {
    }

    private static boolean throttle(LivingEntity entity) {
        long now = entity.level().getGameTime();
        Long last = LAST_BURST.get(entity.getUUID());
        if (last != null && now - last < com.goetyarcana.combat.LoveHateEffectVisuals.MIN_BURST_INTERVAL_TICKS) {
            return false;
        }
        LAST_BURST.put(entity.getUUID(), now);
        if (LAST_BURST.size() > 512) {
            LAST_BURST.clear();
        }
        return true;
    }

    private static void burst(LivingEntity entity, boolean hateToLove, float amount) {
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel server)) {
            return;
        }
        if (!throttle(entity)) {
            return;
        }
        double y = entity.getY() + entity.getBbHeight() * 0.55D;
        com.goetyarcana.network.ModNetwork.sendLoveHateBurst(server,
                entity.getX(), y, entity.getZ(), hateToLove, amount);
        if (hateToLove) {
            server.playSound(null, entity.getX(), y, entity.getZ(),
                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.75F, 1.15F);
            server.playSound(null, entity.getX(), y, entity.getZ(),
                    net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.32F, 1.45F);
        } else {
            server.playSound(null, entity.getX(), y, entity.getZ(),
                    net.minecraft.sounds.SoundEvents.GLASS_BREAK,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.45F, 1.35F);
            server.playSound(null, entity.getX(), y, entity.getZ(),
                    net.minecraft.sounds.SoundEvents.WITHER_HURT,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.28F, 1.6F);
        }
    }

    /** 带「恨既是爱」的滞留药水云直接不落地，防止无限续秒无敌。 */
    @SubscribeEvent
    public static void onCloudJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.world.entity.AreaEffectCloud cloud)) {
            return;
        }
        for (var inst : cloud.getPotion().getEffects()) {
            if (inst.getEffect() == ModEffects.HATE_IS_LOVE.get()) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /** 非玩家实体的 MobEffect 不同步给客户端，每 10 tick 主动补一次光环掩码。 */
    @SubscribeEvent
    public static void onLivingTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity instanceof Player) {
            return;
        }
        if (entity.tickCount % 10 != 0) {
            return;
        }
        boolean love = entity.hasEffect(ModEffects.LOVE_IS_HATE.get());
        boolean hate = entity.hasEffect(ModEffects.HATE_IS_LOVE.get());
        if (!love && !hate) {
            return;
        }
        if (entity.level() instanceof net.minecraft.server.level.ServerLevel server) {
            int mask = com.goetyarcana.combat.LoveHateEffectVisuals.packAuraMask(love, hate);
            com.goetyarcana.network.ModNetwork.sendLoveHateAura(server, entity, mask,
                    com.goetyarcana.combat.LoveHateEffectVisuals.DEFAULT_AURA_SYNC_TTL_TICKS);
        }
    }

    /** 额度打满：效果碎裂、清空累计、播盾碎音。 */
    private static void breakEffect(LivingEntity entity) {
        ABSORBED.remove(entity.getUUID());
        entity.removeEffect(ModEffects.HATE_IS_LOVE.get());
        if (entity.level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.playSound(null, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D, entity.getZ(),
                    net.minecraft.sounds.SoundEvents.SHIELD_BREAK,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 1.1F);
        }
    }

    /** 效果过期或被人为移除时清空累计额度，避免旧账带到下一瓶。 */
    @SubscribeEvent
    public static void onEffectExpired(net.minecraftforge.event.entity.living.MobEffectEvent.Expired event) {
        if (event.getEffectInstance() != null
                && event.getEffectInstance().getEffect() == ModEffects.HATE_IS_LOVE.get()) {
            ABSORBED.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onEffectRemoved(net.minecraftforge.event.entity.living.MobEffectEvent.Remove event) {
        if (event.getEffect() == ModEffects.HATE_IS_LOVE.get()) {
            ABSORBED.remove(event.getEntity().getUUID());
        }
    }

    /** 爱既是恨：治疗 → 伤害。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (!entity.hasEffect(ModEffects.LOVE_IS_HATE.get())) {
            return;
        }
        if (entity.hasEffect(ModEffects.HATE_IS_LOVE.get())) {
            return;
        }
        float amount = event.getAmount();
        if (amount <= 0.0F) {
            return;
        }
        event.setAmount(0.0F);
        entity.invulnerableTime = 0;
        entity.hurt(entity.damageSources().magic(), amount);
        burst(entity, false, amount);
    }

    /** 恨既是爱：伤害 → 治疗。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (!entity.hasEffect(ModEffects.HATE_IS_LOVE.get())) {
            return;
        }
        // 虚空/击杀命令等绕过无敌的伤害不转化，避免越打越满
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        float amount = event.getAmount();
        if (amount <= 0.0F) {
            return;
        }
        var instance = entity.getEffect(ModEffects.HATE_IS_LOVE.get());
        if (instance == null) {
            return;
        }
        int amp = instance.getAmplifier();
        float cap = Math.max(200.0F, entity.getMaxHealth() * 8.0F) * (1.0F + amp * 0.5F);
        float absorbed = ABSORBED.getOrDefault(entity.getUUID(), 0.0F);
        if (absorbed >= cap) {
            breakEffect(entity);
            return;
        }
        float accepted = Math.min(amount, cap - absorbed);
        float total = absorbed + accepted;
        ABSORBED.put(entity.getUUID(), total);
        event.setAmount(0.0F);
        float max = entity.getMaxHealth();
        entity.setHealth(Math.min(max, entity.getHealth() + accepted));
        if (total >= cap) {
            breakEffect(entity);
        }
        burst(entity, true, amount);
        if (entity instanceof Player player) {
            com.goetyarcana.log.ArcanaLog.debug(com.goetyarcana.log.ArcanaLog.Cat.COMBAT,
                    "hate-is-love converted %.1f damage to health (%s)", amount,
                    player.getGameProfile().getName());
        }
    }
}
