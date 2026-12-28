package com.goetyarcana.command;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.log.ArcanaLog;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 正式版也存在的诊断命令（不含任何 dev 内容）：
 *
 * <pre>
 * /goetyarcana log dump [条数]     把环形缓冲里的最近事件写到日志并回显
 * /goetyarcana log level debug|info  临时切换详细日志
 * </pre>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ArcanaCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("goetyarcana")
                .then(DreamArenaCommands.branch())
                .then(OmniforgeCommands.branch())
                .then(Commands.literal("log")
                        .then(Commands.literal("dump")
                                .executes(ctx -> dump(ctx.getSource(), 50))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 200))
                                        .executes(ctx -> dump(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "count")))))
                        .then(Commands.literal("level")
                                .then(Commands.argument("mode", StringArgumentType.word())
                                        .executes(ctx -> level(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mode")))))));
        dispatcher.register(Commands.literal("omniforge").requires(src -> src.hasPermission(2))
                .redirect(dispatcher.getRoot().getChild("goetyarcana").getChild("boss")));
    }

    private static int dump(CommandSourceStack source, int count) {
        var lines = ArcanaLog.recent(count);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[ARCA] 缓冲区为空"), false);
            return 0;
        }
        GoetyArcanaMod.LOGGER.warn("[ARCA] ===== dump {} 条事件 =====", lines.size());
        for (ArcanaLog.Line line : lines) {
            GoetyArcanaMod.LOGGER.warn("[ARCA] {}", line);
        }
        GoetyArcanaMod.LOGGER.warn("[ARCA] ===== dump end =====");
        source.sendSuccess(() -> Component.literal("[ARCA] 已导出 " + lines.size() + " 条到 latest.log"), false);
        return lines.size();
    }

    private static int level(CommandSourceStack source, String mode) {
        boolean debug = "debug".equalsIgnoreCase(mode);
        ArcanaLog.setDebug(debug);
        source.sendSuccess(() -> Component.literal("[ARCA] 日志级别 = " + (debug ? "DEBUG" : "INFO")), false);
        return 1;
    }

    private ArcanaCommands() {
    }
}
