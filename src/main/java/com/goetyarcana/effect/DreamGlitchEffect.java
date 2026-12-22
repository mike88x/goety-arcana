package com.goetyarcana.effect;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamGlitchEffect extends MobEffect {
    public DreamGlitchEffect() {
        super(MobEffectCategory.HARMFUL, 0xC814D8);
        addAttributeModifier(Attributes.MAX_HEALTH, "ad4e73dc-3608-479b-96d0-193efa845010", -0.15, MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ATTACK_DAMAGE, "ad4e73dc-3608-479b-96d0-193efa845011", -0.20, MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ATTACK_SPEED, "ad4e73dc-3608-479b-96d0-193efa845012", -0.15, MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, "ad4e73dc-3608-479b-96d0-193efa845013", -0.15, MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ARMOR, "ad4e73dc-3608-479b-96d0-193efa845014", -0.20, MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ARMOR_TOUGHNESS, "ad4e73dc-3608-479b-96d0-193efa845015", -0.20, MULTIPLY_TOTAL);
    }

    @Override public List<ItemStack> getCurativeItems() { return List.of(); }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        MobEffectInstance inst = event.getEffectInstance();
        if (inst.getEffect().getCategory() != MobEffectCategory.HARMFUL
                || inst.getEffect() == ModEffects.DREAM_GLITCH.get() || !player.hasEffect(ModEffects.DREAM_GLITCH.get())) return;
        // Forge posts Added before insertion. Update the incoming instance without re-entering addEffect.
        int duration = inst.isInfiniteDuration() ? -1 : (int) Math.min(Integer.MAX_VALUE, Math.round(inst.getDuration() * 1.5D));
        inst.update(new MobEffectInstance(inst.getEffect(), duration, inst.getAmplifier() + 1,
                inst.isAmbient(), inst.isVisible(), inst.showIcon()));
    }
}
