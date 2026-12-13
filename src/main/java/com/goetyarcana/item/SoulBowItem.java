package com.goetyarcana.item;

import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.entity.SoulArrowEntity;
import com.goetyarcana.entity.SoulPhoenixEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 灵魂长弓。
 *
 * <p>5 档蓄力（物品模型按 pull 0 / 0.45 / 0.78 / 0.98 换贴图）；
 * 穿齐灵魂套并且<b>满蓄</b>时，松开不再射箭，而是放出 {@link SoulPhoenixEntity}
 * （飞行 10 秒，掠过敌人施加惩戒、掠过盟友施加恩赐）。未穿齐/未满蓄时按普通弓发射。</p>
 */
public class SoulBowItem extends BowItem {

    /** 满蓄所需 tick（`pull` 属性的分母必须与它一致）。 */
    public static final int FULL_CHARGE_TICKS = 26;

    public SoulBowItem(Properties properties) {
        super(properties);
    }

    public static float charge(ItemStack stack, Player player) {
        if (!player.isUsingItem() || player.getUseItem() != stack) {
            return 0.0F;
        }
        int used = stack.getUseDuration() - player.getUseItemRemainingTicks();
        if (player.isFallFlying()) {
            used = (int) (used * 1.2F);
        }
        return Mth.clamp(used / (float) FULL_CHARGE_TICKS, 0.0F, 1.0F);
    }

    /** 一支灵魂箭消耗的灵魂能量。 */
    public static final int SOUL_ARROW_COST = 20;
    /** 放一次灵魂凤凰消耗的灵魂能量。 */
    public static final int PHOENIX_COST = 100;

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int used = this.getUseDuration(stack) - timeLeft;
        float charge = Mth.clamp(used / (float) FULL_CHARGE_TICKS, 0.0F, 1.0F);
        if (level.isClientSide) {
            return;
        }

        // 1) 灵魂形态：无论如何都放凤凰（蓄力只影响手感）
        if (SoulArmor.hasSoulForm(player)) {
            spawnPhoenix(level, player, stack, true);
            return;
        }

        // 2) 满蓄 + 穿齐灵魂套：放凤凰（8 秒冷却）
        long phoenixCd = player.getPersistentData().getLong("goetyarcana.phoenix_cd");
        if (charge >= 1.0F && SoulArmor.isFullSet(player)
                && player.level().getGameTime() >= phoenixCd
                && SoulArmor.spendSoul(player, PHOENIX_COST)) {
            player.getPersistentData().putLong("goetyarcana.phoenix_cd",
                    player.level().getGameTime() + 160L);
            spawnPhoenix(level, player, stack, false);
            return;
        }

        // 3) 灵魂箭：消耗 1 支箭 + 灵魂能量，把普通箭换成灵魂箭
        ItemStack ammo = player.getProjectile(stack);
        boolean hasAmmo = !ammo.isEmpty() || player.getAbilities().instabuild;
        if (hasAmmo && SoulArmor.spendSoul(player, SOUL_ARROW_COST)) {
            if (!player.getAbilities().instabuild && !ammo.isEmpty()) {
                ammo.shrink(1);
            }
            SoulArrowEntity arrow = new SoulArrowEntity(level, player);
            float power = Math.max(0.25F, charge);
            arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, power * 3.4F, 1.0F);
            int pow = net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                    net.minecraft.world.item.enchantment.Enchantments.POWER_ARROWS, stack);
            arrow.setBaseDamage(2.0D + power * 8.0D + (pow > 0 ? 0.5D + 0.5D * pow : 0.0D));
            arrow.setPierceLevel((byte) 2);
            level.addFreshEntity(arrow);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 0.9F, 1.35F);
            stack.hurtAndBreak(1, player, broken -> broken.broadcastBreakEvent(player.getUsedItemHand()));
            return;
        }

        // 4) 什么都没有：退回普通箭
        super.releaseUsing(stack, level, entity, timeLeft);
    }

    private void spawnPhoenix(Level level, Player player, ItemStack stack, boolean free) {
        int cap = SoulArmor.hasSoulForm(player) ? 2 : 1;
        long alive = level.getEntitiesOfClass(SoulPhoenixEntity.class,
                player.getBoundingBox().inflate(64.0D),
                p -> p.getOwner() == player).size();
        if (alive >= cap) {
            return;
        }
        SoulPhoenixEntity phoenix = new SoulPhoenixEntity(level, player);
        level.addFreshEntity(phoenix);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                com.goetyarcana.registry.ModSounds.SOUL_PHOENIX_CRY.get(),
                SoundSource.PLAYERS, 1.2F, 1.0F);
        if (!player.getAbilities().instabuild) {
            stack.hurtAndBreak(1, player, broken -> broken.broadcastBreakEvent(player.getUsedItemHand()));
        }
        com.goetyarcana.log.ArcanaLog.info(com.goetyarcana.log.ArcanaLog.Cat.COMBAT,
                "soul phoenix released by %s (soulForm=%s)", player.getGameProfile().getName(),
                SoulArmor.hasSoulForm(player));
    }
}