package com.goetyarcana.entity;

import com.Polarice3.Goety.init.ModTags;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class OmniforgeGuests {
    private static final String OWNER = OmniforgeEncounter.OWNER;

    static boolean owns(OmniforgeRevenantEntity boss, Entity guest) {
        var data = guest.getPersistentData();
        return data.hasUUID(OWNER) && boss.getUUID().equals(data.getUUID(OWNER));
    }

    static void inherit(Mob parent, Mob child) {
        if (!parent.getPersistentData().hasUUID(OWNER)) return;
        child.getPersistentData().putUUID(OWNER, parent.getPersistentData().getUUID(OWNER));
        child.getPersistentData().putBoolean(DreamArenaManager.TEMPORARY, true);
    }

    static boolean guest(Entity entity) {
        return entity != null && entity.level().dimension() == ModDimensions.DREAM_ARENA && entity.getPersistentData().hasUUID(OWNER);
    }

    static boolean allied(Entity first, Entity second) {
        return guest(first) && guest(second)
                && first.getPersistentData().getUUID(OWNER).equals(second.getPersistentData().getUUID(OWNER));
    }

    @SubscribeEvent public static void target(LivingChangeTargetEvent event) {
        if (allied(event.getEntity(), event.getNewTarget())) event.setNewTarget(null);
    }

    @SubscribeEvent public static void aid(ZombieEvent.SummonAidEvent event) {
        Entity zombie = event.getEntity();
        if (!guest(zombie) || !(event.getLevel() instanceof ServerLevel level)) return;
        event.setResult(Event.Result.DENY);
        if (event.getAttacker() == null || level.random.nextDouble() >= event.getSummonChance()) return;
        if (level.getEntity(zombie.getPersistentData().getUUID(OWNER)) instanceof OmniforgeRevenantEntity boss
                && boss.state() == OmniforgeRevenantEntity.COMBAT && !boss.encounter().friendly(event.getAttacker())) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            boss.encounter().undead(boss.center().add(12*Math.cos(angle),0,12*Math.sin(angle)), event.getAttacker());
        }
    }

    @SubscribeEvent public static void drops(LivingDropsEvent event) {
        if (guest(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent public static void xp(LivingExperienceDropEvent event) {
        if (guest(event.getEntity())) event.setCanceled(true);
    }

    private static OmniforgeEncounter nearby(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level) || level.dimension() != ModDimensions.DREAM_ARENA) return null;
        for (var boss : level.getEntitiesOfClass(OmniforgeRevenantEntity.class, target.getBoundingBox().inflate(64)))
            if (boss.empowered() && boss.phase() == 5 && boss.state() == OmniforgeRevenantEntity.COMBAT)
                return boss.encounter();
        return null;
    }

    static float shieldMultiplier(LivingEntity target) {
        var fight = nearby(target);
        return fight == null ? 1F : fight.frost();
    }

    static boolean ice(DamageSource source) {
        return source.is(DamageTypeTags.IS_FREEZING) || source.is(ModDamageTypes.FROST_SPLASH) || source.is(DamageTypes.FREEZE) || source.is(ModTags.DamageTypes.FROST_ATTACKS);
    }

    @SubscribeEvent public static void attack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().dimension() != ModDimensions.DREAM_ARENA || victim.level().isClientSide) return;
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (allied(victim, attacker)) {
            event.setCanceled(true);
            return;
        }
        if (!source.is(DamageTypeTags.IS_FIRE) || source.is(ModDamageSource.HELLFIRE)
                || source.is(ModDamageSource.INDIRECT_HELLFIRE) || source.is(ModTags.DamageTypes.HELLFIRE)) return;
        var fight = nearby(victim);
        if (fight == null || !fight.fire()) return;
        event.setCanceled(true);
        victim.hurt(ModDamageTypes.source((ServerLevel)victim.level(), ModDamageSource.HELLFIRE,
                source.getDirectEntity(), attacker), event.getAmount());
    }

    @SubscribeEvent public static void frost(LivingHurtEvent event) {
        if (event.getEntity().level().dimension() != ModDimensions.DREAM_ARENA || !ice(event.getSource())) return;
        var fight = nearby(event.getEntity());
        if (fight != null) event.setAmount(event.getAmount() * fight.frost());
    }
}
