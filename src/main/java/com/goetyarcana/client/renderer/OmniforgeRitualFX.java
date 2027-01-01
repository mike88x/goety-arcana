package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * V5.7 万法仪式五幕联动与常驻方块动态渲染器（零 Mixin · 零黑名单 API · 零硬依赖 ModBlocks）。
 *
 * <p>常驻（静默克制）：
 * - 星环方尖柱：顶部 3D 立体八面体菱形星核轻微浮动 + 两道倾斜交叉残缺古金星环缓慢反向旋转；
 * - 律法火盆：偶尔逸散少量旋转升空渐隐的微缩古金符文。</p>
 *
 * <p>仪式五幕联动（平缓插值 displayProgress）：
 * 0~25%  ：律法刻石顶面星环铭文按方位角依次点亮；
 * 25~50% ：阵内方尖柱星环平滑加速旋转、双环微张、星核抬升泛白金辉光；
 * 50~75% ：阵内律法火盆焰柱升高，色相由紫红渐变为炽白金，飘浮符文加密；
 * 75~99% ：阵内方尖柱向祭坛上方星环汇聚能量光束，祭坛三环加速坍缩；
 * 100%   ：前 14t 星环闭合爆发星芒与冲天十一色暗金星柱，随后平滑恢复静默。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeRitualFX {

    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final ResourceLocation FX_ATLAS =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_ritual_fx.png");

    private static final ResourceLocation ID_LAW_BLOCK =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_law_block");
    private static final ResourceLocation ID_HALO_PILLAR =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_halo_pillar");
    private static final ResourceLocation ID_STAR_BRAZIER =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_star_brazier");

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int MAX_NEARBY = 64;
    private static final int MAX_RUNES = 64;
    private static final int MAX_BEAM_PILLARS = 6;

    // UV 常量（256x256 图集）
    private static final float U_RING0 = 0.0F, V_RING0 = 0.0F, U_RING1 = 0.5F, V_RING1 = 0.5F;
    private static final float U_LAW0 = 0.5F, V_LAW0 = 0.0F, U_LAW1 = 1.0F, V_LAW1 = 0.5F;
    private static final float U_CORE0 = 0.0F, V_CORE0 = 0.5F, U_CORE1 = 0.25F, V_CORE1 = 0.75F;
    private static final float U_FLAME0 = 0.25F, V_FLAME0 = 0.5F, U_FLAME1 = 0.5F, V_FLAME1 = 1.0F;
    private static final float U_BEAM0 = 0.75F, V_BEAM0 = 0.5F, U_BEAM1 = 1.0F, V_BEAM1 = 1.0F;
    private static final float U_BURST0 = 0.0F, V_BURST0 = 0.75F, U_BURST1 = 0.25F, V_BURST1 = 1.0F;

    static final float[][] SCHOOL_RGB = {
            {0.60F, 0.92F, 1.00F}, {0.40F, 0.91F, 0.64F}, {1.00F, 0.46F, 0.21F},
            {0.72F, 0.48F, 0.88F}, {0.48F, 0.83F, 1.00F}, {0.84F, 0.60F, 1.00F},
            {0.80F, 0.96F, 0.93F}, {0.46F, 0.87F, 1.00F}, {0.24F, 0.62F, 0.85F},
            {0.47F, 0.88F, 0.38F}, {0.69F, 0.32F, 0.95F}
    };

    private static final Map<BlockPos, RitualState> RITUALS = new HashMap<>();
    private static final List<BlockPos> NEARBY_PILLARS = new ArrayList<>();
    private static final List<BlockPos> NEARBY_BRAZIERS = new ArrayList<>();
    private static final List<BrazierRune> RUNES = new ArrayList<>();
    private static final Map<BlockPos, Float> PILLAR_SPIN = new HashMap<>();

    private static int scanCooldown = 0;
    private static int globalTick = 0;

    private static final class RitualState {
        float targetProgress;
        float displayProgress;
        int durationSec;
        int absorbedMask;
        int finishAge = -1;
        int age;
        int staleTicks;
        int rescanTicks;
        final List<BlockPos> lawBlocks = new ArrayList<>();
        final List<BlockPos> pillars = new ArrayList<>();
        final List<BlockPos> braziers = new ArrayList<>();
    }

    private static final class BrazierRune {
        double x, y, z;
        double vx, vy, vz;
        float size;
        int runeIdx;
        int age, maxAge;
        boolean ritualLit;
    }

    private OmniforgeRitualFX() {}

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            RITUALS.clear();
            NEARBY_PILLARS.clear();
            NEARBY_BRAZIERS.clear();
            RUNES.clear();
            PILLAR_SPIN.clear();
            scanCooldown = 0;
        }
    }

    public static void updateRitualProgress(BlockPos altarPos, int progressSec, int durationSec, int absorbedMask) {
        if (altarPos == null) return;
        BlockPos key = altarPos.immutable();
        RitualState st = RITUALS.computeIfAbsent(key, k -> new RitualState());
        st.durationSec = Math.max(1, durationSec);
        st.targetProgress = Mth.clamp(progressSec / (float) st.durationSec, 0.0F, 1.0F);
        st.absorbedMask = absorbedMask;
        st.staleTicks = 0;
    }

    public static void triggerRitualFinish(BlockPos altarPos) {
        if (altarPos == null) return;
        BlockPos key = altarPos.immutable();
        RitualState st = RITUALS.computeIfAbsent(key, k -> new RitualState());
        st.targetProgress = 1.0F;
        st.displayProgress = 1.0F;
        st.absorbedMask = 0x7FF;
        st.finishAge = 0;
        st.staleTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) return;
        globalTick++;

        // 1. 定期刷新玩家周围方尖柱/火盆缓存（常驻待机渲染）
        if (--scanCooldown <= 0) {
            scanCooldown = 15;
            NEARBY_PILLARS.clear();
            NEARBY_BRAZIERS.clear();
            BlockPos center = mc.player.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-18, -8, -18), center.offset(18, 8, 18))) {
                ResourceLocation id = ForgeRegistries.BLOCKS.getKey(level.getBlockState(p).getBlock());
                if (id == null) continue;
                if (ID_HALO_PILLAR.equals(id) && NEARBY_PILLARS.size() < MAX_NEARBY) {
                    NEARBY_PILLARS.add(p.immutable());
                } else if (ID_STAR_BRAZIER.equals(id) && NEARBY_BRAZIERS.size() < MAX_NEARBY) {
                    NEARBY_BRAZIERS.add(p.immutable());
                }
            }
            PILLAR_SPIN.keySet().removeIf(k -> k.distSqr(center) > 28 * 28);
        }

        // 2. 更新活跃仪式状态与阵内方块缓存
        Map<BlockPos, Float> boostMap = new HashMap<>();
        Iterator<Map.Entry<BlockPos, RitualState>> it = RITUALS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, RitualState> entry = it.next();
            BlockPos altar = entry.getKey();
            RitualState st = entry.getValue();
            st.age++;
            st.staleTicks++;
            if (st.finishAge >= 0) {
                st.finishAge++;
                if (st.finishAge > 60) {
                    it.remove();
                    continue;
                }
            } else if (st.staleTicks > 100) {
                it.remove();
                continue;
            }
            st.displayProgress += (st.targetProgress - st.displayProgress) * 0.14F;
            if (--st.rescanTicks <= 0) {
                st.rescanTicks = 20;
                rescanRitualBlocks(level, altar, st);
            }
            float pBoost = pillarBoostOf(st);
            for (BlockPos pp : st.pillars) {
                boostMap.merge(pp, pBoost, Math::max);
            }
        }

        // 3. 推进附近方尖柱星环累积旋转角（避免增速跳变）
        for (BlockPos pp : NEARBY_PILLARS) {
            float boost = boostMap.getOrDefault(pp, 0.0F);
            float rate = 0.85F + boost * 3.6F;
            PILLAR_SPIN.put(pp, (PILLAR_SPIN.getOrDefault(pp, (pp.hashCode() & 255) * 1.4F) + rate) % 36000.0F);
        }

        // 4. 律法火盆飘浮古金符文生成与更新
        if (!NEARBY_BRAZIERS.isEmpty() && RUNES.size() < MAX_RUNES) {
            for (BlockPos bp : NEARBY_BRAZIERS) {
                if (RUNES.size() >= MAX_RUNES) break;
                boolean boosted = isBrazierInRitual(bp);
                int chance = boosted ? 7 : 38;
                if (level.random.nextInt(chance) == 0) {
                    BrazierRune r = new BrazierRune();
                    r.x = bp.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.48;
                    r.y = bp.getY() + 0.92 + level.random.nextDouble() * 0.25;
                    r.z = bp.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.48;
                    r.vx = (level.random.nextDouble() - 0.5) * 0.012;
                    r.vy = boosted ? 0.036 + level.random.nextDouble() * 0.022 : 0.018 + level.random.nextDouble() * 0.012;
                    r.vz = (level.random.nextDouble() - 0.5) * 0.012;
                    r.size = boosted ? 0.13F + level.random.nextFloat() * 0.06F : 0.095F + level.random.nextFloat() * 0.04F;
                    r.runeIdx = level.random.nextInt(8);
                    r.maxAge = boosted ? 34 + level.random.nextInt(18) : 42 + level.random.nextInt(22);
                    r.ritualLit = boosted;
                    RUNES.add(r);
                }
            }
        }
        Iterator<BrazierRune> rit = RUNES.iterator();
        while (rit.hasNext()) {
            BrazierRune r = rit.next();
            r.age++;
            if (r.age >= r.maxAge) {
                rit.remove();
                continue;
            }
            r.x += r.vx + Math.sin(r.age * 0.18 + r.runeIdx) * 0.008;
            r.y += r.vy;
            r.z += r.vz + Math.cos(r.age * 0.18 + r.runeIdx) * 0.008;
        }
    }

    private static void rescanRitualBlocks(Level level, BlockPos altar, RitualState st) {
        st.lawBlocks.clear();
        st.pillars.clear();
        st.braziers.clear();
        for (BlockPos p : BlockPos.betweenClosed(altar.offset(-8, -4, -8), altar.offset(8, 4, 8))) {
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(level.getBlockState(p).getBlock());
            if (id == null) continue;
            if (ID_LAW_BLOCK.equals(id)) {
                st.lawBlocks.add(p.immutable());
            } else if (ID_HALO_PILLAR.equals(id)) {
                st.pillars.add(p.immutable());
            } else if (ID_STAR_BRAZIER.equals(id)) {
                st.braziers.add(p.immutable());
            }
        }
        // 刻石按方位角排序，实现 0~25% 顺时针依次点亮
        st.lawBlocks.sort(Comparator.comparingDouble(
                b -> Math.atan2(b.getZ() - altar.getZ(), b.getX() - altar.getX())));
        // 方尖柱按距离排序，取最近 MAX_BEAM_PILLARS 座汇能
        st.pillars.sort(Comparator.comparingDouble(b -> b.distSqr(altar)));
    }

    private static boolean isBrazierInRitual(BlockPos bp) {
        for (RitualState st : RITUALS.values()) {
            if (st.displayProgress >= 0.45F && st.finishAge < 15 && st.braziers.contains(bp)) {
                return true;
            }
        }
        return false;
    }

    private static float pillarBoostOf(RitualState st) {
        if (st.finishAge >= 0) {
            return Mth.clamp(1.0F - st.finishAge / 45.0F, 0.0F, 1.0F);
        }
        return Mth.clamp((st.displayProgress - 0.25F) / 0.25F, 0.0F, 1.0F);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (NEARBY_PILLARS.isEmpty() && RUNES.isEmpty() && RITUALS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();
        float pt = event.getPartialTick();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        // 计算方尖柱在当前仪式中的联动强度
        Map<BlockPos, Float> pillarBoost = new HashMap<>();
        for (RitualState st : RITUALS.values()) {
            float b = pillarBoostOf(st);
            if (b > 0.001F) {
                for (BlockPos pp : st.pillars) {
                    pillarBoost.merge(pp, b, Math::max);
                }
            }
        }

        // 批次 A：共用 256x256 仪式特效图集（方尖柱动态星核双环、刻石亮纹、火盆焰柱、汇能光束、符文、闭合星芒）
        VertexConsumer fxVc = buf.getBuffer(RenderType.entityTranslucent(FX_ATLAS));

        // A1. 常驻星环方尖柱顶部动态星核与双倾斜交叉残缺金环
        for (BlockPos pp : NEARBY_PILLARS) {
            if (pp.distToCenterSqr(camPos.x, camPos.y, camPos.z) > 26 * 26) continue;
            float boost = pillarBoost.getOrDefault(pp, 0.0F);
            float spin = PILLAR_SPIN.getOrDefault(pp, 0.0F) + pt * (0.85F + boost * 3.6F);
            float bob = Mth.sin((globalTick + pt) * (0.06F + boost * 0.07F) + pp.getX() * 0.7F + pp.getZ() * 1.1F)
                    * (0.055F + boost * 0.04F);
            double px = pp.getX() + 0.5 - camPos.x;
            double py = pp.getY() + 1.36 + boost * 0.16 + bob - camPos.y;
            double pz = pp.getZ() + 0.5 - camPos.z;
            renderPillarCoreAndRings(ps, fxVc, cam.rotation(), px, py, pz, spin, boost);
        }

        // A2. 律法火盆飘浮古金符文
        for (BrazierRune r : RUNES) {
            float life = (r.age + pt) / (float) r.maxAge;
            float a = (life < 0.2F ? life / 0.2F : 1.0F - (life - 0.2F) / 0.8F) * (r.ritualLit ? 0.95F : 0.72F);
            if (a <= 0.02F) continue;
            float u0 = 0.5F + (r.runeIdx % 4) * 0.0625F;
            float v0 = 0.5F + (r.runeIdx / 4) * 0.0625F;
            float cr = r.ritualLit ? 1.00F : 0.95F;
            float cg = r.ritualLit ? 0.94F : 0.82F;
            float cb = r.ritualLit ? 0.72F : 0.48F;
            ps.pushPose();
            ps.translate(r.x - camPos.x, r.y + pt * r.vy - camPos.y, r.z - camPos.z);
            ps.mulPose(cam.rotation());
            drawUvQuad(ps, fxVc, r.size, r.size, u0, v0, u0 + 0.0625F, v0 + 0.0625F, cr, cg, cb, a);
            ps.popPose();
        }

        // A3. 仪式五幕联动（刻石依次点亮 / 火盆焰柱升高 / 四柱汇能光束 / 100% 星芒闭合）
        for (Map.Entry<BlockPos, RitualState> e : RITUALS.entrySet()) {
            BlockPos altar = e.getKey();
            RitualState st = e.getValue();
            float p = st.displayProgress;
            float finishDecay = st.finishAge >= 0 ? Mth.clamp(1.0F - (st.finishAge + pt) / 48.0F, 0.0F, 1.0F) : 1.0F;
            float t = st.age + pt;

            // (1) 0~25%: 律法刻石铭文依次点亮
            if (!st.lawBlocks.isEmpty()) {
                int total = st.lawBlocks.size();
                for (int i = 0; i < total; i++) {
                    float threshold = (i / (float) Math.max(1, total)) * 0.25F;
                    float lit = Mth.clamp((p - threshold) / 0.06F, 0.0F, 1.0F) * finishDecay;
                    if (lit <= 0.01F) continue;
                    BlockPos lb = st.lawBlocks.get(i);
                    float pulse = 0.82F + 0.18F * Mth.sin(t * 0.10F + i * 0.65F);
                    float a = lit * pulse * 0.88F;
                    ps.pushPose();
                    ps.translate(lb.getX() + 0.5 - camPos.x, lb.getY() + 1.006 - camPos.y, lb.getZ() + 0.5 - camPos.z);
                    ps.mulPose(Axis.XP.rotationDegrees(90.0F));
                    ps.mulPose(Axis.ZP.rotationDegrees(t * 0.45F + i * 22.5F));
                    drawUvQuad(ps, fxVc, 0.47F, 0.47F, U_LAW0, V_LAW0, U_LAW1, V_LAW1, 0.96F, 0.88F, 0.68F, a);
                    ps.popPose();
                }
            }

            // (2) 50~75%: 律法火盆焰柱升高，色相由紫红渐变为炽白金
            float flameAct = Mth.clamp((p - 0.50F) / 0.25F, 0.0F, 1.0F) * finishDecay;
            if (flameAct > 0.01F) {
                float h = 0.65F + flameAct * 1.55F;
                float w = 0.28F + flameAct * 0.18F;
                float cr = Mth.lerp(flameAct, 0.92F, 1.00F);
                float cg = Mth.lerp(flameAct, 0.36F, 0.96F);
                float cb = Mth.lerp(flameAct, 0.72F, 0.84F);
                for (BlockPos bp : st.braziers) {
                    double bx = bp.getX() + 0.5 - camPos.x;
                    double by = bp.getY() + 0.78 + h * 0.5 - camPos.y;
                    double bz = bp.getZ() + 0.5 - camPos.z;
                    for (int k = 0; k < 2; k++) {
                        ps.pushPose();
                        ps.translate(bx, by, bz);
                        ps.mulPose(Axis.YP.rotationDegrees(k * 90.0F + 45.0F + t * 1.8F));
                        drawUvQuad(ps, fxVc, w, h * 0.5F, U_FLAME0, V_FLAME0, U_FLAME1, V_FLAME1, cr, cg, cb, flameAct * 0.88F);
                        ps.popPose();
                    }
                }
            }

            // (3) 75~99%: 方尖柱向祭坛上方中心星环汇聚能量光束
            float beamAct = st.finishAge >= 0
                    ? Mth.clamp(1.0F - (st.finishAge + pt) / 14.0F, 0.0F, 1.0F)
                    : Mth.clamp((p - 0.75F) / 0.20F, 0.0F, 1.0F);
            if (beamAct > 0.01F && !st.pillars.isEmpty()) {
                Vec3 end = new Vec3(altar.getX() + 0.5, altar.getY() + 2.25, altar.getZ() + 0.5);
                int count = Math.min(MAX_BEAM_PILLARS, st.pillars.size());
                for (int i = 0; i < count; i++) {
                    BlockPos pp = st.pillars.get(i);
                    Vec3 start = new Vec3(pp.getX() + 0.5, pp.getY() + 1.52, pp.getZ() + 0.5);
                    renderEnergyBeam(ps, fxVc, camPos, start, end, 0.14F + beamAct * 0.12F, beamAct * 0.92F, t + i * 7.0F);
                }
            }

            // (4) 100% 闭合瞬间白金星芒爆发（0..16t）
            if (st.finishAge >= 0 && st.finishAge <= 20) {
                float u = (st.finishAge + pt) / 20.0F;
                float sz = 1.1F + u * 2.4F;
                float ba = Mth.clamp(1.0F - u * u, 0.0F, 1.0F);
                ps.pushPose();
                ps.translate(altar.getX() + 0.5 - camPos.x, altar.getY() + 2.25 - camPos.y, altar.getZ() + 0.5 - camPos.z);
                ps.mulPose(cam.rotation());
                ps.mulPose(Axis.ZP.rotationDegrees(t * 4.5F));
                drawUvQuad(ps, fxVc, sz, sz, U_BURST0, V_BURST0, U_BURST1, V_BURST1, 1.00F, 0.95F, 0.80F, ba);
                ps.popPose();
            }
        }

        // 批次 B：祭坛本体神环、11 派系吸收光点与 100% 冲天星柱（保留原有 HALO_TEX）
        if (!RITUALS.isEmpty()) {
            VertexConsumer haloVc = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
            for (Map.Entry<BlockPos, RitualState> e : RITUALS.entrySet()) {
                BlockPos pos = e.getKey();
                RitualState st = e.getValue();
                double cx = pos.getX() + 0.5 - camPos.x;
                double cy = pos.getY() + 2.2 - camPos.y;
                double cz = pos.getZ() + 0.5 - camPos.z;
                float t = st.age + pt;
                float p = st.displayProgress;
                float finale = p >= 0.90F ? Mth.clamp((p - 0.90F) / 0.10F, 0.0F, 1.0F) : 0.0F;
                float closeShrink = st.finishAge >= 0 && st.finishAge < 14
                        ? Mth.clamp(1.0F - (st.finishAge + pt) / 14.0F, 0.12F, 1.0F)
                        : 1.0F;
                float spinSpeed = 1.2F + finale * 6.8F;
                float gAlpha = st.finishAge >= 0 ? Mth.clamp(1.0F - (st.finishAge + pt) / 60.0F, 0.0F, 1.0F) : 0.68F;

                ps.pushPose();
                ps.translate(cx, cy, cz);

                // 地面水平展开神环
                ps.pushPose();
                ps.translate(0.0, -1.65, 0.0);
                ps.mulPose(Axis.XP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(t * spinSpeed * 0.7F));
                float groundRad = 2.6F + p * 1.15F + (st.finishAge >= 0 ? (st.finishAge + pt) * 0.09F : 0.0F);
                drawQuad(ps, haloVc, groundRad, 0.96F, 0.80F, 0.44F, gAlpha);
                ps.popPose();

                // 悬浮三重神环（100% 前 14t 瞬间闭合）
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(t * spinSpeed));
                ps.mulPose(Axis.ZP.rotationDegrees(t * spinSpeed * 1.15F));
                drawQuad(ps, haloVc, (1.35F + p * 0.35F) * closeShrink, 0.98F, 0.84F, 0.48F, 0.80F * gAlpha);
                ps.popPose();

                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(-t * spinSpeed * 1.35F));
                ps.mulPose(Axis.XP.rotationDegrees(52.0F));
                drawQuad(ps, haloVc, (1.05F + finale * 0.25F) * closeShrink, 0.56F, 0.88F, 1.00F, 0.70F * gAlpha);
                ps.popPose();

                // 11 派系吸收光点环
                for (int i = 0; i < 11; i++) {
                    boolean lit = (st.absorbedMask & (1 << i)) != 0;
                    if (!lit) continue;
                    double ang = -Math.PI / 2.0 + i * (Math.PI * 2.0 / 11.0) + t * 0.022F;
                    double rad = (2.9 - finale * 1.85) * closeShrink;
                    float[] rgb = SCHOOL_RGB[i];
                    ps.pushPose();
                    ps.translate(Math.cos(ang) * rad, -0.4 + Math.sin(t * 0.08 + i) * 0.25, Math.sin(ang) * rad);
                    ps.mulPose(cam.rotation());
                    drawQuad(ps, haloVc, 0.28F + finale * 0.14F, rgb[0], rgb[1], rgb[2], 0.92F * gAlpha);
                    ps.popPose();
                }

                // 100s 冲天十一色暗金星柱
                if (st.finishAge >= 0) {
                    float fa = Mth.clamp(1.0F - (st.finishAge + pt) / 48.0F, 0.0F, 1.0F);
                    float bw = 0.55F + fa * 0.85F;
                    for (int r = 0; r < 2; r++) {
                        ps.pushPose();
                        ps.translate(0.0, 12.0, 0.0);
                        ps.mulPose(Axis.YP.rotationDegrees(r * 90.0F + t * 3.0F));
                        drawBeamQuad(ps, haloVc, bw, 14.0F, 1.00F, 0.88F, 0.58F, fa * 0.82F);
                        ps.popPose();
                    }
                }

                ps.popPose();
            }
        }
    }

    private static void renderPillarCoreAndRings(PoseStack ps, VertexConsumer vc, Quaternionf camRot,
                                                 double x, double y, double z, float spin, float boost) {
        ps.pushPose();
        ps.translate(x, y, z);

        // 1. 立体菱形星核（双正交交叉菱面 + 中心星芒）
        float coreSize = 0.145F + boost * 0.045F;
        float cr = Mth.lerp(boost, 0.62F, 1.00F);
        float cg = Mth.lerp(boost, 0.92F, 0.97F);
        float cb = Mth.lerp(boost, 1.00F, 0.86F);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(spin * 1.4F));
        ps.mulPose(Axis.XP.rotationDegrees(15.0F));
        drawUvQuad(ps, vc, coreSize, coreSize * 1.25F, U_CORE0, V_CORE0, U_CORE1, V_CORE1, cr, cg, cb, 0.96F);
        ps.mulPose(Axis.YP.rotationDegrees(90.0F));
        drawUvQuad(ps, vc, coreSize, coreSize * 1.25F, U_CORE0, V_CORE0, U_CORE1, V_CORE1, cr, cg, cb, 0.96F);
        ps.popPose();

        // 柔白核心微芒
        ps.pushPose();
        ps.mulPose(camRot);
        drawUvQuad(ps, vc, coreSize * 1.35F, coreSize * 1.35F, U_BURST0, V_BURST0, U_BURST1, V_BURST1, 0.92F, 0.96F, 1.00F, 0.42F + boost * 0.35F);
        ps.popPose();

        // 2. 外倾斜残缺古金星环
        float rOuter = 0.44F + boost * 0.08F;
        ps.pushPose();
        ps.mulPose(Axis.ZP.rotationDegrees(26.0F));
        ps.mulPose(Axis.XP.rotationDegrees(62.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(spin));
        drawUvQuad(ps, vc, rOuter, rOuter, U_RING0, V_RING0, U_RING1, V_RING1, 0.98F, 0.84F, 0.50F, 0.92F);
        ps.popPose();

        // 3. 内反向倾斜交叉残缺金环
        float rInner = 0.33F + boost * 0.06F;
        ps.pushPose();
        ps.mulPose(Axis.ZP.rotationDegrees(-32.0F));
        ps.mulPose(Axis.XP.rotationDegrees(-58.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(-spin * 1.45F));
        drawUvQuad(ps, vc, rInner, rInner, U_RING0, V_RING0, U_RING1, V_RING1, 0.72F, 0.92F, 1.00F, 0.85F);
        ps.popPose();

        ps.popPose();
    }

    private static void renderEnergyBeam(PoseStack ps, VertexConsumer vc, Vec3 camPos,
                                         Vec3 start, Vec3 end, float halfW, float alpha, float phase) {
        Vec3 dir = end.subtract(start);
        double len = dir.length();
        if (len < 0.05) return;
        Vec3 n = dir.scale(1.0 / len);
        Vec3 mid = start.add(end).scale(0.5);
        Vec3 upRef = Math.abs(n.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side1 = n.cross(upRef).normalize();
        Vec3 side2 = n.cross(side1).normalize();
        float vScroll = (phase * 0.06F) % 1.0F;

        for (int k = 0; k < 2; k++) {
            Vec3 s = (k == 0 ? side1 : side2).scale(halfW);
            Vec3 a0 = start.add(s).subtract(camPos);
            Vec3 a1 = start.subtract(s).subtract(camPos);
            Vec3 b1 = end.subtract(s).subtract(camPos);
            Vec3 b0 = end.add(s).subtract(camPos);
            Matrix4f m = ps.last().pose();
            float tv0 = V_BEAM0 + vScroll * 0.25F;
            float tv1 = tv0 + 0.25F;
            float r = k == 0 ? 1.00F : 0.78F;
            float g = k == 0 ? 0.92F : 0.94F;
            float b = k == 0 ? 0.68F : 1.00F;
            vc.vertex(m, (float) a0.x, (float) a0.y, (float) a0.z).color(r, g, b, alpha).uv(U_BEAM0, tv1)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(m, (float) a1.x, (float) a1.y, (float) a1.z).color(r, g, b, alpha).uv(U_BEAM1, tv1)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(m, (float) b1.x, (float) b1.y, (float) b1.z).color(1.0F, 0.98F, 0.90F, alpha).uv(U_BEAM1, tv0)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(m, (float) b0.x, (float) b0.y, (float) b0.z).color(1.0F, 0.98F, 0.90F, alpha).uv(U_BEAM0, tv0)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
    }

    private static void drawUvQuad(PoseStack ps, VertexConsumer vc, float hw, float hh,
                                   float u0, float v0, float u1, float v1,
                                   float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -hw, -hh, 0.0F).color(r, g, b, a).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, hw, -hh, 0.0F).color(r, g, b, a).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, hw, hh, 0.0F).color(r, g, b, a).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -hw, hh, 0.0F).color(r, g, b, a).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }

    private static void drawQuad(PoseStack ps, VertexConsumer vc, float half,
                                 float r, float g, float b, float a) {
        drawUvQuad(ps, vc, half, half, 0.0F, 0.0F, 1.0F, 1.0F, r, g, b, a);
    }

    private static void drawBeamQuad(PoseStack ps, VertexConsumer vc, float halfW, float halfH,
                                     float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -halfW, -halfH, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, halfW, -halfH, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, halfW, halfH, 0.0F).color(r, g, b, a * 0.25F).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -halfW, halfH, 0.0F).color(r, g, b, a * 0.25F).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
