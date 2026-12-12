package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.RiftStalkerEntity;
import com.goetyarcana.entity.ShriekLanternbearerEntity;
import com.goetyarcana.entity.ShriekWraithEntity;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 尖啸之夜 Phase 2B 状态与被动逻辑：
 * <ul>
 *   <li>魂啸狂暴：下一次攻击 3 倍伤害，随后消耗并反噬 5% 最大生命；</li>
 *   <li>魂啸侵蚀：受伤 +20%（每级 +10%），治疗 -40%；</li>
 *   <li>三只专属小怪的「免一次即死」；</li>
 *   <li>状态掩码定期同步给客户端。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekPhase2BHandler {

    private ShriekPhase2BHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        ServerLevel server = (ServerLevel) victim.level();

        // 魂啸狂暴：攻击者 3 倍伤害 + 反噬
        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker.hasEffect(ModEffects.SHRIEK_FRENZY.get())
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) {
            event.setAmount(event.getAmount() * 3.0F);
            attacker.removeEffect(ModEffects.SHRIEK_FRENZY.get());
            float recoil = Math.max(1.0F, attacker.getMaxHealth() * 0.05F);
            attacker.hurt(attacker.damageSources().magic(), recoil);
            ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_FRENZY_STRIKE,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.55D, victim.getZ(),
                    0, 1, 0);
            sendStatus(attacker);
        }

        // 魂啸侵蚀：受伤增加
        MobEffectInstance erosion = victim.getEffect(ModEffects.SHRIEK_EROSION.get());
        if (erosion != null) {
            event.setAmount(event.getAmount() * (1.20F + 0.10F * erosion.getAmplifier()));
        }
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (entity.hasEffect(ModEffects.SHRIEK_EROSION.get())) {
            event.setAmount(event.getAmount() * 0.60F);
        }
    }

    /** 三只专属小怪免一次即死。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        if (!isPhase2BMob(victim)) {
            return;
        }
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (event.getAmount() < victim.getHealth()) {
            return;
        }
        if (wardUsed(victim)) {
            return;
        }
        markWard(victim);
        event.setAmount(Math.max(0.0F, victim.getHealth() - 1.0F));
        victim.invulnerableTime = Math.max(victim.invulnerableTime, 15);
        if (victim.level() instanceof ServerLevel server) {
            ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_DEATH_WARD_BREAK,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.55D, victim.getZ(),
                    0, 1, 0);
        }
    }

    private static boolean isPhase2BMob(LivingEntity entity) {
        return entity instanceof ShriekWraithEntity
                || entity instanceof ShriekLanternbearerEntity
                || entity instanceof RiftStalkerEntity;
    }

    private static boolean wardUsed(LivingEntity entity) {
        if (entity instanceof ShriekWraithEntity e) return e.wardUsed();
        if (entity instanceof ShriekLanternbearerEntity e) return e.wardUsed();
        if (entity instanceof RiftStalkerEntity e) return e.wardUsed();
        return true;
    }

    private static void markWard(LivingEntity entity) {
        if (entity instanceof ShriekWraithEntity e) e.markWardUsed();
        if (entity instanceof ShriekLanternbearerEntity e) e.markWardUsed();
        if (entity instanceof RiftStalkerEntity e) e.markWardUsed();
    }

    /** 每 10 tick 同步一次状态掩码（狂暴 / 侵蚀）。 */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity.tickCount % 10 != 0) {
            return;
        }
        if (!entity.hasEffect(ModEffects.SHRIEK_FRENZY.get())
                && !entity.hasEffect(ModEffects.SHRIEK_EROSION.get())) {
            return;
        }
        sendStatus(entity);
    }

    private static void sendStatus(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel)) {
            return;
        }
        boolean frenzy = entity.hasEffect(ModEffects.SHRIEK_FRENZY.get());
        boolean erosion = entity.hasEffect(ModEffects.SHRIEK_EROSION.get());
        int mask = (frenzy ? ShriekPhase2BVisuals.MASK_FRENZY : 0)
                | (erosion ? ShriekPhase2BVisuals.MASK_EROSION : 0);
        ModNetwork.sendShriekPhase2BStatus(entity, mask,
                ShriekPhase2BVisuals.DEFAULT_STATUS_TTL_TICKS);
    }
}
