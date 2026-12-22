package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 徊梦凝视者（dream_gazer）V3.2 客户端模拟恐怖引擎（零 Mixin / 零 Shader / 零镜头摇晃 / 零第三方库）。
 *
 * <ol>
 *   <li>真实低分辨率像素化：在 {@code AFTER_LEVEL} 用原生 {@link TextureTarget} + {@code glBlitFramebuffer}
 *       对 3D 游戏世界降采样并以最近邻放大，并叠加轻量 VHS 水平切片错位，绝不糊 HUD/小地图/Jade；</li>
 *   <li>无边框恐怖文字：彻底移除矩形暗底框，仅保留纯字形阴影 + 红青微色差，修复 stage=2 交替轮播；</li>
 *   <li>2.5s 满屏大裂瞳跳杀：前 1.7s 保持满亮度压迫，配心跳抖动与两侧重影裂瞳；</li>
 *   <li>强制掰头/锁视：锁定期随恐惧度渐增拉扯（可反抗），跳杀瞬间强锁视角 1.1s；</li>
 *   <li>HUD 状态隔离：不调用 {@code disableBlend()}，杜绝污染 Jade/小地图混合态。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DreamGazerClientFX {

    private static final ResourceLocation RETRO_ZH_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_gazer_retro_zh.png");
    private static final ResourceLocation JUMPSCARE_FACE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_gazer_jumpscare_face.png");
    private static final ResourceLocation DREAM_GLITCH_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_glitch");
    private static final ResourceLocation TAPE_STATIC_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_gazer_tape_static");

    private static final int BURST_MAX_TICKS = 64; // 3.2 秒全黑人脸跳杀时长
    private static final int MAX_ACTIVE_TEXTS = 6;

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
    private static int silenceCutoutTicks = 0; // 第 4 幕断讯死寂 5.5s 静音窗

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
    private static int jumpWaveMask = 0;

    private static final List<TextStamp> ACTIVE_TEXTS = new ArrayList<>();

    // 强制拉扯视角 / 跳杀硬锁视
    private static BlockPos pullTargetPos = null;
    private static int pullTicksLeft = 0;
    private static boolean pullHardLock = false;

    // 原生 GPU 降采样缓冲（复用以零 GC 开销）
    private static TextureTarget lowResTarget = null;
    private static boolean lowResDisabled = false;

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

    /** 供 DreamAbyssSkyFX 实时读取的死寂/跳杀彻底消音标志。 */
    public static boolean isAudioCutout() {
        return burstTicks > 0 || silenceCutoutTicks > 0;
    }

    /**
     * 服务端驱动视觉崩坏阶段。
     *
     * @param intensity 强度（0.15..1.0；stage=3 且 <=0 时清空全部演出并进入死寂静音）
     * @param stage     0=锁定追问(行0..3), 1=跳杀爆发(行4..6), 2=Debuff/残留低语(行7..8), 3=静默渗透(无文字)
     * @param burst     是否为贴脸跳杀瞬间
     */
    public static void onStareStage(float intensity, int stage, boolean burst) {
        if (stage == 3 && intensity <= 0.0F) {
            clearHaunt();
            silenceCutoutTicks = 110; // 5.5 秒断讯死寂真空静音
            return;
        }
        if (intensity > 0.0F || burst) {
            silenceCutoutTicks = 0;
        }
        float clamped = Mth.clamp(intensity, 0.15F, 1.0F);
        targetIntensity = Math.max(targetIntensity, clamped);
        glitchIntensity = Math.max(glitchIntensity, clamped * 0.85F);
        holdTicks = burst ? BURST_MAX_TICKS + 6 : (stage == 3 ? 38 : 28);
        currentStage = Mth.clamp(stage, 0, 3);

        if (burst) {
            burstTicks = BURST_MAX_TICKS;
            ACTIVE_TEXTS.clear();
            jumpWaveMask = 0;
        } else if (currentStage == 3) {
            // 静默渗透模式：保持无文字，只靠降分辨率和扫描线渗入恐惧
            ACTIVE_TEXTS.clear();
        } else {
            int spawnCount;
            float minScale;
            float maxScale;
            int life;
            if (clamped >= 0.78F) {
                spawnCount = 2 + (nextRandInt(2)); // 2..3 条同时浮现
                minScale = 1.55F;
                maxScale = 2.20F;
                life = 40 + nextRandInt(15);
            } else if (clamped >= 0.55F) {
                spawnCount = 1 + (nextRandInt(2)); // 1..2 条
                minScale = 1.50F;
                maxScale = 2.05F;
                life = 42 + nextRandInt(15);
            } else {
                spawnCount = (nextRandInt(4) == 0) ? 2 : 1; // 偶尔 2 条
                minScale = 1.45F;
                maxScale = 1.85F;
                life = 44 + nextRandInt(15);
            }
            for (int i = 0; i < spawnCount; i++) {
                int row = pickRowForStage(currentStage);
                spawnRandomText(row, life + i * 4, minScale, maxScale, false);
            }
        }
    }

    /**
     * 服务端触发强行拉扯视角或跳杀锁视。
     *
     * @param targetPos 目标凝视者位置
     * @param hardLock  true=跳杀 1.1s 强制定格对准裂瞳；false=锁定期可反抗拉扯
     */
    public static void onPullView(BlockPos targetPos, boolean hardLock) {
        pullTargetPos = targetPos;
        pullHardLock = hardLock;
        pullTicksLeft = hardLock ? 22 : 6;
    }

    private static void clearHaunt() {
        pullTargetPos = null;
        pullHardLock = false;
        pullTicksLeft = 0;
        burstTicks = 0;
        holdTicks = 0;
        targetIntensity = 0.0F;
        glitchIntensity = 0.0F;
        currentStage = 0;
        jumpWaveMask = 0;
        ACTIVE_TEXTS.clear();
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

    private static void spawnAnchoredText(int row, float nx, float ny, int life, float scale) {
        if (ACTIVE_TEXTS.size() >= MAX_ACTIVE_TEXTS) {
            ACTIVE_TEXTS.remove(0);
        }
        int seed = hash(tickCounter * 79 + textRngSeq * 313 + row * 17);
        ACTIVE_TEXTS.add(new TextStamp(Mth.clamp(row, 0, 8), nx, ny, scale, Math.max(8, life), seed));
    }

    private static void spawnRandomText(int row, int life, float minScale, float maxScale, boolean cornerOnly) {
        if (ACTIVE_TEXTS.size() >= MAX_ACTIVE_TEXTS) {
            ACTIVE_TEXTS.remove(0);
        }
        float bestNx = cornerOnly ? 0.22F : 0.28F;
        float bestNy = cornerOnly ? 0.20F : 0.24F;
        for (int attempt = 0; attempt < 8; attempt++) {
            float cx;
            float cy;
            if (cornerOnly) {
                int corner = nextRandInt(4);
                boolean right = (corner & 1) != 0;
                boolean bottom = (corner & 2) != 0;
                cx = right ? (0.72F + nextRandFloat() * 0.12F) : (0.16F + nextRandFloat() * 0.12F);
                cy = bottom ? (0.64F + nextRandFloat() * 0.20F) : (0.12F + nextRandFloat() * 0.22F);
            } else {
                cx = 0.16F + nextRandFloat() * 0.68F;
                cy = 0.10F + nextRandFloat() * 0.72F;
                // 避开正中央准星小圈
                if (Math.abs(cx - 0.50F) < 0.11F && Math.abs(cy - 0.50F) < 0.11F) {
                    continue;
                }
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
            return 7 + (stage2Toggle++ & 1); // 7..8 交替轮播，杜绝卡死在同一句
        }
        return (stage0Seq++ % 4); // 0..3 顺序轮播追问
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
        tickCounter++;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;

        if (mc.level == null) {
            releaseLowResTarget();
            stopTapeStaticImmediately();
            silenceCutoutTicks = 0;
            audioDistortion = 0.0F;
            clearHaunt();
            return;
        }

        if (silenceCutoutTicks > 0) {
            silenceCutoutTicks--;
        }

        if (burstTicks > 0) {
            burstTicks--;
            int elapsed = BURST_MAX_TICKS - burstTicks;
            if (elapsed == 11 && (jumpWaveMask & 1) == 0) {
                jumpWaveMask |= 1;
                spawnAnchoredText(pickRowForStage(1), 0.50F, 0.86F, 48, 2.35F);
            } else if (elapsed == 22 && (jumpWaveMask & 2) == 0) {
                jumpWaveMask |= 2;
                spawnRandomText(pickRowForStage(0), 38, 1.55F, 2.00F, true);
            } else if (elapsed == 32 && (jumpWaveMask & 4) == 0) {
                jumpWaveMask |= 4;
                int c = 1 + nextRandInt(2);
                for (int i = 0; i < c; i++) {
                    int r = (i == 0) ? pickRowForStage(1) : pickRowForStage(0);
                    spawnRandomText(r, 30, 1.55F, 2.05F, true);
                }
            } else if (elapsed == 42 && (jumpWaveMask & 8) == 0) {
                jumpWaveMask |= 8;
                int c = 1 + nextRandInt(2);
                for (int i = 0; i < c; i++) {
                    int r = (i == 0) ? pickRowForStage(0) : pickRowForStage(1);
                    spawnRandomText(r, 22, 1.55F, 2.05F, true);
                }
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

        // 强制掰头/跳杀锁视（平滑插值，无随机摇晃）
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
                spawnRandomText(pickRowForStage(2), 36 + nextRandInt(13), 1.40F, 1.80F, false);
            }
        }

        tickTapeStatic(mc, player);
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

    /** 懒加载无缝循环 VHS 磁带坏道失真底噪实例（纯原生 SoundSource.MUSIC）。 */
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
            float targetVol = Mth.clamp(0.02F + d * 0.26F, 0.001F, 0.28F);
            this.volume = Mth.lerp(0.14F, this.volume, targetVol);
            float drift = Mth.sin(tickCounter * 0.055F) * 0.04F;
            this.pitch = Mth.clamp(1.00F - d * 0.12F + drift, 0.86F, 1.02F);
        }
    }

    /** 1) 真实游戏分辨率降低 + 轻量 VHS 水平切片错位（仅作用 3D 世界，不糊 HUD 与 Jade）。 */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || lowResDisabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        float power = Mth.clamp(effectivePower(mc.player), 0.0F, 1.0F);
        if (power < 0.14F && burstTicks <= 0) {
            return;
        }

        int pixelScale;
        if (burstTicks > 0) {
            pixelScale = burstTicks > 18 ? 7 : 5;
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
        // 避免误伤光影/小地图的中间离屏帧缓冲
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

            // 第一步：主画面线性下采样至低分辨率缓冲
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, main.width, main.height,
                    0, 0, lowW, lowH,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR
            );

            // 第二步：最近邻硬像素放大回主缓冲，呈现真实低清马赛克感
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, lowW, lowH,
                    0, 0, main.width, main.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST
            );

            // 第三步：高恐惧/跳杀时叠加轻量 VHS 水平切片错位
            if (power >= 0.45F || burstTicks > 0) {
                int slices = burstTicks > 0 ? 4 : 2;
                int seed = (tickCounter / 2) * 0x9E3779B9 + 0x51F15E35;
                for (int i = 0; i < slices; i++) {
                    int s = hash(seed ^ (i * 0x85EBCA6B));
                    int stripFrac = 3 + Math.floorMod(s, 5); // 3%~7% 屏高
                    int dstH = Math.max(4, (main.height * stripFrac) / 100);
                    int dstY0 = Math.floorMod(s >>> 6, Math.max(1, main.height - dstH));
                    int dstY1 = Math.min(main.height, dstY0 + dstH);
                    int srcY0 = (dstY0 * lowH) / main.height;
                    int srcY1 = Math.max(srcY0 + 1, (dstY1 * lowH) / main.height);
                    int mag = 6 + Math.floorMod(s >>> 14, burstTicks > 0 ? 15 : 10);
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

    /** 2) 屏幕覆盖层：克制扫描线/暗角 + 2.5s 满屏大裂瞳跳杀 + 彻底无边框文字。 */
    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        float power = Mth.clamp(effectivePower(player), 0.0F, 1.0F);
        if (power <= 0.02F && burstTicks <= 0 && ACTIVE_TEXTS.isEmpty()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int seed = (tickCounter / 2) * 0x9E3779B9 + 0x7F4A7C15;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            // 全黑人脸跳杀三段式演出（3.2s）：纯黑降临 -> 人脸缓慢逼近 -> 闪断回归
            if (burstTicks > 0) {
                int elapsed = BURST_MAX_TICKS - burstTicks; // 0..63
                if (elapsed < 7) {
                    // 0.00~0.35s：彻底纯黑，什么都看不到
                    g.fill(0, 0, w, h, 0xFF000000);
                    return;
                }
                if (elapsed < 56) {
                    // 0.35~2.80s：100% 纯黑遮蔽全部世界与 HUD，恐惧人脸缓慢逼近
                    g.fill(0, 0, w, h, 0xFF000000);
                    float zoom = Mth.clamp((elapsed - 7) / 48.0F, 0.0F, 1.0F);
                    int faceSize = Math.round(Math.min(w, h) * (0.64F + 0.16F * zoom));
                    int beatX = ((hash(tickCounter * 37) & 3) - 1) * (elapsed > 24 ? 2 : 1);
                    int beatY = ((hash(tickCounter * 73) & 3) - 1) * (elapsed > 24 ? 2 : 1);
                    int fx = (w - faceSize) / 2 + beatX;
                    int fy = (h - faceSize) / 2 - Math.round(h * 0.04F) + beatY;

                    drawJumpscareFace(g, fx, fy, faceSize, 0.96F);

                    // 极淡全屏 VHS 扫描线压在人脸层上
                    for (int y = 0; y < h; y += 3) {
                        g.fill(0, y, w, y + 1, 0x2605060A);
                    }

                    if (elapsed >= 11 && !ACTIVE_TEXTS.isEmpty()) {
                        boolean isZh = mc.options.languageCode != null && mc.options.languageCode.startsWith("zh");
                        for (TextStamp st : ACTIVE_TEXTS) {
                            drawTextStamp(g, mc.font, w, h, st, isZh);
                        }
                    }
                    return;
                }
                // 最后 8 tick（2.80~3.20s）：偶发冷黑闪切收尾，骤然跌回低清世界
                if ((elapsed & 1) == 0) {
                    float fadeA = Mth.clamp((BURST_MAX_TICKS - elapsed) / 8.0F, 0.0F, 1.0F);
                    g.fill(0, 0, w, h, 0xDD000000);
                    int faceSize = Math.round(Math.min(w, h) * 0.80F);
                    int fx = (w - faceSize) / 2;
                    int fy = (h - faceSize) / 2 - Math.round(h * 0.04F);
                    drawJumpscareFace(g, fx, fy, faceSize, fadeA * 0.72F);
                    return;
                }
            }

            // 四周柔和冷黑暗角（零硬边矩形感）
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

            // 克制冷暗 CRT 细扫描线
            int scanAlpha = Mth.clamp((int) (power * 34.0F), 0, 44);
            int scanColor = (scanAlpha << 24) | 0x06080E;
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, scanColor);
            }

            // 极轻量老电视边缘雪花点
            int snowCount = Math.min(180, 20 + Math.round(power * 110.0F));
            boolean fullSnow = burstTicks > 0;
            for (int i = 0; i < snowCount; i++) {
                int s1 = hash(seed ^ (i * 0x85EBCA6B));
                int s2 = hash(s1 ^ 0xC2B2AE35);
                int nx = Math.floorMod(s1, Math.max(1, w));
                int ny = Math.floorMod(s2, Math.max(1, h));
                float dx = (nx / (float) Math.max(1, w)) * 2.0F - 1.0F;
                float dy = (ny / (float) Math.max(1, h)) * 2.0F - 1.0F;
                if (!fullSnow && Math.max(Math.abs(dx), Math.abs(dy)) < 0.65F) {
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

            // 彻底无边框多条随机位置恐怖文字（纯字形阴影 + 红青微色差）
            if (!ACTIVE_TEXTS.isEmpty()) {
                boolean isZh = mc.options.languageCode != null && mc.options.languageCode.startsWith("zh");
                for (TextStamp st : ACTIVE_TEXTS) {
                    drawTextStamp(g, mc.font, w, h, st, isZh);
                }
            }
        } finally {
            // 严禁调用 disableBlend()，以免污染后续 Jade/小地图等 HUD 混合状态
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void drawTextStamp(GuiGraphics g, Font font, int screenW, int screenH, TextStamp st, boolean isZh) {
        float fade = st.life < 6 ? Mth.clamp(st.life / 6.0F, 0.0F, 1.0F) : 1.0F;
        if (fade <= 0.04F) {
            return;
        }
        int cx = Math.round(screenW * st.nx);
        int cy = Math.round(screenH * st.ny);
        int jitter = (Math.floorMod(tickCounter + st.seed, 3)) - 1;
        if (isZh) {
            drawRetroZhStamp(g, screenW, screenH, cx, cy, st.row, st.scale, jitter, fade);
        } else {
            drawStretchedEnStamp(g, font, screenW, screenH, cx, cy, st.row, st.scale, jitter, fade);
        }
    }

    private static void drawRetroZhStamp(GuiGraphics g, int screenW, int screenH, int cx, int cy,
                                         int row, float sc, int jitter, float fade) {
        int drawW = Math.round(256 * sc);
        int drawH = Math.round(24 * sc);
        int x = Mth.clamp(cx - drawW / 2, -Math.round(drawW * 0.25F), Math.max(0, screenW - Math.round(drawW * 0.75F)));
        int y = Mth.clamp(cy - drawH / 2, 6, Math.max(6, screenH - drawH - 6));

        PoseStack pose = g.pose();
        // 纯字形偏移暗影，提升浅色天空可读性且无矩形边框
        pose.pushPose();
        pose.translate(x + 1.5F, y + 1.5F, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.03F, 0.03F, 0.06F, 0.85F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        // 轻量暗红/冷青色差重影
        pose.pushPose();
        pose.translate(x + jitter + 1.8F, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.95F, 0.22F, 0.35F, 0.42F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 1.8F, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.35F, 0.94F, 1.0F, 0.38F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();

        // 冷白本体
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(sc, sc, 1.0F);
        RenderSystem.setShaderColor(0.96F, 0.98F, 1.0F, 0.96F * fade);
        g.blit(RETRO_ZH_TEX, 0, 0, 0, row * 24, 256, 24, 256, 256);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawStretchedEnStamp(GuiGraphics g, Font font, int screenW, int screenH, int cx, int cy,
                                             int row, float sc, int jitter, float fade) {
        Component text = Component.translatable("fx.goetyarcana.dream_gazer.en." + row);
        float sx = sc * 0.62F;
        float sy = sc * 1.26F;
        int tw = font.width(text);
        int drawW = Math.round(tw * sx);
        int drawH = Math.round(9 * sy);
        float x = Mth.clamp(cx - drawW * 0.5F, 6.0F, Math.max(6.0F, screenW - drawW - 6.0F));
        float y = Mth.clamp(cy - drawH * 0.5F, 6.0F, Math.max(6.0F, screenH - drawH - 6.0F));
        int aMain = Mth.clamp(Math.round(242.0F * fade), 4, 255);
        int aShd = Mth.clamp(Math.round(216.0F * fade), 4, 255);
        int aRed = Mth.clamp(Math.round(112.0F * fade), 4, 255);
        int aCyn = Mth.clamp(Math.round(104.0F * fade), 4, 255);

        PoseStack pose = g.pose();
        // 纯字形偏移黑影，无背景矩形条
        pose.pushPose();
        pose.translate(x + 1.5F, y + 1.5F, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aShd << 24) | 0x08080F, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x + jitter + 1.8F, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aRed << 24) | 0xFF385C, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 1.8F, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aCyn << 24) | 0x58F0FF, false);
        pose.popPose();

        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(sx, sy, 1.0F);
        g.drawString(font, text, 0, 0, (aMain << 24) | 0xF2F6FA, false);
        pose.popPose();
    }

    private static void drawJumpscareFace(GuiGraphics g, int x, int y, int size, float alpha) {
        if (alpha <= 0.02F || size <= 8) {
            return;
        }
        float scale = size / 256.0F;
        PoseStack pose = g.pose();
        int jitter = (tickCounter % 3) - 1;

        // 极轻暗红/冷青色差微偏移重影
        pose.pushPose();
        pose.translate(x + jitter + 2.5F, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(0.88F, 0.18F, 0.30F, alpha * 0.24F);
        g.blit(JUMPSCARE_FACE_TEX, 0, 0, 0, 0, 256, 256, 256, 256);
        pose.popPose();

        pose.pushPose();
        pose.translate(x - jitter - 2.5F, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(0.28F, 0.88F, 1.0F, alpha * 0.20F);
        g.blit(JUMPSCARE_FACE_TEX, 0, 0, 0, 0, 256, 256, 256, 256);
        pose.popPose();

        // 惨白冷灰人脸本体
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.setShaderColor(0.96F, 0.98F, 1.0F, alpha);
        g.blit(JUMPSCARE_FACE_TEX, 0, 0, 0, 0, 256, 256, 256, 256);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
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
