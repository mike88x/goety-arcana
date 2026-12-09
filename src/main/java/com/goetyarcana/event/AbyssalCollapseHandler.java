package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.AbyssalCollapseVisuals;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.effect.AbyssalCollapseEffect;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 虚空套主动技「星渊坍缩（Abyssal Collapse）」：
 *
 * <ul>
 *   <li>消耗 200 灵魂，冷却 40 秒；</li>
 *   <li>以施放点为圆心半径 10 格展开星渊领域，持续 8 秒；</li>
 *   <li>领域内敌人每 tick 被向心牵引、减速、降攻频，并持续受到虚空伤害；</li>
 *   <li>施法者期间减伤 70%；</li>
 *   <li>敌人每吃一次伤害，按其伤害的 125% 返还灵魂；</li>
 *   <li>结束时按目标身上效果数量清算（10% 基础，上限 35%）。</li>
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
    private static final int SLOW_TICKS = 40;
    private static final double PULL_DEAD_ZONE = 1.2D;
    private static final double PULL_SPEED = 0.22D;
    private static final int ATTACK_INTERVAL_TICKS = 38;

    private static final String CAST_START = "goetyarcana.abyss_start";
    private static final String CD_END = "goetyarcana.abyss_cd_end";
    private static final java.util.UUID KNOCKBACK_UUID =
            java.util.UUID.fromString("6b1f4b9e-6f0a-4a2c-9a7e-2f5f3d0c8a11");
    private static final String CX = "goetyarcana.abyss_x";
    private static final String CY = "goetyarcana.abyss_y";
    private static final String CZ = "goetyarcana.abyss_z";

    private static final java.util.Map<java.util.UUID, Integer> IMMUNE_STACKS = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Long> LAST_ATTACK = new java.util.HashMap<>();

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
        var data = caster.getPersistentData();
        data.putLong(CAST_START, now);
        data.putLong(CD_END, now + COOLDOWN);
        data.putDouble(CX, caster.getX());
        data.putDouble(CY, caster.getY());
        data.putDouble(CZ, caster.getZ());
        caster.addEffect(new MobEffectInstance(ModEffects.ABYSSAL_COLLAPSE.get(),
                DURATION, 0, false, true, true));
        syncCooldown(caster);

        // 领域期间免疫击退（击退抗性 100%）
        var knockback = caster.getAttribute(
                net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.removeModifier(KNOCKBACK_UUID);
            knockback.addTransientModifier(
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            KNOCKBACK_UUID, "goetyarcana:abyss_knockback", 1.0D,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        }

        // 施放反馈：极短微浮空 + 挥手
        caster.setDeltaMovement(caster.getDeltaMovement().x, 0.25D, caster.getDeltaMovement().z);
        caster.hurtMarked = true;
        caster.swing(InteractionHand.MAIN_HAND, true);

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

    /** 领域内攻击者出手间隔硬限制（1.9 秒一下）。 */
    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
                || attacker instanceof Player || attacker.level().isClientSide()) {
            return;
        }
        Vec3 center = centerOf(attacker);
        if (center == null || attacker.position().distanceToSqr(center) > RADIUS * RADIUS) {
            return;
        }
        long now = attacker.level().getGameTime();
        Long last = LAST_ATTACK.get(attacker.getUUID());
        LAST_ATTACK.put(attacker.getUUID(), now);
        if (last != null && now - last < ATTACK_INTERVAL_TICKS) {
            event.setCanceled(true);
        }
    }

    /** 领域内射出的投射物初速度减半。 */
    @SubscribeEvent
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Projectile projectile)) {
            return;
        }
        Vec3 center = centerOf(projectile);
        if (center == null || projectile.position().distanceToSqr(center) > RADIUS * RADIUS) {
            return;
        }
        Vec3 motion = projectile.getDeltaMovement();
        projectile.setDeltaMovement(motion.x * 0.5D, motion.y * 0.5D, motion.z * 0.5D);
        projectile.hurtMarked = true;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        if (!(event.player instanceof ServerPlayer caster)) {
            return;
        }
        syncCooldown(caster);

        var data = caster.getPersistentData();
        long start = data.getLong(CAST_START);
        if (start == 0L) {
            return;
        }
        long elapsed = caster.level().getGameTime() - start;
        ServerLevel level = caster.serverLevel();
        Vec3 center = new Vec3(data.getDouble(CX), data.getDouble(CY), data.getDouble(CZ));

        if (elapsed >= DURATION || !caster.isAlive()
                || !caster.hasEffect(ModEffects.ABYSSAL_COLLAPSE.get())) {
            finish(caster, level, center, elapsed >= DURATION && caster.isAlive());
            return;
        }

        // 每 tick 持续向心牵引（留 1.2 格死区防抖）
        AABB pullBox = new AABB(center, center).inflate(RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            double distSqr = target.position().distanceToSqr(center);
            if (distSqr > RADIUS * RADIUS || distSqr < PULL_DEAD_ZONE * PULL_DEAD_ZONE) {
                continue;
            }
            Vec3 toward = center.subtract(target.position());
            Vec3 dir = toward.normalize().scale(PULL_SPEED);
            Vec3 velocity = target.getDeltaMovement();
            target.setDeltaMovement(velocity.x * 0.45D + dir.x, velocity.y, velocity.z * 0.45D + dir.z);
            target.hurtMarked = true;
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
            }
        }

        if (elapsed % TICK_INTERVAL != 0) {
            return;
        }

        if (elapsed % 20 == 0) {
            applyChaos(center, level);
        }

        DamageSource source = ModDamageTypes.source(level, ModDamageTypes.VOID_BLAST, caster, caster);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (target.position().distanceToSqr(center) > RADIUS * RADIUS) {
                continue;
            }
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1,
                    false, true, true));
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, SLOW_TICKS, 2,
                    false, true, true));
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
            }

            // 记录受伤前速度，hurt() 之后恢复，抵消原版击退把怪往外推
            Vec3 beforeVel = target.getDeltaMovement();
            target.invulnerableTime = 0;
            float before = target.getHealth();
            target.hurt(source, TICK_DAMAGE);
            target.setDeltaMovement(beforeVel);
            target.hurtMarked = true;
            float dealt = Math.max(0.0F, before - target.getHealth());
            if (dealt > 0.0F) {
                SoulArmor.addSoul(caster, Math.round(dealt * 20.0F * SOUL_RETURN));
            }
        }
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.25F, 0.8F);
    }

    /** 领域内敌人每秒随机获得一个正面/负面效果；被完全免疫的目标累计「星渊扭曲」层数。 */
    private static void applyChaos(Vec3 center, ServerLevel level) {
        AABB box = new AABB(center, center).inflate(RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (target.position().distanceToSqr(center) > RADIUS * RADIUS) {
                continue;
            }
            boolean beneficial = level.random.nextBoolean();
            var pool = beneficial ? beneficialPool() : harmfulPool();
            var effect = pool[level.random.nextInt(pool.length)];
            if (target.hasEffect(effect)) {
                continue;
            }
            var instance = new MobEffectInstance(effect,
                    AbyssalCollapseVisuals.CHAOS_EFFECT_DURATION_TICKS,
                    effect == MobEffects.MOVEMENT_SLOWDOWN ? 1 : 0, false, false, true);
            if (target.canBeAffected(instance) && target.addEffect(instance)) {
                IMMUNE_STACKS.remove(target.getUUID());
            } else {
                IMMUNE_STACKS.merge(target.getUUID(), 1, Integer::sum);
            }
        }
    }

    private static void finish(ServerPlayer caster, ServerLevel level, Vec3 center, boolean completed) {
        var data = caster.getPersistentData();
        if (data.getLong(CAST_START) == 0L) {
            return;
        }
        data.remove(CAST_START);
        data.remove(CX);
        data.remove(CY);
        data.remove(CZ);
        var knockback = caster.getAttribute(
                net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.removeModifier(KNOCKBACK_UUID);
        }
        if (!completed) {
            return;
        }
        DamageSource source = ModDamageTypes.source(level, ModDamageTypes.VOID_BLAST, caster, caster);
        AABB box = new AABB(center, center).inflate(RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (target.position().distanceToSqr(center) > RADIUS * RADIUS) {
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
            float damage = AbyssalCollapseVisuals.computeDetonateDamage(
                    target.getMaxHealth(), harmful, beneficialCount, immune);
            Vec3 beforeVel = target.getDeltaMovement();
            target.invulnerableTime = 0;
            target.hurt(source, damage);
            target.setDeltaMovement(beforeVel);
            toBurn.forEach(target::removeEffect);
            IMMUNE_STACKS.remove(target.getUUID());
        }
        AbyssalCollapseVisuals.onDetonate(level, center.x, center.y, center.z, (float) RADIUS, 1);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    private static void syncCooldown(ServerPlayer player) {
        long cdEnd = player.getPersistentData().getLong(CD_END);
        if (cdEnd <= 0L) {
            return;
        }
        long now = player.level().getGameTime();
        long remain = cdEnd - now;
        if (remain <= 0L) {
            player.getPersistentData().remove(CD_END);
            com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(player, 0, COOLDOWN);
        } else if (player.tickCount % 20 == 0) {
            com.goetyarcana.network.ModNetwork.sendAbyssalCooldown(player, (int) remain, COOLDOWN);
        }
    }

    /** 从附近施法者身上找领域圆心（用于攻击限制/投射物减速这类没有施法者引用的场景）。 */
    private static Vec3 centerOf(net.minecraft.world.entity.Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return null;
        }
        for (ServerPlayer player : level.players()) {
            var data = player.getPersistentData();
            if (data.getLong(CAST_START) == 0L) {
                continue;
            }
            Vec3 center = new Vec3(data.getDouble(CX), data.getDouble(CY), data.getDouble(CZ));
            if (entity.position().distanceToSqr(center) <= RADIUS * RADIUS) {
                return center;
            }
        }
        return null;
    }
}
