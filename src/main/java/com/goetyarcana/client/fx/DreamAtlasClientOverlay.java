package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 「活体梦渊星图」纯原生客户端展开层（Phase 3A）
 * - 主/副手持有 goetyarcana:dream_atlas 时在屏幕右下角平滑展开 160x160 活体星图（绝不遮准星）
 * - 远距：流动梦雾 + 脉动苍月信标；中距：星轨虚线 + 轮廓初显；近距：圣殿完整星绘蓝图绽放
 * - dream_glitch 联动：叠加猩红污染层 + 星标乱跳 + 血字低语
 * - 严格零 Mixin / 零 Shader / 零 disableBlend / 零 RenderType.eyes
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAtlasClientOverlay {

    private static final ResourceLocation TEX_BG =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_bg.png");
    private static final ResourceLocation TEX_BLUEPRINT =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_blueprint.png");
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
    private static boolean hasTarget = false;
    private static int clientTicks = 0;

    private DreamAtlasClientOverlay() {}

    /** 由服务端同步包或 DreamAtlasItem 右键定位回调写入目标圣殿中心坐标。 */
    public static void setTargetSanctum(@Nullable BlockPos pos) {
        targetSanctumPos = pos == null ? null : pos.immutable();
        hasTarget = pos != null;
        playedNearResonate = false;
    }

    public static boolean hasTarget() {
        return hasTarget && targetSanctumPos != null;
    }

    /** 优先从当前持握物品 NBT 读取目标圣殿坐标（零网络包开销、重登不丢）；也保留外部写入入口。 */
    private static void syncTargetFromStack(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("TargetX") && stack.getTag().contains("TargetZ")) {
            int tx = stack.getTag().getInt("TargetX");
            int ty = stack.getTag().contains("TargetY") ? stack.getTag().getInt("TargetY") : 63;
            int tz = stack.getTag().getInt("TargetZ");
            if (!hasTarget || targetSanctumPos == null
                    || targetSanctumPos.getX() != tx || targetSanctumPos.getY() != ty || targetSanctumPos.getZ() != tz) {
                targetSanctumPos = new BlockPos(tx, ty, tz);
                hasTarget = true;
                playedNearResonate = false;
            }
        } else if (hasTarget) {
            setTargetSanctum(null);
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

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            openProgress = 0;
            wasHolding = false;
            setTargetSanctum(null);
            return;
        }
        if (mc.isPaused()) return;
        clientTicks++;

        boolean holding = isHoldingAtlas(player);
        if (holding && !wasHolding) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_OPEN.get(), 1.0F, 0.75F));
        }
        wasHolding = holding;

        float target = holding ? 1.0F : 0.0F;
        openProgress = Mth.lerp(holding ? 0.16F : 0.20F, openProgress, target);
        if (!holding && openProgress < 0.01F) {
            openProgress = 0.0F;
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
        int size = 152;
        int x = sw - size - 14;
        int slideOffset = (int) ((1.0F - openProgress) * (size + 28));
        int y = sh - size - 22 + slideOffset;
        int cx = x + size / 2;
        int cy = y + size / 2;

        float time = clientTicks + event.getPartialTick();
        boolean inAbyss = player.level().dimension() == ModDimensions.DREAM_ABYSS;
        boolean glitch = player.hasEffect(ModEffects.DREAM_GLITCH.get());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1) 底图
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.95F * openProgress);
        g.blit(TEX_BG, x, y, size, size, 0, 0, 256, 256, 256, 256);

        double dist = -1.0;
        float relAngleRad = 0.0F;
        if (inAbyss && hasTarget && targetSanctumPos != null) {
            double dx = targetSanctumPos.getX() + 0.5 - player.getX();
            double dz = targetSanctumPos.getZ() + 0.5 - player.getZ();
            dist = Math.hypot(dx, dz);
            float worldYaw = (float) Math.atan2(dz, dx) - (float) (Math.PI * 0.5);
            float playerYaw = player.getYRot() * Mth.DEG_TO_RAD;
            relAngleRad = worldYaw - playerYaw;
        }

        // 2) 蓝图随距离逐层显形
        float bpAlpha;
        float mistAlpha;
        if (!inAbyss) {
            bpAlpha = 0.14F;
            mistAlpha = 0.88F;
        } else if (dist < 0) {
            bpAlpha = 0.25F;
            mistAlpha = 0.72F;
        } else if (dist > 1000.0) {
            bpAlpha = 0.22F;
            mistAlpha = 0.82F;
        } else if (dist > 450.0) {
            float f = (float) ((1000.0 - dist) / 550.0);
            bpAlpha = Mth.lerp(f, 0.26F, 0.62F);
            mistAlpha = Mth.lerp(f, 0.78F, 0.42F);
        } else if (dist > 160.0) {
            float f = (float) ((450.0 - dist) / 290.0);
            bpAlpha = Mth.lerp(f, 0.62F, 0.96F);
            mistAlpha = Mth.lerp(f, 0.42F, 0.16F);
        } else {
            bpAlpha = 1.0F;
            mistAlpha = 0.08F;
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, bpAlpha * openProgress);
        g.blit(TEX_BLUEPRINT, x, y, size, size, 0, 0, 256, 256, 256, 256);

        // 3) 流动梦雾双层视差滚动
        int u1 = (int) (time * 0.35F) & 255;
        int v1 = (int) (time * 0.18F) & 255;
        RenderSystem.setShaderColor(0.95F, 0.88F, 1.0F, mistAlpha * 0.65F * openProgress);
        g.blit(TEX_MIST, x + 6, y + 6, size - 12, size - 12, u1, v1, 256, 256, 256, 256);

        // 4) 方向星轨 + 脉动苍月星标
        if (inAbyss && dist >= 0) {
            float jitterX = glitch ? Mth.sin(time * 1.9F) * 6.0F : 0.0F;
            float jitterY = glitch ? Mth.cos(time * 2.3F) * 6.0F : 0.0F;
            float beaconR = (float) Mth.clamp(dist / 22.0, 12.0, 56.0);
            float bx = cx + Mth.sin(relAngleRad) * beaconR + jitterX;
            float by = cy - Mth.cos(relAngleRad) * beaconR + jitterY;

            // 星轨虚线点
            for (int i = 1; i <= 6; i++) {
                float t = i / 7.0F;
                int px = Math.round(Mth.lerp(t, cx, bx));
                int py = Math.round(Mth.lerp(t, cy, by));
                int dotCol = glitch ? 0xCCF02A3A : 0xB89EF4FF;
                g.fill(px - 1, py - 1, px + 1, py + 1, dotCol);
            }

            // 脉冲苍月星标
            int pulse = (int) (3 + 1.5F * Mth.sin(time * 0.18F));
            int ringCol = glitch ? 0xEEFF3242 : 0xE8B4F8FF;
            g.fill(Math.round(bx) - pulse, Math.round(by) - pulse,
                    Math.round(bx) + pulse, Math.round(by) + pulse, ringCol);
            g.fill(Math.round(bx) - 1, Math.round(by) - 1,
                    Math.round(bx) + 2, Math.round(by) + 2, 0xFFFFFFFF);
        }

        // 玩家中心指向箭头（小三角形/十字）
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(0));
        g.fill(-2, -2, 2, 2, 0xFFFFEA9E);
        g.pose().popPose();

        // 5) 凝视者 dream_glitch 污染联动
        if (glitch) {
            float ga = (0.68F + 0.25F * Mth.sin(time * 0.7F)) * openProgress;
            RenderSystem.setShaderColor(1.0F, 0.9F, 0.9F, ga);
            g.blit(TEX_GLITCH, x, y, size, size, 0, 0, 256, 256, 256, 256);
            String whisper = I18n.get(UI + "whisper." + ((clientTicks / 55) % 4));
            int tw = mc.font.width(whisper);
            int tx = cx - tw / 2 + Math.round(Mth.sin(time * 2.1F) * 2.0F);
            int ty = cy - 4 + Math.round(Mth.cos(time * 1.6F) * 2.0F);
            g.drawString(mc.font, whisper, tx, ty, 0xFFFF3040, false);
        }

        // 6) 底部简洁距离/状态字
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, openProgress);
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
