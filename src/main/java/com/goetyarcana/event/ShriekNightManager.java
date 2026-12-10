package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.ShriekAltarBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 尖啸之夜（Shriek Night）的服务端状态机（Phase 1）：
 *
 * <ul>
 *   <li>状态存主世界 {@link SavedData}：是否激活、强度、冷却日、祭坛坐标、待启动时间；</li>
 *   <li>三条启动入口：祭坛仪式、正式版自然触发、dev 强制；</li>
 *   <li>天亮自动结束并把祭坛熄灭。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekNightManager {

    public static final String DATA_NAME = "goetyarcana_shriek_night";
    private static final int ALTAR_RITUAL_DELAY = 50;
    private static final int NATURAL_WINDOW_START = 13000;
    private static final int NATURAL_WINDOW_END = 13200;
    private static final float NATURAL_CHANCE = 0.10F;
    private static final int NATURAL_COOLDOWN_DAYS = 5;

    private ShriekNightManager() {
    }

    public static final class Data extends SavedData {
        public boolean active;
        public float intensity = 1.0F;
        public long cooldownUntilDay;
        public long lastRolledDay = -1L;
        public long pendingStartAt;
        public boolean pendingForcedNight;
        public int altarX = Integer.MIN_VALUE;
        public int altarY;
        public int altarZ;
        public long endedAtDay = -1L;

        static Data load(CompoundTag tag) {
            Data d = new Data();
            d.active = tag.getBoolean("active");
            d.intensity = tag.getFloat("intensity");
            d.cooldownUntilDay = tag.getLong("cooldownUntilDay");
            d.lastRolledDay = tag.getLong("lastRolledDay");
            d.pendingStartAt = tag.getLong("pendingStartAt");
            d.pendingForcedNight = tag.getBoolean("pendingForcedNight");
            d.altarX = tag.getInt("altarX");
            d.altarY = tag.getInt("altarY");
            d.altarZ = tag.getInt("altarZ");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putBoolean("active", active);
            tag.putFloat("intensity", intensity);
            tag.putLong("cooldownUntilDay", cooldownUntilDay);
            tag.putLong("lastRolledDay", lastRolledDay);
            tag.putLong("pendingStartAt", pendingStartAt);
            tag.putBoolean("pendingForcedNight", pendingForcedNight);
            tag.putInt("altarX", altarX);
            tag.putInt("altarY", altarY);
            tag.putInt("altarZ", altarZ);
            return tag;
        }
    }

    public static Data data(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(Data::load, Data::new, DATA_NAME);
    }

    public static boolean isActive(ServerLevel level) {
        return data(level.getServer()).active;
    }

    /** 玩家用祭坛召唤：立即播仪式特效，40~60 tick 后正式入夜。 */
    public static void startByAltar(ServerLevel level, BlockPos center) {
        Data data = data(level.getServer());
        data.altarX = center.getX();
        data.altarY = center.getY();
        data.altarZ = center.getZ();
        data.pendingStartAt = level.getGameTime() + ALTAR_RITUAL_DELAY;
        data.pendingForcedNight = level.isDay();
        data.setDirty();
        level.playSound(null, center, com.goetyarcana.registry.ModSounds.SHRIEK_ALTAR_RITUAL.get(),
                SoundSource.BLOCKS, 1.0F, 1.0F);
        com.goetyarcana.network.ModNetwork.sendShriekAltarRitual(level,
                center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D,
                ShriekNightVisuals.DEFAULT_ALTAR_RITUAL_TICKS);
    }

    /** dev 入口 / 祭坛到点后真正开启。 */
    public static void start(ServerLevel level, float intensity) {
        Data data = data(level.getServer());
        if (data.active) {
            return;
        }
        data.active = true;
        data.intensity = Math.max(0.2F, intensity);
        data.pendingStartAt = 0L;
        data.setDirty();
        broadcast(level);
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.goetyarcana.shriek_night.start"), false);
    }

    public static void stop(ServerLevel level) {
        Data data = data(level.getServer());
        if (!data.active) {
            return;
        }
        data.active = false;
        data.cooldownUntilDay = day(level) + NATURAL_COOLDOWN_DAYS;
        data.setDirty();
        if (data.altarX != Integer.MIN_VALUE) {
            ShriekAltarBlock.setActive(level,
                    new BlockPos(data.altarX, data.altarY, data.altarZ), false);
        }
        broadcast(level);
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.goetyarcana.shriek_night.end"), false);
    }

    private static long day(ServerLevel level) {
        return level.getDayTime() / 24000L;
    }

    public static void broadcast(ServerLevel level) {
        Data data = data(level.getServer());
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active, data.intensity);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        ServerLevel overworld = server.overworld();
        Data data = data(server);

        if (data.pendingStartAt > 0L && overworld.getGameTime() >= data.pendingStartAt) {
            boolean forcedNight = data.pendingForcedNight || overworld.isDay();
            if (forcedNight) {
                long day = overworld.getDayTime() / 24000L;
                long tod = overworld.getDayTime() % 24000L;
                long targetTime = (tod < 13000L ? day : day + 1L) * 24000L + 13000L;
                overworld.setDayTime(targetTime);
            }
            data.pendingForcedNight = false;
            start(overworld, 1.0F);
            if (forcedNight) {
                overworld.getServer().getPlayerList().broadcastSystemMessage(
                        Component.translatable("message.goetyarcana.shriek_night.forced_by_altar"), false);
            }
            return;
        }
        if (data.active) {
            if (overworld.isDay()) {
                stop(overworld);
            }
            return;
        }
        // 自然触发：入夜窗口内每天判定一次
        long day = day(overworld);
        long timeOfDay = overworld.getDayTime() % 24000L;
        if (timeOfDay >= NATURAL_WINDOW_START && timeOfDay <= NATURAL_WINDOW_END
                && data.lastRolledDay != day && day >= data.cooldownUntilDay) {
            data.lastRolledDay = day;
            data.setDirty();
            if (overworld.random.nextFloat() < NATURAL_CHANCE) {
                start(overworld, 1.0F);
            }
        }
    }

    /** 玩家先摆石碑/柱子、最后铺底座时，也能触发成型检测。 */
    @SubscribeEvent
    public static void onBlockPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel server
                && com.goetyarcana.block.ShriekAltarBlock.isValidBaseBlock(event.getPlacedBlock())) {
            net.minecraft.world.entity.player.Player actor =
                    event.getEntity() instanceof net.minecraft.world.entity.player.Player p ? p : null;
            com.goetyarcana.block.ShriekAltarBlock.refreshNearbyAltars(server, event.getPos(), actor);
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel server
                && com.goetyarcana.block.ShriekAltarBlock.isValidBaseBlock(event.getState())) {
            com.goetyarcana.block.ShriekAltarBlock.refreshNearbyAltars(server, event.getPos(), null);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Data data = data(player.getServer());
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active, data.intensity);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Data data = data(player.getServer());
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active, data.intensity);
        }
    }

    /** 供 dev 命令使用。 */
    public static String devToggle(ServerLevel level, boolean on) {
        if (on) {
            start(level, 1.0F);
            return "shriek_night=on";
        }
        stop(level);
        return "shriek_night=off";
    }

    public static ServerLevel overworldFrom(net.minecraft.commands.CommandSourceStack source) {
        return source.getServer().overworld();
    }

    public static Level overworldLevel(MinecraftServer server) {
        return server.overworld();
    }
}
