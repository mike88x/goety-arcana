package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.goetyarcana.entity.FallingIcicleEntity;
import com.goetyarcana.event.FrostPhase2Handler;
import com.goetyarcana.event.FrostPhase2Visuals;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 霜陨聚晶：环形冰刺困敌，随后主冰锥砸落碎冰。 */
public class RimefallSpell extends Spell {

    @Override
    public int defaultSoulCost() {
        return 32;
    }

    @Override
    public int defaultCastDuration() {
        return 10;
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
        Vec3 point = aimPoint(level, caster);
        FrostPhase2Handler.riseSpikes(level, point.x, point.y, point.z, caster);
        AABB ring = new AABB(point, point).inflate(2.2D, 2.0D, 2.2D);
        for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, ring)) {
            if (!enemy.isAlive() || enemy == caster || caster.isAlliedTo(enemy) || enemy.isAlliedTo(caster)
                    || enemy.position().subtract(point).horizontalDistanceSqr() > 2.2D * 2.2D) continue;
            // One light hit before freezing. Reserve the shatter bonus for the falling core.
            if (caster instanceof Player && enemy.getHealth() > 2.0F) {
                enemy.hurt(ModDamageTypes.source(level, ModDamageTypes.FROST_SPLASH, null, caster), 2.0F);
            }
            enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 3));
            enemy.setTicksFrozen(Math.min(300, enemy.getTicksFrozen() + 140));
        }
        FrostPhase2Visuals.onRimefallCast(point.x, point.y, point.z, true);
        level.playSound(null, caster.blockPosition(), ModSounds.FROST_RIMEFALL_CAST.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        int potency = spellStat.getPotency();
        FrostPhase2Handler.schedule(level, 13, () -> {
            if (caster.isRemoved() || caster.level() != level) return;
            FallingIcicleEntity core = new FallingIcicleEntity(level, point.x, point.y + 12.0D, point.z, caster);
            core.setRimefallTarget(point.y, potency);
            level.addFreshEntity(core);
        });
    }

    private static Vec3 aimPoint(ServerLevel level, LivingEntity caster) {
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getViewVector(1.0F).scale(22.0D));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster));
        Vec3 point = hit.getLocation();
        if (hit.getType() == HitResult.Type.BLOCK) {
            if (hit.getDirection() == Direction.UP) return point;
            // A side hit on a ledge should land on its top, not on a roof above it.
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            if (hit.getDirection().getAxis().isHorizontal()) {
                Vec3 inside = point.subtract(normal.scale(0.01D));
                Vec3 top = new Vec3(inside.x, hit.getBlockPos().getY() + 1.001D, inside.z);
                BlockHitResult surface = level.clip(new ClipContext(top, inside.add(0, -0.01D, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                if (surface.getType() == HitResult.Type.BLOCK && surface.getBlockPos().equals(hit.getBlockPos())
                        && surface.getDirection() == Direction.UP) return surface.getLocation();
            }
            point = point.add(normal.scale(0.05D));
        }
        // Walls, ceilings and empty crosshairs use the nearest floor below the ray.
        BlockHitResult floor = level.clip(new ClipContext(point, point.add(0, -22, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return floor.getType() == HitResult.Type.MISS ? point : floor.getLocation();
    }
}
