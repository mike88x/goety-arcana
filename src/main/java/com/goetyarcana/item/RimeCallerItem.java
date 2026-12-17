package com.goetyarcana.item;

import com.goetyarcana.event.BlizzardSavedData;
import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** 凛冬唤雪晶：寒冷群系右键开启暴风雪（5 分钟）。 */
public class RimeCallerItem extends Item {

    public RimeCallerItem() {
        super(new Item.Properties().stacksTo(16));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.pass(stack);
        }
        BlockPos pos = player.blockPosition();
        boolean cold = level.getBiome(pos).value().coldEnoughToSnow(pos);
        if (!cold) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.blizzard.wrong_biome"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (BlizzardSavedData.isActive(server)) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.blizzard.already_active"), true);
            return InteractionResultHolder.fail(stack);
        }
        BlizzardSavedData.start(server, 6000);
        FrostEliteVisuals.onRimeCallerActivate(player.getX(), player.getY(),
                player.getZ());
        server.playSound(null, pos, ModSounds.FROST_RIME_CALLER_ACTIVATE.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.goetyarcana.rime_caller.line1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.goetyarcana.rime_caller.line2").withStyle(ChatFormatting.DARK_AQUA));
    }
}
