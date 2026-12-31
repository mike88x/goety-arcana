package com.goetyarcana.block;

import com.goetyarcana.event.FrostPhase2Handler;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import java.util.List;

public final class StarAbyssTrophyBlock extends BaseEntityBlock {
    private static final VoxelShape BASE = Shapes.or(box(2,0,2,14,2,14), box(3.5,2,3.5,12.5,5,12.5),
            box(5,5,5,11,7,11), box(2.5,2,2.5,4,6.5,4), box(12,2,2.5,13.5,6.5,4),
            box(2.5,2,12,4,6.5,13.5), box(12,2,12,13.5,6.5,13.5));
    public StarAbyssTrophyBlock() { super(Properties.of().strength(3.5F,1200F).noOcclusion()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(BlockStateProperties.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,ctx.getHorizontalDirection().getOpposite());
    }
    @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return BASE;
    }
    @Override public StarAbyssTrophyBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StarAbyssTrophyBlockEntity(pos,state);
    }
    @Override public List<ItemStack> getDrops(BlockState s, LootParams.Builder builder) {
        var stack = new ItemStack(this);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof StarAbyssTrophyBlockEntity be)
            stack.addTagElement("BlockEntityTag",be.getUpdateTag());
        return List.of(stack);
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        var tag = BlockItem.getBlockEntityData(stack);
        if (!level.isClientSide && tag != null && level.getBlockEntity(pos) instanceof StarAbyssTrophyBlockEntity be) {
            be.load(tag);
            be.setChanged();
            level.sendBlockUpdated(pos,state,state,Block.UPDATE_CLIENTS);
        }
    }
    @Override public InteractionResult use(BlockState s,Level level,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof StarAbyssTrophyBlockEntity be) {
            int mode = be.mode();
            level.playSound(null,pos,ModSounds.OMNIFORGE_BANISH_FINALE.get(),SoundSource.BLOCKS,.35F,1.35F);
            server.blockEvent(pos,this,1,mode);
            FrostPhase2Handler.schedule(server,10,() -> {
                if (!p.isRemoved() && p.level()==server)
                    p.displayClientMessage(Component.translatable("tooltip.goetyarcana.trophy.chime"+mode),true);
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public boolean triggerEvent(BlockState s,Level level,BlockPos pos,int id,int data) {
        if (id != 1) return super.triggerEvent(s,level,pos,id,data);
        if (level.isClientSide) com.goetyarcana.client.OmniforgeLootClient.chime(pos);
        return true;
    }
}
