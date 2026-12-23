package com.goetyarcana.entity;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DreamJellyEntity extends Mob {
    public static final ResourceKey<Biome> SEA = ResourceKey.create(Registries.BIOME,
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_dream_sea"));
    private Vec3 destination;
    private Vec3 lastSea;

    public DreamJellyEntity(EntityType<? extends DreamJellyEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 6);
    }

    @Override public boolean canBreatheUnderwater() { return true; }
    @Override public boolean removeWhenFarAway(double distanceSquared) { return distanceSquared > 128 * 128; }
    @Override protected SoundEvent getAmbientSound() { return ModSounds.DREAM_JELLY_PULSE.get(); }
    @Override public boolean checkSpawnObstruction(LevelReader level) { return level.isUnobstructed(this); }

    public static boolean canSpawn(EntityType<? extends Mob> type, ServerLevelAccessor level,
                                   MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        int sea = level.getSeaLevel();
        if (pos.getY() < sea - 28 || pos.getY() > sea + 12 || !level.hasChunkAt(pos)
                || !level.getBiome(pos).is(SEA)) return false;
        if (!level.getBlockState(pos.atY(sea - 1)).is(Blocks.WATER)
                || !level.isEmptyBlock(pos.atY(sea)) || !level.isEmptyBlock(pos.atY(sea + 1))) return false;
        return level.getEntitiesOfClass(DreamJellyEntity.class, new AABB(pos).inflate(48)).size() < 8;
    }

    private static boolean overSea(LevelReader level, BlockPos pos) {
        int sea = level.getSeaLevel();
        if (pos.getY() < sea - 3 || pos.getY() > sea + 10 || !level.hasChunkAt(pos)
                || !level.getBiome(pos).is(SEA)) return false;
        for (int y = sea - 1; y >= Math.min(sea - 1, pos.getY()); y--) {
            if (!level.getBlockState(pos.atY(y)).is(Blocks.WATER)) return false;
        }
        for (int y = sea; y <= pos.getY(); y++) {
            if (!level.isEmptyBlock(pos.atY(y))) return false;
        }
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (level().isClientSide || !isAlive()) return;
        boolean safe = overSea(level(), blockPosition());
        if (safe) lastSea = position();
        if (!safe && lastSea != null && overSea(level(), BlockPos.containing(lastSea))) {
            destination = lastSea;
        } else if (destination == null || tickCount % 100 == 0 || distanceToSqr(destination) < 1) {
            destination = lastSea;
            for (int i = 0; i < 8; i++) {
                BlockPos p = blockPosition().offset(random.nextInt(17) - 8, 0, random.nextInt(17) - 8)
                        .atY(level().getSeaLevel() + 2 + random.nextInt(7));
                if (overSea(level(), p)) {
                    destination = Vec3.atCenterOf(p);
                    break;
                }
            }
        }
        if (destination == null) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 drift = destination.subtract(position()).normalize().scale(0.065)
                .add(0, 0.026 * Math.sin(tickCount * 0.09), 0);
        if (safe && !overSea(level(), BlockPos.containing(position().add(drift)))) {
            drift = drift.reverse();
            destination = null;
            if (!overSea(level(), BlockPos.containing(position().add(drift)))) drift = Vec3.ZERO;
        }
        setDeltaMovement(drift);
        move(MoverType.SELF, drift);
    }
}
