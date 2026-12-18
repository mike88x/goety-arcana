package com.goetyarcana.block;

import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 悲鸣石碑：尖啸之夜 5×5×4 多方块祭坛的核心。
 *
 * <p>结构（以石碑为 center）：</p>
 * <ul>
 *   <li>y-1 的 5×5 底座：深板岩砖系；</li>
 *   <li>(±2, y..y+1, ±2) 8 根怨纹石柱；</li>
 *   <li>(±2, y+2, ±2) 4 座幽鸣火盆。</li>
 * </ul>
 *
 * <p>升级特性（V3）：</p>
 * <ul>
 *   <li>三态切换 {@link ShriekAltarStage}（dormant / ready / active）；</li>
 *   <li>搭建成型自动点亮微光、播放成型共鸣音、释放确认粒子并支持比较器输出（0 / 7 / 15）；</li>
 *   <li>激活期间在碑顶持续飘出幽青魂屑粒子。</li>
 * </ul>
 */
public class ShriekAltarBlock extends Block {

    public static final EnumProperty<ShriekAltarStage> STAGE =
            EnumProperty.create("stage", ShriekAltarStage.class);

    public ShriekAltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STAGE, ShriekAltarStage.DORMANT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this) && level instanceof ServerLevel server) {
            Player nearest = server.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 8.0D, false);
            evaluateStructure(server, pos, nearest);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide() && !newState.is(this) && level instanceof ServerLevel server) {
            resetLinkedPartsToDormant(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return switch (state.getValue(STAGE)) {
            case DORMANT -> 0;
            case READY -> 7;
            case ACTIVE -> 15;
        };
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        ShriekAltarStage stage = state.getValue(STAGE);
        if (stage == ShriekAltarStage.DORMANT) {
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.05D;
        double cz = pos.getZ() + 0.5D;
        if (stage == ShriekAltarStage.READY) {
            if (random.nextInt(5) == 0) {
                level.addParticle(ParticleTypes.SCULK_CHARGE_POP,
                        cx + (random.nextDouble() - 0.5D) * 0.65D,
                        cy + random.nextDouble() * 0.25D,
                        cz + (random.nextDouble() - 0.5D) * 0.65D,
                        0.0D, 0.025D, 0.0D);
            }
            return;
        }
        // ACTIVE 态：持续释放上升幽青魂屑与深渊虚影颗粒
        if (random.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL,
                    cx + (random.nextDouble() - 0.5D) * 0.55D,
                    cy + 0.08D,
                    cz + (random.nextDouble() - 0.5D) * 0.55D,
                    0.0D, 0.045D + random.nextDouble() * 0.03D, 0.0D);
        }
        level.addParticle(ParticleTypes.REVERSE_PORTAL,
                cx + (random.nextDouble() - 0.5D) * 0.90D,
                cy + 0.20D + random.nextDouble() * 0.85D,
                cz + (random.nextDouble() - 0.5D) * 0.90D,
                (random.nextDouble() - 0.5D) * 0.04D,
                0.03D,
                (random.nextDouble() - 0.5D) * 0.04D);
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

        String missing = missingPart(server, pos);
        if (missing != null) {
            if (state.getValue(STAGE) != ShriekAltarStage.DORMANT) {
                setStage(server, pos, ShriekAltarStage.DORMANT);
            }
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.missing." + missing), true);
            return InteractionResult.CONSUME;
        }
        if (state.getValue(STAGE) == ShriekAltarStage.DORMANT) {
            evaluateStructure(server, pos, player);
        }
        if (com.goetyarcana.event.ShriekPhase4Handler.isForgeIngredient(stack)) {
            return com.goetyarcana.event.ShriekPhase4Handler.tryStartForge(server, pos, player, stack);
        }
        if (stack.getItem() != Items.ECHO_SHARD && !player.isCreative()) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.echo"), true);
            return InteractionResult.CONSUME;
        }
        if (com.goetyarcana.event.ShriekNightManager.onCooldown(server)) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_night.cooldown",
                    com.goetyarcana.event.ShriekNightManager.cooldownDaysLeft(server)), true);
            return InteractionResult.CONSUME;
        }
        if (ShriekNightManager.isActive(server) || state.getValue(STAGE) == ShriekAltarStage.ACTIVE) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.active"), true);
            return InteractionResult.CONSUME;
        }
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        setStage(server, pos, ShriekAltarStage.ACTIVE);
        ShriekNightManager.startByAltar(server, pos);
        server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.7F);
        return InteractionResult.CONSUME;
    }

    /** 判定是否为底座允许的深板岩砖系方块。 */
    public static boolean isValidBaseBlock(BlockState state) {
        Block b = state.getBlock();
        return b == Blocks.DEEPSLATE_BRICKS
                || b == Blocks.CRACKED_DEEPSLATE_BRICKS
                || b == Blocks.CHISELED_DEEPSLATE
                || b == Blocks.DEEPSLATE_TILES;
    }

    /**
     * 刷新某改动坐标周围 5×5×4 范围内可能存在的悲鸣石碑成型状态。
     * 由石柱、火盆或底座方块放置/破坏监听调用。
     */
    public static void refreshNearbyAltars(ServerLevel level, BlockPos changedPos, @Nullable Player actor) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos candidate = changedPos.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(candidate);
                    if (s.getBlock() instanceof ShriekAltarBlock) {
                        evaluateStructure(level, candidate, actor);
                    }
                }
            }
        }
    }

    /** 评估单座悲鸣石碑的结构完整度并给出视觉/听觉/提示成型信号。 */
    public static void evaluateStructure(ServerLevel level, BlockPos center, @Nullable Player actor) {
        BlockState altarState = level.getBlockState(center);
        if (!(altarState.getBlock() instanceof ShriekAltarBlock)) {
            return;
        }
        ShriekAltarStage prev = altarState.getValue(STAGE);
        boolean valid = missingPart(level, center) == null;
        if (valid) {
            ShriekNightManager.noteAltar(level, center);
            if (prev == ShriekAltarStage.DORMANT) {
                setStage(level, center, ShriekAltarStage.READY);
                emitFormedFeedback(level, center, actor);
            } else {
                // 保持 READY/ACTIVE，同步可能补齐的子方块
                setStage(level, center, prev);
            }
        } else if (prev != ShriekAltarStage.DORMANT) {
            setStage(level, center, ShriekAltarStage.DORMANT);
        }
    }

    private static void emitFormedFeedback(ServerLevel level, BlockPos center, @Nullable Player actor) {
        level.playSound(null, center, ModSounds.SHRIEK_ALTAR_FORMED.get(),
                SoundSource.BLOCKS, 1.05F, 1.0F);

        double cx = center.getX() + 0.5D;
        double cy = center.getY() + 1.15D;
        double cz = center.getZ() + 0.5D;
        level.sendParticles(ParticleTypes.SCULK_SOUL, cx, cy, cz, 16, 0.35D, 0.25D, 0.35D, 0.04D);

        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                double bx = center.getX() + dx + 0.5D;
                double by = center.getY() + 2.65D;
                double bz = center.getZ() + dz + 0.5D;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bx, by, bz, 10, 0.16D, 0.14D, 0.16D, 0.02D);
            }
        }

        if (actor != null) {
            actor.displayClientMessage(
                    Component.translatable("message.goetyarcana.shriek_altar.formed"), true);
        }
    }

    private static void resetLinkedPartsToDormant(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof ShriekPillarBlock && s.getValue(ShriekPillarBlock.STAGE) != ShriekAltarStage.DORMANT) {
                        level.setBlock(p, s.setValue(ShriekPillarBlock.STAGE, ShriekAltarStage.DORMANT), 3);
                    }
                }
                BlockPos p = center.offset(dx, 2, dz);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof ShriekBrazierBlock && s.getValue(ShriekBrazierBlock.STAGE) != ShriekAltarStage.DORMANT) {
                    level.setBlock(p, s.setValue(ShriekBrazierBlock.STAGE, ShriekAltarStage.DORMANT), 3);
                }
            }
        }
    }

    /** 返回缺失部位（base/pillar/brazier），完整则 null。 */
    public static @Nullable String missingPart(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos base = center.offset(dx, -1, dz);
                if (!isValidBaseBlock(level.getBlockState(base))) {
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

    /** 设置整座祭坛阶段（石碑本身 + 8 柱 + 4 盆）。 */
    public static void setStage(ServerLevel level, BlockPos center, ShriekAltarStage stage) {
        BlockState altar = level.getBlockState(center);
        if (altar.getBlock() instanceof ShriekAltarBlock && altar.getValue(STAGE) != stage) {
            level.setBlock(center, altar.setValue(STAGE, stage), 3);
        }
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof ShriekPillarBlock && s.getValue(ShriekPillarBlock.STAGE) != stage) {
                        level.setBlock(p, s.setValue(ShriekPillarBlock.STAGE, stage), 3);
                    }
                }
                BlockPos p = center.offset(dx, 2, dz);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof ShriekBrazierBlock && s.getValue(ShriekBrazierBlock.STAGE) != stage) {
                    level.setBlock(p, s.setValue(ShriekBrazierBlock.STAGE, stage), 3);
                }
            }
        }
        level.updateNeighbourForOutputSignal(center, ModBlocks.SHRIEK_ALTAR.get());
    }

    /** 兼容旧版开关调用：关闭时若结构仍完整则退回 READY，缺块则退回 DORMANT。 */
    public static void setActive(ServerLevel level, BlockPos center, boolean active) {
        if (active) {
            setStage(level, center, ShriekAltarStage.ACTIVE);
            return;
        }
        ShriekAltarStage fallback = missingPart(level, center) == null
                ? ShriekAltarStage.READY
                : ShriekAltarStage.DORMANT;
        setStage(level, center, fallback);
    }
}
