package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.LoveHateEffectVisuals;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 「爱既是恨（Love Is Hate）」与「恨既是爱（Hate Is Love）」纯原生 3D 客户端渲染器：
 * <ul>
 *   <li>常驻层：自动扫描视野 {@code 48} 格内带有对应效果的 {@link LivingEntity}，渲染逆转黑紫棘环 / 粉金愈合圣环与飘浮微粒（第一人称对玩家自身自动下沉至脚踝并降低不透明度，绝不遮挡视野）；</li>
 *   <li>爆发层：在回血转伤害或受击转回血触发瞬间，渲染碎心黑紫斜裂斩 / 粉金愈合绽放涟漪与崩飞碎屑；</li>
 *   <li>全部通道显式配置 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，零深度遮挡切割、零 Mixin、零额外实体。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class LoveHateEffectFX {

    private static final ResourceLocation LOVE_RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/love_is_hate_ring.png");
    private static final ResourceLocation HATE_RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/hate_is_love_ring.png");
    private static final ResourceLocation LOVE_SLASH_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/love_is_hate_slash.png");
    private static final ResourceLocation HATE_BLOOM_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/hate_is_love_bloom.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT_BURSTS = 48;
    private static final List<ActiveBurst> ACTIVE_BURSTS = new ArrayList<>();
    private static final Map<Integer, SyncedAura> SYNCED_AURAS = new ConcurrentHashMap<>();

    private static volatile Supplier<MobEffect> loveIsHateSupplier = () -> null;
    private static volatile Supplier<MobEffect> hateIsLoveSupplier = () -> null;

    private LoveHateEffectFX() {
    }

    /**
     * 在客户端初始化阶段绑定成对的 {@link MobEffect} 注册项，以便自动绘制常驻环身光环。
     */
    public static void bindEffects(Supplier<MobEffect> loveIsHate, Supplier<MobEffect> hateIsLove) {
        loveIsHateSupplier = loveIsHate != null ? loveIsHate : () -> null;
        hateIsLoveSupplier = hateIsLove != null ? hateIsLove : () -> null;
    }

    /**
     * 同步指定实体的常驻光环状态（用于补足 MC 原版不同步怪物/Boss/其他玩家 {@code MobEffect} 给客户端的问题）。
     *
     * @param entityId 实体 ID（{@code entity.getId()}）
     * @param mask     位掩码，参见 {@link LoveHateEffectVisuals#packAuraMask(boolean, boolean)}；传入 {@code 0} 立即移除
     * @param ttlTicks 客户端过期续期上限（建议传 {@link LoveHateEffectVisuals#DEFAULT_AURA_SYNC_TTL_TICKS}，&le;0 时立即移除）
     */
    public static void syncEntityAura(int entityId, int mask, int ttlTicks) {
        int cleanMask = mask & (LoveHateEffectVisuals.AURA_LOVE_IS_HATE | LoveHateEffectVisuals.AURA_HATE_IS_LOVE);
        if (cleanMask == LoveHateEffectVisuals.AURA_NONE || ttlTicks <= 0) {
            SYNCED_AURAS.remove(entityId);
            return;
        }
        int clampedTtl = Math.min(200, ttlTicks);
        SYNCED_AURAS.put(entityId, new SyncedAura(cleanMask, clampedTtl));
    }

    /** 便捷重载：直接以两个布尔值同步指定实体的常驻光环状态。 */
    public static void syncEntityAura(int entityId, boolean hasLove, boolean hasHate, int ttlTicks) {
        syncEntityAura(entityId, LoveHateEffectVisuals.packAuraMask(hasLove, hasHate), ttlTicks);
    }

    /**
     * 在指定世界坐标处生成一次转化瞬间爆发特效。
     *
     * @param hateToLove {@code false} 为回血转伤害（爱既是恨），{@code true} 为受击转回血（恨既是爱）
     * @param x          目标中心 X 坐标
     * @param y          目标腰胸 Y 坐标
     * @param z          目标中心 Z 坐标
     * @param amount     转化的血量或伤害值，用于按对数温和缩放爆发尺寸
     */
    public static void spawnConversionBurst(boolean hateToLove, double x, double y, double z, float amount) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float clampedAmount = LoveHateEffectVisuals.clampVisualAmount(amount);
        long bits = Double.doubleToRawLongBits(x * 31.0 + y * 17.0 + z * 13.0 + clampedAmount * 7.0);
        float seed = Math.abs((float) (bits % 1000L)) / 1000.0F;

        synchronized (ACTIVE_BURSTS) {
            if (ACTIVE_BURSTS.size() >= MAX_CONCURRENT_BURSTS) {
                ACTIVE_BURSTS.remove(0);
            }
            ACTIVE_BURSTS.add(new ActiveBurst(hateToLove, x, y, z, clampedAmount, seed));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        synchronized (ACTIVE_BURSTS) {
            Iterator<ActiveBurst> it = ACTIVE_BURSTS.iterator();
            while (it.hasNext()) {
                ActiveBurst burst = it.next();
                burst.age++;
                if (burst.age >= burst.maxAge) {
                    it.remove();
                }
            }
        }
        if (!SYNCED_AURAS.isEmpty()) {
            Iterator<Map.Entry<Integer, SyncedAura>> auraIt = SYNCED_AURAS.entrySet().iterator();
            while (auraIt.hasNext()) {
                SyncedAura aura = auraIt.next().getValue();
                aura.remainingTicks--;
                if (aura.remainingTicks <= 0) {
                    auraIt.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (ACTIVE_BURSTS) {
            ACTIVE_BURSTS.clear();
        }
        SYNCED_AURAS.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        MobEffect loveEff = loveIsHateSupplier.get();
        MobEffect hateEff = hateIsLoveSupplier.get();
        boolean hasBoundEffects = (loveEff != null || hateEff != null);
        boolean hasAuraTargets = hasBoundEffects || !SYNCED_AURAS.isEmpty();

        List<ActiveBurst> burstSnapshot;
        synchronized (ACTIVE_BURSTS) {
            burstSnapshot = ACTIVE_BURSTS.isEmpty() ? List.of() : new ArrayList<>(ACTIVE_BURSTS);
        }
        if (!hasAuraTargets && burstSnapshot.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        Quaternionf camRot = event.getCamera().rotation();
        float partialTick = event.getPartialTick();
        float time = (level.getGameTime() & 0xFFFFFL) + partialTick;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // 1. 常驻环身效果（仅搜索视野 48 格内有效果的活体，合并本地 MobEffect 与 S2C 同步位掩码）
        if (hasAuraTargets) {
            double r = LoveHateEffectVisuals.SYNC_RADIUS;
            AABB box = new AABB(camPos.x - r, camPos.y - r, camPos.z - r,
                    camPos.x + r, camPos.y + r, camPos.z + r);
            List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !e.isSpectator() && e.distanceToSqr(camPos) <= r * r);
            for (LivingEntity entity : entities) {
                SyncedAura synced = SYNCED_AURAS.get(entity.getId());
                int syncedMask = synced != null ? synced.mask : LoveHateEffectVisuals.AURA_NONE;
                boolean hasLove = (loveEff != null && entity.hasEffect(loveEff))
                        || (syncedMask & LoveHateEffectVisuals.AURA_LOVE_IS_HATE) != 0;
                boolean hasHate = (hateEff != null && entity.hasEffect(hateEff))
                        || (syncedMask & LoveHateEffectVisuals.AURA_HATE_IS_LOVE) != 0;
                if (!hasLove && !hasHate) {
                    continue;
                }
                boolean isFirstPersonSelf = (entity == mc.player) && mc.options.getCameraType().isFirstPerson();
                renderEntityAuras(poseStack, buffers, camPos, entity, hasLove, hasHate,
                        isFirstPersonSelf, partialTick, time);
            }
        }

        // 2. 转化触发瞬间爆发效果
        for (ActiveBurst burst : burstSnapshot) {
            if (camPos.distanceToSqr(burst.x, burst.y, burst.z) > 64.0D * 64.0D) {
                continue;
            }
            renderBurst(poseStack, buffers, camPos, camRot, burst, partialTick);
        }
    }

    private static void renderEntityAuras(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                          LivingEntity entity, boolean hasLove, boolean hasHate,
                                          boolean isFirstPersonSelf, float partialTick, float time) {
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

        float ringRadius = Math.max(0.62F, entity.getBbWidth() * 0.92F + 0.16F);
        float baseHeight = isFirstPersonSelf ? 0.14F : Math.max(0.55F, entity.getBbHeight() * 0.45F);
        float alphaMul = isFirstPersonSelf ? 0.26F : 1.0F;
        float seed = (entity.getId() * 0.37F) % 6.283F;
        boolean dual = hasLove && hasHate;

        if (hasLove) {
            float yOff = dual ? (isFirstPersonSelf ? 0.04F : -0.16F) : 0.0F;
            float tiltX = dual ? -16.0F : -6.0F;
            renderLoveAura(poseStack, buffers,
                    ex - camPos.x, ey + baseHeight + yOff - camPos.y, ez - camPos.z,
                    ringRadius, tiltX, alphaMul, seed, time);
        }
        if (hasHate) {
            float yOff = dual ? (isFirstPersonSelf ? 0.18F : 0.22F) : 0.0F;
            float tiltX = dual ? 16.0F : 6.0F;
            renderHateAura(poseStack, buffers,
                    ex - camPos.x, ey + baseHeight + yOff - camPos.y, ez - camPos.z,
                    ringRadius * 1.04F, tiltX, alphaMul, seed, time, isFirstPersonSelf);
        }
    }

    private static void renderLoveAura(PoseStack poseStack, MultiBufferSource buffers,
                                       double rx, double ry, double rz,
                                       float radius, float tiltXDeg, float alphaMul,
                                       float seed, float time) {
        poseStack.pushPose();
        poseStack.translate(rx, ry, rz);

        // 1. 黑紫反噬棘环（逆时针旋转 + 轻微压迫脉冲）
        poseStack.pushPose();
        float pulse = 1.0F + 0.05F * Mth.sin(time * 0.18F + seed);
        poseStack.mulPose(Axis.YP.rotationDegrees(-time * 2.2F + seed * 57.3F));
        poseStack.mulPose(Axis.XP.rotationDegrees(tiltXDeg));
        float r = radius * pulse;

        VertexConsumer transVc = buffers.getBuffer(LoveHateRenderType.translucent(LOVE_RING_TEX));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        emitHorizontalQuad(transVc, mat, norm, r, 1.0F, 1.0F, 1.0F, 0.78F * alphaMul);

        VertexConsumer addVc = buffers.getBuffer(LoveHateRenderType.additive(LOVE_RING_TEX));
        emitHorizontalQuad(addVc, mat, norm, r * 1.03F, 0.92F, 0.30F, 0.62F, 0.50F * alphaMul);
        poseStack.popPose();

        // 2. 6 枚下坠的暗红/锐紫反噬星屑
        VertexConsumer colorVc = buffers.getBuffer(LoveHateRenderType.PURE_COLOR_ADD);
        Matrix4f baseMat = poseStack.last().pose();
        for (int i = 0; i < 6; i++) {
            float phase = (time * 0.028F + i / 6.0F + seed * 0.15F) % 1.0F;
            float angle = i * ((float) Math.PI / 3.0F) - time * 0.04F + seed;
            float dist = radius * (0.76F + 0.12F * Mth.sin(phase * (float) Math.PI));
            float px = Mth.cos(angle) * dist;
            float pz = Mth.sin(angle) * dist;
            float py = Mth.lerp(phase, 0.32F, -0.36F);
            float fade = Mth.sin(phase * (float) Math.PI) * alphaMul;
            boolean isPurple = (i & 1) == 0;
            float cr = isPurple ? 0.85F : 0.96F;
            float cg = isPurple ? 0.38F : 0.18F;
            float cb = isPurple ? 1.0F : 0.34F;
            emitDiamondSprite(colorVc, baseMat, px, py, pz, 0.055F, cr, cg, cb, 0.85F * fade);
        }

        poseStack.popPose();
    }

    private static void renderHateAura(PoseStack poseStack, MultiBufferSource buffers,
                                       double rx, double ry, double rz,
                                       float radius, float tiltXDeg, float alphaMul,
                                       float seed, float time, boolean suppressUpperParticles) {
        poseStack.pushPose();
        poseStack.translate(rx, ry, rz);

        // 1. 粉金愈合圣环（顺时针缓转 + 温柔呼吸）
        poseStack.pushPose();
        float breathe = 1.0F + 0.04F * Mth.sin(time * 0.12F + seed);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.6F + seed * 40.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(tiltXDeg));
        float r = radius * breathe;

        VertexConsumer transVc = buffers.getBuffer(LoveHateRenderType.translucent(HATE_RING_TEX));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        emitHorizontalQuad(transVc, mat, norm, r, 1.0F, 1.0F, 1.0F, 0.72F * alphaMul);

        VertexConsumer addVc = buffers.getBuffer(LoveHateRenderType.additive(HATE_RING_TEX));
        emitHorizontalQuad(addVc, mat, norm, r * 1.04F, 1.0F, 0.74F, 0.86F, 0.45F * alphaMul);
        poseStack.popPose();

        // 2. 6 枚上升的暖粉/翡翠治愈微光（第一人称自身降低上飘高度避免遮视线）
        VertexConsumer colorVc = buffers.getBuffer(LoveHateRenderType.PURE_COLOR_ADD);
        Matrix4f baseMat = poseStack.last().pose();
        float topY = suppressUpperParticles ? 0.18F : 0.48F;
        for (int i = 0; i < 6; i++) {
            float phase = (time * 0.025F + i / 6.0F + seed * 0.23F) % 1.0F;
            float angle = i * ((float) Math.PI / 3.0F) + time * 0.035F + seed;
            float dist = radius * (0.72F + 0.14F * Mth.cos(phase * (float) Math.PI));
            float px = Mth.cos(angle) * dist;
            float pz = Mth.sin(angle) * dist;
            float py = Mth.lerp(phase, -0.24F, topY);
            float fade = Mth.sin(phase * (float) Math.PI) * alphaMul;
            boolean isEmerald = (i % 3) == 0;
            float cr = isEmerald ? 0.55F : 1.0F;
            float cg = isEmerald ? 1.0F : 0.72F;
            float cb = isEmerald ? 0.78F : 0.85F;
            emitDiamondSprite(colorVc, baseMat, px, py, pz, 0.052F, cr, cg, cb, 0.82F * fade);
        }

        poseStack.popPose();
    }

    private static void renderBurst(PoseStack poseStack, MultiBufferSource buffers,
                                    Vec3 camPos, Quaternionf camRot,
                                    ActiveBurst burst, float partialTick) {
        float t = Mth.clamp((burst.age + partialTick) / burst.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        float logScale = (float) Math.log1p(burst.amount);

        poseStack.pushPose();
        poseStack.translate(burst.x - camPos.x, burst.y - camPos.y, burst.z - camPos.z);

        if (!burst.hateToLove) {
            // 回血转伤害：碎心黑紫裂斩 + 急缩黑红波纹 + 10 枚向外崩飞碎片
            float size = Mth.clamp(0.85F + logScale * 0.22F, 0.85F, 1.80F);
            float punch = (t < 0.22F) ? Mth.lerp(t / 0.22F, 0.45F, 1.12F) : Mth.lerp((t - 0.22F) / 0.78F, 1.12F, 0.92F);
            float alpha = (t < 0.15F) ? (t / 0.15F) : (1.0F - (t - 0.15F) / 0.85F);
            alpha = Mth.clamp(alpha, 0.0F, 1.0F);

            poseStack.pushPose();
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.ZP.rotationDegrees((burst.seed - 0.5F) * 26.0F));
            float quadHalf = 0.62F * size * punch;

            VertexConsumer transVc = buffers.getBuffer(LoveHateRenderType.translucent(LOVE_SLASH_TEX));
            emitBillboardQuad(transVc, poseStack.last().pose(), poseStack.last().normal(),
                    quadHalf, 1.0F, 1.0F, 1.0F, 0.94F * alpha);

            VertexConsumer addVc = buffers.getBuffer(LoveHateRenderType.additive(LOVE_SLASH_TEX));
            emitBillboardQuad(addVc, poseStack.last().pose(), poseStack.last().normal(),
                    quadHalf * 1.08F, 0.92F, 0.32F, 0.78F, 0.58F * alpha);
            poseStack.popPose();

            // 急缩反噬冲击环 + 崩飞棱屑
            VertexConsumer colorVc = buffers.getBuffer(LoveHateRenderType.PURE_COLOR_ADD);
            Matrix4f mat = poseStack.last().pose();
            float ringR = size * Mth.lerp(t, 1.05F, 0.38F);
            emitPureRing(colorVc, mat, ringR, 0.09F * (1.0F - t * 0.5F),
                    0.95F, 0.20F, 0.42F, 0.72F * alpha);

            for (int i = 0; i < 10; i++) {
                float a = i * 0.6283F + burst.seed * 6.28F;
                float elev = ((i % 3) - 1) * 0.35F;
                float spd = 0.45F + 0.55F * ((i * 37 % 11) / 10.0F);
                float d = t * size * spd * 1.15F;
                float px = Mth.cos(a) * d;
                float py = elev * d - t * t * 0.28F;
                float pz = Mth.sin(a) * d;
                boolean pur = (i & 1) == 0;
                emitDiamondSprite(colorVc, mat, px, py, pz, 0.068F * (1.0F - t * 0.5F),
                        pur ? 0.84F : 0.96F, pur ? 0.38F : 0.16F, pur ? 1.0F : 0.32F, 0.90F * alpha);
            }
        } else {
            // 受击转回血：粉金绽放涟漪（水平+朝向双层）+ 10 枚上飘暖粉/翡翠光点
            float size = Mth.clamp(0.85F + logScale * 0.24F, 0.85F, 1.85F);
            float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
            float alpha = (t < 0.18F) ? (t / 0.18F) : (1.0F - (t - 0.18F) / 0.82F);
            alpha = Mth.clamp(alpha, 0.0F, 1.0F);

            // 水平扩散涟漪
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 65.0F + burst.seed * 180.0F));
            float hRadius = size * Mth.lerp(easeOut, 0.35F, 1.25F);
            VertexConsumer hTrans = buffers.getBuffer(LoveHateRenderType.translucent(HATE_BLOOM_TEX));
            emitHorizontalQuad(hTrans, poseStack.last().pose(), poseStack.last().normal(),
                    hRadius, 1.0F, 1.0F, 1.0F, 0.78F * alpha);
            poseStack.popPose();

            // 面向相机愈光绽放
            poseStack.pushPose();
            poseStack.mulPose(camRot);
            float bHalf = size * Mth.lerp(easeOut, 0.30F, 0.82F);
            VertexConsumer bAdd = buffers.getBuffer(LoveHateRenderType.additive(HATE_BLOOM_TEX));
            emitBillboardQuad(bAdd, poseStack.last().pose(), poseStack.last().normal(),
                    bHalf, 1.0F, 0.88F, 0.94F, 0.85F * alpha);
            poseStack.popPose();

            // 10 枚上飘治愈光点
            VertexConsumer colorVc = buffers.getBuffer(LoveHateRenderType.PURE_COLOR_ADD);
            Matrix4f mat = poseStack.last().pose();
            for (int i = 0; i < 10; i++) {
                float a = i * 0.6283F + burst.seed * 6.28F;
                float spread = (0.28F + 0.55F * easeOut) * size;
                float px = Mth.cos(a) * spread * (0.65F + 0.35F * ((i % 2)));
                float pz = Mth.sin(a) * spread * (0.65F + 0.35F * ((i % 2)));
                float py = easeOut * (0.65F + 0.35F * ((i * 19 % 7) / 6.0F)) * size - 0.15F;
                boolean eme = (i % 3) == 0;
                emitDiamondSprite(colorVc, mat, px, py, pz, 0.062F * (1.0F - t * 0.4F),
                        eme ? 0.52F : 1.0F, eme ? 1.0F : 0.74F, eme ? 0.78F : 0.88F, 0.88F * alpha);
            }
        }

        poseStack.popPose();
    }

    private static void emitHorizontalQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, float half,
                                           float r, float g, float b, float a) {
        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(a);
        vc.vertex(mat, -half, 0.0F, -half).color(ir, ig, ib, ia).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -half, 0.0F, half).color(ir, ig, ib, ia).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, half, 0.0F, half).color(ir, ig, ib, ia).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, half, 0.0F, -half).color(ir, ig, ib, ia).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
    }

    private static void emitBillboardQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, float half,
                                          float r, float g, float b, float a) {
        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(a);
        vc.vertex(mat, -half, -half, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, half, -half, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, half, half, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -half, half, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
    }

    private static void emitPureRing(VertexConsumer vc, Matrix4f mat, float radius, float thickness,
                                     float r, float g, float b, float a) {
        final int segs = 24;
        float rIn = Math.max(0.02F, radius - thickness);
        float rOut = radius + thickness;
        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(a);
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * 2.0 * Math.PI / segs);
            float a1 = (float) ((i + 1) * 2.0 * Math.PI / segs);
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * rIn, 0.0F, s0 * rIn).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c0 * rOut, 0.0F, s0 * rOut).color(ir, ig, ib, 0).endVertex();
            vc.vertex(mat, c1 * rOut, 0.0F, s1 * rOut).color(ir, ig, ib, 0).endVertex();
            vc.vertex(mat, c1 * rIn, 0.0F, s1 * rIn).color(ir, ig, ib, ia).endVertex();
        }
    }

    private static void emitDiamondSprite(VertexConsumer vc, Matrix4f mat,
                                          float x, float y, float z, float size,
                                          float r, float g, float b, float a) {
        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(a);
        // 水平八面体交叉菱形，任何角度观看都清晰锐利
        vc.vertex(mat, x - size, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - size, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x + size, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + size, z).color(ir, ig, ib, ia).endVertex();

        vc.vertex(mat, x, y, z - size).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - size, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y, z + size).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + size, z).color(ir, ig, ib, ia).endVertex();
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    private static final class LoveHateRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> ADDITIVE_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

        private static final RenderType PURE_COLOR_ADD = RenderType.create(
                "goetyarcana_love_hate_color_add",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private LoveHateRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                   int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                   Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType additive(ResourceLocation texture) {
            return ADDITIVE_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_love_hate_add_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType translucent(ResourceLocation texture) {
            return TRANSLUCENT_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_love_hate_trans_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }

    private static final class SyncedAura {
        final int mask;
        int remainingTicks;

        private SyncedAura(int mask, int remainingTicks) {
            this.mask = mask;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final class ActiveBurst {
        final boolean hateToLove;
        final double x;
        final double y;
        final double z;
        final float amount;
        final float seed;
        final int maxAge;
        int age;

        private ActiveBurst(boolean hateToLove, double x, double y, double z, float amount, float seed) {
            this.hateToLove = hateToLove;
            this.x = x;
            this.y = y;
            this.z = z;
            this.amount = amount;
            this.seed = seed;
            this.maxAge = hateToLove ? 15 : 12;
        }
    }
}
