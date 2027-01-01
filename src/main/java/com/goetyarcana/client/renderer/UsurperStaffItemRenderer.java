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
 * V5.5d 三阶「万法权杖 · 僭天」纯原生动态 3D 物品渲染器（零 Mixin · 零黑名单 API）。
 *
 * <p>表现逻辑（平时克制，施法爆发）：
 * 1. 平时巡航态：三组破碎外环绕杖首缓慢立体公转（~18°/s），双层猩红核心柔和脉动
 *    （0.94..1.08×，约 2.8s 周期），尾端断链微摆，不弹出多余特效；
 * 2. 施法 / 万法降临展开态：自动感知本地玩家吟唱、挥杖、冷却、万法降临或主动脉冲，
 *    平滑展开至 1.0（快展 ~0.25s，慢收 ~0.60s）：外环加速公转并大幅径向外扩、拘束光丝
 *    同步拉长增亮、猩红核心炽亮膨胀至 1.38×、杖首背后弹出双层反向旋转微型绯红神环；
 * 3. 展示框 / 掉落物 / 非持握视角保持克制慢转，避免干扰场景。</p>
 */
public final class UsurperStaffItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation STAFF_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/usurper_staff_3d.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 像素单位 (1/16 block) 杖首中心
    private static final float U = 1.0F / 16.0F;
    private static final float CX = 8.0F * U;
    private static final float CY = 25.4F * U;
    private static final float CZ = 8.0F * U;
    private static final float K45 = 0.70710678F;

    private static volatile UsurperStaffItemRenderer INSTANCE;
    private static volatile float castPulse = 0.0F;
    private static float expandState = 0.0F;
    private static float orbitDeg = 0.0F;
    private static float lastTimeSec = -1.0F;

    private UsurperStaffItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    public static UsurperStaffItemRenderer instance() {
        UsurperStaffItemRenderer r = INSTANCE;
        if (r == null) {
            Minecraft mc = Minecraft.getInstance();
            r = new UsurperStaffItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
            INSTANCE = r;
        }
        return r;
    }

    /** 供 UsurperStaffItem.initializeClient(consumer -> consumer.accept(UsurperStaffItemRenderer.clientExtensions())) 一行挂接。 */
    public static IClientItemExtensions clientExtensions() {
        return new com.Polarice3.Goety.common.items.magic.DarkWand.DarkWandClient() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return instance();
            }
        };
    }

    /** 供后端施法包或 OmniforgeAdventFX 齐射时主动触发展开脉冲。 */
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
            float rate = active ? 4.2F : 1.7F; // 快展 ~0.25s，慢收 ~0.60s
            expandState = Mth.lerp(Mth.clamp(dt * rate, 0.0F, 1.0F), expandState, target);
            castPulse = Math.max(0.0F, castPulse - dt * 1.65F);
            orbitDeg = (orbitDeg + dt * (18.0F + 87.0F * expandState)) % 360.0F;
        }
        float exp = held ? expandState : 0.0F;
        float orb = held ? orbitDeg : (timeSec * 16.0F) % 360.0F;

        // 周期性核心呼吸脉动（~2.8s 周期）
        float breath = (float) Math.sin(timeSec * 2.25F);
        float coreScale = (1.0F + 0.07F * breath) + 0.36F * exp;
        float veinGlow = 0.85F + 0.15F * breath + 0.25F * exp;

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
        boxRot(ps, vc, 5.45F, 20.8F, 7.35F, 6.45F, 23.4F, 8.65F, 6.0F, 21.3F, 8.0F, 'z', 22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 9.55F, 20.8F, 7.35F, 10.55F, 23.4F, 8.65F, 10.0F, 21.3F, 8.0F, 'z', -22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.35F, 20.8F, 9.55F, 8.65F, 23.4F, 10.55F, 8.0F, 21.3F, 10.0F, 'x', 22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.35F, 20.8F, 5.45F, 8.65F, 23.4F, 6.45F, 8.0F, 21.3F, 6.0F, 'x', -22.5F,
                4, 0, 8, 4, packedLight, 1, 1, 1, 1);

        // 杖身 4 面立体绯红晶棱（自发光微脉动）
        float vg = 0.78F + 0.22F * exp;
        float vb = 0.80F + 0.20F * exp;
        float vr = Math.min(1.0F, veinGlow);
        box(ps, vc, 7.14F, 9.0F, 7.80F, 7.34F, 12.6F, 8.20F, 8, 4, 12, 8, FULL_BRIGHT, vr, vg, vb, 1.0F);
        box(ps, vc, 8.66F, 11.2F, 7.80F, 8.86F, 14.2F, 8.20F, 8, 4, 12, 8, FULL_BRIGHT, vr, vg, vb, 1.0F);
        box(ps, vc, 7.80F, 8.6F, 8.66F, 8.20F, 11.8F, 8.86F, 8, 4, 12, 8, FULL_BRIGHT, vr, vg, vb, 1.0F);
        box(ps, vc, 7.80F, 10.6F, 7.14F, 8.20F, 13.8F, 7.34F, 8, 4, 12, 8, FULL_BRIGHT, vr, vg, vb, 1.0F);

        // 2. 尾端 3 节加厚破碎律法锁链（轻摆，展开时振幅加大）
        float sway = (float) Math.sin(timeSec * 2.4F) * (4.0F + 8.0F * exp);
        ps.pushPose();
        ps.translate(8.0F * U, -0.8F * U, 8.0F * U);
        ps.mulPose(Axis.ZP.rotationDegrees(sway));
        ps.translate(-8.0F * U, 0.8F * U, -8.0F * U);
        box(ps, vc, 7.42F, -2.7F, 7.62F, 8.58F, -1.0F, 8.38F, 12, 4, 16, 8, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.62F, -4.5F, 7.42F, 8.38F, -2.8F, 8.58F, 8.0F, -3.65F, 8.0F, 'z', 22.5F,
                12, 4, 16, 8, packedLight, 1, 1, 1, 1);
        boxRot(ps, vc, 7.42F, -6.2F, 7.62F, 8.58F, -4.5F, 8.38F, 8.0F, -5.35F, 8.0F, 'z', -22.5F,
                12, 4, 16, 8, packedLight, 1, 1, 1, 1);
        ps.popPose();

        // 3. 杖冠至核心固定下轴导能丝
        box(ps, vc, 7.86F, 21.4F, 7.86F, 8.14F, 24.3F, 8.14F, 8, 4, 12, 8, FULL_BRIGHT,
                1.0F, 0.88F + 0.12F * exp, 0.88F + 0.12F * exp, 1.0F);

        // 4. 展开态杖首背后双层反向旋转微型绯红神环投影（平时完全隐藏保持克制）
        if (exp > 0.05F) {
            VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
            float hHalf = (0.20F + 0.25F * exp);
            ps.pushPose();
            ps.translate(CX, CY, CZ - 0.05F);
            ps.mulPose(Axis.ZP.rotationDegrees(-orb * 2.1F));
            drawQuad(ps, vcHalo, hHalf, 1.0F, 0.36F, 0.50F, exp * 0.78F);
            ps.popPose();
            ps.pushPose();
            ps.translate(CX, CY, CZ - 0.07F);
            ps.mulPose(Axis.ZP.rotationDegrees(orb * 2.8F));
            drawQuad(ps, vcHalo, hHalf * 0.72F, 1.0F, 0.80F, 0.48F, exp * 0.65F);
            vc = buf.getBuffer(RenderType.entityTranslucent(STAFF_TEX));
            ps.popPose();
        }

        // 5. 三组 X/Y/Z 三维错层加厚破碎外环 + 同步拘束光丝（绕三维斜轴立体公转）
        float floatY = (float) Math.sin(timeSec * 1.9F) * (0.18F + 0.16F * exp);
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.mulPose(Axis.YP.rotationDegrees(orb));
        ps.mulPose(Axis.XP.rotationDegrees(10.0F + (float) Math.sin(timeSec * 1.1F) * 6.0F));
        ps.mulPose(Axis.ZP.rotationDegrees((float) Math.cos(timeSec * 0.9F) * 6.0F));
        ps.translate(-CX, -CY, -CZ);

        drawArcGroup(ps, vc, -0.46F - 1.26F * exp, 0.04F + 0.16F * exp, 0.45F + 0.55F * exp, -10.0F * exp,
                new String[]{"SW", "W"}, exp, packedLight);
        drawArcGroup(ps, vc, 0.24F + 0.68F * exp, 0.46F + 1.24F * exp, -0.45F - 0.55F * exp, 10.0F * exp,
                new String[]{"N", "NE"}, exp, packedLight);
        drawArcGroup(ps, vc, 0.46F + 1.26F * exp, -0.10F - 0.28F * exp, 0.38F + 0.50F * exp, -10.0F * exp,
                new String[]{"SE", "E"}, exp, packedLight);

        // 三道拘束光丝精准咬合各自三维错层残弧（同源 dx/dy/dz）
        float lk1 = 2.95F + 1.26F * exp;
        box(ps, vc, 7.05F - lk1, 25.32F + 0.16F * exp, 8.32F + 0.55F * exp, 7.05F, 25.56F + 0.16F * exp, 8.56F + 0.55F * exp,
                8, 4, 12, 8, FULL_BRIGHT, 1.0F, 0.72F + 0.28F * exp, 0.76F + 0.24F * exp, 0.92F);
        boxRot(ps, vc, 8.35F, 27.32F + 0.55F * exp, 7.43F - 0.55F * exp, 11.45F + 1.18F * exp, 27.56F + 0.55F * exp, 7.67F - 0.55F * exp,
                9.9F, 27.44F + 0.55F * exp, 7.55F - 0.55F * exp, 'z', 45.0F,
                8, 4, 12, 8, FULL_BRIGHT, 1.0F, 0.72F + 0.28F * exp, 0.76F + 0.24F * exp, 0.92F);
        boxRot(ps, vc, 8.25F, 23.80F - 0.18F * exp, 8.26F + 0.50F * exp, 11.45F + 1.18F * exp, 24.04F - 0.18F * exp, 8.50F + 0.50F * exp,
                9.85F, 23.92F - 0.18F * exp, 8.38F + 0.50F * exp, 'z', -45.0F,
                8, 4, 12, 8, FULL_BRIGHT, 1.0F, 0.72F + 0.28F * exp, 0.76F + 0.24F * exp, 0.92F);
        ps.popPose();

        // 6. 2 组正交跨 Z 轴破碎猩红内残弧（YZ 平面，反向立体公转并随展开外扩）
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.mulPose(Axis.YP.rotationDegrees(-orb * 1.45F));
        ps.mulPose(Axis.XP.rotationDegrees(-12.0F - 10.0F * exp));
        ps.translate(-CX, -CY, -CZ);
        drawArcGroupYZ(ps, vc, 0.26F + 0.65F * exp, 0.36F + 0.78F * exp, new String[]{"F", "NF"}, exp);
        drawArcGroupYZ(ps, vc, -0.24F - 0.65F * exp, -0.36F - 0.78F * exp, new String[]{"B", "SB"}, exp);
        ps.popPose();

        // 7. 两枚前后错位断口微晶碎屑（反向公转 + 随展开外扩）
        ps.pushPose();
        ps.translate(CX, CY, CZ);
        ps.mulPose(Axis.YP.rotationDegrees(-orb * 1.35F));
        ps.translate(-CX, -CY, -CZ);
        float sh = 0.85F * exp;
        boxRot(ps, vc, 4.35F - sh, 28.45F + sh, 9.15F, 5.05F - sh, 29.15F + sh, 9.85F,
                4.7F - sh, 28.8F + sh, 9.5F, 'z', 45.0F, 12, 0, 16, 4, FULL_BRIGHT, 1, 1, 1, 1);
        boxRot(ps, vc, 11.55F + sh, 27.25F + sh * 0.5F, 6.25F, 12.2F + sh, 27.9F + sh * 0.5F, 6.9F,
                11.88F + sh, 27.58F + sh * 0.5F, 6.58F, 'z', 45.0F, 12, 0, 16, 4, FULL_BRIGHT, 1, 1, 1, 1);
        ps.popPose();

        // 8. 中央放大三层交错八面体猩红核心（周期脉动 + 展开炽亮膨胀至 1.38×）
        ps.pushPose();
        ps.translate(CX, CY + floatY * U, CZ);
        ps.scale(coreScale, coreScale, coreScale);
        ps.mulPose(Axis.YP.rotationDegrees(timeSec * (36.0F + 130.0F * exp)));
        ps.mulPose(Axis.ZP.rotationDegrees(timeSec * (22.0F + 90.0F * exp)));
        ps.translate(-CX, -CY, -CZ);
        float crG = 0.84F + 0.16F * exp;
        float crB = 0.84F + 0.16F * exp;
        float ch = 1.05F;
        boxRot(ps, vc, 8.0F - ch, 25.4F - ch, 8.0F - ch, 8.0F + ch, 25.4F + ch, 8.0F + ch, 8.0F, 25.4F, 8.0F, 'y', 45.0F,
                12, 0, 16, 4, FULL_BRIGHT, 1.0F, crG, crB, 1.0F);
        float ch2 = ch * 0.93F;
        boxRot(ps, vc, 8.0F - ch2, 25.4F - ch2, 8.0F - ch2, 8.0F + ch2, 25.4F + ch2, 8.0F + ch2, 8.0F, 25.4F, 8.0F, 'z', 45.0F,
                12, 0, 16, 4, FULL_BRIGHT, 1.0F, crG, crB, 1.0F);
        float ch3 = ch * 0.86F;
        boxRot(ps, vc, 8.0F - ch3, 25.4F - ch3, 8.0F - ch3, 8.0F + ch3, 25.4F + ch3, 8.0F + ch3, 8.0F, 25.4F, 8.0F, 'x', 45.0F,
                12, 0, 16, 4, FULL_BRIGHT, 1.0F, crG, crB, 1.0F);
        ps.popPose();
    }

    private static void drawArcGroup(PoseStack ps, VertexConsumer vc, float dx, float dy, float dz,
                                     float tiltX, String[] sectors, float exp, int light) {
        ps.pushPose();
        ps.translate(CX, CY, CZ);
        ps.mulPose(Axis.XP.rotationDegrees(tiltX));
        ps.translate(-CX, -CY, -CZ);
        float segLen = 3.20F, w = 0.66F, d = 0.98F, r = 3.85F;
        float cx0 = 8.0F + dx, cy0 = 25.4F + dy, cz0 = 8.0F + dz;
        float hl = segLen * 0.5F, hw = w * 0.5F, hd = d * 0.5F;
        float tintR = 1.0F, tintG = 0.96F + 0.04F * exp, tintB = 0.96F + 0.04F * exp;
        for (String sec : sectors) {
            switch (sec) {
                case "N" -> box(ps, vc, cx0 - hl, cy0 + r - hw, cz0 - hd, cx0 + hl, cy0 + r + hw, cz0 + hd,
                        8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                case "W" -> box(ps, vc, cx0 - r - hw, cy0 - hl, cz0 - hd, cx0 - r + hw, cy0 + hl, cz0 + hd,
                        8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                case "E" -> box(ps, vc, cx0 + r - hw, cy0 - hl, cz0 - hd, cx0 + r + hw, cy0 + hl, cz0 + hd,
                        8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                case "SW" -> {
                    float px = cx0 - r * K45, py = cy0 - r * K45;
                    boxRot(ps, vc, px - hl, py - hw, cz0 - hd, px + hl, py + hw, cz0 + hd, px, py, cz0, 'z', -45.0F,
                            8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                }
                case "NE" -> {
                    float px = cx0 + r * K45, py = cy0 + r * K45;
                    boxRot(ps, vc, px - hl, py - hw, cz0 - hd, px + hl, py + hw, cz0 + hd, px, py, cz0, 'z', -45.0F,
                            8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                }
                case "SE" -> {
                    float px = cx0 + r * K45, py = cy0 - r * K45;
                    boxRot(ps, vc, px - hl, py - hw, cz0 - hd, px + hl, py + hw, cz0 + hd, px, py, cz0, 'z', 45.0F,
                            8, 0, 12, 4, light, tintR, tintG, tintB, 1.0F);
                }
            }
        }
        ps.popPose();
    }

    private static void drawArcGroupYZ(PoseStack ps, VertexConsumer vc, float dy, float dz,
                                       String[] sectors, float exp) {
        float segLen = 2.45F, w = 0.50F, d = 0.68F, r = 2.85F;
        float cy0 = 25.4F + dy, cz0 = 8.0F + dz;
        float hl = segLen * 0.5F, hw = w * 0.5F, hd = d * 0.5F;
        float cg = 0.86F + 0.14F * exp, cb = 0.88F + 0.12F * exp;
        for (String sec : sectors) {
            switch (sec) {
                case "F" -> box(ps, vc, 8 - hd, cy0 - hl, cz0 + r - hw, 8 + hd, cy0 + hl, cz0 + r + hw,
                        12, 4, 16, 8, FULL_BRIGHT, 1.0F, cg, cb, 1.0F);
                case "B" -> box(ps, vc, 8 - hd, cy0 - hl, cz0 - r - hw, 8 + hd, cy0 + hl, cz0 - r + hw,
                        12, 4, 16, 8, FULL_BRIGHT, 1.0F, cg, cb, 1.0F);
                case "NF" -> {
                    float py = cy0 + r * K45, pz = cz0 + r * K45;
                    boxRot(ps, vc, 8 - hd, py - hw, pz - hl, 8 + hd, py + hw, pz + hl, 8, py, pz, 'x', -45.0F,
                            12, 4, 16, 8, FULL_BRIGHT, 1.0F, cg, cb, 1.0F);
                }
                case "SB" -> {
                    float py = cy0 - r * K45, pz = cz0 - r * K45;
                    boxRot(ps, vc, 8 - hd, py - hw, pz - hl, 8 + hd, py + hw, pz + hl, 8, py, pz, 'x', -45.0F,
                            12, 4, 16, 8, FULL_BRIGHT, 1.0F, cg, cb, 1.0F);
                }
            }
        }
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
