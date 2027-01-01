package com.goetyarcana.event;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.common.events.spell.CastMagicEvent;
import com.goetyarcana.combat.OmniforgeGear;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;
import static com.goetyarcana.arena.OmniforgeConfig.*;
import static com.goetyarcana.network.OmniforgeLootPacket.*;

@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class UsurperField {
    private static final String CD = "goetyarcana.time_slow_cd";
    private static final UUID PENALTY = UUID.fromString("812a7884-3ec1-47c2-a9f0-a45b079409b2");
    private record Motion(Vec3 pos, Vec3 velocity) {}
    private static final Map<Entity, Motion> paused = new IdentityHashMap<>();
    private static final class Fuse {
        private static final java.lang.reflect.Field SWELL = net.minecraftforge.fml.util.ObfuscationReflectionHelper
                .findField(Creeper.class, "f_32270_");
        private static final Map<Creeper, Long> held = new WeakHashMap<>();
        static void hold(Creeper c, long now) {
            if (Objects.equals(held.put(c, now), now)) return;
            try {
                int step = c.isIgnited() ? 1 : c.getSwellDir();
                SWELL.setInt(c, SWELL.getInt(c) - step);
            } catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
        }
    }

    public static void activate(ServerPlayer p) {
        var data = p.getPersistentData();
        long now = p.level().getGameTime();
        if (!p.isAlive() || p.isSpectator() || now < data.getLong(CD) || !OmniforgeGear.usurper(p)) return;
        data.putLong(SLOW, now + USURPER_TIME_SLOW_DURATION_TICKS.get());
        data.putLong(CD, now + USURPER_TIME_SLOW_COOLDOWN_TICKS.get());
        data.putBoolean(SEAL, true);
        send(p, STATE, 0, false);
    }

    private static boolean immune(Entity e) {
        return e instanceof OmniforgeRevenantEntity rev && rev.empowered();
    }

    private static boolean holder(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.getPersistentData().getBoolean(SEAL);
    }

    // Resolve per caster: an allied field must not cancel an overlapping hostile field.
    private static boolean fieldAlly(ServerPlayer caster, Entity entity) {
        // Bound ownership traversal for nested summons and malformed owner cycles.
        for (int depth = 0; entity != null && depth < 8; depth++) {
            if (entity == caster || caster.isAlliedTo(entity) || entity.isAlliedTo(caster)
                    || MobUtil.areAllies(caster, entity)) return true;
            if (entity instanceof IOwned servant) {
                if (caster.getUUID().equals(servant.getOwnerId())) return true;
                entity = servant.getTrueOwner();
            } else if (entity instanceof OwnableEntity pet) {
                if (caster.getUUID().equals(pet.getOwnerUUID())) return true;
                entity = pet.getOwner();
            } else if (entity instanceof Projectile shot) {
                entity = shot.getOwner();
            } else if (entity instanceof PrimedTnt tnt) {
                entity = tnt.getOwner();
            } else {
                break;
            }
        }
        return false;
    }

    private static boolean within(Entity e, boolean slow) {
        if (!(e.level() instanceof ServerLevel level) || immune(e)) return false;
        double radius = slow ? USURPER_TIME_SLOW_RADIUS.get() : USURPER_SILENCE_RADIUS.get();
        for (var p : level.players()) {
            if (p != e && holder(p) && e.distanceToSqr(p) <= radius * radius
                    && (!slow || p.getPersistentData().getLong(SLOW) > level.getGameTime())
                    && !fieldAlly(p, e)) return true;
        }
        return false;
    }

    public static boolean silenced(Entity e) { return within(e, false); }
    public static boolean skipTick(Entity e) {
        return !(e instanceof Player) && ((e.level().getGameTime() + e.getId()) & 3) != 0 && within(e, true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void cast(CastMagicEvent e) {
        if (silenced(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void start(LivingEntityUseItemEvent.Start e) {
        if (e.getItem().getItem() instanceof IWand && silenced(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void use(LivingEntityUseItemEvent.Tick e) {
        if (e.getItem().getItem() instanceof IWand && silenced(e.getEntity())) {
            e.setCanceled(true);
            e.getEntity().stopUsingItem();
        }
    }

    public static int duration(Player p, int ticks) {
        return ticks > 1 && ticks < 72000 && within(p, true) ? ticks * 3 : ticks;
    }

    private static void adjust(ServerPlayer p, Attribute attribute, boolean slow) {
        var stat = p.getAttribute(attribute);
        if (stat == null || (stat.getModifier(PENALTY) != null) == slow) return;
        if (slow) stat.addTransientModifier(new AttributeModifier(PENALTY, "Usurper time dilation",
                -.75D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        else stat.removeModifier(PENALTY);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void living(LivingEvent.LivingTickEvent e) {
        LivingEntity entity = e.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (entity instanceof ServerPlayer p) {
            boolean slow = within(p, true);
            adjust(p, Attributes.MOVEMENT_SPEED, slow);
            adjust(p, Attributes.ATTACK_SPEED, slow);
            return;
        }
        if (skipTick(entity)) {
            e.setCanceled(true);
            return;
        }
        if (!(entity instanceof Mob mob) || !(mob instanceof Enemy) || !silenced(mob)) return;
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
        if (mob instanceof Ghast ghast) ghast.setCharging(false);
        if (mob instanceof SpellcasterIllager caster && caster.isCastingSpell())
            net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(SpellcasterIllager.class, caster, 0, "f_33719_");
        if (mob.isUsingItem()) mob.stopUsingItem();
        // Interrupt channelled goals without disabling basic melee or navigation.
        mob.goalSelector.getRunningGoals().filter(goal -> {
            String name = goal.getGoal().getClass().getSimpleName().toLowerCase(Locale.ROOT);
            return name.contains("spell") || name.contains("cast") || name.contains("fireball")
                    || name.contains("summon") || name.contains("charge") || name.contains("ranged")
                    || mob instanceof SpellcasterIllager || mob instanceof Blaze || mob instanceof Ghast;
        }).toList().forEach(goal -> goal.stop());
        if (level.getGameTime() % 15 == 0)
            level.sendParticles(ParticleTypes.ENCHANT, mob.getX(), mob.getEyeY()+.4, mob.getZ(), 3, .2, .1, .2, .05);
    }

    @SubscribeEvent
    public static void projectile(EntityJoinLevelEvent e) {
        if (!e.loadedFromDisk() && e.getEntity() instanceof Projectile shot && shot.getOwner() instanceof Mob mob
                && mob instanceof Enemy && silenced(mob)) e.setCanceled(true);
    }

    @SuppressWarnings("removal") // SKIP_ENTITY alone cannot suppress paused projectiles hitting blocks.
    @SubscribeEvent
    public static void impact(ProjectileImpactEvent e) {
        if (paused.containsKey(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void level(TickEvent.LevelTickEvent e) {
        if (!(e.level instanceof ServerLevel level)) return;
        if (e.phase == TickEvent.Phase.END) {
            paused.forEach((entity, motion) -> {
                if (!entity.isRemoved() && entity.level() == level) {
                    entity.setPos(motion.pos());
                    entity.setDeltaMovement(motion.velocity());
                }
            });
            paused.clear();
            return;
        }
        long now = level.getGameTime();
        for (var p : level.players()) {
            if (!holder(p)) continue;
            double silence = USURPER_SILENCE_RADIUS.get();
            boolean active = p.getPersistentData().getLong(SLOW) > now;
            double radius = USURPER_TIME_SLOW_RADIUS.get();
            // Creeper.tick advances the fuse before Forge's living tick hook.
            double range = active ? Math.max(silence, radius) : silence;
            for (var creeper : level.getEntitiesOfClass(Creeper.class, p.getBoundingBox().inflate(range))) {
                double distance = creeper.distanceToSqr(p);
                if (fieldAlly(p, creeper)) continue;
                if (distance <= silence * silence) {
                    creeper.setSwellDir(-1);
                    if (creeper.isIgnited()) Fuse.hold(creeper, now);
                } else if (active && distance <= radius * radius && ((now + creeper.getId()) & 3) != 0)
                    Fuse.hold(creeper, now);
            }
            if (!active) continue;
            for (var entity : level.getEntities(p, p.getBoundingBox().inflate(radius),
                    v -> v instanceof Projectile || v instanceof PrimedTnt)) {
                if (entity.distanceToSqr(p) > radius * radius || ((now + entity.getId()) & 3) == 0
                        || paused.containsKey(entity)) continue;
                if (entity instanceof Projectile shot && immune(shot.getOwner())) continue;
                if (fieldAlly(p, entity)) continue;
                paused.put(entity, new Motion(entity.position(), entity.getDeltaMovement()));
                entity.setDeltaMovement(Vec3.ZERO);
                if (entity instanceof PrimedTnt tnt) tnt.setFuse(tnt.getFuse()+1);
            }
        }
    }
}
