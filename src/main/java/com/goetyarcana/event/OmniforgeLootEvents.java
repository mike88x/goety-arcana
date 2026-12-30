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
import com.Polarice3.Goety.api.magic.ISpell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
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
    private static final ThreadLocal<Boolean> HALVING_GUARD = ThreadLocal.withInitial(() -> false);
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
        float reduced = amount * (1 - OmniforgeConfig.CHARM_DAMAGE_REDUCTION.get().floatValue());
        return Math.min(reduced, p.getMaxHealth() * OmniforgeConfig.CHARM_MAX_HIT_RATIO.get().floatValue());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var source = e.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (guarded(p)) {
            e.setCanceled(true);
            return;
        }
        float amount = reduce(p,e.getAmount());
        if (amount >= p.getHealth()+p.getAbsorptionAmount() && protect(p,source)) e.setCanceled(true);
        else e.setAmount(amount);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void applicable(MobEffectEvent.Applicable e) {
        if (e.getEntity() instanceof ServerPlayer p
                && e.getEffectInstance().getEffect().getCategory() != MobEffectCategory.NEUTRAL
                && OmniforgeGear.charm(p)) e.setResult(Event.Result.DENY);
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
                || target instanceof OwnableEntity own && p.getUUID().equals(own.getOwnerUUID())
                || !OmniforgeGear.charm(p) || p.getRandom().nextDouble() >= OmniforgeConfig.CHARM_HALVE_CHANCE.get()) return;
        float extra = target.getHealth() * .5F;
        if (extra <= 0) return;
        int previous = target.invulnerableTime;
        HALVING_GUARD.set(true);
        try {
            target.invulnerableTime = 0;
            if (!target.hurt(new HalvingDamage(p), extra)) return;
        } finally {
            target.invulnerableTime = previous;
            HALVING_GUARD.remove();
        }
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
        if (OmniforgeGear.charm(p) && matchesSpellEnvironment(p, e.getItem(), wand.getSpell(e.getItem()))) {
            if (e.getDuration() > 1 && e.getDuration() < 72000)
                e.setDuration(Math.max(1, Math.round(e.getDuration() * OmniforgeConfig.CHARM_ENV_CAST_TIME_SCALE.get().floatValue())));
            if (p instanceof ServerPlayer) p.getPersistentData().putLong(ENV_UNTIL, p.level().getGameTime() + 120L);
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
        if (OmniforgeGear.charm(p) && !p.getActiveEffects().isEmpty()) {
            for (var inst : new ArrayList<>(p.getActiveEffects()))
                if (inst.getEffect().getCategory() != MobEffectCategory.NEUTRAL) p.removeEffect(inst.getEffect());
        }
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
