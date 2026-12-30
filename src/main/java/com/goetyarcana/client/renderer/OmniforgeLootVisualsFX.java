package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * V5.1 万法掉落物全系纯原生 3D 特效与 HUD 蜕变演出中心（零 Mixin、零硬编译依赖）。
 * <ul>
 *   <li>《万法裁律聚晶》：蓄力扩张 6->18 格星环 + 释放 32t 裁决光柱爆发；</li>
 *   <li>《万法织律长袍》：周身 1..3 枚「律法回响」派系星晶公转 + 无视 Boss 致死 18t 护壁爆闪；</li>
 *   <li>《僭神之印》：6.5s 三阶段升级蜕变 HUD 演出、15s 半径 16 格苍金时律星盘穹顶、
 *       半径 6 格暗金禁魔界环与 24t 概率驱逐光柱。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeLootVisualsFX {

    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");
    private static final ResourceLocation CHARM_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/omniforge_resonance_charm.png");
    private static final ResourceLocation USURPER_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/usurper_seal.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final ResourceLocation FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_edict_focus");
    private static final int FULL_BRIGHT = 0xF000F0;

    // VFX 图集网格：8x4（与 OmniforgeAttackVfx 严格对齐）
    private static final int T_RUNE_RING = 0;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_RUNE_BEAM = 22;
    private static final int T_DOME_LATTICE = 24;

    // 11 派系 RGB
    public static final float[][] SCHOOL_RGB = {
            {0.65F, 0.93F, 1.00F}, {0.38F, 0.88F, 0.62F}, {1.00F, 0.45F, 0.17F},
            {0.87F, 0.57F, 1.00F}, {0.38F, 0.87F, 1.00F}, {0.89F, 0.67F, 0.41F},
            {0.76F, 1.00F, 0.98F}, {0.98F, 0.93F, 0.51F}, {0.28F, 0.55F, 1.00F},
            {0.52F, 0.83F, 0.34F}, {0.68F, 0.37F, 1.00F}
    };

    private static final List<EdictBurst> BURSTS = new ArrayList<>();
    private static final List<ShieldFlash> SHIELDS = new ArrayList<>();
    private static final int ASCENSION_DURATION = 130; // 6.5s @ 20tps
    private static int ascensionAge = -1;
    private static int fxTick = 0;

    private static final class EdictBurst {
        final double x, y, z;
        final float maxRadius;
        final boolean fullErase;
        final boolean banishGold;
        int age;
        final int maxAge;

        EdictBurst(double x, double y, double z, float maxRadius,
                   boolean fullErase, boolean banishGold, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.fullErase = fullErase;
            this.banishGold = banishGold;
            this.maxAge = maxAge;
        }
    }

    private static final class ShieldFlash {
        final int entityId;
        int age;
        final int maxAge = 18;

        ShieldFlash(int entityId) {
            this.entityId = entityId;
        }
    }

    private OmniforgeLootVisualsFX() {
    }

    public static void triggerEdictBurst(double x, double y, double z, float radius, boolean fullErase) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, Mth.clamp(radius, 4.0F, 24.0F), fullErase, false, 32)));
    }

    public static void triggerRobeShield(int playerId) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> SHIELDS.add(new ShieldFlash(playerId)));
    }

    public static void triggerEchoWave(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 7.5F, false, false, 18)));
    }

    /** V5.1: 触发 6.5s「织骸共鸣印 -> 僭神之印」三阶段升级蜕变 HUD 演出。 */
    public static void triggerUsurperAscension() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> ascensionAge = 0);
    }

    /** V5.1: 触发 24t 苍金概率驱逐光柱 + 星环爆发。 */
    public static void triggerUsurperBanish(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 3.6F, false, true, 24)));
    }

    public static void clear() {
        BURSTS.clear();
        SHIELDS.clear();
        ascensionAge = -1;
    }

    private static boolean hasFocusTag(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item focus = ForgeRegistries.ITEMS.getValue(FOCUS_ID);
        if (focus != null && stack.is(focus)) return true;
        return stack.hasTag() && stack.getTag().toString().contains("omniforge_edict_focus");
    }

    private static boolean wearingRobe(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.robe_active")
                || player.getPersistentData().getInt("goetyarcana.robe_echo_mask") != 0;
    }

    private static boolean wearingUsurper(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.usurper_active");
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null) return;
        fxTick++;
        if (ascensionAge >= 0 && ++ascensionAge >= ASCENSION_DURATION) {
            ascensionAge = -1;
        }
        for (Iterator<EdictBurst> it = BURSTS.iterator(); it.hasNext(); ) {
            EdictBurst b = it.next();
            if (++b.age >= b.maxAge) it.remove();
        }
        for (Iterator<ShieldFlash> it = SHIELDS.iterator(); it.hasNext(); ) {
            ShieldFlash s = it.next();
            if (++s.age >= s.maxAge) it.remove();
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        boolean anyPlayerEffect = false;
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            if (p.getPersistentData().getInt("goetyarcana.edict_charge") > 0
                    || wearingRobe(p)
                    || wearingUsurper(p)
                    || p.getPersistentData().getLong("goetyarcana.time_slow_until") > now
                    || (p.isUsingItem() && hasFocusTag(p.getUseItem()))) {
                anyPlayerEffect = true;
                break;
            }
        }
        if (BURSTS.isEmpty() && SHIELDS.isEmpty() && !anyPlayerEffect) return;

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick();
        float time = fxTick + pt;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ps.pushPose();
        renderAllBatched(ps, buffers, mc, cam, pt, time, now);
        ps.popPose();
        buffers.endBatch(RenderType.entityTranslucentEmissive(ATLAS_TEX));
    }

    private static void renderAllBatched(PoseStack ps, MultiBufferSource buffers,
                                         Minecraft mc, Vec3 cam, float pt, float time, long now) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        Matrix4f mat = ps.last().pose();

        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);

            int syncedCharge = p.getPersistentData().getInt("goetyarcana.edict_charge");
            int localUse = (p.isUsingItem() && hasFocusTag(p.getUseItem())) ? p.getTicksUsingItem() : 0;
            int charge = Math.max(syncedCharge, localUse);
            if (charge > 0) {
                float ratio = Mth.clamp(charge / 60.0F, 0.0F, 1.0F);
                float rad = Mth.lerp(ratio, 6.0F, 18.0F);
                boolean full = ratio >= 0.85F;
                float cr = full ? 1.0F : 0.78F;
                float cg = full ? 0.84F : 0.90F;
                float cb = full ? 0.42F : 1.0F;
                drawGroundTile(vc, mat, px, py + 0.08F, pz, rad, time * 0.035F, T_RUNE_RING, cr, cg, cb, 0.42F + 0.40F * ratio);
                drawGroundTile(vc, mat, px, py + 0.14F, pz, rad * 0.56F, -time * 0.06F, T_RUNE_RING, 0.88F, 0.74F, 1.0F, 0.55F * ratio);
                drawBeamColumn(vc, mat, px, py, pz, 0.45F + 0.65F * ratio, 5.5F + 10.0F * ratio, time * 0.08F,
                        full ? T_ERASURE_CURTAIN : T_RUNE_BEAM, cr, cg, cb, 0.45F + 0.35F * ratio);
            }

            int echoMask = p.getPersistentData().getInt("goetyarcana.robe_echo_mask") & 0x7FF;
            if (echoMask != 0) {
                int drawn = 0;
                int total = Math.min(3, Integer.bitCount(echoMask));
                for (int i = 0; i < 11 && drawn < 3; i++) {
                    if ((echoMask & (1 << i)) == 0) continue;
                    float ang = time * 0.09F + drawn * (Mth.TWO_PI / Math.max(1, total));
                    float ox = px + Mth.cos(ang) * 0.95F;
                    float oy = py + 1.15F + Mth.sin(time * 0.12F + drawn) * 0.14F;
                    float oz = pz + Mth.sin(ang) * 0.95F;
                    float[] rgb = SCHOOL_RGB[i];
                    drawDiamond(vc, mat, ox, oy, oz, 0.16F, T_RUNE_RING, rgb[0], rgb[1], rgb[2], 0.94F);
                    drawn++;
                }
            }

            // V5.1: 半径 6 格暗金禁魔界环
            if (wearingUsurper(p)) {
                float pulse = 0.24F + 0.08F * Mth.sin(time * 0.08F);
                drawGroundTile(vc, mat, px, py + 0.06F, pz, 6.0F, -time * 0.015F,
                        T_RUNE_RING, 0.92F, 0.72F, 0.34F, pulse);
            }

            // V5.1: 15s 半径 16 格苍金「时律星盘穹顶」（缓慢旋转 + 末段柔和退潮）
            long slowUntil = p.getPersistentData().getLong("goetyarcana.time_slow_until");
            if (slowUntil > now) {
                float remain = (slowUntil - now) - pt;
                float fade = Mth.clamp(remain / 20.0F, 0.0F, 1.0F);
                float dialRad = 16.0F;
                drawGroundTile(vc, mat, px, py + 0.09F, pz, dialRad, time * 0.008F,
                        T_RUNE_RING, 0.76F, 0.90F, 1.00F, 0.34F * fade);
                drawGroundTile(vc, mat, px, py + 0.15F, pz, dialRad * 0.62F, -time * 0.014F,
                        T_RUNE_RING, 1.00F, 0.86F, 0.52F, 0.30F * fade);
                drawDomeShell(vc, mat, px, py, pz, dialRad, time * 0.006F,
                        T_DOME_LATTICE, 0.74F, 0.86F, 1.00F, 0.24F * fade);
            }
        }

        for (EdictBurst b : BURSTS) {
            float t = Mth.clamp((b.age + pt) / (float) b.maxAge, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - t) * (1.0F - t);
            float fade = 1.0F - t * t;
            float bx = (float) (b.x - cam.x);
            float by = (float) (b.y - cam.y + 0.10D);
            float bz = (float) (b.z - cam.z);
            float rad = Math.max(0.8F, b.maxRadius * ease);
            float cr = b.banishGold ? 1.00F : (b.fullErase ? 1.0F : 0.76F);
            float cg = b.banishGold ? 0.88F : (b.fullErase ? 0.80F : 0.92F);
            float cb = b.banishGold ? 0.48F : (b.fullErase ? 0.40F : 1.0F);
            drawGroundTile(vc, mat, bx, by, bz, rad, time * 0.05F, T_RUNE_RING, cr, cg, cb, 0.90F * fade);
            drawBeamColumn(vc, mat, bx, by, bz,
                    Math.max(0.35F, (b.banishGold ? 1.8F : (b.fullErase ? 3.2F : 1.3F)) * (1.0F - t * 0.65F)),
                    b.banishGold ? 24.0F : (b.fullErase ? 28.0F : 10.0F), time * 0.10F,
                    b.fullErase ? T_ERASURE_CURTAIN : T_RUNE_BEAM, cr, cg, cb, 0.90F * fade);
        }

        for (ShieldFlash s : SHIELDS) {
            if (!(mc.level.getEntity(s.entityId) instanceof Player p)) continue;
            float t = Mth.clamp((s.age + pt) / (float) s.maxAge, 0.0F, 1.0F);
            float fade = 1.0F - t;
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);
            float rad = 1.35F + t * 1.45F;
            drawGroundTile(vc, mat, px, py + 0.12F, pz, rad, -time * 0.08F, T_RUNE_RING, 1.0F, 0.90F, 0.56F, 0.92F * fade);
            drawBeamColumn(vc, mat, px, py, pz, rad * 0.72F, 2.8F, time * 0.12F, T_RUNE_BEAM, 0.84F, 0.94F, 1.0F, 0.78F * fade);
        }
    }

    // ==================== V5.1 原生 HUD：升级蜕变演出 + 时缓边缘暗角与倒计时 ====================

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        GuiGraphics gg = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float pt = event.getPartialTick();

        renderTimeSlowOverlay(gg, mc, sw, sh, pt);
        if (ascensionAge >= 0) {
            renderAscensionCutscene(gg, mc.font, sw, sh, ascensionAge + pt);
        }
    }

    private static void renderTimeSlowOverlay(GuiGraphics gg, Minecraft mc, int sw, int sh, float pt) {
        long now = mc.level.getGameTime();
        long slowUntil = mc.player.getPersistentData().getLong("goetyarcana.time_slow_until");
        if (slowUntil <= now) return;
        float remain = Math.max(0.0F, (slowUntil - now) - pt);
        float fade = Mth.clamp(remain / 16.0F, 0.0F, 1.0F);
        int edgeA = (int) (72.0F * fade);
        int edgeTop = (edgeA << 24) | 0x201840;
        int edgeBot = (edgeA << 24) | 0x162448;
        int zero = 0x00182038;
        // 柔和四边暗角（使用 fillGradient，绝无硬切色带）
        gg.fillGradient(0, 0, sw, sh / 5, edgeTop, zero);
        gg.fillGradient(0, sh - sh / 5, sw, sh, zero, edgeBot);

        // 顶部小巧苍金倒计时条（300t = 15s）
        int barW = 128;
        int bx = (sw - barW) / 2;
        int by = 18;
        float ratio = Mth.clamp(remain / 300.0F, 0.0F, 1.0F);
        int bgA = (int) (150.0F * fade);
        gg.fill(bx - 1, by - 1, bx + barW + 1, by + 5, (bgA << 24) | 0x0E0B1A);
        gg.fillGradient(bx, by, bx + Math.round(barW * ratio), by + 4,
                ((int) (220.0F * fade) << 24) | 0xBFE8FF,
                ((int) (220.0F * fade) << 24) | 0xE8C872);
    }

    private static void renderAscensionCutscene(GuiGraphics gg, Font font, int sw, int sh, float tTick) {
        int cx = sw / 2;
        int cy = sh / 2 - 14;
        float globalFade = tTick < 10.0F ? tTick / 10.0F
                : (tTick > 114.0F ? Mth.clamp((ASCENSION_DURATION - tTick) / 16.0F, 0.0F, 1.0F) : 1.0F);
        int backdropA = (int) (132.0F * globalFade);
        gg.fillGradient(0, 0, sw, sh, (backdropA << 24) | 0x0A0614, ((int) (164.0F * globalFade) << 24) | 0x160A1E);

        int iconSize = 64;
        PoseStack ps = gg.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (tTick < 66.0F) {
            // 阶段 1 (0..32t): 织骸共鸣印龟裂微颤
            float crackT = Mth.clamp(tTick / 32.0F, 0.0F, 1.0F);
            float shake = crackT * (tTick < 32.0F ? 2.5F : 4.2F);
            float ox = Mth.sin(tTick * 2.1F) * shake;
            float oy = Mth.cos(tTick * 2.7F) * shake * 0.7F;
            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F - crackT * 0.25F, 1.0F - crackT * 0.35F, globalFade);
            ps.pushPose();
            ps.translate(cx + ox, cy + oy, 0.0F);
            float sc = 1.0F + crackT * 0.14F;
            ps.scale(sc, sc, 1.0F);
            gg.blit(CHARM_TEX, -iconSize / 2, -iconSize / 2, 0.0F, frame * 32.0F, iconSize, iconSize, 32, 256);
            ps.popPose();

            // 绯红十字龟裂辉芒
            int cAlpha = (int) (Mth.clamp(crackT * 1.15F, 0.0F, 1.0F) * 235.0F * globalFade);
            int crackCol = (cAlpha << 24) | 0xFF3E5E;
            int span = Math.round(6.0F + 28.0F * crackT);
            gg.fill(cx - span, cy - 1, cx + span, cy + 1, crackCol);
            gg.fill(cx - 1, cy - span, cx + 1, cy + span, crackCol);
        }

        // 阶段 2 (32..68t): 十一派系星芒依次螺旋汇入裂核
        if (tTick >= 30.0F && tTick <= 72.0F) {
            for (int i = 0; i < 11; i++) {
                float local = (tTick - (30.0F + i * 2.6F)) / 18.0F;
                if (local <= 0.0F || local >= 1.0F) continue;
                float ang = i * (Mth.TWO_PI / 11.0F) + local * 1.8F;
                float dist = Mth.lerp(local * local, 118.0F, 0.0F);
                int sx = cx + Math.round(Mth.cos(ang) * dist);
                int sy = cy + Math.round(Mth.sin(ang) * dist);
                float[] rgb = SCHOOL_RGB[i];
                int col = ((int) (240.0F * Mth.sin(local * Mth.PI)) << 24)
                        | ((int) (rgb[0] * 255.0F) << 16)
                        | ((int) (rgb[1] * 255.0F) << 8)
                        | (int) (rgb[2] * 255.0F);
                gg.fill(sx - 4, sy - 4, sx + 4, sy + 4, col);
            }
        }

        // 阶段 3 (66..130t): 新神印定格旋转 + 柔和星白闪光 + 两拍台词
        if (tTick >= 66.0F) {
            float revealT = Mth.clamp((tTick - 66.0F) / 22.0F, 0.0F, 1.0F);
            float haloSc = 1.45F + 0.35F * Mth.sin(tTick * 0.08F);
            RenderSystem.setShaderColor(1.0F, 0.84F, 0.56F, 0.72F * globalFade * revealT);
            ps.pushPose();
            ps.translate(cx, cy, 0.0F);
            ps.mulPose(Axis.ZP.rotationDegrees(tTick * 0.8F));
            ps.scale(haloSc, haloSc, 1.0F);
            gg.blit(HALO_TEX, -48, -48, 0.0F, 0.0F, 96, 96, 128, 128);
            ps.popPose();

            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, globalFade * revealT);
            ps.pushPose();
            ps.translate(cx, cy, 0.0F);
            float sc = Mth.lerp(revealT, 0.65F, 1.15F);
            ps.scale(sc, sc, 1.0F);
            gg.blit(USURPER_TEX, -iconSize / 2, -iconSize / 2, 0.0F, frame * 32.0F, iconSize, iconSize, 32, 256);
            ps.popPose();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 柔和星白渐隐闪光（64..74t，严禁硬切色带）
        if (tTick >= 64.0F && tTick <= 76.0F) {
            float ft = 1.0F - Math.abs(tTick - 68.0F) / 8.0F;
            int fa = (int) (Mth.clamp(ft, 0.0F, 1.0F) * 190.0F);
            gg.fillGradient(0, 0, sw, sh, (fa << 24) | 0xFFF4DC, (fa << 24) | 0xFFE6EC);
        }

        // 两拍铭文淡入
        if (tTick >= 72.0F) {
            float a1 = Mth.clamp((tTick - 72.0F) / 14.0F, 0.0F, 1.0F) * globalFade;
            if (a1 > 0.04F) {
                Component line1 = Component.translatableWithFallback(
                        "omniforge.goetyarcana.ascension.line1", "「祂被放逐了。」");
                int c1 = ((int) (255.0F * a1) << 24) | 0xF4E4B4;
                gg.drawCenteredString(font, line1, cx, cy + 50, c1);
            }
        }
        if (tTick >= 88.0F) {
            float a2 = Mth.clamp((tTick - 88.0F) / 16.0F, 0.0F, 1.0F) * globalFade;
            if (a2 > 0.04F) {
                Component line2 = Component.translatableWithFallback(
                        "omniforge.goetyarcana.ascension.line2", "「而祂的律法，选择了你。」");
                int c2 = ((int) (255.0F * a2) << 24) | 0xFF8C9E;
                gg.drawCenteredString(font, line2, cx, cy + 66, c2);
            }
        }
        gg.flush();
    }

    // ==================== 图集辅助绘制 ====================

    private static float tileU0(int tile) { return (tile % 8) / 8.0F; }
    private static float tileV0(int tile) { return (tile / 8) / 4.0F; }

    private static void drawGroundTile(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                       float half, float rot, int tile, float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        float co = Mth.cos(rot), si = Mth.sin(rot);
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        float[][] uvs = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(r, g, b, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
        for (int i = 3; i >= 0; i--) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(r, g, b, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        }
    }

    private static void drawBeamColumn(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                       float radius, float height, float rot, int tile,
                                       float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        int sides = 6;
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * (Mth.TWO_PI / sides);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / sides);
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(mat, x0, baseY, z0).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x1, baseY, z1).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x1, baseY + height, z1).color(r, g, b, a * 0.25F).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x0, baseY + height, z0).color(r, g, b, a * 0.25F).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
    }

    private static void drawDomeShell(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                      float radius, float rot, int tile,
                                      float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        int segs = 20;
        int rings = 5;
        for (int ri = 0; ri < rings; ri++) {
            float phi0 = (ri / (float) rings) * (Mth.HALF_PI * 0.92F);
            float phi1 = ((ri + 1) / (float) rings) * (Mth.HALF_PI * 0.92F);
            float r0 = Mth.cos(phi0) * radius, y0 = baseY + Mth.sin(phi0) * (radius * 0.65F);
            float r1 = Mth.cos(phi1) * radius, y1 = baseY + Mth.sin(phi1) * (radius * 0.65F);
            float a0f = a * (1.0F - ri * 0.12F);
            float a1f = a * (1.0F - (ri + 1) * 0.14F);
            for (int si = 0; si < segs; si++) {
                float th0 = rot + si * (Mth.TWO_PI / segs);
                float th1 = rot + (si + 1) * (Mth.TWO_PI / segs);
                float x00 = cx + Mth.cos(th0) * r0, z00 = cz + Mth.sin(th0) * r0;
                float x10 = cx + Mth.cos(th1) * r0, z10 = cz + Mth.sin(th1) * r0;
                float x11 = cx + Mth.cos(th1) * r1, z11 = cz + Mth.sin(th1) * r1;
                float x01 = cx + Mth.cos(th0) * r1, z01 = cz + Mth.sin(th0) * r1;
                vc.vertex(mat, x00, y0, z00).color(r, g, b, a0f).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x10, y0, z10).color(r, g, b, a0f).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x11, y1, z11).color(r, g, b, a1f).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x01, y1, z01).color(r, g, b, a1f).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            }
        }
    }

    private static void drawDiamond(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                    float s, int tile, float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        vc.vertex(mat, cx, cy + s, cz).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx + s, cy, cz).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx, cy - s, cz).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx - s, cy, cz).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx, cy + s, cz).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy, cz + s).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy - s, cz).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy, cz - s).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
