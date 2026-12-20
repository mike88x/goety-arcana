package com.goetyarcana.event;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

public final class DreamAbyssSavedData extends SavedData {
    private BlockPos returnPlatformPos;
    private CompoundTag origins = new CompoundTag();

    public static DreamAbyssSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                DreamAbyssSavedData::load, DreamAbyssSavedData::new, "goetyarcana_dream_abyss");
    }

    static DreamAbyssSavedData load(CompoundTag tag) {
        var data = new DreamAbyssSavedData();
        if (tag.contains("ReturnPlatform")) data.returnPlatformPos = BlockPos.of(tag.getLong("ReturnPlatform"));
        data.origins = tag.getCompound("OverworldOrigins");
        return data;
    }

    BlockPos platform() { return returnPlatformPos; }

    void setPlatform(BlockPos pos) {
        returnPlatformPos = pos.immutable();
        setDirty();
    }

    BlockPos origin(UUID player) {
        String key = player.toString();
        return origins.contains(key) ? BlockPos.of(origins.getLong(key)) : null;
    }

    void setOrigin(UUID player, BlockPos pos) {
        origins.putLong(player.toString(), pos.asLong());
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (returnPlatformPos != null) tag.putLong("ReturnPlatform", returnPlatformPos.asLong());
        tag.put("OverworldOrigins", origins.copy());
        return tag;
    }
}
