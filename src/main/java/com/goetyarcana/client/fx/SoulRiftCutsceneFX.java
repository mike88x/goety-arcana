package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.SoulRiftKeystoneBlock;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 魂渊锁眼核心激活过场（90t = 4.5s）+ 梦核雾幕穿梭转场（30t = 1.5s）+ 常驻 3D 悬空裂隙渲染器。
 *
 * <p>纯原生 Forge 实现（零 Mixin、零第三方依赖、零 {@code ADDITIVE_TRANSPARENCY}、零 {@code RenderType.eyes}）：
 * <ul>
 *   <li>公开钩子 {@link #triggerActivationCutscene(BlockPos)} 供网络包调用，播放电影黑边/聚焦推镜/界钥光柱/裂隙撕开与大字标题；</li>
 *   <li>公开钩子 {@link #triggerTransitFade(boolean)} 用于后续快速穿梭 1.5s 梦核冷雾失重转场；</li>
 *   <li>公开钩子 {@link #showNoFlyWarning(int)} 预留给 Phase 3 最终圣殿禁飞结界顶部提示；</li>
 *   <li>客户端每 10t 扫描周围 20 格发现新激活 {@link SoulRiftKeystoneBlock}，并对已记录核心在 96 格内保持常驻复核渲染（含主世界圣所与寂梦魂渊归返台）。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class SoulRiftCutsceneFX {

    private static final ResourceLocation VORTEX_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/soul_rift_vortex.png");
    private static final ResourceLocation RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/soul_rift_ring.png");

    private static final int CUTSCENE_DURATION = 90;
    private static final int TRANSIT_DURATION = 30;
    private static final int SCAN_INTERVAL = 10;
    private static final int SCAN_RADIUS = 20;
    private static final int RENDER_RADIUS_SQ = 96 * 96;

    private static final List<BlockPos> ACTIVE_KEYSTONES = new ArrayList<>();
    private static ResourceLocation lastDimId = null;
    private static int scanTimer = 0;
    private static long clientTick = 0L;

    // 首次开锁过场状态
    private static int cutsceneTicks = 0;
    private static BlockPos cutscenePos = null;

    // 快速穿梭梦核雾幕状态
    private static int transitTicks = 0;
    private static boolean transitEnteringDream = true;

    // 预留 Phase 3 禁飞结界提示计时
    private static int noFlyWarnTicks = 0;

    private SoulRiftCutsceneFX() {
    }

    /** 触发 90t（4.5 秒）首次开锁电影级过场动画。 */
    public static void triggerActivationCutscene(BlockPos keystonePos) {
        cutscenePos = keystonePos.immutable();
        cutsceneTicks = CUTSCENE_DURATION;
        if (!ACTIVE_KEYSTONES.contains(cutscenePos)) {
            ACTIVE_KEYSTONES.add(cutscenePos);
        }
    }

    /** 触发 30t（1.5 秒）梦核冷青紫失重雾幕转场。 */
    public static void triggerTransitFade(boolean enteringDreamAbyss) {
        transitEnteringDream = enteringDreamAbyss;
        transitTicks = TRANSIT_DURATION;
    }

    /** 预留：Phase 3 最终地禁飞结界顶部淡紫提示条。 */
    public static void showNoFlyWarning(int ticks) {
        noFlyWarnTicks = Math.max(noFlyWarnTicks, ticks);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_KEYSTONES.clear();
        lastDimId = null;
        cutscenePos = null;
        cutsceneTicks = 0;
        transitTicks = 0;
        noFlyWarnTicks = 0;
        scanTimer = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        clientTick++;
        if (cutsceneTicks > 0) {
            cutsceneTicks--;
            if (cutsceneTicks == 0) {
                cutscenePos = null;
            }
        }
        if (transitTicks > 0) {
            transitTicks--;
        }
        if (noFlyWarnTicks > 0) {
            noFlyWarnTicks--;
        }

        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) {
            ACTIVE_KEYSTONES.clear();
            lastDimId = null;
            return;
        }
        ResourceLocation dimId = level.dimension().location();
        if (!dimId.equals(lastDimId)) {
            ACTIVE_KEYSTONES.clear();
            lastDimId = dimId;
            scanTimer = SCAN_INTERVAL;
        }
        if (++scanTimer >= SCAN_INTERVAL) {
            scanTimer = 0;
            rescanKeystones(level, mc.player.blockPosition());
        }
    }

    private static boolean isLitKeystone(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof SoulRiftKeystoneBlock
                && state.hasProperty(SoulRiftKeystoneBlock.LIT)
                && state.getValue(SoulRiftKeystoneBlock.LIT);
    }

    private static void rescanKeystones(Level level, BlockPos center) {
        // 1) 已知核心在 96 格且区块已加载时保留（远程归航信标），否则剔除
        ACTIVE_KEYSTONES.removeIf(p -> p.distSqr(center) > RENDER_RADIUS_SQ || !isLitKeystone(level, p));
        // 2) 扫描周围 20 格发现新激活的核心并去重加入
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - 12);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 12);
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                if (dx * dx + dz * dz > SCAN_RADIUS * SCAN_RADIUS) {
                    continue;
                }
                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                for (int y = minY; y <= maxY; y++) {
                    cursor.set(x, y, z);
                    if (isLitKeystone(level, cursor) && !ACTIVE_KEYSTONES.contains(cursor)) {
                        ACTIVE_KEYSTONES.add(cursor.immutable());
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        if (cutsceneTicks <= 0) {
            return;
        }
        float elapsed = CUTSCENE_DURATION - cutsceneTicks;
        // 前段温和拉近聚焦核心，35t 裂隙撕开瞬间轻弹回落
        float zoom = elapsed < 35.0F
                ? Mth.sin((elapsed / 35.0F) * Mth.HALF_PI) * 0.14F
                : Math.max(0.0F, 1.0F - (elapsed - 35.0F) / 38.0F) * 0.14F;
        event.setNewFovModifier(event.getNewFovModifier() * (1.0F - zoom));
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (cutsceneTicks <= 0 || cutscenePos == null) {
            return;
        }
        float elapsed = CUTSCENE_DURATION - cutsceneTicks + (float) event.getPartialTick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        // 35~55t 裂隙爆发低频轻震
        if (elapsed >= 35.0F && elapsed <= 55.0F) {
            float fade = 1.0F - (elapsed - 35.0F) / 20.0F;
            float amp = 0.72F * fade;
            event.setYaw(event.getYaw() + Mth.sin(elapsed * 4.9F) * amp);
            event.setPitch(event.getPitch() + Mth.cos(elapsed * 5.7F) * amp * 0.75F);
        }
        // 前 68t 柔和牵引视角朝向核心上方 2.2 格
        if (elapsed < 68.0F) {
            Vec3 eye = mc.player.getEyePosition((float) event.getPartialTick());
            Vec3 tgt = new Vec3(cutscenePos.getX() + 0.5D, cutscenePos.getY() + 2.2D, cutscenePos.getZ() + 0.5D);
            Vec3 d = tgt.subtract(eye);
            double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
            float wantYaw = (float) (Mth.atan2(d.z, d.x) * (180.0D / Math.PI)) - 90.0F;
            float wantPitch = (float) (-(Mth.atan2(d.y, horiz) * (180.0D / Math.PI)));
            float weight = elapsed < 16.0F
                    ? elapsed / 16.0F
                    : (elapsed > 52.0F ? Math.max(0.0F, 1.0F - (elapsed - 52.0F) / 16.0F) : 1.0F);
            weight *= 0.48F;
            float yawDiff = Mth.wrapDegrees(wantYaw - event.getYaw());
            event.setYaw(event.getYaw() + yawDiff * weight);
            event.setPitch(Mth.lerp(weight, event.getPitch(), wantPitch));
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (ACTIVE_KEYSTONES.isEmpty() && cutscenePos == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        float time = clientTick + event.getPartialTick();

        for (BlockPos pos : ACTIVE_KEYSTONES) {
            boolean isCutsceneTarget = cutsceneTicks > 0 && cutscenePos != null && cutscenePos.equals(pos);
            float scale = 1.0F;
            float beamAlpha = 0.24F;
            if (isCutsceneTarget) {
                float elapsed = CUTSCENE_DURATION - cutsceneTicks + event.getPartialTick();
                if (elapsed < 35.0F) {
                    // 0~35t: 界钥光柱聚拢，裂隙尚未撕开
                    scale = 0.08F + 0.12F * (elapsed / 35.0F);
                    beamAlpha = 0.35F + 0.55F * (elapsed / 35.0F);
                } else {
                    // 35~72t: 裂隙自 0.2 猛然撕开并缓回 1.0
                    float t = Mth.clamp((elapsed - 35.0F) / 26.0F, 0.0F, 1.0F);
                    float overshoot = Mth.sin(t * Mth.PI) * 0.22F;
                    scale = Mth.lerp(t, 0.20F, 1.0F) + overshoot;
                    beamAlpha = Mth.lerp(t, 0.92F, 0.26F);
                }
            }
            renderFloatingRift(pose, buffers, cam, pos, time, scale, beamAlpha);
        }

        buffers.endBatch(RiftRenderType.worldBeam());
        buffers.endBatch(RiftRenderType.worldTexTranslucent(VORTEX_TEX));
        buffers.endBatch(RiftRenderType.worldTexGlow(VORTEX_TEX));
        buffers.endBatch(RiftRenderType.worldTexGlow(RING_TEX));
    }

    private static void renderFloatingRift(PoseStack pose, MultiBufferSource buffers, Vec3 cam,
                                           BlockPos pos, float time, float scale, float beamAlpha) {
        double cx = pos.getX() + 0.5D - cam.x;
        double cy = pos.getY() + 2.35D + Mth.sin(time * 0.06F) * 0.08F - cam.y;
        double cz = pos.getZ() + 0.5D - cam.z;

        // 1) 核心顶部细光柱连向裂隙底部
        pose.pushPose();
        pose.translate(cx, pos.getY() + 0.85D - cam.y, cz);
        drawEnergyBeam(pose, buffers.getBuffer(RiftRenderType.worldBeam()), beamAlpha, 0.16F * scale, 1.65F);
        pose.popPose();

        // 2) 非方框 3D 菱形裂隙核心 + 双层反向旋转符文星环（始终面朝相机水平方向）
        pose.pushPose();
        pose.translate(cx, cy, cz);
        float playerYaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        pose.mulPose(Axis.YP.rotationDegrees(-playerYaw));

        // 外环（慢顺时针）
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(time * 0.95F));
        drawTexturedQuad(buffers.getBuffer(RiftRenderType.worldTexGlow(RING_TEX)),
                pose.last().pose(), 1.48F * scale, 1.48F * scale, -0.02F, 210, 232, 255, 210);
        pose.popPose();

        // 内环（反方向）
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(-time * 1.45F));
        drawTexturedQuad(buffers.getBuffer(RiftRenderType.worldTexGlow(RING_TEX)),
                pose.last().pose(), 1.12F * scale, 1.12F * scale, -0.01F, 195, 165, 255, 185);
        pose.popPose();

        // 中心狭长菱形星渊裂口（半透明主体 + 轻量发光锋芒）
        float breathe = 0.96F + 0.05F * Mth.sin(time * 0.09F);
        drawTexturedQuad(buffers.getBuffer(RiftRenderType.worldTexTranslucent(VORTEX_TEX)),
                pose.last().pose(), 0.95F * scale * breathe, 1.42F * scale * breathe, 0.0F, 255, 255, 255, 245);
        drawTexturedQuad(buffers.getBuffer(RiftRenderType.worldTexGlow(VORTEX_TEX)),
                pose.last().pose(), 1.06F * scale * breathe, 1.54F * scale * breathe, 0.01F, 160, 242, 255, 140);

        pose.popPose();
    }

    private static void drawEnergyBeam(PoseStack pose, VertexConsumer vc, float alpha, float halfW, float height) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        Matrix4f mat = pose.last().pose();
        for (int face = 0; face < 2; face++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(face * 90.0F));
            Matrix4f m = pose.last().pose();
            vc.vertex(m, -halfW, 0.0F, 0.0F).color(104, 224, 242, a).endVertex();
            vc.vertex(m, halfW, 0.0F, 0.0F).color(104, 224, 242, a).endVertex();
            vc.vertex(m, halfW * 0.45F, height, 0.0F).color(168, 134, 232, 0).endVertex();
            vc.vertex(m, -halfW * 0.45F, height, 0.0F).color(168, 134, 232, 0).endVertex();
            pose.popPose();
        }
        // 避免 unused 变量警告
        if (mat == null) {
            throw new IllegalStateException();
        }
    }

    private static void drawTexturedQuad(VertexConsumer vc, Matrix4f mat, float halfW, float halfH, float z,
                                         int r, int g, int b, int a) {
        vc.vertex(mat, -halfW, -halfH, z).color(r, g, b, a).uv(0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfW, -halfH, z).color(r, g, b, a).uv(1.0F, 1.0F).endVertex();
        vc.vertex(mat, halfW, halfH, z).color(r, g, b, a).uv(1.0F, 0.0F).endVertex();
        vc.vertex(mat, -halfW, halfH, z).color(r, g, b, a).uv(0.0F, 0.0F).endVertex();
    }

    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class OverlayRegister {
        private OverlayRegister() {
        }

        @SubscribeEvent
        public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
            IGuiOverlay overlay = SoulRiftCutsceneFX::renderOverlay;
            event.registerAboveAll("soul_rift_cutscene", overlay);
        }
    }

    private static void renderOverlay(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        // 1) 90t 首次开锁宽银幕黑边与大字标题
        if (cutsceneTicks > 0) {
            float elapsed = CUTSCENE_DURATION - cutsceneTicks + partialTick;
            float barT;
            if (elapsed < 12.0F) {
                barT = elapsed / 12.0F;
            } else if (elapsed > 72.0F) {
                barT = Math.max(0.0F, 1.0F - (elapsed - 72.0F) / 18.0F);
            } else {
                barT = 1.0F;
            }
            int barH = (int) (height * 0.13F * barT);
            int barCol = ((int) (barT * 235.0F) << 24) | 0x090A16;
            graphics.fill(0, 0, width, barH, barCol);
            graphics.fill(0, height - barH, width, height, barCol);

            // 35~46t 裂隙撕开轻柔冷白青闪光
            if (elapsed >= 34.0F && elapsed <= 46.0F) {
                float flash = Mth.sin(((elapsed - 34.0F) / 12.0F) * Mth.PI) * 0.42F;
                int flashCol = ((int) (flash * 255.0F) << 24) | 0x9EF0FA;
                graphics.fill(0, 0, width, height, flashCol);
            }

            // 52~90t 大字标题「寂梦启扉」淡入淡出
            if (elapsed >= 52.0F) {
                float tt = (elapsed - 52.0F) / 38.0F;
                float textAlpha = tt < 0.25F ? tt / 0.25F : (tt > 0.72F ? (1.0F - tt) / 0.28F : 1.0F);
                int a = Mth.clamp((int) (textAlpha * 255.0F), 4, 255);
                Component title = Component.translatable("hud.goetyarcana.dream_abyss.open_title");
                Component sub = Component.translatable("hud.goetyarcana.dream_abyss.open_subtitle");

                graphics.pose().pushPose();
                graphics.pose().translate(width * 0.5F, height * 0.34F, 0.0F);
                graphics.pose().scale(1.85F, 1.85F, 1.0F);
                int tw = font.width(title);
                graphics.drawString(font, title, -tw / 2, 0, (a << 24) | 0xE2FAFF, true);
                graphics.pose().popPose();

                int sw = font.width(sub);
                int subA = Mth.clamp((int) (textAlpha * 210.0F), 4, 255);
                graphics.drawString(font, sub, (width - sw) / 2, (int) (height * 0.34F) + 26, (subA << 24) | 0xC2B2EE, true);
            }
        }

        // 2) 30t 梦核雾幕穿梭转场
        if (transitTicks > 0) {
            float p = 1.0F - (transitTicks - partialTick) / (float) TRANSIT_DURATION;
            float fade = Mth.sin(Mth.clamp(p, 0.0F, 1.0F) * Mth.PI);
            int bgRgb = transitEnteringDream ? 0x262848 : 0x162436;
            int bgA = Mth.clamp((int) (fade * 228.0F), 0, 255);
            graphics.fill(0, 0, width, height, (bgA << 24) | bgRgb);

            if (transitEnteringDream && fade > 0.25F) {
                int ta = Mth.clamp((int) (fade * 245.0F), 4, 255);
                int lineA = Mth.clamp((int) (fade * 145.0F), 0, 145);
                Component label = Component.translatable("dimension.goetyarcana.dream_abyss");
                int lineHalf = Math.min(110, (int) (font.width(label) * 1.4F));
                int midX = width / 2;
                int midY = (int) (height * 0.46F);
                graphics.fill(midX - lineHalf, midY - 8, midX + lineHalf, midY - 7, (lineA << 24) | 0x8ACFE8);
                graphics.fill(midX - lineHalf, midY + 23, midX + lineHalf, midY + 24, (lineA << 24) | 0x9F8CE8);
                graphics.pose().pushPose();
                graphics.pose().translate(width * 0.5F, midY, 0.0F);
                graphics.pose().scale(2.0F, 2.0F, 1.0F);
                graphics.drawString(font, label, -font.width(label) / 2, 0, (ta << 24) | 0xD8F6FF, true);
                graphics.pose().popPose();
            }
        }

        // 3) Phase 3 预留：最终地禁飞结界顶部淡紫提示
        if (noFlyWarnTicks > 0) {
            int wa = Mth.clamp(Math.min(220, noFlyWarnTicks * 12), 4, 220);
            Component warn = Component.translatable("hud.goetyarcana.dream_abyss.no_fly");
            graphics.drawString(font, warn, (width - font.width(warn)) / 2, 18, (wa << 24) | 0xD6B4F4, true);
        }
    }

    private static final class RiftRenderType extends RenderType {
        private static final Map<ResourceLocation, RenderType> TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new ConcurrentHashMap<>();

        private static final RenderType BEAM = RenderType.create(
                "goetyarcana_soul_rift_beam",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private RiftRenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                               boolean crumble, boolean sort, Runnable on, Runnable off) {
            super(name, fmt, mode, buf, crumble, sort, on, off);
        }

        private static RenderType worldBeam() {
            return BEAM;
        }

        private static RenderType worldTexTranslucent(ResourceLocation tex) {
            return TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_soul_rift_trans_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType worldTexGlow(ResourceLocation tex) {
            return GLOW_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_soul_rift_glow_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }
}
