package com.goetyarcana.event;

import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.block.SanctumBarrierBlock;
import com.goetyarcana.block.SanctumSealNodeBlock;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamSanctumGuard {
    private static boolean sealExempt(@Nullable Entity entity) {
        return entity instanceof ServerPlayer p && com.goetyarcana.combat.OmniforgeGear.usurper(p);
    }

    public static void onSanctumCrownActivate(ServerPlayer player) {
        ServerLevel arena = DreamArenaManager.arena(player);
        var slot = arena == null ? null : DreamArenaSession.get(arena).instance(0);
        String targetStage = slot == null || slot.stage() == null ? "pale_moon" : slot.stage().id();
        if (!DreamArenaManager.enterArena(player, targetStage, 0)) {
            player.displayClientMessage(Component.translatable("message.goetyarcana.arena.failed")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @SubscribeEvent
    public static void onRightClickCrown(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !isSupportedDimension(player.serverLevel())) return;
        var layout = find(player.serverLevel(), event.getPos());
        if (layout == null || !layout.isCrownPortal(event.getPos())) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        int unlocked = DreamSanctumSavedData.get(player.serverLevel()).getUnlockedTier(layout.key());
        if (unlocked < 4 && !player.isCreative() && !sealExempt(player)) {
            player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.locked_tier", unlocked)
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        onSanctumCrownActivate(player);
    }

    private static final ResourceLocation SANCTUM_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_grand_sanctum");
    private static final ResourceLocation SPIRAL_SANCTUM_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_spiral_sanctum");
    private static final ResourceLocation DEV_SANDBOX_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dev_sandbox");
    private static final int[] SOUL_COST = {0, 100, 150, 200};
    private record SafeSpot(long temple, Vec3 position) {}
    private static final Map<ServerPlayer, SafeSpot> LAST_SAFE = new WeakHashMap<>();
    private DreamSanctumGuard() {}

    private static boolean isSupportedDimension(ServerLevel level) {
        return level.dimension() == ModDimensions.DREAM_ABYSS
                || level.dimension().location().equals(DEV_SANDBOX_ID);
    }

    @Nullable
    static DreamSanctumLayout find(ServerLevel level, BlockPos pos) {
        if (!isSupportedDimension(level) || !level.hasChunkAt(pos)) return null;
        var placed = DreamSanctumSavedData.get(level).placedAt(level, pos);
        if (placed != null) return placed;

        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        // 1) 优先匹配新版苍月螺旋星塔（start_height.absolute = 62）
        Structure spiral = reg.get(SPIRAL_SANCTUM_ID);
        if (spiral != null) {
            StructureStart sStart = level.structureManager().getStructureAt(pos.atY(62), spiral);
            if (sStart.isValid() && !sStart.getPieces().isEmpty()
                    && sStart.getPieces().get(0) instanceof PoolElementStructurePiece basePiece) {
                var layout = new DreamSanctumLayout(basePiece.getPosition(), basePiece.getRotation(), true);
                if (layout.boundary().contains(pos.getCenter())) return layout;
            }
        }
        // 2) 兼容旧版方形寂梦万法神殿
        Structure sanctum = reg.get(SANCTUM_ID);
        if (sanctum == null) return null;
        StructureStart start = level.structureManager().getStructureAt(pos.atY(89), sanctum);
        if (!start.isValid() || start.getPieces().isEmpty()
                || !(start.getPieces().get(0) instanceof PoolElementStructurePiece nave)) return null;
        var layout = new DreamSanctumLayout(nave.getPosition(), nave.getRotation(), false);
        return layout.boundary().contains(pos.getCenter()) ? layout : null;
    }

    public static void registerPlacedGate(ServerLevel level, BlockPos pos) {
        if (!isSupportedDimension(level) || find(level, pos) != null) return;
        var layout = DreamSanctumLayout.fromGate(level, pos);
        if (layout != null) DreamSanctumSavedData.get(level).registerPlaced(level, layout);
    }

    private static boolean isInsideProtected(ServerLevel level, BlockPos pos) {
        return find(level, pos) != null;
    }

    private static boolean isExempt(@Nullable Entity entity) {
        return entity instanceof Player p && (p.isCreative() || p.isSpectator());
    }

    private static void warnProtected(Player player) {
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.protected")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    public static boolean canPassTrialGate(ServerPlayer player, int tier, BlockPos nodePos) {
        return DreamSanctumGarrison.checkCanActivate(player, player.serverLevel(), tier, nodePos);
    }

    /** 右键激活万法封印印柱（扣除灵魂能量 → 点亮印柱 → 同 tier 全部点亮即震碎光幕并持久化）。 */
    public static InteractionResult tryActivateNode(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        int tier = state.getValue(SanctumSealNodeBlock.TIER);
        if (state.getValue(SanctumSealNodeBlock.LIT)) {
            player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.node_already_lit")
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }
        registerPlacedGate(level, pos);
        var layout = find(level, pos);
        if (layout == null) return InteractionResult.FAIL;
        // Opposite wings can be outside the player's view distance. Load only on interaction.
        if (layout.spiral() && tier >= 1 && tier <= 3) {
            for (int i = 0; i < 2; i++) level.getChunkAt(layout.node(tier, i));
        }
        if (!layout.hasPair(level, tier)) return InteractionResult.FAIL;
        BlockPos first = layout.node(level, tier, 0), second = layout.node(level, tier, 1);
        if (!pos.equals(first) && !pos.equals(second)) return InteractionResult.FAIL;
        DreamSanctumSavedData data = DreamSanctumSavedData.get(level);
        int unlocked = data.getUnlockedTier(layout.key());
        if (tier != unlocked) {
            player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.locked_tier", unlocked)
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!canPassTrialGate(player, tier, pos)) {
            return InteractionResult.FAIL;
        }
        int cost = SOUL_COST[Math.min(tier, SOUL_COST.length - 1)];
        if (!player.isCreative()) {
            if (SEHelper.getSoulAmountInt(player) < cost) {
                player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.need_souls", cost)
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                return InteractionResult.FAIL;
            }
            SEHelper.decreaseSoulsNoDiscount(player, cost);
        }
        level.setBlock(pos, state.setValue(SanctumSealNodeBlock.LIT, true), Block.UPDATE_ALL);
        level.playSound(null, pos, ModSounds.SANCTUM_NODE_ACTIVATE.get(), SoundSource.BLOCKS, 1.0F, 0.95F + tier * 0.08F);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                18, 0.35, 0.35, 0.35, 0.03);

        BlockPos other = pos.equals(first) ? second : first;
        if (level.getBlockState(other).getValue(SanctumSealNodeBlock.LIT)) {
            var barrierPositions = layout.barriers(level, tier);
            data.setUnlockedTier(layout.key(), tier + 1);
            for (BlockPos bp : barrierPositions) {
                level.setBlock(bp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
                        6, 0.3, 0.3, 0.3, 0.04);
                level.sendParticles(ParticleTypes.PORTAL, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
                        6, 0.3, 0.3, 0.3, 0.25);
            }
            level.playSound(null, pos, ModSounds.SANCTUM_SEAL_BREAK.get(), SoundSource.BLOCKS, 1.2F, 1.0F);
            player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.seal_unlocked", tier)
                    .withStyle(ChatFormatting.GOLD), true);
        } else {
            player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.node_lit", tier, 1, 2)
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.SUCCESS;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || isExempt(player) || !player.isAlive() || player.tickCount % 5 != 0) return;
        ServerLevel level = player.serverLevel();
        var layout = find(level, player.blockPosition());
        if (layout == null) {
            LAST_SAFE.remove(player);
            return;
        }
        // 仅在寂梦魂渊维度启用边界禁飞逻辑，Dev 维度保留生存实测便利（仍拦截未解锁越阶）
        if (level.dimension() == ModDimensions.DREAM_ABYSS) {
            DreamAbyssTravel.enforceTempleBoundary(player, layout.boundary());
        }
        int unlocked = DreamSanctumSavedData.get(level).getUnlockedTier(layout.key());
        if (layout.tierAt(player.blockPosition()) <= unlocked || sealExempt(player)) {
            DreamSanctumGarrison.tickWakeNearby(level, player, layout);
            if (player.onGround() && !player.isPassenger())
                LAST_SAFE.put(player, new SafeSpot(layout.key(), player.position()));
            return;
        }
        SafeSpot last = LAST_SAFE.remove(player);
        Vec3 safe = last != null && last.temple() == layout.key()
                && level.noCollision(player, player.getBoundingBox().move(last.position().subtract(player.position())))
                ? last.position() : Vec3.atBottomCenterOf(layout.entrance());
        player.stopRiding();
        player.teleportTo(level, safe.x, safe.y, safe.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.locked_tier", unlocked)
                .withStyle(ChatFormatting.RED), true);
    }

    // ===== 2. 禁止挖掘 / 裂纹 / 放置 / 倒液 / 爆破 / 怪物拆块 / 瞬移越封 =====
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity().level() instanceof ServerLevel level && !isExempt(event.getEntity())) {
            if (isInsideProtected(level, event.getPosition().orElse(event.getEntity().blockPosition()))) {
                event.setNewSpeed(0.0F);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && !isExempt(event.getPlayer())) {
            if (isInsideProtected(level, event.getPos())) {
                event.setCanceled(true);
                warnProtected(event.getPlayer());
            }
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && !isExempt(event.getEntity())) {
            if (isInsideProtected(level, event.getPos())
                    || event instanceof BlockEvent.EntityMultiPlaceEvent multi
                    && multi.getReplacedBlockSnapshots().stream().anyMatch(b -> isInsideProtected(level, b.getPos()))) {
                event.setCanceled(true);
                if (event.getEntity() instanceof Player p) warnProtected(p);
            }
        }
    }

    @SubscribeEvent
    public static void onBucket(FillBucketEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || isExempt(event.getEntity())) return;
        if (!(event.getTarget() instanceof BlockHitResult bhr)) return;
        BlockPos pos = bhr.getBlockPos();
        if (!isInsideProtected(level, pos) && !isInsideProtected(level, pos.relative(bhr.getDirection()))) return;
        BlockState targetState = level.getBlockState(pos);
        // 放行给女巫坩埚添水与在无限水源池舀水，其余倒水/倒岩浆一律拦截
        boolean allowBrewingWater = (targetState.is(Blocks.WATER) && event.getEmptyBucket().is(net.minecraft.world.item.Items.BUCKET))
                || targetState.getBlock().getDescriptionId().contains("witch_cauldron");
        if (!allowBrewingWater) {
            event.setCanceled(true);
            warnProtected(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!isSupportedDimension(level)) return;
        event.getAffectedBlocks().removeIf(pos -> isInsideProtected(level, pos));
    }

    @SubscribeEvent
    public static void onMobGrief(EntityMobGriefingEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level
                && isInsideProtected(level, event.getEntity().blockPosition())) {
            event.setResult(Event.Result.DENY);
        }
    }

    // ===== 3. 右键光幕给予清晰解封指引（无需猜测是不是要杀怪！） =====
    @SubscribeEvent
    public static void onRightClickBarrier(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(ModBlocks.SANCTUM_BARRIER.get())) return;
        int tier = state.getValue(SanctumBarrierBlock.TIER);
        registerPlacedGate(level, pos);
        var layout = find(level, pos);
        int litCount = 0;
        boolean spiral = false;
        if (layout != null && layout.hasPair(level, tier)) {
            spiral = layout.spiral();
            for (int i = 0; i < 2; i++) {
                BlockState ns = level.getBlockState(layout.node(level, tier, i));
                if (ns.is(ModBlocks.SANCTUM_SEAL_NODE.get()) && ns.getValue(SanctumSealNodeBlock.LIT)) {
                    litCount++;
                }
            }
        }
        String hint;
        if (spiral) {
            hint = switch (tier) {
                case 1 -> "第 1 重苍月封印（已点亮 " + litCount + "/2）：请先点亮东西两座海门尖塔内的【苍月印柱】";
                case 2 -> "第 2 重苍月封印（已点亮 " + litCount + "/2）：请先点亮【万仪圣厅】与【女巫秘酿阁】内的【苍月印柱】";
                default -> "第 3 重苍月封印（已点亮 " + litCount + "/2）：请先点亮【镜渊观星台】与【幻像陈列阁】内的【苍月印柱】";
            };
        } else {
            hint = "第 " + tier + " 重苍月封印（已点亮 " + litCount + "/2）：请先点亮本阶两座【苍月印柱】";
        }
        player.displayClientMessage(Component.literal(hint).withStyle(ChatFormatting.AQUA), true);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || isExempt(event.getEntity())
                || sealExempt(event.getEntity())) return;
        BlockPos dest = BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        var start = find(level, dest);
        if (start == null) return;
        int unlocked = DreamSanctumSavedData.get(level).getUnlockedTier(start.key());
        if (start.tierAt(dest) > unlocked) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.goetyarcana.sanctum.locked_tier", unlocked)
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }
}
