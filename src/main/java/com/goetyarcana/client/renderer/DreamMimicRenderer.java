package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.DreamMimicModel;
import com.goetyarcana.entity.DreamMimicEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * 百相模仿者 V2 渲染器（零禁用 API / 零 Mixin）：拟态傀儡异常时静默回退「千面影偶」。
 */
public final class DreamMimicRenderer extends MobRenderer<DreamMimicEntity, DreamMimicModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_mimic.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_mimic_glow.png");
    private final Map<ResourceLocation, LivingEntity> puppetCache = new HashMap<>();
    private final Map<ResourceLocation, Integer> puppetLastTick = new HashMap<>();

    public DreamMimicRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DreamMimicModel(ctx.bakeLayer(DreamMimicModel.LAYER_LOCATION)), 0.55F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, DreamMimicEntity entity,
                               float limbSwing, float limbSwingAmount, float partialTick,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
                this.getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.92F);
            }
        });
    }

    @Override
    public void render(DreamMimicEntity entity, float entityYaw, float partialTick, PoseStack ps,
                       MultiBufferSource buf, int packedLight) {
        String idStr = entity.getDisguiseId();
        int st = entity.getShiftTicks();
        if (!idStr.isEmpty() && st < 15) {
            ResourceLocation rl = ResourceLocation.tryParse(idStr);
            if (rl != null) {
                ps.pushPose();
                if (st > 0) {
                    // 第二阶段：新伪装从旋涡中旋出舒展（pure PoseStack）
                    float t = Mth.clamp((15.0F - (st - partialTick)) / 14.0F, 0.0F, 1.0F);
                    float inv = 1.0F - t;
                    float ease = 1.0F - inv * inv * inv;
                    float scaleXZ = 0.32F + 0.68F * ease;
                    float scaleY = 1.38F - 0.38F * ease;
                    ps.scale(scaleXZ, scaleY, scaleXZ);
                    ps.mulPose(Axis.YP.rotationDegrees((1.0F - ease) * 300.0F));
                }
                boolean ok = tryRenderPuppet(rl, entity, entityYaw, partialTick, ps, buf, packedLight);
                ps.popPose();
                if (ok) return;
            }
        }
        ps.pushPose();
        if (st >= 15 && st <= 20) {
            // 爆发换壳前最后 5 tick 轻微蓄力缩放（收敛幅度避免红闪拉伸重影）
            float burst = Mth.clamp((20.0F - (st - partialTick)) / 5.0F, 0.0F, 1.0F);
            float scaleXZ = 1.0F - 0.14F * burst;
            float scaleY = 1.0F + 0.14F * burst;
            ps.scale(scaleXZ, scaleY, scaleXZ);
        }
        super.render(entity, entityYaw, partialTick, ps, buf, packedLight);
        ps.popPose();
    }

    private boolean tryRenderPuppet(ResourceLocation rl, DreamMimicEntity mimic, float yaw, float pt,
                                    PoseStack ps, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        try {
            LivingEntity puppet = puppetCache.computeIfAbsent(rl, k -> {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(k);
                if (type == null) return null;
                Entity e = type.create(mc.level);
                return e instanceof LivingEntity le ? le : null;
            });
            if (puppet == null) return false;
            puppet.tickCount = mimic.tickCount;
            puppet.setDeltaMovement(mimic.getDeltaMovement());
            puppet.setOnGround(mimic.onGround());
            puppet.setYRot(mimic.getYRot());
            puppet.yRotO = mimic.yRotO;
            puppet.yBodyRot = mimic.yBodyRot;
            puppet.yBodyRotO = mimic.yBodyRotO;
            puppet.yHeadRot = mimic.yHeadRot;
            puppet.yHeadRotO = mimic.yHeadRotO;
            puppet.setXRot(mimic.getXRot());
            puppet.xRotO = mimic.xRotO;
            puppet.hurtTime = mimic.hurtTime;
            puppet.deathTime = mimic.deathTime;
            puppet.attackAnim = mimic.attackAnim;
            puppet.oAttackAnim = mimic.oAttackAnim;
            puppet.swinging = mimic.swinging;
            puppet.swingTime = mimic.swingTime;
            if (puppet instanceof Mob pm) {
                pm.setAggressive(mimic.isAggressive());
            }
            Integer prevTick = puppetLastTick.get(rl);
            if (prevTick == null || prevTick != mimic.tickCount) {
                puppetLastTick.put(rl, mimic.tickCount);
                float spd = mimic.walkAnimation.speed();
                puppet.walkAnimation.update(spd > 0.01F ? spd : 0.0F, 1.0F);
            }
            EntityRenderDispatcher disp = mc.getEntityRenderDispatcher();
            ps.pushPose();
            disp.render(puppet, 0.0D, 0.0D, 0.0D, yaw, pt, ps, buf, light);
            ps.popPose();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(DreamMimicEntity entity) {
        return TEXTURE;
    }
}
