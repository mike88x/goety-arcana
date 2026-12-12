package com.goetyarcana.item;

import com.goetyarcana.event.ShriekPhase3Visuals;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 骸啸裂颚：活体异形武器。
 * <ul>
 *   <li>左键：5.5 格断面鞭刃（由事件处理器延长攻击距离）；</li>
 *   <li>短按右键：反折骸骨臂炮，发射穿透魂啸弹；</li>
 *   <li>长按右键：可移动肋骨魂盾，格挡后充能；</li>
 *   <li>举盾左键：尖锥冲撞。</li>
 * </ul>
 */
public class ShriekmawItem extends SwordItem {

    public static final String CHARGED = "shriekmaw_charged";
    public static final String BASH_READY = "shriekmaw_bash_ready";

    public ShriekmawItem() {
        super(Tiers.NETHERITE, 7, -2.2F, new Properties().durability(2031));
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.goetyarcana.client.renderer.ShriekmawItemRenderer.getInstance();
            }
        });
    }

    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(
            net.minecraft.world.entity.EquipmentSlot slot) {
        var base = super.getDefaultAttributeModifiers(slot);
        if (slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND) {
            var builder = com.google.common.collect.ImmutableMultimap
                    .<net.minecraft.world.entity.ai.attributes.Attribute,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier>builder();
            builder.putAll(base);
            builder.put(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get(),
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            java.util.UUID.fromString("e4c5d6f7-8a9b-4c0d-9e1f-2a3b4c5d6e7f"),
                            "goetyarcana:shriekmaw_reach", 2.5D,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
            return builder.build();
        }
        return base;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remaining) {
        if (!(living instanceof Player player) || level.isClientSide()) {
            return;
        }
        if (player.tickCount % 5 == 0) {
            ShriekPhase3Visuals.syncShriekmawState(player.getId(),
                    ShriekPhase3Visuals.WEAPON_STATE_SHIELD,
                    stack.getOrCreateTag().getBoolean(CHARGED), 6);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeLeft) {
        if (!(living instanceof Player player) || level.isClientSide()) {
            return;
        }
        int used = this.getUseDuration(stack) - timeLeft;
        boolean charged = stack.getOrCreateTag().getBoolean(CHARGED);
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition().subtract(0, 0.15D, 0);
        if (used < 6) {
            // 短按：臂炮
            ShriekPhase3Visuals.triggerShriekmawCannon(player.getId(),
                    eye.x, eye.y, eye.z, look.x, look.y, look.z, charged);
            level.playSound(null, player.blockPosition(),
                    ModSounds.SHRIEKMAW_CANNON.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            fireSonicBolt(player, eye, look, charged);
            if (charged) {
                stack.getOrCreateTag().putBoolean(CHARGED, false);
            }
        } else {
            ShriekPhase3Visuals.syncShriekmawState(player.getId(),
                    ShriekPhase3Visuals.WEAPON_STATE_IDLE, false, 6);
        }
    }

    private static void fireSonicBolt(Player player, Vec3 eye, Vec3 look, boolean charged) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel server)) {
            return;
        }
        double range = 16.0D;
        Vec3 end = eye.add(look.scale(range));
        var hit = server.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        double limit = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                ? range : Math.sqrt(hit.getLocation().distanceToSqr(eye));
        float damage = charged ? 18.0F : 10.0F;
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(range), e -> e != player && e.isAlive())) {
            Vec3 to = victim.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > range || dist > limit + 2.0D) {
                continue;
            }
            if (to.normalize().dot(look) < 0.92D) {
                continue;
            }
            victim.invulnerableTime = 0;
            victim.hurt(server.damageSources().magic(), damage);
            if (charged) {
                victim.push(look.x * 0.9D, 0.3D, look.z * 0.9D);
                victim.hurtMarked = true;
            }
            if (victim instanceof com.goetyarcana.entity.ShriekAmalgamEntity amalgam) {
                amalgam.onCannonHit();
            }
        }
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean played = super.hurtEnemy(stack, target, attacker);
        if (attacker instanceof Player player && !player.level().isClientSide()) {
            Vec3 look = player.getLookAngle();
            Vec3 eye = player.getEyePosition().subtract(0, 0.15D, 0);
            ShriekPhase3Visuals.triggerShriekmawWhip(player.getId(),
                    eye.x, eye.y, eye.z, look.x, look.y, look.z,
                    stack.getOrCreateTag().getBoolean(CHARGED));
        }
        return played;
    }
}
