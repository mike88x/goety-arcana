package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamGazerEntity;
import com.goetyarcana.entity.DreamJellyEntity;
import com.goetyarcana.entity.DreamMantaEntity;
import com.goetyarcana.entity.SoulTricksterEntity;
import com.goetyarcana.entity.DreamLandMob;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamSpawns {
    private DreamSpawns() {}

    public static void register(SpawnPlacementRegisterEvent event) {
        var surface = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        var ground = SpawnPlacements.Type.ON_GROUND;
        var air = SpawnPlacements.Type.NO_RESTRICTIONS;
        var replace = SpawnPlacementRegisterEvent.Operation.REPLACE;
        event.register(ModEntities.MOSS_FAWN.get(), ground, surface, DreamLandMob::canSpawn, replace);
        event.register(ModEntities.LUNAR_HARE.get(), ground, surface, DreamLandMob::canSpawn, replace);
        event.register(ModEntities.LUNAR_SNAIL.get(), ground, surface, DreamLandMob::canSpawn, replace);
        event.register(ModEntities.DREAM_JELLY.get(), air, surface, DreamJellyEntity::canSpawn, replace);
        event.register(ModEntities.DREAM_GAZER.get(), air, surface, DreamSpawns::aboveGround, replace);
        event.register(ModEntities.SOUL_TRICKSTER.get(), air, surface, DreamSpawns::aboveGround, replace);
        event.register(ModEntities.DREAM_MANTA.get(), air, surface, (type, level, reason, pos, rng) -> {
            if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
            boolean sea = level.getBiome(pos).is(DreamJellyEntity.SEA);
            int base = sea ? level.getSeaLevel() : level.getHeight(surface, pos.getX(), pos.getZ());
            int gap = pos.getY() - base;
            if (gap < (sea ? -32 : -4) || gap > (sea ? 24 : 18)) return false;
            if (!clearForManta(level, pos, sea) || !clearForManta(level, pos.above(), sea)) return false;
            return level.getEntitiesOfClass(DreamMantaEntity.class, new AABB(pos).inflate(80)).size() < 3;
        }, replace);
    }

    private static boolean clearForManta(ServerLevelAccessor level, BlockPos pos, boolean sea) {
        return level.isEmptyBlock(pos) || (sea && level.getFluidState(pos).is(FluidTags.WATER)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty());
    }

    private static boolean aboveGround(EntityType<?> type, ServerLevelAccessor level, MobSpawnType reason,
                                       BlockPos pos, RandomSource rng) {
        int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        int gap = pos.getY() - groundY;
        if (gap < 0 || gap > 6 || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())
                || !level.getFluidState(pos.atY(groundY - 1)).isEmpty()
                || !level.getFluidState(pos.below()).isEmpty()) return false;
        if (reason != MobSpawnType.NATURAL) return true;
        if (type == ModEntities.DREAM_GAZER.get()) {
            if (rng.nextInt(40) != 0) return false;
            long now = level.getLevel().getGameTime();
            AABB scanBox = new AABB(pos).inflate(160);
            for (DreamGazerEntity gazer : level.getEntitiesOfClass(DreamGazerEntity.class, scanBox)) {
                if (gazer.isActiveHaunt() || gazer.blockPosition().distSqr(pos) <= 128 * 128) return false;
            }
            for (Player player : level.getEntitiesOfClass(Player.class, scanBox)) {
                if (!player.isAlive() || player.isSpectator()) continue;
                if (player.blockPosition().distSqr(pos) < 36 * 36 || player.hasEffect(ModEffects.DREAM_GLITCH.get())
                        || DreamGazerEntity.isOnCooldown(player, now)) return false;
            }
            return true;
        }
        return rng.nextInt(4) == 0 && level.getEntitiesOfClass(SoulTricksterEntity.class, new AABB(pos).inflate(56)).isEmpty();
    }

    // Vanilla samples only up to the surface on flat terrain. Raise natural spawns before they enter the world.
    @SubscribeEvent
    public static void liftSpawn(MobSpawnEvent.FinalizeSpawn event) {
        var mob = event.getEntity();
        if (event.getSpawnType() != MobSpawnType.NATURAL
                && !(mob instanceof DreamMantaEntity && event.getSpawnType() == MobSpawnType.CHUNK_GENERATION)) return;
        var level = event.getLevel();
        int lift;
        if (mob instanceof DreamJellyEntity && mob.getBlockY() == level.getSeaLevel()) {
            lift = 2 + mob.getRandom().nextInt(9);
            if (!DreamJellyEntity.canSpawn(ModEntities.DREAM_JELLY.get(), level, MobSpawnType.NATURAL,
                    mob.blockPosition().above(lift), mob.getRandom())) {
                event.setSpawnCancelled(true);
                return;
            }
        } else if (mob instanceof DreamGazerEntity || mob instanceof SoulTricksterEntity) {
            lift = 1 + mob.getRandom().nextInt(2);
            // A player on higher terrain can be closer after the final lift.
            if (mob instanceof DreamGazerEntity && !level.getEntitiesOfClass(Player.class,
                    mob.getBoundingBox().inflate(39), p -> p.isAlive() && !p.isSpectator()
                            && p.distanceToSqr(mob.getX(), mob.getY() + lift, mob.getZ()) < 36 * 36).isEmpty()) {
                event.setSpawnCancelled(true);
                return;
            }
        } else if (mob instanceof DreamMantaEntity) {
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mob.getBlockX(), mob.getBlockZ());
            int targetY = Math.max(level.getSeaLevel(), surface) + 5 + mob.getRandom().nextInt(8);
            lift = Math.max(0, targetY - mob.getBlockY());
        } else return;
        var box = mob.getBoundingBox().move(0, lift, 0);
        if (level.noCollision(mob, box) && !level.containsAnyLiquid(box))
            mob.setPos(mob.getX(), mob.getY() + lift, mob.getZ());
        else event.setSpawnCancelled(true);
    }
}
