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
    private static final String RESONANCE = "goetyarcana.charm_resonance", BARRIER = "goetyarcana.robe_lethal_guard";
    private static final String READY = "goetyarcana.robe_ready", ABSORB = "goetyarcana.charm_ready";
    private static final Set<String> BOSSES = Set.of("apostle","vizier","minister","crone","redstone_monstrosity","ender_keeper");
    private static final Map<ServerPlayer, Pending> PENDING = new WeakHashMap<>();

    public static boolean boss(Entity e) {
        if (e == null) return false;
        if (e instanceof OmniforgeRevenantEntity || e instanceof RimecasterLichEntity || e instanceof ShriekAmalgamEntity
                || e instanceof SoulBulwarkEntity || e instanceof SoulCantorEntity || e.getType().is(Tags.EntityTypes.BOSSES))
            return true;
        var id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id != null && "goety".equals(id.getNamespace()) && BOSSES.contains(id.getPath());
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

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && isBossAttacker(e.getSource()) && protect(p,e.getSource())) {
            e.setCanceled(true);
            p.setHealth(Math.max(1,p.getHealth()));
        }
    }

    public static float reduce(ServerPlayer p, float amount) {
        if (!OmniforgeGear.charm(p)) return amount;
        float threshold = p.getMaxHealth()*.35F;
        long now = p.level().getGameTime();
        if (amount > threshold && p.getPersistentData().getLong(ABSORB) <= now) {
            amount = threshold + (amount-threshold)*.5F;
            p.getPersistentData().putLong(ABSORB,now+300);
        }
        return amount*.9F;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var source = e.getSource();
        if (guarded(p) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true);
            return;
        }
        float amount = reduce(p,e.getAmount());
        if (amount >= p.getHealth()+p.getAbsorptionAmount() && protect(p,source)) e.setCanceled(true);
        else e.setAmount(amount);
    }

    public static float amplify(DamageSource source, float damage) {
        if (!(source.getEntity() instanceof ServerPlayer p)
                || p.getPersistentData().getLong(RESONANCE) <= p.level().getGameTime()) return damage;
        var key = source.typeHolder().unwrapKey();
        if (key.isEmpty()) return damage;
        var id = key.get().location();
        boolean spell = source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                || source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)
                || id.getNamespace().equals("goety") || source instanceof OmniforgeEdictSpell.EdictDamage
                || source.is(ModDamageTypes.FROST_SPLASH) || source.is(ModDamageTypes.VINE_POISON)
                || source.is(ModDamageTypes.VOID_BLAST) || source.is(ModDamageTypes.VOID_WAVE)
                || id.getNamespace().equals("goetyarcana") && id.getPath().equals("soul_burst");
        return spell && OmniforgeGear.charm(p) ? damage*1.18F : damage;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void damage(LivingHurtEvent e) {
        e.setAmount(amplify(e.getSource(),e.getAmount()));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mixed(LivingDamageEvent e) {
        if (e.getSource() instanceof OmniforgeEdictSpell.EdictDamage edict)
            e.setAmount((e.getAmount()+edict.raw)*.5F);
    }

    @SubscribeEvent
    public static void duration(LivingEntityUseItemEvent.Start e) {
        if (!(e.getEntity() instanceof Player p) || !(e.getItem().getItem() instanceof IWand wand)
                || wand.getSpell(e.getItem()) == null) return;
        boolean edict = OmniforgeEdictSpell.loaded(e.getItem());
        if (edict) e.setDuration(60);
        if (e.getDuration() > 1 && e.getDuration() < 72000 && OmniforgeGear.robe(p))
            e.setDuration(Math.max(1, Math.round(e.getDuration()*.8F)));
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
        if (charm && data.contains(LAST) && data.getInt(LAST) != index) data.putLong(RESONANCE,now+120);
        pending.rate = charm && data.getLong(RESONANCE) > now ? .15F : 0;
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
        if (OmniforgeEdictSpell.loaded(p.getUseItem())) return;
        // Repeating wands pay per shot in MagicResults without firing CastMagicEvent.
        if (!casting) {
            if (!(p.getUseItem().getItem() instanceof IWand wand)
                    || !(wand.getSpell(p.getUseItem()) instanceof IChargingSpell spell)) return;
            pending = recordCast(p,spell.getSpellType(),false);
            if (pending == null) return;
        }
        if (OmniforgeGear.robe(p)) e.setSoulChange(Math.max(1, Math.round(e.getSoulChange()*.7F)));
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
        var pending = PENDING.remove(p);
        if (pending != null) settle(p,pending);
        var data = p.getPersistentData();
        if (data.getInt(OmniforgeEdictSpell.CHARGE)>0 && (!p.isUsingItem() || !OmniforgeEdictSpell.loaded(p.getUseItem())))
            OmniforgeEdictSpell.charge(p,0);
        boolean robe = OmniforgeGear.robe(p);
        if (data.getBoolean(ACTIVE)!=robe || p.tickCount==1) {
            data.putBoolean(ACTIVE,robe);
            if (!robe) data.remove(MASK);
            send(p,STATE,0,false);
        }
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer watcher && e.getTarget() instanceof ServerPlayer p)
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher),snapshot(p,STATE,0,false));
    }
}
