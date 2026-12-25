package com.goetyarcana.event;

import com.goetyarcana.block.SanctumSealNodeBlock;
import com.goetyarcana.entity.DreamMimicEntity;
import com.goetyarcana.entity.RiftStalkerEntity;
import com.goetyarcana.entity.SanctumWardenEntity;
import com.goetyarcana.entity.SanctumWardenEntity.WardenClass;
import com.goetyarcana.entity.SanctumWardenEntity.WardenFaction;
import com.goetyarcana.entity.ShriekWraithEntity;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 苍月螺旋星塔 Phase 3B V2 全塔立体布防控制器（11 处唤醒点，共 28 名驻军）：
 * - 6 座印柱守印编制小队（bit 0..5，共 17 只，需清空方能点亮印柱）
 * - 5 处螺旋走廊 / 偏殿 / 星冠巡逻伏击点（bit 6..10，共 11 只）
 * 完全兼容主工程防友伤事件、安全找平落位与 DreamSanctumSavedData.garrison(level)。
 */
@Mod.EventBusSubscriber(modid = com.goetyarcana.GoetyArcanaMod.MOD_ID)
public final class DreamSanctumGarrison {

    private static final double WAKE_RADIUS = 18.0D;
    private static final double CHECK_RADIUS = 22.0D;

    private record WardenSpec(WardenClass role, WardenFaction primary, @Nullable WardenFaction secondary) {}
    private record SquadSpec(List<WardenSpec> wardens, int mimics) {}

    private DreamSanctumGarrison() {}

    private static boolean isDefender(@Nullable Entity entity) {
        if (entity == null) return false;
        if (entity instanceof SanctumWardenEntity || entity instanceof DreamMimicEntity
                || entity instanceof ShriekWraithEntity || entity instanceof RiftStalkerEntity) return true;
        for (String tag : entity.getTags()) {
            if (tag.startsWith("goetyarcana_warden_minion:")) return true;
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

    private static SquadSpec sealSquad(int bit) {
        return switch (bit) {
            case 0 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.SOUL, null),
                    new WardenSpec(WardenClass.RANGER, WardenFaction.FROST, null)), 0);
            case 1 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.NETHER, null),
                    new WardenSpec(WardenClass.SUMMONER, WardenFaction.WILD, null)), 0);
            case 2 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.MAGE, WardenFaction.VOID, null),
                    new WardenSpec(WardenClass.SUMMONER, WardenFaction.SHRIEK, null)), 1);
            case 3 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.MAGE, WardenFaction.WILD, null),
                    new WardenSpec(WardenClass.RANGER, WardenFaction.SOUL, null)), 1);
            case 4 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.MAGE, WardenFaction.SOUL, WardenFaction.VOID),
                    new WardenSpec(WardenClass.RANGER, WardenFaction.FROST, WardenFaction.SHRIEK)), 2);
            default -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.NETHER, WardenFaction.FROST),
                    new WardenSpec(WardenClass.SUMMONER, WardenFaction.WILD, WardenFaction.VOID)), 1);
        };
    }

    private static SquadSpec ambushSquad(int bit) {
        return switch (bit) {
            case 6 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.SOUL, null),
                    new WardenSpec(WardenClass.MAGE, WardenFaction.SHRIEK, null)), 0);
            case 7 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.RANGER, WardenFaction.FROST, null),
                    new WardenSpec(WardenClass.SUMMONER, WardenFaction.SOUL, null)), 0);
            case 8 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.NETHER, null),
                    new WardenSpec(WardenClass.MAGE, WardenFaction.SOUL, null)), 1);
            case 9 -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.RANGER, WardenFaction.WILD, WardenFaction.NETHER),
                    new WardenSpec(WardenClass.SUMMONER, WardenFaction.SHRIEK, WardenFaction.VOID)), 0);
            default -> new SquadSpec(List.of(
                    new WardenSpec(WardenClass.WARRIOR, WardenFaction.SOUL, WardenFaction.NETHER),
                    new WardenSpec(WardenClass.MAGE, WardenFaction.FROST, WardenFaction.VOID)), 1);
        };
    }

    public static void tickWakeNearby(ServerLevel level, ServerPlayer player, DreamSanctumLayout layout) {
        if (!layout.spiral() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        int unlocked = DreamSanctumSavedData.get(level).getUnlockedTier(layout.key());

        // 1) 唤醒当前层印柱守印编制（bit 0..5，共 17 只）
        if (unlocked <= 3) {
            for (int idx = 0; idx < 2; idx++) {
                BlockPos pos = layout.node(level, unlocked, idx);
                if (level.hasChunkAt(pos) && player.position().distanceToSqr(pos.getCenter()) <= WAKE_RADIUS * WAKE_RADIUS) {
                    wake(level, player, layout, unlocked, idx, pos);
                }
            }
        }

        // 2) 唤醒 5 处螺旋走廊 / 书阁 / 星冠巡逻伏击点（bit 6..10，共 11 只）
        int[][] ambushes = {
                {6, 2, 20, 10, 20},  // 塔底大厅
                {7, 2, 20, 42, 8},   // mid1 外螺旋中段
                {8, 2, 20, 49, 53},  // 古魂书阁·星铁锻厅
                {9, 3, 20, 68, 8},   // mid2 高空外螺旋
                {10, 4, 20, 92, 26}, // 塔巅星冠前哨
        };
        for (int[] a : ambushes) {
            int bit = a[0], reqTier = a[1];
            if (unlocked < reqTier) continue;
            BlockPos pos = layout.at(a[2], a[3], a[4]);
            if (level.hasChunkAt(pos) && player.position().distanceToSqr(pos.getCenter()) <= WAKE_RADIUS * WAKE_RADIUS) {
                wakeAmbush(level, player, layout, bit, pos);
            }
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
        if (!spawnSquad(level, pos, sealSquad(bit), tag)) return false;
        data.markGarrisonAwakened(layout.key(), bit);
        player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.garrison_awaken")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static void wakeAmbush(ServerLevel level, ServerPlayer player, DreamSanctumLayout layout,
                                   int bit, BlockPos pos) {
        var data = DreamSanctumSavedData.garrison(level);
        if (data.isGarrisonAwakened(layout.key(), bit)) return;
        String tag = layout.key() + ":ambush:" + bit;
        if (spawnSquad(level, pos, ambushSquad(bit), tag)) {
            data.markGarrisonAwakened(layout.key(), bit);
        }
    }

    private static boolean spawnSquad(ServerLevel level, BlockPos anchor, SquadSpec spec, String tag) {
        List<Mob> spawned = new ArrayList<>();
        for (WardenSpec ws : spec.wardens()) {
            SanctumWardenEntity w = ModEntities.SANCTUM_WARDEN.get().create(level);
            if (w == null || !place(level, w, anchor, spawned)) {
                spawned.forEach(Entity::discard);
                return false;
            }
            w.configure(ws.role(), ws.primary(), ws.secondary(), w.blockPosition(), tag);
            if (!level.addFreshEntity(w)) {
                spawned.forEach(Entity::discard);
                return false;
            }
            spawned.add(w);
        }
        for (int i = 0; i < spec.mimics(); i++) {
            DreamMimicEntity m = ModEntities.DREAM_MIMIC.get().create(level);
            if (m == null || !place(level, m, anchor, spawned)) {
                spawned.forEach(Entity::discard);
                return false;
            }
            m.setAnchor(m.blockPosition(), tag);
            if (!level.addFreshEntity(m)) {
                spawned.forEach(Entity::discard);
                return false;
            }
            m.shiftDisguise();
            spawned.add(m);
        }
        return !spawned.isEmpty();
    }

    private static boolean place(ServerLevel level, Mob mob, BlockPos center, List<Mob> others) {
        // 先尝试分散落位（避开中心格与讲台，并与同队水平间距 >= 2.2 格防刷出叠罗汉）
        for (int pass = 0; pass < 2; pass++) {
            double minSq = pass == 0 ? (2.2D * 2.2D) : 0.0D;
            for (BlockPos candidate : BlockPos.withinManhattan(center.below(), 5, 2, 5)) {
                if (candidate.getX() == center.getX() && candidate.getZ() == center.getZ()) continue;
                if (!level.hasChunkAt(candidate) || !level.getBlockState(candidate.below())
                        .isFaceSturdy(level, candidate.below(), Direction.UP)) continue;
                double cx = candidate.getX() + 0.5D;
                double cz = candidate.getZ() + 0.5D;
                if (minSq > 0.0D) {
                    boolean tooClose = others.stream().anyMatch(o -> {
                        double dx = o.getX() - cx;
                        double dz = o.getZ() - cz;
                        return dx * dx + dz * dz < minSq;
                    });
                    if (tooClose) continue;
                }
                mob.moveTo(cx, candidate.getY(), cz, level.random.nextFloat() * 360.0F, 0.0F);
                AABB box = mob.getBoundingBox();
                boolean overlaps = others.stream().anyMatch(o -> o.getBoundingBox().intersects(box));
                if (overlaps) continue;
                if (level.noCollision(mob, box) && !level.containsAnyLiquid(box)
                        && level.getEntitiesOfClass(LivingEntity.class, box).isEmpty()) return true;
            }
        }
        return false;
    }

    public static boolean checkCanActivate(ServerPlayer player, ServerLevel level, int tier, BlockPos nodePos) {
        if (player.isCreative() || level.getDifficulty() == Difficulty.PEACEFUL) return true;
        var layout = DreamSanctumGuard.find(level, nodePos);
        if (layout == null || !layout.spiral()) return true;
        int idx = nodePos.equals(layout.node(level, tier, 0)) ? 0 : 1;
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
