package com.goetyarcana.event;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 暴风雪状态：倒计时 + 凛冬霜巫锁天。 */
public class BlizzardSavedData extends SavedData {

    private static final String NAME = "goetyarcana_blizzard";
    public boolean active = false;
    public long nextNaturalSpawnAt = 0L;
    public long untilGameTime = 0L;
    public boolean bossLocked = false;

    public static BlizzardSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(BlizzardSavedData::load, BlizzardSavedData::new, NAME);
    }

    public static BlizzardSavedData load(CompoundTag tag) {
        BlizzardSavedData d = new BlizzardSavedData();
        d.nextNaturalSpawnAt = tag.getLong("nextNaturalSpawnAt");
        d.active = tag.getBoolean("active");
        d.untilGameTime = tag.getLong("untilGameTime");
        d.bossLocked = tag.getBoolean("bossLocked");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("nextNaturalSpawnAt", this.nextNaturalSpawnAt);
        tag.putBoolean("active", this.active);
        tag.putLong("untilGameTime", this.untilGameTime);
        tag.putBoolean("bossLocked", this.bossLocked);
        return tag;
    }

    public static boolean isActive(ServerLevel level) {
        return get(level).active;
    }

    public static void start(ServerLevel level, int ticks) {
        ServerLevel overworld = level.getServer().overworld();
        BlizzardSavedData d = get(overworld);
        d.active = true;
        d.untilGameTime = overworld.getGameTime() + ticks;
        int rainTicks = (int) Math.min(Integer.MAX_VALUE, Math.max(ticks + 40L, 200L));
        overworld.setWeatherParameters(0, rainTicks, true, false);
        d.setDirty();
        FrostEliteVisuals.syncBlizzardState(true, 1.0F, d.bossLocked);
    }

    public static void stop(ServerLevel level) {
        stop(level, true);
    }

    public static void stop(ServerLevel level, boolean clearVanillaRain) {
        ServerLevel overworld = level.getServer().overworld();
        BlizzardSavedData d = get(overworld);
        d.active = false;
        d.bossLocked = false;
        d.setDirty();
        if (clearVanillaRain && overworld.getLevelData().isRaining()) {
            overworld.setWeatherParameters(6000, 0, false, false);
        }
        FrostEliteVisuals.syncBlizzardState(false, 0.0F, false);
    }
}
