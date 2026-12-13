package com.goetyarcana.item;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 带自定义贴图的盔甲：材质来自原版（先做样子），贴图路径改成
 * {@code goetyarcana:textures/models/armor/<set>_layer_1|2.png}。
 */
public class ArcanaArmorItem extends ArmorItem {

    private final String set;

    public ArcanaArmorItem(ArmorMaterial material, Type type, Properties properties, String set) {
        super(material, type, properties);
        this.set = set;
    }

    /** 套装名：void / soul。 */
    public String armorSet() {
        return this.set;
    }

    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(
            net.minecraft.world.entity.EquipmentSlot slot) {
        var base = super.getDefaultAttributeModifiers(slot);
        if (slot != this.getType().getSlot()) {
            return base;
        }
        if ("soul".equals(this.armorSet())) {
            float extra = switch (this.getType()) {
                case HELMET -> 1.0F;
                case CHESTPLATE -> 3.0F;
                case LEGGINGS -> 2.0F;
                case BOOTS -> 1.0F;
            };
            if (extra <= 0.0F) {
                return base;
            }
            var soulModifiers = com.google.common.collect.LinkedHashMultimap.create(base);
            soulModifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            java.util.UUID.fromString("c5e1a7b2-3d94-4f68-8a17-6b2c9d4e1f37"),
                            "goetyarcana:soul_toughness_item" + slot.getName(), extra,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
            return soulModifiers;
        }
        if (!"void".equals(this.armorSet())) {
            return base;
        }
        // 虚空套逐件：韧性 8/14/10/8，击退抗性 20%
        float toughness = switch (this.getType()) {
            case HELMET -> 8.0F;
            case CHESTPLATE -> 14.0F;
            case LEGGINGS -> 10.0F;
            case BOOTS -> 8.0F;
        };
        var modifiers = com.google.common.collect.LinkedHashMultimap.create(base);
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        java.util.UUID.fromString("6f1d3a84-2c5e-4b17-9d3a-8e2b4c6f1a55"),
                        "goetyarcana:void_toughness_item" + slot.getName(), toughness,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        java.util.UUID.fromString("a2c7e519-4f8b-4d63-8e1a-5b9c3d7f2e48"),
                        "goetyarcana:void_knockback_item" + slot.getName(), 0.2D,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        return modifiers;
    }

    /** 只有灵魂胸甲 + 穿齐灵魂套才能滑翔（原版鞘翅式起飞，无烟花加速）。 */
    @Override
    public boolean canElytraFly(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        return "soul".equals(this.armorSet())
                && this.getType() == Type.CHESTPLATE
                && entity instanceof net.minecraft.world.entity.player.Player player
                && com.goetyarcana.combat.SoulArmor.isFullSet(player);
    }

    /** 每 tick 扣 2 灵魂；扣不动就结束滑翔（不掉耐久）。 */
    @Override
    public boolean elytraFlightTick(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, int flightTicks) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player player)) {
            return false;
        }
        if (player.getAbilities().instabuild || player.isSpectator()) {
            return true;
        }
        // 每 2 tick 只扣 1 灵魂（降耗 75%）
        if (flightTicks % 2 != 0) {
            return true;
        }
        if (com.goetyarcana.combat.SoulArmor.spendSoul(player, 1)) {
            return true;
        }
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.SLOW_FALLING, 80, 0, false, true, true));
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
    }


    @Override
    public void initializeClient(java.util.function.Consumer<
            net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            private net.minecraft.client.model.Model cached;

            private net.minecraft.client.model.Model build() {
                var models = net.minecraft.client.Minecraft.getInstance().getEntityModels();
                if ("void".equals(set)) {
                    return new com.goetyarcana.client.VoidArmorModel(
                            models.bakeLayer(com.goetyarcana.client.VoidArmorModel.LAYER));
                }
                if ("soul".equals(set)) {
                    return new com.goetyarcana.client.SoulArmorModel(
                            models.bakeLayer(com.goetyarcana.client.SoulArmorModel.LAYER));
                }
                return null;
            }

            @Override
            public net.minecraft.client.model.Model getGenericArmorModel(
                    net.minecraft.world.entity.LivingEntity entity,
                    ItemStack stack,
                    EquipmentSlot slot,
                    net.minecraft.client.model.HumanoidModel<?> original) {
                if (cached == null) {
                    cached = build();
                }
                if (!(cached instanceof net.minecraft.client.model.HumanoidModel<?> humanoid)) {
                    return original;
                }
                @SuppressWarnings("unchecked")
                var model = (net.minecraft.client.model.HumanoidModel<
                        net.minecraft.world.entity.LivingEntity>) humanoid;
                if (original != null) {
                    @SuppressWarnings("unchecked")
                    var source = (net.minecraft.client.model.HumanoidModel<
                            net.minecraft.world.entity.LivingEntity>) original;
                    source.copyPropertiesTo(model);
                }
                com.goetyarcana.client.ArmorPartMask.apply(model, set, slot);
                // 盔甲层不一定调用 setupAnim，这里手动推一次披风物理
                if (model instanceof com.goetyarcana.client.VoidArmorModel voidModel) {
                    voidModel.applyCapePhysics(entity,
                            net.minecraft.client.Minecraft.getInstance().getFrameTime());
                } else if (model instanceof com.goetyarcana.client.SoulArmorModel soulModel) {
                    soulModel.applyCapePhysics(entity,
                            net.minecraft.client.Minecraft.getInstance().getFrameTime());
                }
                return model;
            }
        });
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        // 穿 Goety 长袍时，长袍会盖住腿；这时护腿改用透明层，避免两层布面穿模闪面
        // 盔甲贴图是实体贴图（不走图集动画），所以用「按 tick 换图」实现符文呼吸：
        // 4 张 *_armor_model_0..3.png，每 10 tick 换一张，一轮 40 tick（与 Gemini 的 frametime 10 对齐）。
        int phase = 0;
        if (entity != null) {
            phase = (entity.tickCount / 10) % 8;
        }
        return new ResourceLocation(GoetyArcanaMod.MOD_ID,
                "textures/models/armor/" + this.set + "_armor_model_" + phase + ".png").toString();
    }
}
