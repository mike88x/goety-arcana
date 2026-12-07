package com.goetyarcana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚空镰刀「处决」全新客户端演出（彻底弃用实体压扁/缩放，兼容任意生物与 3D 盔甲）：
 *
 * 时间轴（总计 18 tick ≈ 0.9s）：
 * - 0..3  tick：目标保持原样；头顶浮现 2.6× 满蓄 3D 虚空巨镰幻影后扬蓄势，脚下展开暗紫锁定环
 * - 3..6  tick：3D 巨镰 easeOutExpo 极速斜劈贯穿目标；
 *               第 5 tick 斩中瞬间：实体直接取消渲染消失 + 爆开 3.2× 自发光巨型刀光弧 + 地面冲击环
 *               + 竖向虚空裂隙 + 粒子喷涌 + 12 格内 4 tick 镜头短震 + 低频爆裂音效
 * - 6..18 tick：巨镰低位顿滞 3 tick 后迅速收束消失；弧光外推淡出；空间裂隙闭合归零
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class ExecutionDeathAnimation {

    public static final int EXECUTION_DEATH_TICKS = 18;
    private static final float IMPACT_TICK = 5.0F;

    private static final ResourceLocation VOID_SCYTHE_ID = new ResourceLocation("goetyarcana", "void_scythe");
    private static final ResourceLocation VOID_EXPLOSION_SOUND = new ResourceLocation("goetyarcana", "void_explosion");

    private static final ResourceLocation SPR_SLASH_CORE =
            new ResourceLocation("goetyarcana", "textures/effect/void_slash_core.png");
    private static final ResourceLocation SPR_SLASH_GLOW =
            new ResourceLocation("goetyarcana", "textures/effect/void_slash_glow.png");
    private static final ResourceLocation SPR_IMPACT_RING = new ResourceLocation("goetyarcana", "item/fx_impact_ring");
    private static final ResourceLocation SPR_VOID_RIFT = new ResourceLocation("goetyarcana", "item/fx_rift");

    private static final Map<Integer, ExecutionEffect> ACTIVE = new ConcurrentHashMap<>();
    private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

    private static ItemStack cachedChargedScythe = ItemStack.EMPTY;

    private ExecutionDeathAnimation() {}

    /**
     * 服务端发包触发处决演出（兼容仅传 entityId 的旧接口）。
     */
    public static void onPacket(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(entityId);
        if (entity != null) {
            onPacket(entityId, entity.getX(), entity.getY(), entity.getZ(), entity.getBbWidth(), entity.getBbHeight(), entity.getYRot());
        }
    }

    /**
     * 服务端发包触发处决演出（带坐标重载，即使实体瞬间被服务端移除也能完整演完）。
     */
    public static void onPacket(int entityId, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        float w = 0.8F;
        float h = 1.9F;
        float yaw = 0.0F;
        if (mc.level != null) {
            Entity entity = mc.level.getEntity(entityId);
            if (entity != null) {
                w = entity.getBbWidth();
                h = entity.getBbHeight();
                yaw = entity.getYRot();
            }
        }
        onPacket(entityId, x, y, z, w, h, yaw);
    }

    private static void onPacket(int entityId, double x, double y, double z, float width, float height, float yawDeg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        // 斩击朝向优先面对本地相机，确保玩家看清巨镰与弧光侧面轮廓
        float slashYaw = yawDeg;
        if (mc.player != null) {
            double dx = mc.player.getX() - x;
            double dz = mc.player.getZ() - z;
            slashYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        }

        ExecutionEffect effect = new ExecutionEffect(entityId, x, y, z, Math.max(0.6F, width), Math.max(1.2F, height), slashYaw);
        ACTIVE.put(entityId, effect);

        // 起势瞬间播放一声轻脆的虚空锁定音
        mc.level.playLocalSound(x, y + height * 0.5, z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.7F, 1.45F, false);
    }

    /** 查询实体是否处于处决中 */
    public static boolean isExecuting(int entityId) {
        return ACTIVE.containsKey(entityId);
    }

    // ===================== 1. 斩中后瞬间隐藏实体（彻底消灭紫黑方块） =====================

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        ExecutionEffect fx = ACTIVE.get(entity.getId());
        if (fx == null) return;

        float elapsed = fx.ageTicks + event.getPartialTick();
        // 第 5 tick 斩中瞬间直接隐藏本体；0..5 tick 保持原样不压扁、不变形。
        // 只有真的在死亡流程里才隐藏：高血量怪没被处决致死时（血量 > 0）继续正常渲染，
        // 否则会出现"没死却消失几帧"的闪烁。
        boolean dying = entity.isDeadOrDying() || entity.getHealth() <= 0.0F;
        if (elapsed >= IMPACT_TICK && dying) {
            event.setCanceled(true);
        }
    }

    // ===================== 2. 客户端每 tick 推进状态、粒子与斩中音效 =====================

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) return;

        Iterator<Map.Entry<Integer, ExecutionEffect>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ExecutionEffect fx = it.next().getValue();

            // 斩中前同步跟随实体位置，避免移动中的怪物错位
            if (fx.ageTicks < (int) IMPACT_TICK) {
                Entity e = level.getEntity(fx.entityId);
                if (e != null && e.isAlive()) {
                    fx.x = e.getX();
                    fx.y = e.getY();
                    fx.z = e.getZ();
                }
            }

            // 第 5 tick 触发斩中爆发（粒子 + 低频爆裂音）
            if (!fx.impactTriggered && fx.ageTicks >= (int) IMPACT_TICK) {
                fx.impactTriggered = true;
                spawnImpactParticles(level, fx);
                playImpactSound(level, fx);
            } else if (fx.ageTicks < (int) IMPACT_TICK) {
                // 蓄势锁定阶段：少量向心收束的虚空粒子
                spawnLockParticles(level, fx);
            }

            fx.ageTicks++;
            if (fx.ageTicks >= EXECUTION_DEATH_TICKS) {
                it.remove();
            }
        }
    }

    // ===================== 3. 世界空间 3D 巨镰 + 刀光弧 + 裂隙 + 冲击环渲染 =====================

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float pt = event.getPartialTick();

        for (ExecutionEffect fx : ACTIVE.values()) {
            float elapsed = fx.ageTicks + pt;
            if (elapsed >= EXECUTION_DEATH_TICKS) continue;

            poseStack.pushPose();
            poseStack.translate(fx.x - camPos.x, fx.y - camPos.y, fx.z - camPos.z);

            // (A) 地面锁定环 -> 斩中扩张冲击环
            renderImpactRing(poseStack, buffers, fx, elapsed);

            // 玩家几乎贴着尸体时，巨型刀光/巨镰会把整个屏幕糊住：
            // 近距离（< 2.4 格）只保留贴地冲击环与裂隙，其余跳过。
            double camDistance = camPos.distanceTo(new Vec3(fx.x, fx.y, fx.z));
            boolean closeUp = camDistance < 3.2D;

            // (B) 2.6× 满蓄 3D 虚空巨镰幻影凌空斩下（0..12 tick）
            if (elapsed < 12.0F && !closeUp) {
                renderPhantomScythe(mc, poseStack, buffers, fx, elapsed, (float) camDistance);
            }

            // (C) 3.2× 斜向自发光巨型刀光弧（4.2..11.5 tick）
            if (elapsed >= 4.2F && elapsed <= 11.5F) {
                if (closeUp) {
                    // 近身时改成小幅弧光，仍能看见"斩"，但不会糊屏
                    renderSlashArc3D(poseStack, buffers, fx, elapsed, 0.45F, (float) camDistance);
                } else {
                    renderSlashArc3D(poseStack, buffers, fx, elapsed, 1.0F, (float) camDistance);
                }
            }

            // (D) 竖向空间裂隙（4.8..18 tick：爆开 -> 收束闭合）
            if (elapsed >= 4.8F) {
                renderVoidRift(poseStack, buffers, camera, fx, elapsed, (float) camDistance);
            }

            poseStack.popPose();
        }

        buffers.endBatch();
    }

    // ===================== 4. 斩中瞬间 4 tick 短促镜头微震（12 格内距离衰减） =====================

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        float pt = (float) event.getPartialTick();
        float totalShake = 0.0F;
        float seedTime = mc.player.tickCount + pt;

        for (ExecutionEffect fx : ACTIVE.values()) {
            float elapsed = fx.ageTicks + pt;
            if (elapsed < IMPACT_TICK || elapsed > IMPACT_TICK + 4.5F) continue;

            double dist = mc.player.distanceToSqr(fx.x, fx.y, fx.z);
            if (dist > 144.0) continue; // 超过 12 格不震动

            float distFactor = 1.0F - (float) (Math.sqrt(dist) / 12.0);
            float timeFactor = 1.0F - (elapsed - IMPACT_TICK) / 4.5F;
            totalShake = Math.max(totalShake, distFactor * timeFactor);
        }

        if (totalShake > 0.001F) {
            float amp = 2.2F * totalShake * totalShake;
            event.setYaw(event.getYaw() + Mth.sin(seedTime * 3.7F) * amp);
            event.setPitch(event.getPitch() + Mth.cos(seedTime * 4.3F) * amp * 0.75F);
            event.setRoll(event.getRoll() + Mth.sin(seedTime * 5.1F) * amp * 0.5F);
        }
    }

    // ===================== 渲染子模块实现 =====================

    private static void renderPhantomScythe(
            Minecraft mc,
            PoseStack pose,
            MultiBufferSource buffers,
            ExecutionEffect fx,
            float elapsed,
            float camDist
    ) {
        ItemStack scythe = getChargedScytheStack();
        if (scythe.isEmpty()) return;

        float scaleBase = 2.55F * Mth.clamp(fx.height / 1.85F, 0.85F, 1.85F);
        float scale;
        float swingDeg;
        float yOffset;

        if (elapsed < 3.0F) {
            // 0..3 tick：迅速显现并向后高扬蓄势
            float u = smoothstep(elapsed / 3.0F);
            scale = scaleBase * (0.45F + 0.55F * u);
            swingDeg = Mth.lerp(u, 22.0F, 52.0F);
            yOffset = fx.height * 0.92F + 0.25F * u;
        } else if (elapsed < 6.0F) {
            // 3..6 tick：极速斜劈贯穿目标！
            float u = easeOutExpo((elapsed - 3.0F) / 3.0F);
            scale = scaleBase * (1.0F + 0.14F * Mth.sin(u * Mth.PI));
            swingDeg = Mth.lerp(u, 52.0F, -112.0F);
            yOffset = Mth.lerp(u, fx.height * 1.15F, fx.height * 0.45F);
        } else if (elapsed < 9.0F) {
            // 6..9 tick：斩落低位重武器顿滞
            float u = (elapsed - 6.0F) / 3.0F;
            scale = scaleBase;
            swingDeg = -112.0F - 6.0F * u;
            yOffset = fx.height * 0.45F - 0.06F * u;
        } else {
            // 9..12 tick：迅速收束消散
            float u = smoothstep((elapsed - 9.0F) / 3.0F);
            scale = scaleBase * (1.0F - u);
            swingDeg = -118.0F - 12.0F * u;
            yOffset = fx.height * 0.39F;
        }

        if (scale <= 0.02F) return;

        pose.pushPose();
        pose.translate(0.0F, yOffset, 0.0F);
        // 朝向玩家侧偏 20° 斜切平面，确保巨镰侧面剪影清晰
        pose.mulPose(Axis.YP.rotationDegrees(-fx.slashYaw + 20.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-18.0F));
        pose.mulPose(Axis.XP.rotationDegrees(swingDeg));
        pose.scale(scale, scale, scale);

        // THIRD_PERSON_RIGHT_HAND 自动命中 forge:separate_transforms 的 3D 满蓄巨镰模型
        mc.getItemRenderer().renderStatic(
                scythe,
                ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                pose,
                buffers,
                mc.level,
                0
        );
        pose.popPose();
    }

    /**
     * 3D 弧形刀光：24 段带厚度与轴向抬升的弧带，双 Pass（黑芯 + 加法外锋）。
     * 与旧平面贴片的区别是它真的在空间里弯，不再永远正对镜头。
     */
    private static void renderSlashArc3D(PoseStack pose, MultiBufferSource buffers, ExecutionEffect fx,
                                         float elapsed, float scaleMul, float camDist) {
        float u = Mth.clamp((elapsed - 4.2F) / 7.3F, 0.0F, 1.0F);
        float expand = easeOutExpo(u);
        float alpha = (u < 0.22F) ? (u / 0.22F) : (1.0F - smoothstep((u - 0.22F) / 0.78F));
        if (alpha <= 0.01F) {
            return;
        }

        float radius = (2.15F + 0.65F * expand) * Mth.clamp(fx.height / 1.85F, 0.85F, 1.8F) * scaleMul;
        radius = Math.min(radius, Math.max(0.6F, camDist * 0.9F));
        float arcSpan = (float) Math.toRadians(210.0D);
        float start = (float) Math.toRadians(-105.0D);
        float thickness = radius * 0.42F;
        int segments = 24;

        pose.pushPose();
        pose.translate(0.0F, fx.height * 0.58F, 0.0F);
        // 以相机朝向为基准（保证永远看得到正面），再绕视线滚出斜斩
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(expand, 35.0F, -28.0F)));
        // 弧面本身带一点纵深弯曲，避免像贴纸
        pose.mulPose(Axis.XP.rotationDegrees(18.0F));

        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        // 单层加法外锋（贴图本身带亮边，双 Pass 会被拉成白块）
        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(SPR_SLASH_GLOW));
        emitArcBand(glow, m, n, radius * 1.03F, thickness * 1.12F, start, arcSpan, segments,
                alpha * 0.72F, 0.58F, 0.30F, 1.0F, 0.02F, 0.20F);
        pose.popPose();
    }

    private static void emitArcBand(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                                    float radius, float thickness, float start, float span,
                                    int segments, float alpha, float r, float g, float b,
                                    float vMin, float vMax) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        for (int i = 0; i < segments; i++) {
            float t0 = i / (float) segments;
            float t1 = (i + 1) / (float) segments;
            float a0 = start + span * t0;
            float a1 = start + span * t1;
            // 弧带沿 Y 轴加一点起伏，避免完全平面
            float z0 = Mth.sin(t0 * Mth.PI) * radius * 0.22F;
            float z1 = Mth.sin(t1 * Mth.PI) * radius * 0.22F;
            float innerR = radius - thickness * 0.5F;
            float outerR = radius + thickness * 0.5F;

            float x0i = Mth.cos(a0) * innerR, z0i = 0.0F;
            float x0o = Mth.cos(a0) * outerR, z0o = 0.0F;
            float x1i = Mth.cos(a1) * innerR, z1i = 0.0F;
            float x1o = Mth.cos(a1) * outerR, z1o = 0.0F;
            float y0i = Mth.sin(a0) * innerR, y0o = Mth.sin(a0) * outerR;
            float y1i = Mth.sin(a1) * innerR, y1o = Mth.sin(a1) * outerR;

            vertex(consumer, m, n, x0i, y0i, z0, t0, vMin, r, g, b, a);
            vertex(consumer, m, n, x0o, y0o, z0, t0, vMax, r, g, b, a);
            vertex(consumer, m, n, x1o, y1o, z1, t1, vMax, r, g, b, a);
            vertex(consumer, m, n, x1i, y1i, z1, t1, vMin, r, g, b, a);
            // 背面：反向绕序，保证从任意角度都可见
            vertex(consumer, m, n, x1i, y1i, z1, t1, vMin, r, g, b, a);
            vertex(consumer, m, n, x1o, y1o, z1, t1, vMax, r, g, b, a);
            vertex(consumer, m, n, x0o, y0o, z0, t0, vMax, r, g, b, a);
            vertex(consumer, m, n, x0i, y0i, z0, t0, vMin, r, g, b, a);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                               float x, float y, float z, float u, float v,
                               float r, float g, float b, int a) {
        consumer.vertex(m, x, y, z)
                .color(r, g, b, a / 255.0F)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(n, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static void renderImpactRing(PoseStack pose, MultiBufferSource buffers, ExecutionEffect fx, float elapsed) {
        float radius;
        float alpha;
        float spinDeg = elapsed * 14.0F;

        if (elapsed < IMPACT_TICK) {
            // 0..5 tick：地面锁定环向中心略微收聚
            float u = smoothstep(elapsed / IMPACT_TICK);
            radius = Mth.lerp(u, fx.width * 1.65F, fx.width * 0.85F);
            alpha = 0.25F + 0.65F * u;
        } else if (elapsed <= 14.5F) {
            // 5..14.5 tick：斩中瞬间极速炸开并淡出
            float u = (elapsed - IMPACT_TICK) / 9.5F;
            radius = Mth.lerp(easeOutExpo(u), fx.width * 0.75F, fx.width * 3.1F);
            alpha = 1.0F - smoothstep(u);
        } else {
            return;
        }

        if (alpha <= 0.01F) return;

        pose.pushPose();
        pose.translate(0.0F, 0.06F, 0.0F); // 贴地略抬防 Z-fighting
        pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(spinDeg));

        drawSpriteQuad(pose, buffers, SPR_IMPACT_RING, radius, radius, 0.95F, 0.86F, 1.0F, alpha);
        pose.popPose();
    }

    private static void renderVoidRift(
            PoseStack pose,
            MultiBufferSource buffers,
            Camera camera,
            ExecutionEffect fx,
            float elapsed,
            float camDist
    ) {
        float u = Mth.clamp((elapsed - 4.8F) / (EXECUTION_DEATH_TICKS - 4.8F), 0.0F, 1.0F);
        float openWidth;
        float alpha;

        if (u < 0.18F) {
            // 瞬间撕裂张开
            float k = easeOutExpo(u / 0.18F);
            openWidth = 0.15F + 0.85F * k;
            alpha = k;
        } else if (u < 0.55F) {
            // 维持撕裂态并轻微脉动
            openWidth = 1.0F + 0.08F * Mth.sin(elapsed * 2.2F);
            alpha = 1.0F;
        } else {
            // 由宽收细闭合归零
            float k = smoothstep((u - 0.55F) / 0.45F);
            openWidth = Math.max(0.02F, 1.0F - k);
            alpha = 1.0F - k;
        }

        if (alpha <= 0.01F) return;

        float halfH = fx.height * 0.72F;
        halfH = Math.min(halfH, Math.max(0.30F, camDist * 0.80F));
        float halfW = halfH * 0.48F * openWidth;

        pose.pushPose();
        pose.translate(0.0F, fx.height * 0.56F, 0.0F);
        // Y 轴面向相机（垂直 Billboard），且带 12° 斩击斜角
        pose.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));
        pose.mulPose(Axis.ZP.rotationDegrees(-12.0F));

        drawSpriteQuad(pose, buffers, SPR_VOID_RIFT, halfW, halfH, 1.0F, 0.95F, 1.0F, alpha);
        pose.popPose();
    }

    /** 从图集取 sprite（走物品贴图管线，保证已加载），再按 sprite UV 画双面 quad。 */
    private static void drawSpriteQuad(PoseStack pose, MultiBufferSource buffers,
                                       ResourceLocation spriteName, float hw, float hh,
                                       float r, float g, float b, float a) {
        var sprite = Minecraft.getInstance()
                .getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)
                .apply(spriteName);
        // 兜底 + 诊断：精灵没进图集时直接不画，并打印一次日志
        if ("missingno".equals(sprite.contents().name().getPath())) {
            return;
        }
        VertexConsumer vc = net.minecraft.client.renderer.entity.ItemRenderer.getFoilBufferDirect(
                buffers, net.minecraft.client.renderer.Sheets.translucentItemSheet(), true, false);
        drawDoubleSidedQuad(pose, vc, hw, hh, r, g, b, a,
                sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }

    private static void drawDoubleSidedQuad(
            PoseStack pose,
            VertexConsumer vc,
            float hw,
            float hh,
            float r,
            float g,
            float b,
            float a,
            float u0,
            float v0,
            float u1,
            float v1
    ) {
        Matrix4f mat = pose.last().pose();
        Matrix3f norm = pose.last().normal();
        int ri = Mth.clamp((int) (r * 255.0F), 0, 255);
        int gi = Mth.clamp((int) (g * 255.0F), 0, 255);
        int bi = Mth.clamp((int) (b * 255.0F), 0, 255);
        int ai = Mth.clamp((int) (a * 255.0F), 0, 255);

        // 正面
        vc.vertex(mat, -hw, -hh, 0.0F).color(ri, gi, bi, ai).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat,  hw, -hh, 0.0F).color(ri, gi, bi, ai).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat,  hw,  hh, 0.0F).color(ri, gi, bi, ai).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -hw,  hh, 0.0F).color(ri, gi, bi, ai).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();

        // 背面（确保任意视角都可见，且不污染 GL 剔除状态）
        vc.vertex(mat, -hw,  hh, 0.0F).color(ri, gi, bi, ai).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat,  hw,  hh, 0.0F).color(ri, gi, bi, ai).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat,  hw, -hh, 0.0F).color(ri, gi, bi, ai).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, -hw, -hh, 0.0F).color(ri, gi, bi, ai).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
    }

    // ===================== 粒子 / 音效 / 工具 =====================

    private static void spawnLockParticles(ClientLevel level, ExecutionEffect fx) {
        for (int i = 0; i < 4; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double r = fx.width * 1.3;
            double px = fx.x + Math.cos(ang) * r;
            double py = fx.y + level.random.nextDouble() * fx.height;
            double pz = fx.z + Math.sin(ang) * r;
            level.addParticle(ParticleTypes.REVERSE_PORTAL, px, py, pz, (fx.x - px) * 0.14, 0.02, (fx.z - pz) * 0.14);
        }
    }

    private static void spawnImpactParticles(ClientLevel level, ExecutionEffect fx) {
        double cy = fx.y + fx.height * 0.55;
        for (int i = 0; i < 28; i++) {
            double ang = (i / 28.0) * Math.PI * 2.0 + level.random.nextDouble() * 0.2;
            double spd = 0.14 + level.random.nextDouble() * 0.22;
            double vx = Math.cos(ang) * spd;
            double vz = Math.sin(ang) * spd;
            double vy = (level.random.nextDouble() - 0.35) * 0.24;
            level.addParticle(ParticleTypes.REVERSE_PORTAL, fx.x, cy, fx.z, vx, vy, vz);
            if (i % 2 == 0) {
                level.addParticle(ParticleTypes.PORTAL, fx.x, cy, fx.z, vx * 1.4, vy * 1.2, vz * 1.4);
            }
        }
        level.addParticle(ParticleTypes.EXPLOSION, fx.x, cy, fx.z, 0.0, 0.0, 0.0);
    }

    private static void playImpactSound(ClientLevel level, ExecutionEffect fx) {
        double cy = fx.y + fx.height * 0.5;
        SoundEvent custom = ForgeRegistries.SOUND_EVENTS.getValue(VOID_EXPLOSION_SOUND);
        if (custom != null) {
            level.playLocalSound(fx.x, cy, fx.z, custom, SoundSource.PLAYERS, 1.0F, 0.85F, false);
        } else {
            level.playLocalSound(fx.x, cy, fx.z, SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 0.85F, 0.65F, false);
        }
        level.playLocalSound(fx.x, cy, fx.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 0.6F, false);
    }

    private static ItemStack getChargedScytheStack() {
        if (cachedChargedScythe.isEmpty()) {
            Item item = ForgeRegistries.ITEMS.getValue(VOID_SCYTHE_ID);
            if (item != null) {
                ItemStack stack = new ItemStack(item);
                // 挂满蓄 NBT（s3 近白紫发光态）
                stack.getOrCreateTag().putInt("GoetyArcanaCharge", 3);
                cachedChargedScythe = stack;
            }
        }
        return cachedChargedScythe;
    }

    private static float easeOutExpo(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -9.0 * x);
    }

    private static float smoothstep(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static final class ExecutionEffect {
        final int entityId;
        double x, y, z;
        final float width;
        final float height;
        final float slashYaw;
        int ageTicks = 0;
        boolean impactTriggered = false;

        ExecutionEffect(int entityId, double x, double y, double z, float width, float height, float slashYaw) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.slashYaw = slashYaw;
        }
    }
}
