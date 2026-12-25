package com.goetyarcana.event;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * 持久化神殿封印进度与 /place structure 自动登记坐标。
 * - 兼容旧版纯 Rotation 字符串（默认为旧方形神殿 spiral=false）
 * - 新版按 "DIM|SPIRAL:ROTATION" 隔离维度，防止 Dev 试炼维度与正式寂梦魂渊同坐标串台！
 */
public final class DreamSanctumSavedData extends SavedData {
    private record Entry(ResourceLocation dim, DreamSanctumLayout layout) {}

    private CompoundTag unlocked = new CompoundTag();
    private CompoundTag garrisonMasks = new CompoundTag();

    // Same tower coordinates can exist in the sandbox and the abyss.
    static DreamSanctumSavedData garrison(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DreamSanctumSavedData::load,
                DreamSanctumSavedData::new, "goetyarcana_sanctum_garrison");
    }

    public boolean isGarrisonAwakened(long key, int bit) {
        return (garrisonMasks.getInt(Long.toString(key)) & (1 << bit)) != 0;
    }

    public void markGarrisonAwakened(long key, int bit) {
        String id = Long.toString(key);
        garrisonMasks.putInt(id, garrisonMasks.getInt(id) | (1 << bit));
        setDirty();
    }
    private final Map<Long, Entry> placed = new HashMap<>();

    void registerPlaced(ServerLevel level, DreamSanctumLayout layout) {
        ResourceLocation dim = level.dimension().location();
        Entry prev = placed.put(layout.key(), new Entry(dim, layout));
        if (prev == null || !prev.dim().equals(dim) || !prev.layout().equals(layout)) {
            setDirty();
        }
    }

    void registerPlaced(DreamSanctumLayout layout) {
        Entry prev = placed.put(layout.key(), new Entry(new ResourceLocation("goetyarcana", "dream_abyss"), layout));
        if (prev == null || !prev.layout().equals(layout)) setDirty();
    }

    DreamSanctumLayout placedAt(ServerLevel level, BlockPos pos) {
        ResourceLocation dim = level.dimension().location();
        for (Entry entry : placed.values()) {
            if (entry.dim().equals(dim) && entry.layout().boundary().contains(pos.getCenter())) {
                return entry.layout();
            }
        }
        return null;
    }

    DreamSanctumLayout placedAt(BlockPos pos) {
        for (Entry entry : placed.values()) {
            if (entry.layout().boundary().contains(pos.getCenter())) return entry.layout();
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
        data.garrisonMasks = tag.getCompound("GarrisonMasks").copy();
        var placedTag = tag.getCompound("Placed");
        for (String key : placedTag.getAllKeys()) {
            long origin = Long.parseLong(key);
            String raw = placedTag.getString(key);
            ResourceLocation dim = new ResourceLocation("goetyarcana", "dream_abyss");
            boolean isSpiral = false;
            String rotStr = raw;
            int bar = raw.indexOf('|');
            if (bar > 0) {
                ResourceLocation parsed = ResourceLocation.tryParse(raw.substring(0, bar));
                if (parsed != null) dim = parsed;
                rotStr = raw.substring(bar + 1);
            }
            if (rotStr.startsWith("SPIRAL:")) {
                isSpiral = true;
                rotStr = rotStr.substring("SPIRAL:".length());
            }
            data.placed.put(origin, new Entry(dim, new DreamSanctumLayout(BlockPos.of(origin), Rotation.valueOf(rotStr), isSpiral)));
        }
        return data;
    }

    /** 返回神殿当前已解锁到的最高层级：1=仅一阶, 2=二阶偏殿, 3=三阶高空, 4=顶层星冠全开 */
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
        tag.put("GarrisonMasks", garrisonMasks.copy());
        var entries = new CompoundTag();
        placed.forEach((key, entry) -> {
            String prefix = entry.dim() + "|" + (entry.layout().spiral() ? "SPIRAL:" : "");
            entries.putString(key.toString(), prefix + entry.layout().rotation().name());
        });
        tag.put("Placed", entries);
        return tag;
    }
}
