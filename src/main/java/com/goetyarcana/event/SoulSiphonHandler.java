package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.CombatUtil;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModParticles;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 「冥域停滞 · 群魂汲取」服务端逻辑：
 *
 * <ul>
 *   <li>触发：客户端按键（需穿齐灵魂套），冷却 22 秒，不消耗灵魂；</li>
 *   <li>以施法者为圆心 9 格内所有敌对生物：定身（Boss 改为大幅减速），挂锁魂效果；</li>
 *   <li>每 5 tick 抽取 2 点血 → 施法者 +40 灵魂（1 血 = 20 灵魂）；每个目标最多抽 24 血；</li>
 *   <li>持续 60 tick（3 秒），期间锁定视角朝向、停止移动。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoulSiphonHandler {

    public static final int DURATION = 60;
    public static final int COOLDOWN = 600; // 30 秒
    public static final double RADIUS = 9.0D;
    public static final int TICK_INTERVAL = 5;
    public static final float DRAIN_PER_TICK = 2.0F;
    public static final int SOUL_PER_HP = 20;
    public static final float MAX_DRAIN_PER_TARGET = 24.0F;

    private static final String CAST_START = "goetyarcana.siphon_start";
    private static final String CAST_END = "goetyarcana.siphon_last_end";
    private static final String DRAINED = "goetyarcana.siphon_drained_";

    public static boolean canCast(Player player) {
        if (!SoulArmor.isFullSet(player)) {
            return false;
        }
        long now = player.level().getGameTime();
        long last = player.getPersistentData().getLong(CAST_END);
        return now - last >= COOLDOWN || last == 0L;
    }

    public static void start(ServerPlayer caster) {
        if (!canCast(caster)) {
            return;
        }
        long now = caster.level().getGameTime();
        caster.getPersistentData().putInt("goetyarcana.siphon_total", 0);
        caster.getPersistentData().putInt("goetyarcana.siphon_start_soul", SoulArmor.soulEnergy(caster));
        caster.getPersistentData().putLong(CAST_START, now);
        caster.getPersistentData().putLong(CAST_END, now + DURATION);
        caster.addEffect(new MobEffectInstance(ModEffects.SOUL_SIPHON.get(), DURATION, 0, false, false, true));
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.8F, 0.55F);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7F, 1.45F);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.0F, 0.85F);
        com.goetyarcana.network.ModNetwork.sendSoulSiphonStart(caster, DURATION);
        com.goetyarcana.network.ModNetwork.sendSoulSiphonCooldown(caster, DURATION + COOLDOWN, DURATION + COOLDOWN);
        ArcanaLog.info(ArcanaLog.Cat.ARMOR, "soul siphon start by %s",
                caster.getGameProfile().getName());
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        if (!(event.player instanceof ServerPlayer caster)) {
            return;
        }
        // 冷却读条：施法结束后继续同步到客户端，直到转好
        long castEnd = caster.getPersistentData().getLong(CAST_END);
        if (castEnd > 0L) {
            long now = caster.level().getGameTime();
            int remain = (int) (castEnd + COOLDOWN - now);
            int sent = caster.getPersistentData().getInt("goetyarcana.siphon_cd_sent");
            if (remain > 0) {
                if (now % 20 == 0 && remain != sent) {
                    caster.getPersistentData().putInt("goetyarcana.siphon_cd_sent", remain);
                    com.goetyarcana.network.ModNetwork.sendSoulSiphonCooldown(
                            caster, remain, DURATION + COOLDOWN);
                }
            } else if (sent != -1) {
                caster.getPersistentData().putInt("goetyarcana.siphon_cd_sent", -1);
                com.goetyarcana.network.ModNetwork.sendSoulSiphonCooldown(caster, 0, DURATION + COOLDOWN);
            }
        }

        long start = caster.getPersistentData().getLong(CAST_START);
        if (start == 0L) {
            return;
        }
        long elapsed = caster.level().getGameTime() - start;
        if (elapsed >= DURATION || !caster.isAlive() || !SoulArmor.isFullSet(caster)) {
            // 完整引导结束才发放「灵魂溢流」，10 秒留给后续消耗
            if (caster.isAlive() && elapsed >= DURATION) {
                caster.addEffect(new MobEffectInstance(ModEffects.SOUL_OVERFLOW.get(),
                        com.goetyarcana.effect.SoulOverflowEffect.DURATION, 0, false, true, true));
            }
            int gained = caster.getPersistentData().getInt("goetyarcana.siphon_total");
            int before = caster.getPersistentData().getInt("goetyarcana.siphon_start_soul");
            ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "siphon done: souls %d -> %d (gained=%d)",
                    before, SoulArmor.soulEnergy(caster), gained);
            caster.getPersistentData().remove(CAST_START);
            caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6F, 1.35F);
            caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45F, 0.75F);
            return;
        }

        // 引导期间完全定身：不许走、不许跳（保留重力自然下落）
        Vec3 locked = caster.getDeltaMovement();
        double vy = Math.min(0.0D, locked.y);
        caster.setDeltaMovement(0.0D, vy, 0.0D);
        caster.hurtMarked = true;

        if (elapsed % TICK_INTERVAL != 0) {
            return;
        }

        ServerLevel level = caster.serverLevel();
        AABB box = caster.getBoundingBox().inflate(RADIUS);
        List<LivingEntity> victims = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == caster || target instanceof Player || !target.isAlive()) {
                continue;
            }
            if (!isHostile(caster, target)) {
                continue;
            }
            victims.add(target);
        }

        for (LivingEntity victim : victims) {
            String key = DRAINED + victim.getUUID();
            float drained = caster.getPersistentData().getFloat(key);
            if (drained >= MAX_DRAIN_PER_TARGET) {
                continue;
            }
            // 锁魂标记：客户端据此播放仰头姿态与印记；定身（Boss 只减速）
            victim.addEffect(new MobEffectInstance(ModEffects.SOUL_SIPHON.get(), 20, 0, false, false, true));
            // 仰头失神：服务端直接改朝向并广播（客户端 model 会被 setupAnim 覆盖，所以不用渲染层改）
            victim.setXRot(-42.0F);
            victim.xRotO = -42.0F;
            level.getChunkSource().broadcast(victim, new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Rot(
                    victim.getId(), (byte) (victim.getYRot() * 256.0F / 360.0F),
                    (byte) (victim.getXRot() * 256.0F / 360.0F), victim.onGround()));
            boolean boss = victim.getMaxHealth() >= 150.0F;
            if (!boss) {
                victim.setDeltaMovement(0.0D, victim.getDeltaMovement().y, 0.0D);
                if (victim instanceof Mob mob) {
                    mob.getNavigation().stop();
                    mob.setTarget(null);
                }
            } else {
                victim.setDeltaMovement(victim.getDeltaMovement().scale(0.3D));
            }
            victim.hurtMarked = true;

            float damage = Math.min(DRAIN_PER_TICK, MAX_DRAIN_PER_TARGET - drained);
            DamageSource source = new DamageSource(
                    level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                            .getHolderOrThrow(ModDamageTypes.SOUL), caster, caster);
            victim.invulnerableTime = 0;
            float healthBefore = victim.getHealth();
            if (victim.hurt(source, damage)) {
                // 只按"真实掉血"换算灵魂（护甲/吸收减免的伤害不该白送灵魂）
                float actual = Math.max(0.0F, healthBefore - victim.getHealth());
                if (actual <= 0.0F) {
                    continue;
                }
                // 被吸魂时会被伤害结算推一下：立即清零水平速度，保持"定身"
                victim.setDeltaMovement(0.0D, victim.getDeltaMovement().y, 0.0D);
                victim.hurtMarked = true;
                if (victim instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
                caster.getPersistentData().putFloat(key, drained + actual);
                caster.getPersistentData().putInt("goetyarcana.siphon_total",
                        caster.getPersistentData().getInt("goetyarcana.siphon_total")
                                + Math.round(actual * SOUL_PER_HP));
                SoulArmor.addSoul(caster, Math.round(actual * SOUL_PER_HP));
                ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "siphon victim=%s actual=%.2f soul=%d",
                        victim.getName().getString(), actual, SoulArmor.soulEnergy(caster));
                level.sendParticles(ModParticles.SOUL_SIPHON_STREAM.get(),
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.8D, victim.getZ(),
                        4, 0.25D, 0.3D, 0.25D, 0.0D);
            }
        }

        if (!victims.isEmpty()) {
            ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "siphon drain victims=%d soul=%d",
                    victims.size(), SoulArmor.soulEnergy(caster));
            float pitch = 1.15F + 0.30F * (elapsed / (float) DURATION);
            level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.7F, pitch);
            level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 1.6F);
        }
    }

    private static boolean isCasting(Player player) {
        return player.getPersistentData().getLong(CAST_START) != 0L;
    }

    /** 引导期间禁止攻击。 */
    @SubscribeEvent
    public static void onSiphonAttackBlocked(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        if (isCasting(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** 引导期间禁止右键交互 / 使用物品。 */
    @SubscribeEvent
    public static void onSiphonInteract(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        if (isCasting(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** 引导期间禁止开始使用物品（拉弓、吃东西等）。 */
    @SubscribeEvent
    public static void onSiphonUseItem(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && isCasting(player)) {
            event.setCanceled(true);
        }
    }

    /** 引导期间禁止玩家造成任何伤害（攻击/横扫/弹射物统一拦截）。 */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onSiphonAttackerDamage(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.getSource().is(ModDamageTypes.SOUL)) {
            return; // 汲取/灵魂伤害不受引导限制
        }
        if (event.getSource().getEntity() instanceof Player player && isCasting(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onSiphonAttackerHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (event.getSource().is(ModDamageTypes.SOUL)) {
            return; // 汲取/灵魂伤害不受引导限制
        }
        if (event.getSource().getEntity() instanceof Player player && isCasting(player)) {
            event.setAmount(0.0F);
            event.setCanceled(true);
        }
    }

    /** 引导期间无敌：防止被岩浆/爆炸等杂项伤害打断或打死。 */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onSiphonHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        if (player.getPersistentData().getLong(CAST_START) != 0L) {
            event.setAmount(0.0F);
            event.setCanceled(true);
        }
    }

    private static boolean isHostile(Player caster, LivingEntity target) {
        if (target instanceof Enemy) {
            return true;
        }
        // 正在仇恨玩家的非友善生物也算
        if (target instanceof Mob mob && mob.getTarget() instanceof Player) {
            return true;
        }
        return false;
    }

    private SoulSiphonHandler() {
    }
}
