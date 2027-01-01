package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;

/**
 * V5.5e 二阶「万法权杖 · 归一」纯原生动态 3D 球形天体仪渲染器（零 Mixin · 零黑名单 API）。
 *
 * <p>表现逻辑（沉稳三环正交自转，施法加速聚光）：
 * 1. 平时巡航态：外层厚重古金 XY 环沉稳慢转（~8°/s），中层正交星蓝 YZ 经环反向自转（~-22°/s），
 *    内层 XZ 水平赤道环斜轴自转（~30°/s），放大三层星核柔和脉动（0.95..1.05×）；
 * 2. 施法 / 万法降临态：自动感知本地玩家吟唱、挥杖、冷却、万法降临或主动脉冲，平滑展开：
 *    三环同步加速（外 42°/s、中 -90°/s、内 120°/s），星核炽亮膨胀至 1.26×，杖首背后浮现克制的星蓝微神环；
 * 3. 展示框 / 掉落物保持克制优雅慢转。</p>
 */
public final class OmniforgeStaffItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation STAFF_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_staff_3d.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final float U = 1.0F / 16.0F;
    private static final float CX = 8.0F * U;
    private static final float CY = 25.4F * U;
    private static final float CZ = 8.0F * U;
    private static final float K45 = 0.70710678F;

    private static volatile OmniforgeStaffItemRenderer INSTANCE;
    private static volatile float castPulse = 0.0F;
    private static float expandState = 0.0F;
    private static float outerDeg = 0.0F;
    private static float midDeg = 0.0F;
    private static float innerDeg = 0.0F;
    private static float lastTimeSec = -1.0F;

    private OmniforgeStaffItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    public static OmniforgeStaffItemRenderer instance() {
        OmniforgeStaffItemRenderer r = INSTANCE;
        if (r == null) {
            Minecraft mc = Minecraft.getInstance();
            r = new OmniforgeStaffItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
            INSTANCE = r;
        }
        return r;
    }

    /** 供 OmniforgeStaff.initializeClient(c -> { if (tier == 1) c.accept(OmniforgeStaffItemRenderer.clientExtensions()); }) 挂接。 */
    public static IClientItemExtensions clientExtensions() {
        return new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return instance();
            }
        };
    }

    /** 供后端施法回包或 OmniforgeAdventFX 齐射时触发加速脉冲。 */
    public static void triggerCastPulse(float intensity) {
        castPulse = Math.max(castPulse, Mth.clamp(intensity, 0.0F, 1.0F));
    }

    private static boolean shouldExpand(ItemStack stack, ItemDisplayContext ctx) {
        if (ctx != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                && ctx != ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                && ctx != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && ctx != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return false;
        }
        if (castPulse > 0.05F) return true;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null) return false;
        if (p.isUsingItem() && ItemStack.isSameItem(p.getUseItem(), stack)) return true;
        if (p.swingTime > 0 && (ItemStack.isSameItem(p.getMainHandItem(), stack)
                || ItemStack.isSameItem(p.getOffhandItem(), stack))) return true;
        if (p.getCooldowns().isOnCooldown(stack.getItem())) return true;
        return OmniforgeAdventFX.isAdventActive(p.getId())
                && (ItemStack.isSameItem(p.getMainHandItem(), stack)
                || ItemStack.isSameItem(p.getOffhandItem(), stack));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps,
                             MultiBufferSource buf, int packedLight, int packedOverlay) {
        float timeSec = (System.nanoTime() % 1_000_000_000_000L) * 1.0e-9F;
        if (lastTimeSec < 0.0F) lastTimeSec = timeSec;
        float dt = Mth.clamp(timeSec - lastTimeSec, 0.0F, 0.05F);
        lastTimeSec = timeSec;

        boolean held = (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        boolean active = shouldExpand(stack, ctx);

        if (held) {
            float target = active ? 1.0F : 0.0F;
            float rate = active ? 4.0F : 1.8F;
            expandState = Mth.lerp(Mth.clamp(dt * rate, 0.0F, 1.0F), expandState, target);
            castPulse = Math.max(0.0F, castPulse - dt * 1.65F);
            outerDeg = (outerDeg + dt * (8.0F + 34.0F * expandState)) % 360.0F;
            midDeg = (midDeg - dt * (22.0F + 68.0F * expandState)) % 360.0F;
            innerDeg = (innerDeg + dt * (30.0F + 90.0F * expandState)) % 360.0F;
        }
        float exp = held ? expandState : 0.0F;
        float oDeg = held ? outerDeg : (timeSec * 8.0F) % 360.0F;
        float mDeg = held ? midDeg : (-timeSec * 20.0F) % 360.0F;
        float iDeg = held ? innerDeg : (timeSec * 28.0F) % 360.0F;

        float breath = (float) Math.sin(timeSec * 2.1F);
        float coreScale = (1.0F + 0.05F * breath) + 0.26F * exp;

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(STAFF_TEX));

        // 1. V5.5e 厚实 3D 底座（粗杖身 / 双凸缘金箍 / 棱台托座 / 双交错尾锤 / 四向厚实古金托爪）
        box(ps, vc, 7.32F, 0.5F, 7.32F, 8.68F, 19.8F, 8.68F, 0, 0, 4, 8, packedLight, 1, 1, 1, 1);
        box(ps, vc, 6.95F, 5.2F, 6.95F, 9.05F, 6.4F, 9.05F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 7.12F, 6.4F, 7.12F, 8.88F, 6.85F, 8.88F, 4, 4, 8, 8, packedLight, 1, 1, 1, 1);
        box(ps, vc, 6.95F, 14.5F, 6.95F, 9.05F, 15.7F, 9.05F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 7.12F, 14.05F, 7.12F, 8.88F, 14.5F, 8.88F, 4, 4, 8, 8, packedLight, 1, 1, 1, 1);
        box(ps, vc, 6.8F, 19.4F, 6.8F, 9.2F, 20.4F, 9.2F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 6.2F, 20.4F, 6.2F, 9.8F, 21.4F, 9.8F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.22F, -1.05F, 7.22F, 8.78F, 0.45F, 8.78F, 8.0F, -0.3F, 8.0F, 'z', 45.0F,
                4, 4, 8, 8, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.3F, -0.97F, 7.3F, 8.7F, 0.37F, 8.7F, 8.0F, -0.3F, 8.0F, 'x', 45.0F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        // 四向厚实古金托爪
        boxRot(ps, vc, 5.45F, 20.8F, 7.35F, 6.45F, 23.4F, 8.65F, 6.0F, 21.3F, 8.0F, 'z', 22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 9.55F, 20.8F, 7.35F, 10.55F, 23.4F, 8.65F, 10.0F, 21.3F, 8.0F, 'z', -22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.35F, 20.8F, 9.55F, 8.65F, 23.4F, 10.55F, 8.0F, 21.3F, 10.0F, 'x', 22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.35F, 20.8F, 5.45F, 8.65F, 23.4F, 6.45F, 8.0F, 21.3F, 6.0F, 'x', -22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        // 下轴星蓝导能丝
        box(ps, vc, 7.86F, 21.4F, 7.86F, 8.14F, 24.3F, 8.14F, 8, 4, 12, 8, FULL_BRIGHT,
                0.85F + 0.15F * exp, 0.94F + 0.06F * exp, 1.0F, 1.0F);

        // 2. 施法态杖首背后克制星蓝古金微神环（平时隐藏）
        if (exp > 0.05F) {
            VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
            float hHalf = 0.22F + 0.18F * exp;
            ps.pushPose();
            ps.translate(CX, CY, CZ - 0.055F);
            ps.mulPose(Axis.ZP.rotationDegrees(-mDeg * 1.4F));
            drawQuad(ps, vcHalo, hHalf, 0.56F, 0.88F, 1.0F, exp * 0.68F);
            ps.popPose();
        }

        // 3. 外层厚重古金 XY 八边形经环（带 5 处冠钉，沉稳慢转）
        float floatY = (float) Math.sin(timeSec * 1.8F) * 0.10F;
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.mulPose(Axis.YP.rotationDegrees(oDeg));
        ps.translate(-CX, -CY, -CZ);
        drawRingXY(ps, vc, 25.4F, 3.85F, 3.36F, 0.66F, 0.96F, packedLight);
        box(ps, vc, 7.62F, 29.45F, 7.62F, 8.38F, 30.65F, 8.38F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 3.05F, 25.06F, 7.64F, 3.95F, 25.74F, 8.36F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 12.05F, 25.06F, 7.64F, 12.95F, 25.74F, 8.36F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 7.68F, 25.08F, 11.3F, 8.32F, 25.72F, 12.1F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        box(ps, vc, 7.68F, 25.08F, 3.9F, 8.32F, 25.72F, 4.7F, 4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        ps.popPose();

        // 4. 中层正交跨 Z 轴星蓝 YZ 经环（反向立体自转 + 轻柔倾角）
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.mulPose(Axis.YP.rotationDegrees(mDeg));
        ps.mulPose(Axis.XP.rotationDegrees((float) Math.sin(timeSec * 1.1F) * 14.0F));
        ps.translate(-CX, -CY, -CZ);
        drawRingYZ(ps, vc, 25.4F, 3.05F, 2.66F, 0.52F, 0.70F, FULL_BRIGHT,
                0.86F + 0.14F * exp, 0.94F + 0.06F * exp, 1.0F);
        ps.popPose();

        // 5. 内层 XZ 水平赤道星蓝内环（斜轴高速自转）
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.mulPose(Axis.ZP.rotationDegrees(18.0F + (float) Math.cos(timeSec * 1.3F) * 10.0F));
        ps.mulPose(Axis.YP.rotationDegrees(iDeg));
        ps.translate(-CX, -CY, -CZ);
        drawRingXZ(ps, vc, 25.4F, 2.35F, 2.06F, 0.44F, 0.54F, FULL_BRIGHT,
                0.88F + 0.12F * exp, 0.96F + 0.04F * exp, 1.0F);
        ps.popPose();

        // 6. 中央放大三层交错八面体星核（柔和呼吸脉动 + 施法膨胀至 1.26×）
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.scale(coreScale, coreScale, coreScale);
        ps.mulPose(Axis.YP.rotationDegrees(timeSec * (28.0F + 100.0F * exp)));
        ps.mulPose(Axis.ZP.rotationDegrees(timeSec * (18.0F + 70.0F * exp)));
        ps.translate(-CX, -CY, -CZ);
        float cHalf = 1.05F;
        boxRot(ps, vc, 8.0F - cHalf, 25.4F - cHalf, 8.0F - cHalf, 8.0F + cHalf, 25.4F + cHalf, 8.0F + cHalf,
                8.0F, 25.4F, 8.0F, 'y', 45.0F, 12, 0, 16, 4, FULL_BRIGHT, 1.0F, 1.0F, 1.0F, 1.0F);
        float c2 = cHalf * 0.93F;
        boxRot(ps, vc, 8.0F - c2, 25.4F - c2, 8.0F - c2, 8.0F + c2, 25.4F + c2, 8.0F + c2,
                8.0F, 25.4F, 8.0F, 'z', 45.0F, 12, 0, 16, 4, FULL_BRIGHT, 0.92F, 0.97F, 1.0F, 1.0F);
        float c3 = cHalf * 0.86F;
        boxRot(ps, vc, 8.0F - c3, 25.4F - c3, 8.0F - c3, 8.0F + c3, 25.4F + c3, 8.0F + c3,
                8.0F, 25.4F, 8.0F, 'x', 45.0F, 12, 0, 16, 4, FULL_BRIGHT, 0.96F, 0.98F, 1.0F, 1.0F);
        ps.popPose();
    }

    private static void drawRingXY(PoseStack ps, VertexConsumer vc, float cy, float r, float segLen, float w, float d, int light) {
        float hl = segLen * 0.5F, hw = w * 0.5F, hd = d * 0.5F;
        box(ps, vc, 8 - hl, cy - r - hw, 8 - hd, 8 + hl, cy - r + hw, 8 + hd, 8, 0, 12, 4, light, 1, 1, 1, 1);
        box(ps, vc, 8 - hl, cy + r - hw, 8 - hd, 8 + hl, cy + r + hw, 8 + hd, 8, 0, 12, 4, light, 1, 1, 1, 1);
        box(ps, vc, 8 - r - hw, cy - hl, 8 - hd, 8 - r + hw, cy + hl, 8 + hd, 8, 0, 12, 4, light, 1, 1, 1, 1);
        box(ps, vc, 8 + r - hw, cy - hl, 8 - hd, 8 + r + hw, cy + hl, 8 + hd, 8, 0, 12, 4, light, 1, 1, 1, 1);
        float rk = r * K45;
        boxRot(ps, vc, 8 - rk - hl, cy - rk - hw, 8 - hd, 8 - rk + hl, cy - rk + hw, 8 + hd, 8 - rk, cy - rk, 8, 'z', -45.0F, 8, 0, 12, 4, light, 1, 1, 1, 1);
        boxRot(ps, vc, 8 - rk - hl, cy + rk - hw, 8 - hd, 8 - rk + hl, cy + rk + hw, 8 + hd, 8 - rk, cy + rk, 8, 'z', 45.0F, 8, 0, 12, 4, light, 1, 1, 1, 1);
        boxRot(ps, vc, 8 + rk - hl, cy + rk - hw, 8 - hd, 8 + rk + hl, cy + rk + hw, 8 + hd, 8 + rk, cy + rk, 8, 'z', -45.0F, 8, 0, 12, 4, light, 1, 1, 1, 1);
        boxRot(ps, vc, 8 + rk - hl, cy - rk - hw, 8 - hd, 8 + rk + hl, cy - rk + hw, 8 + hd, 8 + rk, cy - rk, 8, 'z', 45.0F, 8, 0, 12, 4, light, 1, 1, 1, 1);
    }

    private static void drawRingYZ(PoseStack ps, VertexConsumer vc, float cy, float r, float segLen, float w, float d, int light, float cr, float cg, float cb) {
        float hl = segLen * 0.5F, hw = w * 0.5F, hd = d * 0.5F;
        box(ps, vc, 8 - hd, cy - r - hw, 8 - hl, 8 + hd, cy - r + hw, 8 + hl, 12, 4, 16, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 - hd, cy + r - hw, 8 - hl, 8 + hd, cy + r + hw, 8 + hl, 12, 4, 16, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 - hd, cy - hl, 8 + r - hw, 8 + hd, cy + hl, 8 + r + hw, 12, 4, 16, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 - hd, cy - hl, 8 - r - hw, 8 + hd, cy + hl, 8 - r + hw, 12, 4, 16, 8, light, cr, cg, cb, 1);
        float rk = r * K45;
        boxRot(ps, vc, 8 - hd, cy - rk - hw, 8 + rk - hl, 8 + hd, cy - rk + hw, 8 + rk + hl, 8, cy - rk, 8 + rk, 'x', 45.0F, 12, 4, 16, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 - hd, cy + rk - hw, 8 + rk - hl, 8 + hd, cy + rk + hw, 8 + rk + hl, 8, cy + rk, 8 + rk, 'x', -45.0F, 12, 4, 16, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 - hd, cy + rk - hw, 8 - rk - hl, 8 + hd, cy + rk + hw, 8 - rk + hl, 8, cy + rk, 8 - rk, 'x', 45.0F, 12, 4, 16, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 - hd, cy - rk - hw, 8 - rk - hl, 8 + hd, cy - rk + hw, 8 - rk + hl, 8, cy - rk, 8 - rk, 'x', -45.0F, 12, 4, 16, 8, light, cr, cg, cb, 1);
    }

    private static void drawRingXZ(PoseStack ps, VertexConsumer vc, float cy, float r, float segLen, float w, float h, int light, float cr, float cg, float cb) {
        float hl = segLen * 0.5F, hw = w * 0.5F, hh = h * 0.5F;
        box(ps, vc, 8 - hl, cy - hh, 8 + r - hw, 8 + hl, cy + hh, 8 + r + hw, 8, 4, 12, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 - hl, cy - hh, 8 - r - hw, 8 + hl, cy + hh, 8 - r + hw, 8, 4, 12, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 - r - hw, cy - hh, 8 - hl, 8 - r + hw, cy + hh, 8 + hl, 8, 4, 12, 8, light, cr, cg, cb, 1);
        box(ps, vc, 8 + r - hw, cy - hh, 8 - hl, 8 + r + hw, cy + hh, 8 + hl, 8, 4, 12, 8, light, cr, cg, cb, 1);
        float rk = r * K45;
        boxRot(ps, vc, 8 + rk - hl, cy - hh, 8 + rk - hw, 8 + rk + hl, cy + hh, 8 + rk + hw, 8 + rk, cy, 8 + rk, 'y', 45.0F, 8, 4, 12, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 - rk - hl, cy - hh, 8 + rk - hw, 8 - rk + hl, cy + hh, 8 + rk + hw, 8 - rk, cy, 8 + rk, 'y', -45.0F, 8, 4, 12, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 + rk - hl, cy - hh, 8 - rk - hw, 8 + rk + hl, cy + hh, 8 - rk + hw, 8 + rk, cy, 8 - rk, 'y', -45.0F, 8, 4, 12, 8, light, cr, cg, cb, 1);
        boxRot(ps, vc, 8 - rk - hl, cy - hh, 8 - rk - hw, 8 - rk + hl, cy + hh, 8 - rk + hw, 8 - rk, cy, 8 - rk, 'y', 45.0F, 8, 4, 12, 8, light, cr, cg, cb, 1);
    }

    private static void boxRot(PoseStack ps, VertexConsumer vc,
                               float x0, float y0, float z0, float x1, float y1, float z1,
                               float ox, float oy, float oz, char axis, float deg,
                               float u0, float v0, float u1, float v1,
                               int light, float r, float g, float b, float a) {
        ps.pushPose();
        ps.translate(ox * U, oy * U, oz * U);
        if (axis == 'x') ps.mulPose(Axis.XP.rotationDegrees(deg));
        else if (axis == 'y') ps.mulPose(Axis.YP.rotationDegrees(deg));
        else ps.mulPose(Axis.ZP.rotationDegrees(deg));
        ps.translate(-ox * U, -oy * U, -oz * U);
        box(ps, vc, x0, y0, z0, x1, y1, z1, u0, v0, u1, v1, light, r, g, b, a);
        ps.popPose();
    }

    private static void box(PoseStack ps, VertexConsumer vc,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            float u0, float v0, float u1, float v1,
                            int light, float r, float g, float b, float a) {
        float ax = x0 * U, ay = y0 * U, az = z0 * U;
        float bx = x1 * U, by = y1 * U, bz = z1 * U;
        float su0 = u0 * U, sv0 = v0 * U, su1 = u1 * U, sv1 = v1 * U;
        Matrix4f m = ps.last().pose();
        putFace(m, vc, ax, ay, bz, bx, ay, bz, bx, by, bz, ax, by, bz,
                su0, sv1, su1, sv0, r * 0.94F, g * 0.94F, b * 0.94F, a, light, 0, 0, 1);
        putFace(m, vc, bx, ay, az, ax, ay, az, ax, by, az, bx, by, az,
                su0, sv1, su1, sv0, r * 0.76F, g * 0.76F, b * 0.76F, a, light, 0, 0, -1);
        putFace(m, vc, ax, ay, az, ax, ay, bz, ax, by, bz, ax, by, az,
                su0, sv1, su1, sv0, r * 0.84F, g * 0.84F, b * 0.84F, a, light, -1, 0, 0);
        putFace(m, vc, bx, ay, bz, bx, ay, az, bx, by, az, bx, by, bz,
                su0, sv1, su1, sv0, r * 0.84F, g * 0.84F, b * 0.84F, a, light, 1, 0, 0);
        putFace(m, vc, ax, by, bz, bx, by, bz, bx, by, az, ax, by, az,
                su0, sv1, su1, sv0, r, g, b, a, light, 0, 1, 0);
        putFace(m, vc, ax, ay, az, bx, ay, az, bx, ay, bz, ax, ay, bz,
                su0, sv1, su1, sv0, r * 0.66F, g * 0.66F, b * 0.66F, a, light, 0, -1, 0);
    }

    private static void putFace(Matrix4f m, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, float x3, float y3, float z3,
                                float u0, float v0, float u1, float v1,
                                float r, float g, float b, float a, int light,
                                float nx, float ny, float nz) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
    }

    private static void drawQuad(PoseStack ps, VertexConsumer vc, float half,
                                 float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -half, -half, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, -half, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, half, 0.0F).color(r, g, b, a).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -half, half, 0.0F).color(r, g, b, a).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
