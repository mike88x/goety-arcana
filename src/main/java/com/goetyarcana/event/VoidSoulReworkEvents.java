package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** 虚空套/灵魂套体系加强：裂界步、灵心、副技、涅槃、光翼俯冲。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VoidSoulReworkEvents {

    private static final String RIFT_CHARGES = "goetyarcana.rift_charges";
    private static final String RIFT_READY = "goetyarcana.rift_ready_at";
    private static final String RIFT_TOTAL = "goetyarcana.rift_total";
    private static final String AEGIS_READY = "goetyarcana.aegis_ready_at";
    private static final String DASH_READY = "goetyarcana.dash_ready_at";
    private static final String DIVE_READY = "goetyarcana.dive_ready_at";
    private static final String DIVE_TICKS = "goetyarcana.dive_ticks";
    private static final String REBIRTH_KILLS = "goetyarcana.soul_form_kills";
    private static final String REBIRTH_CD = "goetyarcana.soul_rebirth_cd";
    private static final String SPRINT_STACKS = "goetyarcana.void_sprint_stacks";
    private static final String SPRINT_TICKS = "goetyarcana.void_sprint_ticks";
    private static final String VOID_PHASE_UNTIL = "goetyarcana.void_phase_until";
    private static final String VOID_PHASE_CD = "goetyarcana.void_phase_cd";
    private static final String DASH_IMMUNE = "goetyarcana.aerial_dash_immune_until";
    private static final String DIVE_IMMUNE = "goetyarcana.dive_immune_until";
    private static final java.util.UUID SPRINT_UUID = java.util.UUID.fromString(
            "5f1c2d3e-4a6b-4c8d-9e0f-1a2b3c4d5e6f");

    private VoidSoulReworkEvents() {
    }

    // ------------------------------------------------------------ 副技入口

    public static void onSubSkillKey(ServerPlayer player) {
        com.goetyarcana.log.ArcanaLog.info(com.goetyarcana.log.ArcanaLog.Cat.ARMOR,
                "sub-skill key: %s void=%s soul=%s",
                player.getGameProfile().getName(),
                com.goetyarcana.event.VoidArmorEvents.isFullSet(player),
                SoulArmor.isFullSet(player));
        if (com.goetyarcana.event.VoidArmorEvents.isFullSet(player)) {
            tryRiftStep(player);
        } else if (SoulArmor.isFullSet(player)) {
            trySoulSubSkill(player);
        }
    }

    public static boolean isRiftReady(ServerPlayer p) {
        return p.getPersistentData().getInt(RIFT_CHARGES) > 0;
    }

    // ------------------------------------------------------------ 虚空疾行 / 虚空状态

    private static void tickVoidPhase(ServerPlayer player, long now) {
        var data = player.getPersistentData();
        boolean voidSet = com.goetyarcana.event.VoidArmorEvents.isFullSet(player);
        var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        int stacks = data.getInt(SPRINT_STACKS);
        if (!voidSet) {
            if (stacks > 0) {
                data.putInt(SPRINT_STACKS, 0);
                data.putInt(SPRINT_TICKS, 0);
                if (speed != null) {
                    speed.removeModifier(SPRINT_UUID);
                }
            }
            return;
        }
        if (player.isSprinting()) {
            data.putInt(SPRINT_TICKS, Math.min(200, data.getInt(SPRINT_TICKS) + 1));
            if (now % 10L == 0L && stacks < 6) {
                stacks++;
                data.putInt(SPRINT_STACKS, stacks);
                if (speed != null) {
                    speed.removeModifier(SPRINT_UUID);
                    speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            SPRINT_UUID, "goetyarcana.void_sprint", 0.12D * stacks,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
        } else {
            data.putInt(SPRINT_TICKS, 0);
            if (stacks > 0) {
                data.putInt(SPRINT_STACKS, stacks - 1);
                if (speed != null) {
                    speed.removeModifier(SPRINT_UUID);
                    if (stacks - 1 > 0) {
                        speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                                SPRINT_UUID, "goetyarcana.void_sprint", 0.12D * (stacks - 1),
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
                    }
                }
            }
        }
        long phaseUntil = data.getLong(VOID_PHASE_UNTIL);
        if (phaseUntil > now) {
            if (now % 3L == 0L) {
                ModNetwork.sendVoidSoulFx((ServerLevel) player.level(),
                        player.getX(), player.getY(), player.getZ(),
                        new ModNetwork.VoidSoulFxPacket(8, player.getId(),
                                player.getX(), player.getY(), player.getZ(),
                                0, 0, 0, true, 1.0F));
            }
            for (var mob : player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                    player.getBoundingBox().inflate(16.0D),
                    m -> m.getTarget() == player && m.getMaxHealth() < 150.0F)) {
                mob.setTarget(null);
            }
            for (var mob : player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                    player.getBoundingBox().inflate(1.6D),
                    m -> m.isAlive() && m.getMaxHealth() < 150.0F)) {
                Vec3 push = mob.position().subtract(player.position()).normalize().scale(0.25D);
                mob.push(push.x, 0.1D, push.z);
                mob.hurtMarked = true;
            }
            if (!player.isSprinting()) {
                exitVoidPhase(player, now);
            }
            return;
        }
        if (phaseUntil > 0L) {
            exitVoidPhase(player, now);
        }
        if (data.getInt(SPRINT_TICKS) >= 20 && now >= data.getLong(VOID_PHASE_CD)) {
            data.putLong(VOID_PHASE_UNTIL, now + 100L);
            data.putInt(SPRINT_TICKS, 0);
            ((ServerLevel) player.level()).playSound(null, player.blockPosition(),
                    com.goetyarcana.registry.ModSounds.VOID_PHASE_SHIFT.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
            ModNetwork.sendVoidSoulFx((ServerLevel) player.level(),
                    player.getX(), player.getY(), player.getZ(),
                    new ModNetwork.VoidSoulFxPacket(8, player.getId(),
                            player.getX(), player.getY(), player.getZ(),
                            0, 0, 0, true, 1.0F));
        }
    }

    public static void exitVoidPhase(ServerPlayer player, long now) {
        var data = player.getPersistentData();
        if (data.getLong(VOID_PHASE_UNTIL) <= 0L) {
            return;
        }
        data.putLong(VOID_PHASE_UNTIL, 0L);
        data.putLong(VOID_PHASE_CD, now + 400L);
        ModNetwork.sendVoidSoulFx((ServerLevel) player.level(),
                player.getX(), player.getY(), player.getZ(),
                new ModNetwork.VoidSoulFxPacket(8, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        0, 0, 0, false, 0.0F));
    }

    // ------------------------------------------------------------ 裂界步

    private static void tryRiftStep(ServerPlayer player) {
        var data = player.getPersistentData();
        long now = player.level().getGameTime();
        if (data.getInt(RIFT_CHARGES) <= 0) {
            return;
        }
        boolean inCollapse = player.hasEffect(ModEffects.ABYSSAL_COLLAPSE.get());
        int cost = inCollapse ? 0 : 30;
        if (!SoulArmor.spendSoul(player, cost)) {
            return;
        }
        data.putInt(RIFT_CHARGES, data.getInt(RIFT_CHARGES) - 1);
        if (data.getLong(RIFT_READY) <= now) {
            long period = inCollapse ? 50L : 100L;
            data.putLong(RIFT_READY, now + period);
            data.putLong(RIFT_TOTAL, period);
        }
        syncHud(player);

        Vec3 look = player.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0.0D, look.z);
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        }
        dir = dir.normalize();
        ServerLevel level = (ServerLevel) player.level();
        Vec3 start = player.position();
        Vec3 best = start;
        for (double step = 0.5D; step <= 8.0D; step += 0.5D) {
            Vec3 candidate = start.add(dir.scale(step));
            AABB box = player.getBoundingBox().move(candidate.subtract(start));
            if (!level.noCollision(player, box)) {
                break;
            }
            best = candidate;
        }
        // 找脚下可行落脚面（先平地，再台阶/落差）
        Vec3 landing = best;
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            Vec3 cand = best.add(0.0D, dy, 0.0D);
            AABB box = player.getBoundingBox().move(cand.subtract(start));
            if (level.noCollision(player, box)) {
                landing = cand;
                break;
            }
        }
        player.teleportTo(landing.x, landing.y, landing.z);
        player.invulnerableTime = 27;
        level.playSound(null, player.blockPosition(), ModSounds.VOID_RIFT_STEP.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        markAlongLine(player, level, start, landing);
        ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                new ModNetwork.VoidSoulFxPacket(0, player.getId(),
                        start.x, start.y, start.z,
                        landing.x, landing.y, landing.z, inCollapse, 0.0F));
    }

    private static void markAlongLine(ServerPlayer player, ServerLevel level, Vec3 from, Vec3 to) {
        double len = from.distanceTo(to);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(from, to).inflate(1.2D),
                e -> e != player && e.isAlive() && !player.isAlliedTo(e))) {
            Vec3 c = e.getBoundingBox().getCenter();
            Vec3 ab = to.subtract(from);
            double t = ab.lengthSqr() < 1.0E-4D ? 0.0D
                    : Math.max(0.0D, Math.min(1.0D, c.subtract(from).dot(ab) / ab.lengthSqr()));
            if (from.add(ab.scale(t)).distanceTo(c) > 0.75D + e.getBbWidth() * 0.5D) {
                continue;
            }
            var mark = e.getEffect(ModEffects.VOID_MARK.get());
            int stacks = (mark == null ? 0 : mark.getAmplifier() + 1) + 1;
            if (stacks >= 5) {
                e.removeEffect(ModEffects.VOID_MARK.get());
                e.invulnerableTime = 0;
                e.hurt(ModDamageTypes.source(level, ModDamageTypes.VOID_BLAST, player, player),
                        e.getMaxHealth() * 0.25F);
                var pd = player.getPersistentData();
                if (pd.getInt(RIFT_CHARGES) < 2 && pd.getLong(RIFT_READY) > 0L) {
                    pd.putLong(RIFT_READY, pd.getLong(RIFT_READY)
                            - Math.max(1L, pd.getLong(RIFT_TOTAL) / 2L));
                }
            } else {
                e.addEffect(new MobEffectInstance(ModEffects.VOID_MARK.get(), 200,
                        stacks - 1, false, true, true));
            }
        }
    }

    // ------------------------------------------------------------ 灵魂副技

    private static void trySoulSubSkill(ServerPlayer player) {
        var data = player.getPersistentData();
        long now = player.level().getGameTime();
        ServerLevel level = (ServerLevel) player.level();
        if (player.isFallFlying()) {
            if (now < data.getLong(DASH_READY)) {
                return;
            }
            if (!SoulArmor.spendSoul(player, 25)) {
                return;
            }
            data.putLong(DASH_READY, now + 50L);
            Vec3 look = player.getLookAngle();
            player.setDeltaMovement(player.getDeltaMovement().add(look.scale(0.95D)));
            player.hurtMarked = true;
            player.invulnerableTime = 28;
            data.putLong(DASH_IMMUNE, now + 16L);
            level.playSound(null, player.blockPosition(), ModSounds.SOUL_AERIAL_DASH.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
            ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                    new ModNetwork.VoidSoulFxPacket(2, player.getId(),
                            player.getX(), player.getY(), player.getZ(),
                            look.x, look.y, look.z, false, 0.0F));
            syncHud(player);
            return;
        }
        if (now < data.getLong(AEGIS_READY)) {
            return;
        }
        if (!SoulArmor.spendSoul(player, 60)) {
            return;
        }
        data.putLong(AEGIS_READY, now + 240L);
        SoulArmor.setHearts(player, Math.min(10, SoulArmor.hearts(player) + 5));
        player.invulnerableTime = 30;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(3.5D),
                e -> e != player && e.isAlive() && !player.isAlliedTo(e))) {
            Vec3 push = e.position().subtract(player.position()).normalize().scale(0.9D);
            e.push(push.x, 0.35D, push.z);
            e.hurtMarked = true;
        }
        level.playSound(null, player.blockPosition(), ModSounds.SOUL_AEGIS_CAST.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                new ModNetwork.VoidSoulFxPacket(1, player.getId(),
                        player.getX(), player.getY(), player.getZ(), 0, 0, 0, false, 0.0F));
        syncHud(player);
    }

    // ------------------------------------------------------------ 逆命涅槃

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // 以战养战：回充中的裂界步冷却减半
        var pd = player.getPersistentData();
        if (com.goetyarcana.event.VoidArmorEvents.isFullSet(player)
                && pd.getInt(RIFT_CHARGES) < 2 && pd.getLong(RIFT_READY) > 0L) {
            pd.putLong(RIFT_READY, pd.getLong(RIFT_READY)
                    - Math.max(1L, pd.getLong(RIFT_TOTAL) / 2L));
            syncHud(player);
        }
        if (!SoulArmor.hasSoulForm(player)) {
            return;
        }
        var data = player.getPersistentData();
        long now = player.level().getGameTime();
        if (now < data.getLong(REBIRTH_CD)) {
            return;
        }
        int kills = data.getInt(REBIRTH_KILLS) + 1;
        data.putInt(REBIRTH_KILLS, kills);
        if (kills >= 3 || event.getEntity().getMaxHealth() >= 60.0F) {
            triggerRebirth(player);
        }
    }

    public static void triggerRebirth(ServerPlayer player) {
        var data = player.getPersistentData();
        player.removeEffect(ModEffects.SOUL_FORM.get());
        player.setHealth(4.0F);
        data.putInt(REBIRTH_KILLS, 0);
        data.putLong(REBIRTH_CD, player.level().getGameTime() + 3600L);
        data.remove("goetyarcana.soul_dissolve_until");
        player.displayClientMessage(Component.translatable(
                "message.goetyarcana.soul_form.rebirth"), true);
        ((ServerLevel) player.level()).playSound(null, player.blockPosition(),
                ModSounds.SOUL_PHOENIX_CRY.get(), SoundSource.PLAYERS, 1.2F, 0.9F);
        ModNetwork.sendVoidSoulFx((ServerLevel) player.level(),
                player.getX(), player.getY(), player.getZ(),
                new ModNetwork.VoidSoulFxPacket(7, player.getId(),
                        player.getX(), player.getY(), player.getZ(), 0, 0, 0, false, 0.0F));
    }

    // ------------------------------------------------------------ 光翼悬停 / 俯冲

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        boolean voidSet = com.goetyarcana.event.VoidArmorEvents.isFullSet(player);
        boolean soulSet = SoulArmor.isFullSet(player);
        if (!voidSet && !soulSet) {
            return;
        }
        var data = player.getPersistentData();
        long now = player.level().getGameTime();
        ServerLevel level = (ServerLevel) player.level();

        if (now % 20L == 0L) {
            syncHud(player);
        }
        tickVoidPhase(player, now);
        // 裂界步充能（虚空套）
        if (voidSet) {
            if (data.getInt(RIFT_CHARGES) == 0 && data.getLong(RIFT_READY) == 0L) {
                data.putInt(RIFT_CHARGES, 2);
            }
            if (data.getInt(RIFT_CHARGES) < 2 && now >= data.getLong(RIFT_READY)) {
                data.putInt(RIFT_CHARGES, data.getInt(RIFT_CHARGES) + 1);
                if (data.getInt(RIFT_CHARGES) < 2) {
                    long total = data.getLong(RIFT_TOTAL) > 0 ? data.getLong(RIFT_TOTAL) : 100L;
                    data.putLong(RIFT_READY, now + total);
                } else {
                    data.putLong(RIFT_READY, 0L);
                }
                syncHud(player);
            }
        }

        if (!soulSet) {
            return;
        }

        if (player.isFallFlying() && player.isShiftKeyDown()) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x * 0.84D, -0.03D, v.z * 0.84D);
            player.hurtMarked = true;
        }

        boolean charging = player.isFallFlying() && !player.isShiftKeyDown()
                && player.getXRot() > 32.0F && player.getDeltaMovement().lengthSqr() > 0.42D;
        int ticks = data.getInt(DIVE_TICKS);
        if (charging) {
            if (ticks == 0) {
                level.playSound(null, player.blockPosition(), ModSounds.SOUL_DIVE_WHOOSH.get(),
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            ticks++;
            data.putInt(DIVE_TICKS, ticks);
            data.putLong(DIVE_IMMUNE, now + 10L);
            if (ticks % 3 == 0) {
                ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                        new ModNetwork.VoidSoulFxPacket(3, player.getId(),
                                player.getX(), player.getY(), player.getZ(),
                                0, 0, 0, true, Math.min(1.0F, ticks / 8.0F)));
            }
            if (ticks >= 8 && now >= data.getLong(DIVE_READY)) {
                boolean hitEntity = !level.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(1.25D),
                        e -> e != player && e.isAlive() && !player.isAlliedTo(e)).isEmpty();
                if (hitEntity || player.onGround()) {
                    diveImpact(player, level, now);
                    data.putInt(DIVE_TICKS, 0);
                }
            }
        } else if (ticks > 0) {
            if (data.getInt(DIVE_TICKS) >= 8 && now >= data.getLong(DIVE_READY)
                    && player.onGround() && !player.isShiftKeyDown()) {
                diveImpact(player, level, now);
            }
            data.putInt(DIVE_TICKS, 0);
            ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                    new ModNetwork.VoidSoulFxPacket(3, player.getId(),
                            player.getX(), player.getY(), player.getZ(),
                            0, 0, 0, false, 0.0F));
        }
    }

    private static void diveImpact(ServerPlayer player, ServerLevel level, long now) {
        double speed = Math.sqrt(player.getDeltaMovement().lengthSqr());
        float damage = (float) net.minecraft.util.Mth.clamp(8.0D + speed * 9.5D, 8.0D, 22.0D);
        float radius = (float) net.minecraft.util.Mth.clamp(4.5D + speed * 1.1D, 4.5D, 6.5D);
        player.getPersistentData().putLong(DIVE_READY, now + 60L);
        player.getPersistentData().putLong(DIVE_IMMUNE, now + 10L);
        float dealt = 0.0F;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e.isAlive() && !player.isAlliedTo(e) && !(e instanceof Player)
                        && !(e instanceof net.minecraft.world.entity.TamableAnimal)
                        && !(e instanceof net.minecraft.world.entity.npc.Villager))) {
            e.hurt(ModDamageTypes.source(level, ModDamageTypes.SOUL, player, player), damage);
            dealt += damage;
        }
        if (dealt > 0.0F) {
            SoulArmor.addSoul(player, Math.round(dealt * 3.5F));
        }
        level.playSound(null, player.blockPosition(), ModSounds.SOUL_DIVE_IMPACT.get(),
                SoundSource.PLAYERS, 1.2F, 1.0F);
        ModNetwork.sendVoidSoulFx(level, player.getX(), player.getY(), player.getZ(),
                new ModNetwork.VoidSoulFxPacket(4, player.getId(),
                        player.getX(), player.getY(), player.getZ(), 0, 0, 0, true, radius));
        syncHud(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVoidPhaseHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        long now = player.level().getGameTime();
        var data = player.getPersistentData();
        if (data.getLong("goetyarcana.soul_dissolve_until") > now) {
            return;
        }
        if (data.getLong(VOID_PHASE_UNTIL) > now) {
            event.setCanceled(true);
            return;
        }
        if (data.getLong(DASH_IMMUNE) > now || data.getLong(DIVE_IMMUNE) > now) {
            event.setCanceled(true);
            ModNetwork.sendVoidSoulFx((ServerLevel) player.level(),
                    player.getX(), player.getY(), player.getZ(),
                    new ModNetwork.VoidSoulFxPacket(9, player.getId(),
                            player.getX(), player.getY() + 1.0D, player.getZ(),
                            0, 0, 0, false, 0.0F));
        }
    }

    /** 虚空状态中主动出手立刻解除。 */
    @SubscribeEvent
    public static void onDealDamageBreakPhase(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer sp
                && !sp.level().isClientSide()
                && sp.getPersistentData().getLong(VOID_PHASE_UNTIL) > sp.level().getGameTime()) {
            exitVoidPhase(sp, sp.level().getGameTime());
        }
    }

    // ------------------------------------------------------------ 摔落 / 撞墙

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFallHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || !SoulArmor.isFullSet(player)) {
            return;
        }
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL)) {
            if (event.getAmount() < player.getHealth()) {
                event.setCanceled(true);
            } else {
                event.setAmount(event.getAmount() * 0.15F);
            }
        } else if ("flyIntoWall".equals(event.getSource().getMsgId())) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------ HUD

    public static void syncHud(ServerPlayer player) {
        var data = player.getPersistentData();
        long now = player.level().getGameTime();
        if (com.goetyarcana.event.VoidArmorEvents.isFullSet(player)) {
            int charges = data.getInt(RIFT_CHARGES);
            long ready = data.getLong(RIFT_READY);
            long total = Math.max(1L, data.getLong(RIFT_TOTAL) > 0 ? data.getLong(RIFT_TOTAL) : 100L);
            int remaining = charges >= 2 ? 0 : (int) Math.max(0L, ready - now);
            ModNetwork.sendArmorSubSkillHud(player, charges, 2, remaining, (int) total);
        } else {
            boolean air = player.isFallFlying();
            long ready = air ? data.getLong(DASH_READY) : data.getLong(AEGIS_READY);
            int total = air ? 50 : 240;
            int remaining = (int) Math.max(0L, ready - now);
            ModNetwork.sendArmorSubSkillHud(player, remaining > 0 ? 0 : 1, 1, remaining, total);
        }
    }
}
