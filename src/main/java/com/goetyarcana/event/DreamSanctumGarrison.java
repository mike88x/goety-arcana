package com.goetyarcana.event;

import com.goetyarcana.entity.DreamMimicEntity;
import com.goetyarcana.entity.SanctumWardenEntity;
import com.goetyarcana.entity.SanctumWardenEntity.WardenClass;
import com.goetyarcana.entity.SanctumWardenEntity.WardenFaction;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.Vex;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.Difficulty;
import net.minecraft.core.Direction;
import com.goetyarcana.block.SanctumSealNodeBlock;
import com.goetyarcana.registry.ModBlocks;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 苍月螺旋星塔 Phase 3B 守印驻军唤醒与校验控制器。
 * 在 DreamSanctumGuard.onPlayerTick 与 canPassTrialGate 中调用即可完成闭环。
 */
@Mod.EventBusSubscriber(modid = com.goetyarcana.GoetyArcanaMod.MOD_ID)
public final class DreamSanctumGarrison {

    private static final double WAKE_RADIUS = 18.0D;
    private static final double CHECK_RADIUS = 22.0D;

    private DreamSanctumGarrison() {}

    private static boolean isDefender(Entity entity) {
        if (entity instanceof SanctumWardenEntity || entity instanceof DreamMimicEntity) return true;
        if (entity instanceof Zombie || entity instanceof Vex) {
            for (String tag : entity.getTags()) if (tag.startsWith("goetyarcana_warden_minion:")) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void preventFriendlyFire(LivingAttackEvent event) {
        if (isDefender(event.getEntity()) && isDefender(event.getSource().getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void preventInfighting(LivingChangeTargetEvent event) {
        if (isDefender(event.getEntity()) && isDefender(event.getNewTarget())) event.setNewTarget(null);
    }

    public static String nodeKey(long sanctumKey, int tier, int index) {
        return sanctumKey + ":" + tier + ":" + index;
    }

    public static void tickWakeNearby(ServerLevel level, ServerPlayer player, DreamSanctumLayout layout) {
        if (!layout.spiral() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        int tier = DreamSanctumSavedData.get(level).getUnlockedTier(layout.key());
        if (tier > 3) return;
        for (int idx = 0; idx < 2; idx++) {
            BlockPos pos = layout.node(level, tier, idx);
            if (player.position().distanceToSqr(pos.getCenter()) <= WAKE_RADIUS * WAKE_RADIUS && level.hasChunkAt(pos))
                wake(level, player, layout, tier, idx, pos);
        }
    }

    private static boolean wake(ServerLevel level, ServerPlayer player, DreamSanctumLayout layout,
                                int tier, int idx, BlockPos pos) {
        var data = DreamSanctumSavedData.garrison(level);
        int bit = (tier - 1) * 2 + idx;
        if (data.isGarrisonAwakened(layout.key(), bit)) return true;
        var state = level.getBlockState(pos);
        if (!state.is(ModBlocks.SANCTUM_SEAL_NODE.get()) || state.getValue(SanctumSealNodeBlock.TIER) != tier
                || state.getValue(SanctumSealNodeBlock.LIT)) return false;
        String tag = nodeKey(layout.key(), tier, idx);
        WardenClass role = switch (bit) {
            case 0, 5 -> WardenClass.WARRIOR;
            case 1 -> WardenClass.RANGER;
            case 3 -> WardenClass.SUMMONER;
            default -> WardenClass.MAGE;
        };
        WardenFaction faction = switch (bit) {
            case 1 -> WardenFaction.FROST;
            case 2 -> WardenFaction.VOID;
            case 3 -> WardenFaction.WILD;
            case 5 -> WardenFaction.NETHER;
            default -> WardenFaction.SOUL;
        };
        WardenFaction secondary = tier != 3 ? null : idx == 0 ? WardenFaction.VOID : WardenFaction.FROST;
        var warden = ModEntities.SANCTUM_WARDEN.get().create(level);
        if (warden == null || !place(level, warden, pos, null)) return false;
        warden.configure(role, faction, secondary, warden.blockPosition(), tag);
        DreamMimicEntity mimic = null;
        if (tier > 1) {
            mimic = ModEntities.DREAM_MIMIC.get().create(level);
            if (mimic == null || !place(level, mimic, pos, warden)) return false;
            mimic.setAnchor(mimic.blockPosition(), tag);
        }
        if (!level.addFreshEntity(warden)) return false;
        if (mimic != null) {
            if (!level.addFreshEntity(mimic)) {
                warden.discard();
                return false;
            }
            mimic.shiftDisguise();
        }
        data.markGarrisonAwakened(layout.key(), bit);
        player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.garrison_awaken")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static boolean place(ServerLevel level, Mob mob, BlockPos node, Mob other) {
        for (BlockPos candidate : BlockPos.withinManhattan(node.below(), 4, 2, 4)) {
            if (candidate.getX() == node.getX() && candidate.getZ() == node.getZ()) continue;
            if (!level.hasChunkAt(candidate) || !level.getBlockState(candidate.below())
                    .isFaceSturdy(level, candidate.below(), Direction.UP)) continue;
            mob.moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 0, 0);
            AABB box = mob.getBoundingBox();
            if (other != null && other.getBoundingBox().intersects(box)) continue;
            if (level.noCollision(mob, box) && !level.containsAnyLiquid(box)
                    && level.getEntitiesOfClass(LivingEntity.class, box).isEmpty()) return true;
        }
        return false;
    }

    public static boolean checkCanActivate(ServerPlayer player, ServerLevel level, int tier, BlockPos nodePos) {
        if (player.isCreative() || level.getDifficulty() == Difficulty.PEACEFUL) return true;
        var layout = DreamSanctumGuard.find(level, nodePos);
        if (layout == null || !layout.spiral()) return true;
        int idx = nodePos.equals(layout.node(level, tier, 0)) ? 0 : 1;
        // A click can arrive before the first 5-tick proximity check.
        if (!wake(level, player, layout, tier, idx, nodePos)) return false;
        String tag = nodeKey(layout.key(), tier, idx);
        List<LivingEntity> alive = level.getEntitiesOfClass(LivingEntity.class, new AABB(nodePos).inflate(CHECK_RADIUS),
                e -> e.isAlive() && ((e instanceof SanctumWardenEntity w && tag.equals(w.getGarrisonTag()))
                        || (e instanceof DreamMimicEntity m && tag.equals(m.getGarrisonTag()))));
        if (alive.isEmpty()) return true;
        for (LivingEntity e : alive) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));
        player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.garrison_alive", alive.size())
                .withStyle(ChatFormatting.RED), true);
        return false;
    }
}
