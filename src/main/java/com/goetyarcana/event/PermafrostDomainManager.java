package com.goetyarcana.event;

import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** 永冬寒域：内存领域列表，不改写生物群系/方块。 */
public class PermafrostDomainManager {

    public record Domain(int id, String dim, double x, double y, double z,
                         float radius, long endTick) {
    }

    private static final List<Domain> DOMAINS = new ArrayList<>();
    private static int nextId = 1;

    public static int create(ServerLevel level, double x, double y, double z) {
        int id = nextId++;
        DOMAINS.add(new Domain(id, level.dimension().location().toString(),
                x, y, z, 13.0F, level.getGameTime() + 280L));
        return id;
    }

    public static List<Domain> active(ServerLevel level) {
        String dim = level.dimension().location().toString();
        DOMAINS.removeIf(d -> d.endTick() < level.getGameTime());
        return DOMAINS.stream().filter(d -> d.dim().equals(dim)).toList();
    }

    public static boolean isInColdEnvironment(Level level, BlockPos pos) {
        if (level.getBiome(pos).value().coldEnoughToSnow(pos)) {
            return true;
        }
        if (level instanceof ServerLevel server) {
            for (Domain d : active(server)) {
                if (d.x() * d.x() >= 0 && squaredDistance(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        d.x(), d.y(), d.z()) <= d.radius() * d.radius()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double squaredDistance(double x, double y, double z, double dx, double dy, double dz) {
        return (x - dx) * (x - dx) + (z - dz) * (z - dz);
    }

    public static void tick(ServerLevel level) {
        List<Domain> list = active(level);
        if (list.isEmpty()) {
            return;
        }
        if (level.getGameTime() % 12L != 0L) {
            return;
        }
        for (Domain d : list) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class,
                    new net.minecraft.world.phys.AABB(d.x() - d.radius(), d.y() - 4.0D, d.z() - d.radius(),
                            d.x() + d.radius(), d.y() + 6.0D, d.z() + d.radius()),
                    m -> m.isAlive())) {
                double dx = mob.getX() - d.x();
                double dz = mob.getZ() - d.z();
                if (dx * dx + dz * dz > d.radius() * d.radius()) {
                    continue;
                }
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true));
                mob.setTicksFrozen(Math.min(300, mob.getTicksFrozen() + 40));
                mob.hurt(ModDamageTypes.source(level, ModDamageTypes.FROST_SPLASH, null, null), 3.5F);
            }
        }
    }

    public static void clearAll(ServerLevel level) {
        String dim = level.dimension().location().toString();
        DOMAINS.removeIf(d -> d.dim().equals(dim));
    }
}
