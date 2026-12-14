package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.RimecasterLichEntity;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 暴风雪 tick、客户端同步与凛冬霜巫自然生成。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BlizzardHandler {

    private BlizzardHandler() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() % 10 != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        BlizzardSavedData d = BlizzardSavedData.get(level);
        if (!d.active) {
            return;
        }
        long now = level.getGameTime();
        // 存活霜巫锁天
        boolean locked = false;
        for (ServerPlayer p : level.players()) {
            if (!level.getEntitiesOfClass(RimecasterLichEntity.class,
                    p.getBoundingBox().inflate(96.0D)).isEmpty()) {
                locked = true;
                break;
            }
        }
        d.bossLocked = locked;
        if (!locked && now >= d.untilGameTime) {
            d.active = false;
            d.bossLocked = false;
            d.setDirty();
            FrostEliteVisuals.syncBlizzardState(false, 0.0F, false);
            return;
        }
        d.setDirty();
        float intensity = locked ? 1.0F : 0.6F;
        FrostEliteVisuals.syncBlizzardState(true, intensity, locked);

        // blizzard slow：寒冷群系露天 + 暴风雪 → 缓慢 I（踏雪疾行/霜心坠免疫）
        for (ServerPlayer p : level.players()) {
            var boots = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET);
            boolean immune = p.getInventory().contains(
                    new net.minecraft.world.item.ItemStack(com.goetyarcana.registry.ModItems.EVERWINTER_PENDANT.get()))
                    || net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                            com.goetyarcana.registry.ModEnchantments.SNOWSTRIDER.get(), boots) > 0;
            if (immune) {
                continue;
            }
            BlockPos bp = p.blockPosition();
            if (level.getBiome(bp).value().coldEnoughToSnow(bp) && level.canSeeSky(bp)) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, true, true));
            }
        }

        // 自然生成：寒冷群系 + 暴风雪 + 周围无存活霜巫
        if (server.getTickCount() % 200 != 0) {
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (level.random.nextFloat() > 0.25F) {
                continue;
            }
            BlockPos pos = p.blockPosition().offset(level.random.nextInt(21) - 10, 0,
                    level.random.nextInt(21) - 10);
            if (!level.getBiome(pos).value().coldEnoughToSnow(pos)) {
                continue;
            }
            if (!level.getEntitiesOfClass(RimecasterLichEntity.class,
                    p.getBoundingBox().inflate(96.0D)).isEmpty()) {
                continue;
            }
            int y = level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    pos.getX(), pos.getZ());
            RimecasterLichEntity lich = ModEntities.RIMECASTER_LICH.get().create(level);
            if (lich == null) {
                continue;
            }
            lich.moveTo(pos.getX() + 0.5D, y, pos.getZ() + 0.5D,
                    level.random.nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(lich);
        }
    }
}
