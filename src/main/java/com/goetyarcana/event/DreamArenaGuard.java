package com.goetyarcana.event;

import com.goetyarcana.arena.OmniforgeConfig;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.goetyarcana.combat.SoulArmor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamArenaGuard {
    private static boolean arena(LevelAccessor level) {
        return level instanceof ServerLevel server && server.dimension() == ModDimensions.DREAM_ARENA;
    }

    private static boolean exempt(Entity entity) {
        return entity instanceof Player p && (p.isCreative() || p.isSpectator());
    }

    @SubscribeEvent
    public static void onRightClickCore(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || !arena(player.level())
                || player.isSpectator() || !player.isAlive()) return;
        var data = DreamArenaSession.get(player.serverLevel());
        int index = data.instanceOf(player.getUUID());
        var slot = data.instance(index);
        if (slot == null || slot.fighting() || slot.stage() == null
                || event.getPos().distSqr(slot.stage().center(index)) > 16.0) return;
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!player.isShiftKeyDown()) {
            start(player, index, slot.canResume() ? slot.checkpointPhase() : 1);
        } else if (!DreamArenaManager.leaveArena(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.goetyarcana.arena.failed"), true);
        }
    }

    private static void start(ServerPlayer player, int index, int phase) {
        var hand = player.getMainHandItem();
        var data = DreamArenaSession.get(player.serverLevel());
        boolean forced = false;
        for (ServerPlayer p : player.serverLevel().players())
            if (data.instanceOf(p.getUUID()) == index && !p.isSpectator()
                    && com.goetyarcana.combat.OmniforgeGear.carriesEmpoweredRelic(p)) {
                forced = true;
                break;
            }
        boolean handEmpowered = hand.is(com.goetyarcana.registry.ModItems.EMPOWERED_OMNIFORGE_SIGIL.get());
        boolean sigil = new ResourceLocation("goetyarcana", "omniforge_rite_sigil")
                .equals(ForgeRegistries.ITEMS.getKey(hand.getItem()));
        if (forced) {
            int price = player.isCreative() || sigil ? 0 : handEmpowered
                    ? OmniforgeConfig.EMPOWERED_SOUL_COST.get() : phase == 1 ? 3000 : 1000;
            int soul = SoulArmor.soulEnergy(player);
            if (soul < price) {
                player.displayClientMessage(Component.translatable("omniforge.goetyarcana.cost", price), true);
            } else if (OmniforgeRevenantEntity.summon(player, index, 1, true, true, true)) {
                if (price > 0) SoulArmor.setSoul(player, soul - price);
                if (sigil && !player.isCreative()) hand.shrink(1);
                for (var p : player.serverLevel().players()) if (data.instanceOf(p.getUUID()) == index)
                    p.sendSystemMessage(Component.translatable("omniforge.goetyarcana.empowered_start", 1));
            } else player.displayClientMessage(Component.translatable("message.goetyarcana.arena.failed"), true);
            return;
        }
        if (handEmpowered) {
            if (OmniforgeConfig.EMPOWERED_REQUIRE_FIRST_CLEAR.get() && !data.empoweredUnlocked()) {
                player.displayClientMessage(Component.translatable("omniforge.goetyarcana.empowered_locked"), true);
                return;
            }
            boolean resume = OmniforgeConfig.EMPOWERED_CHECKPOINTS.get();
            int from = resume ? data.instance(index).empoweredStart() : 1;
            int price = player.isCreative() ? 0 : OmniforgeConfig.EMPOWERED_SOUL_COST.get();
            int soul = SoulArmor.soulEnergy(player);
            if (soul < price) player.displayClientMessage(Component.translatable("omniforge.goetyarcana.cost", price), true);
            else if (OmniforgeRevenantEntity.summon(player, index, from, true, true)) {
                if (price > 0) SoulArmor.setSoul(player, soul - price);
                for (var p : player.serverLevel().players()) if (data.instanceOf(p.getUUID()) == index)
                    p.sendSystemMessage(Component.translatable(resume ? "omniforge.goetyarcana.empowered_resume"
                            : "omniforge.goetyarcana.empowered_start", from));
            } else player.displayClientMessage(Component.translatable("message.goetyarcana.arena.failed"), true);
            return;
        }
        int price = sigil || player.isCreative() ? 0 : phase == 1 ? 3000 : 1000;
        int soul = SoulArmor.soulEnergy(player);
        if (soul < price) {
            player.displayClientMessage(Component.translatable("omniforge.goetyarcana.cost", price), true);
        } else if (OmniforgeRevenantEntity.summon(player, index, phase, true)) {
            if (price > 0) SoulArmor.setSoul(player, soul - price);
            if (sigil && !player.isCreative()) hand.shrink(1);
            for (var p : player.serverLevel().players()) if (data.instanceOf(p.getUUID()) == index)
                p.sendSystemMessage(Component.translatable(sigil ? "omniforge.goetyarcana.sigil" : "omniforge.goetyarcana.start",
                        phase, data.instance(index).checkpointUsesLeft()));
        } else player.displayClientMessage(Component.translatable("message.goetyarcana.arena.failed"), true);
    }

    @SubscribeEvent public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !arena(p.level()) || p.isSpectator() || !p.isAlive()
                || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        var data = DreamArenaSession.get(p.serverLevel());
        int index = data.instanceOf(p.getUUID());
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null) return;
        if (slot.fighting()) {
            var boss = OmniforgeRevenantEntity.find(p.serverLevel(), index);
            if (boss != null && boss.breakCore(event.getPos())) event.setCanceled(true);
        } else if (slot.canResume() && p.getMainHandItem().isEmpty()
                && event.getPos().distSqr(slot.stage().center(index)) <= 16) {
            event.setCanceled(true);
            start(p, index, 1);
        }
    }

    // Charged attacks restart after reload, so their projections must not reload with the chunk.
    @SubscribeEvent public static void onLoad(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && arena(event.getLevel())
                && event.getEntity().getPersistentData().getBoolean("goetyarcana.omniforge_doll")) event.setCanceled(true);
    }

    @SubscribeEvent public static void onBreak(BlockEvent.BreakEvent event) {
        if (arena(event.getLevel()) && !exempt(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (arena(event.getLevel()) && !exempt(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent public static void onBucket(FillBucketEvent event) {
        if (arena(event.getLevel()) && !exempt(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (arena(event.getLevel()) && !exempt(event.getEntity()) && event.getItemStack().getItem() instanceof BucketItem)
            event.setCanceled(true);
    }

    @SubscribeEvent public static void onExplosion(ExplosionEvent.Detonate event) {
        if (arena(event.getLevel())) event.getAffectedBlocks().clear();
    }

    @SubscribeEvent public static void onGrief(EntityMobGriefingEvent event) {
        if (arena(event.getEntity().level()) && !exempt(event.getEntity())) event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent public static void onDestroy(net.minecraftforge.event.entity.living.LivingDestroyBlockEvent event) {
        if (arena(event.getEntity().level()) && !exempt(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        if (arena(event.getEntity().level()) && DreamArenaManager.protectedNow(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)
                || !arena(p.level()) || !p.isAlive() || exempt(p) || p.tickCount % 5 != 0) return;
        var data = DreamArenaSession.get(p.serverLevel());
        int index = data.instanceOf(p.getUUID());
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null) {
            DreamArenaManager.leaveArena(p);
            return;
        }
        var stage = slot.stage();
        var center = stage.spawn(index);
        if (p.getY() < 46 || Math.hypot(p.getX() - center.x, p.getZ() - center.z) > stage.safeRadius() + 10)
            DreamArenaManager.rescue(p, stage, index, true);
    }


    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && arena(p.level())) {
            var data = DreamArenaSession.get(p.serverLevel());
            int index = data.instanceOf(p.getUUID());
            var slot = data.instance(index);
            if (slot == null || slot.stage() == null || !slot.fighting()) DreamArenaManager.leaveArena(p);
            else {
                DreamArenaManager.rescue(p, slot.stage(), index, false);
                if (arena(p.level())) DreamArenaManager.sync(p, slot);
            }
        }
    }

    private static void purgeIfEmpty(ServerLevel level, int index, UUID excluding) {
        if (index < 0 || !arena(level)) return;
        var boss = OmniforgeRevenantEntity.find(level, index);
        if (boss == null || boss.state() == OmniforgeRevenantEntity.BANISHING) return;
        var data = DreamArenaSession.get(level);
        // The departing player can still be in level.players() during death or logout.
        boolean occupied = level.players().stream().anyMatch(p -> p.level() == level
                && !p.getUUID().equals(excluding) && data.instanceOf(p.getUUID()) == index
                && p.isAlive() && !p.isDeadOrDying());
        if (!occupied) boss.purge();
    }

    private static void clearAndCheck(ServerPlayer p) {
        ServerLevel level = DreamArenaManager.arena(p);
        if (level == null) return;
        int index = DreamArenaSession.get(level).instanceOf(p.getUUID());
        if (index < 0) return;
        DreamArenaManager.clearPlayer(p, level);
        purgeIfEmpty(level, index, p.getUUID());
    }

    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clearAndCheck(p);
    }

    @SubscribeEvent public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() == ModDimensions.DREAM_ARENA && event.getEntity() instanceof ServerPlayer p)
            clearAndCheck(p);
    }

    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        ServerLevel level = DreamArenaManager.arena(p);
        if (level == null) return;
        int index = DreamArenaSession.get(level).instanceOf(p.getUUID());
        purgeIfEmpty(level, index, p.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTotem(net.minecraftforge.event.entity.living.LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) DreamArenaManager.revived(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            if (event.getEntity() instanceof ServerPlayer player) DreamArenaManager.revived(player);
            return;
        }
        if (event.getEntity().level() instanceof ServerLevel level && arena(level)) {
            var data = DreamArenaSession.get(level);
            if (event.getEntity() instanceof ServerPlayer p)
                purgeIfEmpty(level, data.instanceOf(p.getUUID()), p.getUUID());
            else data.removeBoss(event.getEntity().getUUID());
        }
    }
}
