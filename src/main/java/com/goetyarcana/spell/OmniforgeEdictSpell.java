package com.goetyarcana.spell;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.combat.OmniforgeGear;
import com.goetyarcana.event.OmniforgeLootEvents;
import com.goetyarcana.network.OmniforgeLootPacket;
import com.goetyarcana.registry.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import java.util.List;

public class OmniforgeEdictSpell extends Spell {
    public static final String CHARGE = "goetyarcana.edict_charge";
    public static final String MARK = "goetyarcana.omniforge_edict_focus";
    public static final class EdictDamage extends OmniforgeLootEvents.FocusDamage {
        public final float raw;
        public final boolean execution;
        EdictDamage(ServerPlayer p, float amount, boolean execution) {
            super(p.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(ModDamageTypes.SOVEREIGN_TRUE), p);
            this.execution = execution;
            raw = OmniforgeLootEvents.amplify(this, amount);
        }
    }
    @Override public int defaultCastDuration() { return 60; }
    @Override public int castDuration(LivingEntity caster, ItemStack staff) { return defaultCastDuration(); }
    @Override public int defaultSpellCooldown() { return 220; }
    // Both early release and completion pay in release(), never in DarkWand.MagicResults.
    @Override public int defaultSoulCost() { return 0; }
    @Override public int soulCost(LivingEntity caster, ItemStack staff) { return 0; }
    @Override public boolean hasCustomCooldown(LivingEntity caster, ItemStack staff, ItemStack focus, int ticks) { return true; }
    @Override public SpellType getSpellType() { return SpellType.NONE; }
    @Override public List<SpellType> getSpellTypes() { return List.of(SpellType.values()); }
    @Override public List<Enchantment> acceptedEnchantments() { return List.of(); }

    public static boolean loaded(ItemStack stack) {
        return stack.getItem() instanceof IWand && IWand.getFocus(stack).is(ModItems.OMNIFORGE_EDICT_FOCUS.get());
    }

    public static void charge(ServerPlayer p, int value) {
        var data = p.getPersistentData();
        if (data.getInt(CHARGE) == value) return;
        data.putInt(CHARGE, value);
        OmniforgeLootPacket.send(p, OmniforgeLootPacket.STATE, 0, false);
    }

    @Override public void useSpell(ServerLevel level, LivingEntity caster, ItemStack staff, int elapsed, SpellStat stats) {
        if (caster instanceof ServerPlayer p) {
            if (elapsed == 0) level.playSound(null, p.blockPosition(), ModSounds.OMNIFORGE_EDICT_CHARGE.get(),
                    p.getSoundSource(), .72F, 1F);
            int duration = Math.max(1, p.getPersistentData().getInt(CHARGE + "_duration"));
            // elapsed is useTime (duration - remaining); this matches both the native channel and the staff driver.
            charge(p, Mth.clamp((elapsed + 1) * 60 / duration, 1, 60));
        }
    }

    @Override public void stopSpell(ServerLevel level, LivingEntity caster, ItemStack staff, ItemStack focus,
                                    int elapsed, SpellStat stats) {
        if (caster instanceof ServerPlayer p) release(p, staff, p.getPersistentData().getInt(CHARGE));
    }

    @Override public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat stats) {
        if (caster instanceof ServerPlayer p) release(p, staff, 60);
    }

    private void release(ServerPlayer p, ItemStack staff, int ticks) {
        charge(p, 0);
        if (!p.isAlive() || p.isSpectator() || !loaded(staff) || com.goetyarcana.event.UsurperField.silenced(p)
                || SEHelper.getFocusCoolDown(p).isOnCooldown(ModItems.OMNIFORGE_EDICT_FOCUS.get())) return;
        float ratio = Mth.clamp(ticks / 60F, 0, 1);
        int cost = p.isCreative() ? 0 : Math.round(Mth.lerp(ratio,80F,240F) * OmniforgeGear.costScale(p));
        if (cost > 0 && !SEHelper.getSoulsAmount(p,cost)) {
            p.displayClientMessage(Component.translatable("omniforge.goetyarcana.cost", cost), true);
            return;
        }
        if (cost > 0) SEHelper.decreaseSoulsNoDiscount(p,cost);
        SEHelper.addCooldown(p,ModItems.OMNIFORGE_EDICT_FOCUS.get(),defaultSpellCooldown());
        var wand = (IWand)staff.getItem();
        SpellType school = wand.getSpellType();
        for (var type : SpellType.values()) if (type != SpellType.NONE && typeStaff(staff,type)) {
            school = type;
            break;
        }
        OmniforgeLootEvents.edict(p, school, cost);
        float radius = Mth.lerp(ratio,6F,18F);
        boolean full = ratio >= .85F;
        float amount = Mth.lerp(ratio,18F,48F) * (typeStaff(staff,school) ? 1.25F : 1F) * (full ? 1.5F : 1F);
        ServerLevel level = p.serverLevel();
        OmniforgeLootPacket.send(p, OmniforgeLootPacket.BURST, radius, full);
        level.playSound(null,p.blockPosition(),ModSounds.OMNIFORGE_EDICT_FINALE.get(),
                p.getSoundSource(), full ? .92F : .76F, full ? 1F : .88F);
        for (var e : OmniforgeLootEvents.enemies(p, radius)) {
            boolean boss = OmniforgeLootEvents.boss(e);
            if (full && !boss && e.getHealth() < e.getMaxHealth() * .25F) {
                level.sendParticles(ParticleTypes.END_ROD,e.getX(),e.getY()+1,e.getZ(),20,.35,.6,.35,.1);
                new EdictDamage(p,2*(e.getMaxHealth()+e.getAbsorptionAmount()), true).hit(e, amount);
                continue;
            }
            // One hit for shields and per-hit caps. Restore the true half after armor mitigation.
            new EdictDamage(p, amount, false).hit(e, amount);
            if (!e.isAlive()) continue;
            if (full || school == SpellType.WIND) e.knockback(full ? 1.6 : .65,p.getX()-e.getX(),p.getZ()-e.getZ());
            switch (school) {
                case NETHER -> e.setSecondsOnFire(4);
                case NECROMANCY -> e.addEffect(new MobEffectInstance(MobEffects.WITHER,60));
                case ILL -> e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,80));
                case FROST -> { e.setTicksFrozen(e.getTicksFrozen()+100); e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,1)); }
                case GEOMANCY -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,35,3));
                case STORM -> e.addEffect(new MobEffectInstance(MobEffects.GLOWING,100));
                case ABYSS -> e.addEffect(new MobEffectInstance(MobEffects.DARKNESS,50));
                case WILD -> e.addEffect(new MobEffectInstance(MobEffects.POISON,60));
                case VOID -> e.addEffect(new MobEffectInstance(MobEffects.LEVITATION,15));
                case NONE -> e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,40));
                default -> {}
            }
        }
    }
}
