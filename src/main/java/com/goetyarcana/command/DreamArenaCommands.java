package com.goetyarcana.command;

import com.goetyarcana.arena.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

final class DreamArenaCommands {
    static LiteralArgumentBuilder<CommandSourceStack> branch() {
        var root = Commands.literal("arena").requires(source -> source.hasPermission(2));
        root.then(OmniforgeCommands.devGod());
        root.then(Commands.literal("list").executes(ctx -> {
            for (var s : DreamArenaStageRegistry.stages()) {
                ctx.getSource().sendSuccess(() -> Component.literal(s.id() + "  " + s.sizeX() + "×" + s.sizeY()
                        + "×" + s.sizeZ() + "  R=" + s.safeRadius() + "  " + s.skyThemeId()), false);
            }
            return DreamArenaStageRegistry.stages().size();
        }));
        for (String op : new String[]{"enter", "switch", "reset", "leave"}) {
            var branch = Commands.literal(op);
            if (!op.equals("switch")) branch.executes(ctx -> execute(ctx, op, null));
            if (!op.equals("leave")) branch.then(Commands.argument("stage", StringArgumentType.word())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(DreamArenaStageRegistry.stages()
                            .stream().map(DreamArenaStageDef::id), builder))
                    .executes(ctx -> execute(ctx, op, StringArgumentType.getString(ctx, "stage"))));
            root.then(branch);
        }
        return root;
    }

    private static int execute(CommandContext<CommandSourceStack> ctx, String op, String id) throws CommandSyntaxException {
        var source = ctx.getSource();
        var player = source.getPlayerOrException();
        if (id != null && DreamArenaStageRegistry.get(id) == null) {
            source.sendFailure(Component.translatable("message.goetyarcana.arena.unknown_stage", id));
            return 0;
        }
        var arena = DreamArenaManager.arena(player);
        boolean ok = false;
        if (op.equals("enter")) ok = DreamArenaManager.enterArena(player, id == null ? "pale_moon" : id, 0);
        else if (arena != null && player.level() == arena) {
            var data = DreamArenaSession.get(arena);
            int index = data.instanceOf(player.getUUID());
            var slot = data.instance(index);
            if (op.equals("leave")) ok = DreamArenaManager.leaveArena(player);
            else if (slot != null && slot.stage() != null) {
                if (op.equals("switch")) ok = DreamArenaManager.switchStage(arena, index, id,
                        DreamArenaManager.participants(arena, index), DreamArenaManager.TRANSITION_TICKS);
                else {
                    String resetId = id == null ? slot.stage().id() : id;
                    ok = DreamArenaManager.resetStage(arena, index, resetId);
                    if (ok) source.sendSuccess(() -> Component.translatable("message.goetyarcana.arena.reset",
                            DreamArenaManager.stageName(resetId)), true);
                }
            }
        }
        if (!ok) source.sendFailure(Component.translatable("message.goetyarcana.arena.failed"));
        return ok ? 1 : 0;
    }
}
