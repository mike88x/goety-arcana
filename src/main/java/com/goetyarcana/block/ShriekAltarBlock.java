package com.goetyarcana.block;

import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 悲鸣石碑：尖啸之夜祭坛的核心。
 *
 * <p>结构（以石碑为 center）：</p>
 * <ul>
 *   <li>y-1 的 5×5 底座：深板岩砖系；</li>
 *   <li>(±2, y..y+1, ±2) 8 根怨纹石柱；</li>
 *   <li>(±2, y+2, ±2) 4 座幽鸣火盆。</li>
 * </ul>
 */
public class ShriekAltarBlock extends Block {

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public ShriekAltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        boolean night = !server.isDay();

        String missing = missingPart(server, pos);
        if (missing != null) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.missing." + missing), true);
            return InteractionResult.CONSUME;
        }
        if (!night) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.daytime"), true);
            return InteractionResult.CONSUME;
        }
        if (stack.getItem() != Items.ECHO_SHARD && !player.isCreative()) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.echo"), true);
            return InteractionResult.CONSUME;
        }
        if (ShriekNightManager.isActive(server)) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.active"), true);
            return InteractionResult.CONSUME;
        }
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        setActive(server, pos, true);
        ShriekNightManager.startByAltar(server, pos);
        server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.7F);
        return InteractionResult.CONSUME;
    }

    /** 返回缺失部位（base/pillar/brazier），完整则 null。 */
    public static String missingPart(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos base = center.offset(dx, -1, dz);
                BlockState s = level.getBlockState(base);
                if (s.getBlock() != net.minecraft.world.level.block.Blocks.DEEPSLATE_BRICKS
                        && s.getBlock() != net.minecraft.world.level.block.Blocks.CRACKED_DEEPSLATE_BRICKS
                        && s.getBlock() != net.minecraft.world.level.block.Blocks.CHISELED_DEEPSLATE
                        && s.getBlock() != net.minecraft.world.level.block.Blocks.DEEPSLATE_TILES) {
                    return "base";
                }
            }
        }
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                for (int dy = 0; dy <= 1; dy++) {
                    if (level.getBlockState(center.offset(dx, dy, dz)).getBlock() != ModBlocks.SHRIEK_PILLAR.get()) {
                        return "pillar";
                    }
                }
                if (level.getBlockState(center.offset(dx, 2, dz)).getBlock() != ModBlocks.SHRIEK_BRAZIER.get()) {
                    return "brazier";
                }
            }
        }
        return null;
    }

    /** 激活/熄灭整座祭坛（石碑本身 + 8 柱 + 4 盆）。 */
    public static void setActive(ServerLevel level, BlockPos center, boolean active) {
        BlockState altar = level.getBlockState(center);
        if (altar.getBlock() instanceof ShriekAltarBlock) {
            level.setBlock(center, altar.setValue(ACTIVE, active), 3);
        }
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof ShriekPillarBlock) {
                        level.setBlock(p, s.setValue(ShriekPillarBlock.ACTIVE, active), 3);
                    }
                }
                BlockPos p = center.offset(dx, 2, dz);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof ShriekBrazierBlock) {
                    level.setBlock(p, s.setValue(ShriekBrazierBlock.ACTIVE, active), 3);
                }
            }
        }
    }
}
