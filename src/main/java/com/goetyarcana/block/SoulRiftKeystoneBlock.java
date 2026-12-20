package com.goetyarcana.block;

import com.goetyarcana.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class SoulRiftKeystoneBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public SoulRiftKeystoneBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        boolean hasKey = player.isHolding(ModItems.SOUL_RIFT_KEY.get());
        if (!hasKey && state.getValue(LIT)) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            if (hasKey) {
                // TODO 8: activate the soul rift here once the destination dimension exists.
                server.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.8F, 0.55F);
                server.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        12, 0.3, 0.15, 0.3, 0.025);
            }
            player.displayClientMessage(Component.translatable("message.goetyarcana.soul_rift_keystone."
                    + (hasKey ? "not_ready" : "dormant")), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
