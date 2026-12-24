package com.goetyarcana.event;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class DreamSanctumSavedData extends SavedData {
    private CompoundTag unlocked = new CompoundTag();
    private final Map<Long, DreamSanctumLayout> placed = new HashMap<>();

    void registerPlaced(DreamSanctumLayout layout) {
        if (!layout.equals(placed.put(layout.key(), layout))) setDirty();
    }

    DreamSanctumLayout placedAt(BlockPos pos) {
        for (var layout : placed.values()) {
            if (layout.boundary().contains(pos.getCenter())) return layout;
        }
        return null;
    }

    public static DreamSanctumSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                DreamSanctumSavedData::load, DreamSanctumSavedData::new, "goetyarcana_dream_sanctum");
    }

    static DreamSanctumSavedData load(CompoundTag tag) {
        var data = new DreamSanctumSavedData();
        data.unlocked = tag.getCompound("UnlockedTiers").copy();
        var placed = tag.getCompound("Placed");
        for (String key : placed.getAllKeys()) {
            long origin = Long.parseLong(key);
            data.placed.put(origin, new DreamSanctumLayout(BlockPos.of(origin), Rotation.valueOf(placed.getString(key))));
        }
        return data;
    }

    /** 返回神殿当前已解锁到的最高层级：1=仅南门一阶, 2=二阶中庭与双翼, 3=三阶天阶长廊, 4=顶层星门殿全开 */
    public int getUnlockedTier(long sanctumKey) {
        String k = Long.toString(sanctumKey);
        return unlocked.contains(k) ? Math.max(1, unlocked.getInt(k)) : 1;
    }

    public void setUnlockedTier(long sanctumKey, int tier) {
        String k = Long.toString(sanctumKey);
        if (tier > getUnlockedTier(sanctumKey)) {
            unlocked.putInt(k, Math.min(4, tier));
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.put("UnlockedTiers", unlocked.copy());
        var entries = new CompoundTag();
        placed.forEach((key, layout) -> entries.putString(key.toString(), layout.rotation().name()));
        tag.put("Placed", entries);
        return tag;
    }
}
