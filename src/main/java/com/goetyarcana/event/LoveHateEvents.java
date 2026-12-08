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

    private LoveHateEvents() {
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
        float amount = event.getAmount();
        if (amount <= 0.0F) {
            return;
        }
        event.setAmount(0.0F);
        float max = entity.getMaxHealth();
        entity.setHealth(Math.min(max, entity.getHealth() + amount));
        if (entity instanceof Player player) {
            com.goetyarcana.log.ArcanaLog.debug(com.goetyarcana.log.ArcanaLog.Cat.COMBAT,
                    "hate-is-love converted %.1f damage to health (%s)", amount,
                    player.getGameProfile().getName());
        }
    }
}
