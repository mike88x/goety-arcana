package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 「活体梦渊星图」方案 C 双态总控（Phase 3A V3.1）
 * - 手持态：右下角展开 172x172 暗星盘视口，实时渲染随视角旋转的 3D 星轨全息沙盘
 *   * 远距：真实周边 3D 地形/浮岛扫描 + 苍月星轨拱形光束
 *   * 近距（<=150m 或已对齐神殿）：自动无缝切换为 V3 神殿 10 模块完整 3D 全息模型
 * - 展开态：Shift+右键 直接打开全屏可鼠标旋转/缩放/分层透视的 DreamAtlasScreen（零后端强制改动）
 * - 凝视者 dream_glitch 联动：猩红坍缩 + 3D 线框巨眼 + 血字低语
 * - 严格零 Mixin / 零自定义 Shader / 零关混色 / 零自发光渲染层
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAtlasClientOverlay {

    private static final ResourceLocation TEX_BG =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_bg.png");
    private static final ResourceLocation TEX_MIST =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_mist.png");
    private static final ResourceLocation TEX_GLITCH =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_glitch.png");

    private static final String UI = "gui.goetyarcana.dream_atlas.";

    private static float openProgress = 0.0F;
    private static boolean wasHolding = false;
    private static boolean playedNearResonate = false;
    @Nullable
    private static BlockPos targetSanctumPos = null;
    private static int targetRotSteps = 0;
    private static boolean hasTarget = false;
    private static int clientTicks = 0;

    private static final DreamAtlasHoloRenderer.CameraState miniCam =
            new DreamAtlasHoloRenderer.CameraState(-32.0F, 36.0F, 1.0F);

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
                setTargetSanctum(new BlockPos(tx, ty, tz), rot);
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
            openProgress = 0;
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

        float target = holding ? 1.0F : 0.0F;
        openProgress = Mth.lerp(holding ? 0.16F : 0.20F, openProgress, target);
        if (!holding && openProgress < 0.01F) {
            openProgress = 0.0F;
        }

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

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (openProgress <= 0.02F) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || mc.screen != null) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int size = 172;
        int x = sw - size - 14;
        int slideOffset = (int) ((1.0F - openProgress) * (size + 30));
        int y = sh - size - 20 + slideOffset;
        int cx = x + size / 2;

        float time = clientTicks + event.getPartialTick();
        boolean inAbyss = player.level().dimension() == ModDimensions.DREAM_ABYSS;
        boolean glitch = player.hasEffect(ModEffects.DREAM_GLITCH.get());

        double dist = -1.0;
        if (inAbyss && hasTarget && targetSanctumPos != null) {
            dist = Math.hypot(player.getX() - targetSanctumPos.getX(), player.getZ() - targetSanctumPos.getZ());
        }
        boolean showSanctum = inAbyss && (DreamAtlasTerrainSampler.hasAlignedSanctum() || (dist >= 0 && dist <= 150.0));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1) 暗星盘底座贴图
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.90F * openProgress);
        g.blit(TEX_BG, x, y, size, size, 0, 0, 256, 256, 256, 256);

        // 2) 底层微弱梦雾视差滚动
        int u1 = (int) (time * 0.30F) & 255;
        int v1 = (int) (time * 0.16F) & 255;
        float mistAlpha = showSanctum ? 0.14F : (inAbyss ? 0.24F : 0.42F);
        RenderSystem.setShaderColor(0.92F, 0.86F, 1.0F, mistAlpha * openProgress);
        g.blit(TEX_MIST, x + 8, y + 8, size - 16, size - 16, u1, v1, 256, 256, 256, 256);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 3) 随玩家朝向实时旋转的 3D 全息沙盘
        miniCam.yawDeg = showSanctum ? (-player.getYRot() * 0.25F + time * 0.35F) : -player.getYRot();
        miniCam.pitchDeg = showSanctum ? 33.0F : 38.0F;
        miniCam.zoom = showSanctum ? 1.06F : 1.0F;

        int vx = x + 10;
        int vy = y + 10;
        int vw = size - 20;
        int vh = size - 36;
        if (showSanctum) {
            double[] localPos = null;
            if (DreamAtlasTerrainSampler.hasAlignedSanctum() && DreamAtlasTerrainSampler.getAlignedOrigin() != null) {
                localPos = DreamAtlasTerrainSampler.worldToSanctumLocalD(
                        player.getX(), player.getY(), player.getZ(),
                        DreamAtlasTerrainSampler.getAlignedOrigin(),
                        DreamAtlasTerrainSampler.getAlignedRotation()
                );
            }
            DreamAtlasHoloRenderer.renderSanctumMode(
                    g, vx, vy, vw, vh, miniCam, time, openProgress, 0, -1, glitch, localPos);
        } else {
            DreamAtlasHoloRenderer.renderTerrainMode(
                    g, vx, vy, vw, vh, miniCam, time, openProgress, glitch,
                    player.getX(), player.getY(), player.getZ(), player.getYRot(), targetSanctumPos, inAbyss);
        }

        // 4) 凝视者失真边缘 + 血字低语
        if (glitch) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 0.9F, 0.9F, (0.48F + 0.18F * Mth.sin(time * 0.7F)) * openProgress);
            g.blit(TEX_GLITCH, x, y, size, size, 0, 0, 256, 256, 256, 256);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            String whisper = I18n.get(UI + "whisper." + ((clientTicks / 55) % 4));
            int tw = mc.font.width(whisper);
            int tx = cx - tw / 2 + Math.round(Mth.sin(time * 2.1F) * 2.0F);
            int ty = y + size / 2 - 4 + Math.round(Mth.cos(time * 1.6F) * 2.0F);
            g.drawString(mc.font, whisper, tx, ty, 0xFFFF3040, false);
        }

        // 5) 顶部微小展开提示 + 底部距离/状态字
        String expandHint = I18n.get(UI + "expand_hint");
        int ew = mc.font.width(expandHint);
        g.pose().pushPose();
        g.pose().translate(cx, y + 6, 0);
        g.pose().scale(0.75F, 0.75F, 1.0F);
        g.drawString(mc.font, expandHint, -ew / 2, 0, glitch ? 0xFFFF7080 : 0xFFAEEBFF, false);
        g.pose().popPose();

        String label;
        int labelCol = glitch ? 0xFFFF5060 : 0xFFD8EEFF;
        if (!inAbyss) {
            label = "§7" + I18n.get(UI + "asleep");
        } else if (dist < 0) {
            label = I18n.get(UI + "locate");
        } else if (dist < 75.0) {
            label = "§d" + I18n.get(UI + "near", Math.round(dist));
        } else {
            label = I18n.get(UI + "distance", Math.round(dist));
        }
        int lw = mc.font.width(label);
        g.drawString(mc.font, label, cx - lw / 2, y + size - 15, labelCol, true);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
