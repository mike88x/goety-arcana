package com.goetyarcana.event;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 暴风雪状态：倒计时 + 凛冬霜巫锁天。 */
public class BlizzardSavedData extends SavedData {

    private static final String NAME = "goetyarcana_blizzard";
    public boolean active = false;
    public long untilGameTime = 0L;
    public boolean bossLocked = false;

    public static BlizzardSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(BlizzardSavedData::load, BlizzardSavedData::new, NAME);
    }

    public static BlizzardSavedData load(CompoundTag tag) {
        BlizzardSavedData d = new BlizzardSavedData();
        d.active = tag.getBoolean("active");
        d.untilGameTime = tag.getLong("untilGameTime");
        d.bossLocked = tag.getBoolean("bossLocked");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("active", this.active);
        tag.putLong("untilGameTime", this.untilGameTime);
        tag.putBoolean("bossLocked", this.bossLocked);
        return tag;
    }

    public static boolean isActive(ServerLevel level) {
        return get(level).active;
    }

    public static void start(ServerLevel level, int ticks) {
        BlizzardSavedData d = get(level);
        d.active = true;
        d.untilGameTime = level.getGameTime() + ticks;
        d.setDirty();
        FrostEliteVisuals.syncBlizzardState(true, 1.0F, false);
    }

    public static void stop(ServerLevel level) {
        BlizzardSavedData d = get(level);
        d.active = false;
        d.bossLocked = false;
        d.setDirty();
        FrostEliteVisuals.syncBlizzardState(false, 0.0F, false);
    }
}
