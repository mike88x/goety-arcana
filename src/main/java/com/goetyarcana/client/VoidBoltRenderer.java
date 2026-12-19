package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.VoidBoltEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class VoidBoltRenderer extends ArrowRenderer<VoidBoltEntity> {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
            GoetyArcanaMod.MOD_ID, "textures/entity/projectiles/void_bolt.png");

    public VoidBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidBoltEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(VoidBoltEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        if (entity.isInGround()) {
            float t = entity.tickCount + partialTick;
            pose.translate(Mth.sin(t * 0.9F) * 0.02F, Mth.sin(t * 1.3F) * 0.015F, 0.0F);
        }
        super.render(entity, yaw, partialTick, pose, buffers, entity.isInGround() ? light : LightTexture.FULL_BRIGHT);
        if (!entity.isInGround()) {
            // Every in-flight bolt gets a small star core plus a short ghost trail behind its
            // actual motion, so the flight path reads clearly even at short range / high speed.
            Vec3 delta = entity.position().subtract(entity.xo, entity.yo, entity.zo);
            Vec3 dir = delta.lengthSqr() > 1.0E-5D ? delta.normalize() : Vec3.ZERO;
            float age = entity.tickCount + partialTick;
            boolean homing = entity.isHoming();
            int trail = homing ? 4 : 3;
            for (int i = trail; i >= 0; i--) {
                pose.pushPose();
                pose.translate(-dir.x * i * 0.34D, -dir.y * i * 0.34D, -dir.z * i * 0.34D);
                pose.mulPose(entityRenderDispatcher.cameraOrientation());
                float size = homing ? 0.17F - i * 0.022F : 0.115F - i * 0.018F;
                int alpha = i == 0 ? (homing ? 235 : 190)
                        : Math.max(30, (homing ? 150 : 115) - i * 32);
                VoidMissileRenderer.drawCore(pose, buffers, age * (homing ? 18 : 14),
                        Math.max(0.045F, size), alpha);
                pose.popPose();
            }
        }
        pose.popPose();
    }
}
