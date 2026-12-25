package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 「活体梦渊星图」方案 C 双态总控（V3.3：自动兼容寂梦魂渊 & Dev 试炼维度）
 * - 手持态：DreamAtlasFirstPersonRenderer 原版地图风格双手/单手捧持 + 卷轴正面浮起真 3D 全息投影
 * - 展开态：Shift+右键 直接打开 DreamAtlasScreen
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAtlasClientOverlay {

    private static boolean wasHolding = false;
    private static boolean playedNearResonate = false;
    @Nullable private static BlockPos targetSanctumPos = null;
    private static int targetRotSteps = 0;
    private static boolean hasTarget = false;
    private static int clientTicks = 0;

    private DreamAtlasClientOverlay() {}

    public static void setTargetSanctum(@Nullable BlockPos pos) { setTargetSanctum(pos, 0); }

    public static void setTargetSanctum(@Nullable BlockPos pos, int rotSteps) {
        targetSanctumPos = pos == null ? null : pos.immutable();
        targetRotSteps = rotSteps;
        hasTarget = pos != null;
        playedNearResonate = false;
        DreamAtlasTerrainSampler.setFallbackAlignment(targetSanctumPos, rotSteps);
    }

    @Nullable public static BlockPos getTargetSanctum() { return targetSanctumPos; }
    public static boolean hasTarget() { return hasTarget && targetSanctumPos != null; }
    public static int getClientTicks() { return clientTicks; }

    public static void openExpandedScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen instanceof DreamAtlasScreen) return;
        isHoldingAtlas(mc.player);
        mc.setScreen(new DreamAtlasScreen());
    }

    private static void syncTargetFromStack(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("TargetX") && stack.getTag().contains("TargetZ")) {
            int tx = stack.getTag().getInt("TargetX");
            int ty = stack.getTag().contains("TargetY") ? stack.getTag().getInt("TargetY") : 62;
            int tz = stack.getTag().getInt("TargetZ");
            int rot = stack.getTag().contains("TargetRot") ? stack.getTag().getInt("TargetRot") : 0;
            if (!hasTarget || targetSanctumPos == null || targetSanctumPos.getX() != tx
                    || targetSanctumPos.getY() != ty || targetSanctumPos.getZ() != tz || targetRotSteps != rot) {
                targetSanctumPos = new BlockPos(tx, ty, tz);
                targetRotSteps = rot;
                hasTarget = true;
                playedNearResonate = false;
            }
        } else if (hasTarget) {
            setTargetSanctum(null, 0);
        }
    }

    private static boolean isHoldingAtlas(LocalPlayer player) {
        if (player.getMainHandItem().is(ModItems.DREAM_ATLAS.get())) { syncTargetFromStack(player.getMainHandItem()); return true; }
        if (player.getOffhandItem().is(ModItems.DREAM_ATLAS.get())) { syncTargetFromStack(player.getOffhandItem()); return true; }
        return false;
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide() || !(event.getEntity() instanceof LocalPlayer player)) return;
        if (!player.isShiftKeyDown() || !event.getItemStack().is(ModItems.DREAM_ATLAS.get())) return;
        syncTargetFromStack(event.getItemStack());
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        openExpandedScreen();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            wasHolding = false; setTargetSanctum(null, 0); DreamAtlasTerrainSampler.reset(); return;
        }
        if (mc.isPaused()) return;
        clientTicks++;
        boolean holding = isHoldingAtlas(player);
        boolean screenOpen = mc.screen instanceof DreamAtlasScreen;
        if (holding && !wasHolding && !screenOpen) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_OPEN.get(), 1.0F, 0.75F));
        }
        wasHolding = holding;
        boolean activeDim = DreamAtlasTerrainSampler.isAtlasActiveDimension(player.clientLevel);
        if ((holding || screenOpen) && activeDim) {
            DreamAtlasTerrainSampler.tick(mc, targetSanctumPos, targetRotSteps, true);
        }
        if (holding && hasTarget && targetSanctumPos != null && activeDim) {
            double dist = Math.hypot(player.getX() - targetSanctumPos.getX(), player.getZ() - targetSanctumPos.getZ());
            if (dist < 180.0 && !playedNearResonate) {
                playedNearResonate = true;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_RESONATE.get(), 0.96F, 0.85F));
            }
        }
    }
}
