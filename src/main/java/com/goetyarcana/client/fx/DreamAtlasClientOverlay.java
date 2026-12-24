package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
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
 * 「活体梦渊星图」方案 C 双态总控（Phase 3A V3.2）
 * - 手持态已迁移至 DreamAtlasFirstPersonRenderer：形似原版地图的双手/单手捧持 + 卷轴上方浮起真 3D 全息投影，
 *   不再在屏幕右下角重复绘制小窗 HUD
 * - 展开态：Shift+右键 直接打开全屏可鼠标旋转/缩放/分层透视的 DreamAtlasScreen（零后端强制改动）
 * - 本类负责：NBT 坐标同步、靠近圣殿共鸣音效、地形/印柱增量采样调度与展开入口
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAtlasClientOverlay {

    private static boolean wasHolding = false;
    private static boolean playedNearResonate = false;
    @Nullable
    private static BlockPos targetSanctumPos = null;
    private static int targetRotSteps = 0;
    private static boolean hasTarget = false;
    private static int clientTicks = 0;

    private DreamAtlasClientOverlay() {}

    /** 由服务端同步包或 DreamAtlasItem 写入目标圣殿坐标。 */
    public static void setTargetSanctum(@Nullable BlockPos pos) {
        setTargetSanctum(pos, 0);
    }

    public static void setTargetSanctum(@Nullable BlockPos pos, int rotSteps) {
        targetSanctumPos = pos == null ? null : pos.immutable();
        targetRotSteps = rotSteps;
        hasTarget = pos != null;
        playedNearResonate = false;
        DreamAtlasTerrainSampler.setFallbackAlignment(targetSanctumPos, rotSteps);
    }

    @Nullable
    public static BlockPos getTargetSanctum() {
        return targetSanctumPos;
    }

    public static boolean hasTarget() {
        return hasTarget && targetSanctumPos != null;
    }

    public static int getClientTicks() {
        return clientTicks;
    }

    /** 打开全屏可交互 3D 星图沙盘（也可供 DreamAtlasItem 客户端分支调用）。 */
    public static void openExpandedScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen instanceof DreamAtlasScreen) return;
        isHoldingAtlas(mc.player);
        mc.setScreen(new DreamAtlasScreen());
    }

    /** 优先从当前持握物品 NBT 同步 TargetX/Y/Z 及可选 TargetRot（零网络包开销、重登不丢）。 */
    private static void syncTargetFromStack(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("TargetX") && stack.getTag().contains("TargetZ")) {
            int tx = stack.getTag().getInt("TargetX");
            int ty = stack.getTag().contains("TargetY") ? stack.getTag().getInt("TargetY") : 64;
            int tz = stack.getTag().getInt("TargetZ");
            int rot = stack.getTag().contains("TargetRot") ? stack.getTag().getInt("TargetRot") : 0;
            if (!hasTarget || targetSanctumPos == null
                    || targetSanctumPos.getX() != tx || targetSanctumPos.getY() != ty
                    || targetSanctumPos.getZ() != tz || targetRotSteps != rot) {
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
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.is(ModItems.DREAM_ATLAS.get())) {
            syncTargetFromStack(main);
            return true;
        }
        if (off.is(ModItems.DREAM_ATLAS.get())) {
            syncTargetFromStack(off);
            return true;
        }
        return false;
    }

    /** Shift + 右键在客户端直接展开 3D 星图沙盘，无需强制修改后端物品类即可生效。 */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        if (!player.isShiftKeyDown()) return;
        if (!event.getItemStack().is(ModItems.DREAM_ATLAS.get())) return;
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
            wasHolding = false;
            setTargetSanctum(null, 0);
            DreamAtlasTerrainSampler.reset();
            return;
        }
        if (mc.isPaused()) return;
        clientTicks++;

        boolean holding = isHoldingAtlas(player);
        boolean screenOpen = mc.screen instanceof DreamAtlasScreen;
        if (holding && !wasHolding && !screenOpen) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_OPEN.get(), 1.0F, 0.75F));
        }
        wasHolding = holding;

        if ((holding || screenOpen) && player.level().dimension() == ModDimensions.DREAM_ABYSS) {
            DreamAtlasTerrainSampler.tick(mc, targetSanctumPos, targetRotSteps, true);
        }

        if (holding && hasTarget && targetSanctumPos != null
                && player.level().dimension() == ModDimensions.DREAM_ABYSS) {
            double dist = Math.hypot(player.getX() - targetSanctumPos.getX(),
                    player.getZ() - targetSanctumPos.getZ());
            if (dist < 180.0 && !playedNearResonate) {
                playedNearResonate = true;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_RESONATE.get(), 0.96F, 0.85F));
            }
        }
    }
}
