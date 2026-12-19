package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.ShriekAltarBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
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
    private static final int ALTAR_RITUAL_DELAY = 60;
    private static final int NATURAL_WINDOW_START = 13000;
    private static final int NATURAL_WINDOW_END = 13200;
    private static final float NATURAL_CHANCE = 0.10F;
    private static final int NATURAL_COOLDOWN_DAYS = 4;
    /** 尖啸之夜结束后悲鸣石碑保留余能的时间：半个游戏日（12000 ticks）。 */
    public static final int RESIDUAL_TICKS = 12000;

    private ShriekNightManager() {
    }

    public static final class Data extends SavedData {
        public boolean active;
        public float intensity = 1.0F;
        public long cooldownUntilDay;
        public long lastRolledDay = -1L;
        public long pendingStartAt;
        public boolean pendingForcedNight;
        public long timeWarpBeginTick;
        public long timeWarpStartDayTime;
        public long timeWarpTargetDayTime;
        public long expectedDayTime;
        public int difficultyTier = 2;
        public boolean amalgamSpawnedThisNight = false;
        public long lastTimeLockWarn;
        public int altarX = Integer.MIN_VALUE;
        public int altarY;
        public int altarZ;
        public long endedAtDay = -1L;
        public long residualUntil = 0L;

        static Data load(CompoundTag tag) {
            Data d = new Data();
            d.active = tag.getBoolean("active");
            d.intensity = tag.getFloat("intensity");
            d.cooldownUntilDay = tag.getLong("cooldownUntilDay");
            d.lastRolledDay = tag.getLong("lastRolledDay");
            d.pendingStartAt = tag.getLong("pendingStartAt");
            d.pendingForcedNight = tag.getBoolean("pendingForcedNight");
            d.timeWarpBeginTick = tag.getLong("timeWarpBeginTick");
            d.timeWarpStartDayTime = tag.getLong("timeWarpStartDayTime");
            d.timeWarpTargetDayTime = tag.getLong("timeWarpTargetDayTime");
            d.expectedDayTime = tag.getLong("expectedDayTime");
            d.difficultyTier = tag.getInt("difficultyTier");
            d.amalgamSpawnedThisNight = tag.getBoolean("amalgamSpawnedThisNight");
            d.altarX = tag.getInt("altarX");
            d.altarY = tag.getInt("altarY");
            d.altarZ = tag.getInt("altarZ");
            d.endedAtDay = tag.getLong("endedAtDay");
            d.residualUntil = tag.getLong("residualUntil");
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
            tag.putLong("timeWarpBeginTick", timeWarpBeginTick);
            tag.putLong("timeWarpStartDayTime", timeWarpStartDayTime);
            tag.putLong("timeWarpTargetDayTime", timeWarpTargetDayTime);
            tag.putLong("expectedDayTime", expectedDayTime);
            tag.putInt("difficultyTier", difficultyTier);
            tag.putBoolean("amalgamSpawnedThisNight", amalgamSpawnedThisNight);
            tag.putInt("altarX", altarX);
            tag.putInt("altarY", altarY);
            tag.putInt("altarZ", altarZ);
            tag.putLong("endedAtDay", endedAtDay);
            tag.putLong("residualUntil", residualUntil);
            return tag;
        }
    }

    public static Data data(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(Data::load, Data::new, DATA_NAME);
    }

    /** 按主世界最高魂能计算自然触发概率（0% → 38%）。 */
    private static float naturalChanceFromSouls(ServerLevel level) {
        int max = 0;
        for (var player : level.players()) {
            var cap = player.getCapability(
                    com.Polarice3.Goety.common.capabilities.soulenergy.SEProvider.CAPABILITY)
                    .resolve();
            if (cap.isPresent()) {
                max = Math.max(max, cap.get().getSoulEnergy());
            }
        }
        if (max < 1000) {
            return 0.0F;
        }
        if (max < 5000) {
            return 0.05F + 0.07F * (max - 1000) / 4000.0F;
        }
        if (max < 20000) {
            return 0.12F + 0.13F * (max - 5000) / 15000.0F;
        }
        return 0.25F + 0.13F * Math.min(1.0F, (max - 20000) / 30000.0F);
    }

    /** 沉寂期检查（自然/祭坛均受限，dev 不受限）。 */
    public static boolean onCooldown(ServerLevel level) {
        return day(level) < data(level.getServer()).cooldownUntilDay;
    }

    public static long cooldownDaysLeft(ServerLevel level) {
        return Math.max(0L, data(level.getServer()).cooldownUntilDay - day(level));
    }

    /** 止夜阻断剂：压制未来 N 个自然日（取最大值）。 */
    public static void suppressForDays(ServerLevel level, int days) {
        Data data = data(level.getServer());
        long target = day(level) + days;
        if (target > data.cooldownUntilDay) {
            data.cooldownUntilDay = target;
            data.setDirty();
        }
    }

    public static boolean isActive(ServerLevel level) {
        return data(level.getServer()).active;
    }

    /** 余能是否仍在：尖啸之夜已结束，但悲鸣石碑还能维持半个游戏日的月下缝合。 */
    public static boolean hasResidual(ServerLevel level) {
        Data data = data(level.getServer());
        return !data.active && data.residualUntil > level.getServer().overworld().getGameTime();
    }

    /** 该坐标的悲鸣石碑当前是否可月下缝合（尖啸之夜中，或余能未散且正是那座祭坛）。 */
    public static boolean canForge(ServerLevel level, BlockPos pos) {
        Data data = data(level.getServer());
        if (data.active) {
            return true;
        }
        if (data.residualUntil <= level.getServer().overworld().getGameTime()) {
            return false;
        }
        return data.altarX == pos.getX() && data.altarY == pos.getY() && data.altarZ == pos.getZ();
    }

    /** 余能只够做一把武器：月下缝合完成时如果之夜已结束，立刻耗尽余能并熄灭石碑。 */
    public static void consumeResidual(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        Data data = data(level.getServer());
        if (data.active || data.residualUntil <= overworld.getGameTime()) {
            return;
        }
        data.residualUntil = 0L;
        if (data.altarX != Integer.MIN_VALUE) {
            BlockPos altarPos = new BlockPos(data.altarX, data.altarY, data.altarZ);
            ShriekAltarBlock.setActive(overworld, altarPos, false);
        }
        data.setDirty();
        overworld.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.goetyarcana.shriek_night.residual_spent"), false);
    }

    /** 记录玩家最近建成的悲鸣石碑，供自然触发的尖啸之夜自动点亮。 */
    public static void noteAltar(ServerLevel level, BlockPos center) {
        if (!level.dimension().equals(Level.OVERWORLD)) {
            return;
        }
        Data data = data(level.getServer());
        if (data.active || data.residualUntil > level.getServer().overworld().getGameTime()) {
            return;
        }
        if (data.altarX == center.getX() && data.altarY == center.getY()
                && data.altarZ == center.getZ()) {
            return;
        }
        data.altarX = center.getX();
        data.altarY = center.getY();
        data.altarZ = center.getZ();
        data.setDirty();
    }

    private static boolean isFormedAltar(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof ShriekAltarBlock
                && ShriekAltarBlock.missingPart(level, pos) == null;
    }

    /** 优先用已记录的祭坛；不行就在主世界玩家周围找一座建成的祭坛。 */
    private static BlockPos findAltarForNight(ServerLevel level, Data data) {
        if (data.altarX != Integer.MIN_VALUE) {
            BlockPos known = new BlockPos(data.altarX, data.altarY, data.altarZ);
            if (isFormedAltar(level, known)) {
                return known;
            }
        }
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            BlockPos basePos = player.blockPosition();
            for (int dx = -32; dx <= 32; dx++) {
                for (int dz = -32; dz <= 32; dz++) {
                    for (int dy = -8; dy <= 8; dy++) {
                        BlockPos cand = basePos.offset(dx, dy, dz);
                        if (!(level.getBlockState(cand).getBlock() instanceof ShriekAltarBlock)) {
                            continue;
                        }
                        if (ShriekAltarBlock.missingPart(level, cand) != null) {
                            continue;
                        }
                        double dist = cand.distSqr(basePos);
                        if (dist < bestDist) {
                            bestDist = dist;
                            best = cand.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    /** 尖啸之夜真正开始时：若存在建成的悲鸣石碑，自动点亮它（自然触发也会激活）。 */
    private static void activateAltarForNight(ServerLevel level, Data data) {
        ServerLevel overworld = level.getServer().overworld();
        BlockPos pos = findAltarForNight(overworld, data);
        if (pos == null) {
            return;
        }
        data.altarX = pos.getX();
        data.altarY = pos.getY();
        data.altarZ = pos.getZ();
        data.setDirty();
        ShriekAltarBlock.setStage(overworld, pos, com.goetyarcana.block.ShriekAltarStage.ACTIVE);
    }

    /** 玩家用祭坛召唤：立即播仪式特效，40~60 tick 后正式入夜。 */
    public static void startByAltar(ServerLevel level, BlockPos center) {
        Data data = data(level.getServer());
        data.altarX = center.getX();
        data.altarY = center.getY();
        data.altarZ = center.getZ();
        long nowGameTime = level.getGameTime();
        data.pendingStartAt = nowGameTime + ALTAR_RITUAL_DELAY;
        long curDayTime = level.getDayTime();
        long day = curDayTime / 24000L;
        long tod = curDayTime % 24000L;
        if (level.isDay() || tod >= 20000L) {
            data.pendingForcedNight = true;
            data.timeWarpBeginTick = nowGameTime;
            data.timeWarpStartDayTime = curDayTime;
            data.timeWarpTargetDayTime = (tod < 13000L ? day : day + 1L) * 24000L + 13000L;
        } else {
            data.pendingForcedNight = false;
            data.timeWarpBeginTick = 0L;
        }
        data.setDirty();
        level.playSound(null, center, com.goetyarcana.registry.ModSounds.SHRIEK_ALTAR_RITUAL.get(),
                SoundSource.BLOCKS, 1.0F, 1.0F);
        com.goetyarcana.network.ModNetwork.sendShriekAltarRitual(level,
                center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D,
                ShriekNightVisuals.DEFAULT_ALTAR_RITUAL_TICKS);
    }

    /** dev 入口 / 祭坛到点后真正开启。 */
    public static void start(ServerLevel level, float intensity) {
        start(level, intensity, false);
    }

    public static void start(ServerLevel level, float intensity, boolean forcedByDaytimeAltar) {
        Data data = data(level.getServer());
        if (data.active) {
            return;
        }
        data.active = true;
        data.intensity = Math.max(0.2F, intensity);
        data.difficultyTier = evaluateDifficultyTier(level);
        data.amalgamSpawnedThisNight = false;
        data.pendingStartAt = 0L;
        data.expectedDayTime = level.getDayTime();
        data.residualUntil = 0L;
        data.setDirty();
        activateAltarForNight(level, data);
        broadcast(level);
        announceStart(level, forcedByDaytimeAltar);
    }

    private static void announceStart(ServerLevel level, boolean forcedByDaytimeAltar) {
        Style cyanBold = Style.EMPTY.withColor(TextColor.fromRgb(0x52F0FF)).withBold(true);
        Style iceSub = Style.EMPTY.withColor(TextColor.fromRgb(0xC6E2EE)).withItalic(true);
        Style purpleName = Style.EMPTY.withColor(TextColor.fromRgb(0xB084FF)).withBold(true);
        Style mistText = Style.EMPTY.withColor(TextColor.fromRgb(0xB7CAD8));
        Component title = Component.translatable("title.goetyarcana.shriek_night.main").withStyle(cyanBold);
        Component subtitle = Component.translatable(forcedByDaytimeAltar
                ? "title.goetyarcana.shriek_night.sub_forced"
                : "title.goetyarcana.shriek_night.sub_start").withStyle(iceSub);
        ClientboundSetTitlesAnimationPacket anim = new ClientboundSetTitlesAnimationPacket(15, 55, 25);
        ClientboundSetTitleTextPacket titlePkt = new ClientboundSetTitleTextPacket(title);
        ClientboundSetSubtitleTextPacket subPkt = new ClientboundSetSubtitleTextPacket(subtitle);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            player.connection.send(anim);
            player.connection.send(subPkt);
            player.connection.send(titlePkt);
        }
        Component eventName = Component.translatable("message.goetyarcana.shriek_night.name")
                .withStyle(purpleName);
        String chatKey = forcedByDaytimeAltar
                ? "message.goetyarcana.shriek_night.forced_by_altar"
                : "message.goetyarcana.shriek_night.start";
        int tier = getDifficultyTier(level);
        Style tierStyle = Style.EMPTY.withColor(TextColor.fromRgb(switch (tier) {
            case 1 -> 0x7CEBFF;
            case 3 -> 0xC778FF;
            default -> 0x52F0FF;
        })).withBold(true);
        Component tierLabel = Component.translatable("message.goetyarcana.shriek_tier." + tier)
                .withStyle(tierStyle);
        Component chatLine = Component.literal("✦ ").withStyle(cyanBold)
                .append(tierLabel)
                .append(Component.literal(" "))
                .append(Component.translatable(chatKey, eventName).withStyle(mistText));
        level.getServer().getPlayerList().broadcastSystemMessage(chatLine, false);
    }

    private static void announceEnd(ServerLevel level) {
        Style cyanGlow = Style.EMPTY.withColor(TextColor.fromRgb(0x52F0FF)).withBold(true);
        Style dawnText = Style.EMPTY.withColor(TextColor.fromRgb(0xB7CAD8));
        Style softCyan = Style.EMPTY.withColor(TextColor.fromRgb(0x8ED6E6));
        Style dimLog = Style.EMPTY.withColor(TextColor.fromRgb(0x8EA0AE));
        Component name = Component.translatable("message.goetyarcana.shriek_night.name")
                .withStyle(softCyan);
        Component bar = Component.literal("✦ ").withStyle(cyanGlow)
                .append(Component.translatable("message.goetyarcana.shriek_night.end_bar", name)
                        .withStyle(dawnText));
        ClientboundSetActionBarTextPacket barPkt = new ClientboundSetActionBarTextPacket(bar);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            player.connection.send(barPkt);
        }
        Component chatLog = Component.literal("✦ ").withStyle(softCyan)
                .append(Component.translatable("message.goetyarcana.shriek_night.end_bar", name)
                        .withStyle(dimLog));
        level.getServer().getPlayerList().broadcastSystemMessage(chatLog, false);
    }

    public static void stop(ServerLevel level) {
        stop(level, true);
    }

    public static void stop(ServerLevel level, boolean announceDawn) {
        Data data = data(level.getServer());
        if (!data.active) {
            return;
        }
        data.active = false;
        data.expectedDayTime = level.getDayTime();
        data.cooldownUntilDay = day(level) + NATURAL_COOLDOWN_DAYS;
        data.setDirty();
        ServerLevel overworld = level.getServer().overworld();
        if (data.altarX != Integer.MIN_VALUE) {
            BlockPos altarPos = new BlockPos(data.altarX, data.altarY, data.altarZ);
            if (isFormedAltar(overworld, altarPos)) {
                data.residualUntil = overworld.getGameTime() + RESIDUAL_TICKS;
                ShriekAltarBlock.setStage(overworld, altarPos,
                        com.goetyarcana.block.ShriekAltarStage.ACTIVE);
                overworld.getServer().getPlayerList().broadcastSystemMessage(
                        Component.translatable("message.goetyarcana.shriek_night.residual"), false);
            } else {
                data.residualUntil = 0L;
                ShriekAltarBlock.setActive(overworld, altarPos, false);
            }
        } else {
            data.residualUntil = 0L;
        }
        broadcast(level);
        if (announceDawn) {
            announceEnd(level);
        }
    }

    /** 突破原版 20 tick 一次的时间同步限制，让日落每 tick 都丝滑。 */
    private static void syncWorldTimeNow(ServerLevel level) {
        ClientboundSetTimePacket pkt = new ClientboundSetTimePacket(
                level.getGameTime(), level.getDayTime(),
                level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
        for (ServerPlayer player : level.players()) {
            player.connection.send(pkt);
        }
    }

    /** 尖啸之夜期间禁止一切时间跳跃：只允许每 tick +1，偏离则拉回并提示。 */
    private static void timeLockGuard(ServerLevel overworld, Data data) {
        long actual = overworld.getDayTime();
        if (data.expectedDayTime == 0L) {
            data.expectedDayTime = actual;
            return;
        }
        long expected = data.expectedDayTime + 1L;
        if (Math.abs(actual - expected) > 120L) {
            overworld.setDayTime(expected);
            syncWorldTimeNow(overworld);
            data.expectedDayTime = expected;
            data.setDirty();
            long now = overworld.getGameTime();
            if (now - data.lastTimeLockWarn >= 60L) {
                data.lastTimeLockWarn = now;
                for (ServerPlayer player : overworld.players()) {
                    player.displayClientMessage(Component.translatable(
                            "message.goetyarcana.shriek_night.time_locked"), true);
                }
            }
            return;
        }
        data.expectedDayTime = actual;
    }

    public static int getDifficultyTier(ServerLevel level) {
        return data(level.getServer()).difficultyTier;
    }

    public static void setDifficultyTier(ServerLevel level, int tier) {
        Data data = data(level.getServer());
        data.difficultyTier = Math.max(1, Math.min(3, tier));
        data.setDirty();
    }

    public static void restoreAutoTier(ServerLevel level) {
        Data data = data(level.getServer());
        data.difficultyTier = evaluateDifficultyTier(level);
        data.amalgamSpawnedThisNight = false;
        data.setDirty();
    }

    public static boolean isAmalgamSpawned(ServerLevel level) {
        return data(level.getServer()).amalgamSpawnedThisNight;
    }

    public static void markAmalgamSpawned(ServerLevel level) {
        Data data = data(level.getServer());
        data.amalgamSpawnedThisNight = true;
        data.setDirty();
    }

    public static float getLootMultiplier(ServerLevel level) {
        return switch (getDifficultyTier(level)) {
            case 3 -> 2.0F;
            case 2 -> 1.4F;
            default -> 1.0F;
        };
    }

    /** 入夜时扫描玩家全身装备 + 背包（防脱甲逃课），取最高档。 */
    private static int evaluateDifficultyTier(ServerLevel level) {
        int maxVoidPieces = 0;
        double bestArmor = 0.0D;
        double bestToughness = 0.0D;
        var players = level.players().stream().filter(p -> !p.isSpectator()).toList();
        var pool = players.stream().anyMatch(p -> !p.isCreative())
                ? players.stream().filter(p -> !p.isCreative()).toList()
                : players;
        for (ServerPlayer player : pool) {
            int voidPieces = 0;
            double[] slotArmor = new double[4];
            double[] slotTough = new double[4];
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack.isEmpty()) {
                    continue;
                }
                var item = stack.getItem();
                if (item == com.goetyarcana.registry.ModItems.VOID_HELMET.get()
                        || item == com.goetyarcana.registry.ModItems.VOID_CHESTPLATE.get()
                        || item == com.goetyarcana.registry.ModItems.VOID_LEGGINGS.get()
                        || item == com.goetyarcana.registry.ModItems.VOID_BOOTS.get()) {
                    voidPieces++;
                }
                if (item instanceof net.minecraft.world.item.ArmorItem armor) {
                    int slot = armor.getEquipmentSlot().getIndex();
                    if (slot >= 0 && slot < 4) {
                        slotArmor[slot] = Math.max(slotArmor[slot], armor.getDefense());
                        slotTough[slot] = Math.max(slotTough[slot], armor.getToughness());
                    }
                }
            }
            maxVoidPieces = Math.max(maxVoidPieces, voidPieces);
            for (int i = 0; i < 4; i++) {
                bestArmor += slotArmor[i];
                bestToughness += slotTough[i];
            }
        }
        if (maxVoidPieces >= 2 || (bestArmor >= 22.0D && bestToughness >= 12.0D)) {
            return 3;
        }
        if (bestArmor >= 17.0D) {
            return 2;
        }
        return 1;
    }

    private static long day(ServerLevel level) {
        return level.getDayTime() / 24000L;
    }

    public static void broadcast(ServerLevel level) {
        Data data = data(level.getServer());
        boolean hasAltar = data.altarX != Integer.MIN_VALUE;
        double ax = data.altarX + 0.5D;
        double ay = data.altarY;
        double az = data.altarZ + 0.5D;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active,
                    data.intensity, hasAltar, ax, ay, az);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        Data data = data(server);

        // 蓄力阶段（每 tick）：平滑推进日落
        if (data.pendingStartAt > 0L) {
            long gameTime = overworld.getGameTime();
            if (data.pendingForcedNight && data.timeWarpTargetDayTime > data.timeWarpStartDayTime) {
                long span = Math.max(1L, data.pendingStartAt - data.timeWarpBeginTick);
                float p = Mth.clamp((float) (gameTime - data.timeWarpBeginTick) / (float) span,
                        0.0F, 1.0F);
                float smooth = p * p * (3.0F - 2.0F * p);
                long newDayTime = data.timeWarpStartDayTime + Math.round(
                        (data.timeWarpTargetDayTime - data.timeWarpStartDayTime) * (double) smooth);
                overworld.setDayTime(newDayTime);
                syncWorldTimeNow(overworld);
            }
            if (gameTime >= data.pendingStartAt) {
                boolean forcedNight = data.pendingForcedNight;
                if (!forcedNight && overworld.isDay()) {
                    long curDayTime = overworld.getDayTime();
                    long day = curDayTime / 24000L;
                    long tod = curDayTime % 24000L;
                    overworld.setDayTime((tod < 13000L ? day : day + 1L) * 24000L + 13000L);
                    syncWorldTimeNow(overworld);
                    forcedNight = true;
                }
                data.pendingForcedNight = false;
                data.timeWarpBeginTick = 0L;
                data.timeWarpStartDayTime = 0L;
                data.timeWarpTargetDayTime = 0L;
                start(overworld, 1.0F, forcedNight);
            }
            return;
        }
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        if (data.active) {
            timeLockGuard(overworld, data);
            if (overworld.isDay()) {
                stop(overworld);
            }
            return;
        }
        // 余能到期：熄灭悲鸣石碑，结束半个游戏日的缝合窗口
        if (data.residualUntil > 0L
                && overworld.getGameTime() >= data.residualUntil) {
            data.residualUntil = 0L;
            if (data.altarX != Integer.MIN_VALUE) {
                BlockPos altarPos = new BlockPos(data.altarX, data.altarY, data.altarZ);
                ShriekAltarBlock.setActive(overworld, altarPos, false);
            }
            data.setDirty();
            overworld.getServer().getPlayerList().broadcastSystemMessage(
                    Component.translatable("message.goetyarcana.shriek_night.residual_end"), false);
        }
        // 自然触发：入夜窗口内每天判定一次
        long day = day(overworld);
        long timeOfDay = overworld.getDayTime() % 24000L;
        if (timeOfDay >= NATURAL_WINDOW_START && timeOfDay <= NATURAL_WINDOW_END
                && data.lastRolledDay != day && day >= data.cooldownUntilDay) {
            data.lastRolledDay = day;
            data.setDirty();
            if (overworld.random.nextFloat() < naturalChanceFromSouls(overworld)) {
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
            boolean hasAltar = data.altarX != Integer.MIN_VALUE;
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active,
                    data.intensity, hasAltar, data.altarX + 0.5D, data.altarY, data.altarZ + 0.5D);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Data data = data(player.getServer());
            boolean hasAltar = data.altarX != Integer.MIN_VALUE;
            com.goetyarcana.network.ModNetwork.sendShriekNightState(player, data.active,
                    data.intensity, hasAltar, data.altarX + 0.5D, data.altarY, data.altarZ + 0.5D);
        }
    }

    /** dev：清除自然触发冷却，并允许下一次 13000~13200 窗口立即开始判定。 */
    public static String devClearCooldown(ServerLevel level) {
        Data data = data(level.getServer());
        long day = day(level);
        data.cooldownUntilDay = 0L;
        data.lastRolledDay = day - 1L;
        data.setDirty();
        return "cooldown cleared (day=" + day + ", next natural roll at 13000-13200)";
    }

    /** 供 dev 命令使用。 */
    public static String devToggle(ServerLevel level, boolean on) {
        if (on) {
            // dev 入口：白天直接强制拨到当夜 18000，免得 isDay() 立刻收夜
            long day = level.getDayTime() / 24000L;
            long tod = level.getDayTime() % 24000L;
            if (tod < 13000L || tod >= 23000L) {
                level.setDayTime(day * 24000L + 18000L);
                syncWorldTimeNow(level);
            }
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
