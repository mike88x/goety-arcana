package com.goetyarcana.combat;

import com.goetyarcana.registry.ModItems;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 灵魂套的公共逻辑：四件套判定、额外心的存取、灵魂能量读写。
 */
public final class SoulArmor {

    /** 额外心数量（每颗 = 2 点血，最多 20 颗）。 */
    public static final String HEARTS_TAG = "goetyarcana.soul_hearts";
    public static final String SHIELD_TAG = "goetyarcana.soul_shield";
    public static final int MAX_HEARTS = 10;
    /** 满血时每 2 秒 +1 颗心，消耗 100 灵魂。 */
    public static final int HEART_COST = 100;
    public static final int HEART_INTERVAL = 40;
    /** 自愈：每点血消耗的灵魂。 */
    public static final int REGEN_SOUL_COST = 25;

    /** 额外心的最大生命修饰器。 */
    private static final java.util.UUID HEART_MODIFIER = java.util.UUID.fromString(
            "9b1f4a52-6a2e-4f18-9c3d-3f6c1a7e8d21");

    private SoulArmor() {
    }

    public static boolean isPiece(ItemStack stack) {
        Item item = stack.getItem();
        return item == ModItems.SOUL_HELMET.get() || item == ModItems.SOUL_CHESTPLATE.get()
                || item == ModItems.SOUL_LEGGINGS.get() || item == ModItems.SOUL_BOOTS.get();
    }

    public static boolean isFullSet(Player player) {
        return isPiece(player.getItemBySlot(EquipmentSlot.HEAD))
                && isPiece(player.getItemBySlot(EquipmentSlot.CHEST))
                && isPiece(player.getItemBySlot(EquipmentSlot.LEGS))
                && isPiece(player.getItemBySlot(EquipmentSlot.FEET));
    }

    public static int hearts(Player player) {
        return player.getPersistentData().getInt(HEARTS_TAG);
    }

    public static void setHearts(Player player, int value) {
        int clamped = net.minecraft.util.Mth.clamp(value, 0, MAX_HEARTS);
        float pool = clamped * shieldPerHeart(player);
        player.getPersistentData().putFloat(SHIELD_TAG, pool);
        player.getPersistentData().putInt(HEARTS_TAG, clamped);
        syncHearts(player);
        applyHeartModifier(player, clamped);
    }

    /** 浮点护盾池增加值（生心 / 灵纱回心）。 */
    public static void addShield(Player player, float amount) {
        if (amount <= 0.0F) {
            return;
        }
        float sph = shieldPerHeart(player);
        float max = maxHearts(player) * sph;
        float cur = shield(player);
        float next = Math.min(max, cur + amount);
        player.getPersistentData().putFloat(SHIELD_TAG, next);
        int display = next <= 0.0F ? 0 : Math.max(1, net.minecraft.util.Mth.ceil(next / sph));
        player.getPersistentData().putInt(HEARTS_TAG, display);
        syncHearts(player);
    }

    private static void syncHearts(Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            com.goetyarcana.network.ModNetwork.sendSoulHearts(serverPlayer.serverLevel(), player,
                    player.getPersistentData().getInt(HEARTS_TAG));
        }
    }

    /** 兼容旧代码：现在不再改最大生命，改为伤害吸收式的灵魂护盾。 */
    public static void applyHeartModifier(Player player, int hearts) {
        // 什么都不做
    }

    /** 当前魂能对应的灵心上限（5~10 颗）。 */
    public static int maxHearts(Player player) {
        int soul = soulEnergy(player);
        if (soul >= 2000) {
            return 10;
        }
        if (soul <= 500) {
            return 5;
        }
        return (int) Math.min(10, 5 + Math.floor((soul - 500) / 300.0D));
    }

    /** 单颗灵心的护盾厚度：总护盾守恒约 30 点。 */
    public static float shieldPerHeart(Player player) {
        return 30.0F / Math.max(1, maxHearts(player));
    }

    public static boolean hardened(Player player) {
        return maxHearts(player) <= 6;
    }

    /** 灵魂护盾点数（浮点池，守恒 30 点）。 */
    public static float shield(Player player) {
        float stored = player.getPersistentData().getFloat(SHIELD_TAG);
        if (stored <= 0.0F && hearts(player) > 0) {
            return hearts(player) * shieldPerHeart(player);
        }
        return Math.min(stored,
                maxHearts(player) * shieldPerHeart(player));
    }

    /** 用浮点护盾池吸收伤害，返回剩下的伤害（不再 Math.ceil 吞伤）。 */
    public static float absorb(Player player, float amount) {
        float sph = Math.max(0.5F, shieldPerHeart(player));
        float cur = shield(player);
        if (cur <= 0.0F) {
            return amount;
        }
        float absorbed = Math.min(cur, amount);
        float left = Math.max(0.0F, cur - absorbed);
        player.getPersistentData().putFloat(SHIELD_TAG, left);
        int display = left <= 0.0F ? 0 : Math.max(1, net.minecraft.util.Mth.ceil(left / sph));
        player.getPersistentData().putInt(HEARTS_TAG, display);
        syncHearts(player);
        return amount - absorbed;
    }

    public static int soulEnergy(Player player) {
        return player.getCapability(
                        com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider.CAPABILITY)
                .map(com.Polarice3.Goety.common.capabilities.soulenergy.ISoulEnergy::getSoulEnergy)
                .orElse(0);
    }

    /** 直接增加灵魂能量（群魂汲取等返还手段）。 */
    public static void addSoul(Player player, int amount) {
        if (amount <= 0) {
            return;
        }
        player.getCapability(
                        com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider.CAPABILITY)
                .ifPresent(energy -> {
                    energy.setSoulEnergy(energy.getSoulEnergy() + amount);
                    if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                        com.goetyarcana.network.ModNetwork.sendSoulEnergy(serverPlayer, energy.getSoulEnergy());
                    }
                });
    }

    /** 直接设定灵魂能量（dev 配装用，避免累加到离谱数值）。 */
    public static void setSoul(Player player, int amount) {
        player.getCapability(
                        com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider.CAPABILITY)
                .ifPresent(energy -> {
                    energy.setSoulEnergy(Math.max(0, amount));
                    if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                        com.goetyarcana.network.ModNetwork.sendSoulEnergy(serverPlayer,
                                energy.getSoulEnergy());
                    }
                });
    }

    public static boolean spendSoul(Player player, int amount) {
        // 灵魂溢流：期间所有灵魂消耗全部免除
        if (player.hasEffect(com.goetyarcana.registry.ModEffects.SOUL_OVERFLOW.get())) {
            return true;
        }
        var optional = player.getCapability(
                com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider.CAPABILITY);
        if (optional.resolve().isEmpty()) {
            return false;
        }
        var energy = optional.resolve().get();
        if (energy.getSoulEnergy() < amount) {
            return false;
        }
        energy.setSoulEnergy(energy.getSoulEnergy() - amount);
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            com.goetyarcana.network.ModNetwork.sendSoulEnergy(serverPlayer, energy.getSoulEnergy());
        }
        return true;
    }

    /**
     * 身上是否有可用的「复活类」物品（Goety 的灵魂方舟 / 哀嚎之魂 / 烈焰头盔等）。
     * 有的话让复活先触发，灵魂形态作为最后手段。
     */
    public static boolean hasReviveItem(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.isEmpty()) {
                continue;
            }
            String name = stack.getItem().getClass().getName();
            if (name.startsWith("com.Polarice3.Goety.common.items.revive")) {
                return true;
            }
            var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id != null && (id.getPath().contains("soul_jar")
                    || id.getPath().contains("howling_soul")
                    || id.getPath().contains("totem_of_souls"))) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            String name = stack.getItem().getClass().getName();
            if (!stack.isEmpty() && name.startsWith("com.Polarice3.Goety.common.items.revive")) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSoulForm(Player player) {
        return player.hasEffect(com.goetyarcana.registry.ModEffects.SOUL_FORM.get());
    }

    /** dev 触发的灵魂形态不致死（方便测试特效）。 */
    public static final String DEV_SOUL_FORM_TAG = "goetyarcana.dev_soul_form";

    public static void giveSoulForm(Player player) {
        giveSoulForm(player, false);
    }

    public static void giveSoulForm(Player player, boolean dev) {
        com.goetyarcana.log.ArcanaLog.info(
                com.goetyarcana.log.ArcanaLog.Cat.ARMOR, "soul form start for %s", player.getGameProfile().getName());
        if (dev) {
            player.getPersistentData().putBoolean(DEV_SOUL_FORM_TAG, true);
        }
        player.addEffect(new MobEffectInstance(com.goetyarcana.registry.ModEffects.SOUL_FORM.get(),
                com.goetyarcana.effect.SoulFormEffect.DURATION, 0, false, true, true));
    }
}
