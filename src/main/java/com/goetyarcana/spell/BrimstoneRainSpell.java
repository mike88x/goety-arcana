package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.goetyarcana.BrimstoneRainBalance;
import com.goetyarcana.combat.CombatAllies;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 硫火暴雨聚晶：吟唱 5 秒后朝准星方向抛射 10–20 枚狱火陨弹（带重力）。
 *
 * <p>穿「不洁长袍 + 不洁帽」时升级成狱火版本（伤害 12、弹体更暗绯）。</p>
 */
public class BrimstoneRainSpell extends Spell {

    @Override
    public int defaultSoulCost() {
        return BrimstoneRainBalance.SOUL_COST;
    }

    @Override
    public int defaultCastDuration() {
        return BrimstoneRainBalance.CAST_DURATION;
    }

    @Override
    public int defaultSpellCooldown() {
        return BrimstoneRainBalance.COOLDOWN;
    }

    @Override
    public SpellType getSpellType() {
        return SpellType.NETHER;
    }

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat spellStat) {
        boolean unholy = isUnholyRobe(caster);
        Vec3 eye = caster.getEyePosition(1.0F);
        Vec3 look = caster.getViewVector(1.0F);

        // 准星落点：视线 32 格内最近的实体/方块，打不到就取 32 格处
        Vec3 aim = eye.add(look.scale(32.0D));
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(
                caster, entity -> entity instanceof LivingEntity && !CombatAllies.isAlly(caster, entity), 32.0D);
        if (hit != null) {
            aim = hit.getLocation();
        }

        int min = unholy
                ? BrimstoneRainBalance.UNHOLY_MIN_FIREBALLS
                : BrimstoneRainBalance.MIN_FIREBALLS;
        int max = unholy
                ? BrimstoneRainBalance.UNHOLY_MAX_FIREBALLS
                : BrimstoneRainBalance.MAX_FIREBALLS;
        int count = level.random.nextInt(max - min + 1) + min;
        // 交给控制器实体：每 2 tick 一发，打满整个弹数
        level.addFreshEntity(new com.goetyarcana.entity.BrimstoneRainEntity(
                level, caster, aim, count, unholy));
        this.playSound(level, caster, 1.0F, 0.8F);
    }

    /** 蓄力粒子：只留细小火星，避免原来的橙黄大长条贴脸。 */
    @Override
    public void useParticle(net.minecraft.world.level.Level level,
                            LivingEntity caster, ItemStack staff) {
        if (!level.isClientSide) {
            return;
        }
        var random = level.random;
        Vec3 look = caster.getViewVector(1.0F);
        for (int i = 0; i < 2; i++) {
            double dist = 0.8D + random.nextDouble() * 0.6D;
            double x = caster.getX() + look.x * dist + (random.nextDouble() - 0.5D) * 0.25D;
            double y = caster.getEyeY() - 0.15D + look.y * dist
                    + (random.nextDouble() - 0.5D) * 0.20D;
            double z = caster.getZ() + look.z * dist + (random.nextDouble() - 0.5D) * 0.25D;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_FLAME,
                    x, y, z, 0.0D, 0.01D, 0.0D);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA,
                    caster.getX() + look.x * 1.0D,
                    caster.getEyeY() - 0.2D + look.y * 1.0D,
                    caster.getZ() + look.z * 1.0D,
                    0.0D, 0.0D, 0.0D);
        }
    }

    /** 不洁长袍 + 不洁帽同时在身上。 */
    private static boolean isUnholyRobe(LivingEntity caster) {
        if (!(caster instanceof Player player)) {
            return false;
        }
        if (com.goetyarcana.combat.OmniforgeGear.coronationRobe(player)) return true;
        try {
            return com.goetyarcana.compat.CuriosAmulet.isWorn(player,
                            com.Polarice3.Goety.common.items.ModItems.UNHOLY_ROBE.get())
                    && com.goetyarcana.compat.CuriosAmulet.isWorn(player,
                            com.Polarice3.Goety.common.items.ModItems.UNHOLY_HAT.get());
        } catch (Throwable ignored) {
            return false;
        }
    }
}
