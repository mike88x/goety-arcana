package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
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
                || !player.isShiftKeyDown() || player.isSpectator()) return;
        var data = DreamArenaSession.get(player.serverLevel());
        int index = data.instanceOf(player.getUUID());
        var slot = data.instance(index);
        if (slot == null || slot.fighting() || slot.stage() == null
                || event.getPos().distSqr(slot.stage().center(index)) > 16.0) return;
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!DreamArenaManager.leaveArena(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.goetyarcana.arena.failed"), true);
        }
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

    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        ServerLevel level = DreamArenaManager.arena(p);
        if (level != null && DreamArenaSession.get(level).instanceOf(p.getUUID()) >= 0) DreamArenaManager.leaveArena(p);
    }

    @SubscribeEvent public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() == ModDimensions.DREAM_ARENA && event.getEntity() instanceof ServerPlayer p) {
            var level = DreamArenaManager.arena(p);
            if (level != null) DreamArenaManager.clearPlayer(p, level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level && arena(level))
            DreamArenaSession.get(level).removeBoss(event.getEntity().getUUID());
    }
}
