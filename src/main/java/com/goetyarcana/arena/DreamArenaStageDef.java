package com.goetyarcana.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

public record DreamArenaStageDef(String id, ResourceLocation templateId, int sizeX, int sizeY, int sizeZ,
                                 int floorBlockY, double safeRadius, String skyThemeId,
                                 @Nullable ResourceLocation bgmHint) {
    public BlockPos center(int instance) {
        return new BlockPos(DreamArenaStageRegistry.indexOf(this) * DreamArenaStageRegistry.SLOT_STRIDE,
                DreamArenaStageRegistry.ARENA_BASE_Y, Math.multiplyExact(instance, DreamArenaStageRegistry.SLOT_STRIDE));
    }

    public BlockPos origin(int instance) {
        return center(instance).offset(-sizeX / 2, -floorBlockY, -sizeZ / 2);
    }

    public Vec3 spawn(int instance) {
        return Vec3.atBottomCenterOf(center(instance).above());
    }

    public Vec3 destination(int instance, Vec3 offset) {
        double r = offset.horizontalDistance();
        double scale = r > safeRadius - 1.5 ? (safeRadius - 1.5) / r : 1;
        return spawn(instance).add(offset.x * scale, Math.max(0, offset.y), offset.z * scale);
    }
}
