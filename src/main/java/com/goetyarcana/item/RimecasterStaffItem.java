package com.goetyarcana.item;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.items.magic.DarkStaff;
import com.goetyarcana.event.FrostPhase2Visuals;
import com.goetyarcana.event.PermafrostDomainManager;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** 凛冬寒晶杖：寒冰法杖，潜行右键展开「永冬寒域」。 */
public class RimecasterStaffItem extends DarkStaff {

    public RimecasterStaffItem() {
        super(new Properties().stacksTo(1), 1.0D, SpellType.FROST);
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new com.Polarice3.Goety.common.items.magic.DarkWand.DarkWandClient() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.goetyarcana.client.renderer.RimecasterStaffRenderer.getInstance();
            }
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND) {
            if (level.isClientSide()) {
                return InteractionResultHolder.success(stack);
            }
            if (player instanceof ServerPlayer sp && level instanceof ServerLevel server) {
                long now = server.getGameTime();
                long ready = sp.getPersistentData().getLong("goetyarcana.permafrost_cd");
                if (now < ready) {
                    if (ready - now > 780L) return InteractionResultHolder.fail(stack);
                    sp.displayClientMessage(Component.translatable(
                            "message.goetyarcana.permafrost.cooling"), true);
                    return InteractionResultHolder.fail(stack);
                }
                if (!com.goetyarcana.combat.SoulArmor.spendSoul(sp, 120)) {
                    sp.displayClientMessage(Component.translatable(
                            "message.goetyarcana.permafrost.no_soul"), true);
                    return InteractionResultHolder.fail(stack);
                }
                sp.getPersistentData().putLong("goetyarcana.permafrost_cd", now + 800L);
                int id = PermafrostDomainManager.create(server, sp.getX(), sp.getY(), sp.getZ(), sp.getUUID());
                FrostPhase2Visuals.onPermafrostDomainStart(id, sp.getX(), sp.getY(), sp.getZ(), 13.0F, 280);
                server.playSound(null, sp.blockPosition(),
                        ModSounds.FROST_PERMAFROST_DOMAIN_OPEN.get(), SoundSource.PLAYERS, 1.2F, 1.0F);
                return InteractionResultHolder.success(stack);
            }
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.goetyarcana.rimecaster_staff.line1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.goetyarcana.rimecaster_staff.line2").withStyle(ChatFormatting.DARK_AQUA));
    }
}
