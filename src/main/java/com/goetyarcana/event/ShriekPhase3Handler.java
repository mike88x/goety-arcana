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
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Phase 3：骸啸裂颚的武器行为 + 精英怪生成 + 小怪部件掉落。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekPhase3Handler {

    private static final UUID REACH_UUID = UUID.fromString("c1a2b3d4-5e6f-4a7b-8c9d-0e1f2a3b4c5d");
    private static final String BASH_CD = "shriekmaw_bash_cd";
    private static final String WHIP_CD = "shriekmaw_whip_cd";
    private static final UUID BASH_MOVE_UUID =
            UUID.fromString("d2b3c4e5-6f70-4a8b-9c0d-1e2f3a4b5c6d");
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
                    "goetyarcana:shriekmaw_reach", 3.0D, AttributeModifier.Operation.ADDITION));
        } else if (!holding && has) {
            reach.removeModifier(REACH_UUID);
        }
    }

    /** 举盾格挡：LivingHurtEvent 内直接减伤 70%，避免 hurt 递归重入。 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        ItemStack held = player.getUseItem();
        if (!(held.getItem() instanceof ShriekmawItem)) {
            return;
        }
        event.setAmount(event.getAmount() * 0.3F);
        held.getOrCreateTag().putBoolean(ShriekmawItem.CHARGED, true);
        player.playSound(com.goetyarcana.registry.ModSounds.SHRIEKMAW_SHIELD_BASH.get(),
                1.0F, 1.0F);
    }

    /** 举盾时的移动补偿（原版 use 会大幅减速）。 */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean using = player.isUsingItem()
                && player.getUseItem().getItem() instanceof ShriekmawItem;
        boolean has = speed.getModifier(BASH_MOVE_UUID) != null;
        if (using && !has) {
            speed.addTransientModifier(new AttributeModifier(BASH_MOVE_UUID,
                    "goetyarcana:shriekmaw_guard", 0.06D, AttributeModifier.Operation.ADDITION));
        } else if (!using && has) {
            speed.removeModifier(BASH_MOVE_UUID);
        }
    }

    /** 小怪掉部件。 */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!event.isRecentlyHit()) {
            return;
        }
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
        if (event.getEntity().getRandom().nextFloat() > 0.05F + looting * 0.06F) {
            return;
        }
        event.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(
                event.getEntity().level(), event.getEntity().getX(), event.getEntity().getY() + 0.5D,
                event.getEntity().getZ(), new ItemStack(item, base)));
    }

    /** 凌晨 3:00 起每 5 秒递增概率刷出拼骸，每夜至多 1 只。 */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() % 100 != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        if (!ShriekNightManager.isActive(level) || ShriekNightManager.isAmalgamSpawned(level)) {
            return;
        }
        if (ShriekNightManager.getDifficultyTier(level) <= 1) {
            return;
        }
        long tod = level.getDayTime() % 24000L;
        if (tod < 21000L) {
            return;
        }
        var players = level.players();
        if (players.isEmpty()) {
            return;
        }
        var player = players.get(level.random.nextInt(players.size()));
        if (!level.getEntitiesOfClass(ShriekAmalgamEntity.class,
                player.getBoundingBox().inflate(96.0D)).isEmpty()) {
            return;
        }
        double progress = (tod - 21000.0D) / 3000.0D;
        float chance = (float) Math.min(1.0D, 0.18D + 0.82D * progress);
        if (level.random.nextFloat() > chance) {
            return;
        }
        double angle = level.random.nextDouble() * Math.PI * 2.0D;
        double radius = 18.0D + level.random.nextDouble() * 10.0D;
        var pos = player.blockPosition().offset(
                (int) Math.round(Math.cos(angle) * radius), 0,
                (int) Math.round(Math.sin(angle) * radius));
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
        amalgam.applyTier(ShriekNightManager.getDifficultyTier(level));
        level.addFreshEntity(amalgam);
        ShriekNightManager.markAmalgamSpawned(level);
    }

    /** 左键鞭刃：5.5 格锥形顺劈（空挥也会触发表现）。 */
    public static void tryWhip(Player player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof ShriekmawItem)) {
            return;
        }
        long now = player.level().getGameTime();
        long last = held.getOrCreateTag().getLong(WHIP_CD);
        if (now < last) {
            return;
        }
        held.getOrCreateTag().putLong(WHIP_CD, now + 9L);
        player.resetAttackStrengthTicker();
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition().subtract(0, 0.15D, 0);
        ShriekPhase3Visuals.triggerShriekmawWhip(player.getId(),
                eye.x, eye.y, eye.z, look.x, look.y, look.z,
                held.getOrCreateTag().getBoolean(ShriekmawItem.CHARGED));
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        boolean charged = held.getOrCreateTag().getBoolean(ShriekmawItem.CHARGED);
        double range = 6.0D;
        clearBite(player);
        java.util.List<LivingEntity> hits = new java.util.ArrayList<>();
        LivingEntity main = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(range),
                e -> e != player && e.isAlive() && !player.isAlliedTo(e))) {
            Vec3 to = victim.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            double surfaceDist = Math.max(0.0D, dist - victim.getBbWidth() * 0.55D);
            if (surfaceDist > range || to.normalize().dot(look) < 0.55D) {
                continue;
            }
            hits.add(victim);
            if (surfaceDist < best) {
                best = surfaceDist;
                main = victim;
            }
        }
        float damage = charged ? 11.0F : 7.0F;
        for (LivingEntity victim : hits) {
            boolean isMain = victim == main;
            float amount = isMain ? damage : damage * 0.65F;
            if (!isMain && (main == null
                    || victim.position().distanceToSqr(main.position()) > 2.4D * 2.4D)) {
                continue;
            }
            victim.invulnerableTime = 0;
            victim.hurt(server.damageSources().playerAttack(player), amount);
            victim.knockback(0.5D, -look.x, -look.z);
        }
        if (main != null) {
            applyBite(main, player,
                    (float) player.getAttributeValue(
                            net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
            main.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 8, 1,
                    false, true, true));
        }
    }

    // ------------------------------------------------------------ 咬住啮噬

    private static final String BITE_OWNER = "goetyarcana.bite_owner";
    private static final String BITE_UNTIL = "goetyarcana.bite_until";
    private static final String BITE_NEXT = "goetyarcana.bite_next";
    private static final String BITE_DMG = "goetyarcana.bite_dmg";

    private static void applyBite(LivingEntity target, Player owner, float attackDamage) {
        var tag = target.getPersistentData();
        tag.putUUID(BITE_OWNER, owner.getUUID());
        tag.putLong(BITE_UNTIL, target.level().getGameTime() + 18L);
        tag.putLong(BITE_NEXT, target.level().getGameTime() + 6L);
        tag.putFloat(BITE_DMG, Math.max(1.0F, attackDamage * 0.25F));
    }

    /** 再次挥鞭 / 开炮 / 举盾 / 冲撞都会松口。 */
    public static void clearBite(Player owner) {
        if (!(owner.level() instanceof ServerLevel server)) {
            return;
        }
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class,
                owner.getBoundingBox().inflate(16.0D))) {
            var tag = e.getPersistentData();
            if (tag.hasUUID(BITE_OWNER) && tag.getUUID(BITE_OWNER).equals(owner.getUUID())) {
                tag.remove(BITE_OWNER);
                tag.remove(BITE_UNTIL);
                tag.remove(BITE_NEXT);
                tag.remove(BITE_DMG);
            }
        }
    }

    @SubscribeEvent
    public static void onBiteTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide()) {
            return;
        }
        var tag = e.getPersistentData();
        if (!tag.hasUUID(BITE_OWNER)) {
            return;
        }
        if (!(e.level() instanceof ServerLevel server)) {
            return;
        }
        var owner = server.getPlayerByUUID(tag.getUUID(BITE_OWNER));
        long now = server.getGameTime();
        if (owner == null || !owner.isAlive() || now > tag.getLong(BITE_UNTIL)
                || owner.distanceToSqr(e) > 7.5D * 7.5D) {
            tag.remove(BITE_OWNER);
            tag.remove(BITE_UNTIL);
            tag.remove(BITE_NEXT);
            tag.remove(BITE_DMG);
            return;
        }
        if (now >= tag.getLong(BITE_NEXT)) {
            tag.putLong(BITE_NEXT, now + 6L);
            e.invulnerableTime = 0;
            e.hurt(server.damageSources().playerAttack(owner), tag.getFloat(BITE_DMG));
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 8, 1,
                    false, true, true));
        }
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
        ShriekPhase3Visuals.triggerShriekmawBash(player.getId(),
                player.getX(), player.getEyeY() - 0.35D, player.getZ(),
                look.x, 0.0D, look.z,
                held.getOrCreateTag().getBoolean(ShriekmawItem.CHARGED), 10);
        clearBite(player);
        double len = Math.max(0.01D, Math.hypot(look.x, look.z));
        double dx = look.x / len;
        double dz = look.z / len;
        boolean charged = held.getOrCreateTag().getBoolean(ShriekmawItem.CHARGED);
        if (charged) {
            held.getOrCreateTag().putBoolean(ShriekmawItem.CHARGED, false);
        }
        player.playSound(com.goetyarcana.registry.ModSounds.SHRIEKMAW_SHIELD_BASH.get(), 1.0F, 1.0F);
        DASH.put(player.getUUID(), new DashState(dx, dz, charged, 8, new java.util.HashSet<>()));
    }

    private record DashState(double dx, double dz, boolean charged, int ticks,
                             java.util.Set<java.util.UUID> hit) {
    }

    private static final java.util.Map<java.util.UUID, DashState> DASH =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 逐 tick 推进冲撞，贴身 2.2 格内的怪各受一次伤害。 */
    @SubscribeEvent
    public static void onDashTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        DashState state = DASH.get(player.getUUID());
        if (state == null) {
            return;
        }
        if (state.ticks() <= 0) {
            DASH.remove(player.getUUID());
            return;
        }
        player.setDeltaMovement(state.dx() * 0.75D, player.getDeltaMovement().y, state.dz() * 0.75D);
        player.hurtMarked = true;
        if (player.level() instanceof ServerLevel server) {
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(2.2D),
                    e -> e != player && e.isAlive())) {
                if (state.hit().contains(victim.getUUID())) {
                    continue;
                }
                state.hit().add(victim.getUUID());
                victim.hurt(server.damageSources().playerAttack(player),
                        state.charged() ? 14.0F : 8.0F);
                victim.knockback(1.2D, -state.dx(), -state.dz());
                victim.hurtMarked = true;
            }
        }
        if (state.ticks() <= 1) {
            DASH.remove(player.getUUID());
        } else {
            DASH.put(player.getUUID(), new DashState(state.dx(), state.dz(),
                    state.charged(), state.ticks() - 1, state.hit()));
        }
    }

}
