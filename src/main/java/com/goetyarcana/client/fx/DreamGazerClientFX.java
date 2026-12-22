package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 徊梦凝视者（dream_gazer）V3 客户端模拟恐怖引擎（零 Mixin / 零 Shader / 零镜头摇晃 / 零第三方库）。
 *
 * <ol>
 *   <li>环境方块腐化：纯客户端将周围实心方块闪烁覆盖为紫黑错误方块（不改真实存档）；</li>
 *   <li>附近生物腐化：间歇将 18 格内生物替换为行走的紫黑错误方块柱 + 悬浮碎块；</li>
 *   <li>上世纪恐怖文字：中文走 1-bit 低清宋体图集（隔行 CRT 切碎 + 色差重影），英文纵向拉长粗糙渲染；</li>
 *   <li>强制掰头/锁视：锁定期中度拉扯视角（可反抗），跳杀瞬间 100% 锁视对准裂瞳 0.35s；</li>
 *   <li>Debuff 零硬依赖检测：通过 ForgeRegistries 懒加载查询 {@code goetyarcana:dream_glitch}。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DreamGazerClientFX {

    private static final ResourceLocation RETRO_ZH_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_gazer_retro_zh.png");
    private static final ResourceLocation GLITCH_BLOCK_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/misc/dream_glitch_block.png");
    private static final ResourceLocation DREAM_GLITCH_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_glitch");

    private static MobEffect cachedGlitchEffect;
    private static boolean effectLookedUp = false;

    private static float targetIntensity = 0.0F;
    private static float glitchIntensity = 0.0F;
    private static int holdTicks = 0;
    private static int burstTicks = 0;
    private static int tickCounter = 0;
    private static int textRow = -1;
    private static int textHoldTicks = 0;
    private static int currentStage = 0;

    // 强制拉扯视角 / 跳杀硬锁视
    private static BlockPos pullTargetPos = null;
    private static int pullTicksLeft = 0;
    private static boolean pullHardLock = false;

    // 纯客户端临时腐化方块表（BlockPos -> 剩余存活 tick）
    private static final Map<BlockPos, Integer> CORRUPTED_BLOCKS = new HashMap<>();

    private DreamGazerClientFX() {
    }

    /** 兼容旧调用：等价于 {@code onStareStage(intensity, 0, false)}。 */
    public static void onStarePulse(float intensity) {
        onStareStage(intensity, 0, false);
    }

    /** 兼容 v2.1 调用：等价于 {@code onStareStage(intensity, burst ? 1 : 0, burst)}。 */
    public static void onStareGlitch(float intensity, boolean burst) {
        onStareStage(intensity, burst ? 1 : 0, burst);
    }

    /**
     * 服务端驱动视觉崩坏阶段。
     *
     * @param intensity 强度（0.15..1.0）
     * @param stage     0=锁定追问(行0..3), 1=跳杀爆发(行4..6), 2=Debuff/残留低语(行7..8)
     *                  3=静默渗透，强度为零时清空演出
     * @param burst     是否为贴脸跳杀瞬间
     */
    public static void onStareStage(float intensity, int stage, boolean burst) {
        if (stage == 3 && intensity <= 0) {
            clearHaunt();
            return;
        }
        float clamped = Mth.clamp(intensity, 0.15F, 1.0F);
        targetIntensity = Math.max(targetIntensity, clamped);
        glitchIntensity = Math.max(glitchIntensity, clamped * 0.85F);
        holdTicks = burst ? 26 : (stage == 3 ? 38 : 28);
        currentStage = Mth.clamp(stage, 0, 3);

        if (burst) {
            burstTicks = 22;
            textRow = 4 + Math.floorMod(tickCounter, 3); // 4..6: 找到你了 / 【勿视】 / 它在身后
            textHoldTicks = 36;
        } else if (currentStage == 3) {
            textHoldTicks = 0;
        } else if (textHoldTicks <= 4) {
            textRow = pickRowForStage(currentStage);
            textHoldTicks = currentStage == 0 ? 42 : 34;
        }
    }

    /**
     * 服务端触发强行拉扯视角或跳杀锁视。
     *
     * @param targetPos 目标凝视者位置
     * @param hardLock  true=跳杀 0.35s 强制定格对准裂瞳；false=锁定期可反抗拉扯
     */
    public static void onPullView(BlockPos targetPos, boolean hardLock) {
        pullTargetPos = targetPos;
        pullHardLock = hardLock;
        pullTicksLeft = hardLock ? 7 : 6;
    }

    private static void clearHaunt() {
        pullTargetPos = null;
        pullHardLock = false;
        pullTicksLeft = burstTicks = textHoldTicks = holdTicks = 0;
        targetIntensity = glitchIntensity = 0;
        currentStage = 0;
        textRow = -1;
        CORRUPTED_BLOCKS.clear();
    }

    private static int pickRowForStage(int stage) {
        if (stage == 1) {
            return 4 + Math.floorMod(tickCounter, 3);
        }
        if (stage == 2) {
            return 7 + Math.floorMod(tickCounter, 2);
        }
        return Math.floorMod(textRow + 1, 4); // 0..3 轮播追问
    }

    private static boolean hasDreamGlitchDebuff(Player player) {
        if (player == null) {
            return false;
        }
        if (!effectLookedUp && tickCounter % 40 == 0) {
            MobEffect found = ForgeRegistries.MOB_EFFECTS.getValue(DREAM_GLITCH_ID);
            if (found != null) {
                cachedGlitchEffect = found;
                effectLookedUp = true;
            }
        }
        return cachedGlitchEffect != null && player.hasEffect(cachedGlitchEffect);
    }

    private static float effectivePower(Player player) {
        float base = Math.max(glitchIntensity, burstTicks / 22.0F);
        if (hasDreamGlitchDebuff(player)) {
            float wave = 0.50F + 0.18F * Mth.sin(tickCounter * 0.09F);
            return Math.max(base, wave);
        }
        return base;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickCounter++;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;

        if (burstTicks > 0) {
            burstTicks--;
        }
        if (textHoldTicks > 0) {
            textHoldTicks--;
        }
        if (holdTicks > 0) {
            holdTicks--;
            glitchIntensity = Mth.lerp(0.35F, glitchIntensity, targetIntensity);
        } else {
            targetIntensity *= 0.85F;
            glitchIntensity *= 0.86F;
            if (glitchIntensity < 0.015F) {
                glitchIntensity = 0.0F;
                targetIntensity = 0.0F;
            }
        }

        // 强制掰头/跳杀锁视（平滑插值，无随机摇晃）
        if (pullTicksLeft > 0 && player != null && pullTargetPos != null) {
            pullTicksLeft--;
            Vec3 eye = player.getEyePosition();
            Vec3 aim = Vec3.atCenterOf(pullTargetPos).subtract(eye);
            double horiz = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
            float dstYaw = (float) (Mth.atan2(aim.z, aim.x) * (180.0D / Math.PI)) - 90.0F;
            float dstPitch = (float) (-(Mth.atan2(aim.y, horiz) * (180.0D / Math.PI)));
            float factor = pullHardLock ? 0.85F : 0.12F + 0.16F * Mth.clamp(glitchIntensity, 0F, 1F);
            float dYaw = Mth.wrapDegrees(dstYaw - player.getYRot());
            float dPitch = dstPitch - player.getXRot();
            player.setYRot(player.getYRot() + dYaw * factor);
            player.setXRot(Mth.clamp(player.getXRot() + dPitch * factor, -89.0F, 89.0F));
            player.yRotO = player.getYRot();
            player.xRotO = player.getXRot();
            if (pullTicksLeft == 0) {
                pullTargetPos = null;
                pullHardLock = false;
            }
        }

        if (level == null || player == null) {
            clearHaunt();
            return;
        }

        // 维护纯客户端错误方块腐化池
        boolean debuffActive = hasDreamGlitchDebuff(player);
        float power = effectivePower(player);
        if (debuffActive && textHoldTicks <= 0 && tickCounter % 110 == 0) {
            textRow = 7 + Math.floorMod(tickCounter / 110, 2);
            textHoldTicks = 30;
        }

        Iterator<Map.Entry<BlockPos, Integer>> it = CORRUPTED_BLOCKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Integer> e = it.next();
            int left = e.getValue() - 1;
            if (left <= 0 || e.getKey().distSqr(player.blockPosition()) > 20 * 20) {
                it.remove();
            } else {
                e.setValue(left);
            }
        }

        if (power <= 0.12F) {
            return;
        }
        int targetCount = Mth.clamp(2 + Math.round(power * power * 46.0F), 2, 48);
        int tries = 10;
        while (CORRUPTED_BLOCKS.size() < targetCount && tries-- > 0) {
            int s = hash((tickCounter * 37 + tries * 131 + CORRUPTED_BLOCKS.size() * 17));
            int dx = Math.floorMod(s, 23) - 11;
            int dy = Math.floorMod(s >>> 8, 9) - 4;
            int dz = Math.floorMod(s >>> 16, 23) - 11;
            if (dx * dx + dz * dz < 9 || dx * dx + dz * dz > 196) {
                continue;
            }
            BlockPos cand = player.blockPosition().offset(dx, dy, dz);
            if (CORRUPTED_BLOCKS.containsKey(cand)) {
                continue;
            }
            BlockState st = level.getBlockState(cand);
            if (!st.isAir() && st.getFluidState().isEmpty() && !st.getCollisionShape(level, cand).isEmpty()) {
                int ttl = 25 + Math.floorMod(s >>> 4, 56);
                CORRUPTED_BLOCKS.put(cand.immutable(), ttl);
            }
        }
    }

    /** 1) 环境方块腐化渲染（纯客户端膨胀覆盖盒，绝不修改存档）。 */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        if (CORRUPTED_BLOCKS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(GLITCH_BLOCK_TEX));

        for (Map.Entry<BlockPos, Integer> entry : CORRUPTED_BLOCKS.entrySet()) {
            BlockPos pos = entry.getKey();
            // 轻微闪断避免像死贴图
            if (((pos.hashCode() ^ (tickCounter / 6)) & 15) == 0) {
                continue;
            }
            pose.pushPose();
            pose.translate(pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z);
            renderGlitchBox(pose, vc, -0.004F, -0.004F, -0.004F, 1.004F, 1.004F, 1.004F);
            pose.popPose();
        }
        buffers.endBatch(RenderType.entityCutoutNoCull(GLITCH_BLOCK_TEX));
    }

    /** 2) 附近生物腐化替换（间歇将周围活物渲染为紫黑错误方块柱 + 悬浮碎块）。 */
    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        float power = effectivePower(player);
        if (currentStage == 3 || power <= 0.25F) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target == player || !target.isAlive() || target.isInvisibleTo(player) || target.distanceToSqr(player) > 18.0D * 18.0D) {
            return;
        }
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (typeId != null && "dream_gazer".equals(typeId.getPath())) {
            return;
        }
        int h = Math.floorMod(hash(target.getId() * 31 + (tickCounter / 14)), 100);
        int chance = Math.min(55, Math.round(power * 55.0F));
        if (h >= chance) {
            return;
        }

        event.setCanceled(true);
        PoseStack pose = event.getPoseStack();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(GLITCH_BLOCK_TEX));
        float hw = Math.max(0.22F, target.getBbWidth() * 0.52F);
        float bh = Math.max(0.45F, target.getBbHeight());

        pose.pushPose();
        renderGlitchBox(pose, vc, -hw, 0.0F, -hw, hw, bh, hw);
        // 顶部偏移悬浮小错误碎块
        float shiftX = ((hash(target.getId() + tickCounter / 5) & 7) - 3.5F) * 0.06F;
        renderGlitchBox(pose, vc, -hw * 0.45F + shiftX, bh + 0.08F, -hw * 0.45F,
                hw * 0.45F + shiftX, bh + 0.36F, hw * 0.45F);
        pose.popPose();
    }

    /** 3) 屏幕覆盖层：轻量坏道雪花/撕裂 + 跳杀裂瞳 + 上世纪低清宋体/拉长英文。 */
    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        float power = Mth.clamp(effectivePower(player), 0.0F, 1.0F);
        if (power <= 0.02F && burstTicks <= 0 && textHoldTicks <= 0) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int seed = (tickCounter / 2) * 0x9E3779B9 + 0x7F4A7C15;

        RenderSystem.enableBlend();
        try {
            // 极淡冷暗 CRT 扫描线
            int scanAlpha = Mth.clamp((int) (power * 38.0F), 0, 50);
            int scanColor = (scanAlpha << 24) | 0x070B10;
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, scanColor);
            }

            if (currentStage == 3) return;
            // 轻量坏道雪花噪点（边缘点缀，不糊屏幕）
            int snowCount = Math.min(260, 36 + Math.round(power * 180.0F));
            boolean fullSnow = burstTicks > 0 || power >= 0.78F;
            for (int i = 0; i < snowCount; i++) {
                int s1 = hash(seed ^ (i * 0x85EBCA6B));
                int s2 = hash(s1 ^ 0xC2B2AE35);
                int nx = Math.floorMod(s1, Math.max(1, w));
                int ny = Math.floorMod(s2, Math.max(1, h));
                float dx = (nx / (float) Math.max(1, w)) * 2.0F - 1.0F;
                float dy = (ny / (float) Math.max(1, h)) * 2.0F - 1.0F;
                if (!fullSnow && Math.max(Math.abs(dx), Math.abs(dy)) < 0.60F) {
                    continue;
                }
                int tone = (s1 >>> 8) & 3;
                int rgb = switch (tone) {
                    case 0 -> 0xE6F4F7;
                    case 1 -> 0xF800F8;
                    case 2 -> 0x10161D;
                    default -> 0x7CE7FA;
                };
                int na = Mth.clamp((int) ((65 + (s2 & 63)) * (0.4F + power * 0.6F)), 0, 165);
                g.fill(nx, ny, Math.min(w, nx + 2), Math.min(h, ny + 2), (na << 24) | rgb);
            }

            // 水平信号撕裂与青/品红错位条带
            int tearCount = burstTicks > 0 ? 11 : Math.max(2, Math.round(power * 6.0F));
            for (int i = 0; i < tearCount; i++) {
                int s = hash(seed ^ ((i + 31) * 0x27D4EB2F));
                int ty = Math.floorMod(s, Math.max(1, h - 6));
                int th = 1 + ((s >>> 12) & 2);
                int tw = w / 6 + Math.floorMod(s >>> 16, Math.max(1, w / 2));
                int tx = Math.floorMod(s >>> 8, Math.max(1, w)) - tw / 4;
                int x0 = Math.max(0, tx);
                int x1 = Math.min(w, tx + tw);
                int ta = Mth.clamp((int) (power * 86.0F), 0, 110);
                g.fill(x0, Math.max(0, ty - 1), x1, Math.min(h, ty + th - 1), (ta << 24) | 0x58F0FF);
                g.fill(x0, Math.max(0, ty + 1), x1, Math.min(h, ty + th + 1), (ta << 24) | 0xE85CFF);
            }

            // 跳杀瞬间中央大裂瞳 + 两侧重影
            if (burstTicks > 0) {
                float ba = Mth.clamp(burstTicks / 22.0F, 0.0F, 1.0F);
                drawPhantomEye(g, w / 2, h / 2 - 8, 2.35F, ba * 0.92F);
                drawPhantomEye(g, w / 5, h / 3, 0.95F, ba * 0.42F);
                drawPhantomEye(g, (w * 4) / 5, (h * 2) / 3, 0.95F, ba * 0.42F);
            }

            // 上世纪低清中文图集 / 拉长粗糙英文
            if (textHoldTicks > 0 || burstTicks > 0) {
                boolean isZh = mc.options.languageCode != null && mc.options.languageCode.startsWith("zh");
                int row = Mth.clamp(textRow, 0, 8);
                int ty = burstTicks > 0 ? (h * 3) / 4 - 16 : Math.max(24, h / 6);
                if (isZh) {
                    drawRetroZhRow(g, w, ty, row, burstTicks > 0);
                } else {
                    drawStretchedEnRow(g, mc.font, w, ty, row, burstTicks > 0);
                }
            }
        } finally {
            RenderSystem.disableBlend();
        }
    }

    private static void drawRetroZhRow(GuiGraphics g, int screenW, int screenY, int row, boolean burst) {
        float sc = burst ? 2.5F : 2.0F;
        int drawW = Math.round(256 * sc);
        int drawH = Math.round(24 * sc);
        int x = (screenW - drawW) / 2;
        int jitter = (tickCounter % 3) - 1;

        PoseStack pose = g.pose();
        // 暗红/冷青水平重影 + 冷白主体
        pose.pushPose();
        pose.translate(x + jitter + 2.0F, screenY, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.95F, 0.22F, 0.35F, 0.52F);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 2.0F, screenY, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.35F, 0.94F, 1.0F, 0.48F);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        pose.pushPose();
        pose.translate(x, screenY, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.96F, 0.98F, 1.0F, 0.96F);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // CRT 隔行暗线切碎，增强老电视录像带质感
        for (int ly = screenY; ly < screenY + drawH; ly += 2) {
            g.fill(Math.max(0, x + 24), ly, Math.min(screenW, x + drawW - 24), ly + 1, 0x6A05070A);
        }
    }

    private static void drawStretchedEnRow(GuiGraphics g, Font font, int screenW, int screenY, int row, boolean burst) {
        Component text = Component.translatable("fx.goetyarcana.dream_gazer.en." + row);
        float sx = burst ? 1.45F : 1.25F;
        float sy = burst ? 2.95F : 2.55F;
        int tw = font.width(text);
        float x = (screenW - tw * sx) * 0.5F;
        int jitter = (tickCounter % 3) - 1;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + jitter + 2.0F, screenY, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, 0x88FF385C, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 2.0F, screenY, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, 0x8058F0FF, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x, screenY, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, 0xF2F6FA, false);
        pose.popPose();

        int drawH = Math.round(9 * sy);
        int x0 = Math.max(0, Math.round(x) - 4);
        int x1 = Math.min(screenW, Math.round(x + tw * sx) + 4);
        for (int ly = screenY; ly < screenY + drawH; ly += 2) {
            g.fill(x0, ly, x1, ly + 1, 0x6A05070A);
        }
    }

    private static void renderGlitchBox(PoseStack pose, VertexConsumer vc,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        Matrix3f nm = last.normal();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        // 北 (-Z)
        vtx(vc, m, nm, x1, y0, z0, 0, 1, 0, 0, -1, ov, light);
        vtx(vc, m, nm, x0, y0, z0, 1, 1, 0, 0, -1, ov, light);
        vtx(vc, m, nm, x0, y1, z0, 1, 0, 0, 0, -1, ov, light);
        vtx(vc, m, nm, x1, y1, z0, 0, 0, 0, 0, -1, ov, light);
        // 南 (+Z)
        vtx(vc, m, nm, x0, y0, z1, 0, 1, 0, 0, 1, ov, light);
        vtx(vc, m, nm, x1, y0, z1, 1, 1, 0, 0, 1, ov, light);
        vtx(vc, m, nm, x1, y1, z1, 1, 0, 0, 0, 1, ov, light);
        vtx(vc, m, nm, x0, y1, z1, 0, 0, 0, 0, 1, ov, light);
        // 西 (-X)
        vtx(vc, m, nm, x0, y0, z0, 0, 1, -1, 0, 0, ov, light);
        vtx(vc, m, nm, x0, y0, z1, 1, 1, -1, 0, 0, ov, light);
        vtx(vc, m, nm, x0, y1, z1, 1, 0, -1, 0, 0, ov, light);
        vtx(vc, m, nm, x0, y1, z0, 0, 0, -1, 0, 0, ov, light);
        // 东 (+X)
        vtx(vc, m, nm, x1, y0, z1, 0, 1, 1, 0, 0, ov, light);
        vtx(vc, m, nm, x1, y0, z0, 1, 1, 1, 0, 0, ov, light);
        vtx(vc, m, nm, x1, y1, z0, 1, 0, 1, 0, 0, ov, light);
        vtx(vc, m, nm, x1, y1, z1, 0, 0, 1, 0, 0, ov, light);
        // 上 (+Y)
        vtx(vc, m, nm, x0, y1, z1, 0, 1, 0, 1, 0, ov, light);
        vtx(vc, m, nm, x1, y1, z1, 1, 1, 0, 1, 0, ov, light);
        vtx(vc, m, nm, x1, y1, z0, 1, 0, 0, 1, 0, ov, light);
        vtx(vc, m, nm, x0, y1, z0, 0, 0, 0, 1, 0, ov, light);
        // 下 (-Y)
        vtx(vc, m, nm, x0, y0, z0, 0, 1, 0, -1, 0, ov, light);
        vtx(vc, m, nm, x1, y0, z0, 1, 1, 0, -1, 0, ov, light);
        vtx(vc, m, nm, x1, y0, z1, 1, 0, 0, -1, 0, ov, light);
        vtx(vc, m, nm, x0, y0, z1, 0, 0, 0, -1, 0, ov, light);
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Matrix3f nm,
                            float x, float y, float z, float u, float v,
                            float nx, float ny, float nz, int ov, int light) {
        vc.vertex(m, x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(ov)
                .uv2(light)
                .normal(nm, nx, ny, nz)
                .endVertex();
    }

    private static void drawPhantomEye(GuiGraphics g, int cx, int cy, float scale, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        int outerR = Math.max(8, Math.round(20 * scale));
        int outerH = Math.max(4, Math.round(9 * scale));
        int aDark = Mth.clamp((int) (alpha * 225.0F), 0, 240);
        int aCyan = Mth.clamp((int) (alpha * 150.0F), 0, 185);
        int aIris = Mth.clamp((int) (alpha * 215.0F), 0, 235);

        fillDiamond(g, cx - 2, cy, outerR + 1, outerH + 1, (aCyan << 24) | 0x58F0FF);
        fillDiamond(g, cx + 2, cy, outerR + 1, outerH + 1, (aCyan << 24) | 0xF800F8);
        fillDiamond(g, cx, cy, outerR, outerH, (aDark << 24) | 0x0C0A14);
        int irisR = Math.max(5, Math.round(13 * scale));
        int irisH = Math.max(3, Math.round(6 * scale));
        fillDiamond(g, cx, cy, irisR, irisH, (aIris << 24) | 0xE6EDF5);
        int pw = Math.max(2, Math.round(2.5F * scale));
        int ph = Math.max(3, Math.round(6.5F * scale));
        g.fill(cx - pw / 2, cy - ph, cx + (pw + 1) / 2, cy - 1, (aDark << 24) | 0x09070F);
        g.fill(cx - pw / 2 + 1, cy + 1, cx + (pw + 1) / 2 + 1, cy + ph, (aDark << 24) | 0x09070F);
        g.fill(cx - irisR - 2, cy, cx + irisR + 2, cy + 1, (aDark << 24) | 0x09070F);
    }

    private static void fillDiamond(GuiGraphics g, int cx, int cy, int halfW, int halfH, int argb) {
        int step = Math.max(1, halfH / 7);
        for (int dy = -halfH; dy <= halfH; dy += step) {
            float ratio = 1.0F - (Math.abs(dy) / (float) Math.max(1, halfH));
            int span = Math.round(halfW * ratio * ratio);
            if (span <= 0) {
                continue;
            }
            g.fill(cx - span, cy + dy, cx + span, cy + dy + step, argb);
        }
    }

    private static int hash(int x) {
        x ^= (x >>> 16);
        x *= 0x7FEB352D;
        x ^= (x >>> 15);
        x *= 0x846CA68B;
        x ^= (x >>> 16);
        return x;
    }
}
