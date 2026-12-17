package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.GlacierSpikeEntity;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEnchantments;
import com.goetyarcana.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** 冰霜装备被动、附魔效果、霜陨冰锥调度。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FrostPhase2Handler {

    private record Pending(ServerLevel level, long at, Runnable task) {
    }

    private static final List<Pending> QUEUE = new ArrayList<>();

    private FrostPhase2Handler() {
    }

    public static void schedule(ServerLevel level, int delay, Runnable task) {
        QUEUE.add(new Pending(level, level.getGameTime() + delay, task));
    }

    public static void riseSpikes(ServerLevel level, double x, double y, double z) {
        riseSpikes(level, x, y, z, null);
    }

    public static void riseSpikes(ServerLevel level, double x, double y, double z, LivingEntity owner) {
        for (int i = 0; i < 6; i++) {
            double ang = (Math.PI * 2.0D / 6.0D) * i;
            double ox = x + Math.cos(ang) * 2.2D;
            double oz = z + Math.sin(ang) * 2.2D;
            GlacierSpikeEntity spike = new GlacierSpikeEntity(level, ox, y, oz, owner, 50);
            if (owner instanceof Player) spike.makeVisualOnly();
            level.addFreshEntity(spike);
            FrostEliteVisuals.onGlacierSpikeErupt(ox, y, oz);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (QUEUE.isEmpty() && event.getServer().getTickCount() % 12 != 0) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            PermafrostDomainManager.tick(level);
        }
        if (!QUEUE.isEmpty()) {
            Iterator<Pending> it = QUEUE.iterator();
            while (it.hasNext()) {
                Pending p = it.next();
                if (p.level().getGameTime() >= p.at()) {
                    it.remove();
                    p.task().run();
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide()
                || event.getEntity() == player) {
            return;
        }
        // The trap ring has a player owner but no direct projectile. Save enchantments for the core.
        if (event.getSource().is(ModDamageTypes.FROST_SPLASH) && event.getSource().getDirectEntity() == null) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        LivingEntity target = event.getEntity();
        int frost = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.FROSTBRAND.get(), weapon);
        if (frost > 0) {
            float bonus = 1.5F * frost;
            event.setAmount(event.getAmount() + bonus);
            target.setTicksFrozen(Math.min(300, target.getTicksFrozen() + 50 * frost));
            if (player.level() instanceof ServerLevel server) {
                FrostPhase2Visuals.onFrostbrandHit(target.getX(), target.getY() + 1.0D, target.getZ());
            }
        }
        int shatter = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.SHATTERSTRIKE.get(), weapon);
        if (shatter > 0 && (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || target.getTicksFrozen() > 0)) {
            event.setAmount(event.getAmount() * (1.0F + 0.15F * shatter));
            if (player.level() instanceof ServerLevel server
                    && (target.isDeadOrDying() || target.getTicksFrozen() > 0)) {
                FrostPhase2Visuals.onShatterBurst(target.getX(), target.getY(), target.getZ(), 3.2F);
                server.playSound(null, target.blockPosition(),
                        com.goetyarcana.registry.ModSounds.FROST_SHATTER_BURST.get(),
                        SoundSource.PLAYERS, 0.8F, 1.0F);
            }
        }
        // 凛冬寒晶杖：任意聚晶伤害附加 2 点寒冰溅射
        if (weapon.is(ModItems.RIMECASTER_STAFF.get())
                && !event.getSource().getMsgId().toLowerCase().contains("frost")) {
            if (player.level() instanceof ServerLevel server) {
                target.hurt(ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, player, player), 2.0F);
            }
        }
    }

    public static boolean hasEverwinterPendant(Player player) {
        if (player.getInventory().contains(new ItemStack(ModItems.EVERWINTER_PENDANT.get()))) {
            return true;
        }
        return net.minecraftforge.fml.ModList.get().isLoaded("curios")
                && com.goetyarcana.compat.CuriosAmulet.isWorn(player,
                        ModItems.EVERWINTER_PENDANT.get());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onWearerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()
                || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        boolean hasPendant = hasEverwinterPendant(player);
        if (!hasPendant) {
            return;
        }
        String id = event.getSource().getMsgId().toLowerCase();
        boolean frosty = id.contains("frost") || id.contains("ice") || id.contains("cold")
                || id.contains("snow") || id.contains("freez")
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FREEZING);
        if (frosty) {
            event.setAmount(event.getAmount() * 0.7F);
        }
        long now = server.getGameTime();
        long ready = player.getPersistentData().getLong("goetyarcana.everwinter_ward_cd");
        if (now >= ready) {
            player.getPersistentData().putLong("goetyarcana.everwinter_ward_cd", now + 360L);
            event.setAmount(event.getAmount() * 0.6F);
            for (LivingEntity mob : server.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(4.5D),
                    e -> e != player && e.isAlive() && !player.isAlliedTo(e))) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                mob.setTicksFrozen(Math.min(300, mob.getTicksFrozen() + 160));
            }
            FrostPhase2Visuals.onEverwinterWardPop(player.getId(), player.getX(), player.getY() + 1.0D,
                    player.getZ(), 4.5F);
            server.playSound(null, player.blockPosition(),
                    com.goetyarcana.registry.ModSounds.FROST_EVERWINTER_WARD_BREAK.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    @SubscribeEvent
    public static void onSnowstriderTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        Player player = event.player;
        var boots = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET);
        boolean snowImmune = EnchantmentHelper.getItemEnchantmentLevel(
                ModEnchantments.SNOWSTRIDER.get(), boots) > 0
                || hasEverwinterPendant(player);
        if (snowImmune && (player.isInPowderSnow || player.getTicksFrozen() > 0)) {
            player.setTicksFrozen(0);
        }
        if (snowImmune && player.isInPowderSnow) {
            var mv = player.getDeltaMovement();
            player.setDeltaMovement(mv.x, Math.max(mv.y, 0.16D), mv.z);
            player.fallDistance = 0.0F;
        }
        int lvl = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.SNOWSTRIDER.get(), boots);
        if (lvl <= 0) {
            return;
        }
        boolean cold = PermafrostDomainManager.isInColdEnvironment(player.level(), player.blockPosition())
                || (player.level() instanceof ServerLevel server && BlizzardSavedData.isActive(server));
        if (cold) {
            var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(SNOWSTRIDER_UUID) == null) {
                speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        SNOWSTRIDER_UUID, "goetyarcana.snowstrider", 0.15D * lvl,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        } else {
            var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                speed.removeModifier(SNOWSTRIDER_UUID);
            }
        }
    }

    private static final java.util.UUID SNOWSTRIDER_UUID = java.util.UUID.fromString(
            "8a4b2c1d-3e5f-4a7b-9c0d-1e2f3a4b5c6d");
}
