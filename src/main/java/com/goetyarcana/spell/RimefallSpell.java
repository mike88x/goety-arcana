package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.goetyarcana.entity.FallingIcicleEntity;
import com.goetyarcana.event.FrostPhase2Handler;
import com.goetyarcana.event.FrostPhase2Visuals;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 霜陨聚晶（冰霜派系）：天降冰锥 + 二段地刺，对迟缓/冻结目标触发碎冰。 */
public class RimefallSpell extends Spell {

    @Override
    public int defaultSoulCost() {
        return 32;
    }

    @Override
    public int defaultCastDuration() {
        return 20;
    }

    @Override
    public int defaultSpellCooldown() {
        return 70;
    }

    @Override
    public SpellType getSpellType() {
        return SpellType.FROST;
    }

    @Override
    public List<Enchantment> acceptedEnchantments() {
        List<Enchantment> list = new ArrayList<>();
        list.add(ModEnchantments.POTENCY.get());
        list.add(ModEnchantments.RADIUS.get());
        return list;
    }

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat spellStat) {
        Vec3 eye = caster.getEyePosition(1.0F);
        Vec3 dir = caster.getViewVector(1.0F).normalize();
        Vec3 end = eye.add(dir.scale(22.0D));
        HitResult hit = level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, caster));
        Vec3 point = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        int groundY = level.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (int) point.x, (int) point.z);
        int count = 5 + level.random.nextInt(3);
        for (int i = 0; i < count; i++) {
            double ox = point.x + (level.random.nextDouble() - 0.5D) * 4.5D;
            double oz = point.z + (level.random.nextDouble() - 0.5D) * 4.5D;
            int gy = level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) ox, (int) oz);
            FallingIcicleEntity icicle = new FallingIcicleEntity(level, ox, gy + 11.0D, oz, caster);
            icicle.setTargetY(gy);
            level.addFreshEntity(icicle);
        }
        FrostPhase2Visuals.onRimefallCast(point.x, groundY, point.z, true);
        level.playSound(null, caster.blockPosition(), ModSounds.FROST_RIMEFALL_CAST.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        FrostPhase2Handler.schedule(level, 30, () -> FrostPhase2Handler.riseSpikes(level, point.x, groundY, point.z, caster));
    }
}
