package com.goetyarcana.item;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.Nullable;
import java.util.List;

public final class DreamAtlasItem extends Item {
    public static final TagKey<Structure> GRAND_SANCTUM_TAG = TagKey.create(
            Registries.STRUCTURE, new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_grand_sanctum_locator"));
    private static final ResourceLocation DEV_SANDBOX_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dev_sandbox");

    public DreamAtlasItem(Properties properties) {
        super(properties);
    }

    // Keep the template origin in NBT for seal alignment and existing atlases.
    public static BlockPos entrance(BlockPos origin, int rotation) {
        return origin.offset(new BlockPos(20, 6, 36).rotate(Rotation.values()[Math.floorMod(rotation, 4)]));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel server)) {
            return InteractionResultHolder.pass(stack);
        }
        player.getCooldowns().addCooldown(this, 40);
        boolean supportedDim = server.dimension() == ModDimensions.DREAM_ABYSS
                || server.dimension().location().equals(DEV_SANDBOX_ID);
        if (!supportedDim) {
            sp.displayClientMessage(Component.translatable("message.goetyarcana.dream_atlas.not_in_abyss")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        // 两段式定位兜底：先近距离快速命中，未找到再扩大搜索半径
        BlockPos found = server.findNearestMapStructure(GRAND_SANCTUM_TAG, sp.blockPosition(), 120, false);
        if (found == null) {
            found = server.findNearestMapStructure(GRAND_SANCTUM_TAG, sp.blockPosition(), 260, false);
        }
        if (found == null) return notFound(sp, stack);
        // Locate returns the placement chunk, not the rotated jigsaw origin. Read only start metadata.
        var chunk = server.getChunk(found.getX() >> 4, found.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS);
        var registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        int rotation = -1;
        for (var holder : registry.getTagOrEmpty(GRAND_SANCTUM_TAG)) {
            var start = chunk.getStartForStructure(holder.value());
            if (start != null && start.isValid() && !start.getPieces().isEmpty()
                    && start.getPieces().get(0) instanceof PoolElementStructurePiece nave) {
                found = nave.getPosition();
                rotation = nave.getRotation().ordinal();
                break;
            }
        }
        if (rotation < 0) return notFound(sp, stack);
        BlockPos door = entrance(found, rotation);
        int dist = (int) Math.round(Math.hypot(door.getX() + 0.5 - sp.getX(), door.getZ() + 0.5 - sp.getZ()));
        stack.getOrCreateTag().putInt("TargetRot", rotation);
        stack.getOrCreateTag().putString("TargetDimension", server.dimension().location().toString());
        stack.getOrCreateTag().putInt("TargetX", found.getX());
        stack.getOrCreateTag().putInt("TargetY", found.getY());
        stack.getOrCreateTag().putInt("TargetZ", found.getZ());
        // 客户端 DreamAtlasClientOverlay 直接从手持物品 NBT 同步 TargetX/Y/Z（零新网络包、重登不丢）
        server.playSound(null, sp.blockPosition(), ModSounds.DREAM_ATLAS_RESONATE.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
        sp.displayClientMessage(Component.translatable("message.goetyarcana.dream_atlas.found", dist,
                        door.getX(), door.getY(), door.getZ())
                .withStyle(ChatFormatting.AQUA), true);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> notFound(ServerPlayer player, ItemStack stack) {
        for (String key : List.of("TargetX", "TargetY", "TargetZ", "TargetRot", "TargetDimension"))
            stack.removeTagKey(key);
        player.displayClientMessage(Component.translatable("message.goetyarcana.dream_atlas.not_found")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.goetyarcana.dream_atlas.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
