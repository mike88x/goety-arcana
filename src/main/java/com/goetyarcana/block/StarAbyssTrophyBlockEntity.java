package com.goetyarcana.block;

import com.goetyarcana.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class StarAbyssTrophyBlockEntity extends BlockEntity {
    private int mode;
    private String winner = "", date = "";

    public StarAbyssTrophyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STAR_ABYSS_TROPHY.get(),pos,state);
    }

    public int mode() { return mode; }

    public static CompoundTag inscription(int mode, String winner, String date) {
        var tag = new CompoundTag();
        tag.putInt("TrophyMode", Mth.clamp(mode,0,2));
        tag.putString("TrophyWinner",winner);
        tag.putString("TrophyDate",date);
        return tag;
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        mode = Mth.clamp(tag.getInt("TrophyMode"),0,2);
        winner = tag.getString("TrophyWinner");
        date = tag.getString("TrophyDate");
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.merge(inscription(mode,winner,date));
    }

    @Override public CompoundTag getUpdateTag() { return inscription(mode,winner,date); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
