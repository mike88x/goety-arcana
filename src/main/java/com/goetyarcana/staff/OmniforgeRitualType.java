package com.goetyarcana.staff;

import com.Polarice3.Goety.api.ritual.IRitualType;
import com.Polarice3.Goety.common.blocks.entities.DarkAltarBlockEntity;
import com.Polarice3.Goety.common.blocks.entities.RitualBlockEntity;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.network.StaffPacket;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class OmniforgeRitualType implements IRitualType {
    @Override public String getName() { return "omniforge"; }
    @Override public ItemStack getJeiIcon() { return new ItemStack(ModBlocks.OMNIFORGE_HALO_PILLAR.get()); }

    @Override public boolean getRequirement(RitualBlockEntity altar, Player player, BlockPos pos, Level level) {
        if (!(level instanceof ServerLevel server)) return true;
        if (player == null && altar instanceof DarkAltarBlockEntity dark) player = dark.castingPlayer;
        if (player == null) return false;
        ServerLevel arena = server.getServer().getLevel(ModDimensions.DREAM_ARENA);
        if (arena == null || !DreamArenaSession.get(arena).hasBanished(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.goetyarcana.ritual.banish"), true);
            return false;
        }
        int stones = 0, pillars = 0, fires = 0;
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-8,-8,-8), pos.offset(8,8,8))) {
            var state = level.getBlockState(at);
            if (state.is(ModBlocks.OMNIFORGE_LAW_BLOCK.get())) stones++;
            if (state.is(ModBlocks.OMNIFORGE_HALO_PILLAR.get())) pillars++;
            if (state.is(ModBlocks.OMNIFORGE_STAR_BRAZIER.get())) fires++;
            if (stones >= 16 && pillars >= 4 && fires >= 4) return true;
        }
        player.displayClientMessage(Component.translatable("message.goetyarcana.ritual.blocks", stones, pillars, fires), true);
        return false;
    }

    @Override public void onPerformRitual(Level level, BlockPos pos, DarkAltarBlockEntity altar, Player player, ItemStack stack) {
        if (!(level instanceof ServerLevel server)) return;
        if (level.getGameTime() % 20L != 0) return;
        var recipe = altar.getCurrentRitualRecipe();
        if (recipe == null) return;
        int mask = 0;
        var ingredients = recipe.getIngredients();
        for (int i = 0; i < Math.min(11, ingredients.size()); i++)
            if (altar.consumedIngredients.stream().anyMatch(ingredients.get(i)::test)) mask |= 1 << i;
        StaffPacket.ritual(server, pos, StaffPacket.RITUAL, altar.currentTime, mask, recipe.getDuration());
    }

    @Override public void onFinishRitual(Level level, BlockPos pos, DarkAltarBlockEntity altar, Player player, ItemStack stack) {
        if (!(level instanceof ServerLevel server)) return;
        StaffPacket.ritual(server, pos, StaffPacket.FINISH, 0, 0x7ff, 0);
        server.playSound(null, pos, ModSounds.OMNIFORGE_BANISH_FINALE.get(), SoundSource.BLOCKS, 1F, 1F);
    }
}
