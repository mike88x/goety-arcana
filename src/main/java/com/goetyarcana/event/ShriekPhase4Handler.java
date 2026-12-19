package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Phase 4：月下缝合倒计时 + 蚀鸣回声连锁。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekPhase4Handler {

    public static final int FORGE_TICKS = 80;
    private static final Map<ResourceKey<Level>, Map<BlockPos, Integer>> FORGES =
            new ConcurrentHashMap<>();

    private ShriekPhase4Handler() {
    }

    /** 悲鸣石碑 · 月下缝合。 */
    public static InteractionResult tryStartForge(ServerLevel server, BlockPos pos,
                                                  Player player, ItemStack heart) {
        if (!ShriekNightManager.canForge(server, pos)) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.forge_need_night"), true);
            return InteractionResult.CONSUME;
        }
        Map<BlockPos, Integer> map = FORGES.computeIfAbsent(server.dimension(),
                k -> new ConcurrentHashMap<>());
        if (map.containsKey(pos)) {
            player.displayClientMessage(Component.translatable(
                    "message.goetyarcana.shriek_altar.forge_busy"), true);
            return InteractionResult.CONSUME;
        }
        Item[] organs = {ModItems.WRAITH_VOCAL_SAC.get(), ModItems.LANTERN_SOUL_RIBS.get(),
                ModItems.STALKER_VOID_MAW.get(), ModItems.AMALGAM_HEART.get()};
        for (Item organ : organs) {
            if (!hasOrgan(server, pos, player, organ)) {
                player.displayClientMessage(Component.translatable(
                        "message.goetyarcana.shriek_altar.forge_need_organs"), true);
                return InteractionResult.CONSUME;
            }
        }
        if (!player.isCreative()) {
            for (Item organ : organs) {
                takeOrgan(server, pos, player, organ);
            }
        }
        map.put(pos.immutable(), FORGE_TICKS);
        player.displayClientMessage(Component.translatable(
                "message.goetyarcana.shriek_altar.forge_start"), true);
        ShriekPhase4Visuals.triggerAltarMoonForge(pos.getX() + 0.5D, pos.getY(),
                pos.getZ() + 0.5D, FORGE_TICKS);
        server.playSound(null, pos, ModSounds.RESONANT_SHRIEK_CAST.get(),
                net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.7F);
        return InteractionResult.CONSUME;
    }

    /** 四件缝合材料任意一件均可作为祭坛入口。 */
    public static boolean isForgeIngredient(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item == ModItems.AMALGAM_HEART.get()
                || item == ModItems.WRAITH_VOCAL_SAC.get()
                || item == ModItems.LANTERN_SOUL_RIBS.get()
                || item == ModItems.STALKER_VOID_MAW.get();
    }

    private static boolean hasOrgan(ServerLevel server, BlockPos pos, Player player, Item item) {
        if (player.getInventory().contains(new ItemStack(item))) {
            return true;
        }
        return !server.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.5D), e -> e.isAlive() && e.getItem().is(item)).isEmpty();
    }

    private static void takeOrgan(ServerLevel server, BlockPos pos, Player player, Item item) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.removeItem(i, 1);
                return;
            }
        }
        List<ItemEntity> ground = new ArrayList<>(server.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.5D), e -> e.isAlive() && e.getItem().is(item)));
        if (!ground.isEmpty()) {
            ItemEntity e = ground.get(0);
            e.getItem().shrink(1);
            if (e.getItem().isEmpty()) {
                e.discard();
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            Map<BlockPos, Integer> map = FORGES.get(level.dimension());
            if (map == null || map.isEmpty()) {
                continue;
            }
            var it = map.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                int left = entry.getValue() - 1;
                if (left > 0) {
                    entry.setValue(left);
                    continue;
                }
                BlockPos pos = entry.getKey();
                ItemStack out = new ItemStack(ModItems.SHRIEKMAW.get());
                ItemEntity entity = new ItemEntity(level,
                        pos.getX() + 0.5D, pos.getY() + 2.2D, pos.getZ() + 0.5D, out);
                entity.setDefaultPickUpDelay();
                level.addFreshEntity(entity);
                level.playSound(null, pos, ModSounds.SHRIEKMAW_SHIELD_OPEN.get(),
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.8F);
                ShriekNightManager.consumeResidual(level);
                level.getServer().getPlayerList().broadcastSystemMessage(
                        Component.translatable("message.goetyarcana.shriek_altar.forge_done"), false);
                it.remove();
            }
        }
    }

    /** 印记期间死亡也会引爆二次回声。 */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel server)) {
            return;
        }
        LivingEntity dead = event.getEntity();
        long mark = dead.getPersistentData().getLong(
                com.goetyarcana.spell.ResonantShriekSpell.ECHO_MARK);
        if (mark <= 0L || mark <= server.getGameTime()) {
            return;
        }
        dead.getPersistentData().remove(com.goetyarcana.spell.ResonantShriekSpell.ECHO_MARK);
        ShriekPhase4Visuals.syncEchoMark(dead.getId(), 0);
        detonateEcho(server, dead.getBoundingBox().getCenter(), dead, 3);
    }

    /** 二次回声连锁震荡：6 格内最多 maxTargets 个非友方目标。 */
    public static void detonateEcho(ServerLevel level, Vec3 center, LivingEntity caster,
                                    int maxTargets) {
        List<LivingEntity> victims = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(6.0D),
                e -> e.isAlive() && e != caster && !caster.isAlliedTo(e)));
        int count = 0;
        boolean first = true;
        for (LivingEntity victim : victims) {
            if (count >= maxTargets) {
                break;
            }
            victim.hurt(level.damageSources().indirectMagic(caster, caster), 6.0F);
            Vec3 at = victim.getBoundingBox().getCenter();
            ShriekPhase4Visuals.triggerEchoChain(center.x, center.y, center.z,
                    at.x, at.y, at.z, first);
            first = false;
            count++;
        }
        level.playSound(null, center.x, center.y, center.z,
                ModSounds.RESONANT_SHRIEK_CHAIN.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 1.1F, 1.0F);
    }
}
