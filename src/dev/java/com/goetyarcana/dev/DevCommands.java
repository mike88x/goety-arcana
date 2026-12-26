package com.goetyarcana.dev;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.DreamAbyssTravel;
import com.goetyarcana.network.DreamAbyssFxPacket;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.entity.SanctumGuardianEntity;
import com.goetyarcana.entity.DreamGazerEntity;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.goetyarcana.entity.SoulCantorEntity;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModEffects;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 仅 dev 构建存在（`src/dev/java`，由 `-Pdev=true` 打入 jar）。
 *
 * <pre>
 * /goetyarcana dev soul_form           让执行者进入灵魂形态
 * /goetyarcana dev execute [半径]      对准星方向最近的生物挂处决（默认 8 格）
 * /goetyarcana dev charge &lt;0-3&gt;        设置手持镰刀的蓄力阶段（看四态模型/刃口呼吸）
 * /goetyarcana dev sanity &lt;生物&gt;       设置目标血量比例（复现"高血量没死"）
 * </pre>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DevCommands {

    private static int msg(net.minecraft.commands.CommandSourceStack source, String text) {
        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(text), true);
        return 1;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("goetyarcana")
                .then(Commands.literal("dev")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("tp_dev_dim").executes(ctx ->
                                com.goetyarcana.dev.DevDimension.toggleDevDimension(ctx.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("garrison")
                                .then(Commands.literal("mimic")
                                        .executes(ctx -> summonGarrison(ctx.getSource(), -1, -1))
                                        .then(Commands.argument("faction", IntegerArgumentType.integer(0, 5))
                                                .executes(ctx -> summonGarrison(ctx.getSource(), -1, IntegerArgumentType.getInteger(ctx, "faction")))))
                                .then(Commands.literal("warrior")
                                        .executes(ctx -> summonGarrison(ctx.getSource(), 0, -1))
                                        .then(Commands.argument("faction", IntegerArgumentType.integer(0, 5))
                                                .executes(ctx -> summonGarrison(ctx.getSource(), 0, IntegerArgumentType.getInteger(ctx, "faction")))))
                                .then(Commands.literal("mage")
                                        .executes(ctx -> summonGarrison(ctx.getSource(), 1, -1))
                                        .then(Commands.argument("faction", IntegerArgumentType.integer(0, 5))
                                                .executes(ctx -> summonGarrison(ctx.getSource(), 1, IntegerArgumentType.getInteger(ctx, "faction")))))
                                .then(Commands.literal("summoner")
                                        .executes(ctx -> summonGarrison(ctx.getSource(), 2, -1))
                                        .then(Commands.argument("faction", IntegerArgumentType.integer(0, 5))
                                                .executes(ctx -> summonGarrison(ctx.getSource(), 2, IntegerArgumentType.getInteger(ctx, "faction")))))
                                .then(Commands.literal("ranger")
                                        .executes(ctx -> summonGarrison(ctx.getSource(), 3, -1))
                                        .then(Commands.argument("faction", IntegerArgumentType.integer(0, 5))
                                                .executes(ctx -> summonGarrison(ctx.getSource(), 3, IntegerArgumentType.getInteger(ctx, "faction")))))
                        )
                        .then(Commands.literal("tp_dream_abyss").executes(ctx ->
                                DreamAbyssTravel.devEnter(ctx.getSource().getPlayerOrException()) ? 1
                                        : fail(ctx.getSource(), "[ARCA] 请检查寂梦魂渊维度与归返台落点")))
                        .then(Commands.literal("gazer_scare").executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            var server = player.serverLevel();
                            DreamGazerEntity gazer = server.getEntitiesOfClass(DreamGazerEntity.class,
                                            player.getBoundingBox().inflate(64), e -> e.isAlive() && !e.isRemoved())
                                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                            boolean spawned = false;
                            if (gazer == null) {
                                gazer = ModEntities.DREAM_GAZER.get().create(server);
                                if (gazer == null) return fail(ctx.getSource(), "[ARCA] 无法生成凝视者");
                                Vec3 front = player.getLookAngle();
                                gazer.setPos(player.getX() + front.x * 6, player.getY(), player.getZ() + front.z * 6);
                                server.addFreshEntity(gazer);
                                spawned = true;
                            }
                            gazer.devTriggerJumpscare(player);
                            return msg(ctx.getSource(), "[ARCA] 已直接触发凝视者跳杀" + (spawned ? "（已自动生成一只）" : ""));
                        }))
                        .then(Commands.literal("rift_cutscene").executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            var origin = player.blockPosition();
                            BlockPos closest = null;
                            double best = 24 * 24;
                            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-24, -24, -24), origin.offset(24, 24, 24))) {
                                double distance = pos.distToCenterSqr(player.position());
                                if (distance <= best && player.level().hasChunkAt(pos)
                                        && player.level().getBlockState(pos).is(ModBlocks.SOUL_RIFT_KEYSTONE.get())) {
                                    closest = pos.immutable();
                                    best = distance;
                                }
                            }
                            if (closest == null) return fail(ctx.getSource(), "[ARCA] 24 格内没有锁眼核心");
                            new DreamAbyssFxPacket(0, closest, false).send(player);
                            return 1;
                        }))
                        .then(Commands.literal("sanctum_pair")
                                .executes(ctx -> sanctumPair(ctx.getSource(), null, false))
                                .then(Commands.literal("statue")
                                        .executes(ctx -> sanctumPair(ctx.getSource(), null, true)))
                                .then(Commands.literal("enrage_bulwark")
                                        .executes(ctx -> sanctumPair(ctx.getSource(), SoulBulwarkEntity.class, false)))
                                .then(Commands.literal("enrage_cantor")
                                        .executes(ctx -> sanctumPair(ctx.getSource(), SoulCantorEntity.class, false))))
                        .then(Commands.literal("shriek_night")
                                .then(Commands.literal("on").executes(ctx ->
                                        msg(ctx.getSource(), com.goetyarcana.event.ShriekNightManager.devToggle(
                                                ctx.getSource().getServer().overworld(), true))))
                                .then(Commands.literal("off").executes(ctx ->
                                        msg(ctx.getSource(), com.goetyarcana.event.ShriekNightManager.devToggle(
                                                ctx.getSource().getServer().overworld(), false)))))
                        .then(Commands.literal("soul_form").executes(ctx -> soulForm(ctx.getSource())))
                        .then(Commands.literal("shriek_rift")
                                .then(Commands.argument("dim", IntegerArgumentType.integer(0, 2))
                                        .executes(ctx -> {
                                            var src = ctx.getSource();
                                            if (src.getEntity() == null) return 0;
                                            int dim = IntegerArgumentType.getInteger(ctx, "dim");
                                            var level = src.getServer().overworld();
                                            var pos = src.getEntity().position();
                                            int face = src.getEntity().getDirection().get2DDataValue();
                                            double ox = (face == 0 ? 1 : face == 1 ? -1 : 0) * 3.0D;
                                            double oz = (face == 2 ? 1 : face == 3 ? -1 : 0) * 3.0D;
                                            com.goetyarcana.event.ShriekPhase2AHandler.spawnRift(level, dim,
                                                    pos.x + ox, pos.y, pos.z + oz);
                                            return 1;
                                        })))
                        .then(Commands.literal("shriek_shield").executes(ctx -> {
                            var src = ctx.getSource();
                            if (src.getEntity() == null) return 0;
                            var e = src.getEntity();
                            var mobs = e.level().getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    e.getBoundingBox().inflate(12.0D));
                            for (var m : mobs) {
                                float shield = (float) (m.getMaxHealth() * 0.45D);
                                m.getPersistentData().putFloat("goetyarcana.shriek_shield", shield);
                                m.getPersistentData().putFloat("goetyarcana.shriek_shield_max", shield);
                            }
                            msg(src, "shielded " + mobs.size() + " mobs");
                            return 1;
                        }))
                        .then(Commands.literal("execute")
                                .executes(ctx -> execute(ctx.getSource(), 8.0D))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(2, 32))
                                        .executes(ctx -> execute(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "radius")))))
                        .then(Commands.literal("erosion")
                                .then(Commands.argument("stacks", IntegerArgumentType.integer(0, 4))
                                        .executes(ctx -> erosion(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "stacks")))))
                        .then(Commands.literal("shield")
                                .then(Commands.argument("hearts", IntegerArgumentType.integer(0, 20))
                                        .executes(ctx -> shield(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "hearts")))))
                        .then(Commands.literal("homing").executes(ctx -> homing(ctx.getSource())))
                        .then(Commands.literal("fx")
                                .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> fx(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind")))))
                        .then(Commands.literal("build_altar")
                                .executes(ctx -> buildAltar(ctx.getSource())))
                        .then(Commands.literal("shriek_tier")
                                .then(Commands.literal("auto").executes(ctx -> {
                                    com.goetyarcana.event.ShriekNightManager.restoreAutoTier(
                                            ctx.getSource().getServer().overworld());
                                    return msg(ctx.getSource(), "tier=auto");
                                }))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 3))
                                        .executes(ctx -> {
                                            int tier = IntegerArgumentType.getInteger(ctx, "tier");
                                            com.goetyarcana.event.ShriekNightManager.setDifficultyTier(
                                                    ctx.getSource().getServer().overworld(), tier);
                                            return msg(ctx.getSource(), "tier=" + tier);
                                        })))
                        .then(Commands.literal("shriek_clear")
                                .executes(ctx -> shriekClear(ctx.getSource())))
                        .then(Commands.literal("shriek_spawn")
                                .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> shriekSpawn(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind")))))
                        .then(Commands.literal("amalgam_intro")
                                .executes(ctx -> amalgamIntro(ctx.getSource())))
                        .then(Commands.literal("amalgam_act")
                                .then(Commands.argument("action", IntegerArgumentType.integer(11, 14))
                                        .executes(ctx -> amalgamAct(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "action")))))
                        .then(Commands.literal("kit")
                                .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> kit(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind")))))
                        .then(Commands.literal("shriekmaw_charge")
                                .executes(ctx -> mawCharge(ctx.getSource())))
                        .then(Commands.literal("heal")
                                .executes(ctx -> heal(ctx.getSource())))
                        .then(Commands.literal("status")
                                .executes(ctx -> status(ctx.getSource())))
                        .then(Commands.literal("shriek_time")
                                .then(Commands.argument("phase", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> shriekTime(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "phase")))))
                        .then(Commands.literal("shriek_effect")
                                .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> shriekEffect(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind")))))
                        .then(Commands.literal("frost_blizzard")
                                .executes(ctx -> {
                                    var level = ctx.getSource().getServer().overworld();
                                    if (com.goetyarcana.event.BlizzardSavedData.isActive(level)) {
                                        com.goetyarcana.event.BlizzardSavedData.stop(level);
                                        return msg(ctx.getSource(), "blizzard=off");
                                    }
                                    com.goetyarcana.event.BlizzardSavedData.start(level, 6000);
                                    return msg(ctx.getSource(), "blizzard=on");
                                }))
                        .then(Commands.literal("frost_lich")
                                .executes(ctx -> spawnFrostLich(ctx.getSource(), false))
                                .then(Commands.literal("p2")
                                        .executes(ctx -> spawnFrostLich(ctx.getSource(), true))))
                        .then(Commands.literal("shriek_clear_cd")
                                .executes(ctx -> msg(ctx.getSource(),
                                        com.goetyarcana.event.ShriekNightManager.devClearCooldown(
                                                ctx.getSource().getServer().overworld()))))
                        .then(Commands.literal("locate_cold")
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1000, 40000))
                                        .executes(ctx -> locateCold(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "radius")))))
                        .then(Commands.literal("locate_biome")
                                .then(Commands.argument("biome", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(ctx -> locateBiome(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "biome"), 20000))
                                        .then(Commands.argument("radius", IntegerArgumentType.integer(1000, 40000))
                                                .executes(ctx -> locateBiome(ctx.getSource(),
                                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "biome"),
                                                        IntegerArgumentType.getInteger(ctx, "radius"))))))
                        .then(Commands.literal("charge_cycle")
                                .executes(ctx -> chargeCycle(ctx.getSource())))
                        .then(Commands.literal("charge")
                                .then(Commands.argument("stage", IntegerArgumentType.integer(0, 3))
                                        .executes(ctx -> charge(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "stage")))))));
    }


    private static int summonGarrison(CommandSourceStack source, int role, int faction) {
        try {
            var player = source.getPlayerOrException();
            var level = player.serverLevel();
            Vec3 look = player.getLookAngle();
            BlockPos pos = BlockPos.containing(player.getX() + look.x * 5.0D, player.getY(), player.getZ() + look.z * 5.0D);
            for (int i = 0; i < 8 && (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())); i++) pos = pos.above();
            if (role < 0) {
                var mimic = ModEntities.DREAM_MIMIC.get().create(level);
                if (mimic == null) return fail(source, "[ARCA] 无法生成百相模仿者");
                mimic.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0.0F);
                level.addFreshEntity(mimic);
                return msg(source, "[ARCA] 已生成百相模仿者");
            }
            var warden = ModEntities.SANCTUM_WARDEN.get().create(level);
            if (warden == null) return fail(source, "[ARCA] 无法生成圣殿守卫");
            var roles = com.goetyarcana.entity.SanctumWardenEntity.WardenClass.values();
            var factions = com.goetyarcana.entity.SanctumWardenEntity.WardenFaction.values();
            int f = faction >= 0 ? Math.min(faction, factions.length - 1) : level.random.nextInt(factions.length);
            warden.configure(roles[role], factions[f], null, null, "");
            warden.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0.0F);
            warden.setYBodyRot(player.getYRot());
            warden.setYHeadRot(player.getYRot());
            level.addFreshEntity(warden);
            return msg(source, "[ARCA] 已生成圣殿" + roles[role].zhName + "（" + factions[f].zhName + "）");
        } catch (Exception e) {
            return fail(source, "[ARCA] 请由玩家在可用地面附近执行");
        }
    }

    private static int sanctumPair(CommandSourceStack source, Class<? extends SanctumGuardianEntity> type, boolean statue)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = source.getLevel();
        var nearby = level.getEntitiesOfClass(SanctumGuardianEntity.class, player.getBoundingBox().inflate(32),
                e -> e.distanceToSqr(player) <= 32 * 32);
        if (type != null) {
            var matches = nearby.stream().filter(type::isInstance).filter(LivingEntity::isAlive).toList();
            if (matches.isEmpty()) return fail(source, "[ARCA] 附近没有对应的存活守卫，请先复活夫妻守卫");
            matches.forEach(SanctumGuardianEntity::triggerEnrage);
            return msg(source, type == SoulBulwarkEntity.class ? "[ARCA] 重卫已狂暴" : "[ARCA] 咏者已狂暴");
        }
        var bulwark = ModEntities.SOUL_BULWARK.get().create(level);
        var cantor = ModEntities.SOUL_CANTOR.get().create(level);
        if (bulwark == null || cantor == null) return fail(source, "[ARCA] 守卫创建失败");
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 center = player.position().add(forward.scale(statue ? 7.5 : 4.5));
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(statue ? 2.5 : 2.2);
        var leftSpots = guardianSpots(level, player, bulwark, center.add(side));
        var rightSpots = guardianSpots(level, player, cantor, center.subtract(side));
        Vec3 left = null, right = null;
        // Reserve both positions before replacing the existing pair.
        outer:
        for (Vec3 a : leftSpots) {
            for (Vec3 b : rightSpots) {
                if (a.subtract(b).horizontalDistanceSqr() < 1.5 * 1.5 || a.distanceToSqr(b) > 14 * 14) continue;
                left = a;
                right = b;
                break outer;
            }
        }
        if (left == null) return fail(source, "[ARCA] 附近没有两处安全落点，请到开阔处重试。原守卫已保留");
        bulwark.moveTo(left.x, left.y, left.z, player.getYRot() + 180, 0);
        cantor.moveTo(right.x, right.y, right.z, player.getYRot() + 180, 0);
        bulwark.setDormant(statue);
        cantor.setDormant(statue);
        if (!level.addFreshEntity(bulwark)) return fail(source, "[ARCA] 重卫生成失败");
        if (!level.addFreshEntity(cantor)) {
            bulwark.discard();
            return fail(source, "[ARCA] 咏者生成失败");
        }
        nearby.forEach(SanctumGuardianEntity::discard);
        bulwark.bind(cantor);
        if (statue) return msg(source, "[ARCA] 已重生魂渊雕像夫妻");
        if (!player.isCreative() && !player.isSpectator()) {
            bulwark.setTarget(player);
            cantor.setTarget(player);
        }
        return msg(source, "[ARCA] 已重生魂渊夫妻守卫（男 130 / 女 90）");
    }

    private static List<Vec3> guardianSpots(ServerLevel level, Player player, SanctumGuardianEntity guardian,
                                             Vec3 preferred) {
        List<Vec3> columns = new ArrayList<>();
        columns.add(preferred);
        BlockPos origin = player.blockPosition();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                Vec3 point = Vec3.atBottomCenterOf(origin.offset(dx, 0, dz));
                double distance = point.subtract(player.position()).horizontalDistanceSqr();
                if (distance >= 4 && distance <= 36) columns.add(point);
            }
        }
        columns.sort(Comparator.comparingDouble(p -> p.distanceToSqr(preferred)));
        List<Vec3> spots = new ArrayList<>();
        for (Vec3 point : columns) {
            BlockPos column = BlockPos.containing(point);
            if (!level.hasChunksAt(column.offset(-1, -3, -1), column.offset(1, 4, 1))) continue;
            for (int dy : new int[]{0, -1, 1, -2}) {
                BlockPos feet = column.above(dy);
                BlockPos floor = feet.below();
                var state = level.getBlockState(floor);
                if (!state.isFaceSturdy(level, floor, Direction.UP) || !state.getFluidState().isEmpty()) continue;
                Vec3 pos = new Vec3(point.x, feet.getY(), point.z);
                AABB box = guardian.getBoundingBox().move(pos.subtract(guardian.position()));
                if (!level.getWorldBorder().isWithinBounds(feet) || !level.noCollision(guardian, box)
                        || level.containsAnyLiquid(box) || box.intersects(player.getBoundingBox())) continue;
                if (!level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e.isAlive() && !(e instanceof SanctumGuardianEntity)).isEmpty()) continue;
                if (level.clip(new ClipContext(player.getEyePosition(), box.getCenter(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS)
                    continue;
                spots.add(pos);
                break;
            }
        }
        return spots;
    }

    private static int soulForm(CommandSourceStack source) {
        Player player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        SoulArmor.giveSoulForm(player, true);
        ArcanaLog.info(ArcanaLog.Cat.DEV, "soul form forced(dev) for %s", player.getGameProfile().getName());
        source.sendSuccess(() -> Component.literal("[ARCA] 已进入灵魂形态"), false);
        return 1;
    }

    private static int execute(CommandSourceStack source, double radius) {
        var level = source.getLevel();
        Vec3 from = source.getPosition();
        Vec3 direction = Vec3.ZERO;
        var player = source.getPlayer();
        if (player != null) {
            from = player.getEyePosition();
            direction = player.getLookAngle();
        }
        AABB box = new AABB(from, from).inflate(radius);
        LivingEntity target = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (candidate == player || !candidate.isAlive()) {
                continue;
            }
            Vec3 to = candidate.position().subtract(from);
            double distance = to.length();
            if (direction.lengthSqr() > 0.0D) {
                double dot = to.normalize().dot(direction);
                if (dot < 0.35D) {
                    continue;
                }
            }
            if (distance < best) {
                best = distance;
                target = candidate;
            }
        }
        if (target == null) {
            return fail(source, "附近没有目标");
        }
        // 直接挂 5 秒处决效果，等同 5% 概率触发的那次
        target.addEffect(new MobEffectInstance(ModEffects.EXECUTION.get(), 100, 0, false, true, true));
        ArcanaLog.info(ArcanaLog.Cat.DEV, "execution forced on %s (%.1f blocks)",
                target.getName().getString(), best);
        source.sendSuccess(() -> Component.literal("[ARCA] 已对目标施加处决"), false);
        return 1;
    }

    private static int erosion(CommandSourceStack source, int stacks) {
        var target = lookTarget(source, 12.0D);
        if (target == null) {
            return fail(source, "准星附近没有目标");
        }
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                com.Polarice3.Goety.common.effects.GoetyEffects.VOID_TOUCHED.get(), 100, stacks,
                false, true, true));
        ArcanaLog.info(ArcanaLog.Cat.DEV, "erosion %d applied to %s", stacks, target.getName().getString());
        source.sendSuccess(() -> Component.literal("[ARCA] 虚空之蚀 = " + stacks), false);
        return 1;
    }

    private static int shield(CommandSourceStack source, int hearts) {
        Player player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        SoulArmor.setHearts(player, hearts);
        SoulArmor.applyHeartModifier(player, hearts);
        ArcanaLog.info(ArcanaLog.Cat.DEV, "soul shield set to %d hearts", hearts);
        source.sendSuccess(() -> Component.literal("[ARCA] 灵魂护盾 = " + hearts + " 颗"), false);
        return 1;
    }

    private static int homing(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var target = com.goetyarcana.combat.Homing.crosshairTarget(player, 24.0D);
        if (target == null) {
            ArcanaLog.info(ArcanaLog.Cat.HOMING, "no homing target for %s", player.getGameProfile().getName());
            source.sendSuccess(() -> Component.literal("[ARCA] 当前没有追踪目标"), false);
        } else {
            double distance = player.distanceTo(target);
            ArcanaLog.info(ArcanaLog.Cat.HOMING, "homing target=%s distance=%.2f",
                    target.getName().getString(), distance);
            source.sendSuccess(() -> Component.literal("[ARCA] 追踪目标："
                    + target.getName().getString() + String.format("（%.1f 格）", distance)), false);
        }
        return 1;
    }

    private static int fx(CommandSourceStack source, String kind) {
        var level = source.getLevel();
        var pos = source.getPosition();
        int count = 40;
        switch (kind.toLowerCase(java.util.Locale.ROOT)) {
            case "slash" -> level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                    pos.x, pos.y + 1.0D, pos.z, 6, 1.2D, 0.4D, 1.2D, 0.0D);
            case "rift" -> level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                    pos.x, pos.y + 1.0D, pos.z, count, 0.4D, 1.0D, 0.4D, 0.05D);
            case "execution" -> level.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,
                    pos.x, pos.y + 1.0D, pos.z, count, 0.8D, 1.0D, 0.8D, 0.1D);
            default -> {
                return fail(source, "fx 可选：slash / rift / execution");
            }
        }
        ArcanaLog.info(ArcanaLog.Cat.DEV, "fx %s at %.1f %.1f %.1f", kind, pos.x, pos.y, pos.z);
        source.sendSuccess(() -> Component.literal("[ARCA] 播放特效：" + kind), false);
        return 1;
    }

    private static LivingEntity lookTarget(CommandSourceStack source, double range) {
        var player = source.getPlayer();
        if (player == null) {
            return null;
        }
        return com.goetyarcana.combat.Homing.crosshairTarget(player, range);
    }

    private static int charge(CommandSourceStack source, int stage) {
        Player player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof com.goetyarcana.item.VoidScytheItem)) {
            return fail(source, "主手不是虚空镰刀");
        }
        stack.getOrCreateTag().putInt("GoetyArcanaCharge", stage);
        ArcanaLog.info(ArcanaLog.Cat.DEV, "charge stage forced to %d", stage);
        source.sendSuccess(() -> Component.literal("[ARCA] 蓄力阶段 = " + stage), false);
        return 1;
    }

    // ---------------------------------------------------------------- 尖啸之夜测试辅助

    private static int buildAltar(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var level = (net.minecraft.server.level.ServerLevel) player.level();
        var forward = player.getDirection();
        var center = player.blockPosition().relative(forward, 4);
        var bricks = net.minecraft.world.level.block.Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(center.offset(dx, -1, dz), bricks);
                level.setBlockAndUpdate(center.offset(dx, 0, dz),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(center.offset(dx, 1, dz),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(center,
                com.goetyarcana.registry.ModBlocks.SHRIEK_ALTAR.get().defaultBlockState());
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                for (int dy = 0; dy <= 1; dy++) {
                    level.setBlockAndUpdate(center.offset(dx, dy, dz),
                            com.goetyarcana.registry.ModBlocks.SHRIEK_PILLAR.get().defaultBlockState());
                }
                level.setBlockAndUpdate(center.offset(dx, 2, dz),
                        com.goetyarcana.registry.ModBlocks.SHRIEK_BRAZIER.get().defaultBlockState());
            }
        }
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.ECHO_SHARD, 3));
        com.goetyarcana.block.ShriekAltarBlock.refreshNearbyAltars(level, center, player);
        return msg(source, "altar built at " + center.toShortString());
    }

    private static int shriekClear(CommandSourceStack source) {
        var level = source.getLevel();
        var center = source.getPosition();
        int removed = 0;
        for (var mob : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new AABB(center, center).inflate(64.0D))) {
            if (mob instanceof com.goetyarcana.entity.ShriekWraithEntity
                    || mob instanceof com.goetyarcana.entity.ShriekLanternbearerEntity
                    || mob instanceof com.goetyarcana.entity.RiftStalkerEntity
                    || mob instanceof com.goetyarcana.entity.ShriekAmalgamEntity
                    || mob.getPersistentData().getBoolean("goetyarcana.shriek_echo")) {
                mob.discard();
                removed++;
            }
        }
        for (var rift : level.getEntitiesOfClass(com.goetyarcana.entity.ShriekRiftEntity.class,
                new AABB(center, center).inflate(64.0D))) {
            rift.discard();
            removed++;
        }
        return msg(source, "cleared " + removed + " shriek entities");
    }

    private static int shriekSpawn(CommandSourceStack source, String kind) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var level = (net.minecraft.server.level.ServerLevel) player.level();
        var pos = player.blockPosition().relative(player.getDirection(), 4);
        net.minecraft.world.entity.EntityType<?> type = switch (kind) {
            case "wraith" -> com.goetyarcana.registry.ModEntities.SHRIEK_WRAITH.get();
            case "lantern" -> com.goetyarcana.registry.ModEntities.SHRIEK_LANTERNBEARER.get();
            case "stalker" -> com.goetyarcana.registry.ModEntities.RIFT_STALKER.get();
            default -> null;
        };
        if (type == null) {
            return fail(source, "kind: wraith/lantern/stalker");
        }
        var entity = type.create(level);
        if (entity == null) {
            return fail(source, "create failed");
        }
        entity.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D,
                level.random.nextFloat() * 360.0F, 0.0F);
        if (entity instanceof net.minecraft.world.entity.Mob mob) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos),
                    net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
        }
        level.addFreshEntity(entity);
        return msg(source, "spawned " + kind);
    }

    private static int amalgamIntro(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var level = (net.minecraft.server.level.ServerLevel) player.level();
        var pos = player.blockPosition().relative(player.getDirection(), 6);
        for (String kind : new String[]{"wraith", "lantern", "stalker"}) {
            net.minecraft.world.entity.EntityType<?> type = switch (kind) {
                case "wraith" -> com.goetyarcana.registry.ModEntities.SHRIEK_WRAITH.get();
                case "lantern" -> com.goetyarcana.registry.ModEntities.SHRIEK_LANTERNBEARER.get();
                default -> com.goetyarcana.registry.ModEntities.RIFT_STALKER.get();
            };
            var minion = type.create(level);
            if (minion != null) {
                minion.moveTo(pos.getX() + level.random.nextDouble(), pos.getY(),
                        pos.getZ() + level.random.nextDouble(), 0.0F, 0.0F);
                level.addFreshEntity(minion);
            }
        }
        var amalgam = com.goetyarcana.registry.ModEntities.SHRIEK_AMALGAM.get().create(level);
        if (amalgam == null) {
            return fail(source, "create failed");
        }
        amalgam.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        level.addFreshEntity(amalgam);
        return msg(source, "amalgam intro");
    }

    private static int amalgamAct(CommandSourceStack source, int action) {
        var level = source.getLevel();
        var center = source.getPosition();
        var amalgam = level.getEntitiesOfClass(com.goetyarcana.entity.ShriekAmalgamEntity.class,
                new AABB(center, center).inflate(32.0D));
        if (amalgam.isEmpty()) {
            return fail(source, "附近没有尖啸拼骸");
        }
        com.goetyarcana.event.ShriekPhase3Visuals.triggerAmalgamAction(
                amalgam.get(0).getId(), action, 20);
        return msg(source, "amalgam action " + action);
    }

    private static int kit(CommandSourceStack source, String kind) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var inv = player.getInventory();
        switch (kind) {
            case "void" -> {
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.VOID_HELMET.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.VOID_CHESTPLATE.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.VOID_LEGGINGS.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.VOID_BOOTS.get()));
            }
            case "soul" -> {
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.SOUL_HELMET.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.SOUL_CHESTPLATE.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.SOUL_LEGGINGS.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.SOUL_BOOTS.get()));
            }
            case "shriekmaw" -> {
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.SHRIEKMAW.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.WRAITH_VOCAL_SAC.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.LANTERN_SOUL_RIBS.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.STALKER_VOID_MAW.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.AMALGAM_HEART.get()));
            }
            case "frost" -> {
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.RIMECASTER_CORE.get(), 8));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.RIMEFALL_FOCUS.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.RIMECASTER_STAFF.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.EVERWINTER_PENDANT.get()));
                inv.add(new ItemStack(com.goetyarcana.registry.ModItems.RIME_CALLER.get(), 4));
                var f = new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
                f.enchant(com.goetyarcana.registry.ModEnchantments.FROSTBRAND.get(), 3);
                inv.add(f);
                var s = new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
                s.enchant(com.goetyarcana.registry.ModEnchantments.SHATTERSTRIKE.get(), 3);
                inv.add(s);
                var b = new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
                b.enchant(com.goetyarcana.registry.ModEnchantments.SNOWSTRIDER.get(), 2);
                inv.add(b);
            }
            default -> {
                return fail(source, "kind: void/soul/shriekmaw/frost");
            }
        }
        com.goetyarcana.combat.SoulArmor.setSoul(player, 50000);
        return msg(source, "kit " + kind);
    }

    private static int mawCharge(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof com.goetyarcana.item.ShriekmawItem)) {
            return fail(source, "主手不是骸啸裂颚");
        }
        stack.getOrCreateTag().putBoolean(com.goetyarcana.item.ShriekmawItem.CHARGED, true);
        return msg(source, "shriekmaw charged");
    }

    private static int heal(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.clearFire();
        return msg(source, "healed");
    }

    private static int status(CommandSourceStack source) {
        var level = source.getServer().overworld();
        var center = source.getPosition();
        int rifts = level.getEntitiesOfClass(com.goetyarcana.entity.ShriekRiftEntity.class,
                new AABB(center, center).inflate(64.0D)).size();
        int elites = level.getEntitiesOfClass(com.goetyarcana.entity.ShriekAmalgamEntity.class,
                new AABB(center, center).inflate(128.0D)).size();
        int special = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new AABB(center, center).inflate(64.0D)).stream()
                .filter(m -> m instanceof com.goetyarcana.entity.ShriekWraithEntity
                        || m instanceof com.goetyarcana.entity.ShriekLanternbearerEntity
                        || m instanceof com.goetyarcana.entity.RiftStalkerEntity)
                .toList().size();
        int echoes = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new AABB(center, center).inflate(64.0D)).stream()
                .filter(m -> m.getPersistentData().getBoolean("goetyarcana.shriek_echo"))
                .toList().size();
        String text = "night=" + com.goetyarcana.event.ShriekNightManager.isActive(level)
                + " tier=" + com.goetyarcana.event.ShriekNightManager.getDifficultyTier(level)
                + " rifts=" + rifts + " special=" + special
                + " elites=" + elites + " echoes=" + echoes;
        var blizzardData = com.goetyarcana.event.BlizzardSavedData.get(level);
        var frostLevel = source.getLevel();
        var liches = frostLevel.getEntitiesOfClass(com.goetyarcana.entity.RimecasterLichEntity.class,
                new AABB(center, center).inflate(64.0D));
        String lichInfo = "0";
        if (!liches.isEmpty()) {
            var l = liches.get(0);
            lichInfo = liches.size() + " hp=" + Math.round(l.getHealth())
                    + " shield=" + (l.hasShield() ? String.valueOf(Math.round(l.getShieldHp())) : "off")
                    + "/" + Math.round(l.getMaxShieldHp())
                    + " act=" + l.getActionId() + " p2=" + l.isPhase2();
        }
        text += " blizzard=" + blizzardData.active + " lock=" + blizzardData.bossLocked
                + " lich=" + lichInfo;
        return msg(source, text);
    }

    private static int spawnFrostLich(CommandSourceStack src, boolean phase2) {
        var player = src.getPlayer();
        if (player == null) return fail(src, "需要玩家执行");
        var level = (net.minecraft.server.level.ServerLevel) player.level();
        var pos = player.blockPosition().relative(player.getDirection(), 8);
        var lich = com.goetyarcana.registry.ModEntities.RIMECASTER_LICH.get().create(level);
        if (lich == null) return fail(src, "create failed");
        lich.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        if (phase2) {
            lich.setHealth(lich.getMaxHealth() * 0.45F);
            lich.setAction(com.goetyarcana.entity.RimecasterLichEntity.ACTION_PHASE2_ASCEND, 70);
        }
        level.addFreshEntity(lich);
        return msg(src, phase2 ? "rimecaster spawned (ascend)" : "rimecaster spawned");
    }

    private static int shriekTime(CommandSourceStack source, String phase) {
        var level = source.getServer().overworld();
        long day = level.getDayTime() / 24000L;
        long time = switch (phase) {
            case "noon" -> day * 24000L + 6000L;
            case "dusk" -> day * 24000L + 12000L;
            case "midnight" -> day * 24000L + 18000L;
            default -> -1L;
        };
        if (time < 0) {
            return fail(source, "phase: noon/dusk/midnight");
        }
        level.setDayTime(time);
        level.setWeatherParameters(6000, 0, false, false);
        return msg(source, "time=" + phase);
    }

    private static int shriekEffect(CommandSourceStack source, String kind) {
        var target = lookTarget(source, 16.0D);
        if (target == null) {
            return fail(source, "准星没有目标");
        }
        var effect = switch (kind) {
            case "frenzy" -> com.goetyarcana.registry.ModEffects.SHRIEK_FRENZY.get();
            case "erosion" -> com.goetyarcana.registry.ModEffects.SHRIEK_EROSION.get();
            default -> null;
        };
        if (effect == null) {
            return fail(source, "kind: frenzy/erosion");
        }
        target.addEffect(new MobEffectInstance(effect, 600, 0, false, true, true));
        return msg(source, "applied " + kind);
    }

    private static int locateBiome(CommandSourceStack source, String biomeId, int radius) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var level = source.getServer().overworld();
        var origin = player.blockPosition();
        String key = biomeId.contains(":") ? biomeId : "minecraft:" + biomeId;
        int step = 256;
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        for (int dx = -radius; dx <= radius; dx += step) {
            for (int dz = -radius; dz <= radius; dz += step) {
                if (dx * dx + dz * dz <= radius * radius) {
                    cells.add(new int[]{dx, dz});
                }
            }
        }
        cells.sort(java.util.Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        for (int[] c : cells) {
            net.minecraft.core.BlockPos pos = origin.offset(c[0], 0, c[1]);
            var held = level.getBiomeManager().getBiome(pos);
            String id = held.unwrapKey().map(k -> k.location().toString()).orElse("?");
            if (id.equals(key)) {
                int y = level.getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        pos.getX(), pos.getZ());
                int dist = (int) Math.sqrt(c[0] * c[0] + c[1] * c[1]);
                return msg(source, id + " at " + pos.getX() + ", " + y + ", " + pos.getZ()
                        + " (dist " + dist + ")");
            }
        }
        return fail(source, "biome " + key + " not found within " + radius + " blocks (grid step 256)");
    }

    private static int locateCold(CommandSourceStack source, int radius) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        var level = source.getServer().overworld();
        var origin = player.blockPosition();
        int step = 256;
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        for (int dx = -radius; dx <= radius; dx += step) {
            for (int dz = -radius; dz <= radius; dz += step) {
                if (dx * dx + dz * dz <= radius * radius) {
                    cells.add(new int[]{dx, dz});
                }
            }
        }
        cells.sort(java.util.Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        for (int[] c : cells) {
            net.minecraft.core.BlockPos pos = origin.offset(c[0], 0, c[1]);
            var biome = level.getBiomeManager().getBiome(pos);
            if (biome.value().getBaseTemperature() < 0.15F && biome.value().hasPrecipitation()) {
                int y = level.getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        pos.getX(), pos.getZ());
                int dist = (int) Math.sqrt(c[0] * c[0] + c[1] * c[1]);
                String id = biome.unwrapKey().map(k -> k.location().toString()).orElse("?");
                return msg(source, "cold biome " + id + " at " + pos.getX() + ", " + y + ", " + pos.getZ()
                        + " (dist " + dist + ")");
            }
        }
        return fail(source, "no cold biome within " + radius + " blocks");
    }

    private static int chargeCycle(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null) {
            return fail(source, "需要玩家执行");
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof com.goetyarcana.item.VoidScytheItem)) {
            return fail(source, "主手不是虚空镰刀");
        }
        int next = (stack.getOrCreateTag().getInt("GoetyArcanaCharge") + 1) % 4;
        stack.getOrCreateTag().putInt("GoetyArcanaCharge", next);
        return msg(source, "charge=" + next);
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal("[ARCA] " + message));
        return 0;
    }

    private DevCommands() {
    }
}
