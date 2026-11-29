package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 虚空镰刀的“刀光拖尾”：
 *
 * <ul>
 *   <li>平A 回旋斩：在玩家身周画一道随旋转扫过的月牙弧光；</li>
 *   <li>蓄力松手前劈：从斜上方向前下方画一道短弧光。</li>
 * </ul>
 *
 * <p>贴图走物品图集（{@code item/fx_slash_big}），与处决特效同一套管线，保证一定被加载。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScytheSlashRender {

    private static final ResourceLocation SPR_SLASH = new ResourceLocation(GoetyArcanaMod.MOD_ID, "item/fx_slash_big");

    private ScytheSlashRender() {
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

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick();
        boolean any = false;

        for (Player player : level.players()) {
            ScytheAnimationState.PlayerAnimData data = ScytheAnimationState.get(player);
            if (data.spinning) {
                any |= drawSpinArc(poseStack, buffers, camPos, player, data, partialTick);
            }
            if (data.releasing) {
                any |= drawReleaseArc(poseStack, buffers, camPos, player, data, partialTick);
            }
        }

        if (any) {
            buffers.endBatch();
        }
    }

    /** 平A：弧光绕玩家扫一圈，跟随当前旋转角。 */
    private static boolean drawSpinArc(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                       Player player, ScytheAnimationState.PlayerAnimData data, float partialTick) {
        float t = data.getSpinProgress(partialTick);
        if (t <= 0.02F || t >= 0.98F) {
            return false;
        }
        // 亮度：起手渐入、收势渐出，中段最亮
        float alpha = Mth.sin(t * Mth.PI);
        if (alpha <= 0.02F) {
            return false;
        }

        float dir = data.comboDir;
        float yaw = 360.0F * easeInOut(t) * dir;
        float radius = 1.15F + 0.55F * Mth.sin(t * Mth.PI);
        float halfSize = radius * 1.15F;
        float y = player.getBbHeight() * 0.62F;

        poseStack.pushPose();
        poseStack.translate(player.getX() - camPos.x, player.getY() - camPos.y + y, player.getZ() - camPos.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        // 略微倾斜，避免完全水平时像一块地面贴片
        poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F * dir));
        poseStack.mulPose(Axis.XP.rotationDegrees(-72.0F));
        drawArcQuad(poseStack, buffers, halfSize, halfSize * 0.75F, 0.95F, 0.80F, 1.0F, alpha * 0.85F);
        poseStack.popPose();
        return true;
    }

    /** 松手前劈：一道更短更亮的竖斜弧光。 */
    private static boolean drawReleaseArc(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                          Player player, ScytheAnimationState.PlayerAnimData data, float partialTick) {
        float t = data.getReleaseProgress(partialTick);
        if (t <= 0.02F || t >= 0.98F) {
            return false;
        }
        float alpha = Mth.sin(t * Mth.PI);
        if (alpha <= 0.02F) {
            return false;
        }

        float progress = Math.min(1.0F, t / 0.55F);
        float y = player.getBbHeight() * 0.85F;
        float reach = 1.0F + 0.9F * progress;

        poseStack.pushPose();
        poseStack.translate(player.getX() - camPos.x, player.getY() - camPos.y + y, player.getZ() - camPos.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-player.getYRot()));
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-55.0F + 70.0F * progress));
        drawArcQuad(poseStack, buffers, reach, reach * 0.55F, 1.0F, 0.92F, 1.0F, alpha);
        poseStack.popPose();
        return true;
    }

    private static float easeInOut(float t) {
        return t < 0.5F ? 2.0F * t * t : 1.0F - 2.0F * (1.0F - t) * (1.0F - t);
    }

    private static void drawArcQuad(PoseStack pose, MultiBufferSource buffers,
                                    float hw, float hh,
                                    float r, float g, float b, float a) {
        var sprite = Minecraft.getInstance()
                .getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)
                .apply(SPR_SLASH);
        if ("missingno".equals(sprite.contents().name().getPath())) {
            return;
        }
        VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buffers, Sheets.translucentItemSheet(), true, false);
        var mat = pose.last().pose();
        var norm = pose.last().normal();
        int ri = (int) (Mth.clamp(r, 0.0F, 1.0F) * 255);
        int gi = (int) (Mth.clamp(g, 0.0F, 1.0F) * 255);
        int bi = (int) (Mth.clamp(b, 0.0F, 1.0F) * 255);
        int ai = (int) (Mth.clamp(a, 0.0F, 1.0F) * 255);
        float u0 = sprite.getU0(), v0 = sprite.getV0(), u1 = sprite.getU1(), v1 = sprite.getV1();

        vc.vertex(mat, -hw, -hh, 0).color(ri, gi, bi, ai).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, 0, 0, 1).endVertex();
        vc.vertex(mat, hw, -hh, 0).color(ri, gi, bi, ai).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, 0, 0, 1).endVertex();
        vc.vertex(mat, hw, hh, 0).color(ri, gi, bi, ai).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, 0, 0, 1).endVertex();
        vc.vertex(mat, -hw, hh, 0).color(ri, gi, bi, ai).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, 0, 0, 1).endVertex();
    }
}
