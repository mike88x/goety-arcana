package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeAttack;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * 万法织骸 V3.3 — 11 派系 29 招 3D 具象技能特效 + 11 派系专属借律共鸣点渲染器。
 * <p>纯原生 MC 1.20.1 / Forge 47.3.22：零 Mixin、零自定义 Shader、零加法混合、零 RenderType.eyes、零关闭混合。</p>
 * <p>V3.3 核心升级：图集扩容为 1024×512（8×4 共 32 格），全程单批次 {@code entityTranslucentEmissive(ATLAS_TEX)}，
 * 全面消灭纯色平涂八面体/方柱/塑料战旗/绿路锥/硬线架/白晾衣绳；穹顶升至 28×8 六角蜂巢晶格膜，
 * 大圆墙改用镜像无缝垂直渐隐帷幕，彻底告别拉扁贴图与方块白模感。</p>
 */
public final class OmniforgeAttackVfx {

    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");

    // 32 块 128x128 魔法图集索引（1024x512 = 8 列 x 4 行，idx = gy * 8 + gx）
    // 左半区 (gx=0..3)：经典 16 枚法阵/纹样
    private static final int T_RUNE_RING = 0;
    private static final int T_SAFE_DOME = 1;
    private static final int T_ECLIPSE_CORONA = 2;
    private static final int T_SOUL_RUNE = 3;
    private static final int T_FROST_FLAKE = 8;
    private static final int T_MAGMA_CRACK = 9;
    private static final int T_STORM_ARC = 10;
    private static final int T_WIND_SWIRL = 11;
    private static final int T_WAVE_CREST = 16;
    private static final int T_VOID_VORTEX = 17;
    private static final int T_THORN_SIGIL = 18;
    private static final int T_ILLAGER_BANNER = 19;
    private static final int T_MOON_SLASH = 24;
    private static final int T_JUDGMENT_SEAL = 25;
    private static final int T_ERASURE_GRID = 26;
    private static final int T_SOFT_GLOW = 27;
    // 右半区 (gx=4..7)：V3.3 新增 16 枚 3D 立体专用高精贴图
    private static final int T_CRYSTAL_FACET = 4;
    private static final int T_RUNE_BEAM = 5;
    private static final int T_SOUL_OBELISK = 6;
    private static final int T_WAR_BANNER = 7;
    private static final int T_FROST_CURTAIN = 12;
    private static final int T_MAGMA_CURTAIN = 13;
    private static final int T_WIND_CURTAIN = 14;
    private static final int T_WATER_CURTAIN = 15;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_DOME_LATTICE = 21;
    private static final int T_BEAM_WALL = 22;
    private static final int T_SWORD_WING = 23;
    private static final int T_FORGED_CHAIN = 28;
    private static final int T_ANCHOR_PYLON = 29;
    private static final int T_GEO_RUNE_PILLAR = 30;
    private static final int T_VOID_RIFT_FRAME = 31;

    private static final float PAD_U = 3.0F / 1024.0F;
    private static final float PAD_V = 3.0F / 512.0F;
    // SOFT_GLOW (gx=3, gy=3) 圆心纯白不透明校准核 (448, 448)，所有纯色细线统一采样此 UV
    private static final float WU = (3 * 128 + 64) / 1024.0F;
    private static final float WV = (3 * 128 + 64) / 512.0F;
    private static volatile boolean columnMaskProbed = false;
    private static volatile Method columnMaskMethod = null;
    private static volatile boolean empoweredProbed = false;
    private static volatile Method empoweredMethod = null;
    private static volatile boolean guardTargetIdProbed = false;
    private static volatile Method guardTargetIdMethod = null;
    private static volatile boolean guardKindProbed = false;
    private static volatile Method guardKindMethod = null;
    private static volatile boolean effectiveWindupProbed = false;
    private static volatile Method effectiveWindupMethod = null;

    private OmniforgeAttackVfx() {
    }

    /** 软探测后端 OmniforgeRevenantEntity#empowered()，零硬编译依赖。 */
    public static boolean isEmpowered(OmniforgeRevenantEntity entity) {
        if (entity == null) return false;
        if (!empoweredProbed) {
            empoweredProbed = true;
            try {
                Method m = OmniforgeRevenantEntity.class.getMethod("empowered");
                m.setAccessible(true);
                empoweredMethod = m;
            } catch (NoSuchMethodException | SecurityException ignored) {
                empoweredMethod = null;
            }
        }
        Method m = empoweredMethod;
        if (m == null) return false;
        try {
            Object val = m.invoke(entity);
            return val instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 软探测后端 OmniforgeRevenantEntity#guardTargetId()（缺失返回 -1）。 */
    public static int getGuardTargetId(OmniforgeRevenantEntity entity) {
        if (entity == null) return -1;
        if (!guardTargetIdProbed) {
            guardTargetIdProbed = true;
            try {
                Method m = OmniforgeRevenantEntity.class.getMethod("guardTargetId");
                m.setAccessible(true);
                guardTargetIdMethod = m;
            } catch (NoSuchMethodException | SecurityException ignored) {
                guardTargetIdMethod = null;
            }
        }
        Method m = guardTargetIdMethod;
        if (m == null) return -1;
        try {
            Object val = m.invoke(entity);
            return val instanceof Integer id ? id : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** 软探测后端 OmniforgeRevenantEntity#guardKind()（0=无, 1=非宰相队长50%减伤, 2=宰相无敌, 3=常驻使徒承伤）。 */
    public static int getGuardKind(OmniforgeRevenantEntity entity) {
        if (entity == null) return 0;
        if (!guardKindProbed) {
            guardKindProbed = true;
            try {
                Method m = OmniforgeRevenantEntity.class.getMethod("guardKind");
                m.setAccessible(true);
                guardKindMethod = m;
            } catch (NoSuchMethodException | SecurityException ignored) {
                guardKindMethod = null;
            }
        }
        Method m = guardKindMethod;
        if (m == null) return 0;
        try {
            Object val = m.invoke(entity);
            return val instanceof Integer k ? k : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 软探测后端 OmniforgeRevenantEntity#effectiveWindup()，缺失时按增效默认倍率回退。 */
    public static int getEffectiveWindup(OmniforgeRevenantEntity entity, OmniforgeAttack atk) {
        if (atk == null) return 0;
        if (entity != null) {
            if (!effectiveWindupProbed) {
                effectiveWindupProbed = true;
                try {
                    Method m = OmniforgeRevenantEntity.class.getMethod("effectiveWindup");
                    m.setAccessible(true);
                    effectiveWindupMethod = m;
                } catch (NoSuchMethodException | SecurityException ignored) {
                    effectiveWindupMethod = null;
                }
            }
            Method m = effectiveWindupMethod;
            if (m != null) {
                try {
                    Object val = m.invoke(entity);
                    if (val instanceof Integer w && w > 0) {
                        return w;
                    }
                } catch (Throwable ignored) {
                    // 回退至客户端估算
                }
            }
            if (isEmpowered(entity)) {
                return Math.max(10, Math.round(atk.windup * (atk.heavy ? 0.85F : 0.78F)));
            }
        }
        return atk.windup;
    }

    /**
     * 解析借律共鸣点对应的 11 派系索引（0=魔法 .. 10=虚空）。
     * 优先通过一次性缓存反射调用后端可选的 columnMask()；否则从 DATA_WEAKNESS_MASK + 坐标哈希稳定选取。
     */
    private static int resolveColumnSchool(OmniforgeRevenantEntity entity, BlockPos colPos) {
        if (!columnMaskProbed) {
            columnMaskProbed = true;
            try {
                Method m = OmniforgeRevenantEntity.class.getMethod("columnMask");
                m.setAccessible(true);
                columnMaskMethod = m;
            } catch (NoSuchMethodException | SecurityException ignored) {
                columnMaskMethod = null;
            }
        }
        Method m = columnMaskMethod;
        if (m != null) {
            try {
                Object val = m.invoke(entity);
                if (val instanceof Integer mask && mask > 0) {
                    return Integer.numberOfTrailingZeros(mask) % 11;
                }
            } catch (Throwable ignored) {
                // 回退至弱点掩码确定性选择
            }
        }
        int weakMask = entity.getEntityData().get(OmniforgeRevenantEntity.DATA_WEAKNESS_MASK) & 0x7FF;
        if (weakMask == 0) return Math.floorMod(entity.phase() - 1, 11);
        int bitCount = Integer.bitCount(weakMask);
        if (bitCount == 1) return Integer.numberOfTrailingZeros(weakMask);
        int pick = Math.floorMod(colPos.getX() * 31 + colPos.getZ() * 17 + entity.phase() * 7, bitCount);
        int seen = 0;
        for (int i = 0; i < 11; i++) {
            if ((weakMask & (1 << i)) != 0) {
                if (seen == pick) return i;
                seen++;
            }
        }
        return Integer.numberOfTrailingZeros(weakMask);
    }

    public static void renderActive(OmniforgeRevenantEntity entity, OmniforgeAttack atk,
                                    float partialTick, float time, PoseStack ps, MultiBufferSource buf) {
        if (atk == null) return;
        boolean empowered = isEmpowered(entity);
        int effWindup = Math.max(1, getEffectiveWindup(entity, atk));
        float smoothTick = entity.actionTick() + partialTick;
        float progress = Mth.clamp(smoothTick / (float) effWindup, 0.0F, 1.0F);
        float frame = smoothTick - effWindup;
        boolean releasing = frame >= 0.0F;

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        Vec3 aim = entity.aim();
        float ax = (float) (aim.x - ex);
        float ay = (float) (aim.y - ey + 0.08D);
        float az = (float) (aim.z - ez);

        boolean flash = atk.heavy && !releasing && (effWindup - smoothTick) <= 6.0F && (entity.actionTick() % 2 == 0);
        int rgb = atk.color;
        float cr = flash ? 1.0F : ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = flash ? 0.96F : ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = flash ? 0.78F : (rgb & 0xFF) / 255.0F;

        List<OmniforgeAttack.Zone> zones = atk.zones(aim, Math.max(0, (int) Math.floor(Math.max(0.0F, frame))));
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        VertexConsumer vca = vc;
        VertexConsumer vcw = vc;

        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        switch (atk) {
            // ── 魔法 (P1) ───────────────────────────────────────────────────────
            case MOON_CUT -> renderMoonCut(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb, flash, empowered);
            case DIAL -> renderDial(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb, flash, empowered);
            case CONSTELLATION -> renderConstellation(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case ECLIPSE -> renderEclipse(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb, flash);

            // ── 死灵 (P2) ───────────────────────────────────────────────────────
            case TOMBS -> renderTombs(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case HARVEST -> renderHarvest(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb, flash);

            // ── 灾厄 (P3) ───────────────────────────────────────────────────────
            case HORN -> renderHorn(vca, vcw, mat, zones, ex, ey, ez, (float) Math.toRadians(entity.getYRot()), progress, frame, time, cr, cg, cb);
            case DECOY -> renderDecoy(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);

            // ── 占卜 & 荒野 (P4) ────────────────────────────────────────────────
            case CRYSTAL -> renderCrystal(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case QUAKE -> renderQuake(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);
            case BRIARS -> renderBriars(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case ROOTS -> renderRoots(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case PRISON -> renderPrison(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb, flash);

            // ── 霜冻 & 下界 (P5) ────────────────────────────────────────────────
            case RIME -> renderRime(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case POLAR_RING -> renderPolarRing(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);
            case EMBERS -> renderEmbers(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case FIRESTORM -> renderFirestorm(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case CONFLUENCE -> renderConfluence(vca, vcw, mat, ax, ay, az, progress, frame, time, flash);

            // ── 烈风 & 风暴 (P6) ────────────────────────────────────────────────
            case GALE -> renderGale(vca, vcw, mat, zones, ex, ey, ez, ax, az, progress, frame, time, cr, cg, cb, empowered);
            case GUST -> renderGust(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);
            case GRID -> renderGrid(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb, empowered);
            case THUNDER -> renderThunder(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case EYE -> renderEye(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, flash);

            // ── 深渊 & 虚空 (P7) ────────────────────────────────────────────────
            case WAVE -> renderWave(vca, vcw, mat, ax, ay, az, progress, frame, time, flash, empowered);
            case UNDERTOW -> renderUndertow(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);
            case VORTEX -> renderVortex(vca, vcw, mat, ax, ay, az, progress, frame, time, cr, cg, cb);
            case GATES -> renderGates(vca, vcw, mat, zones, ex, ey, ez, progress, frame, time, cr, cg, cb);
            case ERASURE -> renderErasure(vca, vcw, mat, entity, ax, ay, az, ex, ey, ez, progress, frame, time, flash);

            // ── 终末全派系 (P8) ─────────────────────────────────────────────────
            case JUDGMENT -> renderJudgment(vca, vcw, mat, ax, ay, az, progress, frame, time, flash);
        }

        ps.popPose();
    }

    /** 增效模式脚底与腰侧反向双环暗绯鎏金星轨（单 buffer 调用）。 */
    public static void renderEmpoweredAura(OmniforgeRevenantEntity entity, float time, PoseStack ps, MultiBufferSource buf) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.14F);
        drawGroundTile(vc, mat, 0.0F, 0.12F, 0.0F, 2.95F, time * 0.045F, T_RUNE_RING,
                0.96F, 0.34F, 0.44F, 0.56F * pulse);
        drawGroundTile(vc, mat, 0.0F, 0.16F, 0.0F, 2.25F, -time * 0.068F, T_RUNE_RING,
                1.0F, 0.82F, 0.40F, 0.48F * pulse);
        drawTiltedRingTile(vc, mat, 0.0F, 1.85F, 0.0F, 2.15F, 0.36F, time * 0.062F, T_RUNE_RING,
                0.98F, 0.62F, 0.34F, 0.36F * pulse);
        ps.popPose();
    }

    /** P3 队长 3D 紫金悬浮战旗/护持链 & P5 使徒猩红鎏金承伤双股链（单 buffer 调用）。 */
    public static void renderGuardLinkAndBanner(OmniforgeRevenantEntity entity, float partialTick,
                                                float time, PoseStack ps, MultiBufferSource buf) {
        int kind = getGuardKind(entity);
        int targetId = getGuardTargetId(entity);
        if (kind <= 0 || targetId < 0 || entity.level() == null) return;
        Entity target = entity.level().getEntity(targetId);
        if (target == null || !target.isAlive() || target == entity) return;

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        float tx = (float) (Mth.lerp(partialTick, target.xo, target.getX()) - ex);
        float ty = (float) (Mth.lerp(partialTick, target.yo, target.getY()) - ey);
        float tz = (float) (Mth.lerp(partialTick, target.zo, target.getZ()) - ez);
        float bossMidY = entity.getBbHeight() * 0.56F;
        float targetMidY = ty + target.getBbHeight() * 0.55F;

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        if (kind == 1 || kind == 2) {
            boolean isVizier = (kind == 2);
            float bTop = ty + target.getBbHeight() + 0.85F;
            float bob = Mth.sin(time * 0.10F) * 0.08F;
            // 3D 双面交叉紫金诡律悬浮战旗（替代头顶文本，兼容宰相/教父模型）
            drawBillboardCross(vc, mat, tx, bTop + 0.85F + bob, tz, isVizier ? 0.78F : 0.62F,
                    time * 0.02F, T_ILLAGER_BANNER,
                    isVizier ? 1.0F : 0.90F, isVizier ? 0.82F : 0.66F, isVizier ? 0.42F : 1.0F, 0.95F);
            // 鎏金旗顶微光核
            drawBillboardCross(vc, mat, tx, bTop + (isVizier ? 1.66F : 1.48F) + bob, tz,
                    isVizier ? 0.28F : 0.22F, -time * 0.08F, T_SOFT_GLOW,
                    1.0F, 0.90F, 0.52F, 0.92F);
            // 护持能量链：1=淡紫单股光缆，2=亮金紫双股螺旋无敌锁链 + 队长脚底紫金阵环
            if (isVizier) {
                drawGroundTile(vc, mat, tx, ty + 0.08F, tz, 1.85F, time * 0.05F, T_RUNE_RING,
                        1.0F, 0.84F, 0.36F, 0.82F);
                drawCable(vc, mat, tx, targetMidY + 0.22F, tz, 0.0F, bossMidY + 0.28F, 0.0F,
                        0.095F, 12, 1.0F, 0.86F, 0.38F, 0.88F);
                drawCable(vc, mat, tx, targetMidY - 0.18F, tz, 0.0F, bossMidY - 0.22F, 0.0F,
                        0.085F, 12, 0.82F, 0.46F, 1.0F, 0.82F);
            } else {
                drawCable(vc, mat, tx, targetMidY, tz, 0.0F, bossMidY, 0.0F,
                        0.068F, 10, 0.78F, 0.54F, 1.0F, 0.68F);
            }
        } else if (kind == 3) {
            // P5 常驻使徒猩红鎏金双股承伤能量链 + 流动光球节点
            drawGroundTile(vc, mat, tx, ty + 0.08F, tz, 2.05F, -time * 0.06F, T_MAGMA_CRACK,
                    1.0F, 0.42F, 0.18F, 0.76F);
            drawCable(vc, mat, 0.0F, bossMidY + 0.22F, 0.0F, tx, targetMidY + 0.22F, tz,
                    0.105F, 12, 1.0F, 0.28F, 0.22F, 0.90F);
            drawCable(vc, mat, 0.0F, bossMidY - 0.22F, 0.0F, tx, targetMidY - 0.22F, tz,
                    0.088F, 12, 1.0F, 0.76F, 0.30F, 0.85F);
            for (int i = 0; i < 3; i++) {
                float u = (time * 0.045F + i / 3.0F) % 1.0F;
                float px = Mth.lerp(u, 0.0F, tx);
                float py = Mth.lerp(u, bossMidY, targetMidY) + Mth.sin(u * Mth.PI) * 0.75F;
                float pz = Mth.lerp(u, 0.0F, tz);
                drawBillboardCross(vc, mat, px, py, pz, 0.34F, time * 0.15F + i, T_SOFT_GLOW,
                        1.0F, 0.84F, 0.36F, 0.96F);
            }
        }
        ps.popPose();
    }

    public static void renderBurst(OmniforgeRevenantEntity entity, OmniforgeAttack atk, Vec3 burstAim,
                                   float bp, float time, PoseStack ps, MultiBufferSource buf) {
        if (atk == null) return;
        float fade = (1.0F - bp) * (1.0F - bp);
        int rgb = atk.color;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        double ex = entity.getX();
        double ey = entity.getY();
        double ez = entity.getZ();
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        VertexConsumer vca = vc;
        VertexConsumer vcw = vc;

        int burstTile = switch (atk) {
            case MOON_CUT, DIAL, CONSTELLATION -> T_RUNE_RING;
            case ECLIPSE -> T_ECLIPSE_CORONA;
            case TOMBS, HARVEST -> T_SOUL_RUNE;
            case HORN, DECOY -> T_ILLAGER_BANNER;
            case CRYSTAL, QUAKE, BRIARS, ROOTS, PRISON -> T_THORN_SIGIL;
            case RIME, POLAR_RING -> T_FROST_FLAKE;
            case EMBERS, FIRESTORM, CONFLUENCE -> T_MAGMA_CRACK;
            case GALE, GUST, EYE -> T_WIND_SWIRL;
            case GRID, THUNDER -> T_STORM_ARC;
            case WAVE, UNDERTOW -> T_WAVE_CREST;
            case VORTEX, GATES -> T_VOID_VORTEX;
            case ERASURE -> T_ERASURE_GRID;
            case JUDGMENT -> T_JUDGMENT_SEAL;
        };

        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        List<OmniforgeAttack.Zone> zones = atk.zones(burstAim, atk.duration());
        int cap = Math.min(zones.size(), 12);
        for (int idx = 0; idx < cap; idx++) {
            OmniforgeAttack.Zone z = zones.get(idx);
            Vec3 c = z.center();
            float cx = (float) (c.x - ex);
            float cy = (float) (c.y - ey + 0.09D);
            float cz = (float) (c.z - ez);
            float outer = Math.min(18.0F, (float) z.outer());
            float expand = Mth.lerp(easeOut(bp), Math.max(0.5F, outer * 0.65F), outer + (atk.heavy ? 3.0F : 1.5F));
            drawGroundTile(vca, mat, cx, cy, cz, expand, time * 0.04F + idx * 0.3F, burstTile, r, g, b, 0.85F * fade);
            drawRing(vcw, mat, cx, cy + 0.02F, cz, Math.max(0.1F, expand - 0.32F), expand, 1.0F, 0.96F, 0.88F, 0.78F * fade, 28);
            if (atk.heavy) {
                float wallH = 6.2F * (1.0F - bp * 0.45F);
                int wallTile = switch (atk) {
                    case POLAR_RING, RIME -> T_FROST_CURTAIN;
                    case CONFLUENCE, FIRESTORM, EMBERS -> T_MAGMA_CURTAIN;
                    case EYE, GALE, GUST -> T_WIND_CURTAIN;
                    case WAVE, UNDERTOW -> T_WATER_CURTAIN;
                    case ERASURE -> T_ERASURE_CURTAIN;
                    default -> T_WIND_CURTAIN;
                };
                drawTexturedArcWall(vca, vcw, mat, cx, cy, cz, Math.max(0.5F, expand * 0.85F), wallH,
                        0.0F, Mth.TWO_PI, wallTile, time * 0.03F, r, g, b, 0.44F * fade, r, g, b, 24);
            }
        }
        ps.popPose();
    }

    // =========================================================================
    // 魔法 (P1)：新月巨刃 / 齿轮星盘 / 星座晶核 / 黑日环食
    // =========================================================================

    private static void renderMoonCut(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      float ax, float ay, float az, float progress, float frame, float time,
                                      float r, float g, float b, boolean flash, boolean empowered) {
        float sweepDiv = empowered ? 42.0F : 24.0F;
        float subProg = progress;
        if (empowered && frame >= 0.0F) {
            subProg = Mth.clamp((frame % 14.0F) / 14.0F, 0.0F, 1.0F);
        }
        drawGroundTile(vca, mat, ax, ay, az, 6.8F, time * 0.015F, T_RUNE_RING, r, g, b, 0.68F + 0.25F * subProg);
        float sweepAngle = frame >= 0.0F ? (frame * (float) Math.PI / sweepDiv) : (-0.35F * (1.0F - progress));
        float bladeA = frame >= 0.0F ? (empowered ? (0.52F + 0.46F * subProg) : 0.95F) : (0.35F + 0.55F * progress);
        // 倾斜 3D 新月巨刃弧面
        drawSlashArc(vca, mat, ax, ay + 1.4F, az, 6.6F, 2.2F, sweepAngle, 0.32F, T_MOON_SLASH,
                flash ? 1.0F : 0.72F, 0.95F, 1.0F, bladeA);
        // 地面银青流动能量斩痕壁（贴 T_BEAM_WALL，告别纯色硬方板）
        float dx = Mth.cos(sweepAngle) * 6.0F;
        float dz = Mth.sin(sweepAngle) * 6.0F;
        float wallH = frame >= 0.0F
                ? (empowered ? (0.85F + 1.45F * subProg) : 2.2F)
                : (0.65F + 0.95F * progress);
        drawTexturedWallStrip(vca, mat, ax - dx, ay, az - dz, ax + dx, ay, az + dz,
                wallH, 3, T_BEAM_WALL,
                0.78F, 0.96F, 1.0F, 0.72F * bladeA);
    }

    private static void renderDial(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   float ax, float ay, float az, float progress, float frame, float time,
                                   float r, float g, float b, boolean flash, boolean empowered) {
        float speedMul = empowered ? 1.45F : 1.0F;
        float rot = frame >= 0.0F ? (frame * 0.029F * speedMul) : (time * 0.008F * speedMul);
        // 贴地大型齿轮星盘 + 悬浮二重星环
        drawGroundTile(vca, mat, ax, ay, az, 12.0F, rot, T_RUNE_RING, r, g, b, empowered ? 0.74F : 0.62F);
        drawGroundTile(vca, mat, ax, ay + 3.2F, az, 5.2F, -rot * 1.8F, T_RUNE_RING, 0.85F, 0.98F, 1.0F, (empowered ? 0.60F : 0.48F) * progress);
        // 4 臂 20 格苍青激光刃壁（T_BEAM_WALL 多段平铺无拉伸，告别纯色硬板与粗白线）
        float wallH = frame >= 0.0F ? 2.8F : (0.55F + 0.75F * progress);
        float wallA = frame >= 0.0F ? (empowered ? 0.94F : 0.82F) : (0.42F + 0.30F * progress);
        for (int i = 0; i < 4; i++) {
            float a = rot + i * (Mth.PI * 0.5F);
            float x0 = ax + Mth.cos(a) * 1.6F;
            float z0 = az + Mth.sin(a) * 1.6F;
            float x1 = ax + Mth.cos(a) * 20.5F;
            float z1 = az + Mth.sin(a) * 20.5F;
            drawTexturedWallStrip(vca, mat, x0, ay, z0, x1, ay, z1, wallH, 5, T_BEAM_WALL,
                    flash ? 1.0F : 0.72F, 0.95F, 1.0F, wallA);
            drawRibbonGround(vcw, mat, x0, ay + 0.03F, z0, x1, ay + 0.03F, z1, 1.15F, r, g, b, wallA * 0.24F);
        }
    }

    private static void renderConstellation(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                            List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                            float progress, float frame, float time, float r, float g, float b) {
        int count = Math.min(zones.size(), 6);
        float dropY = frame >= 0.0F ? 0.4F : Mth.lerp(progress, 9.5F, 1.6F);
        for (int i = 0; i < count; i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            float rad = (float) z.outer();
            drawGroundTile(vca, mat, cx, cy, cz, rad, time * 0.03F + i, T_RUNE_RING, r, g, b, 0.72F);
            // 悬降旋转纹理晶面八面体星辰晶核（T_CRYSTAL_FACET 分面明暗 + 内芯微核，告别紫白模）
            float cyCore = cy + dropY + Mth.sin(time * 0.14F + i) * 0.25F;
            drawTexturedOctahedron(vca, vcw, mat, cx, cyCore, cz,
                    0.82F, time * 0.09F + i, T_CRYSTAL_FACET, 0.88F, 0.72F, 1.0F, 0.94F);
            drawTiltedRingTile(vca, mat, cx, cyCore, cz, 1.15F, 0.55F, -time * 0.12F + i,
                    T_RUNE_RING, 0.92F, 0.80F, 1.0F, 0.72F);
            if (i > 0) {
                OmniforgeAttack.Zone z0 = zones.get(0);
                float x0 = (float) (z0.center().x - ex);
                float y0 = (float) (z0.center().y - ey + 0.08D + dropY);
                float z0c = (float) (z0.center().z - ez);
                drawCable(vcw, mat, x0, y0, z0c, cx, cyCore, cz, 0.065F, 8, 0.86F, 0.72F, 1.0F, 0.62F);
            }
        }
    }

    private static void renderEclipse(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      float ax, float ay, float az, float progress, float frame, float time,
                                      float r, float g, float b, boolean flash) {
        // 地面明确区分：内圈危险(0..3.6) / 中环翠青安全走廊(3.6..7.0) / 外环危险(7.0..10.0)
        drawGroundTile(vca, mat, ax, ay, az, 3.6F, time * 0.025F, T_ECLIPSE_CORONA, 1.0F, 1.0F, 0.96F, 0.90F);
        drawRing(vcw, mat, ax, ay + 0.02F, az, 3.6F, 7.0F, 0.16F, 0.96F, 0.64F, 0.34F, 36);
        drawRing(vcw, mat, ax, ay + 0.04F, az, 3.55F, 3.85F, 0.32F, 1.0F, 0.76F, 0.94F, 36);
        drawRing(vcw, mat, ax, ay + 0.04F, az, 6.72F, 7.02F, 0.32F, 1.0F, 0.76F, 0.94F, 36);
        drawRing(vcw, mat, ax, ay + 0.02F, az, 7.0F, 10.0F, 1.0F, 0.34F, 0.14F, 0.30F + 0.22F * progress, 36);
        // 高空 3D 黑日环食日冕盘（朝向镜头近似双交叉盘）
        float sunY = ay + Mth.lerp(progress, 8.8F, 6.2F);
        drawBillboardCross(vca, mat, ax, sunY, az, 3.8F, time * 0.02F, T_ECLIPSE_CORONA, 1.0F, 1.0F, 0.96F, 0.96F);
        // 黑金流光符文日冕柱预警（T_RUNE_BEAM 柔边流光，告别纯色硬筒）
        drawTexturedBeam(vca, mat, ax, ay, az, 1.65F * (0.45F + 0.55F * progress), 7.6F, time * 0.06F,
                T_RUNE_BEAM, flash ? 1.0F : 0.98F, 0.74F, 0.28F, 0.55F + 0.30F * progress, 6);
    }

    // =========================================================================
    // 死灵 (P2)：冥骨招魂碑 / 万魂反噬收割
    // =========================================================================

    private static void renderTombs(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                    List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                    float progress, float frame, float time, float r, float g, float b) {
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, 2.4F, -time * 0.03F + i, T_SOUL_RUNE, 0.36F, 0.98F, 0.68F, 0.85F);
            // 高精刻纹冥骨招魂石碑（T_SOUL_OBELISK + 旋转魂环，告别素面绿路锥）
            float h = 2.9F * progress + 0.6F;
            drawTexturedPyramid(vca, vcw, mat, cx, cy, cz, 0.72F, h, time * 0.025F,
                    T_SOUL_OBELISK, 0.92F, 0.98F, 0.96F, 0.92F, 0.42F, 1.0F, 0.72F);
            drawTiltedRingTile(vca, mat, cx, cy + ((time * 0.06F + i) % 2.6F), cz,
                    1.15F, 0.22F, -time * 0.08F + i, T_SOUL_RUNE, 0.48F, 1.0F, 0.74F, 0.72F);
        }
    }

    private static void renderHarvest(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                      float progress, float frame, float time, float r, float g, float b, boolean flash) {
        float cx = (float) (zones.get(0).center().x - ex);
        float cy = (float) (zones.get(0).center().y - ey + 0.08D);
        float cz = (float) (zones.get(0).center().z - ez);
        drawGroundTile(vca, mat, cx, cy, cz, 4.4F, -time * 0.04F, T_SOUL_RUNE, r, g, b, 0.88F);
        // 6 道幽绿吸魂弧缆从外圈汇向 Boss 胸口
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F) + time * 0.045F;
            float sx = Mth.cos(a) * 11.0F;
            float sz = Mth.sin(a) * 11.0F;
            drawCable(vcw, mat, sx, 0.45F, sz, 0.0F, 2.2F, 0.0F, 0.14F, 8, 0.34F, 1.0F, 0.68F, 0.68F * progress + 0.22F);
        }
        // 巨型死神镰弧横扫
        float slashAng = frame >= 0.0F ? (frame * 0.24F) : (-1.1F + progress * 0.9F);
        drawSlashArc(vca, mat, cx, cy + 1.5F, cz, 5.2F, 2.0F, slashAng, -0.22F, T_MOON_SLASH,
                flash ? 1.0F : 0.42F, 1.0F, 0.72F, 0.48F + 0.48F * progress);
    }

    // =========================================================================
    // 灾厄 (P3)：诡律劫掠号角 / 魔偶冲锋
    // =========================================================================

    private static void renderHorn(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                   float bossYaw, float progress, float frame, float time, float r, float g, float b) {
        // 面部正前方 3D 鎏金裂纹号角（口吹细管 -> 喇叭口 + 定向声波环，零额外 buffer）
        float fx = -Mth.sin(bossYaw);
        float fz = Mth.cos(bossYaw);
        float hy = 2.45F + 0.14F * progress;
        float mx = fx * 0.65F;
        float mz = fz * 0.65F;
        float bx = fx * 2.05F;
        float by = hy + 0.36F;
        float bz = fz * 2.05F;
        drawCable(vcw, mat, mx, hy, mz, (mx + bx) * 0.5F, (hy + by) * 0.5F, (mz + bz) * 0.5F,
                0.11F, 4, 0.86F, 0.64F, 0.28F, 0.96F);
        drawCable(vcw, mat, (mx + bx) * 0.5F, (hy + by) * 0.5F, (mz + bz) * 0.5F, bx, by, bz,
                0.24F, 4, 1.00F, 0.84F, 0.42F, 0.98F);
        for (int w = 0; w < 3; w++) {
            float rp = ((time * 0.08F) + w / 3.0F) % 1.0F;
            float dist = 0.25F + rp * 4.2F;
            float sx = bx + fx * dist;
            float sy = by + 0.18F * dist;
            float sz = bz + fz * dist;
            float rad = 0.45F + rp * 1.9F;
            drawTiltedRingTile(vca, mat, sx, sy, sz, rad, 1.15F, bossYaw, T_ILLAGER_BANNER,
                    1.00F, 0.86F, 0.42F, (1.0F - rp) * 0.86F);
        }
        // Boss 身周扩散 3 层暗金声波环
        for (int w = 0; w < 3; w++) {
            float rp = ((time * 0.045F) + w / 3.0F) % 1.0F;
            float rad = Mth.lerp(rp, 1.2F, 13.0F);
            float a = (1.0F - rp) * 0.72F;
            drawGroundTile(vca, mat, 0, 0.10F + w * 0.03F, 0, rad, time * 0.02F, T_ILLAGER_BANNER, 0.98F, 0.78F, 0.34F, a);
        }
        for (OmniforgeAttack.Zone z : zones) {
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, 2.5F, time * 0.03F, T_ILLAGER_BANNER, 0.86F, 0.56F, 1.0F, 0.82F);
            // 纵向符文流光柱 + 飘动雕纹战旗（彻底告别纯黄塑料方柱！）
            drawTexturedBeam(vca, mat, cx, cy, cz, 0.56F, 6.4F * progress + 1.4F, time * 0.08F,
                    T_RUNE_BEAM, 1.0F, 0.82F, 0.36F, 0.84F, 6);
            drawWavingBanner(vca, mat, cx, cy + 2.4F * progress + 0.6F, cz, 1.45F, 1.15F,
                    time + cx * 0.2F, T_WAR_BANNER, 1.0F, 0.96F, 0.92F, 0.88F);
        }
    }

    private static void renderDecoy(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                    float ax, float ay, float az, float progress, float frame, float time,
                                    float r, float g, float b) {
        float adv = frame >= 0.0F ? (frame * 0.45F) : Mth.lerp(progress, -13.0F, -9.0F);
        for (int lane = -1; lane <= 1; lane++) {
            float lz = az + lane * 4.0F;
            boolean center = (lane == 0);
            float wr = center ? 1.0F : 0.82F;
            float wg = center ? 0.86F : 0.48F;
            float wb = center ? 0.36F : 1.0F;
            // 冲锋道贴地箭头轨
            drawRibbonGround(vcw, mat, ax - 13.0F, ay + 0.02F, lz, ax + 11.0F, ay + 0.02F, lz, 1.65F, wr, wg, wb, center ? 0.32F : 0.18F);
            // 立体紫金剑气斩墙（T_BEAM_WALL 流动能量墙）
            drawSlashArc(vca, mat, ax + adv, ay + 1.4F, lz, center ? 2.8F : 2.2F, 1.5F, 0.0F, 0.15F, T_MOON_SLASH,
                    wr, wg, wb, center ? 0.96F : 0.68F);
            drawTexturedWallStrip(vca, mat, ax + adv, ay, lz - 1.45F, ax + adv, ay, lz + 1.45F,
                    center ? 2.6F : 2.0F, 1, T_BEAM_WALL, wr, wg, wb, center ? 0.72F : 0.46F);
        }
    }

    // =========================================================================
    // 占卜 & 荒野 (P4)：晶岩墙 / 地脉震波 / 毒棘藤海 / 荒根缚足 / 星棘天牢
    // =========================================================================

    private static void renderCrystal(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                      float progress, float frame, float time, float r, float g, float b) {
        float cx = (float) (zones.get(0).center().x - ex);
        float cy = (float) (zones.get(0).center().y - ey + 0.08D);
        float cz = (float) (zones.get(0).center().z - ez);
        drawGroundTile(vca, mat, cx, cy, cz, 4.2F, time * 0.02F, T_THORN_SIGIL, 0.96F, 0.90F, 1.0F, 0.88F);
        float h = (frame >= 0.0F ? 3.5F : (0.6F + 2.5F * progress));
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F);
            drawTexturedPyramid(vca, vcw, mat, cx + Mth.cos(a) * 2.6F, cy, cz + Mth.sin(a) * 2.6F, 0.58F, h, a,
                    T_GEO_RUNE_PILLAR, 0.96F, 0.90F, 1.0F, 0.92F, 0.94F, 0.76F, 1.0F);
        }
    }

    private static void renderQuake(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                    float ax, float ay, float az, float progress, float frame, float time,
                                    float r, float g, float b) {
        float t = frame >= 0.0F ? Math.min(frame, 32.0F) : 0.0F;
        float rIn = frame >= 0.0F ? (t * 0.32F) : (0.5F + progress * 1.2F);
        float rOut = rIn + 3.0F;
        drawRing(vcw, mat, ax, ay + 0.03F, az, rIn, rOut, 0.92F, 0.68F, 0.34F, 0.38F, 36);
        drawGroundTile(vca, mat, ax, ay, az, rOut, time * 0.02F, T_THORN_SIGIL, 1.0F, 0.94F, 0.84F, 0.58F);
        // 沿震波前缘一排排破土顶起的纹理化 3D 琥珀晶岩尖锥
        int spikes = 16;
        float spikeR = (rIn + rOut) * 0.5F;
        float spikeH = frame >= 0.0F ? (3.0F * (0.55F + 0.45F * Mth.sin(t * 0.3F))) : (0.7F + 1.3F * progress);
        for (int i = 0; i < spikes; i++) {
            float a = i * (Mth.TWO_PI / spikes);
            drawTexturedPyramid(vca, vcw, mat, ax + Mth.cos(a) * spikeR, ay, az + Mth.sin(a) * spikeR,
                    0.60F, spikeH, a, T_MAGMA_CRACK, 0.98F, 0.78F, 0.42F, 0.90F, 1.0F, 0.92F, 0.68F);
        }
    }

    private static void renderBriars(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                     List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                     float progress, float frame, float time, float r, float g, float b) {
        float h = frame >= 0.0F ? 2.7F : (0.5F + 1.9F * progress);
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, (float) z.outer(), time * 0.02F + i, T_THORN_SIGIL, 0.68F, 0.94F, 0.44F, 0.86F);
            // 交叉 3 簇纹理带刺荆棘锥 + 顶部毒紫孢子冠
            for (int k = 0; k < 3; k++) {
                float a = k * 2.094F + i;
                drawTexturedPyramid(vca, vcw, mat, cx + Mth.cos(a) * 0.65F, cy, cz + Mth.sin(a) * 0.65F, 0.45F, h, a,
                        T_THORN_SIGIL, 0.44F, 0.86F, 0.34F, 0.88F, 0.76F, 1.0F, 0.56F);
            }
            drawTexturedOctahedron(vca, vcw, mat, cx, cy + h * 0.94F, cz, 0.48F,
                    time * 0.08F + i, T_CRYSTAL_FACET, 0.84F, 0.46F, 1.0F, 0.94F);
        }
    }

    private static void renderRoots(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                    List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                    float progress, float frame, float time, float r, float g, float b) {
        float h = frame >= 0.0F ? 2.1F : (0.4F + 1.4F * progress);
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, (float) z.outer(), -time * 0.025F + i, T_THORN_SIGIL, 0.56F, 0.90F, 0.32F, 0.88F);
            drawTexturedPyramid(vca, vcw, mat, cx, cy, cz, 0.52F, h, i * 0.8F,
                    T_THORN_SIGIL, 0.46F, 0.78F, 0.28F, 0.90F, 0.84F, 1.0F, 0.56F);
        }
    }

    private static void renderPrison(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                     float ax, float ay, float az, float progress, float frame, float time,
                                     float r, float g, float b, boolean flash) {
        // 中心 r<=1.8 翠金安全印记
        drawGroundTile(vca, mat, ax, ay, az, 1.9F, time * 0.025F, T_SAFE_DOME, 0.48F, 1.0F, 0.76F, 0.94F);
        drawRing(vcw, mat, ax, ay + 0.03F, az, 1.8F, 7.0F, flash ? 1.0F : 0.72F, 0.84F, 0.32F, 0.22F + 0.14F * progress, 36);
        // 12 根纹理紫金晶刺牢笼栏杆
        float barH = 4.8F * (0.35F + 0.65F * progress);
        for (int i = 0; i < 12; i++) {
            float a = i * (Mth.TWO_PI / 12.0F);
            float px = ax + Mth.cos(a) * 6.9F;
            float pz = az + Mth.sin(a) * 6.9F;
            drawTexturedPyramid(vca, vcw, mat, px, ay, pz, 0.48F, barH, a,
                    T_THORN_SIGIL, 0.84F, 0.56F, 1.0F, 0.88F, 1.0F, 0.88F, 0.46F);
        }
        drawRing(vcw, mat, ax, ay + barH * 0.75F, az, 6.6F, 7.1F, 0.96F, 0.84F, 0.42F, 0.82F, 28);
    }

    // =========================================================================
    // 霜冻 & 下界 (P5)：冰川棱锥 / 极寒空环 / 焦岩熔脉 / 炎龙卷 / 霜烬交汇
    // =========================================================================

    private static void renderRime(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                   float progress, float frame, float time, float r, float g, float b) {
        float cx = (float) (zones.get(0).center().x - ex);
        float cy = (float) (zones.get(0).center().y - ey + 0.08D);
        float cz = (float) (zones.get(0).center().z - ez);
        drawGroundTile(vca, mat, cx, cy, cz, 3.4F, time * 0.02F, T_FROST_FLAKE, 0.82F, 0.96F, 1.0F, 0.92F);
        float h = frame >= 0.0F ? 4.6F : (0.8F + 3.4F * progress);
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F);
            drawTexturedPyramid(vca, vcw, mat, cx + Mth.cos(a) * 2.1F, cy, cz + Mth.sin(a) * 2.1F, 0.66F, h, a,
                    T_FROST_FLAKE, 0.72F, 0.94F, 1.0F, 0.84F, 0.94F, 1.0F, 1.0F);
        }
    }

    private static void renderPolarRing(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                        float ax, float ay, float az, float progress, float frame, float time,
                                        float r, float g, float b) {
        // 中心 r<=2.5 翠青安全区
        drawGroundTile(vca, mat, ax, ay, az, 2.5F, time * 0.02F, T_SAFE_DOME, 0.48F, 1.0F, 0.84F, 0.90F);
        drawGroundTile(vca, mat, ax, ay - 0.01F, az, 8.1F, -time * 0.018F, T_FROST_FLAKE, 0.76F, 0.94F, 1.0F, 0.56F);
        float h = frame >= 0.0F ? 4.0F : (0.5F + 2.6F * progress);
        for (int i = 0; i < 10; i++) {
            float a = i * (Mth.TWO_PI / 10.0F) + time * 0.01F;
            drawTexturedPyramid(vca, vcw, mat, ax + Mth.cos(a) * 5.2F, ay, az + Mth.sin(a) * 5.2F, 0.70F, h, a,
                    T_FROST_FLAKE, 0.76F, 0.95F, 1.0F, 0.82F, 0.94F, 1.0F, 1.0F);
        }
    }

    private static void renderEmbers(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                     List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                     float progress, float frame, float time, float r, float g, float b) {
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, 2.0F, time * 0.025F + i, T_MAGMA_CRACK, 1.0F, 0.96F, 0.90F, 0.92F);
            float h = frame >= 0.0F ? 5.6F : (1.2F + 2.8F * progress);
            drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.62F, 0.88F, h, time * 0.14F + i,
                    T_MAGMA_CRACK, 1.0F, 0.84F, 0.72F, 0.72F, 1.0F, 0.86F, 0.34F, 4);
        }
    }

    private static void renderFirestorm(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                        List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                        float progress, float frame, float time, float r, float g, float b) {
        float cx = (float) (zones.get(0).center().x - ex);
        float cy = (float) (zones.get(0).center().y - ey + 0.08D);
        float cz = (float) (zones.get(0).center().z - ez);
        drawGroundTile(vca, mat, cx, cy, cz, 3.8F, time * 0.08F, T_MAGMA_CRACK, 1.0F, 0.96F, 0.90F, 0.92F);
        // 纹理滚动 + 螺旋能量丝带双层火焰龙卷漏斗
        drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.95F, 3.7F, 8.8F, time * 0.22F,
                T_MAGMA_CRACK, 1.0F, 0.90F, 0.80F, 0.78F, 1.0F, 0.86F, 0.36F, 6);
        drawTexturedFunnel(vca, vcw, mat, cx, cy + 0.2F, cz, 0.48F, 1.9F, 9.2F, -time * 0.30F,
                T_MAGMA_CRACK, 1.0F, 0.96F, 0.82F, 0.68F, 1.0F, 0.96F, 0.66F, 5);
    }

    private static void renderConfluence(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                         float ax, float ay, float az, float progress, float frame, float time, boolean flash) {
        // 台心 r<=3.5 翠白蜂巢晶格庇护穹顶（28×8 丝滑曲面，无粗铁丝笼）
        drawGroundTile(vca, mat, ax, ay + 0.03F, az, 3.6F, time * 0.03F, T_SAFE_DOME, 0.56F, 1.0F, 0.86F, 0.96F);
        drawTexturedDome(vca, vcw, mat, ax, ay, az, 3.5F, 3.4F, T_DOME_LATTICE, time * 0.04F,
                0.68F, 1.0F, 0.88F, 0.68F, 0.82F, 1.0F, 0.94F, 28, 8);
        drawRing(vcw, mat, ax, ay + 0.04F, az, 3.35F, 3.65F, 0.72F, 1.0F, 0.92F, 0.95F, 36);

        // 左半场无缝垂直渐隐冰晶帷幕 + 右半场熔火帷幕（零拉伸、无顶边白晾衣绳！）
        float wallR = Mth.lerp(progress, 22.0F, 4.4F);
        float wallH = 6.2F;
        drawTexturedArcWall(vca, vcw, mat, ax, ay, az, wallR, wallH, Mth.PI * 0.5F, Mth.PI * 1.5F,
                T_FROST_CURTAIN, time * 0.03F, flash ? 1.0F : 0.88F, 0.96F, 1.0F, 0.78F + 0.14F * progress,
                0.92F, 1.0F, 1.0F, 24);
        drawTexturedArcWall(vca, vcw, mat, ax, ay, az, wallR, wallH, -Mth.PI * 0.5F, Mth.PI * 0.5F,
                T_MAGMA_CURTAIN, -time * 0.03F, 1.0F, flash ? 0.98F : 0.92F, 0.84F, 0.78F + 0.14F * progress,
                1.0F, 0.88F, 0.42F, 24);
        // 交界处冰火底纹预警环
        drawGroundTile(vca, mat, ax, ay - 0.01F, az, Math.max(4.5F, wallR), time * 0.02F, T_MAGMA_CRACK, 1.0F, 0.95F, 0.90F, 0.42F);
    }

    // =========================================================================
    // 烈风 & 风暴 (P6)：螺旋风锥 / 切风气刃 / 锯齿落雷 / 十字高压电网 / 台风眼护罩
    // =========================================================================

    private static void renderGale(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                   float ax, float az,
                                   float progress, float frame, float time, float r, float g, float b, boolean empowered) {
        int count = zones.size();
        for (int i = 0; i < count; i++) {
            float cx = (float) (zones.get(i).center().x - ex);
            float cy = (float) (zones.get(i).center().y - ey + 0.08D);
            float cz = (float) (zones.get(i).center().z - ez);
            float sign = (i % 2 == 0) ? 1.0F : -1.0F;
            drawGroundTile(vca, mat, cx, cy, cz, 3.8F, time * 0.12F * sign, T_WIND_SWIRL, 0.84F, 0.99F, 1.0F, 0.90F);
            drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.85F, 3.8F, 9.0F, time * 0.26F * sign,
                    T_WIND_SWIRL, 0.82F, 0.99F, 1.0F, 0.68F, 0.94F, 1.0F, 1.0F, 6);
            drawTexturedFunnel(vca, vcw, mat, cx, cy + 0.3F, cz, 0.42F, 2.0F, 9.4F, -time * 0.34F * sign,
                    T_WIND_SWIRL, 0.94F, 1.0F, 1.0F, 0.60F, 0.80F, 1.0F, 0.98F, 5);
        }
        // 增效模式且后端仅返回 1 个 zone 时，中心对称补绘第二龙卷
        if (empowered && count == 1) {
            float c0x = (float) (zones.get(0).center().x - ex);
            float cy = (float) (zones.get(0).center().y - ey + 0.08D);
            float c0z = (float) (zones.get(0).center().z - ez);
            float mx = ax * 2.0F - c0x;
            float mz = az * 2.0F - c0z;
            drawGroundTile(vca, mat, mx, cy, mz, 3.8F, -time * 0.12F, T_WIND_SWIRL, 0.84F, 0.99F, 1.0F, 0.90F);
            drawTexturedFunnel(vca, vcw, mat, mx, cy, mz, 0.85F, 3.8F, 9.0F, -time * 0.26F,
                    T_WIND_SWIRL, 0.82F, 0.99F, 1.0F, 0.68F, 0.94F, 1.0F, 1.0F, 6);
            drawTexturedFunnel(vca, vcw, mat, mx, cy + 0.3F, mz, 0.42F, 2.0F, 9.4F, time * 0.34F,
                    T_WIND_SWIRL, 0.94F, 1.0F, 1.0F, 0.60F, 0.80F, 1.0F, 0.98F, 5);
        }
    }

    private static void renderGust(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   float ax, float ay, float az, float progress, float frame, float time,
                                   float r, float g, float b) {
        float pushX = frame >= 0.0F ? (frame * 0.35F) : 0.0F;
        for (int i = -2; i <= 2; i++) {
            float cz = az + i * 4.0F;
            drawSlashArc(vca, mat, ax + pushX, ay + 1.6F, cz, 2.6F, 1.8F, 0.0F, 0.0F, T_MOON_SLASH, 0.82F, 0.98F, 1.0F, 0.82F);
        }
        drawGroundTile(vca, mat, ax, ay, az, 10.5F, time * 0.04F, T_WIND_SWIRL, 0.76F, 0.96F, 1.0F, 0.38F);
    }

    private static void renderGrid(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   float ax, float ay, float az, float progress, float frame, float time,
                                   float r, float g, float b, boolean empowered) {
        float h = frame >= 0.0F ? 3.2F : (0.8F + 1.8F * progress);
        float a = frame >= 0.0F ? 0.92F : (0.45F + 0.40F * progress);
        // 十字高压电网双层锯齿电弧丝带
        drawLightningLine(vcw, mat, ax - 10.5F, ay + h * 0.5F, az, ax + 10.5F, ay + h * 0.5F, az, 0.22F, 14, time, 1.0F, 0.94F, 0.48F, a);
        drawLightningLine(vcw, mat, ax, ay + h * 0.5F, az - 10.5F, ax, ay + h * 0.5F, az + 10.5F, 0.22F, 14, time + 3.0F, 1.0F, 0.94F, 0.48F, a);
        drawRibbonGround(vcw, mat, ax - 10.5F, ay + 0.03F, az, ax + 10.5F, ay + 0.03F, az, 1.45F, 1.0F, 0.90F, 0.42F, 0.34F);
        drawRibbonGround(vcw, mat, ax, ay + 0.03F, az - 10.5F, ax, ay + 0.03F, az + 10.5F, 1.45F, 1.0F, 0.90F, 0.42F, 0.34F);
        // 增效模式：叠加 45° 斜十字高压电弧电网
        if (empowered) {
            float d = 7.4F;
            drawLightningLine(vcw, mat, ax - d, ay + h * 0.55F, az - d, ax + d, ay + h * 0.55F, az + d, 0.18F, 12, time + 5.0F, 0.62F, 0.92F, 1.0F, a * 0.85F);
            drawLightningLine(vcw, mat, ax - d, ay + h * 0.55F, az + d, ax + d, ay + h * 0.55F, az - d, 0.18F, 12, time + 8.0F, 0.62F, 0.92F, 1.0F, a * 0.85F);
            drawRibbonGround(vcw, mat, ax - d, ay + 0.04F, az - d, ax + d, ay + 0.04F, az + d, 1.05F, 0.55F, 0.88F, 1.0F, 0.26F);
            drawRibbonGround(vcw, mat, ax - d, ay + 0.04F, az + d, ax + d, ay + 0.04F, az - d, 1.05F, 0.55F, 0.88F, 1.0F, 0.26F);
        }
        // 四端锚点折线落雷柱
        for (int s : new int[]{-10, 10}) {
            drawLightningLine(vcw, mat, ax + s, ay + 12.0F, az, ax + s, ay, az, 0.20F, 9, time + s, 0.80F, 0.96F, 1.0F, 0.82F);
            drawLightningLine(vcw, mat, ax, ay + 12.0F, az + s, ax, ay, az + s, 0.20F, 9, time - s, 0.80F, 0.96F, 1.0F, 0.82F);
        }
    }

    private static void renderThunder(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                      float progress, float frame, float time, float r, float g, float b) {
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            float rad = (float) z.outer();
            drawGroundTile(vca, mat, cx, cy, cz, rad, time * 0.05F + i, T_RUNE_RING, 1.0F, 0.90F, 0.46F, 0.82F);
            // 真正的 3D 锯齿折线落雷光弧（天空直劈目标点！）
            float boltA = frame >= 0.0F ? 1.0F : (0.35F + 0.50F * progress);
            drawBillboardCross(vca, mat, cx, cy + 6.0F, cz, 2.6F, i * 0.8F, T_STORM_ARC, 1.0F, 0.96F, 0.72F, boltA * 0.88F);
            drawLightningLine(vcw, mat, cx + Mth.sin(time + i) * 0.8F, cy + 13.5F, cz, cx, cy, cz,
                    frame >= 0.0F ? 0.30F : 0.16F, 10, time * 1.3F + i * 5.0F, 1.0F, 0.96F, 0.62F, boltA);
        }
    }

    private static void renderEye(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                  List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                  float progress, float frame, float time, boolean flash) {
        float cx = (float) (zones.get(0).center().x - ex);
        float cy = (float) (zones.get(0).center().y - ey + 0.08D);
        float cz = (float) (zones.get(0).center().z - ez);
        // 移动台风眼内圈 r<=5.0：醒目翠青蜂巢庇护穹顶（28×8 丝滑曲面，零尖刺零铁丝笼！）
        drawGroundTile(vca, mat, cx, cy + 0.02F, cz, 5.1F, time * 0.04F, T_SAFE_DOME, 0.56F, 1.0F, 0.88F, 0.94F);
        drawTexturedDome(vca, vcw, mat, cx, cy, cz, 5.0F, 4.2F, T_DOME_LATTICE, -time * 0.03F,
                0.60F, 1.0F, 0.90F, 0.64F, 0.84F, 1.0F, 0.96F, 28, 8);
        drawRing(vcw, mat, cx, cy + 0.04F, cz, 4.8F, 5.15F, 0.66F, 1.0F, 0.94F, 0.95F, 36);
        // 外围高速旋转巨型无缝气浪风墙
        drawTexturedArcWall(vca, vcw, mat, cx, cy, cz, 5.6F, 8.2F, 0.0F, Mth.TWO_PI,
                T_WIND_CURTAIN, time * 0.05F, flash ? 1.0F : 0.88F, 0.98F, 1.0F, 0.58F, 0.90F, 1.0F, 1.0F, 28);
        drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 5.8F, 14.8F, 10.6F, time * 0.14F,
                T_WIND_SWIRL, 0.80F, 0.96F, 1.0F, 0.34F, 0.88F, 1.0F, 1.0F, 5);
    }

    // =========================================================================
    // 深渊 & 虚空 (P7)：6 格海啸巨浪墙 / 暗流回潮 / 黑洞吸积盘 / 双椭圆星门 / 律法抹除
    // =========================================================================

    private static void renderWave(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                   float ax, float ay, float az, float progress, float frame, float time,
                                   boolean flash, boolean empowered) {
        float t = frame >= 0.0F ? Math.min(frame, 80.0F) : 0.0F;
        float wz = az + (frame >= 0.0F ? (t * 0.7F - 28.0F) : -28.0F);
        float waveH = frame >= 0.0F ? 6.2F : (1.8F + 3.4F * progress);
        // 安全缺口：i=1..3 -> x 偏移 2..6 格（干干净净断开！）
        float gapLeft = ax + 2.0F;
        float gapRight = ax + 6.0F;
        // 左巨浪段 (-28 .. +2) 与右巨浪段 (+6 .. +28)
        drawTsunamiSegment(vca, vcw, mat, ax - 28.0F, gapLeft, ay, wz, waveH, flash);
        drawTsunamiSegment(vca, vcw, mat, gapRight, ax + 28.0F, ay, wz, waveH, flash);
        // 缺口地面铺出醒目翠青安全通道指引
        float gapMid = (gapLeft + gapRight) * 0.5F;
        drawRibbonGround(vcw, mat, gapMid, ay + 0.04F, wz - 6.0F, gapMid, ay + 0.04F, wz + 14.0F, 3.8F, 0.30F, 1.0F, 0.72F, 0.42F);
        drawGroundTile(vca, mat, gapMid, ay + 0.05F, wz + 2.0F, 2.2F, 0.0F, T_SAFE_DOME, 0.46F, 1.0F, 0.80F, 0.94F);
        // 增效模式：海啸推进期间中心同步叠绘紧凑版黑紫虚空黑洞吸积盘与引力旋涡（不遮挡安全通道）
        if (empowered) {
            float bhY = ay + 2.4F;
            drawGroundTile(vca, mat, ax, ay + 0.02F, az, 4.8F, -time * 0.085F, T_VOID_VORTEX, 0.68F, 0.28F, 1.0F, 0.66F);
            drawBillboardCross(vca, mat, ax, bhY, az, 2.25F, time * 0.11F, T_VOID_VORTEX, 0.86F, 0.44F, 1.0F, 0.88F);
            drawTiltedRingTile(vca, mat, ax, bhY, az, 3.6F, 0.40F, time * 0.16F, T_VOID_VORTEX, 0.68F, 0.26F, 1.0F, 0.76F);
        }
    }

    private static void renderUndertow(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                       float ax, float ay, float az, float progress, float frame, float time,
                                       float r, float g, float b) {
        float t = frame >= 0.0F ? Math.min(frame, 32.0F) : 0.0F;
        float rIn = Math.max(0.5F, 10.0F - t * 0.3F);
        float rOut = rIn + 3.0F;
        drawRing(vcw, mat, ax, ay + 0.03F, az, rIn, rOut, 0.24F, 0.52F, 0.98F, 0.48F, 36);
        drawTexturedArcWall(vca, vcw, mat, ax, ay, az, rOut, 3.2F, 0.0F, Mth.TWO_PI,
                T_WATER_CURTAIN, time * 0.04F, 0.78F, 0.94F, 1.0F, 0.72F, 0.82F, 0.96F, 1.0F, 28);
        drawGroundTile(vca, mat, ax, ay, az, rOut, -time * 0.08F, T_WIND_SWIRL, 0.42F, 0.78F, 1.0F, 0.40F);
    }

    private static void renderVortex(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                     float ax, float ay, float az, float progress, float frame, float time,
                                     float r, float g, float b) {
        float bhY = ay + 2.6F;
        // 地面引力旋涡底阵
        drawGroundTile(vca, mat, ax, ay, az, 7.2F, -time * 0.07F, T_VOID_VORTEX, 0.68F, 0.28F, 1.0F, 0.86F);
        // 悬浮黑紫双层吸积盘黑洞球
        drawBillboardCross(vca, mat, ax, bhY, az, 3.4F, time * 0.09F, T_VOID_VORTEX, 0.84F, 0.42F, 1.0F, 0.96F);
        drawTiltedRingTile(vca, mat, ax, bhY, az, 5.4F, 0.38F, time * 0.14F, T_VOID_VORTEX, 0.66F, 0.24F, 1.0F, 0.84F);
        drawTiltedRingTile(vca, mat, ax, bhY, az, 4.4F, -0.52F, -time * 0.18F, T_RUNE_RING, 0.96F, 0.78F, 1.0F, 0.70F);
    }

    private static void renderGates(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                    List<OmniforgeAttack.Zone> zones, double ex, double ey, double ez,
                                    float progress, float frame, float time, float r, float g, float b) {
        for (int i = 0; i < zones.size(); i++) {
            OmniforgeAttack.Zone z = zones.get(i);
            float cx = (float) (z.center().x - ex);
            float cy = (float) (z.center().y - ey + 0.08D);
            float cz = (float) (z.center().z - ez);
            drawGroundTile(vca, mat, cx, cy, cz, 3.1F, time * 0.04F * (i == 0 ? 1 : -1), T_VOID_VORTEX, 0.76F, 0.34F, 1.0F, 0.85F);
            // 立起 3D 旋转紫黑椭圆星门框架 + 门内漩涡光幕
            drawPortalArch(vca, vcw, mat, cx, cy + 2.6F, cz, 2.1F, 3.0F, time * 0.05F + i * 1.57F, 0.76F, 0.32F, 1.0F, 0.92F);
        }
    }

    private static void renderErasure(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                      OmniforgeRevenantEntity entity,
                                      float ax, float ay, float az, double ex, double ey, double ez,
                                      float progress, float frame, float time, boolean flash) {
        // 全场暗红法则裂网无缝帷幕压顶收缩（无拉扁、无顶边白线）
        float domeH = Mth.lerp(progress, 15.0F, 8.0F);
        drawGroundTile(vca, mat, ax, ay - 0.01F, az, 26.0F, time * 0.01F, T_ERASURE_GRID, 1.0F, 0.92F, 0.94F, 0.34F + 0.24F * progress);
        drawTexturedArcWall(vca, vcw, mat, ax, ay, az, 25.0F, domeH, 0.0F, Mth.TWO_PI,
                T_ERASURE_CURTAIN, time * 0.015F, flash ? 1.0F : 0.98F, 0.88F, 0.90F, 0.52F + 0.22F * progress,
                1.0F, 0.32F, 0.48F, 32);
        // 若存在免死借律光柱：绘制脚下直连光柱的金色牵引指引带 + 翠金免死纹理庇护罩！
        Optional<BlockPos> colOpt = entity.column();
        if (colOpt.isPresent()) {
            Vec3 cp = Vec3.atBottomCenterOf(colOpt.get());
            float gx = (float) (cp.x - ex);
            float gy = (float) (cp.y - ey + 0.10D);
            float gz = (float) (cp.z - ez);
            drawGroundTile(vca, mat, gx, gy + 0.02F, gz, 2.8F, time * 0.05F, T_SAFE_DOME, 0.56F, 1.0F, 0.78F, 0.98F);
            drawTexturedDome(vca, vcw, mat, gx, gy, gz, 2.4F, 3.2F, T_DOME_LATTICE, time * 0.06F,
                    1.0F, 0.94F, 0.58F, 0.66F, 1.0F, 0.96F, 0.68F, 28, 8);
            var player = Minecraft.getInstance().player;
            if (player != null) {
                float px = (float) (player.getX() - ex);
                float py = (float) (player.getY() - ey + 0.35D);
                float pz = (float) (player.getZ() - ez);
                drawCable(vcw, mat, px, py, pz, gx, gy + 0.45F, gz, 0.22F, 12, 1.0F, 0.90F, 0.36F, 0.95F);
            }
        }
    }

    // =========================================================================
    // 终末全派系 (P8)：终末审判 · 抢占星符
    // =========================================================================

    private static void renderJudgment(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                       float ax, float ay, float az, float progress, float frame, float time, boolean flash) {
        // 中心 r<=3.5 高耸翠金纹理庇护星符光罩（十里外一眼锁定安全区！）
        drawGroundTile(vca, mat, ax, ay + 0.03F, az, 3.6F, time * 0.03F, T_SAFE_DOME, 0.56F, 1.0F, 0.80F, 0.98F);
        drawGroundTile(vca, mat, ax, ay + 0.01F, az, 12.0F, -time * 0.015F, T_JUDGMENT_SEAL, 1.0F, 0.94F, 0.78F, 0.58F);
        drawTexturedDome(vca, vcw, mat, ax, ay, az, 3.5F, 4.4F, T_SAFE_DOME, time * 0.04F,
                0.66F, 1.0F, 0.86F, 0.58F, 1.0F, 0.92F, 0.56F, 28, 8);
        drawTexturedBeam(vca, mat, ax, ay, az, 1.45F, 16.5F, time * 0.06F,
                T_RUNE_BEAM, 0.56F, 1.0F, 0.82F, 0.42F, 6);
        // 高空巨型金色多环裁决圣剑/星轮虚影向下压落
        float swordY = ay + Mth.lerp(progress, 15.5F, 5.2F);
        drawGroundTile(vca, mat, ax, swordY + 3.0F, az, 6.2F, time * 0.09F, T_JUDGMENT_SEAL, 1.0F, 0.96F, 0.78F, 0.94F);
        drawGroundTile(vca, mat, ax, swordY + 1.4F, az, 4.0F, -time * 0.13F, T_RUNE_RING, 1.0F, 0.98F, 0.82F, 0.88F);
        drawGlowingJudgmentSword(vca, vcw, mat, ax, swordY, az, 1.05F, time, 1.0F, flash ? 0.98F : 0.90F, 0.48F, 0.95F);
    }

    // =========================================================================
    // 11 派系专属 3D 借律共鸣点（Resonance Column）
    // =========================================================================

    public static void renderResonanceColumn(OmniforgeRevenantEntity entity, BlockPos colPos,
                                             float partialTick, float time, PoseStack ps, MultiBufferSource buf) {
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        Vec3 p = Vec3.atBottomCenterOf(colPos);
        float cx = (float) (p.x - ex);
        float cy = (float) (p.y - ey + 0.08D);
        float cz = (float) (p.z - ez);
        int school = resolveColumnSchool(entity, colPos);

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        VertexConsumer vca = vc;
        VertexConsumer vcw = vc;
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 统一远距离可辨认的流光符文指引光束（每派系主色各不相同，零塑料方柱/素面八面体/硬板旗）
        switch (school) {
            case 0 -> { // 魔法：苍青星象仪（3 层正交逆转星环陀螺 + 晶面八面星核）
                drawGroundTile(vca, mat, cx, cy, cz, 2.2F, time * 0.03F, T_RUNE_RING, 0.72F, 0.94F, 1.0F, 0.94F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.36F, 12.5F, time * 0.08F, T_RUNE_BEAM, 0.58F, 0.92F, 1.0F, 0.72F, 6);
                drawTiltedRingTile(vca, mat, cx, cy + 2.4F, cz, 1.65F, 0.55F, time * 0.09F, T_RUNE_RING, 0.78F, 0.96F, 1.0F, 0.92F);
                drawTiltedRingTile(vca, mat, cx, cy + 2.4F, cz, 1.45F, -0.78F, -time * 0.12F, T_RUNE_RING, 0.96F, 0.92F, 0.72F, 0.88F);
                drawTiltedRingTile(vca, mat, cx, cy + 2.4F, cz, 1.25F, 1.15F, time * 0.15F, T_RUNE_RING, 0.60F, 0.92F, 1.0F, 0.85F);
                drawTexturedOctahedron(vca, vcw, mat, cx, cy + 2.4F, cz, 0.58F, time * 0.14F, T_CRYSTAL_FACET, 0.82F, 0.98F, 1.0F, 0.96F);
            }
            case 1 -> { // 死灵：冥骨招魂龛（刻纹裂骨石碑 + 3 枚绕飞魂火晶核）
                drawGroundTile(vca, mat, cx, cy, cz, 2.3F, -time * 0.03F, T_SOUL_RUNE, 0.52F, 1.0F, 0.74F, 0.94F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.38F, 11.5F, -time * 0.06F, T_RUNE_BEAM, 0.38F, 0.98F, 0.70F, 0.68F, 6);
                drawTexturedPyramid(vca, vcw, mat, cx, cy, cz, 0.78F, 3.8F, time * 0.025F,
                        T_SOUL_OBELISK, 0.90F, 0.98F, 0.94F, 0.92F, 0.56F, 1.0F, 0.78F);
                for (int i = 0; i < 3; i++) {
                    float a = time * 0.09F + i * (Mth.TWO_PI / 3.0F);
                    float oy = cy + 1.8F + Mth.sin(time * 0.12F + i * 2.1F) * 0.65F;
                    drawTexturedOctahedron(vca, vcw, mat, cx + Mth.cos(a) * 1.35F, oy, cz + Mth.sin(a) * 1.35F,
                            0.36F, a, T_CRYSTAL_FACET, 0.56F, 1.0F, 0.78F, 0.95F);
                }
            }
            case 2 -> { // 下界：焦狱火炉塔（熔脉纹棱柱 + 螺旋烈焰 + 红金晶核王冠）
                drawGroundTile(vca, mat, cx, cy, cz, 2.4F, time * 0.035F, T_MAGMA_CRACK, 1.0F, 0.94F, 0.82F, 0.96F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.42F, 12.5F, time * 0.09F, T_RUNE_BEAM, 1.0F, 0.50F, 0.18F, 0.72F, 6);
                drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.82F, 0.56F, 3.4F, time * 0.18F,
                        T_MAGMA_CURTAIN, 1.0F, 0.90F, 0.78F, 0.88F, 1.0F, 0.82F, 0.30F, 4);
                drawRing(vcw, mat, cx, cy + 3.6F, cz, 0.95F, 1.24F, 1.0F, 0.78F, 0.24F, 0.92F, 20);
                drawTexturedOctahedron(vca, vcw, mat, cx, cy + 3.9F, cz, 0.50F, -time * 0.12F, T_CRYSTAL_FACET, 1.0F, 0.58F, 0.22F, 0.95F);
            }
            case 3 -> { // 灾厄：诡律战旗碑（紫金流光旗杆 + 多段波浪飘动雕纹燕尾战旗 + 声波环）
                drawGroundTile(vca, mat, cx, cy, cz, 2.4F, time * 0.025F, T_ILLAGER_BANNER, 1.0F, 0.92F, 0.74F, 0.95F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.30F, 13.0F, 0.0F, T_RUNE_BEAM, 0.98F, 0.82F, 0.38F, 0.78F, 6);
                drawWavingBanner(vca, mat, cx, cy + 1.85F, cz, 2.15F, 1.75F, time, T_WAR_BANNER, 1.0F, 0.98F, 0.94F, 0.96F);
                float waveR = 0.8F + ((time * 0.04F) % 1.0F) * 2.4F;
                drawRing(vcw, mat, cx, cy + 0.12F, cz, Math.max(0.1F, waveR - 0.16F), waveR, 1.0F, 0.82F, 0.36F, 0.78F * (1.0F - (waveR - 0.8F) / 2.4F), 24);
            }
            case 4 -> { // 霜冻：凛冬晶簇棱柱（6 根斜向冰川棱锥 + 悬浮高速旋转六角雪花盘）
                drawGroundTile(vca, mat, cx, cy, cz, 2.3F, -time * 0.02F, T_FROST_FLAKE, 0.86F, 0.98F, 1.0F, 0.94F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.34F, 12.8F, time * 0.06F, T_RUNE_BEAM, 0.66F, 0.94F, 1.0F, 0.72F, 6);
                for (int i = 0; i < 6; i++) {
                    float a = i * (Mth.TWO_PI / 6.0F);
                    drawTexturedPyramid(vca, vcw, mat, cx + Mth.cos(a) * 0.82F, cy, cz + Mth.sin(a) * 0.82F,
                            0.36F, 2.1F + (i % 2) * 0.9F, a, T_FROST_FLAKE, 0.78F, 0.96F, 1.0F, 0.88F, 0.96F, 1.0F, 1.0F);
                }
                drawGroundTile(vca, mat, cx, cy + 3.4F + Mth.sin(time * 0.1F) * 0.2F, cz, 1.45F, time * 0.14F, T_FROST_FLAKE, 0.90F, 0.99F, 1.0F, 0.95F);
            }
            case 5 -> { // 占卜：地脉浮石星簇（紫晶浮雕岩基 + 4 枚晶面琥珀浮石 + 紫金连线）
                drawGroundTile(vca, mat, cx, cy, cz, 2.3F, time * 0.025F, T_THORN_SIGIL, 0.96F, 0.88F, 1.0F, 0.92F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.32F, 12.2F, -time * 0.07F, T_RUNE_BEAM, 0.86F, 0.62F, 1.0F, 0.68F, 6);
                drawTexturedPyramid(vca, vcw, mat, cx, cy, cz, 0.74F, 2.2F, 0.4F,
                        T_GEO_RUNE_PILLAR, 0.96F, 0.90F, 1.0F, 0.92F, 1.0F, 0.86F, 0.56F);
                for (int i = 0; i < 4; i++) {
                    float a = time * 0.08F + i * (Mth.PI * 0.5F);
                    float ox = cx + Mth.cos(a) * 1.45F;
                    float oy = cy + 2.4F + Mth.sin(time * 0.11F + i * 1.57F) * 0.65F;
                    float oz = cz + Mth.sin(a) * 1.45F;
                    drawTexturedOctahedron(vca, vcw, mat, ox, oy, oz, 0.42F, -a, T_CRYSTAL_FACET, 1.0F, 0.82F, 0.38F, 0.96F);
                    drawCable(vcw, mat, cx, cy + 1.9F, cz, ox, oy, oz, 0.045F, 5, 0.86F, 0.56F, 1.0F, 0.72F);
                }
            }
            case 6 -> { // 烈风：疾风旋涡碑（纹理螺旋小龙卷柱 + 3 道绕飞青白切风弧刃）
                drawGroundTile(vca, mat, cx, cy, cz, 2.3F, time * 0.11F, T_WIND_SWIRL, 0.84F, 0.99F, 1.0F, 0.92F);
                drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.48F, 1.45F, 5.2F, time * 0.28F,
                        T_WIND_CURTAIN, 0.86F, 0.99F, 1.0F, 0.78F, 0.96F, 1.0F, 1.0F, 5);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.28F, 13.0F, -time * 0.12F, T_RUNE_BEAM, 0.82F, 1.0F, 0.98F, 0.62F, 6);
                for (int i = 0; i < 3; i++) {
                    float yaw = time * 0.14F + i * (Mth.TWO_PI / 3.0F);
                    drawSlashArc(vca, mat, cx, cy + 2.2F + i * 0.65F, cz, 1.55F, 0.65F, yaw, 0.22F,
                            T_MOON_SLASH, 0.86F, 1.0F, 1.0F, 0.90F);
                }
            }
            case 7 -> { // 风暴：引雷避雷塔（蓝白晶尖塔 + 塔顶向四周狂舞 4 道锯齿电弧 + 天际引雷丝）
                drawGroundTile(vca, mat, cx, cy, cz, 2.4F, time * 0.04F, T_RUNE_RING, 1.0F, 0.94F, 0.56F, 0.94F);
                drawTexturedPyramid(vca, vcw, mat, cx, cy, cz, 0.66F, 4.4F, time * 0.03F,
                        T_STORM_ARC, 0.80F, 0.94F, 1.0F, 0.88F, 1.0F, 0.96F, 0.64F);
                drawBillboardCross(vca, mat, cx, cy + 5.2F, cz, 1.4F, time * 0.12F, T_STORM_ARC, 1.0F, 0.98F, 0.74F, 0.92F);
                drawLightningLine(vcw, mat, cx, cy + 14.0F, cz, cx, cy + 4.2F, cz, 0.20F, 8, time * 1.4F, 1.0F, 0.96F, 0.56F, 0.96F);
                for (int i = 0; i < 4; i++) {
                    float a = time * 0.07F + i * (Mth.PI * 0.5F);
                    drawLightningLine(vcw, mat, cx, cy + 4.1F, cz, cx + Mth.cos(a) * 1.85F, cy + 0.6F, cz + Mth.sin(a) * 1.85F,
                            0.12F, 5, time * 1.7F + i * 3.1F, 0.76F, 0.94F, 1.0F, 0.92F);
                }
            }
            case 8 -> { // 深渊：沧溟潮汐涡柱（圆形 WIND_SWIRL 海蓝涡旋底阵 + 暗流水柱 + 晶面珍珠核）
                drawGroundTile(vca, mat, cx, cy, cz, 2.4F, -time * 0.06F, T_WIND_SWIRL, 0.36F, 0.82F, 1.0F, 0.92F);
                drawTexturedFunnel(vca, vcw, mat, cx, cy, cz, 0.95F, 0.65F, 4.6F, -time * 0.16F,
                        T_WATER_CURTAIN, 0.82F, 0.94F, 1.0F, 0.84F, 0.90F, 0.98F, 1.0F, 5);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.34F, 12.6F, time * 0.06F, T_RUNE_BEAM, 0.38F, 0.76F, 1.0F, 0.66F, 6);
                drawTexturedOctahedron(vca, vcw, mat, cx, cy + 4.4F + Mth.sin(time * 0.1F) * 0.25F, cz,
                        0.60F, time * 0.09F, T_CRYSTAL_FACET, 0.72F, 0.94F, 1.0F, 0.96F);
                float foamR = 1.0F + ((time * 0.035F) % 1.0F) * 1.9F;
                drawRing(vcw, mat, cx, cy + 0.10F, cz, Math.max(0.1F, foamR - 0.16F), foamR, 0.88F, 0.98F, 1.0F, 0.85F * (1.0F - (foamR - 1.0F) / 1.9F), 24);
            }
            case 9 -> { // 荒野：古木灵藤圣柱（3 股墨绿螺旋藤蔓锥柱 + 晶面毒紫花冠星核）
                drawGroundTile(vca, mat, cx, cy, cz, 2.3F, time * 0.02F, T_THORN_SIGIL, 0.66F, 0.96F, 0.42F, 0.94F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.34F, 12.2F, time * 0.05F, T_RUNE_BEAM, 0.54F, 0.94F, 0.38F, 0.66F, 6);
                for (int i = 0; i < 3; i++) {
                    float a = time * 0.04F + i * (Mth.TWO_PI / 3.0F);
                    drawTexturedPyramid(vca, vcw, mat, cx + Mth.cos(a) * 0.62F, cy, cz + Mth.sin(a) * 0.62F,
                            0.44F, 3.6F, a, T_THORN_SIGIL, 0.44F, 0.86F, 0.30F, 0.90F, 0.78F, 1.0F, 0.56F);
                }
                drawTexturedOctahedron(vca, vcw, mat, cx, cy + 3.9F, cz, 0.58F, time * 0.10F, T_CRYSTAL_FACET, 0.84F, 0.48F, 1.0F, 0.96F);
                drawTiltedRingTile(vca, mat, cx, cy + 3.6F, cz, 1.25F, 0.25F, time * 0.08F, T_THORN_SIGIL, 0.56F, 1.0F, 0.48F, 0.82F);
            }
            default -> { // 10 虚空：星渊迷你黑洞柱（双层倾斜吸积盘微型黑洞 + 雕纹裂隙门框）
                drawGroundTile(vca, mat, cx, cy, cz, 2.4F, -time * 0.06F, T_VOID_VORTEX, 0.88F, 0.52F, 1.0F, 0.94F);
                drawTexturedBeam(vca, mat, cx, cy, cz, 0.34F, 12.8F, -time * 0.09F, T_RUNE_BEAM, 0.72F, 0.34F, 1.0F, 0.68F, 6);
                drawBillboardCross(vca, mat, cx, cy + 2.8F, cz, 1.25F, time * 0.12F, T_VOID_VORTEX, 0.92F, 0.52F, 1.0F, 0.98F);
                drawTiltedRingTile(vca, mat, cx, cy + 2.8F, cz, 1.95F, 0.46F, time * 0.16F, T_VOID_VORTEX, 0.76F, 0.32F, 1.0F, 0.90F);
                drawTiltedRingTile(vca, mat, cx, cy + 2.8F, cz, 1.65F, -0.58F, -time * 0.20F, T_RUNE_RING, 0.98F, 0.82F, 1.0F, 0.78F);
                drawPortalArch(vca, vcw, mat, cx, cy + 2.8F, cz, 1.20F, 1.85F, time * 0.06F, 0.82F, 0.36F, 1.0F, 0.88F);
            }
        }
        // 统一 2 圈柔和上升提示光环，确保玩家 20 格开外一眼锁定借律点
        for (int k = 0; k < 2; k++) {
            float rp = ((time * 0.032F) + k * 0.5F) % 1.0F;
            float ry = cy + rp * 8.5F;
            float rr = Mth.lerp(rp, 1.25F, 0.52F);
            float ra = Mth.sin(rp * Mth.PI) * 0.72F;
            drawRing(vcw, mat, cx, ry, cz, Math.max(0.1F, rr - 0.10F), rr, 1.0F, 0.96F, 0.82F, ra, 18);
        }
        ps.popPose();
    }

    // =========================================================================
    // 底层原生几何原语（单面 4 顶点 emit，依赖 entityTranslucentEmissive 原生 NO_CULL 双面可见）
    // =========================================================================

    private static float easeOut(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    private static float tileU0(int tile) { return ((tile % 8) * 128) / 1024.0F + PAD_U; }
    private static float tileV0(int tile) { return ((tile / 8) * 128) / 512.0F + PAD_V; }
    private static float tileU1(int tile) { return (((tile % 8) + 1) * 128) / 1024.0F - PAD_U; }
    private static float tileV1(int tile) { return (((tile / 8) + 1) * 128) / 512.0F - PAD_V; }

    private static void emit(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                             float u, float v, float r, float g, float b, float a) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, Mth.clamp(a, 0.0F, 1.0F))
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static void quadDS(VertexConsumer vc, Matrix4f mat,
                               float x0, float y0, float z0, float u0, float v0,
                               float x1, float y1, float z1, float u1, float v1,
                               float x2, float y2, float z2, float u2, float v2,
                               float x3, float y3, float z3, float u3, float v3,
                               float r, float g, float b, float a) {
        // entityTranslucentEmissive 原生自带 NO_CULL，仅发射单面 4 顶点避免同平面 Z-fighting 斜纹与双倍叠加
        emit(vc, mat, x0, y0, z0, u0, v0, r, g, b, a);
        emit(vc, mat, x1, y1, z1, u1, v1, r, g, b, a);
        emit(vc, mat, x2, y2, z2, u2, v2, r, g, b, a);
        emit(vc, mat, x3, y3, z3, u3, v3, r, g, b, a);
    }

    private static void drawGroundTile(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                       float halfSize, float rot, int tile,
                                       float r, float g, float b, float a) {
        float c = Mth.cos(rot), s = Mth.sin(rot);
        float dx = c * halfSize, dz = s * halfSize;
        float px = -s * halfSize, pz = c * halfSize;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        quadDS(vc, mat,
                cx - dx - px, cy, cz - dz - pz, u0, v0,
                cx + dx - px, cy, cz + dz - pz, u1, v0,
                cx + dx + px, cy, cz + dz + pz, u1, v1,
                cx - dx + px, cy, cz - dz + pz, u0, v1,
                r, g, b, a);
    }

    private static void drawBillboardCross(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                           float halfSize, float rot, int tile,
                                           float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        for (int i = 0; i < 2; i++) {
            float ang = rot + i * (Mth.PI * 0.5F);
            float dx = Mth.cos(ang) * halfSize;
            float dz = Mth.sin(ang) * halfSize;
            quadDS(vc, mat,
                    cx - dx, cy - halfSize, cz - dz, u0, v1,
                    cx + dx, cy - halfSize, cz + dz, u1, v1,
                    cx + dx, cy + halfSize, cz + dz, u1, v0,
                    cx - dx, cy + halfSize, cz - dz, u0, v0,
                    r, g, b, a);
        }
    }

    private static void drawTiltedRingTile(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                           float halfSize, float tilt, float rot, int tile,
                                           float r, float g, float b, float a) {
        float c = Mth.cos(rot), s = Mth.sin(rot);
        float ct = Mth.cos(tilt), st = Mth.sin(tilt);
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float[] sx = {-halfSize, halfSize, halfSize, -halfSize};
        float[] sz = {-halfSize, -halfSize, halfSize, halfSize};
        float[] wx = new float[4], wy = new float[4], wz = new float[4];
        for (int i = 0; i < 4; i++) {
            float rx = sx[i] * c - sz[i] * s;
            float rz = sx[i] * s + sz[i] * c;
            wx[i] = cx + rx;
            wy[i] = cy + rz * st;
            wz[i] = cz + rz * ct;
        }
        quadDS(vc, mat,
                wx[0], wy[0], wz[0], u0, v0,
                wx[1], wy[1], wz[1], u1, v0,
                wx[2], wy[2], wz[2], u1, v1,
                wx[3], wy[3], wz[3], u0, v1,
                r, g, b, a);
    }

    private static void drawSlashArc(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                     float radius, float height, float yaw, float tilt, int tile,
                                     float r, float g, float b, float a) {
        float c = Mth.cos(yaw), s = Mth.sin(yaw);
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float a0 = -1.2F + 2.4F * t0;
            float a1 = -1.2F + 2.4F * t1;
            float lx0 = Mth.cos(a0) * radius, lz0 = Mth.sin(a0) * radius;
            float lx1 = Mth.cos(a1) * radius, lz1 = Mth.sin(a1) * radius;
            float x0 = cx + lx0 * c - lz0 * s, z0 = cz + lx0 * s + lz0 * c;
            float x1 = cx + lx1 * c - lz1 * s, z1 = cz + lx1 * s + lz1 * c;
            float y0 = cy + lz0 * tilt;
            float y1 = cy + lz1 * tilt;
            float tu0 = Mth.lerp(t0, u0, u1);
            float tu1 = Mth.lerp(t1, u0, u1);
            quadDS(vc, mat,
                    x0, y0 - height * 0.35F, z0, tu0, v1,
                    x1, y1 - height * 0.35F, z1, tu1, v1,
                    x1, y1 + height * 0.65F, z1, tu1, v0,
                    x0, y0 + height * 0.65F, z0, tu0, v0,
                    r, g, b, a);
        }
    }

    private static void drawTsunamiSegment(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                           float xStart, float xEnd, float baseY, float wz,
                                           float height, boolean flash) {
        if (xEnd <= xStart + 0.1F) return;
        float u0 = tileU0(T_WAVE_CREST), v0 = tileV0(T_WAVE_CREST);
        float u1 = tileU1(T_WAVE_CREST), v1 = tileV1(T_WAVE_CREST);
        int segs = Math.max(4, (int) ((xEnd - xStart) / 3.5F));
        float r = flash ? 1.0F : 0.92F;
        float g = flash ? 1.0F : 0.97F;
        float b = 1.0F;
        for (int i = 0; i < segs; i++) {
            float tx0 = Mth.lerp(i / (float) segs, xStart, xEnd);
            float tx1 = Mth.lerp((i + 1) / (float) segs, xStart, xEnd);
            // 前倾弧形浪峰（顶部向前拱起 1.8 格）
            float midY = baseY + height * 0.55F;
            float topY = baseY + height;
            quadDS(vca, mat,
                    tx0, baseY, wz - 0.6F, u0, v1,
                    tx1, baseY, wz - 0.6F, u1, v1,
                    tx1, midY, wz + 0.4F, u1, (v0 + v1) * 0.5F,
                    tx0, midY, wz + 0.4F, u0, (v0 + v1) * 0.5F,
                    r, g, b, 0.82F);
            quadDS(vca, mat,
                    tx0, midY, wz + 0.4F, u0, (v0 + v1) * 0.5F,
                    tx1, midY, wz + 0.4F, u1, (v0 + v1) * 0.5F,
                    tx1, topY, wz + 1.85F, u1, v0,
                    tx0, topY, wz + 1.85F, u0, v0,
                    0.82F, 0.96F, 1.0F, 0.92F);
            // 浪峰白沫棱边
            quadDS(vcw, mat,
                    tx0, topY - 0.4F, wz + 1.65F, WU, WV,
                    tx1, topY - 0.4F, wz + 1.65F, WU, WV,
                    tx1, topY + 0.35F, wz + 2.25F, WU, WV,
                    tx0, topY + 0.35F, wz + 2.25F, WU, WV,
                    0.94F, 0.99F, 1.0F, 0.88F);
        }
    }

    private static void drawPortalArch(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                       float cx, float cy, float cz, float rx, float ry, float yaw,
                                       float r, float g, float b, float a) {
        float c = Mth.cos(yaw), s = Mth.sin(yaw);
        // 门内漩涡光幕
        float u0 = tileU0(T_VOID_VORTEX), v0 = tileV0(T_VOID_VORTEX), u1 = tileU1(T_VOID_VORTEX), v1 = tileV1(T_VOID_VORTEX);
        quadDS(vca, mat,
                cx - c * rx, cy - ry, cz - s * rx, u0, v1,
                cx + c * rx, cy - ry, cz + s * rx, u1, v1,
                cx + c * rx, cy + ry, cz + s * rx, u1, v0,
                cx - c * rx, cy + ry, cz - s * rx, u0, v0,
                r, g, b, a * 0.85F);
        // 雕纹虚空裂隙门框（T_VOID_RIFT_FRAME，告别纯色方块环条）
        float fu0 = tileU0(T_VOID_RIFT_FRAME), fv0 = tileV0(T_VOID_RIFT_FRAME);
        float fu1 = tileU1(T_VOID_RIFT_FRAME), fv1 = tileV1(T_VOID_RIFT_FRAME);
        float fw = rx * 1.24F, fh = ry * 1.18F;
        quadDS(vca, mat,
                cx - c * fw, cy - fh, cz - s * fw, fu0, fv1,
                cx + c * fw, cy - fh, cz + s * fw, fu1, fv1,
                cx + c * fw, cy + fh, cz + s * fw, fu1, fv0,
                cx - c * fw, cy + fh, cz - s * fw, fu0, fv0,
                0.98F, 0.78F, 1.0F, a);
    }

    private static void drawJudgmentSword(VertexConsumer vc, Matrix4f mat, float cx, float tipY, float cz,
                                          float scale, float r, float g, float b, float a) {
        // 巨型裁决圣剑双交叉剑身 + 十字护手
        float bladeH = 7.6F * scale;
        float bladeW = 0.65F * scale;
        float guardY = tipY + bladeH * 0.72F;
        for (int i = 0; i < 2; i++) {
            float dx = (i == 0 ? bladeW : 0.0F);
            float dz = (i == 1 ? bladeW : 0.0F);
            quadDS(vc, mat,
                    cx, tipY, cz, WU, WV,
                    cx + dx, tipY + bladeH * 0.25F, cz + dz, WU, WV,
                    cx + dx * 0.8F, guardY, cz + dz * 0.8F, WU, WV,
                    cx - dx * 0.8F, guardY, cz - dz * 0.8F, WU, WV,
                    r, g, b, a);
            quadDS(vc, mat,
                    cx, tipY, cz, WU, WV,
                    cx - dx * 0.8F, guardY, cz - dz * 0.8F, WU, WV,
                    cx - dx, tipY + bladeH * 0.25F, cz - dz, WU, WV,
                    cx, tipY, cz, WU, WV,
                    r, g, b, a);
            // 护手横翼
            float gw = 2.6F * scale;
            float gx = (i == 0 ? gw : 0.0F), gz = (i == 1 ? gw : 0.0F);
            quadDS(vc, mat,
                    cx - gx, guardY - 0.25F, cz - gz, WU, WV,
                    cx + gx, guardY - 0.25F, cz + gz, WU, WV,
                    cx + gx * 0.82F, guardY + 0.35F, cz + gz * 0.82F, WU, WV,
                    cx - gx * 0.82F, guardY + 0.35F, cz - gz * 0.82F, WU, WV,
                    1.0F, 0.96F, 0.74F, a);
        }
    }

    private static void drawRing(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                 float rIn, float rOut, float r, float g, float b, float a, int segs) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * (Mth.TWO_PI / segs);
            float a1 = (i + 1) * (Mth.TWO_PI / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quadDS(vc, mat,
                    cx + c0 * rIn, cy, cz + s0 * rIn, WU, WV,
                    cx + c1 * rIn, cy, cz + s1 * rIn, WU, WV,
                    cx + c1 * rOut, cy, cz + s1 * rOut, WU, WV,
                    cx + c0 * rOut, cy, cz + s0 * rOut, WU, WV,
                    r, g, b, a);
        }
    }

    private static void drawCylinderWall(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                         float radius, float height, float r, float g, float b, float a, int segs) {
        drawArcWall(vc, mat, cx, baseY, cz, radius, height, 0.0F, Mth.TWO_PI, r, g, b, a, segs);
    }

    private static void drawArcWall(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                    float radius, float height, float startAng, float endAng,
                                    float r, float g, float b, float a, int segs) {
        float topY = baseY + height;
        for (int i = 0; i < segs; i++) {
            float a0 = Mth.lerp(i / (float) segs, startAng, endAng);
            float a1 = Mth.lerp((i + 1) / (float) segs, startAng, endAng);
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            quadDS(vc, mat,
                    x0, baseY, z0, WU, WV,
                    x1, baseY, z1, WU, WV,
                    x1, topY, z1, WU, WV,
                    x0, topY, z0, WU, WV,
                    r, g, b, a);
        }
    }

    private static void drawDome(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                 float radius, float height, float r, float g, float b, float a, int segs, int rings) {
        for (int j = 0; j < rings; j++) {
            float p0 = (j / (float) rings) * (Mth.PI * 0.5F);
            float p1 = ((j + 1) / (float) rings) * (Mth.PI * 0.5F);
            float r0 = Mth.cos(p0) * radius, y0 = baseY + Mth.sin(p0) * height;
            float r1 = Mth.cos(p1) * radius, y1 = baseY + Mth.sin(p1) * height;
            float aBand = a * (1.0F - j * 0.16F);
            for (int i = 0; i < segs; i++) {
                float a0 = i * (Mth.TWO_PI / segs);
                float a1 = (i + 1) * (Mth.TWO_PI / segs);
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quadDS(vc, mat,
                        cx + c0 * r0, y0, cz + s0 * r0, WU, WV,
                        cx + c1 * r0, y0, cz + s1 * r0, WU, WV,
                        cx + c1 * r1, y1, cz + s1 * r1, WU, WV,
                        cx + c0 * r1, y1, cz + s0 * r1, WU, WV,
                        r, g, b, aBand);
            }
        }
    }

    private static void drawFunnelTornado(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                          float rBot, float rTop, float height, float rot,
                                          float r, float g, float b, float a, int layers) {
        for (int j = 0; j < layers; j++) {
            float t0 = j / (float) layers;
            float t1 = (j + 1) / (float) layers;
            float rad0 = Mth.lerp(t0, rBot, rTop);
            float rad1 = Mth.lerp(t1, rBot, rTop);
            float y0 = baseY + t0 * height;
            float y1 = baseY + t1 * height;
            float w0 = rot + t0 * 4.5F;
            float w1 = rot + t1 * 4.5F;
            int segs = 12;
            for (int i = 0; i < segs; i++) {
                float a0 = i * (Mth.TWO_PI / segs);
                float a1 = (i + 1) * (Mth.TWO_PI / segs);
                float x00 = cx + Mth.cos(a0 + w0) * rad0, z00 = cz + Mth.sin(a0 + w0) * rad0;
                float x10 = cx + Mth.cos(a1 + w0) * rad0, z10 = cz + Mth.sin(a1 + w0) * rad0;
                float x11 = cx + Mth.cos(a1 + w1) * rad1, z11 = cz + Mth.sin(a1 + w1) * rad1;
                float x01 = cx + Mth.cos(a0 + w1) * rad1, z01 = cz + Mth.sin(a0 + w1) * rad1;
                quadDS(vc, mat, x00, y0, z00, WU, WV, x10, y0, z10, WU, WV, x11, y1, z11, WU, WV, x01, y1, z01, WU, WV,
                        r, g, b, a * (0.35F + 0.65F * (1.0F - t0 * 0.6F)));
            }
        }
    }

    private static void drawPrismBeam(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                      float radius, float height, float rot,
                                      float r, float g, float b, float a, int sides) {
        float topY = baseY + height;
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * (Mth.TWO_PI / sides);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / sides);
            quadDS(vc, mat,
                    cx + Mth.cos(a0) * radius, baseY, cz + Mth.sin(a0) * radius, WU, WV,
                    cx + Mth.cos(a1) * radius, baseY, cz + Mth.sin(a1) * radius, WU, WV,
                    cx + Mth.cos(a1) * radius, topY, cz + Mth.sin(a1) * radius, WU, WV,
                    cx + Mth.cos(a0) * radius, topY, cz + Mth.sin(a0) * radius, WU, WV,
                    r, g, b, a);
        }
    }

    private static void drawPyramid(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                    float halfW, float height, float rot,
                                    float r, float g, float b, float a) {
        float[] bx = new float[4], bz = new float[4];
        for (int i = 0; i < 4; i++) {
            float ang = rot + i * (Mth.PI * 0.5F);
            bx[i] = cx + Mth.cos(ang) * halfW;
            bz[i] = cz + Mth.sin(ang) * halfW;
        }
        float tipY = baseY + height;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quadDS(vc, mat,
                    bx[i], baseY, bz[i], WU, WV,
                    bx[j], baseY, bz[j], WU, WV,
                    cx, tipY, cz, WU, WV,
                    cx, tipY, cz, WU, WV,
                    r, g, b, a);
        }
    }

    private static void drawOctahedron(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                       float radius, float rot, float r, float g, float b, float a) {
        drawPyramid(vc, mat, cx, cy, cz, radius, radius * 1.35F, rot, r, g, b, a);
        drawPyramid(vc, mat, cx, cy, cz, radius, -radius * 1.35F, rot, r * 0.85F, g * 0.85F, b, a);
    }

    private static void drawVerticalQuad(VertexConsumer vc, Matrix4f mat,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float height, float r, float g, float b, float a) {
        quadDS(vc, mat,
                x0, y0, z0, WU, WV,
                x1, y1, z1, WU, WV,
                x1, y1 + height, z1, WU, WV,
                x0, y0 + height, z0, WU, WV,
                r, g, b, a);
    }

    private static void drawRibbonGround(VertexConsumer vc, Matrix4f mat,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float width, float r, float g, float b, float a) {
        float dx = x1 - x0, dz = z1 - z0;
        float len = Math.max(0.001F, Mth.sqrt(dx * dx + dz * dz));
        float px = -dz / len * (width * 0.5F);
        float pz = dx / len * (width * 0.5F);
        quadDS(vc, mat,
                x0 - px, y0, z0 - pz, WU, WV,
                x0 + px, y0, z0 + pz, WU, WV,
                x1 + px, y1, z1 + pz, WU, WV,
                x1 - px, y1, z1 - pz, WU, WV,
                r, g, b, a);
    }

    private static void drawCable(VertexConsumer vc, Matrix4f mat,
                                  float x0, float y0, float z0, float x1, float y1, float z1,
                                  float halfW, int segs, float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float sag0 = Mth.sin(t0 * Mth.PI) * 0.75F;
            float sag1 = Mth.sin(t1 * Mth.PI) * 0.75F;
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1) + sag0, az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1) + sag1, bz = Mth.lerp(t1, z0, z1);
            quadDS(vc, mat, ax, ay - halfW, az, WU, WV, bx, by - halfW, bz, WU, WV, bx, by + halfW, bz, WU, WV, ax, ay + halfW, az, WU, WV, r, g, b, a);
            quadDS(vc, mat, ax - halfW, ay, az, WU, WV, bx - halfW, by, bz, WU, WV, bx + halfW, by, bz, WU, WV, ax + halfW, ay, az, WU, WV, r, g, b, a * 0.9F);
        }
    }

    private static void drawLightningLine(VertexConsumer vc, Matrix4f mat,
                                          float x0, float y0, float z0, float x1, float y1, float z1,
                                          float halfW, int segs, float seed, float r, float g, float b, float a) {
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float jx = (i == segs) ? 0.0F : Mth.sin(seed * 7.3F + i * 3.9F) * 0.68F;
            float jy = (i == segs) ? 0.0F : Mth.cos(seed * 5.1F + i * 4.7F) * 0.35F;
            float jz = (i == segs) ? 0.0F : Mth.sin(seed * 9.7F + i * 2.8F) * 0.68F;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float ny = Mth.lerp(t, y0, y1) + jy;
            float nz = Mth.lerp(t, z0, z1) + jz;
            quadDS(vc, mat, px - halfW, py, pz, WU, WV, nx - halfW, ny, nz, WU, WV, nx + halfW, ny, nz, WU, WV, px + halfW, py, pz, WU, WV, r, g, b, a);
            quadDS(vc, mat, px, py - halfW, pz, WU, WV, nx, ny - halfW, nz, WU, WV, nx, ny + halfW, nz, WU, WV, px, py + halfW, pz, WU, WV, 1.0F, 1.0F, 0.90F, a);
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    // =========================================================================
    // V3.3 全面去素面高精 3D 原语（全部贴 1024×512 右半区专用贴图，无塑料方块/无粗白线架）
    // =========================================================================

    private static void drawTexturedOctahedron(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                               float cx, float cy, float cz, float radius, float rot,
                                               int tile, float r, float g, float b, float a) {
        float[] bx = new float[4], bz = new float[4];
        for (int i = 0; i < 4; i++) {
            float ang = rot + i * (Mth.PI * 0.5F);
            bx[i] = cx + Mth.cos(ang) * radius;
            bz[i] = cz + Mth.sin(ang) * radius;
        }
        float topY = cy + radius * 1.38F;
        float botY = cy - radius * 1.38F;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float um = (u0 + u1) * 0.5F;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float shTop = (i % 2 == 0) ? 1.05F : 0.80F;
            float shBot = (i % 2 == 0) ? 0.76F : 0.58F;
            quadDS(vca, mat,
                    bx[i], cy, bz[i], u0, v1,
                    bx[j], cy, bz[j], u1, v1,
                    cx, topY, cz, um, v0,
                    cx, topY, cz, um, v0,
                    Math.min(1.0F, r * shTop), Math.min(1.0F, g * shTop), Math.min(1.0F, b * shTop), a);
            quadDS(vca, mat,
                    bx[i], cy, bz[i], u0, v0,
                    bx[j], cy, bz[j], u1, v0,
                    cx, botY, cz, um, v1,
                    cx, botY, cz, um, v1,
                    r * shBot, g * shBot, b * shBot, a);
        }
    }

    private static void drawTexturedBeam(VertexConsumer vca, Matrix4f mat, float cx, float baseY, float cz,
                                         float radius, float height, float rot, int tile,
                                         float r, float g, float b, float a, int sides) {
        float topY = baseY + height;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * (Mth.TWO_PI / sides);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / sides);
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            quadDS(vca, mat,
                    x0, baseY, z0, u0, v1,
                    x1, baseY, z1, u1, v1,
                    x1, topY, z1, u1, v0,
                    x0, topY, z0, u0, v0,
                    r, g, b, a);
        }
        // 内部错相旋转柔光细芯
        float ir = radius * 0.42F;
        for (int i = 0; i < 4; i++) {
            float a0 = -rot * 1.4F + i * (Mth.PI * 0.5F);
            float a1 = a0 + (Mth.PI * 0.5F);
            quadDS(vca, mat,
                    cx + Mth.cos(a0) * ir, baseY, cz + Mth.sin(a0) * ir, u0, v1,
                    cx + Mth.cos(a1) * ir, baseY, cz + Mth.sin(a1) * ir, u1, v1,
                    cx + Mth.cos(a1) * ir, topY, cz + Mth.sin(a1) * ir, u1, v0,
                    cx + Mth.cos(a0) * ir, topY, cz + Mth.sin(a0) * ir, u0, v0,
                    1.0F, 0.98F, 0.94F, a * 0.65F);
        }
    }

    private static void drawWavingBanner(VertexConsumer vca, Matrix4f mat, float cx, float baseY, float cz,
                                         float length, float height, float time, int tile,
                                         float r, float g, float b, float a) {
        int segs = 6;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float yaw = Mth.sin(time * 0.03F) * 0.25F;
        float dx = Mth.cos(yaw), dz = Mth.sin(yaw);
        float nx = -dz, nz = dx;
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float w0 = Mth.sin(time * 0.14F - i * 0.85F) * 0.22F * t0;
            float w1 = Mth.sin(time * 0.14F - (i + 1) * 0.85F) * 0.22F * t1;
            float x0 = cx + dx * length * t0 + nx * w0;
            float z0 = cz + dz * length * t0 + nz * w0;
            float x1 = cx + dx * length * t1 + nx * w1;
            float z1 = cz + dz * length * t1 + nz * w1;
            float tu0 = Mth.lerp(t0, u0, u1);
            float tu1 = Mth.lerp(t1, u0, u1);
            quadDS(vca, mat,
                    x0, baseY, z0, tu0, v1,
                    x1, baseY, z1, tu1, v1,
                    x1, baseY + height, z1, tu1, v0,
                    x0, baseY + height, z0, tu0, v0,
                    r, g, b, a);
        }
    }

    private static void drawTexturedWallStrip(VertexConsumer vca, Matrix4f mat,
                                              float x0, float y0, float z0, float x1, float y1, float z1,
                                              float height, int repeats, int tile,
                                              float r, float g, float b, float a) {
        int segs = Math.max(1, repeats);
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1), az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1), bz = Mth.lerp(t1, z0, z1);
            float su0 = (i % 2 == 0) ? u0 : u1;
            float su1 = (i % 2 == 0) ? u1 : u0;
            quadDS(vca, mat,
                    ax, ay, az, su0, v1,
                    bx, by, bz, su1, v1,
                    bx, by + height, bz, su1, v0,
                    ax, ay + height, az, su0, v0,
                    r, g, b, a);
        }
    }

    private static void drawEdgeRib(VertexConsumer vc, Matrix4f mat,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    float halfW, float r, float g, float b, float a) {
        quadDS(vc, mat, x0 - halfW, y0, z0, WU, WV, x1 - halfW, y1, z1, WU, WV, x1 + halfW, y1, z1, WU, WV, x0 + halfW, y0, z0, WU, WV, r, g, b, a);
        quadDS(vc, mat, x0, y0, z0 - halfW, WU, WV, x1, y1, z1 - halfW, WU, WV, x1, y1, z1 + halfW, WU, WV, x0, y0, z0 + halfW, WU, WV, r, g, b, a * 0.92F);
    }

    private static void drawTexturedPyramid(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                            float cx, float baseY, float cz, float halfW, float height, float rot,
                                            int tile, float r, float g, float b, float a,
                                            float er, float eg, float eb) {
        float[] bx = new float[4], bz = new float[4];
        for (int i = 0; i < 4; i++) {
            float ang = rot + i * (Mth.PI * 0.5F);
            bx[i] = cx + Mth.cos(ang) * halfW;
            bz[i] = cz + Mth.sin(ang) * halfW;
        }
        float tipY = baseY + height;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float um = (u0 + u1) * 0.5F;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float sh = (i % 2 == 0) ? 1.0F : 0.76F;
            quadDS(vca, mat,
                    bx[i], baseY, bz[i], u0, v1,
                    bx[j], baseY, bz[j], u1, v1,
                    cx, tipY, cz, um, v0,
                    cx, tipY, cz, um, v0,
                    r * sh, g * sh, b * sh, a);
            // 极细柔棱线（靠四面明暗自然出立体感，告别粗白线架）
            drawEdgeRib(vcw, mat, bx[i], baseY, bz[i], cx, tipY, cz, 0.015F, er, eg, eb, Math.min(0.42F, a * 0.42F));
        }
    }

    private static void drawTexturedArcWall(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                            float cx, float baseY, float cz, float radius, float height,
                                            float startAng, float endAng, int tile, float scrollU,
                                            float r, float g, float b, float a,
                                            float er, float eg, float eb, int segs) {
        float topY = baseY + height;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float span = Math.abs(endAng - startAng);
        int tilesAround = Math.max(2, Math.round(radius * span / Math.max(2.5F, height * 0.9F)));
        int useSegs = Math.max(segs, tilesAround * 2);
        for (int i = 0; i < useSegs; i++) {
            float t0 = i / (float) useSegs;
            float t1 = (i + 1) / (float) useSegs;
            float a0 = Mth.lerp(t0, startAng, endAng) + scrollU;
            float a1 = Mth.lerp(t1, startAng, endAng) + scrollU;
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            // 每段按镜像交替完整映射整块无缝帷幕 U，零横向拉扁、零顶部白晾衣绳！
            float su0 = (i % 2 == 0) ? u0 : u1;
            float su1 = (i % 2 == 0) ? u1 : u0;
            quadDS(vca, mat,
                    x0, baseY, z0, su0, v1,
                    x1, baseY, z1, su1, v1,
                    x1, topY, z1, su1, v0,
                    x0, topY, z0, su0, v0,
                    r, g, b, a);
        }
        // 仅在贴地底缘留一圈柔和光环指示边界
        drawRing(vcw, mat, cx, baseY + 0.04F, cz, Math.max(0.1F, radius - 0.12F), radius + 0.12F, er, eg, eb, a * 0.48F, Math.max(24, useSegs));
    }

    private static void drawTexturedDome(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                         float cx, float baseY, float cz, float radius, float height,
                                         int tile, float rot, float r, float g, float b, float a,
                                         float er, float eg, float eb, int segs, int rings) {
        int useSegs = Math.max(28, segs);
        int useRings = Math.max(8, rings);
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        for (int j = 0; j < useRings; j++) {
            float p0 = (j / (float) useRings) * (Mth.PI * 0.5F);
            float p1 = ((j + 1) / (float) useRings) * (Mth.PI * 0.5F);
            float r0 = Mth.cos(p0) * radius, y0 = baseY + Mth.sin(p0) * height;
            float r1 = Mth.cos(p1) * radius, y1 = baseY + Mth.sin(p1) * height;
            float tv0 = Mth.lerp(j / (float) useRings, v1, v0);
            float tv1 = Mth.lerp((j + 1) / (float) useRings, v1, v0);
            float aBand = a * (1.0F - (j / (float) useRings) * 0.32F);
            for (int i = 0; i < useSegs; i++) {
                float a0 = rot + i * (Mth.TWO_PI / useSegs);
                float a1 = rot + (i + 1) * (Mth.TWO_PI / useSegs);
                float tu0 = (i % 2 == 0) ? u0 : u1;
                float tu1 = (i % 2 == 0) ? u1 : u0;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quadDS(vca, mat,
                        cx + c0 * r0, y0, cz + s0 * r0, tu0, tv0,
                        cx + c1 * r0, y0, cz + s1 * r0, tu1, tv0,
                        cx + c1 * r1, y1, cz + s1 * r1, tu1, tv1,
                        cx + c0 * r1, y1, cz + s0 * r1, tu0, tv1,
                        r, g, b, aBand);
            }
        }
        // 彻底移除粗白铁丝经线，仅保留清透贴地外光环
        drawRing(vcw, mat, cx, baseY + 0.04F, cz, Math.max(0.1F, radius - 0.14F), radius + 0.14F, er, eg, eb, 0.85F, useSegs);
    }

    private static void drawTexturedFunnel(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                           float cx, float baseY, float cz, float rBot, float rTop, float height,
                                           float rot, int tile, float r, float g, float b, float a,
                                           float er, float eg, float eb, int layers) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        int useLayers = Math.max(layers, 6);
        for (int j = 0; j < useLayers; j++) {
            float t0 = j / (float) useLayers;
            float t1 = (j + 1) / (float) useLayers;
            float rad0 = Mth.lerp(t0, rBot, rTop);
            float rad1 = Mth.lerp(t1, rBot, rTop);
            float y0 = baseY + t0 * height;
            float y1 = baseY + t1 * height;
            float w0 = rot + t0 * 4.5F;
            float w1 = rot + t1 * 4.5F;
            float tv0 = Mth.lerp(t0, v1, v0);
            float tv1 = Mth.lerp(t1, v1, v0);
            int segs = 16;
            for (int i = 0; i < segs; i++) {
                float a0 = i * (Mth.TWO_PI / segs);
                float a1 = (i + 1) * (Mth.TWO_PI / segs);
                float tu0 = (i % 2 == 0) ? u0 : u1;
                float tu1 = (i % 2 == 0) ? u1 : u0;
                float x00 = cx + Mth.cos(a0 + w0) * rad0, z00 = cz + Mth.sin(a0 + w0) * rad0;
                float x10 = cx + Mth.cos(a1 + w0) * rad0, z10 = cz + Mth.sin(a1 + w0) * rad0;
                float x11 = cx + Mth.cos(a1 + w1) * rad1, z11 = cz + Mth.sin(a1 + w1) * rad1;
                float x01 = cx + Mth.cos(a0 + w1) * rad1, z01 = cz + Mth.sin(a0 + w1) * rad1;
                quadDS(vca, mat, x00, y0, z00, tu0, tv0, x10, y0, z10, tu1, tv0, x11, y1, z11, tu1, tv1, x01, y1, z01, tu0, tv1,
                        r, g, b, a * (0.42F + 0.58F * (1.0F - t0 * 0.50F)));
            }
        }
        // 错向内层柔光漩涡芯（替代生硬粗黄折线框）
        drawTexturedBeam(vca, mat, cx, baseY, cz, Math.max(0.18F, rBot * 0.36F), height * 0.90F,
                -rot * 1.3F, T_RUNE_BEAM, er, eg, eb, a * 0.52F, 6);
    }

    private static void drawGlowingJudgmentSword(VertexConsumer vca, VertexConsumer vcw, Matrix4f mat,
                                                 float cx, float tipY, float cz, float scale, float time,
                                                 float r, float g, float b, float a) {
        float bladeH = 7.8F * scale;
        float bladeW = 0.85F * scale;
        float guardY = tipY + bladeH * 0.72F;
        float u0 = tileU0(T_MOON_SLASH), v0 = tileV0(T_MOON_SLASH), u1 = tileU1(T_MOON_SLASH), v1 = tileV1(T_MOON_SLASH);
        float wu0 = tileU0(T_SWORD_WING), wv0 = tileV0(T_SWORD_WING), wu1 = tileU1(T_SWORD_WING), wv1 = tileV1(T_SWORD_WING);
        for (int i = 0; i < 2; i++) {
            float dx = (i == 0 ? bladeW : 0.0F);
            float dz = (i == 1 ? bladeW : 0.0F);
            // 纹理宽刃面
            quadDS(vca, mat,
                    cx, tipY, cz, (u0 + u1) * 0.5F, v1,
                    cx + dx, tipY + bladeH * 0.26F, cz + dz, u1, v0,
                    cx + dx * 0.82F, guardY, cz + dz * 0.82F, u1, v0,
                    cx - dx * 0.82F, guardY, cz - dz * 0.82F, u0, v0,
                    r, g, b, a);
            quadDS(vca, mat,
                    cx, tipY, cz, (u0 + u1) * 0.5F, v1,
                    cx - dx * 0.82F, guardY, cz - dz * 0.82F, u0, v0,
                    cx - dx, tipY + bladeH * 0.26F, cz - dz, u0, v0,
                    cx, tipY, cz, (u0 + u1) * 0.5F, v1,
                    r, g, b, a);
            // 透明镂空雕花金白羽翼护手（T_SWORD_WING，告别纯色矩形块）
            float gw = 3.1F * scale;
            float gh = 1.6F * scale;
            float gx = (i == 0 ? gw : 0.0F), gz = (i == 1 ? gw : 0.0F);
            quadDS(vca, mat,
                    cx - gx, guardY - gh * 0.45F, cz - gz, wu0, wv1,
                    cx + gx, guardY - gh * 0.45F, cz + gz, wu1, wv1,
                    cx + gx, guardY + gh * 0.55F, cz + gz, wu1, wv0,
                    cx - gx, guardY + gh * 0.55F, cz - gz, wu0, wv0,
                    1.0F, 0.98F, 0.86F, a);
        }
        // 中央刺目白金流光剑脊核 + 剑柄旋转圣印环
        drawTexturedBeam(vca, mat, cx, tipY + 0.2F, cz, 0.28F * scale, bladeH * 0.96F, time * 0.14F,
                T_RUNE_BEAM, 1.0F, 0.98F, 0.86F, 0.95F, 6);
        drawTiltedRingTile(vca, mat, cx, guardY + 1.25F * scale, cz, 1.65F * scale, 0.15F, -time * 0.10F,
                T_JUDGMENT_SEAL, 1.0F, 0.95F, 0.72F, 0.92F);
    }
}
