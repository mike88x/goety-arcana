package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.RimecasterLichEntity;
import com.goetyarcana.registry.ModEntities;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 暴风雪 tick、客户端同步与凛冬霜巫自然生成。 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BlizzardHandler {

    private BlizzardHandler() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        var weather = event.getDispatcher().getRoot().getChild("weather");
        if (weather == null) return;
        weather.addChild(Commands.literal("blizzard")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> startBlizzard(ctx.getSource(), 6000))
                .then(Commands.argument("duration", TimeArgument.time(1))
                        .executes(ctx -> startBlizzard(ctx.getSource(), ctx.getArgument("duration", Integer.class))))
                // Vanilla 1.20.1 has no minute suffix. Keep the native time parser first.
                .then(Commands.argument("minutes", StringArgumentType.word())
                        .executes(ctx -> {
                            String value = StringArgumentType.getString(ctx, "minutes");
                            if (value.matches("[0-9]+(?:[.][0-9]+)?m")) {
                                long ticks = Math.round(Double.parseDouble(value.substring(0, value.length() - 1)) * 1200);
                                if (ticks >= 1 && ticks <= Integer.MAX_VALUE) {
                                    return startBlizzard(ctx.getSource(), (int) ticks);
                                }
                            }
                            ctx.getSource().sendFailure(Component.literal("时长无效，请使用 600、30s、5m 或 1d。"));
                            return 0;
                        }))
                .build());
    }

    private static int startBlizzard(CommandSourceStack source, int duration) {
        BlizzardSavedData.start(source.getServer().overworld(), duration);
        source.sendSuccess(() -> Component.literal("已开启暴风雪，持续 " + duration + " ticks。"), true);
        return 1;
    }

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        var context = event.getParseResults().getContext().getLastChild();
        var nodes = context.getNodes();
        if (nodes.size() < 2 || !nodes.get(0).getNode().getName().equals("weather")
                || !nodes.get(1).getNode().getName().equals("clear")) return;
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        if (BlizzardSavedData.get(source.getServer().overworld()).bossLocked) {
            source.sendFailure(Component.literal("凛冬霜巫的寒域锁定了暴风雪，击败它前无法放晴！"));
            event.setCanceled(true);
        }
    }

    private static boolean hasLivingLich(ServerLevel level, ServerPlayer player) {
        return !level.getEntitiesOfClass(RimecasterLichEntity.class, player.getBoundingBox().inflate(96.0D),
                lich -> lich.isAlive() && !lich.isDying()).isEmpty();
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
        long now = level.getGameTime();
        boolean locked = level.players().stream().anyMatch(player -> hasLivingLich(level, player));
        // Level.isRaining() follows the interpolated rain strength and lags behind /weather.
        boolean raining = level.getLevelData().isRaining();
        if (locked) {
            d.active = true;
            d.bossLocked = true;
            d.untilGameTime = Math.max(d.untilGameTime, now + 200L);
            if (!raining) level.setWeatherParameters(0, 6000, true, false);
            d.setDirty();
            FrostEliteVisuals.syncBlizzardState(true, 1.0F, true);
        } else {
            if (!d.active) return;
            if (!raining || now >= d.untilGameTime) {
                BlizzardSavedData.stop(level, raining);
                return;
            }
            if (d.bossLocked) {
                d.bossLocked = false;
                d.setDirty();
            }
            FrostEliteVisuals.syncBlizzardState(true, 0.6F, false);
        }

        // blizzard slow：寒冷群系露天 + 暴风雪 → 缓慢 I（踏雪疾行/霜心坠免疫）
        for (ServerPlayer p : level.players()) {
            var boots = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET);
            boolean immune = com.goetyarcana.event.FrostPhase2Handler.hasEverwinterPendant(p)
                    || net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                            com.goetyarcana.registry.ModEnchantments.SNOWSTRIDER.get(), boots) > 0;
            if (immune) {
                continue;
            }
            BlockPos bp = p.blockPosition();
            if (level.getBiome(bp).value().coldEnoughToSnow(bp) && level.canSeeSky(bp)) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, true));
            }
        }

        // 自然生成：寒冷群系 + 暴风雪 + 周围无存活霜巫
        if (server.getTickCount() % 200 != 0 || now < d.nextNaturalSpawnAt) {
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
            if (!level.getEntitiesOfClass(RimecasterLichEntity.class, p.getBoundingBox().inflate(96.0D)).isEmpty()) {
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
