package com.goetyarcana.dev;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModEffects;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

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
                        .then(Commands.literal("charge")
                                .then(Commands.argument("stage", IntegerArgumentType.integer(0, 3))
                                        .executes(ctx -> charge(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "stage")))))));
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

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal("[ARCA] " + message));
        return 0;
    }

    private DevCommands() {
    }
}
