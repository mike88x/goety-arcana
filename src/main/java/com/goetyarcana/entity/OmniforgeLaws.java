package com.goetyarcana.entity;

import com.Polarice3.Goety.api.items.magic.ISpellHolder;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.events.spell.CastMagicEvent;
import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.event.VoidArmorEvents;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import static com.Polarice3.Goety.api.magic.SpellType.*;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class OmniforgeLaws {
    // The atlas and synced mask have a fixed order even if another mod extends SpellType.
    private static final SpellType[] TYPES = {NONE, NECROMANCY, NETHER, ILL, FROST, GEOMANCY, WIND, STORM, ABYSS, WILD, VOID};
    private static final String CAST = "goetyarcana.omniforge_cast";
    private static final String CAST_TICK = CAST + "_tick";
    private static final String SUPPRESS = "goetyarcana.omniforge_suppress";
    private static final String CEILING = "goetyarcana.omniforge_soul_ceiling";

    private OmniforgeLaws() {}

    public static int bit(SpellType type) {
        for (int i = 0; i < TYPES.length; i++) if (type == TYPES[i]) return 1 << i;
        return 0;
    }

    public static int weakness(int phase) {
        return switch (phase) {
            case 1 -> bit(NONE);
            case 2 -> bit(NECROMANCY);
            case 3 -> bit(ILL);
            case 4 -> bit(WILD) | bit(GEOMANCY);
            case 5 -> bit(FROST) | bit(NETHER);
            case 6 -> bit(WIND) | bit(STORM);
            case 7 -> bit(ABYSS) | bit(VOID);
            case 8 -> 0x7ff;
            default -> throw new IllegalArgumentException("phase " + phase);
        };
    }

    public static float snapshot(int soul) {
        return (float) (1500 + 1500 * Mth.clamp(soul / 100000.0, 0, 1));
    }

    // V1 runs three pools. Forced preview phases share the preceding pool.
    public static float floor(float max, int phase) {
        return phase == 8 ? 0 : phase >= 5 ? max / 3 : max * 2 / 3;
    }

    public static float remaining(float hp, float max, int phase, float amount, float dr) {
        if (!(amount > 0) || hp <= floor(max, phase)) return hp;
        float next = hp - Math.min(max / 30, amount * (1 - dr));
        float min = floor(max, phase);
        return next <= min + 0.002F ? min : next;
    }

    public static String stage(int phase) {
        return phase >= 5 && phase < 8 ? "frost_inferno" : "pale_moon";
    }

    static Component types(int mask) {
        MutableComponent text = Component.empty();
        for (int i = 0; i < TYPES.length; i++) if ((mask & (1 << i)) != 0) {
            if (!text.getSiblings().isEmpty()) text.append(" / ");
            text.append(Component.translatable("omniforge.goetyarcana.school." + i));
        }
        return text;
    }

    private static int focus(ItemStack stack) {
        ISpell spell = stack.getItem() instanceof IWand wand ? wand.getSpell(stack)
                : stack.getItem() instanceof ISpellHolder holder ? holder.getSpell() : null;
        return spell == null ? 0 : bit(spell.getSpellType());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void cast(CastMagicEvent event) {
        LivingEntity caster = event.getEntity();
        if (!(caster.level() instanceof ServerLevel level) || level.dimension() != ModDimensions.DREAM_ARENA
                || event.getSpell() == null) return;
        caster.getPersistentData().putLong(CAST_TICK, level.getGameTime());
        caster.getPersistentData().putInt(CAST, bit(event.getSpell().getSpellType()));
    }

    @SubscribeEvent
    public static void captureSpell(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != ModDimensions.DREAM_ARENA
                || !(event.getEntity() instanceof Projectile shot) || !(shot.getOwner() instanceof LivingEntity caster)
                || shot.getPersistentData().contains(CAST)) return;
        int type = caster.getPersistentData().getLong(CAST_TICK) == level.getGameTime()
                ? caster.getPersistentData().getInt(CAST) : 0;
        if (type == 0) type = focus(caster.getUseItem());
        if (type == 0) type = focus(caster.getMainHandItem());
        if (type == 0) type = focus(caster.getOffhandItem());
        if (type != 0) shot.getPersistentData().putInt(CAST, type);
    }

    static boolean matches(DamageSource source, LivingEntity attacker, int mask) {
        if (mask == 0x7ff) return true;
        for (ItemStack item : attacker.getHandSlots()) if ((focus(item) & mask) != 0) return true;
        Entity direct = source.getDirectEntity();
        if (direct != null && direct != attacker) {
            int type = direct instanceof Projectile ? direct.getPersistentData().getInt(CAST) : 0;
            if (direct instanceof ISpellHolder holder && holder.getSpell() != null) type = bit(holder.getSpell().getSpellType());
            if (direct instanceof FrostOrbEntity || direct instanceof FallingIcicleEntity || direct instanceof GlacierSpikeEntity)
                type = bit(FROST);
            if (direct instanceof InfernalFireballEntity || direct instanceof BrimstoneRainEntity) type = bit(NETHER);
            if (direct instanceof VoidBoltEntity || direct instanceof VoidMissileEntity) type = bit(VOID);
            if ((type & mask) != 0) return true;
        }
        if (source.is(ModDamageTypes.FROST_SPLASH) && (mask & bit(FROST)) != 0
                || source.is(ModDamageTypes.VINE_POISON) && (mask & bit(WILD)) != 0
                || source.is(ModDamageTypes.VOID_BLAST) && (mask & bit(VOID)) != 0) return true;
        for (int i = 0; i < TYPES.length; i++) if ((mask & (1 << i)) != 0) {
            var tag = ItemTags.create(new ResourceLocation(GoetyArcanaMod.MOD_ID,
                    "omniforge_counter/" + TYPES[i].name().toLowerCase(Locale.ROOT)));
            for (ItemStack item : attacker.getHandSlots()) if (item.is(tag)) return true;
        }
        return false;
    }

    static void strike(OmniforgeRevenantEntity boss, LivingEntity target, float damage, boolean heavy, boolean erase) {
        ServerLevel level = (ServerLevel) boss.level();
        if (DreamArenaManager.protectedNow(target)) return;
        if (!heavy) {
            boolean drain = target instanceof ServerPlayer p && (VoidArmorEvents.isFullSet(p) || SoulArmor.shield(p) > 0);
            boolean hit = target.hurt(level.damageSources().mobAttack(boss), damage);
            if (drain && target instanceof ServerPlayer p && p.isAlive() && (hit || !p.getAbilities().invulnerable)) {
                int soul = SoulArmor.soulEnergy(p);
                int left = Math.max(0, soul - 180 - soul / 50);
                SoulArmor.setSoul(p, left);
                p.getPersistentData().putLong(SUPPRESS, level.getGameTime() + 80);
                p.getPersistentData().putInt(CEILING, left);
            }
            return;
        }
        if (DreamArenaSession.get(level).devGod()) return;
        boolean execute = erase && target.getHealth() < target.getMaxHealth() * 0.25F;
        if (execute && !(target instanceof Player)) {
            level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY()+1, target.getZ(), 40, .45, .6, .45, .2);
            target.discard();
            if (!target.isRemoved()) target.setRemoved(Entity.RemovalReason.DISCARDED);
            return;
        }
        DamageSource source = ModDamageTypes.source(level, ModDamageTypes.SOVEREIGN_TRUE, boss, boss);
        float left = execute ? 0 : Math.max(0, target.getHealth() - damage);
        target.getCombatTracker().recordDamage(source, target.getHealth() - left);
        target.setHealth(left);
        level.broadcastDamageEvent(target, source);
        if (target.getHealth() <= 0) target.die(source);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void suppress(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)
                || p.level().dimension() != ModDimensions.DREAM_ARENA) return;
        var tag = p.getPersistentData();
        if (tag.getLong(SUPPRESS) <= p.level().getGameTime()) return;
        int cap = tag.getInt(CEILING), soul = SoulArmor.soulEnergy(p);
        if (soul > cap) SoulArmor.setSoul(p, cap);
        else if (soul < cap) tag.putInt(CEILING, soul);
    }
}
