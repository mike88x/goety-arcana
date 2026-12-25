package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.DreamMimicModel;
import com.goetyarcana.entity.DreamMimicEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * 百相模仿者渲染器：优先委托缓存的轻量化拟态傀儡渲染，任何异常静默回退到「无相镜核」。
 * （严格纯原生：零 RenderType.eyes / 零 ADDITIVE_TRANSPARENCY / 零 disableBlend / 零 Mixin）
 */
public final class DreamMimicRenderer extends MobRenderer<DreamMimicEntity, DreamMimicModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_mimic.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_mimic_glow.png");

    private final Map<ResourceLocation, LivingEntity> puppetCache = new HashMap<>();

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
        if (!idStr.isEmpty() && entity.getShiftTicks() < 12) {
            ResourceLocation rl = ResourceLocation.tryParse(idStr);
            if (rl != null && tryRenderPuppet(rl, entity, entityYaw, partialTick, ps, buf, packedLight)) {
                return;
            }
        }
        super.render(entity, entityYaw, partialTick, ps, buf, packedLight);
    }

    private boolean tryRenderPuppet(ResourceLocation rl, DreamMimicEntity mimic, float yaw, float pt,
                                    PoseStack ps, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        if (rl.equals(ForgeRegistries.ENTITY_TYPES.getKey(mimic.getType()))) return false;
        puppetCache.values().removeIf(e -> e.level() != mc.level);
        try {
            LivingEntity puppet = puppetCache.computeIfAbsent(rl, k -> {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(k);
                if (type == null) return null;
                Entity e = type.create(mc.level);
                return e instanceof LivingEntity le ? le : null;
            });
            if (puppet == null) return false;
            puppet.setPos(mimic.position());
            puppet.tickCount = mimic.tickCount;
            puppet.yBodyRot = mimic.yBodyRot;
            puppet.yBodyRotO = mimic.yBodyRotO;
            puppet.yHeadRot = mimic.yHeadRot;
            puppet.yHeadRotO = mimic.yHeadRotO;
            puppet.setXRot(mimic.getXRot());
            puppet.xRotO = mimic.xRotO;
            puppet.hurtTime = mimic.hurtTime;
            EntityRenderDispatcher disp = mc.getEntityRenderDispatcher();
            ps.pushPose();
            try {
                disp.getRenderer(puppet).render(puppet, yaw, pt, ps, buf, light);
            } finally {
                ps.popPose();
            }
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(DreamMimicEntity entity) {
        return TEXTURE;
    }
}
