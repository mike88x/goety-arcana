package com.goetyarcana.entity;

import com.goetyarcana.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;

public abstract class DreamLandMob extends PathfinderMob {
    protected DreamLandMob(EntityType<? extends DreamLandMob> type, Level level) {
        super(type, level);
        setPathfindingMalus(BlockPathTypes.WATER, -1);
    }

    @Override public boolean removeWhenFarAway(double distanceSquared) { return false; }

    public static boolean canSpawn(EntityType<? extends DreamLandMob> type, ServerLevelAccessor level,
                                   MobSpawnType reason, BlockPos pos, RandomSource random) {
        var below = level.getBlockState(pos.below());
        return (below.is(ModBlocks.DREAM_TURF.get()) || below.is(ModBlocks.DREAM_STONE.get()))
                && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty();
    }

    protected static AttributeSupplier.Builder attributes(double hp, double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, hp).add(Attributes.MOVEMENT_SPEED, speed);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.85));
    }
}
