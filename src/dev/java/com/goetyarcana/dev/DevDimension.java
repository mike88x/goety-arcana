package com.goetyarcana.dev;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Dev 专属试炼维度传送工具（仅打入 -Pdev=true 构建，正式版零污染）。
 * - 维度 ID：goetyarcana:dev_sandbox（永昼、无雨雪、零自然刷怪、平坦亮堂网格地 Y=62）
 * - 自动记住玩家进入前的原维度与坐标，再次触发即原路返回
 */
public final class DevDimension {

    public static final ResourceKey<Level> DEV_SANDBOX = ResourceKey.create(
            Registries.DIMENSION, new ResourceLocation(GoetyArcanaMod.MOD_ID, "dev_sandbox"));

    private static final String TAG_DIM = "GoetyArcanaDevReturnDim";
    private static final String TAG_X = "GoetyArcanaDevReturnX";
    private static final String TAG_Y = "GoetyArcanaDevReturnY";
    private static final String TAG_Z = "GoetyArcanaDevReturnZ";

    private DevDimension() {}

    public static boolean toggleDevDimension(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;

        if (player.level().dimension().equals(DEV_SANDBOX)) {
            CompoundTag data = player.getPersistentData();
            ResourceKey<Level> targetKey = Level.OVERWORLD;
            double rx = 0.5, ry = 80.0, rz = 0.5;
            if (data.contains(TAG_DIM)) {
                ResourceLocation rl = ResourceLocation.tryParse(data.getString(TAG_DIM));
                if (rl != null) targetKey = ResourceKey.create(Registries.DIMENSION, rl);
                rx = data.getDouble(TAG_X);
                ry = data.getDouble(TAG_Y);
                rz = data.getDouble(TAG_Z);
            }
            ServerLevel back = server.getLevel(targetKey);
            if (back == null) back = server.overworld();
            player.teleportTo(back, rx, ry, rz, player.getYRot(), player.getXRot());
            player.displayClientMessage(Component.literal("[ARCA DEV] 已返回 " + back.dimension().location()), true);
            return true;
        }

        ServerLevel devLevel = server.getLevel(DEV_SANDBOX);
        if (devLevel == null) {
            player.displayClientMessage(Component.literal("[ARCA DEV] 未找到 dev_sandbox 维度，请检查 src/dev/resources 数据包！"), false);
            return false;
        }
        CompoundTag data = player.getPersistentData();
        data.putString(TAG_DIM, player.level().dimension().location().toString());
        data.putDouble(TAG_X, player.getX());
        data.putDouble(TAG_Y, player.getY());
        data.putDouble(TAG_Z, player.getZ());

        ensureSpawnPad(devLevel);
        player.teleportTo(devLevel, 0.5, 64.0, 0.5, player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("[ARCA DEV] 已进入 Dev 试炼维度！可用 /place structure goetyarcana:dream_spiral_sanctum ~ ~ ~ 预览双螺旋星塔"), true);
        return true;
    }

    /** 首次进入时在 (0, 62, 0) 铺设 17x17 亮堂试炼棋盘起点台。 */
    private static void ensureSpawnPad(ServerLevel level) {
        if (!level.getBlockState(new BlockPos(0, 62, 0)).is(Blocks.SEA_LANTERN)) {
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    boolean border = Math.abs(x) == 8 || Math.abs(z) == 8;
                    if (x == 0 && z == 0) {
                        level.setBlockAndUpdate(new BlockPos(x, 62, z), Blocks.SEA_LANTERN.defaultBlockState());
                    } else if (border) {
                        level.setBlockAndUpdate(new BlockPos(x, 62, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                    } else {
                        level.setBlockAndUpdate(new BlockPos(x, 62, z),
                                ((x + z) & 1) == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState());
                    }
                }
            }
        }
    }
}
