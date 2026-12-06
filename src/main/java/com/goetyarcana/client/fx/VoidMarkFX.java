package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚空印记的客户端演出（复用现有素材，不新增贴图）：
 *
 * <ul>
 *   <li>目标头顶一枚旋转的虚空符印，层数越高越大越亮；</li>
 *   <li>第 5 层起爆时，在目标脚下扩开一圈虚空冲击环。</li>
 * </ul>
 *
 * <p>怪物身上的 MobEffect 不同步到客户端，所以层数由服务端包 {@code VoidMarkSyncPacket} 下发。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VoidMarkFX {

    private static final ResourceLocation MARK_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/mob_effect/void_mark.png");
    private static final ResourceLocation RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_explosion_ring.png");
    private static final int BURST_TICKS = 16;
    /** 与服务端 MARK_CD_TICKS 对齐：起爆后 5 秒灰色冷却态。 */
    private static final int COOLDOWN_TICKS = 100;

    private static final Map<Integer, MarkState> MARKS = new ConcurrentHashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();

    private VoidMarkFX() {
    }

    public static void update(int entityId, int stacks) {
        com.goetyarcana.log.ArcanaLog.debug(com.goetyarcana.log.ArcanaLog.Cat.COMBAT,
                "void mark sync id=%d stacks=%d", entityId, stacks);
        if (stacks <= 0) {
            MARKS.remove(entityId);
        } else {
            MARKS.put(entityId, new MarkState(stacks, 220));
        }
    }

    public static void burst(int entityId) {
        com.goetyarcana.log.ArcanaLog.debug(com.goetyarcana.log.ArcanaLog.Cat.COMBAT,
                "void mark burst id=%d", entityId);
        MARKS.remove(entityId);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity != null) {
            BURSTS.add(new Burst(entity.getX(), entity.getY() + 0.1D, entity.getZ(), BURST_TICKS));
            // 起爆后进入灰色冷却态
            MARKS.put(entityId, new MarkState(0, COOLDOWN_TICKS));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MARKS.values().forEach(MarkState::tick);
        MARKS.entrySet().removeIf(e -> e.getValue().life <= 0);
        Iterator<Burst> it = BURSTS.iterator();
        while (it.hasNext()) {
            if (--it.next().life <= 0) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (MARKS.isEmpty() && BURSTS.isEmpty())) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        var cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick();

        for (Map.Entry<Integer, MarkState> entry : MARKS.entrySet()) {
            Entity entity = mc.level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                continue;
            }
            MarkState state = entry.getValue();
            float stacks = state.stacks;
            boolean cooldown = state.cooldown();
            float age = living.tickCount + partial;
            float bob = Mth.sin(age * 0.18F) * 0.06F;
            float scale = cooldown ? 0.55F : 0.55F + stacks * 0.12F;
            pose.pushPose();
            pose.translate(living.getX() - cam.x, living.getY() + living.getBbHeight() + 0.45D + bob - cam.y,
                    living.getZ() - cam.z);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.mulPose(Axis.ZP.rotationDegrees(age * (6.0F + stacks * 2.0F)));
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(MARK_TEX));
            if (cooldown) {
                drawQuadTinted(vc, pose.last().pose(), scale, 0.85F, 90, 88, 100, 150);
            } else {
                drawQuad(vc, pose.last().pose(), scale, 0.85F + 0.08F * stacks);
            }
            pose.popPose();
        }

        for (Burst burst : BURSTS) {
            float t = 1.0F - burst.life / (float) BURST_TICKS;
            float radius = 0.8F + t * 3.4F;
            float alpha = (1.0F - t) * 0.9F;
            pose.pushPose();
            pose.translate(burst.x - cam.x, burst.y - cam.y, burst.z - cam.z);
            // 贴地环：绕 X 轴躺平，别对着镜头立起来
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(RING_TEX));
            drawQuad(vc, pose.last().pose(), radius * 2.0F, radius * 2.0F);
            pose.popPose();
        }
        buffers.endBatch();
    }

    private static void drawQuadTinted(VertexConsumer consumer, Matrix4f m, float width, float height,
                                        int r, int g, int b, int a) {
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        consumer.vertex(m, -hw, -hh, 0.0F).color(r, g, b, a)
                .uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, hw, -hh, 0.0F).color(r, g, b, a)
                .uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, hw, hh, 0.0F).color(r, g, b, a)
                .uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, -hw, hh, 0.0F).color(r, g, b, a)
                .uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
    }

    private static void drawQuad(VertexConsumer consumer, Matrix4f m, float width, float height) {
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        consumer.vertex(m, -hw, -hh, 0.0F).color(200, 170, 255, 235)
                .uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, hw, -hh, 0.0F).color(200, 170, 255, 235)
                .uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, hw, hh, 0.0F).color(200, 170, 255, 235)
                .uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(m, -hw, hh, 0.0F).color(200, 170, 255, 235)
                .uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 0.0F, 1.0F).endVertex();
    }

    private static final class MarkState {
        final int stacks;
        int life;

        MarkState(int stacks, int life) {
            this.stacks = stacks;
            this.life = life;
        }

        boolean cooldown() {
            return this.stacks <= 0;
        }

        void tick() {
            this.life--;
        }
    }

    private static final class Burst {
        final double x;
        final double y;
        final double z;
        int life;

        Burst(double x, double y, double z, int life) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.life = life;
        }
    }
}
