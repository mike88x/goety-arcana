package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.AbyssalCollapseVisuals;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.effect.AbyssalCollapseEffect;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 虚空套主动技「星渊坍缩（Abyssal Collapse）」：
 *
 * <ul>
 *   <li>消耗 200 灵魂，冷却 40 秒；</li>
 *   <li>以自身为圆心半径 10 格展开星渊领域，持续 8 秒；</li>
 *   <li>领域内敌人持续受到虚空伤害 + 减速 + 向心牵引；</li>
 *   <li>施法者期间减伤 70%；</li>
 *   <li>敌人每吃一次伤害，按其伤害的 125% 返还灵魂；</li>
 *   <li>结束时对领域内所有敌人来一次终结爆炸（25% 生命上限）。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AbyssalCollapseHandler {

    public static final int SOUL_COST = 200;
    public static final int COOLDOWN = 800; // 40 秒
    public static final double RADIUS = 10.0D;
    public static final int DURATION = AbyssalCollapseEffect.DURATION;
    private static final int TICK_INTERVAL = 10;
    private static final float TICK_DAMAGE = 2.0F;
    private static final float SOUL_RETURN = 1.25F;
    private static final float FINAL_DAMAGE_RATIO = 0.25F;
    private static final int SLOW_TICKS = 40;

    private static final String CAST_START = "goetyarcana.abyss_start";
    private static final String CAST_END = "goetyarcana.abyss_last_end";
    private static final String CD_END = "goetyarcana.abyss_cd_end";
    private static final java.util.Map<java.util.UUID, Integer> IMMUNE_STACKS = new java.util.HashMap<>();
    private static net.minecraft.world.effect.MobEffect[] beneficialPool() {
        return new net.minecraft.world.effect.MobEffect[]{
                MobEffects.MOVEMENT_SPEED, MobEffects.JUMP, MobEffects.SLOW_FALLING,
                MobEffects.REGENERATION, MobEffects.ABSORPTION, MobEffects.DAMAGE_BOOST,
                MobEffects.FIRE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.NIGHT_VISION
        };
    }

    private static net.minecraft.world.effect.MobEffect[] harmfulPool() {
        return new net.minecraft.world.effect.MobEffect[]{
                MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.BLINDNESS,
                MobEffects.WITHER, MobEffects.DIG_SLOWDOWN, MobEffects.GLOWING,
                ModEffects.VOID_MARK.get(), ModEffects.BLEED.get()
        };
    }

    private AbyssalCollapseHandler() {
    }

    public static boolean canCast(Player player) {
        if (!com.goetyarcana.event.VoidArmorEvents.isFullSet(player)) {
            return false;
        }
        long now = player.level().getGameTime();
        long cdEnd = player.getPersistentData().getLong(CD_END);
        // CD_END 为 0 表示从未施放；否则必须等到冷却结束
        return (cdEnd == 0L || now >= cdEnd) && SoulArmor.soulEnergy(player) >= SOUL_COST;
    }

    public static void cast(ServerPlayer caster) {
        if (!canCast(caster)) {
            return;
        }
        if (!SoulArmor.spendSoul(caster, SOUL_COST)) {
            return;
        }
        long now = caster.level().getGameTime();
        caster.getPersistentData().putLong(CAST_START, now);
        caster.getPersistentData().putLong(CAST_END, now + DURATION);
        caster.getPersistentData().putLong(CD_END, now + COOLDOWN);
        caster.addEffect(new MobEffectInstance(ModEffects.ABYSSAL_COLLAPSE.get(),
                DURATION, 0, false, true, true));
        com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster, COOLDOWN, COOLDOWN);

        AbyssalCollapseVisuals.spawnDomain(caster.serverLevel(),
                caster.getX(), caster.getY(), caster.getZ(), (float) RADIUS, DURATION);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.9F, 0.6F);
        ArcanaLog.info(ArcanaLog.Cat.ARMOR, "abyssal collapse by %s",
                caster.getGameProfile().getName());
    }

    /** 施法期间 70% 减伤。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCasterHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        if (player.hasEffect(ModEffects.ABYSSAL_COLLAPSE.get())) {
            event.setAmount(event.getAmount() * 0.3F);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        if (!(event.player instanceof ServerPlayer caster)) {
            return;
        }
        // 冷却读条：独立于领域存活，领域结束后继续走完 40 秒
        long cdEnd = caster.getPersistentData().getLong(CD_END);
        if (cdEnd > 0L && caster.tickCount % 20 == 0) {
            com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster,
                    (int) Math.max(0L, cdEnd - caster.level().getGameTime()), COOLDOWN);
        }
        if (cdEnd > 0L) {
            long remain = cdEnd - caster.level().getGameTime();
            if (remain <= 0L) {
                caster.getPersistentData().remove(CD_END);
                com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster, 0, COOLDOWN);
            } else if (caster.tickCount % 20 == 0) {
                com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster,
                        (int) remain, COOLDOWN);
            }
        }

        long start = caster.getPersistentData().getLong(CAST_START);
        if (start == 0L) {
            return;
        }
        long elapsed = caster.level().getGameTime() - start;
        ServerLevel level = caster.serverLevel();

        if (elapsed >= DURATION || !caster.isAlive()) {
            finish(caster, level, elapsed >= DURATION);
            return;
        }

        if (elapsed % TICK_INTERVAL != 0) {
            return;
        }

        if (elapsed % 20 == 0) {
            applyChaos(caster, level);
        }

        AABB box = caster.getBoundingBox().inflate(RADIUS);
        DamageSource source = ModDamageTypes.source(level, ModDamageTypes.VOID_BLAST, caster, caster);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (target.distanceToSqr(caster) > RADIUS * RADIUS) {
                continue;
            }
            // 向心牵引 + 减速
            Vec3 toCenter = caster.position().subtract(target.position()).normalize().scale(0.18D);
            target.setDeltaMovement(target.getDeltaMovement().add(toCenter.x, 0.0D, toCenter.z));
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1,
                    false, true, true));
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
            }

            target.invulnerableTime = 0;
            float before = target.getHealth();
            target.hurt(source, TICK_DAMAGE);
            float dealt = Math.max(0.0F, before - target.getHealth());
            if (dealt > 0.0F) {
                SoulArmor.addSoul(caster, Math.round(dealt * 20.0F * SOUL_RETURN));
            }
        }
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.25F, 0.8F);
    }

    /** 领域内敌人每秒随机获得一个正面/负面效果；被完全免疫的目标累计「星渊扭曲」层数。 */
    private static void applyChaos(ServerPlayer caster, ServerLevel level) {
        AABB box = caster.getBoundingBox().inflate(RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            boolean beneficial = level.random.nextBoolean();
            var pool = beneficial ? beneficialPool() : harmfulPool();
            var effect = pool[level.random.nextInt(pool.length)];
            if (target.hasEffect(effect)) {
                continue;
            }
            var instance = new MobEffectInstance(effect,
                    com.goetyarcana.combat.AbyssalCollapseVisuals.CHAOS_EFFECT_DURATION_TICKS,
                    effect == MobEffects.MOVEMENT_SLOWDOWN ? 1 : 0, false, false, true);
            if (target.canBeAffected(instance) && target.addEffect(instance)) {
                IMMUNE_STACKS.remove(target.getUUID());
            } else {
                IMMUNE_STACKS.merge(target.getUUID(), 1, Integer::sum);
            }
        }
    }

    private static void finish(ServerPlayer caster, ServerLevel level, boolean completed) {
        // 冷却读条：独立于领域存活，领域结束后继续走完 40 秒
        long cdEnd = caster.getPersistentData().getLong(CD_END);
        if (cdEnd > 0L && caster.tickCount % 20 == 0) {
            com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster,
                    (int) Math.max(0L, cdEnd - caster.level().getGameTime()), COOLDOWN);
        }
        if (cdEnd > 0L) {
            long remain = cdEnd - caster.level().getGameTime();
            if (remain <= 0L) {
                caster.getPersistentData().remove(CD_END);
                com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster, 0, COOLDOWN);
            } else if (caster.tickCount % 20 == 0) {
                com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(caster,
                        (int) remain, COOLDOWN);
            }
        }

        long start = caster.getPersistentData().getLong(CAST_START);
        if (start == 0L) {
            return;
        }
        caster.getPersistentData().remove(CAST_START);
        if (!completed) {
            return;
        }
        // 终结清算：10% 基础 + 身上效果加成（正面 +2% / 负面 +1% / 免疫保底 +1.5%），上限 35%
        DamageSource source = ModDamageTypes.source(level, ModDamageTypes.VOID_BLAST, caster, caster);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(RADIUS))) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (target.distanceToSqr(caster) > RADIUS * RADIUS) {
                continue;
            }
            int harmful = 0;
            int beneficialCount = 0;
            java.util.List<net.minecraft.world.effect.MobEffect> toBurn = new java.util.ArrayList<>();
            for (MobEffectInstance inst : target.getActiveEffects()) {
                if (inst.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.BENEFICIAL) {
                    beneficialCount++;
                    toBurn.add(inst.getEffect());
                } else {
                    harmful++;
                }
            }
            int immune = IMMUNE_STACKS.getOrDefault(target.getUUID(), 0);
            float damage = com.goetyarcana.combat.AbyssalCollapseVisuals.computeDetonateDamage(
                    target.getMaxHealth(), harmful, beneficialCount, immune);
            target.invulnerableTime = 0;
            target.hurt(source, damage);
            toBurn.forEach(target::removeEffect);
            IMMUNE_STACKS.remove(target.getUUID());
        }
        AbyssalCollapseVisuals.onDetonate(level,
                caster.getX(), caster.getY(), caster.getZ(), (float) RADIUS, 1);
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 0.7F);
    }
}
