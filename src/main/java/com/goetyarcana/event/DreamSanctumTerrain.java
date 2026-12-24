package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModBlocks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Explicit repair for already generated V3 temples. Never place a template over an existing temple. */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamSanctumTerrain {
    private DreamSanctumTerrain() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("goetyarcana")
                .then(Commands.literal("sanctum").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("preview").executes(c -> repair(c.getSource(), false)))
                        .then(Commands.literal("clear_terrain").executes(c -> repair(c.getSource(), true)))));
    }

    private static int repair(CommandSourceStack source, boolean apply) {
        ServerLevel level = source.getLevel();
        var layout = DreamSanctumGuard.find(level, BlockPos.containing(source.getPosition()));
        if (layout == null || layout.origin().getY() < 60 || !layout.hasPair(level, 1)) {
            source.sendFailure(Component.literal("请站在 V3 寂梦万法神殿门楼内执行。"));
            return 0;
        }
        var template = level.getStructureManager().get(new ResourceLocation(GoetyArcanaMod.MOD_ID, "grand_sanctum_gate"));
        if (template.isEmpty()) return 0;
        var tag = template.get().save(new CompoundTag());
        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos offset : clearance(tag)) {
            BlockPos pos = layout.at(offset.getX(), offset.getY() - 5, offset.getZ() + 25);
            if (!level.hasChunkAt(pos)) {
                source.sendFailure(Component.literal("门楼区块未全部加载，请靠近双塔再试。"));
                return 0;
            }
            var state = level.getBlockState(pos);
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) continue;
            if (state.is(ModBlocks.DREAM_TURF.get()) || state.is(ModBlocks.DREAM_STONE.get())
                    || state.is(ModBlocks.DREAM_LOG.get()) || state.is(ModBlocks.DREAM_LEAVES.get())
                    || state.is(ModBlocks.DREAM_BLOOM.get())) targets.add(pos);
        }
        int count = 0;
        if (apply) {
            for (var pos : targets) if (level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2)) count++;
        }
        String result = apply ? "已清除门楼和天阶内的地形方块 " + count + " 个。"
                : "预计清除 " + targets.size() + " 个梦土、梦石或植被方块（含同材质手放方块），尚未修改。";
        source.sendSuccess(() -> Component.literal(result), apply);
        return apply ? count : targets.size();
    }

    // Only omitted cells in the gate footprint, from deck height up to the top of the ground band.
    static List<BlockPos> clearance(CompoundTag template) {
        var occupied = new BitSet();
        for (Tag entry : template.getList("blocks", Tag.TAG_COMPOUND)) {
            var p = ((CompoundTag) entry).getList("pos", Tag.TAG_INT);
            occupied.set((p.getInt(1) * 36 + p.getInt(2)) * 25 + p.getInt(0));
        }
        List<BlockPos> result = new ArrayList<>();
        for (int z = 0; z < 36; z++) {
            int halfWidth = z >= 17 && z <= 26 ? 12 : z < 6 ? 5 : 4;
            for (int x = 12 - halfWidth; x <= 12 + halfWidth; x++) {
                for (int y = 5; y < 34; y++) {
                    if (!occupied.get((y * 36 + z) * 25 + x)) result.add(new BlockPos(x, y, z));
                }
            }
        }
        return result;
    }
}
