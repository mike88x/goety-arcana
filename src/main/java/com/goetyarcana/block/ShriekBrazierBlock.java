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

/** 幽鸣火盆：尖啸祭坛四角火盆，ready 态微亮余烬，active 态燃起动态魂火并飘逸粒子。 */
public class ShriekBrazierBlock extends Block {

    public static final EnumProperty<ShriekAltarStage> STAGE = ShriekAltarBlock.STAGE;
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 10, 14);

    public ShriekBrazierBlock(Properties properties) {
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
        ShriekAltarStage stage = state.getValue(STAGE);
        if (stage == ShriekAltarStage.DORMANT) {
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 0.56D;
        double cz = pos.getZ() + 0.5D;
        if (stage == ShriekAltarStage.READY) {
            if (random.nextInt(4) == 0) {
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        cx + (random.nextDouble() - 0.5D) * 0.25D,
                        cy + 0.05D,
                        cz + (random.nextDouble() - 0.5D) * 0.25D,
                        0.0D, 0.015D, 0.0D);
            }
            return;
        }
        // ACTIVE 态：持续魂火苗 + 细烟 + 偶发上升魂屑
        level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                cx + (random.nextDouble() - 0.5D) * 0.34D,
                cy + 0.14D + random.nextDouble() * 0.15D,
                cz + (random.nextDouble() - 0.5D) * 0.34D,
                (random.nextDouble() - 0.5D) * 0.012D,
                0.03D + random.nextDouble() * 0.02D,
                (random.nextDouble() - 0.5D) * 0.012D);
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE,
                    cx + (random.nextDouble() - 0.5D) * 0.28D,
                    cy + 0.32D,
                    cz + (random.nextDouble() - 0.5D) * 0.28D,
                    0.0D, 0.035D, 0.0D);
        }
        if (random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL,
                    cx + (random.nextDouble() - 0.5D) * 0.24D,
                    cy + 0.26D,
                    cz + (random.nextDouble() - 0.5D) * 0.24D,
                    0.0D, 0.045D, 0.0D);
        }
    }
}
