package com.goetyarcana.spell;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.goetyarcana.BrimstoneRainBalance;
import com.goetyarcana.entity.InfernalFireballEntity;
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
                caster, entity -> entity != caster && entity instanceof LivingEntity, 32.0D);
        if (hit != null) {
            aim = hit.getLocation();
        }

        int count = level.random.nextInt(
                BrimstoneRainBalance.MAX_FIREBALLS - BrimstoneRainBalance.MIN_FIREBALLS + 1)
                + BrimstoneRainBalance.MIN_FIREBALLS;
        // 持续发射：每 2 tick 抛一枚，射完为止
        var server = level.getServer();
        for (int i = 0; i < count; i++) {
            int delay = i * 2;
            Vec3 spawnBase = eye.add(look.scale(0.6D));
            Vec3 aimPoint = aim;
            server.tell(new net.minecraft.server.TickTask(level.getServer().getTickCount() + delay, () -> {
                Vec3 spawn = spawnBase.add(
                        (level.random.nextDouble() - 0.5D) * 0.5D,
                        (level.random.nextDouble() - 0.5D) * 0.4D,
                        (level.random.nextDouble() - 0.5D) * 0.5D);
                Vec3 dir = aimPoint.subtract(spawn);
                double len = dir.length();
                if (len < 1.0E-4D) {
                    return;
                }
                Vec3 shot = dir.normalize().scale(1.15D).add(
                        (level.random.nextDouble() - 0.5D) * 0.10D,
                        (level.random.nextDouble() - 0.5D) * 0.06D,
                        (level.random.nextDouble() - 0.5D) * 0.10D);
                if (caster.isRemoved() || !caster.isAlive()) {
                    return;
                }
                level.addFreshEntity(new InfernalFireballEntity(level, caster, spawn, shot, unholy));
            }));
        }
        this.playSound(level, caster, 1.0F, 0.8F);
    }

    /** 不洁长袍 + 不洁帽同时在身上。 */
    private static boolean isUnholyRobe(LivingEntity caster) {
        if (!(caster instanceof Player player)) {
            return false;
        }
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
