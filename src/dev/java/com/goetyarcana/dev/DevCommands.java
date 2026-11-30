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

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("goetyarcana")
                .then(Commands.literal("dev")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("soul_form").executes(ctx -> soulForm(ctx.getSource())))
                        .then(Commands.literal("execute")
                                .executes(ctx -> execute(ctx.getSource(), 8.0D))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(2, 32))
                                        .executes(ctx -> execute(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "radius")))))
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
        SoulArmor.giveSoulForm(player);
        ArcanaLog.info(ArcanaLog.Cat.DEV, "soul form forced for %s", player.getGameProfile().getName());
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
