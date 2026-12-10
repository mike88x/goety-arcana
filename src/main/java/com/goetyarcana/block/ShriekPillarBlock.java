package com.goetyarcana.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 怨纹石柱：尖啸祭坛的四角立柱，随整体结构呈现 dormant / ready / active 三态。 */
public class ShriekPillarBlock extends Block {

    public static final EnumProperty<ShriekAltarStage> STAGE = ShriekAltarBlock.STAGE;
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 16, 13);

    public ShriekPillarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STAGE, ShriekAltarStage.DORMANT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this) && level instanceof ServerLevel server) {
            Player nearest = server.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 8.0D, false);
            ShriekAltarBlock.refreshNearbyAltars(server, pos, nearest);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide() && !newState.is(this) && level instanceof ServerLevel server) {
            ShriekAltarBlock.refreshNearbyAltars(server, pos, null);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(STAGE) == ShriekAltarStage.ACTIVE && random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL,
                    pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.45D,
                    pos.getY() + random.nextDouble(),
                    pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.45D,
                    0.0D, 0.025D, 0.0D);
        }
    }
}
