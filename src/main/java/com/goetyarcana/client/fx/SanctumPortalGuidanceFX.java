package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModDimensions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * V3.4 双入口常驻视觉引导渲染器（纯原生 MC 1.20.1 / Forge 47.3.22，零网络包、零 Mixin、零第三方依赖）。
 * <ul>
 *   <li>塔巅苍月终末星门（DREAM_ABYSS / dev_sandbox）：未解封显示暗紫金封锁星纹，解封后亮起双层苍月涡旋、
 *       虚空裂隙雕纹门框、18 格引路光柱与星尘微粒（即使不手持活体星图也会近域自动定位）；</li>
 *   <li>斗兽场中央核心（DREAM_ARENA）：非战斗态常驻苍月启仪双星环 + 浮空 3D 晶面星核 + 12 格引路光柱；
 *       手持「万法逆仪契印」时平滑转入紫金共鸣加速辉光与上升星火；战斗中自动平滑淡出零干扰。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SanctumPortalGuidanceFX {

    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");
    private static final ResourceLocation SIGIL_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_rite_sigil");
    private static final ResourceLocation DEV_SANDBOX_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dev_sandbox");

    private static final int LIGHT_FULL = 0x00F000F0;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 4;
    private static final float PAD_U = 3.0F / 1024.0F;
    private static final float PAD_V = 3.0F / 512.0F;
    private static final float WU = (3 * 128 + 64) / 1024.0F;
    private static final float WV = (3 * 128 + 64) / 512.0F;

    // 1024x512 (8x4) 魔法图集索引（与 OmniforgeAttackVfx / OmniforgeRenderer 严格一致）
    private static final int T_RUNE_RING = 0;
    private static final int T_CRYSTAL_FACET = 4;
    private static final int T_RUNE_BEAM = 5;
    private static final int T_VOID_VORTEX = 17;
    private static final int T_JUDGMENT_SEAL = 25;
    private static final int T_VOID_RIFT_FRAME = 31;

    private static final int ARENA_STRIDE = 512;
    private static final int ARENA_BASE_Y = 64;

    private static int clientTick = 0;
    private static int scanCooldown = 0;
    private static int arenaProbeCooldown = 0;

    @Nullable
    private static BlockPos cachedCrownPos = null;
    private static boolean cachedCrownAlongZ = false;
    private static boolean cachedCrownLocked = false;

    private static boolean arenaBossAlive = false;
    private static float arenaIdleFade = 1.0F;
    private static float prevArenaIdleFade = 1.0F;
    private static float sigilResonance = 0.0F;
    private static float prevSigilResonance = 0.0F;

    private SanctumPortalGuidanceFX() {
    }

    private static boolean isSanctumDimension(ClientLevel level) {
        return level.dimension() == ModDimensions.DREAM_ABYSS
                || level.dimension().location().equals(DEV_SANDBOX_ID);
    }

    private static boolean isArenaDimension(ClientLevel level) {
        return level.dimension() == ModDimensions.DREAM_ARENA;
    }

    private static boolean isHoldingSigil(LocalPlayer player) {
        return isSigilStack(player.getMainHandItem()) || isSigilStack(player.getOffhandItem());
    }

    private static boolean isSigilStack(ItemStack stack) {
        if (stack.isEmpty()) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return SIGIL_ID.equals(key);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        cachedCrownPos = null;
        cachedCrownAlongZ = false;
        cachedCrownLocked = false;
        arenaBossAlive = false;
        arenaIdleFade = 1.0F;
        prevArenaIdleFade = 1.0F;
        sigilResonance = 0.0F;
        prevSigilResonance = 0.0F;
        scanCooldown = 0;
        arenaProbeCooldown = 0;
        clientTick = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null || mc.player == null) return;
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        clientTick++;

        if (isSanctumDimension(level)) {
            if (--scanCooldown <= 0) {
                scanCooldown = 20;
                updateCrownPortalTarget(level, player);
            }
            spawnCrownParticles(level, player);
        } else {
            cachedCrownPos = null;
        }

        if (isArenaDimension(level)) {
            prevArenaIdleFade = arenaIdleFade;
            prevSigilResonance = sigilResonance;
            double cx = Math.round(player.getX() / (double) ARENA_STRIDE) * ARENA_STRIDE;
            double cz = Math.round(player.getZ() / (double) ARENA_STRIDE) * ARENA_STRIDE;
            if (--arenaProbeCooldown <= 0) {
                arenaProbeCooldown = 10;
                AABB box = new AABB(cx - 72.0D, ARENA_BASE_Y - 16.0D, cz - 72.0D,
                        cx + 72.0D, ARENA_BASE_Y + 64.0D, cz + 72.0D);
                List<OmniforgeRevenantEntity> list = level.getEntitiesOfClass(
                        OmniforgeRevenantEntity.class, box, Entity::isAlive);
                arenaBossAlive = !list.isEmpty();
            }
            float targetIdle = arenaBossAlive ? 0.0F : 1.0F;
            arenaIdleFade = Mth.lerp(0.12F, arenaIdleFade, targetIdle);
            float targetSigil = (!arenaBossAlive && isHoldingSigil(player)) ? 1.0F : 0.0F;
            sigilResonance = Mth.lerp(0.15F, sigilResonance, targetSigil);
            spawnArenaParticles(level, player, cx, cz);
        } else {
            arenaBossAlive = false;
            arenaIdleFade = 0.0F;
            prevArenaIdleFade = 0.0F;
            sigilResonance = 0.0F;
            prevSigilResonance = 0.0F;
        }
    }

    private static void updateCrownPortalTarget(ClientLevel level, LocalPlayer player) {
        // 1) 优先使用 DreamAtlasTerrainSampler 已对齐的 V5.2.1 螺旋星塔坐标
        if (DreamAtlasTerrainSampler.hasAlignedSanctum() && DreamAtlasTerrainSampler.getAlignedOrigin() != null) {
            BlockPos origin = DreamAtlasTerrainSampler.getAlignedOrigin();
            Rotation rot = DreamAtlasTerrainSampler.getAlignedRotation();
            cachedCrownPos = DreamAtlasTerrainSampler.sanctumLocalToWorld(
                    DreamAtlasTerrainSampler.APEX_CORE_OFFSET, origin, rot);
            cachedCrownAlongZ = (rot == Rotation.CLOCKWISE_90 || rot == Rotation.COUNTERCLOCKWISE_90);
            cachedCrownLocked = DreamAtlasTerrainSampler.barrierSeen[2]
                    && DreamAtlasTerrainSampler.barrierIntact[2];
            return;
        }
        // 2) 未手持活体星图时的 20-tick 近域兜底扫描
        BlockPos ppos = player.blockPosition();
        int minY = Math.max(level.getMinBuildHeight(), ppos.getY() - 8);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, ppos.getY() + 12);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = -20; dx <= 20; dx++) {
            for (int dz = -20; dz <= 20; dz++) {
                int wx = ppos.getX() + dx;
                int wz = ppos.getZ() + dz;
                if (!level.hasChunk(SectionPos.blockToSectionCoord(wx), SectionPos.blockToSectionCoord(wz))) continue;
                for (int y = minY; y <= maxY; y++) {
                    mp.set(wx, y, wz);
                    BlockState st = level.getBlockState(mp);
                    if (!st.is(ModBlocks.SOUL_RIFT_STONE.get())) continue;
                    boolean adjX = isPortalFrameBlock(level.getBlockState(mp.east()))
                            || isPortalFrameBlock(level.getBlockState(mp.west()));
                    boolean adjZ = isPortalFrameBlock(level.getBlockState(mp.north()))
                            || isPortalFrameBlock(level.getBlockState(mp.south()));
                    if (adjX || adjZ) {
                        cachedCrownPos = mp.immutable();
                        cachedCrownAlongZ = adjZ && !adjX;
                        cachedCrownLocked = false;
                        return;
                    }
                }
            }
        }
        cachedCrownPos = null;
    }

    private static boolean isPortalFrameBlock(BlockState st) {
        Block b = st.getBlock();
        return b == Blocks.PURPLE_STAINED_GLASS
                || b == Blocks.CYAN_STAINED_GLASS
                || b == Blocks.CRYING_OBSIDIAN;
    }

    private static void spawnCrownParticles(ClientLevel level, LocalPlayer player) {
        if (cachedCrownPos == null || cachedCrownLocked || (clientTick % 3 != 0)) return;
        double distSq = player.distanceToSqr(cachedCrownPos.getX() + 0.5, cachedCrownPos.getY() + 0.5,
                cachedCrownPos.getZ() + 0.5);
        if (distSq > 72.0D * 72.0D) return;
        double ox = (level.random.nextDouble() - 0.5) * 4.2;
        double oy = (level.random.nextDouble() - 0.5) * 5.2;
        double oz = (level.random.nextDouble() - 0.5) * 1.4;
        double px = cachedCrownPos.getX() + 0.5 + (cachedCrownAlongZ ? oz : ox);
        double py = cachedCrownPos.getY() + 0.5 + oy;
        double pz = cachedCrownPos.getZ() + 0.5 + (cachedCrownAlongZ ? ox : oz);
        if (level.random.nextBoolean()) {
            level.addParticle(ParticleTypes.END_ROD, px, py, pz, 0.0, 0.03, 0.0);
        } else {
            level.addParticle(ParticleTypes.PORTAL, px, py, pz,
                    (level.random.nextDouble() - 0.5) * 0.25, 0.12, (level.random.nextDouble() - 0.5) * 0.25);
        }
    }

    private static void spawnArenaParticles(ClientLevel level, LocalPlayer player, double cx, double cz) {
        if (arenaIdleFade <= 0.15F) return;
        if (sigilResonance > 0.25F) {
            if (clientTick % 2 == 0) {
                double ang = level.random.nextDouble() * Mth.TWO_PI;
                double rad = 1.1 + level.random.nextDouble() * 1.4;
                level.addParticle(ParticleTypes.END_ROD,
                        cx + 0.5 + Math.cos(ang) * rad, ARENA_BASE_Y + 1.18,
                        cz + 0.5 + Math.sin(ang) * rad, 0.0, 0.08, 0.0);
                level.addParticle(ParticleTypes.WAX_ON,
                        cx + 0.5 + (level.random.nextDouble() - 0.5) * 1.2,
                        ARENA_BASE_Y + 1.6 + level.random.nextDouble() * 1.5,
                        cz + 0.5 + (level.random.nextDouble() - 0.5) * 1.2, 0.0, 0.04, 0.0);
            }
        } else if (clientTick % 4 == 0 && player.distanceToSqr(cx + 0.5, ARENA_BASE_Y + 1.5, cz + 0.5) < 42.0 * 42.0) {
            double ang = level.random.nextDouble() * Mth.TWO_PI;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    cx + 0.5 + Math.cos(ang) * 2.2, ARENA_BASE_Y + 1.15,
                    cz + 0.5 + Math.sin(ang) * 2.2, 0.0, 0.035, 0.0);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) return;

        boolean drawCrown = isSanctumDimension(level) && cachedCrownPos != null;
        float pt = event.getPartialTick();
        float idleAlpha = Mth.lerp(pt, prevArenaIdleFade, arenaIdleFade);
        boolean drawArena = isArenaDimension(level) && idleAlpha > 0.02F;
        if (!drawCrown && !drawArena) return;

        float time = clientTick + pt;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType rt = RenderType.entityTranslucentEmissive(ATLAS_TEX);
        VertexConsumer vc = buffers.getBuffer(rt);

        ps.pushPose();
        try {
            if (drawCrown) {
                renderCrownPortal(vc, ps, cam, cachedCrownPos, cachedCrownAlongZ, cachedCrownLocked, time);
            }
            if (drawArena) {
                double cx = Math.round(player.getX() / (double) ARENA_STRIDE) * ARENA_STRIDE + 0.5D;
                double cz = Math.round(player.getZ() / (double) ARENA_STRIDE) * ARENA_STRIDE + 0.5D;
                float sigilT = Mth.lerp(pt, prevSigilResonance, sigilResonance);
                renderArenaCoreStandby(vc, ps, cam, cx, ARENA_BASE_Y, cz, time, idleAlpha, sigilT);
            }
        } finally {
            ps.popPose();
            buffers.endBatch(rt);
        }
    }

    private static void renderCrownPortal(VertexConsumer vc, PoseStack ps, Vec3 cam,
                                          BlockPos core, boolean alongZ, boolean locked, float time) {
        double dx = (core.getX() + 0.5D) - cam.x;
        double dy = (core.getY() + 0.5D) - cam.y;
        double dz = (core.getZ() + 0.5D) - cam.z;
        if (dx * dx + dy * dy + dz * dz > 140.0D * 140.0D) return;

        ps.pushPose();
        ps.translate(dx, dy, dz);
        Matrix4f mat = ps.last().pose();
        float pulse = 0.88F + 0.12F * Mth.sin(time * 0.06F);

        if (locked) {
            // 未解封态：暗紫金低速封锁星纹（克制且明确提示"封印未解"）
            drawPortalFaceTile(vc, mat, alongZ, 0.0F, 3.05F, time * 0.012F, T_JUDGMENT_SEAL,
                    0.72F, 0.44F, 0.86F, 0.62F * pulse, 0.18F);
            drawPortalFaceTile(vc, mat, alongZ, 0.0F, 2.35F, -time * 0.018F, T_RUNE_RING,
                    0.86F, 0.68F, 0.42F, 0.48F * pulse, 0.24F);
        } else {
            // 已启封洞开态：双层反向旋转苍月涡旋 + 虚空裂隙雕纹门框 + 18 格引路光柱
            drawPortalFaceTile(vc, mat, alongZ, 0.0F, 3.6F, time * 0.032F, T_VOID_VORTEX,
                    0.56F, 0.84F, 1.0F, 0.86F * pulse, 0.18F);
            drawPortalFaceTile(vc, mat, alongZ, 0.0F, 3.15F, -time * 0.044F, T_RUNE_RING,
                    0.82F, 0.94F, 1.0F, 0.88F * pulse, 0.24F);
            drawPortalFaceTile(vc, mat, alongZ, 0.0F, 4.15F, 0.0F, T_VOID_RIFT_FRAME,
                    0.80F, 0.56F, 1.0F, 0.90F * pulse, 0.30F);
            // 向上 18 格柔和苍月引路光柱
            drawAtlasBeam(vc, mat, 0.0F, -2.5F, 0.0F, 1.05F, 18.0F, time * 0.04F,
                    0.62F, 0.90F, 1.0F, 0.36F * pulse);
        }
        ps.popPose();
    }

    private static void renderArenaCoreStandby(VertexConsumer vc, PoseStack ps, Vec3 cam,
                                               double cx, double baseY, double cz,
                                               float time, float alpha, float sigilT) {
        ps.pushPose();
        ps.translate(cx - cam.x, baseY - cam.y, cz - cam.z);
        Matrix4f mat = ps.last().pose();

        float speed = Mth.lerp(sigilT, 1.0F, 1.8F);
        float pulse = 0.88F + 0.12F * Mth.sin(time * (0.07F * speed));

        // 苍月待机青蓝 <-> 手持逆仪契印紫金共鸣辉光
        float rOuter = Mth.lerp(sigilT, 0.58F, 1.0F);
        float gOuter = Mth.lerp(sigilT, 0.90F, 0.84F);
        float bOuter = Mth.lerp(sigilT, 1.0F, 0.46F);

        float rInner = Mth.lerp(sigilT, 0.84F, 0.82F);
        float gInner = Mth.lerp(sigilT, 0.62F, 0.52F);
        float bInner = Mth.lerp(sigilT, 1.0F, 1.0F);

        // 1. 地面双层反向旋转启仪法阵（y = baseY + 1.08 => 65.08）
        drawAtlasGroundTile(vc, mat, 0.0F, 1.08F, 0.0F, 2.60F, time * 0.025F * speed,
                T_RUNE_RING, rOuter, gOuter, bOuter, 0.86F * alpha * pulse);
        drawAtlasGroundTile(vc, mat, 0.0F, 1.13F, 0.0F, 1.65F, -time * 0.042F * speed,
                sigilT > 0.45F ? T_JUDGMENT_SEAL : T_VOID_VORTEX, rInner, gInner, bInner, 0.82F * alpha * pulse);

        // 2. 中央悬浮自转 3D 晶面星核（y = baseY + 2.85 + sin * 0.18）
        float coreY = 2.85F + Mth.sin(time * 0.06F * speed) * 0.18F;
        float coreR = Mth.lerp(sigilT, 0.52F, 0.66F);
        drawAtlasCrystal(vc, mat, 0.0F, coreY, 0.0F, coreR, time * 0.05F * speed,
                rOuter, gOuter, bOuter, 0.92F * alpha);
        drawAtlasCrystal(vc, mat, 0.0F, coreY, 0.0F, coreR * 0.62F, -time * 0.085F * speed,
                1.0F, Mth.lerp(sigilT, 0.96F, 0.94F), Mth.lerp(sigilT, 1.0F, 0.78F), 0.96F * alpha);

        // 3. 12 格清透符文引路光柱
        drawAtlasBeam(vc, mat, 0.0F, 1.08F, 0.0F, Mth.lerp(sigilT, 0.55F, 0.82F), 12.0F,
                time * 0.048F * speed, rOuter, gOuter, bOuter, Mth.lerp(sigilT, 0.34F, 0.54F) * alpha * pulse);
        ps.popPose();
    }

    private static void drawPortalFaceTile(VertexConsumer vc, Matrix4f mat, boolean alongZ,
                                           float centerY, float halfSize, float spin, int tile,
                                           float r, float g, float b, float alpha, float normalOffset) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float c = Mth.cos(spin), s = Mth.sin(spin);
        // 围绕门面法线旋转 4 个角点
        float[] lx = {-halfSize, halfSize, halfSize, -halfSize};
        float[] ly = {-halfSize, -halfSize, halfSize, halfSize};
        float[] us = {u0, u1, u1, u0};
        float[] vs = {v1, v1, v0, v0};
        for (int side = -1; side <= 1; side += 2) {
            float off = normalOffset * side;
            for (int i = 0; i < 4; i++) {
                float rx = lx[i] * c - ly[i] * s;
                float ry = lx[i] * s + ly[i] * c;
                if (alongZ) {
                    emitUV(vc, mat, off, centerY + ry, rx, us[i], vs[i], r, g, b, alpha);
                } else {
                    emitUV(vc, mat, rx, centerY + ry, off, us[i], vs[i], r, g, b, alpha);
                }
            }
        }
    }

    private static void drawAtlasGroundTile(VertexConsumer vc, Matrix4f mat, float cx, float y, float cz,
                                            float rad, float spin, int tile, float r, float g, float b, float alpha) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float c = Mth.cos(spin), s = Mth.sin(spin);
        emitUV(vc, mat, cx + (-rad * c - -rad * s), y, cz + (-rad * s + -rad * c), u0, v0, r, g, b, alpha);
        emitUV(vc, mat, cx + ( rad * c - -rad * s), y, cz + ( rad * s + -rad * c), u1, v0, r, g, b, alpha);
        emitUV(vc, mat, cx + ( rad * c -  rad * s), y, cz + ( rad * s +  rad * c), u1, v1, r, g, b, alpha);
        emitUV(vc, mat, cx + (-rad * c -  rad * s), y, cz + (-rad * s +  rad * c), u0, v1, r, g, b, alpha);
    }

    private static void drawAtlasBeam(VertexConsumer vc, Matrix4f mat, float cx, float y0, float cz,
                                      float rad, float height, float spin, float r, float g, float b, float alpha) {
        int segs = 12;
        float u0 = tileU0(T_RUNE_BEAM), v0 = tileV0(T_RUNE_BEAM);
        float u1 = tileU1(T_RUNE_BEAM), v1 = tileV1(T_RUNE_BEAM);
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * (Mth.TWO_PI / segs);
            float a1 = spin + (i + 1) * (Mth.TWO_PI / segs);
            float x0 = cx + Mth.cos(a0) * rad, z0 = cz + Mth.sin(a0) * rad;
            float x1 = cx + Mth.cos(a1) * rad, z1 = cz + Mth.sin(a1) * rad;
            emitUV(vc, mat, x0, y0, z0, u0, v1, r, g, b, alpha);
            emitUV(vc, mat, x1, y0, z1, u1, v1, r, g, b, alpha);
            emitUV(vc, mat, x1, y0 + height, z1, u1, v0, r, g, b, alpha * 0.12F);
            emitUV(vc, mat, x0, y0 + height, z0, u0, v0, r, g, b, alpha * 0.12F);
        }
    }

    private static void drawAtlasCrystal(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                         float rad, float spin, float r, float g, float b, float alpha) {
        float u0 = tileU0(T_CRYSTAL_FACET), v0 = tileV0(T_CRYSTAL_FACET);
        float u1 = tileU1(T_CRYSTAL_FACET), v1 = tileV1(T_CRYSTAL_FACET);
        float uM = (u0 + u1) * 0.5F, vM = (v0 + v1) * 0.5F;
        float h = rad * 1.48F;
        for (int i = 0; i < 4; i++) {
            float a0 = spin + i * (Mth.TWO_PI / 4.0F);
            float a1 = spin + (i + 1) * (Mth.TWO_PI / 4.0F);
            float x0 = cx + Mth.cos(a0) * rad, z0 = cz + Mth.sin(a0) * rad;
            float x1 = cx + Mth.cos(a1) * rad, z1 = cz + Mth.sin(a1) * rad;
            float sh = (i % 2 == 0) ? 1.0F : 0.78F;
            emitUV(vc, mat, cx, cy + h, cz, uM, v0, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, cx, cy + h, cz, uM, v0, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, x1, cy, z1, u1, vM, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, x0, cy, z0, u0, vM, r * sh, g * sh, b * sh, alpha);

            emitUV(vc, mat, cx, cy - h, cz, uM, v1, r * sh * 0.74F, g * sh * 0.74F, b * sh * 0.74F, alpha);
            emitUV(vc, mat, cx, cy - h, cz, uM, v1, r * sh * 0.74F, g * sh * 0.74F, b * sh * 0.74F, alpha);
            emitUV(vc, mat, x0, cy, z0, u0, vM, r * sh * 0.74F, g * sh * 0.74F, b * sh * 0.74F, alpha);
            emitUV(vc, mat, x1, cy, z1, u1, vM, r * sh * 0.74F, g * sh * 0.74F, b * sh * 0.74F, alpha);
        }
    }

    private static float tileU0(int tile) {
        return (tile % GRID_X) / (float) GRID_X + PAD_U;
    }

    private static float tileU1(int tile) {
        return ((tile % GRID_X) + 1) / (float) GRID_X - PAD_U;
    }

    private static float tileV0(int tile) {
        return (tile / GRID_X) / (float) GRID_Y + PAD_V;
    }

    private static float tileV1(int tile) {
        return ((tile / GRID_X) + 1) / (float) GRID_Y - PAD_V;
    }

    private static void emitUV(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                               float u, float v, float r, float g, float b, float a) {
        vc.vertex(mat, x, y, z)
                .color(Mth.clamp(r, 0.0F, 1.0F), Mth.clamp(g, 0.0F, 1.0F),
                        Mth.clamp(b, 0.0F, 1.0F), Mth.clamp(a, 0.0F, 1.0F))
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LIGHT_FULL)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    // 保留校准核常量以便后续扩展单色细线统一采样，全程复用魔法图集不引入独立纯白贴图
    @SuppressWarnings("unused")
    private static float calibU() {
        return WU;
    }

    @SuppressWarnings("unused")
    private static float calibV() {
        return WV;
    }
}
