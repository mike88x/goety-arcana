package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 三条冰霜附魔：霜刃 / 碎冰 / 踏雪疾行。 */
public final class ModEnchantments {

    public static final DeferredRegister<Enchantment> ENCHANTMENTS =
            DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<Enchantment> FROSTBRAND = ENCHANTMENTS.register("frostbrand",
            () -> new Enchantment(Enchantment.Rarity.UNCOMMON, EnchantmentCategory.WEAPON,
                    new EquipmentSlot[]{EquipmentSlot.MAINHAND}) {
                @Override
                public int getMaxLevel() {
                    return 3;
                }

                @Override
                public boolean isTreasureOnly() {
                    return false;
                }
            });

    public static final RegistryObject<Enchantment> SHATTERSTRIKE = ENCHANTMENTS.register("shatterstrike",
            () -> new Enchantment(Enchantment.Rarity.UNCOMMON, EnchantmentCategory.WEAPON,
                    new EquipmentSlot[]{EquipmentSlot.MAINHAND}) {
                @Override
                public int getMaxLevel() {
                    return 3;
                }
            });

    public static final RegistryObject<Enchantment> SNOWSTRIDER = ENCHANTMENTS.register("snowstrider",
            () -> new Enchantment(Enchantment.Rarity.UNCOMMON, EnchantmentCategory.ARMOR_FEET,
                    new EquipmentSlot[]{EquipmentSlot.FEET}) {
                @Override
                public int getMaxLevel() {
                    return 2;
                }
            });

    private ModEnchantments() {
    }
}
