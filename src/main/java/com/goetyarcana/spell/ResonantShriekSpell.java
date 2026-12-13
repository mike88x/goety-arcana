package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.event.ShriekPhase4Handler;
import com.goetyarcana.event.ShriekPhase4Visuals;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 蚀鸣共振聚晶（死灵派系）：穿墙音爆锥 + 蚀鸣印记 + 二次回声连锁。 */
public class ResonantShriekSpell extends Spell {

    public static final String ECHO_MARK = "goetyarcana.echo_mark";
    public static final int MARK_TICKS = 100;

    @Override
    public int defaultSoulCost() {
        return 28;
    }

    @Override
    public int soulCost(LivingEntity caster, ItemStack staff) {
        if (caster.level() instanceof ServerLevel sl && ShriekNightManager.isActive(sl)) {
            return 14;
        }
        return 28;
    }

    @Override
    public int defaultCastDuration() {
        return 0;
    }

    @Override
    public int defaultSpellCooldown() {
        return 22;
    }

    @Override
    public SpellType getSpellType() {
        return SpellType.NECROMANCY;
    }

    @Override
    public List<Enchantment> acceptedEnchantments() {
        List<Enchantment> list = new ArrayList<>();
        list.add(ModEnchantments.POTENCY.get());
        return list;
    }

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat spellStat) {
        boolean necro = this.typeStaff(staff, SpellType.NECROMANCY);
        boolean night = ShriekNightManager.isActive(level);
        double range = (necro ? 18.0D : 14.0D) + (night ? 2.0D : 0.0D);
        Vec3 eye = caster.getEyePosition(1.0F);
        Vec3 dir = caster.getViewVector(1.0F).normalize();
        float damage = (necro ? 9.5F : 7.5F) + spellStat.getPotency();
        long now = level.getGameTime();

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(range),
                e -> e != caster && e.isAlive() && !caster.isAlliedTo(e))) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.lengthSqr() > range * range || to.normalize().dot(dir) < 0.86D) {
                continue;
            }
            long mark = target.getPersistentData().getLong(ECHO_MARK);
            boolean marked = mark > now;
            target.hurt(level.damageSources().indirectMagic(caster, caster), damage);
            if (marked) {
                target.getPersistentData().remove(ECHO_MARK);
                ShriekPhase4Visuals.syncEchoMark(target.getId(), 0);
                ShriekPhase4Handler.detonateEcho(level, target.getBoundingBox().getCenter(),
                        caster, necro ? 5 : 3);
            } else {
                target.getPersistentData().putLong(ECHO_MARK, now + MARK_TICKS);
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS, 0,
                        false, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, MARK_TICKS, 0,
                        false, true, true));
                ShriekPhase4Visuals.syncEchoMark(target.getId(), MARK_TICKS);
            }
        }

        ShriekPhase4Visuals.triggerResonantWave(caster.getId(),
                eye.x, eye.y - 0.15D, eye.z, dir.x, dir.y, dir.z, range,
                necro || night);
        level.playSound(null, caster.blockPosition(),
                ModSounds.RESONANT_SHRIEK_CAST.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
