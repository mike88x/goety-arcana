package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.RiftStalkerEntity;
import com.goetyarcana.entity.ShriekAmalgamEntity;
import com.goetyarcana.entity.ShriekLanternbearerEntity;
import com.goetyarcana.entity.ShriekWraithEntity;
import com.goetyarcana.item.ShriekmawItem;
import com.goetyarcana.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Phase 3：骸啸裂颚的武器行为 + 精英怪生成 + 小怪部件掉落。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekPhase3Handler {

    private static final UUID REACH_UUID = UUID.fromString("c1a2b3d4-5e6f-4a7b-8c9d-0e1f2a3b4c5d");
    private static final String BASH_CD = "shriekmaw_bash_cd";
    private static final double BASH_COOLDOWN = 80.0D;

    private ShriekPhase3Handler() {
    }

    /** 持武器时攻击距离 +2.5（3.0 → 5.5 格）。 */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        Player player = event.player;
        AttributeInstance reach = player.getAttribute(ForgeMod.ENTITY_REACH.get());
        if (reach == null) {
            return;
        }
        boolean holding = player.getMainHandItem().getItem() instanceof ShriekmawItem;
        boolean has = reach.getModifier(REACH_UUID) != null;
        if (holding && !has) {
            reach.addTransientModifier(new AttributeModifier(REACH_UUID,
                    "goetyarcana:shriekmaw_reach", 2.5D, AttributeModifier.Operation.ADDITION));
        } else if (!holding && has) {
            reach.removeModifier(REACH_UUID);
        }
    }

    /** 举盾格挡：减伤 70%、充能；举盾攻击改为冲撞。 */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        ItemStack held = player.getUseItem();
        if (!(held.getItem() instanceof ShriekmawItem)) {
            return;
        }
        event.setCanceled(true);
        player.hurt(event.getSource(), event.getAmount() * 0.3F);
        held.getOrCreateTag().putBoolean(ShriekmawItem.CHARGED, true);
        player.playSound(com.goetyarcana.registry.ModSounds.SHRIEKMAW_SHIELD_BASH.get(),
                1.0F, 1.0F);
    }

    /** 小怪掉部件。 */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide()) {
            return;
        }
        int looting = event.getLootingLevel();
        if (dead instanceof ShriekWraithEntity) {
            drop(event, ModItems.WRAITH_VOCAL_SAC.get(), 1, looting);
        } else if (dead instanceof ShriekLanternbearerEntity) {
            drop(event, ModItems.LANTERN_SOUL_RIBS.get(), 1, looting);
        } else if (dead instanceof RiftStalkerEntity) {
            drop(event, ModItems.STALKER_VOID_MAW.get(), 1, looting);
        }
    }

    private static void drop(LivingDropsEvent event, net.minecraft.world.item.Item item,
                             int base, int looting) {
        if (event.getEntity().getRandom().nextFloat() > 0.55F + looting * 0.1F) {
            return;
        }
        event.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(
                event.getEntity().level(), event.getEntity().getX(), event.getEntity().getY() + 0.5D,
                event.getEntity().getZ(), new ItemStack(item, base)));
    }

    /** 夜间中后期刷出一只拼骸（每夜 1 只，Ⅲ阶后半夜可再加 1）。 */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() % 200 != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        if (!ShriekNightManager.isActive(level)) {
            return;
        }
        long tod = level.getDayTime() % 24000L;
        if (tod < 16000L) {
            return;
        }
        var players = level.players();
        if (players.isEmpty()) {
            return;
        }
        var player = players.get(level.random.nextInt(players.size()));
        long nearby = level.getEntitiesOfClass(ShriekAmalgamEntity.class,
                player.getBoundingBox().inflate(64.0D)).size();
        int cap = ShriekNightManager.getDifficultyTier(level) >= 3 ? 2 : 1;
        if (nearby >= cap || level.random.nextFloat() > 0.20F) {
            return;
        }
        var pos = player.blockPosition().offset(level.random.nextInt(21) - 10, 0,
                level.random.nextInt(21) - 10);
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                pos.getX(), pos.getZ());
        var spawn = new net.minecraft.core.BlockPos(pos.getX(), y, pos.getZ());
        if (!level.isLoaded(spawn) || !level.canSeeSky(spawn)) {
            return;
        }
        ShriekAmalgamEntity amalgam = com.goetyarcana.registry.ModEntities.SHRIEK_AMALGAM.get()
                .create(level);
        if (amalgam == null) {
            return;
        }
        amalgam.moveTo(spawn.getX() + 0.5D, y, spawn.getZ() + 0.5D,
                level.random.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(amalgam);
    }

    /** 客户端左键（举盾冲撞）由客户端包触发，这里提供公共入口。 */
    public static void tryBash(Player player) {
        ItemStack held = player.getUseItem();
        if (!(held.getItem() instanceof ShriekmawItem)) {
            return;
        }
        long now = player.level().getGameTime();
        long ready = held.getOrCreateTag().getLong(BASH_CD);
        if (now < ready) {
            return;
        }
        held.getOrCreateTag().putLong(BASH_CD, now + (long) BASH_COOLDOWN);
        Vec3 look = player.getLookAngle();
        player.push(look.x * 0.9D, 0.35D, look.z * 0.9D);
        player.hurtMarked = true;
        Vec3 eye = player.getEyePosition().subtract(0, 0.35D, 0);
        ShriekPhase3Visuals.triggerShriekmawBash(player.getId(),
                eye.x, eye.y, eye.z, look.x, 0.0D, look.z,
                held.getOrCreateTag().getBoolean(ShriekmawItem.CHARGED), 10);
        if (player.level() instanceof ServerLevel server) {
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(5.5D).move(look.scale(3.0D)),
                    e -> e != player && e.isAlive())) {
                victim.knockback(1.0D, look.x, look.z);
                victim.hurtMarked = true;
            }
        }
    }
}
