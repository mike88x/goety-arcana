package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 蚀鸣共振聚晶（死灵派系）。
 * <p>普通魔杖：瞬发穿墙音爆锥；死灵法杖：持续引导蚀鸣死光（不穿墙，每 4t 脉冲）。</p>
 */
public class ResonantShriekSpell extends Spell {

    public static final String ECHO_MARK = "goetyarcana.echo_mark";
    public static final String BEAM_ECHO_CD = "goetyarcana.beam_echo_cd";
    public static final int MARK_TICKS = 100;
    public static final int BEAM_MAX_CAST = 120;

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
    public int castDuration(LivingEntity caster, ItemStack staff) {
        return this.typeStaff(staff, SpellType.NECROMANCY) ? BEAM_MAX_CAST : 0;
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

    /** 关闭 Goety 默认的持续施法长条粒子，视觉全部交给 ShriekPhase4FX。 */
    @Override
    public void useParticle(net.minecraft.world.level.Level level, LivingEntity caster, ItemStack staff) {
    }

    // ------------------------------------------------------------ 普通魔杖：瞬发音爆锥

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat spellStat) {
        if (this.typeStaff(staff, SpellType.NECROMANCY)) {
            return;
        }
        boolean night = ShriekNightManager.isActive(level);
        double range = 14.0D + (night ? 2.0D : 0.0D);
        Vec3 eye = caster.getEyePosition(1.0F);
        Vec3 dir = caster.getViewVector(1.0F).normalize();
        float damage = 7.5F + spellStat.getPotency();
        long now = level.getGameTime();

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(range),
                e -> e != caster && e.isAlive() && !caster.isAlliedTo(e))) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.lengthSqr() > range * range || to.normalize().dot(dir) < 0.86D) {
                continue;
            }
            boolean marked = target.getPersistentData().getLong(ECHO_MARK) > now;
            target.hurt(level.damageSources().indirectMagic(caster, caster), damage);
            if (marked) {
                clearMark(target);
                ShriekPhase4Handler.detonateEcho(level, target.getBoundingBox().getCenter(),
                        caster, 3);
            } else {
                applyMark(target, now);
            }
        }

        ShriekPhase4Visuals.triggerResonantWave(caster.getId(),
                eye.x, eye.y - 0.15D, eye.z, dir.x, dir.y, dir.z, range, night);
        level.playSound(null, caster.blockPosition(),
                ModSounds.RESONANT_SHRIEK_CAST.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------ 死灵法杖：持续蚀鸣死光

    @Override
    public void useSpell(ServerLevel level, LivingEntity caster, ItemStack staff,
                         int useTime, SpellStat spellStat) {
        if (!this.typeStaff(staff, SpellType.NECROMANCY)) {
            return;
        }
        if (useTime % 4 != 0) {
            return;
        }
        boolean night = ShriekNightManager.isActive(level);
        int cost = night ? 3 : 6;
        var soul = caster.getCapability(SEProvider.CAPABILITY).resolve();
        Vec3 eyeHere = caster.getEyePosition(1.0F);
        if (soul.isEmpty() || soul.get().getSoulEnergy() < cost) {
            ShriekPhase4Visuals.syncResonantBeam(caster.getId(),
                    eyeHere.x, eyeHere.y, eyeHere.z,
                    eyeHere.x, eyeHere.y, eyeHere.z, night, 0);
            return;
        }
        soul.get().decreaseSE(cost);

        double range = night ? 24.0D : 20.0D;
        Vec3 eye = caster.getEyePosition(1.0F);
        Vec3 dir = caster.getViewVector(1.0F).normalize();
        Vec3 rawEnd = eye.add(dir.scale(range));
        HitResult hit = level.clip(new ClipContext(eye, rawEnd, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? rawEnd : hit.getLocation();
        long now = level.getGameTime();
        float damage = 3.5F + spellStat.getPotency() * 0.5F;

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(range),
                e -> e != caster && e.isAlive() && !caster.isAlliedTo(e))) {
            Vec3 center = target.getBoundingBox().getCenter();
            if (distanceToSegment(eye, end, center) > 0.85D) {
                continue;
            }
            target.hurt(level.damageSources().indirectMagic(caster, caster), damage);
            boolean marked = target.getPersistentData().getLong(ECHO_MARK) > now;
            applyMark(target, now);
            if (marked && target.getPersistentData().getLong(BEAM_ECHO_CD) <= now) {
                target.getPersistentData().putLong(BEAM_ECHO_CD, now + 16L);
                ShriekPhase4Handler.detonateEcho(level, center, caster, 5);
            }
        }

        ShriekPhase4Visuals.syncResonantBeam(caster.getId(),
                eye.x, eye.y, eye.z, end.x, end.y, end.z, night,
                ShriekPhase4Visuals.DEFAULT_BEAM_TTL_TICKS);
        if (now % 8L == 0L) {
            level.playSound(null, caster.blockPosition(),
                    ModSounds.RESONANT_SHRIEK_BEAM.get(), SoundSource.PLAYERS, 0.6F, 1.0F);
        }
    }

    @Override
    public void stopSpell(ServerLevel level, LivingEntity caster, ItemStack staff,
                          ItemStack resultItem, int useTime, SpellStat spellStat) {
        Vec3 eyeEnd = caster.getEyePosition(1.0F);
        ShriekPhase4Visuals.syncResonantBeam(caster.getId(),
                eyeEnd.x, eyeEnd.y, eyeEnd.z, eyeEnd.x, eyeEnd.y, eyeEnd.z, false, 0);
    }

    private void applyMark(LivingEntity target, long now) {
        target.getPersistentData().putLong(ECHO_MARK, now + MARK_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS, 0,
                false, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, MARK_TICKS, 0,
                false, true, true));
        ShriekPhase4Visuals.syncEchoMark(target.getId(), MARK_TICKS);
    }

    private static void clearMark(LivingEntity target) {
        target.getPersistentData().remove(ECHO_MARK);
        ShriekPhase4Visuals.syncEchoMark(target.getId(), 0);
    }

    private static double distanceToSegment(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1.0E-6D) {
            return p.distanceTo(a);
        }
        double t = Math.max(0.0D, Math.min(1.0D, p.subtract(a).dot(ab) / len2));
        return p.distanceTo(a.add(ab.scale(t)));
    }
}
