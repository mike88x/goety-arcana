package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.DreamGazerModel;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 徊梦凝视者（dream_gazer）V4.3 客户端模拟恐怖引擎（零 Mixin / 零 Shader / 零镜头摇晃 / 零第三方库）。
 *
 * <ol>
 *   <li>真实低分辨率像素化：在 {@code AFTER_LEVEL} 用原生 {@link TextureTarget} + {@code glBlitFramebuffer}
 *       对 3D 游戏世界降采样并以最近邻放大，叠加 VHS 水平切片错位，绝不糊 HUD/小地图/物品栏/Jade；</li>
 *   <li>等效 F1 跳杀隐蔽：潜伏期与跳杀期通过 {@link RenderHandEvent} 与 {@link RenderGuiEvent.Pre}（HIGHEST）
 *       隐藏手部及全部原版/模组 HUD；潜伏空屏期等待转头或 10s 超时后再爆出巨眼，逃脱时即时恢复；</li>
 *   <li>低分辨率巨眼裂口・复眼獠牙 8 帧跳杀（4.30s）：无圆饼底盘，F0(96)→F6(64) 渐进低清崩坏 + 34 条避中心复眼红字；</li>
 *   <li>Debuff 三重纯客户端凝视者幻觉（V4.3）：{@code AFTER_PARTICLES} 眼角视野内 3D 幻影（随抬头高度，直视停顿 0.35~0.55s 蒸发）+ 2D 微闪眼影 + 3D 侧后方幻听；</li>
 *   <li>音频失真联动与 HUD 状态隔离：潜伏死寂 + 2.6s 耳鸣静默窗，严禁调用 {@code disableBlend()}。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DreamGazerClientFX {

    private static final ResourceLocation RETRO_ZH_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_gazer_retro_zh.png");
    private static final ResourceLocation JUMPSCARE_EYE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_gazer_jumpscare_eye.png");
    private static final ResourceLocation DREAM_GLITCH_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_glitch");
    private static final ResourceLocation TAPE_STATIC_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_gazer_tape_static");
    private static final ResourceLocation GAZER_ENTITY_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_gazer.png");
    private static final ResourceLocation GAZER_ENTITY_GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_gazer_glow.png");
    private static final ResourceLocation GAZER_STARE_SOUND_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_gazer_stare");
    private static final ResourceLocation GAZER_VANISH_SOUND_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_gazer_vanish");

    private static final int BURST_ACTIVE_END = 64; // 0..63 tick = 3.20s 张口血染高潮
    private static final int BURST_MAX_TICKS = 86;  // 64..85 tick = 1.10s 渐隐退场（共 4.30s）
    private static final int MAX_ACTIVE_TEXTS = 6;
    private static final int MAX_JUMPSCARE_TEXTS = 34;

    private static final class TextStamp {
        final int row;
        final float nx;
        final float ny;
        final float scale;
        final int maxLife;
        final int seed;
        int life;

        TextStamp(int row, float nx, float ny, float scale, int life, int seed) {
            this.row = row;
            this.nx = nx;
            this.ny = ny;
            this.scale = scale;
            this.life = life;
            this.maxLife = life;
            this.seed = seed;
        }
    }

    private static MobEffect cachedGlitchEffect;
    private static boolean effectLookedUp = false;
    private static SoundEvent cachedTapeStatic;
    private static boolean tapeStaticLookedUp = false;
    private static TapeStaticLoopInstance tapeStaticInstance = null;
    private static float audioDistortion = 0.0F;
    private static int silenceCutoutTicks = 0;  // 第 4 幕断讯死寂静音窗
    private static int tinnitusQuietTicks = 0;  // 第 5 幕后 2.6s 耳鸣静默窗
    private static int lurkHideHudTicks = 0;    // 潜伏空屏期提前隐去 HUD 与手部（等待转头/10s 超时）

    private static float targetIntensity = 0.0F;
    private static float glitchIntensity = 0.0F;
    private static int holdTicks = 0;
    private static int burstTicks = 0;
    private static int tickCounter = 0;
    private static int currentStage = 0;
    private static int stage0Seq = 0;
    private static int stage1Seq = 0;
    private static int stage2Toggle = 0;
    private static int textRngSeq = 0;
    private static int jumpFloodSeq = 0;
    private static boolean savedHideGuiToRestore = false;

    private static final List<TextStamp> ACTIVE_TEXTS = new ArrayList<>();

    // 强制拉扯视角 / 跳杀锁视
    private static BlockPos pullTargetPos = null;
    private static int pullTicksLeft = 0;
    private static boolean pullHardLock = false;

    // 原生 GPU 降采样缓冲（复用以零 GC 开销）
    private static TextureTarget lowResTarget = null;
    private static boolean lowResDisabled = false;

    // V4.2 Debuff 期间纯客户端三重凝视者幻觉（A: 3D 幻影, B: 2D 微闪眼影, C: 3D 侧后方幻听）
    private static SoundEvent cachedStareSound = null;
    private static SoundEvent cachedVanishSound = null;
    private static boolean hallucSoundsLookedUp = false;

    private static ModelPart mirageRoot = null;
    private static ModelPart mirageCore = null;
    private static ModelPart mirageRingA = null;
    private static ModelPart mirageRingB = null;
    private static ModelPart mirageRingC = null;
    private static ModelPart mirageF1 = null;
    private static ModelPart mirageF2 = null;
    private static ModelPart mirageF3 = null;
    private static ModelPart mirageF4 = null;
    private static ModelPart mirageF5 = null;
    private static ModelPart mirageF6 = null;
    private static boolean mirageModelFailed = false;

    private static Vec3 miragePos = null;
    private static int mirageLifeTicks = 0;
    private static int mirageMaxLifeTicks = 0;
    private static int mirageSpottedTicks = 0;
    private static boolean hallucinationsActive;
    private static int mirageCooldownTicks;

    private static int eyeFlashTicks = 0;
    private static int eyeFlashMaxTicks = 0;
    private static float eyeFlashNx = 0.2F;
    private static float eyeFlashNy = 0.2F;
    private static float eyeFlashScale = 0.35F;
    private static int eyeFlashFrame = 0;
    private static int eyeFlashCooldownTicks = 220;

    private static int audioHallucCooldownTicks = 180;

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

    /** 供 DreamAbyssSkyFX 实时读取的音乐失真度（0.0F..1.0F）。 */
    public static float getAudioDistortion() {
        return audioDistortion;
    }

    private static boolean isHudHiddenByGazer() {
        return burstTicks > 0 || lurkHideHudTicks > 0;
    }

    /** 供 DreamAbyssSkyFX 实时读取的死寂/潜伏/跳杀/耳鸣彻底消音标志。 */
    public static boolean isAudioCutout() {
        return burstTicks > 0 || silenceCutoutTicks > 0 || tinnitusQuietTicks > 0 || lurkHideHudTicks > 0;
    }

    /**
     * 服务端驱动视觉崩坏阶段。
     *
     * @param intensity 强度（0.15..1.0；stage=3 且 0 时潜伏隐 HUD 进入死寂；<0 时高速逃脱/中断并立即恢复）
     * @param stage     0=锁定追问(行0..3), 1=跳杀爆发(行4..6), 2=Debuff/残留低语(行7..8), 3=静默渗透/潜伏(无文字)
     * @param burst     是否为巨眼裂口跳杀瞬间
     */
    public static void onStareStage(float intensity, int stage, boolean burst) {
        if (stage == 3 && intensity < 0.0F && !burst) {
            clearHaunt();
            silenceCutoutTicks = 0;
            tinnitusQuietTicks = 0;
            audioDistortion = 0F;
            stopTapeStaticImmediately();
            return;
        }
        if (stage == 3 && intensity == 0.0F && !burst) {
            clearHaunt();
            lurkHideHudTicks = 230;   // ~11.5s 兜底上限（覆盖服务端 10s 不转头超时）
            silenceCutoutTicks = 230; // 潜伏期持续真空死寂
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null && mc.options.hideGui) {
                savedHideGuiToRestore = true;
                mc.options.hideGui = false;
            }
            return;
        }
        if (burst) {
            lurkHideHudTicks = 0;
            silenceCutoutTicks = 0;
        } else if (stage == 3 && intensity > 0.0F && lurkHideHudTicks > 0) {
            // 潜伏空屏期收到轻脉冲：绝不清掉死寂与藏 HUD 状态，仅维持轻微低清压迫
            float clampedLurk = Mth.clamp(intensity, 0.15F, 1.0F);
            targetIntensity = Math.max(targetIntensity, clampedLurk);
            glitchIntensity = Math.max(glitchIntensity, clampedLurk * 0.85F);
            holdTicks = Math.max(holdTicks, 38);
            currentStage = 3;
            ACTIVE_TEXTS.clear();
            return;
        } else if (intensity > 0.0F) {
            silenceCutoutTicks = 0;
        }
        float clamped = Mth.clamp(intensity, 0.15F, 1.0F);
        targetIntensity = Math.max(targetIntensity, clamped);
        glitchIntensity = Math.max(glitchIntensity, clamped * 0.85F);
        holdTicks = burst ? BURST_MAX_TICKS + 6 : (stage == 3 ? 38 : 28);
        currentStage = Mth.clamp(stage, 0, 3);

        if (burst) {
            burstTicks = BURST_MAX_TICKS;
            tinnitusQuietTicks = 0;
            ACTIVE_TEXTS.clear();
            jumpFloodSeq = 0;
            Minecraft mc = Minecraft.getInstance();
            // 若玩家事先已按 F1 隐藏 GUI，临时恢复以便 RenderGuiEvent.Pre 绘制跳杀层，结束时还原
            if (mc != null && mc.options != null && mc.options.hideGui) {
                savedHideGuiToRestore = true;
                mc.options.hideGui = false;
            }
        } else if (currentStage == 3) {
            ACTIVE_TEXTS.clear();
        } else {
            int spawnCount;
            float minScale;
            float maxScale;
            int life;
            if (clamped >= 0.78F) {
                spawnCount = 2 + nextRandInt(2); // 2..3 条同时浮现
                minScale = 1.55F;
                maxScale = 2.20F;
                life = 40 + nextRandInt(15);
            } else if (clamped >= 0.55F) {
                spawnCount = 1 + nextRandInt(2); // 1..2 条
                minScale = 1.50F;
                maxScale = 2.05F;
                life = 42 + nextRandInt(15);
            } else {
                spawnCount = (nextRandInt(4) == 0) ? 2 : 1;
                minScale = 1.45F;
                maxScale = 1.85F;
                life = 44 + nextRandInt(15);
            }
            for (int i = 0; i < spawnCount; i++) {
                int row = pickRowForStage(currentStage);
                spawnRandomText(row, life + i * 4, minScale, maxScale, MAX_ACTIVE_TEXTS, true);
            }
        }
    }

    /**
     * 服务端触发强行拉扯视角或跳杀锁视。
     *
     * @param targetPos 目标凝视者位置
     * @param hardLock  true=跳杀 1.1s 强制定格对准凝视者；false=锁定期可反抗拉扯
     */
    public static void onPullView(BlockPos targetPos, boolean hardLock) {
        pullTargetPos = targetPos;
        pullHardLock = hardLock;
        pullTicksLeft = hardLock ? 22 : 6;
    }

    private static void restoreHideGuiIfNeeded() {
        if (savedHideGuiToRestore) {
            savedHideGuiToRestore = false;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null) {
                mc.options.hideGui = true;
            }
        }
    }

    private static void clearHallucinations() {
        hallucinationsActive = false;
        miragePos = null;
        mirageLifeTicks = 0;
        mirageMaxLifeTicks = 0;
        mirageSpottedTicks = 0;
        mirageCooldownTicks = 60 + nextRandInt(51);
        eyeFlashTicks = 0;
        eyeFlashMaxTicks = 0;
        eyeFlashCooldownTicks = 240 + nextRandInt(241);
        audioHallucCooldownTicks = 220 + nextRandInt(221);
    }

    private static void clearHaunt() {
        pullTargetPos = null;
        pullHardLock = false;
        pullTicksLeft = 0;
        burstTicks = 0;
        lurkHideHudTicks = 0;
        holdTicks = 0;
        targetIntensity = 0.0F;
        glitchIntensity = 0.0F;
        currentStage = 0;
        jumpFloodSeq = 0;
        ACTIVE_TEXTS.clear();
        clearHallucinations();
        if (!isHudHiddenByGazer()) {
            restoreHideGuiIfNeeded();
        }
    }

    private static void releaseLowResTarget() {
        if (lowResTarget != null) {
            try {
                if (RenderSystem.isOnRenderThread()) {
                    lowResTarget.destroyBuffers();
                }
            } catch (Throwable ignored) {
                // 忽略退出阶段 GL 上下文已销毁的异常
            } finally {
                lowResTarget = null;
            }
        }
    }

    private static int nextRandInt(int bound) {
        textRngSeq++;
        return Math.floorMod(hash(tickCounter * 131 + textRngSeq * 977 + ACTIVE_TEXTS.size() * 53), Math.max(1, bound));
    }

    private static float nextRandFloat() {
        textRngSeq++;
        return (hash(tickCounter * 211 + textRngSeq * 1597) & 0x7FFF) / 32767.0F;
    }

    private static void spawnFloodText(int row, int life, float minScale, float maxScale) {
        if (ACTIVE_TEXTS.size() >= MAX_JUMPSCARE_TEXTS) {
            ACTIVE_TEXTS.remove(0);
        }
        // 全屏随机铺开，最多 4 次重试避开屏幕正中核心复眼区域
        float nx = 0.06F + nextRandFloat() * 0.88F;
        float ny = 0.04F + nextRandFloat() * 0.90F;
        for (int attempt = 0; attempt < 4; attempt++) {
            float cx = 0.06F + nextRandFloat() * 0.88F;
            float cy = 0.04F + nextRandFloat() * 0.90F;
            nx = cx;
            ny = cy;
            if (Math.abs(cx - 0.50F) >= 0.14F || Math.abs(cy - 0.50F) >= 0.14F) {
                break;
            }
        }
        float scale = minScale + nextRandFloat() * Math.max(0.0F, maxScale - minScale);
        int seed = hash(tickCounter * 89 + (++jumpFloodSeq) * 419 + row * 31);
        ACTIVE_TEXTS.add(new TextStamp(Mth.clamp(row, 0, 8), nx, ny, scale, Math.max(10, life), seed));
    }

    private static void spawnRandomText(int row, int life, float minScale, float maxScale,
                                        int cap, boolean avoidCenter) {
        if (ACTIVE_TEXTS.size() >= cap) {
            ACTIVE_TEXTS.remove(0);
        }
        float bestNx = 0.28F;
        float bestNy = 0.24F;
        for (int attempt = 0; attempt < 8; attempt++) {
            float cx = 0.14F + nextRandFloat() * 0.72F;
            float cy = 0.10F + nextRandFloat() * 0.76F;
            if (avoidCenter && Math.abs(cx - 0.50F) < 0.11F && Math.abs(cy - 0.50F) < 0.11F) {
                continue;
            }
            boolean crowded = false;
            for (TextStamp other : ACTIVE_TEXTS) {
                if (Math.abs(cx - other.nx) < 0.22F && Math.abs(cy - other.ny) < 0.13F) {
                    crowded = true;
                    break;
                }
            }
            bestNx = cx;
            bestNy = cy;
            if (!crowded) {
                break;
            }
        }
        float scale = minScale + nextRandFloat() * Math.max(0.0F, maxScale - minScale);
        int seed = hash(tickCounter * 97 + textRngSeq * 467 + row * 29);
        ACTIVE_TEXTS.add(new TextStamp(Mth.clamp(row, 0, 8), bestNx, bestNy, scale, Math.max(8, life), seed));
    }

    private static int pickRowForStage(int stage) {
        if (stage == 1) {
            return 4 + (stage1Seq++ % 3);
        }
        if (stage == 2) {
            return 7 + (stage2Toggle++ & 1); // 7..8 交替轮播，杜绝卡死
        }
        return stage0Seq++ % 4;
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
        float base = Math.max(glitchIntensity, burstTicks / (float) BURST_MAX_TICKS);
        if (hasDreamGlitchDebuff(player)) {
            float wave = 0.46F + 0.16F * Mth.sin(tickCounter * 0.09F);
            return Math.max(base, wave);
        }
        return base;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;

        if (mc.level == null) {
            releaseLowResTarget();
            stopTapeStaticImmediately();
            silenceCutoutTicks = 0;
            tinnitusQuietTicks = 0;
            lurkHideHudTicks = 0;
            audioDistortion = 0.0F;
            clearHaunt();
            return;
        }

        if (mc.isPaused()) return;
        tickCounter++;
        if (silenceCutoutTicks > 0) {
            silenceCutoutTicks--;
        }
        if (tinnitusQuietTicks > 0) {
            tinnitusQuietTicks--;
        }
        if (lurkHideHudTicks > 0) {
            lurkHideHudTicks--;
            if (lurkHideHudTicks == 0 && burstTicks == 0) {
                restoreHideGuiIfNeeded();
            }
        }

        if (burstTicks > 0) {
            burstTicks--;
            int elapsed = BURST_MAX_TICKS - burstTicks;
            // 刷满屏血红文字：前期克制冒出，中期急剧铺满整个屏幕
            if (elapsed >= 4 && elapsed <= 26 && (elapsed - 4) % 5 == 0) {
                int c = 1 + nextRandInt(2);
                for (int i = 0; i < c; i++) {
                    spawnFloodText(nextRandInt(9), 70 + nextRandInt(20), 1.35F, 2.05F);
                }
            } else if (elapsed >= 27 && elapsed < BURST_ACTIVE_END && elapsed % 2 == 0) {
                int c = 2 + nextRandInt(3); // 2..4 条/每 2 tick，迅速刷满至 36~44 条
                for (int i = 0; i < c; i++) {
                    spawnFloodText(nextRandInt(9), 48 + nextRandInt(26), 1.15F, 2.35F);
                }
            }
            // 进入渐隐期：开启 2.6s 耳鸣静默窗，与跳杀音效 3.35~5.80s 耳鸣段精准对齐
            if (elapsed == BURST_ACTIVE_END) {
                tinnitusQuietTicks = 52;
            }
            // 跳杀完全结束：安全恢复玩家原本的 F1 状态
            if (burstTicks == 0) {
                ACTIVE_TEXTS.clear();
                restoreHideGuiIfNeeded();
            }
        }

        Iterator<TextStamp> textIt = ACTIVE_TEXTS.iterator();
        while (textIt.hasNext()) {
            TextStamp st = textIt.next();
            st.life--;
            if (st.life <= 0) {
                textIt.remove();
            }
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

        // 强制掰头/跳杀锁视
        if (pullTicksLeft > 0 && player != null && pullTargetPos != null) {
            pullTicksLeft--;
            Vec3 eye = player.getEyePosition();
            Vec3 aim = Vec3.atCenterOf(pullTargetPos).subtract(eye);
            double horiz = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
            float dstYaw = (float) (Mth.atan2(aim.z, aim.x) * (180.0D / Math.PI)) - 90.0F;
            float dstPitch = (float) (-(Mth.atan2(aim.y, horiz) * (180.0D / Math.PI)));
            float factor = pullHardLock ? 0.85F : (0.12F + 0.16F * Mth.clamp(glitchIntensity, 0.0F, 1.0F));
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

        if (burstTicks == 0 && hasDreamGlitchDebuff(player) && tickCounter % 95 == 0) {
            int count = (nextRandInt(3) == 0) ? 2 : 1;
            for (int i = 0; i < count; i++) {
                spawnRandomText(pickRowForStage(2), 36 + nextRandInt(13), 1.40F, 1.80F, MAX_ACTIVE_TEXTS, true);
            }
        }

        tickTapeStatic(mc, player);
        tickHallucinations(mc, player);
    }

    private static void ensureMirageModel() {
        if (mirageRoot != null || mirageModelFailed) {
            return;
        }
        try {
            ModelPart root = DreamGazerModel.createBodyLayer().bakeRoot();
            mirageCore = root.getChild("core");
            mirageRingA = root.getChild("ring_a");
            mirageRingB = root.getChild("ring_b");
            mirageRingC = root.getChild("ring_c");
            mirageF1 = root.getChild("float_1");
            mirageF2 = root.getChild("float_2");
            mirageF3 = root.getChild("float_3");
            mirageF4 = root.getChild("float_4");
            mirageF5 = root.getChild("float_5");
            mirageF6 = root.getChild("float_6");
            mirageRoot = root;
        } catch (Throwable t) {
            mirageModelFailed = true;
            mirageRoot = null;
        }
    }

    private static boolean mirageVisible(Minecraft mc, Player player, Vec3 center) {
        return mc.level.clip(new ClipContext(player.getEyePosition(), center, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static boolean spawnMirage(Minecraft mc, Player player, boolean forceBehind) {
        if (mc.level == null || mirageModelFailed) {
            return false;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        for (int attempt = 0; attempt < 10; attempt++) {
            boolean behind = forceBehind || (nextRandInt(100) < 25);
            float sign = (nextRandInt(2) == 0) ? 1.0F : -1.0F;
            float angleDeg = behind
                    ? sign * (135.0F + nextRandFloat() * 40.0F)
                    : sign * (22.0F + nextRandFloat() * 18.0F);
            double dist = 8.0D + nextRandFloat() * 7.0D;
            Vec3 offset = forward.yRot((float) Math.toRadians(angleDeg)).scale(dist);
            double lookYOffset = player.getLookAngle().y * dist * 0.65D;
            double ty = Mth.clamp(
                    eye.y + lookYOffset + (nextRandFloat() - 0.45F) * 2.4D,
                    player.getY() + 0.6D,
                    eye.y + 8.5D
            );
            Vec3 candidate = new Vec3(eye.x + offset.x, ty, eye.z + offset.z);
            BlockPos bp = BlockPos.containing(candidate);
            if (mc.level.hasChunkAt(bp)
                    && mc.level.isEmptyBlock(bp)
                    && mc.level.isEmptyBlock(bp.above())
                    && mirageVisible(mc, player, candidate.add(0, 0.75D, 0))) {
                miragePos = candidate;
                mirageMaxLifeTicks = 130 + nextRandInt(70);
                mirageLifeTicks = mirageMaxLifeTicks;
                mirageSpottedTicks = 0;
                return true;
            }
        }
        return false;
    }

    /** V4.2 Debuff 期间纯客户端三重凝视者幻觉（A: 3D 幻影, B: 2D 微闪眼影, C: 3D 侧后方幻听联动刷背影）。 */
    private static void tickHallucinations(Minecraft mc, Player player) {
        if (player == null || mc.level == null || mc.isPaused()
                || isHudHiddenByGazer() || !hasDreamGlitchDebuff(player)) {
            if (hallucinationsActive) {
                clearHallucinations();
            }
            return;
        }
        if (!hallucinationsActive) {
            clearHallucinations();
            hallucinationsActive = true;
        }

        if (!hallucSoundsLookedUp && tickCounter % 40 == 0) {
            SoundEvent stare = ForgeRegistries.SOUND_EVENTS.getValue(GAZER_STARE_SOUND_ID);
            SoundEvent vanish = ForgeRegistries.SOUND_EVENTS.getValue(GAZER_VANISH_SOUND_ID);
            if (stare != null) {
                cachedStareSound = stare;
            }
            if (vanish != null) {
                cachedVanishSound = vanish;
            }
            if (cachedStareSound != null && cachedVanishSound != null) {
                hallucSoundsLookedUp = true;
            }
        }

        // A. 3D 眼角余光/背后假凝视者幻影
        if (miragePos != null) {
            mirageLifeTicks--;
            Vec3 mirageCenter = miragePos.add(0.0D, 0.75D, 0.0D);
            double distSq = mirageCenter.distanceToSqr(player.getEyePosition());
            if (mirageLifeTicks <= 0 || distSq > 36.0D * 36.0D) {
                miragePos = null;
                mirageLifeTicks = 0;
                mirageSpottedTicks = 0;
                mirageCooldownTicks = 120 + nextRandInt(141);
            } else {
                Vec3 dir = mirageCenter.subtract(player.getEyePosition()).normalize();
                double dot = player.getLookAngle().normalize().dot(dir);
                if (dot > 0.88D && mirageSpottedTicks == 0 && mirageVisible(mc, player, mirageCenter)) {
                    mirageSpottedTicks = 7 + nextRandInt(5); // 0.35~0.55s
                } else if (mirageSpottedTicks > 0) {
                    mirageSpottedTicks--;
                    if (mirageSpottedTicks == 0) {
                        Vec3 vanishAt = mirageCenter;
                        miragePos = null;
                        mirageLifeTicks = 0;
                        mirageCooldownTicks = 120 + nextRandInt(141);
                        glitchIntensity = Math.max(glitchIntensity, 0.72F);
                        holdTicks = Math.max(holdTicks, 8);
                        if (cachedVanishSound != null) {
                            mc.level.playLocalSound(
                                    vanishAt.x, vanishAt.y, vanishAt.z,
                                    cachedVanishSound, SoundSource.HOSTILE,
                                    0.24F, 0.80F + nextRandFloat() * 0.14F, false
                            );
                        }
                    }
                }
            }
        } else {
            if (--mirageCooldownTicks <= 0 && !spawnMirage(mc, player, false)) {
                mirageCooldownTicks = 60 + nextRandInt(60);
            }
        }

        // B. 极速微闪粗像素屏幕眼影
        if (eyeFlashTicks > 0) {
            eyeFlashTicks--;
        } else if (eyeFlashCooldownTicks > 0) {
            eyeFlashCooldownTicks--;
        } else {
            eyeFlashMaxTicks = 3 + nextRandInt(3); // 0.15~0.25s 一闪而过
            eyeFlashTicks = eyeFlashMaxTicks;
            float nx = 0.20F;
            float ny = 0.20F;
            for (int attempt = 0; attempt < 6; attempt++) {
                float cx = 0.10F + nextRandFloat() * 0.80F;
                float cy = 0.10F + nextRandFloat() * 0.80F;
                nx = cx;
                ny = cy;
                if (cx < 0.38F || cx > 0.62F || cy < 0.38F || cy > 0.62F) {
                    break;
                }
            }
            eyeFlashNx = nx;
            eyeFlashNy = ny;
            eyeFlashScale = 0.28F + nextRandFloat() * 0.18F;
            int[] flashFrames = {0, 1, 2, 7};
            eyeFlashFrame = flashFrames[nextRandInt(flashFrames.length)];
            eyeFlashCooldownTicks = 240 + nextRandInt(240); // 12~24s
        }

        // C. 3D 侧后方全损幻听 + 45% 声影联动刷背影
        if (audioHallucCooldownTicks > 0) {
            audioHallucCooldownTicks--;
        } else {
            SoundEvent pick = (nextRandInt(100) < 65) ? cachedStareSound : cachedVanishSound;
            if (pick != null) {
                Vec3 eye = player.getEyePosition();
                Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
                float sign = (nextRandInt(2) == 0) ? 1.0F : -1.0F;
                float ang = sign * (105.0F + nextRandFloat() * 60.0F);
                double dist = 5.5D + nextRandFloat() * 4.0D;
                Vec3 offset = forward.yRot((float) Math.toRadians(ang)).scale(dist);
                mc.level.playLocalSound(
                        eye.x + offset.x, eye.y + (nextRandFloat() - 0.5F) * 1.4D, eye.z + offset.z,
                        pick, SoundSource.HOSTILE,
                        0.18F + nextRandFloat() * 0.10F,
                        0.72F + nextRandFloat() * 0.18F,
                        false
                );
            }
            if (miragePos == null && nextRandInt(100) < 45) {
                spawnMirage(mc, player, true);
            }
            audioHallucCooldownTicks = 220 + nextRandInt(220); // 11~22s
        }
    }

    private static void stopTapeStaticImmediately() {
        if (tapeStaticInstance != null) {
            tapeStaticInstance.stopImmediately();
            tapeStaticInstance = null;
        }
    }

    private static void tickTapeStatic(Minecraft mc, Player player) {
        if (isAudioCutout()) {
            audioDistortion = 0.0F;
        } else {
            float target = Mth.clamp(effectivePower(player), 0.0F, 1.0F);
            audioDistortion = Mth.lerp(0.10F, audioDistortion, target);
            if (audioDistortion < 0.01F) {
                audioDistortion = 0.0F;
            }
        }

        if (!tapeStaticLookedUp && tickCounter % 40 == 0) {
            SoundEvent found = ForgeRegistries.SOUND_EVENTS.getValue(TAPE_STATIC_ID);
            if (found != null) {
                cachedTapeStatic = found;
                tapeStaticLookedUp = true;
            }
        }
        if (cachedTapeStatic == null || mc.isPaused()) {
            return;
        }
        if (audioDistortion >= 0.14F && !isAudioCutout()) {
            if (tapeStaticInstance == null || tapeStaticInstance.isStopped()) {
                tapeStaticInstance = new TapeStaticLoopInstance(cachedTapeStatic);
                mc.getSoundManager().play(tapeStaticInstance);
            }
        } else if (tapeStaticInstance != null && !tapeStaticInstance.isStopped()) {
            tapeStaticInstance.beginFadeOut(isAudioCutout());
        }
    }

    /** 懒加载无缝循环全损 VHS 坏道底噪实例（纯原生 SoundSource.MUSIC）。 */
    private static final class TapeStaticLoopInstance extends AbstractTickableSoundInstance {
        private boolean fadingOut = false;
        private boolean fastCut = false;

        private TapeStaticLoopInstance(SoundEvent event) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.005F;
            this.pitch = 1.0F;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        private void beginFadeOut(boolean instant) {
            this.fadingOut = true;
            this.fastCut = instant;
        }

        private void stopImmediately() {
            this.volume = 0.0F;
            this.stop();
        }

        @Override
        public void tick() {
            if (isAudioCutout()) {
                this.volume = 0.001F;
                this.stop();
                return;
            }
            float d = audioDistortion;
            if (fadingOut || d < 0.12F) {
                float step = fastCut ? 0.12F : 0.025F;
                this.volume = Math.max(0.0F, this.volume - step);
                if (this.volume <= 0.004F) {
                    this.stop();
                }
                return;
            }
            float targetVol = Mth.clamp(0.02F + d * 0.28F, 0.001F, 0.30F);
            this.volume = Mth.lerp(0.14F, this.volume, targetVol);
            float drift = Mth.sin(tickCounter * 0.055F) * 0.05F;
            this.pitch = Mth.clamp(1.00F - d * 0.14F + drift, 0.82F, 1.02F);
        }
    }

    /** 0) 潜伏空屏期与跳杀期间隐藏第一人称手部与手持物品（等效 F1）。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        if (isHudHiddenByGazer()) {
            event.setCanceled(true);
        }
    }

    /** 1) AFTER_PARTICLES 绘制 3D 凝视者幻影；AFTER_LEVEL 降低 3D 世界分辨率 + VHS 水平切片（绝不糊 HUD/小地图/物品栏）。 */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            if (miragePos != null && !isHudHiddenByGazer()) {
                renderHallucinationMirage(event, mc);
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || lowResDisabled) {
            return;
        }
        float power = Mth.clamp(effectivePower(mc.player), 0.0F, 1.0F);
        boolean lurkLowRes = lurkHideHudTicks > 0 && burstTicks == 0;
        if (power < 0.14F && burstTicks <= 0 && !lurkLowRes) {
            return;
        }

        int pixelScale;
        if (burstTicks > 0) {
            int elapsed = BURST_MAX_TICKS - burstTicks;
            pixelScale = (elapsed < BURST_ACTIVE_END)
                    ? (elapsed > 36 ? 8 : 6)
                    : Math.max(3, 6 - (elapsed - BURST_ACTIVE_END) / 6);
        } else if (lurkLowRes && power < 0.34F) {
            pixelScale = 2;
        } else if (power >= 0.80F) {
            pixelScale = 6;
        } else if (power >= 0.58F) {
            pixelScale = 4;
        } else if (power >= 0.34F) {
            pixelScale = 3;
        } else {
            pixelScale = 2;
        }

        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.frameBufferId <= 0 || main.width < 64 || main.height < 36) {
            return;
        }

        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (prevDraw != main.frameBufferId) {
            return;
        }

        int lowW = Math.max(64, main.width / pixelScale);
        int lowH = Math.max(36, main.height / pixelScale);
        boolean scissorWasOn = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        try {
            if (lowResTarget == null) {
                lowResTarget = new TextureTarget(lowW, lowH, false, Minecraft.ON_OSX);
            } else if (lowResTarget.width != lowW || lowResTarget.height != lowH) {
                lowResTarget.resize(lowW, lowH, Minecraft.ON_OSX);
            }
            if (lowResTarget.frameBufferId <= 0) {
                return;
            }
            if (scissorWasOn) {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, main.width, main.height,
                    0, 0, lowW, lowH,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR
            );

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, lowW, lowH,
                    0, 0, main.width, main.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST
            );

            if (power >= 0.45F || burstTicks > 0) {
                int slices = burstTicks > 0 ? ((BURST_MAX_TICKS - burstTicks) > 36 ? 6 : 4) : 2;
                int seed = (tickCounter / 2) * 0x9E3779B9 + 0x51F15E35;
                for (int i = 0; i < slices; i++) {
                    int s = hash(seed ^ (i * 0x85EBCA6B));
                    int stripFrac = 3 + Math.floorMod(s, 5);
                    int dstH = Math.max(4, (main.height * stripFrac) / 100);
                    int dstY0 = Math.floorMod(s >>> 6, Math.max(1, main.height - dstH));
                    int dstY1 = Math.min(main.height, dstY0 + dstH);
                    int srcY0 = (dstY0 * lowH) / main.height;
                    int srcY1 = Math.max(srcY0 + 1, (dstY1 * lowH) / main.height);
                    int mag = 6 + Math.floorMod(s >>> 14, burstTicks > 0 ? 18 : 10);
                    int shift = ((s & 1) == 0 ? mag : -mag);
                    GL30.glBlitFramebuffer(
                            0, srcY0, lowW, Math.min(lowH, srcY1),
                            shift, dstY0, main.width + shift, dstY1,
                            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST
                    );
                }
            }
        } catch (Throwable t) {
            lowResDisabled = true;
            releaseLowResTarget();
        } finally {
            if (scissorWasOn) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
            main.bindWrite(true);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        }
    }

    private static void renderHallucinationMirage(RenderLevelStageEvent event, Minecraft mc) {
        ensureMirageModel();
        if (mirageRoot == null || miragePos == null || mc.player == null) {
            return;
        }
        float partialTick = event.getPartialTick();
        float age = tickCounter + partialTick;
        float elapsed = mirageMaxLifeTicks - mirageLifeTicks;
        float fadeIn = Mth.clamp(elapsed / 10.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp(mirageLifeTicks / 12.0F, 0.0F, 1.0F);
        float flicker = mirageSpottedTicks > 0
                ? (((tickCounter & 1) == 0) ? 0.92F : 0.35F)
                : (0.85F + 0.15F * Mth.sin(age * 0.65F));
        float alpha = Mth.clamp(0.76F * fadeIn * fadeOut * flicker, 0.0F, 0.90F);
        if (alpha <= 0.03F) {
            return;
        }

        // 复刻 DreamGazerModel 异轴乱转与微抖动画（零调用 setupAnim(null) 防 NPE）
        mirageCore.resetPose();
        mirageRingA.resetPose();
        mirageRingB.resetPose();
        mirageRingC.resetPose();
        mirageF1.resetPose();
        mirageF2.resetPose();
        mirageF3.resetPose();
        mirageF4.resetPose();
        mirageF5.resetPose();
        mirageF6.resetPose();

        float stare = mirageSpottedTicks > 0 ? 1.0F : 0.55F;
        float bob = Mth.sin(age * 0.085F) * 1.15F;
        float jitter = stare * 0.09F;
        float spd = 1.0F + stare * 2.4F;
        mirageCore.y += bob;
        mirageCore.yRot += Mth.sin(age * 0.72F) * jitter;
        mirageCore.xRot += Mth.cos(age * 0.61F) * jitter;

        mirageRingA.y += bob * 0.85F;
        mirageRingA.xRot += age * 0.023F * spd;
        mirageRingA.yRot += age * 0.037F * spd;
        mirageRingA.zRot += age * 0.014F * spd;

        mirageRingB.y += bob * 1.05F;
        mirageRingB.xRot -= age * 0.029F * spd;
        mirageRingB.yRot += age * 0.019F * spd;
        mirageRingB.zRot -= age * 0.041F * spd;

        mirageRingC.y += bob * 0.75F;
        mirageRingC.xRot += age * 0.043F * spd;
        mirageRingC.yRot -= age * 0.031F * spd;

        mirageF1.y += Mth.sin(age * 0.11F + 0.4F) * 1.4F;
        mirageF2.y += Mth.sin(age * 0.09F + 1.9F) * 1.6F;
        mirageF3.y += Mth.sin(age * 0.13F + 3.1F) * 1.3F;
        mirageF4.y += Mth.sin(age * 0.10F + 4.2F) * 1.5F;
        mirageF5.y += Mth.sin(age * 0.12F + 2.3F) * 1.4F;
        mirageF6.y += Mth.sin(age * 0.08F + 5.0F) * 1.6F;
        mirageF1.yRot += age * 0.04F * spd;
        mirageF2.yRot -= age * 0.035F * spd;
        mirageF3.zRot += age * 0.03F * spd;
        mirageF4.xRot += age * 0.032F * spd;
        mirageF5.yRot += age * 0.028F * spd;
        mirageF6.zRot -= age * 0.045F * spd;

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 mirageCenter = miragePos.add(0.0D, 0.75D, 0.0D);
        Vec3 toPlayer = mc.player.getEyePosition(partialTick).subtract(mirageCenter);
        float yawToPlayer = (float) (Mth.atan2(toPlayer.z, toPlayer.x) * (180.0D / Math.PI)) - 90.0F;
        float shakeX = mirageSpottedTicks > 0 ? ((hash(tickCounter * 41) % 3) - 1) * 0.08F : 0.0F;
        float ghostShift = ((tickCounter & 2) == 0 ? 0.09F : -0.09F);

        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // 1) 主体半透明冷紫暗红幻影
        pose.pushPose();
        pose.translate(miragePos.x - cam.x + shakeX, miragePos.y - cam.y, miragePos.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yawToPlayer));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityTranslucent(GAZER_ENTITY_TEX));
        mirageRoot.render(pose, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.96F, 0.80F, 0.92F, alpha);
        // 2) 自发光眼纹层
        VertexConsumer glowVc = buffers.getBuffer(RenderType.entityTranslucentEmissive(GAZER_ENTITY_GLOW_TEX));
        mirageRoot.render(pose, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                1.0F, 0.84F, 0.94F, Mth.clamp(alpha * 0.92F, 0.0F, 1.0F));
        pose.popPose();

        // 3) 极轻偏置 ±0.09 格暗红重影
        pose.pushPose();
        pose.translate(miragePos.x - cam.x + ghostShift, miragePos.y - cam.y, miragePos.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yawToPlayer));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer ghostVc = buffers.getBuffer(RenderType.entityTranslucent(GAZER_ENTITY_TEX));
        mirageRoot.render(pose, ghostVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.95F, 0.16F, 0.24F, alpha * 0.24F);
        pose.popPose();

        buffers.endBatch();
    }

    /**
     * 2) 潜伏空屏与跳杀专用 HUD 抢占层（等效 F1）：潜伏期纯空屏隐去全部 HUD；跳杀期叠加血红渐染 + 低清巨眼裂口 + 满屏血红文字。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        if (burstTicks <= 0) {
            if (lurkHideHudTicks > 0) {
                event.setCanceled(true);
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int elapsed = BURST_MAX_TICKS - burstTicks;
        boolean fading = elapsed >= BURST_ACTIVE_END;
        float fade = fading
                ? Mth.clamp((BURST_MAX_TICKS - elapsed) / (float) (BURST_MAX_TICKS - BURST_ACTIVE_END), 0.0F, 1.0F)
                : 1.0F;
        float fadeCurve = fade * fade;
        float blood = fading ? 1.0F : Mth.clamp(elapsed / 52.0F, 0.0F, 1.0F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            // 1) 血红渐染全屏滤镜（绝无纯黑遮屏，玩家始终隐约看到低清像素化的世界在滴血崩塌）
            int washAlpha = Mth.clamp(Math.round(Mth.lerp(blood, 0.10F, 0.58F) * 255.0F * fadeCurve), 0, 175);
            if (washAlpha > 1) {
                g.fill(0, 0, w, h, (washAlpha << 24) | 0x4A0308);
            }

            // 2) 脉动猩红重暗角
            float pulse = 0.88F + 0.12F * Mth.sin(tickCounter * 0.45F);
            int vigMax = Mth.clamp(Math.round(Mth.lerp(blood, 78.0F, 176.0F) * pulse * fadeCurve), 0, 190);
            if (vigMax > 4) {
                int band = Math.max(18, Math.min(w, h) / 4);
                int steps = 6;
                for (int i = 0; i < steps; i++) {
                    int t = Math.max(2, band / steps);
                    int a = (vigMax * (steps - i)) / steps;
                    int col = (a << 24) | 0x280105;
                    int d = i * t;
                    g.fill(0, d, w, d + t, col);
                    g.fill(0, h - d - t, w, h - d, col);
                    g.fill(d, d + t, d + t, h - d - t, col);
                    g.fill(w - d - t, d + t, w - d, h - d - t, col);
                }
            }

            // 3) 猩红暗扫描线
            int scanAlpha = Mth.clamp(Math.round((28.0F + 26.0F * blood) * fadeCurve), 0, 64);
            int scanCol = (scanAlpha << 24) | 0x160104;
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, scanCol);
            }

            // 4) 凝视怪巨眼裂口・复眼獠牙 8 帧序列动画（4x2 @ 256x256）
            int frame;
            if (fading) {
                frame = 7;
            } else if (elapsed < 7) {
                frame = 0;
            } else if (elapsed < 15) {
                frame = 1;
            } else if (elapsed < 23) {
                frame = 2;
            } else if (elapsed < 32) {
                frame = 3;
            } else if (elapsed < 41) {
                frame = 4;
            } else if (elapsed < 50) {
                frame = 5;
            } else {
                frame = ((tickCounter & 2) == 0) ? 6 : 5;
            }
            float zoom = Mth.clamp(elapsed / 60.0F, 0.0F, 1.0F);
            int eyeSize = Math.round(Math.min(w, h) * Mth.lerp(zoom, 0.62F, 1.08F));
            int shakeAmp = fading ? 1 : (elapsed > 36 ? 4 : (elapsed > 18 ? 2 : 1));
            int beatX = Math.floorMod(hash(tickCounter * 37), shakeAmp * 2 + 1) - shakeAmp;
            int beatY = Math.floorMod(hash(tickCounter * 73), shakeAmp * 2 + 1) - shakeAmp;
            int ex = (w - eyeSize) / 2 + beatX;
            int ey = (h - eyeSize) / 2 + beatY;

            drawJumpscareEye(g, ex, ey, eyeSize, frame, blood, fadeCurve);

            // 5) 血红文字刷满屏幕（先于渐隐一起消失）
            if (!ACTIVE_TEXTS.isEmpty()) {
                boolean isZh = mc.options.languageCode != null && mc.options.languageCode.startsWith("zh");
                for (TextStamp st : ACTIVE_TEXTS) {
                    drawTextStamp(g, mc.font, w, h, st, isZh, blood, fadeCurve);
                }
            }
        } finally {
            // 严禁调用 disableBlend()，以免污染后续 Jade/小地图混合状态
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        // 取消全部原版与模组 HUD 及 RenderGuiEvent.Post，等效按 F1
        event.setCanceled(true);
    }

    /** 3) 常规期屏幕覆盖层：克制扫描线/冷黑暗角 + 边缘雪花 + 无边框随机位置文字。 */
    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiEvent.Post event) {
        if (isHudHiddenByGazer()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        float power = Mth.clamp(effectivePower(player), 0.0F, 1.0F);
        if (power <= 0.02F && ACTIVE_TEXTS.isEmpty() && eyeFlashTicks <= 0) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int seed = (tickCounter / 2) * 0x9E3779B9 + 0x7F4A7C15;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            int vigMax = Mth.clamp((int) (power * 72.0F), 0, 88);
            if (vigMax > 6) {
                int band = Math.max(12, Math.min(w, h) / 7);
                int steps = 5;
                for (int i = 0; i < steps; i++) {
                    int t = Math.max(2, band / steps);
                    int a = (vigMax * (steps - i)) / steps;
                    int col = (a << 24) | 0x05060B;
                    int d = i * t;
                    g.fill(0, d, w, d + t, col);
                    g.fill(0, h - d - t, w, h - d, col);
                    g.fill(d, d + t, d + t, h - d - t, col);
                    g.fill(w - d - t, d + t, w - d, h - d - t, col);
                }
            }

            int scanAlpha = Mth.clamp((int) (power * 34.0F), 0, 44);
            int scanColor = (scanAlpha << 24) | 0x06080E;
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, scanColor);
            }

            int snowCount = Math.min(180, 20 + Math.round(power * 110.0F));
            for (int i = 0; i < snowCount; i++) {
                int s1 = hash(seed ^ (i * 0x85EBCA6B));
                int s2 = hash(s1 ^ 0xC2B2AE35);
                int nx = Math.floorMod(s1, Math.max(1, w));
                int ny = Math.floorMod(s2, Math.max(1, h));
                float dx = (nx / (float) Math.max(1, w)) * 2.0F - 1.0F;
                float dy = (ny / (float) Math.max(1, h)) * 2.0F - 1.0F;
                if (Math.max(Math.abs(dx), Math.abs(dy)) < 0.65F) {
                    continue;
                }
                int tone = (s1 >>> 8) & 3;
                int rgb = switch (tone) {
                    case 0 -> 0xDCE8F0;
                    case 1 -> 0x627084;
                    case 2 -> 0x10141C;
                    default -> 0x7EC8D8;
                };
                int na = Mth.clamp((int) ((52 + (s2 & 47)) * (0.4F + power * 0.6F)), 0, 140);
                g.fill(nx, ny, Math.min(w, nx + 2), Math.min(h, ny + 2), (na << 24) | rgb);
            }

            if (!ACTIVE_TEXTS.isEmpty()) {
                boolean isZh = mc.options.languageCode != null && mc.options.languageCode.startsWith("zh");
                for (TextStamp st : ACTIVE_TEXTS) {
                    drawTextStamp(g, mc.font, w, h, st, isZh, 0.0F, 1.0F);
                }
            }

            // V4.2 B. 极速微闪粗像素屏幕眼影（快到怀疑是不是眼花）
            if (eyeFlashTicks > 0 && eyeFlashMaxTicks > 0) {
                float frac = eyeFlashTicks / (float) eyeFlashMaxTicks;
                float flashAlpha = Mth.clamp(0.18F + 0.16F * frac, 0.10F, 0.34F);
                int fSize = Math.round(Math.min(w, h) * eyeFlashScale);
                int fx = Math.round(w * eyeFlashNx) - fSize / 2;
                int fy = Math.round(h * eyeFlashNy) - fSize / 2;
                drawJumpscareEye(g, fx, fy, fSize, eyeFlashFrame, 0.35F, flashAlpha);
            }
        } finally {
            // 严禁调用 disableBlend()，以免污染后续 Jade/小地图等 HUD 混合状态
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void drawJumpscareEye(GuiGraphics g, int x, int y, int size,
                                         int frame, float blood, float alpha) {
        if (alpha <= 0.02F || size <= 8) {
            return;
        }
        int col = Mth.clamp(frame, 0, 7) % 4;
        int row = Mth.clamp(frame, 0, 7) / 4;
        int u = col * 256;
        int v = row * 256;
        float scale = size / 256.0F;
        PoseStack pose = g.pose();
        int jitter = (tickCounter % 3) - 1;

        // 猩红/暗紫色差撕裂重影
        pose.pushPose();
        pose.translate(x + jitter * 2.0F + 3.0F, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(0.98F, 0.10F, 0.18F, alpha * (0.30F + 0.18F * blood));
        g.blit(JUMPSCARE_EYE_TEX, 0, 0, u, v, 256, 256, 1024, 512);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter * 2.0F - 3.0F, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(Mth.lerp(blood, 0.56F, 0.85F), Mth.lerp(blood, 0.30F, 0.08F), Mth.lerp(blood, 0.96F, 0.24F), alpha * 0.24F);
        g.blit(JUMPSCARE_EYE_TEX, 0, 0, u, v, 256, 256, 1024, 512);
        pose.popPose();

        // 本体：随血染进度从冷白/苍紫渐染成腥红
        float tr = 1.0F;
        float tg = Mth.lerp(blood, 0.98F, 0.50F);
        float tb = Mth.lerp(blood, 1.00F, 0.52F);
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(tr, tg, tb, alpha * 0.96F);
        g.blit(JUMPSCARE_EYE_TEX, 0, 0, u, v, 256, 256, 1024, 512);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawTextStamp(GuiGraphics g, Font font, int screenW, int screenH,
                                      TextStamp st, boolean isZh, float bloodTint, float masterAlpha) {
        float lifeFade = st.life < 6 ? Mth.clamp(st.life / 6.0F, 0.0F, 1.0F) : 1.0F;
        float fade = lifeFade * masterAlpha;
        if (fade <= 0.04F) {
            return;
        }
        int cx = Math.round(screenW * st.nx);
        int cy = Math.round(screenH * st.ny);
        int jitter = (Math.floorMod(tickCounter + st.seed, 3)) - 1;
        if (isZh) {
            drawRetroZhStamp(g, screenW, screenH, cx, cy, st.row, st.scale, jitter, bloodTint, fade);
        } else {
            drawStretchedEnStamp(g, font, screenW, screenH, cx, cy, st.row, st.scale, jitter, bloodTint, fade);
        }
    }

    private static void drawRetroZhStamp(GuiGraphics g, int screenW, int screenH, int cx, int cy,
                                         int row, float sc, int jitter, float bloodTint, float fade) {
        int drawW = Math.round(256 * sc);
        int drawH = Math.round(24 * sc);
        int x = Mth.clamp(cx - drawW / 2, -Math.round(drawW * 0.25F), Math.max(0, screenW - Math.round(drawW * 0.75F)));
        int y = Mth.clamp(cy - drawH / 2, 4, Math.max(4, screenH - drawH - 4));

        PoseStack pose = g.pose();
        // 纯字形偏移暗影，无矩形边框
        pose.pushPose();
        pose.translate(x + 1.5F, y + 1.5F, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(Mth.lerp(bloodTint, 0.03F, 0.16F), 0.01F, Mth.lerp(bloodTint, 0.06F, 0.02F), 0.86F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        // 色差重影（血染后偏深红/猩红撕裂）
        pose.pushPose();
        pose.translate(x + jitter + 1.8F, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.98F, Mth.lerp(bloodTint, 0.22F, 0.05F), Mth.lerp(bloodTint, 0.35F, 0.08F), 0.48F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 1.8F, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(Mth.lerp(bloodTint, 0.35F, 0.58F), Mth.lerp(bloodTint, 0.94F, 0.04F), Mth.lerp(bloodTint, 1.0F, 0.06F), 0.38F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        // 本体：常规冷白 -> 跳杀鲜血猩红
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(
                1.0F,
                Mth.lerp(bloodTint, 0.98F, 0.12F),
                Mth.lerp(bloodTint, 1.0F, 0.14F),
                0.96F * fade
        );
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawStretchedEnStamp(GuiGraphics g, Font font, int screenW, int screenH, int cx, int cy,
                                             int row, float sc, int jitter, float bloodTint, float fade) {
        Component text = Component.translatable("fx.goetyarcana.dream_gazer.en." + row);
        float sx = sc * 0.62F;
        float sy = sc * 1.26F;
        int tw = font.width(text);
        int drawW = Math.round(tw * sx);
        int drawH = Math.round(9 * sy);
        float x = Mth.clamp(cx - drawW * 0.5F, 4.0F, Math.max(4.0F, screenW - drawW - 4.0F));
        float y = Mth.clamp(cy - drawH * 0.5F, 4.0F, Math.max(4.0F, screenH - drawH - 4.0F));

        int aMain = Mth.clamp(Math.round(244.0F * fade), 4, 255);
        int aShd = Mth.clamp(Math.round(218.0F * fade), 4, 255);
        int aRed = Mth.clamp(Math.round(124.0F * fade), 4, 255);
        int aAlt = Mth.clamp(Math.round(102.0F * fade), 4, 255);

        int mainRgb = packRgb(1.0F, Mth.lerp(bloodTint, 0.96F, 0.12F), Mth.lerp(bloodTint, 0.98F, 0.14F));
        int shdRgb = packRgb(Mth.lerp(bloodTint, 0.03F, 0.16F), 0.01F, Mth.lerp(bloodTint, 0.06F, 0.02F));
        int altRgb = packRgb(Mth.lerp(bloodTint, 0.35F, 0.58F), Mth.lerp(bloodTint, 0.94F, 0.04F), Mth.lerp(bloodTint, 1.0F, 0.06F));

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + 1.5F, y + 1.5F, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aShd << 24) | shdRgb, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x + jitter + 1.8F, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aRed << 24) | 0xFF1424, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 1.8F, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aAlt << 24) | altRgb, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aMain << 24) | mainRgb, false);
        pose.popPose();
    }

    private static int packRgb(float r, float g, float b) {
        int ri = Mth.clamp(Math.round(r * 255.0F), 0, 255);
        int gi = Mth.clamp(Math.round(g * 255.0F), 0, 255);
        int bi = Mth.clamp(Math.round(b * 255.0F), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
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
