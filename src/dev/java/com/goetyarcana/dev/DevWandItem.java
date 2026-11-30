package com.goetyarcana.dev;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/**
 * 开发者法杖：右键打开调试面板。
 *
 * <p>只在 dev 构建存在；面板里的按钮实质是向服务端发送
 * {@code /goetyarcana dev ...} 命令（需要 OP 2）。</p>
 */
public class DevWandItem extends Item {

    public DevWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> com.goetyarcana.dev.client.DevClientHooks::openPanel);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public Component getName(ItemStack stack) {
        // dev 资源不覆盖语言文件（会整份替换正式 lang），所以名字直接写在这里
        return Component.literal("开发者法杖 / Dev Wand");
    }
}
