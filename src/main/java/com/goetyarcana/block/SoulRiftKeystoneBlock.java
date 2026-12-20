package com.goetyarcana.block;

import com.goetyarcana.registry.ModItems;
import net.minecraft.core.BlockPos;
import com.goetyarcana.event.DreamAbyssTravel;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.server.level.ServerPlayer;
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
        boolean overworld = level.dimension() == Level.OVERWORLD;
        if (!overworld && level.dimension() != ModDimensions.DREAM_ABYSS) return InteractionResult.PASS;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp && !player.isSpectator()) {
            if (state.getValue(LIT)) {
                DreamAbyssTravel.request(sp, pos);
            } else if (overworld && player.isHolding(ModItems.SOUL_RIFT_KEY.get())) {
                if (server.getServer().getLevel(ModDimensions.DREAM_ABYSS) == null) {
                    DreamAbyssTravel.unavailable(sp);
                } else if (server.setBlockAndUpdate(pos, state.setValue(LIT, true))) {
                    var key = player.getMainHandItem().is(ModItems.SOUL_RIFT_KEY.get())
                            ? player.getMainHandItem() : player.getOffhandItem();
                    if (!player.isCreative()) key.shrink(1);
                    server.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.8F, 0.7F);
                    server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1, 0.8F);
                    DreamAbyssTravel.activate(server, pos);
                    player.displayClientMessage(Component.translatable("message.goetyarcana.soul_rift_keystone.opened"), true);
                }
            } else if (overworld) {
                player.displayClientMessage(Component.translatable("message.goetyarcana.soul_rift_keystone.dormant"), true);
            } else DreamAbyssTravel.unavailable(sp);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
