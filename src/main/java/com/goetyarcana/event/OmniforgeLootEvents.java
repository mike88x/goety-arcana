package com.goetyarcana.event;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.api.magic.IChargingSpell;
import com.Polarice3.Goety.common.events.spell.*;
import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.arena.OmniforgeConfig;
import com.goetyarcana.combat.OmniforgeGear;
import com.goetyarcana.entity.*;
import com.goetyarcana.network.*;
import com.goetyarcana.registry.*;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import com.goetyarcana.spell.FinalEdictSpell;
import net.minecraft.world.entity.item.PrimedTnt;
import com.Polarice3.Goety.api.magic.ISpell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;
import static com.goetyarcana.network.OmniforgeLootPacket.*;

@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class OmniforgeLootEvents {
    private static final String ACTIVE = "goetyarcana.robe_active", MASK = "goetyarcana.robe_echo_mask";
    private static final String LAST = "goetyarcana.last_spell_type", UNTIL = "goetyarcana.last_spell_until";
    private static final String ENV_UNTIL = "goetyarcana.charm_env_until", BARRIER = "goetyarcana.robe_lethal_guard";
    private static final String READY = "goetyarcana.robe_ready";
    private static final String DEFY = "goetyarcana.usurper_defy_cd";
    private static final String FLIGHT = "goetyarcana.usurper_flight";
    private static final String CORONATION_IFRAME = "goetyarcana.coronation_iframe_until";
    private static final ThreadLocal<Boolean> HALVING_GUARD = ThreadLocal.withInitial(() -> false);
    private static final Set<String> BOSSES = Set.of("apostle","vizier","minister","crone","redstone_monstrosity","ender_keeper");
    private static final Map<ServerPlayer, Pending> PENDING = new WeakHashMap<>();
    private record StrikeSpec(ServerPlayer player, float ratio, boolean ignoreIframes, boolean focus) {}
    private record PendingStrike(StrikeSpec spec, DamageSource source, float rawAmount, long gameTime) {}
    private static final Map<LivingEntity, PendingStrike> PENDING_STRIKES = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> LAST_CAP_FIX = new WeakHashMap<>();

    // A fresh source per focus hit isolates simultaneous law bolts on the same target.
    public abstract static class FocusDamage extends DamageSource {
        private float castAmount;
        private float afterHurt = Float.POSITIVE_INFINITY;
        private float beforeHp;
        private float loss;

        protected FocusDamage(net.minecraft.core.Holder<net.minecraft.world.damagesource.DamageType> type, ServerPlayer p) {
            super(type, p, p);
        }

        public final boolean hit(LivingEntity target, float amount) {
            castAmount = amount;
            boolean accepted = target.hurt(this, amount);
            if (accepted) loss = Math.max(0F, beforeHp - target.getHealth());
            return accepted;
        }
    }

    public static boolean boss(Entity e) {
        if (e == null) return false;
        if (e instanceof OmniforgeRevenantEntity || e instanceof RimecasterLichEntity || e instanceof ShriekAmalgamEntity
                || e instanceof SoulBulwarkEntity || e instanceof SoulCantorEntity || e.getType().is(Tags.EntityTypes.BOSSES))
            return true;
        var id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id != null && "goety".equals(id.getNamespace()) && BOSSES.contains(id.getPath());
    }

    private static boolean pacified(Mob mob, LivingEntity target) {
        return target instanceof ServerPlayer p && !boss(mob) && OmniforgeGear.coronationRobe(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void coronationTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && pacified(mob, event.getNewTarget())) {
            event.setNewTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void coronationAggro(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (pacified(mob, mob.getTarget())) mob.setTarget(null);
        if (pacified(mob, mob.getLastHurtByMob())) mob.setLastHurtByMob(null);
        var memory = net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET;
        if (mob.getBrain().hasMemoryValue(memory) && pacified(mob, mob.getBrain().getMemory(memory).orElse(null)))
            mob.getBrain().eraseMemory(memory);
        if (mob instanceof NeutralMob angry && angry.getPersistentAngerTarget() != null
                && pacified(mob, level.getPlayerByUUID(angry.getPersistentAngerTarget())))
            angry.stopBeingAngry();
    }

    // Contact attacks (e.g. slimes) and already airborne shots can outlive an AI target.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void coronationContact(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() instanceof Mob mob
                && pacified(mob, p)) event.setCanceled(true);
    }

    public static boolean isBossAttacker(DamageSource source) {
        return boss(source.getEntity()) || boss(source.getDirectEntity())
                || source.getDirectEntity() instanceof Projectile shot && boss(shot.getOwner());
    }

    public static List<LivingEntity> enemies(ServerPlayer p, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(radius),
                e -> e.isAlive() && e != p && (e instanceof Enemy || boss(e) || e instanceof Mob m && m.getTarget() == p)
                        && e.distanceToSqr(p) <= radius*radius && !e.isAlliedTo(p) && !p.isAlliedTo(e)
                        && !(e instanceof OwnableEntity own && p.getUUID().equals(own.getOwnerUUID())));
    }

    public static boolean guarded(ServerPlayer p) {
        return p.getPersistentData().getLong(BARRIER) > p.level().getGameTime();
    }

    public static boolean protect(ServerPlayer p, DamageSource source) {
        if (fatal(p)) return false;
        if (guarded(p)) return isBossAttacker(source);
        var data = p.getPersistentData();
        long now = p.level().getGameTime();
        if (!isBossAttacker(source) || data.getLong(READY) > now || !OmniforgeGear.robe(p)) return false;
        data.putLong(READY, now + OmniforgeConfig.ROBE_BOSS_LETHAL_COOLDOWN_TICKS.get());
        data.putLong(BARRIER, now+20);
        send(p,SHIELD,0,false);
        p.level().playSound(null,p.blockPosition(),ModSounds.OMNIFORGE_RESONANCE_CLAIM.get(),p.getSoundSource(),1,1.3F);
        return true;
    }

    static boolean isUnbindFatal(ServerPlayer p) {
        return fatal(p);
    }

    private static boolean resistErase(ServerPlayer p) {
        return OmniforgeGear.usurper(p) && !isUnbindFatal(p)
                && OmniforgeConfig.USURPER_RESIST_KILL_COMMAND.get();
    }

    private static void defyKill(ServerPlayer p) {
        var data = p.getPersistentData();
        long now = p.level().getGameTime();
        if (data.getLong(DEFY) > now) return;
        data.putLong(DEFY, now + 20L);
        send(p, SHIELD, 0, false);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "omniforge.goetyarcana.usurper.defy_kill"), true);
    }

    private static void holdTheLine(ServerPlayer p) {
        p.getPersistentData().putLong(BARRIER, p.level().getGameTime() + 20L);
        defyKill(p);
    }

    private static void rescueVoid(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos target = p.getRespawnPosition();
        if (target == null || !p.getRespawnDimension().equals(level.dimension())
                || !level.getWorldBorder().isWithinBounds(target)) target = level.getSharedSpawnPos();
        BlockPos safe = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target);
        if (!level.getWorldBorder().isWithinBounds(safe))
            safe = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level.getSharedSpawnPos());
        p.teleportTo(level, safe.getX() + 0.5D, safe.getY(), safe.getZ() + 0.5D, p.getYRot(), p.getXRot());
        p.setDeltaMovement(0.0D, 0.0D, 0.0D);
    }

    private static boolean environmental(DamageSource source) {
        return source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FREEZING)
                || source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_LIGHTNING)
                || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.STARVE) || source.is(DamageTypes.FALL)
                || source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.LIGHTNING_BOLT)
                || source.is(DamageTypes.FALLING_BLOCK) || source.is(DamageTypes.FALLING_ANVIL)
                || source.is(DamageTypes.FALLING_STALACTITE) || source.is(DamageTypes.STALAGMITE);
    }

    private static void syncFlight(ServerPlayer p, boolean seal, boolean forceSync) {
        var data = p.getPersistentData();
        boolean owned = data.getBoolean(FLIGHT);
        var abilities = p.getAbilities();
        if (seal) {
            if (!p.isCreative() && !p.isSpectator()) {
                boolean changed = !abilities.mayfly;
                if (changed) {
                    abilities.mayfly = true;
                    data.putBoolean(FLIGHT, true);
                }
                if (changed || forceSync) {
                    p.onUpdateAbilities();
                }
            }
        } else if (owned) {
            data.remove(FLIGHT);
            if (!p.isCreative() && !p.isSpectator()) {
                abilities.mayfly = false;
                abilities.flying = false;
                p.onUpdateAbilities();
            }
        }
    }

    private static boolean channeling(ServerPlayer p) {
        if (com.goetyarcana.staff.StaffCast.channeling(p)) return true;
        return p.isUsingItem() && !com.goetyarcana.staff.OmniforgeStaff.chained(p.getUseItem())
                && p.getUseItem().getItem() instanceof IWand && !IWand.getFocus(p.getUseItem()).isEmpty();
    }

    private static boolean protectedCast(ServerPlayer p, DamageSource source) {
        return !fatal(p) && !source.is(DamageTypes.GENERIC_KILL) && channeling(p) && OmniforgeGear.coronationRobe(p);
    }

    private static boolean coronationIframe(ServerPlayer p, DamageSource source) {
        return !fatal(p) && !source.is(DamageTypes.GENERIC_KILL)
                && OmniforgeGear.coronationRobe(p)
                && p.getPersistentData().getLong(CORONATION_IFRAME) > p.level().getGameTime();
    }

    private static ServerPlayer resolveUsurperAttacker(DamageSource source, LivingEntity target) {
        if (HALVING_GUARD.get() || target == null || !target.isAlive()) return null;
        Entity atk = source.getEntity();
        if (!(atk instanceof ServerPlayer) && source.getDirectEntity() instanceof Projectile shot) {
            atk = shot.getOwner();
        }
        if (!(atk instanceof ServerPlayer p) || p == target || !OmniforgeGear.usurper(p)) return null;
        if (target.isAlliedTo(p) || p.isAlliedTo(target)
                || target instanceof OwnableEntity own && p.getUUID().equals(own.getOwnerUUID())) return null;
        if (target instanceof OmniforgeRevenantEntity && !OmniforgeConfig.USURPER_BYPASS_OMNIFORGE_CAP.get()) {
            return null;
        }
        return p;
    }

    public static boolean wardAttack(ServerPlayer p, DamageSource source) {
        if (!protectedCast(p,source)) return false;
        if (HALVING_GUARD.get()) return true;
        Entity attacker = source.getEntity();
        if (source.getDirectEntity() instanceof Projectile shot && shot.getOwner() != null) attacker=shot.getOwner();
        if (attacker instanceof LivingEntity mob && mob.isAlive() && !FinalEdictSpell.friendly(p,mob)) {
            var away = mob.position().subtract(p.position()).multiply(1,0,1).normalize().scale(1.2);
            mob.setDeltaMovement(away.x,Math.max(.35,mob.getDeltaMovement().y),away.z);
            mob.hurtMarked=true;
            send(p,PULSE,0,false);
            if (!(mob instanceof Player || mob instanceof OmniforgeRevenantEntity)
                    && p.getRandom().nextDouble()<OmniforgeConfig.CORONATION_BANISH_CHANCE.get()
                    && exile(p,mob,false)) return true;
            float amount = mob.getMaxHealth() * OmniforgeConfig.CORONATION_RETALIATE_RATIO.get().floatValue();
            if (amount>0) trueHit(p,mob,amount);
        }
        return true;
    }

    private static void retainers(ServerPlayer p) {
        var level = p.serverLevel();
        if ((p.tickCount & 1)==0) {
            double r = OmniforgeConfig.CORONATION_INTERCEPT_RADIUS.get();
            for (var hazard : level.getEntities(p,p.getBoundingBox().inflate(r),
                    e -> (e instanceof Projectile || e instanceof PrimedTnt) && e.distanceToSqr(p)<=r*r)) {
                Entity owner = hazard instanceof Projectile shot ? shot.getOwner() : ((PrimedTnt)hazard).getOwner();
                if (owner != null && FinalEdictSpell.friendly(p,owner)) continue;
                if (owner instanceof OmniforgeRevenantEntity boss) boss.intercepted(p);
                hazard.discard();
                String key = "goetyarcana.retainer_fx_at";
                if (p.getPersistentData().getLong(key)>level.getGameTime()) continue;
                p.getPersistentData().putLong(key,level.getGameTime()+6);
                visual(p,RETAINER,p.getEyePosition().lerp(hazard.position(),.5),p.getRandom().nextInt(11),hazard.position(),true);
                level.playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,p.getSoundSource(),.32F,1.4F);
            }
        }
        if (p.tickCount % OmniforgeConfig.CORONATION_PHANTOM_INTERVAL_TICKS.get()!=0) return;
        enemies(p,14).stream().min(Comparator.comparingDouble(e -> p.distanceToSqr(e))).ifPresent(target -> {
            int law = p.getRandom().nextInt(11);
            double angle = Math.toRadians(p.getYRot());
            double side = p.getRandom().nextBoolean() ? 1.8 : -1.8;
            var pos = p.position().add(Math.cos(angle)*side,1.2,Math.sin(angle)*side);
            visual(p,RETAINER,pos,law,target.getBoundingBox().getCenter(),false);
            FinalEdictSpell.hit(p,target,law,false);
        });
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attack(LivingAttackEvent e) {
        LivingEntity target = e.getEntity();
        if (target instanceof ServerPlayer caster) {
            if (coronationIframe(caster, e.getSource())) {
                e.setCanceled(true);
                return;
            }
            if (wardAttack(caster, e.getSource())) {
                e.setCanceled(true);
                return;
            }
        }
        var offense = resolveStrikeSpec(e.getSource(), target);
        if (offense != null && !target.isInvulnerable()) {
            if (offense.ignoreIframes()) target.invulnerableTime = 0;
            if (target instanceof OmniforgeRevenantEntity boss && OmniforgeGear.usurper(offense.player()))
                boss.clearHardInvulnerability();
        }
        if (!(target instanceof ServerPlayer p) || !OmniforgeGear.usurper(p) || isUnbindFatal(p)) return;
        var source = e.getSource();
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            e.setCanceled(true);
            rescueVoid(p);
            return;
        }
        if (environmental(source)) {
            e.setCanceled(true);
            return;
        }
        if (!OmniforgeConfig.USURPER_RESIST_KILL_COMMAND.get()) return;
        float amount = e.getAmount();
        if (!(source.is(DamageTypes.GENERIC_KILL) || Float.isNaN(amount)
                || Float.isInfinite(amount) || amount >= 100000.0F)) return;
        e.setCanceled(true);
        defyKill(p);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void death(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || fatal(p)) return;
        if (OmniforgeVerdict.locked(p)) {
            // The final blow belongs to the verdict, even if a different attack arrives during the animation.
            p.setHealth(1);
            e.setCanceled(true);
            return;
        }
        if (protectedCast(p,e.getSource())) {
            e.setCanceled(true);
            p.setHealth(Math.max(1,p.getHealth()));
            return;
        }
        if (resistErase(p)) {
            e.setCanceled(true);
            p.deathTime = 0;
            p.setHealth(Math.max(1.0F, p.getMaxHealth() * 0.35F));
            holdTheLine(p);
            return;
        }
        if (isBossAttacker(e.getSource()) && protect(p, e.getSource())) {
            e.setCanceled(true);
            p.setHealth(Math.max(1, p.getHealth()));
        }
    }

    public static float reduce(ServerPlayer p, float amount) {
        if (fatal(p)) return amount;
        boolean seal = OmniforgeGear.usurper(p);
        if (!seal && !OmniforgeGear.charm(p)) return amount;
        if (Float.isNaN(amount) || Float.isInfinite(amount)) amount = 0.0F;
        var reduction = seal ? OmniforgeConfig.USURPER_DAMAGE_REDUCTION : OmniforgeConfig.CHARM_DAMAGE_REDUCTION;
        float reduced = amount * (1 - reduction.get().floatValue());
        var maxHitRatio = seal ? OmniforgeConfig.USURPER_MAX_HIT_RATIO : OmniforgeConfig.CHARM_MAX_HIT_RATIO;
        return Math.min(reduced, p.getMaxHealth() * maxHitRatio.get().floatValue());
    }

    // Must resolve before armor absorbs soul shields or void-set reductions burn the raw hit.
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void hurtSeal(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (fatal(p)) return;
        var source = e.getSource();
        if (coronationIframe(p, source)) {
            e.setCanceled(true);
            return;
        }
        if (wardAttack(p,source)) {
            e.setCanceled(true);
            return;
        }
        if (OmniforgeGear.usurper(p) && environmental(source)) {
            e.setCanceled(true);
            return;
        }
        boolean erase = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD);
        if (erase && !resistErase(p)) return;
        if (guarded(p)) {
            e.setCanceled(true);
            return;
        }
        float amount = e.getAmount();
        if (Float.isNaN(amount) || Float.isInfinite(amount)) amount = 0.0F;
        e.setAmount(reduce(p, amount));
    }

    // Lethal-hit fallback stays last, after armor and enchantment mitigation have settled.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void hurtFallback(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isCanceled() || fatal(p)) return;
        var source = e.getSource();
        boolean erase = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD);
        if (erase && !resistErase(p)) return;
        float amount = e.getAmount();
        if (Float.isNaN(amount) || Float.isInfinite(amount) || amount <= 0.0F) return;
        if (amount < p.getHealth() + p.getAbsorptionAmount()) return;
        if (erase) {
            e.setCanceled(true);
            defyKill(p);
        } else if (protect(p, source)) {
            e.setCanceled(true);
        }
    }

    static float capDeficit(float raw, float actual, float ratio) {
        return actual > 0F && raw > actual ? (raw - actual) * ratio : 0F;
    }

    private static StrikeSpec resolveStrikeSpec(DamageSource source, LivingEntity target) {
        if (HALVING_GUARD.get() || target instanceof Player || !target.isAlive() || target.level().isClientSide
                || target instanceof OmniforgeRevenantEntity && !OmniforgeConfig.USURPER_BYPASS_OMNIFORGE_CAP.get())
            return null;
        if (source.getEntity() instanceof ServerPlayer p && !FinalEdictSpell.friendly(p, target)) {
            if (source instanceof FinalEdictSpell.LawDamage law && law.ultimate)
                return new StrikeSpec(p, OmniforgeConfig.FINAL_EDICT_CAP_BYPASS_RATIO.get().floatValue(), true, true);
            if (source instanceof OmniforgeEdictSpell.EdictDamage)
                return new StrikeSpec(p, OmniforgeConfig.EDICT_CAP_BYPASS_RATIO.get().floatValue(), false, true);
        }
        var p = resolveUsurperAttacker(source, target);
        return p == null ? null : new StrikeSpec(p, OmniforgeConfig.USURPER_IGNORE_DAMAGE_CAP.get() ? 1F : 0F,
                OmniforgeConfig.USURPER_IGNORE_TARGET_IFRAMES.get(), false);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void recordCapStrike(LivingHurtEvent e) {
        var target = e.getEntity();
        if (target.level().isClientSide || HALVING_GUARD.get()) return;
        PENDING_STRIKES.remove(target);
        var spec = resolveStrikeSpec(e.getSource(), target);
        if (spec == null) return;
        // Keep the actual cast amount separate from the low-health execution's synthetic mixed value.
        float raw = e.getSource() instanceof FocusDamage focus ? focus.castAmount : e.getAmount();
        if (raw > 0F && Float.isFinite(raw))
            PENDING_STRIKES.put(target, new PendingStrike(spec, e.getSource(), raw, target.level().getGameTime()));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void raiseHurtCap(LivingHurtEvent e) {
        if (e.getEntity().level().isClientSide) return;
        var strike = PENDING_STRIKES.get(e.getEntity());
        if (strike == null || strike.source() != e.getSource()
                || strike.gameTime() != e.getEntity().level().getGameTime()) return;
        if (strike.spec().focus()) {
            ((FocusDamage) strike.source()).afterHurt = e.getAmount();
            return;
        }
        if (strike.spec().ratio() == 0) return;
        if (e.getAmount() > 0F && e.getAmount() < strike.rawAmount()) e.setAmount(strike.rawAmount());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void settleCapStrike(LivingDamageEvent e) {
        var target = e.getEntity();
        if (target.level().isClientSide || HALVING_GUARD.get()) return;
        var strike = PENDING_STRIKES.get(target);
        var source = e.getSource();
        if (strike == null || strike.source() != source) return;
        PENDING_STRIKES.remove(target);
        if (strike.gameTime() != target.level().getGameTime() || e.isCanceled()
                || !(e.getAmount() > 0F) || target.isInvulnerable()) return;
        var spec = strike.spec();
        var p = spec.player();
        float intended = strike.rawAmount();
        if (!spec.focus() && spec.ratio() > 0 && !(target instanceof OmniforgeRevenantEntity)) {
            intended = Math.max(intended, e.getAmount());
            e.setAmount(intended);
        }
        final float raw = intended;
        float before = target.getHealth();
        if (source instanceof FocusDamage focus) focus.beforeHp = before;
        p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount(), () -> {
            if (e.isCanceled() || !(e.getAmount() > 0F) || !target.isAlive() || target.isRemoved()
                    || target.isInvulnerable() || target.isInvulnerableTo(source)) return;
            float actual = source instanceof FocusDamage focus ? focus.loss : before - target.getHealth();
            if (!(actual > 0F)) return;
            if (spec.ignoreIframes()) target.invulnerableTime = 0;
            // Never write through the Revenant's phase floor, even with its event bypass enabled.
            if (target instanceof OmniforgeRevenantEntity) return;
            float deficit = capDeficit(raw, actual, spec.ratio());
            if (!(deficit > 0.01F) || !Float.isFinite(deficit)) return;
            if (!spec.focus()) {
                long now = p.server.getTickCount();
                if (LAST_CAP_FIX.getOrDefault(target, Long.MIN_VALUE) == now) return;
                LAST_CAP_FIX.put(target, now);
            }
            HALVING_GUARD.set(true);
            try {
                target.setLastHurtByPlayer(p);
                target.setHealth(Math.max(0F, target.getHealth() - deficit));
                if (target.getHealth() <= 0F && !target.isRemoved()) target.die(source);
            } finally {
                HALVING_GUARD.remove();
            }
        }));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void coronationHurtFrame(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isCanceled() || e.getAmount() <= 0.0F
                || fatal(p) || !OmniforgeGear.coronationRobe(p)) return;
        int ticks = OmniforgeConfig.CORONATION_HURT_IFRAME_TICKS.get();
        if (ticks > 0) {
            p.invulnerableTime = Math.max(p.invulnerableTime, ticks);
            p.getPersistentData().putLong(CORONATION_IFRAME, p.level().getGameTime() + ticks);
        }
    }

    private static final String FATAL = "goetyarcana.usurper_unbind_fatal";
    private static final String NEXT_REFLECT = "goetyarcana.usurper_reflect_ready";

    static boolean fatal(LivingEntity p) {
        return p.getPersistentData().getBoolean(OmniforgeVerdict.FATAL) || p.getPersistentData().getLong(FATAL) > p.level().getGameTime();
    }

    public static void unbind(ServerPlayer p) {
        if (!p.isAlive() || p.isRemoved() || p.isCreative() || p.isSpectator() || p.isChangingDimension() || fatal(p)) return;
        p.getPersistentData().putLong(FATAL, p.level().getGameTime() + 4);
        try {
            p.setAbsorptionAmount(0);
            p.setHealth(0);
            p.die(ModDamageTypes.source(p.serverLevel(), ModDamageTypes.SOVEREIGN_TRUE, p, p));
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("omniforge.goetyarcana.usurper.unbind_death")
                    .withStyle(net.minecraft.ChatFormatting.DARK_RED));
        } finally {
            p.getPersistentData().remove(FATAL);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true)
    public static void enforcePrice(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && fatal(p)) {
            p.setHealth(0);
            e.setCanceled(false);
        }
    }

    private static void backlash(ServerPlayer p, Entity source) {
        if (HALVING_GUARD.get()) return;
        if (source instanceof Projectile shot) source = shot.getOwner();
        if (source == null && p.tickCount - p.getLastHurtByMobTimestamp() <= 20
                && p.getLastHurtByMob() instanceof Mob mob) source = mob;
        if (!(source instanceof LivingEntity attacker) || attacker == p || !attacker.isAlive()
                || attacker.level() != p.level() || attacker.isAlliedTo(p) || p.isAlliedTo(attacker)) return;
        long now = p.level().getGameTime();
        if (attacker.getPersistentData().getLong(NEXT_REFLECT) > now) return;
        float raw = attacker.getMaxHealth() * OmniforgeConfig.USURPER_DEBUFF_REFLECT_RATIO.get().floatValue();
        float cap = OmniforgeConfig.USURPER_DEBUFF_REFLECT_CAP.get().floatValue();
        float damage = cap > 0.0F ? Math.min(raw, cap) : raw;
        if (damage <= 0) return;
        attacker.getPersistentData().putLong(NEXT_REFLECT, now + 10);
        trueHit(p, attacker, damage);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void applicable(MobEffectEvent.Applicable e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var cat = e.getEffectInstance().getEffect().getCategory();
        if (cat == MobEffectCategory.NEUTRAL) return;
        if (OmniforgeGear.usurper(p)) {
            if (cat == MobEffectCategory.HARMFUL) {
                e.setResult(Event.Result.DENY);
                // Applicable has no source and DENY prevents Added from firing.
                backlash(p, null);
            }
        } else if (OmniforgeGear.charm(p)) e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void added(MobEffectEvent.Added e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getEffectInstance().getEffect().getCategory() == MobEffectCategory.HARMFUL
                && OmniforgeGear.usurper(p)) {
            p.removeEffect(e.getEffectInstance().getEffect());
            backlash(p, e.getEffectSource());
        }
    }

    private static boolean trueHit(ServerPlayer p, LivingEntity target, float extra) {
        int previous = target.invulnerableTime;
        HALVING_GUARD.set(true);
        try {
            target.invulnerableTime = 0;
            return target.hurt(new HalvingDamage(p), extra);
        } finally {
            target.invulnerableTime = previous;
            HALVING_GUARD.remove();
        }
    }

    private static class BanishLoot {
        // LivingEntity.dropAllDeathLoot includes Forge drop events, equipment and XP.
        static final java.lang.reflect.Method DROP = net.minecraftforge.fml.util.ObfuscationReflectionHelper
                .findMethod(LivingEntity.class, "m_6668_", DamageSource.class);
    }

    private static void banishTarget(ServerPlayer p, LivingEntity target, LivingDamageEvent e) {
        double chance = (boss(target) ? OmniforgeConfig.USURPER_BANISH_BOSS_CHANCE : OmniforgeConfig.USURPER_BANISH_CHANCE).get();
        if (p.getRandom().nextDouble() < chance && exile(p,target,false)) e.setAmount(0);
    }

    public static boolean exile(ServerPlayer p, LivingEntity target, boolean erase) {
        if (HALVING_GUARD.get() || !target.isAlive() || target instanceof Player || target instanceof OmniforgeRevenantEntity
                || erase && boss(target) || FinalEdictSpell.friendly(p,target)
                || !(target.level() instanceof ServerLevel level)) return false;
        HALVING_GUARD.set(true);
        try {
            var source = ModDamageTypes.source(level, ModDamageTypes.SOVEREIGN_TRUE, p, p);
            target.setLastHurtByPlayer(p);
            BanishLoot.DROP.invoke(target, source);
            if (erase) visual(p,ERASE,target.position(),0,target.position(),false);
            else banish(p,target);
            level.playSound(null, target.blockPosition(), ModSounds.OMNIFORGE_IMPACT_ARCANE.get(), p.getSoundSource(), .7F, .6F);
            target.discard();
            return true;
        } catch (ReflectiveOperationException ex) {
            target.captureDrops(null);
            com.mojang.logging.LogUtils.getLogger().warn("Could not drop banishment loot for {}", target, ex);
            return false;
        } finally {
            HALVING_GUARD.remove();
        }
    }

    // Scope resistance bypass to this hit. Edict shares the same registry key.
    private static final class HalvingDamage extends DamageSource {
        HalvingDamage(ServerPlayer p) {
            super(ModDamageTypes.source(p.serverLevel(), ModDamageTypes.SOVEREIGN_TRUE, p, p).typeHolder(), p, p);
        }

        @Override public boolean is(TagKey<DamageType> tag) {
            return tag == DamageTypeTags.BYPASSES_ARMOR || tag == DamageTypeTags.BYPASSES_RESISTANCE
                    || tag == DamageTypeTags.BYPASSES_ENCHANTMENTS || super.is(tag);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void halve(LivingDamageEvent e) {
        var target = e.getEntity();
        if (HALVING_GUARD.get() || e.getAmount() <= 0 || !target.isAlive()
                || target instanceof OmniforgeRevenantEntity) return;
        var attacker = e.getSource().getEntity();
        if (!(attacker instanceof ServerPlayer) && e.getSource().getDirectEntity() instanceof Projectile shot)
            attacker = shot.getOwner();
        if (!(attacker instanceof ServerPlayer p) || target == p || target.isAlliedTo(p) || p.isAlliedTo(target)
                || target instanceof OwnableEntity own && p.getUUID().equals(own.getOwnerUUID())) return;
        if (OmniforgeGear.usurper(p)) {
            if (!(target instanceof Player)) banishTarget(p, target, e);
            return;
        }
        if (!OmniforgeGear.charm(p) || p.getRandom().nextDouble() >= OmniforgeConfig.CHARM_HALVE_CHANCE.get()) return;
        float extra = target.getHealth() * .5F;
        if (extra <= 0 || !trueHit(p, target, extra)) return;
        var level = p.serverLevel();
        var center = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 8, .25, .35, .25, .06);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, center.x, center.y, center.z, 12, .35, .4, .35, .1);
        level.playSound(null, target.blockPosition(), ModSounds.OMNIFORGE_IMPACT_ARCANE.get(), p.getSoundSource(), .7F, 1.45F);
    }

    private static boolean matchesEnvironment(Player p, SpellType type) {
        var level = p.level();
        var pos = p.blockPosition();
        var biome = level.getBiome(pos);
        return switch (type) {
            case NETHER -> level.dimension() == Level.NETHER || level.dimensionType().ultraWarm()
                    || biome.value().getBaseTemperature() >= 1.5F || p.isOnFire();
            case FROST -> biome.value().coldEnoughToSnow(pos) || biome.value().getBaseTemperature() <= .15F
                    || p.isInPowderSnow || level.getBlockState(pos.below()).is(Blocks.POWDER_SNOW)
                    || level.getBlockState(pos.below()).is(BlockTags.ICE);
            case VOID -> level.dimension() == Level.END || level.dimension() == ModDimensions.DREAM_ARENA;
            case ABYSS -> p.isInWaterOrRain() || p.isUnderWater() || biome.is(BiomeTags.IS_OCEAN)
                    || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER);
            case STORM -> level.isThundering() || level.isRainingAt(pos);
            case WIND -> pos.getY() >= 120 || biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL) || p.isFallFlying();
            case GEOMANCY -> pos.getY() <= 48 && !level.canSeeSky(pos) || biome.is(BiomeTags.IS_BADLANDS);
            case WILD -> biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_TAIGA)
                    || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP);
            case NECROMANCY -> level.isNight() || level.getMaxLocalRawBrightness(pos) <= 7 || biome.is(Biomes.SOUL_SAND_VALLEY);
            case ILL -> level instanceof ServerLevel server && (server.isRaided(pos) || server.isVillage(pos))
                    || !level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24),
                        mob -> (mob instanceof AbstractIllager || mob instanceof Villager) && mob.distanceToSqr(p) <= 576).isEmpty();
            case NONE -> level.dimension() == ModDimensions.DREAM_ARENA || level.isNight() && level.canSeeSky(pos);
            default -> false;
        };
    }

    private static boolean anyEnvironment(Player p) {
        // Leave the nearby entity query for last.
        for (var type : SpellType.values())
            if (type != SpellType.ILL && matchesEnvironment(p, type)) return true;
        return matchesEnvironment(p, SpellType.ILL);
    }

    private static boolean matchesSpellEnvironment(Player p, ItemStack stack, ISpell spell) {
        return spell instanceof OmniforgeEdictSpell || OmniforgeEdictSpell.loaded(stack)
                ? anyEnvironment(p) : spell != null && matchesEnvironment(p, spell.getSpellType());
    }

    private static boolean matchesWand(Player p, ItemStack stack) {
        return stack.getItem() instanceof IWand wand && matchesSpellEnvironment(p, stack, wand.getSpell(stack));
    }

    public static float amplify(DamageSource source, float damage) {
        if (!(source.getEntity() instanceof ServerPlayer p)) return damage;
        var key = source.typeHolder().unwrapKey();
        if (key.isEmpty()) return damage;
        var id = key.get().location();
        boolean spell = source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                || source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)
                || id.getNamespace().equals("goety") || source instanceof OmniforgeEdictSpell.EdictDamage
                || source.is(ModDamageTypes.FROST_SPLASH) || source.is(ModDamageTypes.VINE_POISON)
                || source.is(ModDamageTypes.VOID_BLAST) || source.is(ModDamageTypes.VOID_WAVE)
                || id.getNamespace().equals("goetyarcana") && id.getPath().equals("soul_burst");
        if (!spell || !OmniforgeGear.charm(p)) return damage;
        boolean matches = p.getPersistentData().getLong(ENV_UNTIL) > p.level().getGameTime()
                || matchesWand(p, p.getMainHandItem()) || matchesWand(p, p.getOffhandItem());
        return matches ? damage * (1 + OmniforgeConfig.CHARM_ENV_DAMAGE_BONUS.get().floatValue()) : damage;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void damage(LivingHurtEvent e) {
        e.setAmount(amplify(e.getSource(),e.getAmount()));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mixed(LivingDamageEvent e) {
        if (e.getSource() instanceof OmniforgeEdictSpell.EdictDamage edict && e.getAmount() > 0F) {
            // Mix against the post-Hurt amount so early caps are not bypassed a second time.
            float base = edict.execution ? edict.raw : Math.min(edict.raw, ((FocusDamage) edict).afterHurt);
            e.setAmount((e.getAmount() + base) * .5F);
        }
    }

    @SubscribeEvent
    public static void duration(LivingEntityUseItemEvent.Start e) {
        // The chained staff's holding state is only a release detector; its channel start is posted separately.
        if (com.goetyarcana.staff.StaffCast.holdingUseStart()) return;
        if (!(e.getEntity() instanceof Player p) || !(e.getItem().getItem() instanceof IWand wand)
                || wand.getSpell(e.getItem()) == null) return;
        boolean edict = OmniforgeEdictSpell.loaded(e.getItem());
        boolean ultimate = FinalEdictSpell.loaded(e.getItem());
        if (ultimate) e.setDuration(OmniforgeConfig.FINAL_EDICT_CHANNEL_TICKS.get());
        else if (edict) e.setDuration(60);
        if (e.getDuration() > 1 && e.getDuration() < 72000 && OmniforgeGear.robe(p))
            e.setDuration(Math.max(1, Math.round(e.getDuration()*(OmniforgeGear.coronationRobe(p)
                    ? OmniforgeConfig.CORONATION_CAST_TIME_SCALE.get().floatValue() : .8F))));
        if (OmniforgeGear.charm(p) && matchesSpellEnvironment(p, e.getItem(), wand.getSpell(e.getItem()))) {
            if (e.getDuration() > 1 && e.getDuration() < 72000)
                e.setDuration(Math.max(1, Math.round(e.getDuration() * OmniforgeConfig.CHARM_ENV_CAST_TIME_SCALE.get().floatValue())));
            if (p instanceof ServerPlayer) p.getPersistentData().putLong(ENV_UNTIL, p.level().getGameTime() + 120L);
        }
        e.setDuration(UsurperField.duration(p, e.getDuration()));
        if (ultimate) {
            e.setDuration(Math.max(40,e.getDuration()));
            if (p instanceof ServerPlayer server) FinalEdictSpell.start(server,e.getDuration());
        }
        if (edict && p instanceof ServerPlayer server) {
            OmniforgeEdictSpell.charge(server,0);
            p.getPersistentData().putInt(OmniforgeEdictSpell.CHARGE + "_duration",e.getDuration());
        }
    }

    private static class Pending {
        int refund;
        boolean echo;
        long castTick = -1;
        float rate;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void cast(CastMagicEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getSpell() != null
                && !(event.getSpell() instanceof OmniforgeEdictSpell))
            recordCast(p,event.getSpell().getSpellType(),false);
    }

    public static void edict(ServerPlayer p, SpellType school, int paid) {
        var pending = recordCast(p,school,true);
        if (pending != null) {
            pending.refund += Math.round(paid*pending.rate);
            pending.castTick = -1;
        }
    }

    private static Pending recordCast(ServerPlayer p, SpellType school, boolean edict) {
        boolean robe = OmniforgeGear.robe(p), charm = OmniforgeGear.charm(p);
        int bit = OmniforgeLaws.bit(school);
        if ((!robe && !charm) || bit == 0) return null;
        var pending = PENDING.computeIfAbsent(p,k -> new Pending());
        long now = p.level().getGameTime();
        var data = p.getPersistentData();
        int index = Integer.numberOfTrailingZeros(bit);
        if (charm && (edict ? anyEnvironment(p) : matchesEnvironment(p, school)))
            data.putLong(ENV_UNTIL, now + 120L);
        pending.rate = 0;
        pending.castTick = now;
        data.putInt(LAST,index);
        data.putLong(UNTIL,now+100);
        data.putBoolean(ACTIVE,robe);
        int mask = robe ? data.getInt(MASK) | bit : 0;
        boolean echo = robe && (edict || Integer.bitCount(mask)>=3);
        data.putInt(MASK,echo ? 0 : mask);
        if (echo) {
            pending.echo = true;
            pending.rate += .4F;
        }
        send(p,echo ? ECHO : STATE,0,false);
        return pending;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void cost(ChangeSoulEnergyEvent.Loss e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSoulChange() <= 0) return;
        var pending = PENDING.get(p);
        boolean casting = pending != null && pending.castTick == p.level().getGameTime();
        if (OmniforgeEdictSpell.loaded(p.getUseItem()) || FinalEdictSpell.loaded(p.getUseItem())) return;
        // Repeating wands pay per shot in MagicResults without firing CastMagicEvent.
        if (!casting) {
            if (!(p.getUseItem().getItem() instanceof IWand wand)
                    || !(wand.getSpell(p.getUseItem()) instanceof IChargingSpell spell)) return;
            pending = recordCast(p,spell.getSpellType(),false);
            if (pending == null) return;
        }
        if (OmniforgeGear.robe(p)) e.setSoulChange(Math.max(1, Math.round(e.getSoulChange()*OmniforgeGear.costScale(p))));
        pending.refund += Math.round(e.getSoulChange()*pending.rate);
        pending.castTick = -1;
    }

    private static void shorten(ListTag list) {
        for (var entry : list) {
            CompoundTag tag = (CompoundTag)entry;
            tag.putInt("Time",Math.round(tag.getInt("Time")*.75F));
        }
    }

    private static void settle(ServerPlayer p, Pending pending) {
        if (pending.refund>0) SEHelper.increaseSouls(p,pending.refund);
        if (pending.echo) {
            // Defer until after the spell hit and the wand's cooldown insertion.
            for (var target : enemies(p,7.5)) {
                target.hurt(p.damageSources().indirectMagic(p,p),6);
                target.knockback(.7,p.getX()-target.getX(),p.getZ()-target.getZ());
            }
            var cd = SEHelper.getFocusCoolDown(p);
            ListTag common = new ListTag(), specific = new ListTag();
            cd.save(common);
            cd.saveSpecifics(specific);
            shorten(common);
            shorten(specific);
            cd.load(common);
            cd.loadSpecifics(specific);
        }
        if (pending.echo || pending.refund>0) SEHelper.sendSEUpdatePacket(p);
    }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        boolean seal = OmniforgeGear.usurper(p);
        syncFlight(p, seal, false);
        if (OmniforgeVerdict.executed(p)) return;
        if (resistErase(p) && (Float.isNaN(p.getHealth()) || p.getHealth() <= 0.0F || p.deathTime > 0)) {
            p.deathTime = 0;
            p.setHealth(Math.max(1.0F, p.getMaxHealth() * 0.35F));
            holdTheLine(p);
        }
        if (seal && !fatal(p)) {
            if (p.isOnFire()) p.clearFire();
            if (p.getAirSupply() < p.getMaxAirSupply()) p.setAirSupply(p.getMaxAirSupply());
            if (p.getTicksFrozen() > 0) p.setTicksFrozen(0);
            if (OmniforgeConfig.USURPER_ETERNAL_SATURATION.get()) {
                var food = p.getFoodData();
                if (food.getFoodLevel() < 20) food.setFoodLevel(20);
                if (food.getSaturationLevel() < 20.0F) food.setSaturation(20.0F);
                food.setExhaustion(0.0F);
            }
        }
        if (seal && !fatal(p) && p.isAlive()) {
            int interval = OmniforgeConfig.USURPER_REGEN_INTERVAL_TICKS.get();
            if (interval > 0 && p.tickCount % interval == 0 && p.getHealth() < p.getMaxHealth()) {
                float heal = Math.max(
                        OmniforgeConfig.USURPER_REGEN_FLAT.get().floatValue(),
                        p.getMaxHealth() * OmniforgeConfig.USURPER_REGEN_RATIO.get().floatValue());
                if (heal > 0.0F) p.heal(heal);
            }
        }
        if (!p.getActiveEffects().isEmpty() && (seal || OmniforgeGear.charm(p))) {
            for (var inst : new ArrayList<>(p.getActiveEffects())) {
                var category = inst.getEffect().getCategory();
                if (category == MobEffectCategory.HARMFUL || (!seal && category == MobEffectCategory.BENEFICIAL))
                    p.removeEffect(inst.getEffect());
            }
        }
        var pending = PENDING.remove(p);
        if (pending != null) settle(p,pending);
        var data = p.getPersistentData();
        ItemStack activeWand = p.isUsingItem() ? p.getUseItem() : com.goetyarcana.staff.StaffCast.channelWand(p);
        if (data.getInt(OmniforgeEdictSpell.CHARGE)>0 && !OmniforgeEdictSpell.loaded(activeWand))
            OmniforgeEdictSpell.charge(p,0);
        boolean robe = OmniforgeGear.robe(p);
        if (!FinalEdictSpell.loaded(activeWand)) FinalEdictSpell.finish(p);
        boolean crown = OmniforgeGear.coronationRobe(p), ward = crown && channeling(p);
        long now = p.level().getGameTime();
        long iframeUntil = data.getLong(CORONATION_IFRAME);
        if (crown && !fatal(p) && iframeUntil > now) {
            p.invulnerableTime = Math.max(p.invulnerableTime, (int) (iframeUntil - now));
        }
        if (crown && p.isAlive() && !p.isSpectator()) retainers(p);
        boolean endSlow = data.getLong(SLOW) != 0 && (!seal || data.getLong(SLOW) <= p.level().getGameTime());
        if (data.getBoolean(ACTIVE)!=robe || data.getBoolean(SEAL)!=seal || endSlow || p.tickCount==1
                || data.getBoolean(CROWN)!=crown || data.getBoolean(WARD)!=ward) {
            data.putBoolean(CROWN,crown);
            data.putBoolean(WARD,ward);
            if (endSlow) data.remove(SLOW);
            data.putBoolean(SEAL,seal);
            data.putBoolean(ACTIVE,robe);
            if (!robe) data.remove(MASK);
            send(p,STATE,0,false);
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            syncFlight(p, OmniforgeGear.usurper(p), true);
            send(p, STATE, 0, false);
        }
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            syncFlight(p, OmniforgeGear.usurper(p), true);
            send(p, STATE, 0, false);
        }
    }

    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            syncFlight(p, OmniforgeGear.usurper(p), true);
            p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount() + 1, () -> {
                if (!p.isRemoved()) syncFlight(p, OmniforgeGear.usurper(p), true);
            }));
            send(p, STATE, 0, false);
        }
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer watcher && e.getTarget() instanceof ServerPlayer p)
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher),snapshot(p,STATE,0,false));
    }
}
