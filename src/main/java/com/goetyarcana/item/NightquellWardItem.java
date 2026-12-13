package com.goetyarcana.item;

import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.event.ShriekPhase4Visuals;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** 静谧镇夜瓶：驱散当夜尖啸之夜，或压制未来 4 个自然日。 */
public class NightquellWardItem extends Item {

    public NightquellWardItem() {
        super(new Item.Properties().stacksTo(16));
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 24;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity living) {
        if (!(level instanceof ServerLevel server) || !(living instanceof Player player)) {
            return stack;
        }
        boolean shriekNight = ShriekNightManager.isActive(server);
        if (shriekNight) {
            ShriekNightManager.stop(server, false);
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.nightquell_ward.dispelled"), true);
        } else {
            ShriekNightManager.suppressForDays(server, 4);
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.nightquell_ward.warded"), true);
        }
        ShriekPhase4Visuals.triggerNightquellDome(player.getX(), player.getY(), player.getZ(),
                shriekNight);
        server.playSound(null, player.blockPosition(), ModSounds.NIGHTQUELL_WARD_USE.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!player.isCreative()) {
            stack.shrink(1);
            player.getCooldowns().addCooldown(this, 40);
        }
        return stack;
    }
}
