package com.goetyarcana.command;

import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.goetyarcana.registry.ModDimensions;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

final class OmniforgeCommands {
    static LiteralArgumentBuilder<CommandSourceStack> branch() {
        var root = Commands.literal("boss").requires(src -> src.hasPermission(2));
        for (String op : new String[]{"spawn","banish","purge"})
            root.then(Commands.literal(op).executes(ctx -> run(ctx.getSource(), op, 0)));
        root.then(Commands.literal("spawn").then(Commands.literal("empowered")
                .executes(ctx -> run(ctx.getSource(), "empowered", 1))));
        root.then(Commands.literal("spawn").then(Commands.literal("unleashed")
                .executes(ctx -> run(ctx.getSource(), "unleashed", 0))));
        root.then(Commands.literal("phase").then(Commands.argument("phase", IntegerArgumentType.integer(1,8))
                .executes(ctx -> run(ctx.getSource(), "phase", IntegerArgumentType.getInteger(ctx, "phase")))));
        return root;
    }

    static LiteralArgumentBuilder<CommandSourceStack> devGod() {
        var branch = Commands.literal("devgod").requires(src -> src.hasPermission(2));
        for (String option : new String[]{"on","off"}) branch.then(Commands.literal(option).executes(ctx -> {
            var arena = ctx.getSource().getServer().getLevel(ModDimensions.DREAM_ARENA);
            if (arena == null) return 0;
            DreamArenaSession.get(arena).setDevGod(option.equals("on"));
            ctx.getSource().sendSuccess(() -> Component.literal("Arena devgod " + option), true);
            return 1;
        }));
        return branch;
    }

    private static int run(CommandSourceStack src, String op, int phase) throws CommandSyntaxException {
        var player = src.getPlayerOrException();
        var level = DreamArenaManager.arena(player);
        boolean ok = false;
        if (level != null && player.level() == level) {
            int index = DreamArenaSession.get(level).instanceOf(player.getUUID());
            var boss = OmniforgeRevenantEntity.find(level, index);
            if (op.equals("empowered")) ok = OmniforgeRevenantEntity.summon(player, index, 1, false, true);
            else if (op.equals("unleashed"))
                ok = OmniforgeRevenantEntity.summon(player, index, 1, false, true, true);
            else if (op.equals("spawn")) ok = OmniforgeRevenantEntity.summon(player, index);
            else if (boss != null) {
                switch (op) {
                    case "phase" -> ok = boss.transition(phase, true);
                    case "banish" -> { boss.debugBanish(); ok = true; }
                    case "purge" -> { boss.purge(); ok = true; }
                }
            }
        }
        if (!ok) src.sendFailure(Component.translatable("omniforge.goetyarcana.failed"));
        else src.sendSuccess(() -> Component.literal("Omniforge " + op + (phase == 0 ? "" : " " + phase)), true);
        return ok ? 1 : 0;
    }
}
