package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.VoidSoulReworkFX;
import com.goetyarcana.client.model.SoulWingsModel;
import com.goetyarcana.registry.ModEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 灵魂套「光翼俯冲 & 振翅闪避」零 Mixin 全身圣光化 + 3 具带翼滑翔残影渲染器。
 *
 * <ul>
 *   <li>与灵魂形态（{@link SoulFormGhostRenderer}）、虚空状态（{@link VoidPhasePlayerRenderer}）严格互斥；</li>
 *   <li>本体：按招式覆写俯冲流线抱臂/振翅外展姿态，附带满亮度圣光染色与 1.055x 圣金/冰青免疫轮廓壳；</li>
 *   <li>光翼：同步绘制背后完整展开的 {@link SoulWingsModel} 及其外层 1.08x 圣金免疫光晕；</li>
 *   <li>残影：每 2 tick 采集一次含盔甲与展开光翼的滑翔快照，最多拖出 3 具圣金灵青/冰青白带翼残影。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class SoulSprintPlayerRenderer {

    private static final int MAX_GHOSTS = 3;
    private static final int GHOST_MAX_AGE = 7;

    private static final ResourceLocation WINGS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_wings.png");

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final Map<Integer, Deque<SprintSnapshot>> GHOST_TRAILS = new ConcurrentHashMap<>();

    private static HumanoidModel<LivingEntity> defaultInnerArmor;
    private static HumanoidModel<LivingEntity> defaultOuterArmor;
    private static SoulWingsModel<AbstractClientPlayer> wingsModel;

    private SoulSprintPlayerRenderer() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            GHOST_TRAILS.clear();
            return;
        }
        Iterator<Map.Entry<Integer, Deque<SprintSnapshot>>> mapIt = GHOST_TRAILS.entrySet().iterator();
        while (mapIt.hasNext()) {
            Deque<SprintSnapshot> deque = mapIt.next().getValue();
            synchronized (deque) {
                Iterator<SprintSnapshot> it = deque.iterator();
                while (it.hasNext()) {
                    SprintSnapshot snap = it.next();
                    snap.age++;
                    if (snap.age >= snap.maxAge) {
                        it.remove();
                    }
                }
                if (deque.isEmpty()) {
                    mapIt.remove();
                }
            }
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            int pid = player.getId();
            boolean diving = VoidSoulReworkFX.isSoulDiving(pid);
            boolean dashing = VoidSoulReworkFX.isSoulAerialDashing(pid);
            if ((!diving && !dashing)
                    || player.hasEffect(ModEffects.SOUL_FORM.get())
                    || VoidSoulReworkFX.isVoidPhasing(pid)
                    || player.isSpectator()) {
                continue;
            }
            if ((player.tickCount & 1) != 0) {
                continue;
            }
            Vec3 vel = player.getDeltaMovement();
            Vec3 look = player.getLookAngle();
            SprintSnapshot snap = new SprintSnapshot(
                    player.getX(), player.getY(), player.getZ(),
                    player.yBodyRot, player.yHeadRot, player.getXRot(),
                    player.walkAnimation.position(), Math.min(1.0F, player.walkAnimation.speed()),
                    player.tickCount, player.isFallFlying(), player.getFallFlyingTicks(),
                    vel.x, vel.z, look.x, look.z,
                    diving, GHOST_MAX_AGE);
            Deque<SprintSnapshot> deque = GHOST_TRAILS.computeIfAbsent(pid, k -> new ArrayDeque<>());
            synchronized (deque) {
                deque.addLast(snap);
                while (deque.size() > MAX_GHOSTS) {
                    deque.removeFirst();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GHOST_TRAILS.clear();
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) {
            return;
        }
        int pid = player.getId();
        boolean diving = VoidSoulReworkFX.isSoulDiving(pid);
        boolean dashing = VoidSoulReworkFX.isSoulAerialDashing(pid);
        if (!diving && !dashing) {
            return;
        }
        if (player.hasEffect(ModEffects.SOUL_FORM.get())
                || VoidSoulReworkFX.isVoidPhasing(pid)
                || player.isSpectator()) {
            return;
        }

        event.setCanceled(true);

        float pt = event.getPartialTick();
        PlayerRenderer renderer = event.getRenderer();
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        ResourceLocation skinTex = renderer.getTextureLocation(player);

        double curX = Mth.lerp(pt, player.xo, player.getX());
        double curY = Mth.lerp(pt, player.yo, player.getY());
        double curZ = Mth.lerp(pt, player.zo, player.getZ());

        boolean savedCrouching = model.crouching;

        // Pass A：先渲染至多 3 具半透明带翼滑翔残影（含相机近距防糊镜头剔除与淡出）
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Deque<SprintSnapshot> deque = GHOST_TRAILS.get(pid);
        if (deque != null) {
            List<SprintSnapshot> snaps;
            synchronized (deque) {
                snaps = new ArrayList<>(deque);
            }
            for (SprintSnapshot snap : snaps) {
                double camDx = snap.x - camPos.x;
                double camDy = (snap.y + 0.9D) - camPos.y;
                double camDz = snap.z - camPos.z;
                double camDist = Math.sqrt(camDx * camDx + camDy * camDy + camDz * camDz);
                if (camDist < 1.85D) {
                    continue;
                }
                float camFade = Mth.clamp((float) ((camDist - 1.85D) / 1.55D), 0.0F, 1.0F);
                double bodyDx = snap.x - curX;
                double bodyDy = snap.y - curY;
                double bodyDz = snap.z - curZ;
                double bodyDist = Math.sqrt(bodyDx * bodyDx + bodyDy * bodyDy + bodyDz * bodyDz);
                float bodyGapFade = Mth.clamp((float) ((bodyDist - 0.55D) / 0.85D), 0.0F, 1.0F);

                float t = Mth.clamp((snap.age + pt) / snap.maxAge, 0.0F, 1.0F);
                float ghostAlpha;
                float r;
                float g;
                float b;
                if (snap.diving) {
                    ghostAlpha = Mth.lerp(t, 0.24F, 0.03F) * camFade * bodyGapFade;
                    r = Mth.lerp(t, 0.78F, 0.48F);
                    g = Mth.lerp(t, 0.96F, 0.88F);
                    b = 1.00F;
                } else {
                    ghostAlpha = Mth.lerp(t, 0.26F, 0.03F) * camFade * bodyGapFade;
                    r = Mth.lerp(t, 0.68F, 0.34F);
                    g = Mth.lerp(t, 0.98F, 0.90F);
                    b = 1.00F;
                }

                poseStack.pushPose();
                poseStack.translate(snap.x - curX, snap.y - curY, snap.z - curZ);
                renderGlidingFigure(poseStack, buffers, player, model, skinTex,
                        snap.bodyYaw, snap.headYaw, snap.headPitch,
                        snap.limbSwing, snap.limbSwingAmount, snap.tickCount, pt,
                        snap.fallFlying, snap.fallFlyingTicks,
                        snap.vx, snap.vz, snap.lx, snap.lz,
                        snap.diving, 1.0F, r, g, b, ghostAlpha, true, true, false);
                poseStack.popPose();
            }
        }

        // Pass B：渲染当前玩家本体 + 3D 灵魂甲 + 圣金免疫光翼 + 1.055x 圣光轮廓壳
        float bodyYaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(pt, player.yHeadRotO, player.yHeadRot);
        float headPitch = Mth.lerp(pt, player.xRotO, player.getXRot());
        float limbSwing = player.walkAnimation.position(pt);
        float limbSwingAmount = Math.min(1.0F, player.walkAnimation.speed(pt));
        Vec3 vel = player.getDeltaMovement();
        Vec3 look = player.getViewVector(pt);

        renderGlidingFigure(poseStack, buffers, player, model, skinTex,
                bodyYaw, headYaw, headPitch, limbSwing, limbSwingAmount,
                player.tickCount, pt, player.isFallFlying(), player.getFallFlyingTicks(),
                vel.x, vel.z, look.x, look.z,
                diving, 1.0F, 0.85F, 0.97F, 1.00F, 0.94F, true, true, true);

        // 外层 1.075x 圣金/冰青免疫光晕轮廓壳（含 3D 盔甲外轮廓）
        float auraR = diving ? 1.00F : 0.58F;
        float auraG = diving ? 0.88F : 0.97F;
        float auraB = diving ? 0.42F : 1.00F;
        renderGlidingFigure(poseStack, buffers, player, model, skinTex,
                bodyYaw, headYaw, headPitch, limbSwing, limbSwingAmount,
                player.tickCount, pt, player.isFallFlying(), player.getFallFlyingTicks(),
                vel.x, vel.z, look.x, look.z,
                diving, 1.075F, auraR, auraG, auraB, 0.28F, true, false, false);

        model.crouching = savedCrouching;
    }

    private static void renderGlidingFigure(PoseStack poseStack, MultiBufferSource buffers,
                                            AbstractClientPlayer player,
                                            PlayerModel<AbstractClientPlayer> model,
                                            ResourceLocation skinTex,
                                            float bodyYaw, float headYaw, float headPitch,
                                            float limbSwing, float limbSwingAmount,
                                            float tickCount, float pt,
                                            boolean fallFlying, int fallFlyingTicks,
                                            double vx, double vz, double lx, double lz,
                                            boolean diving, float shellScale,
                                            float r, float g, float b, float alpha,
                                            boolean includeArmor, boolean includeWings, boolean goldWingHalo) {
        if (alpha <= 0.01F) {
            return;
        }
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float ageInTicks = tickCount + pt;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        if (fallFlying) {
            float rollTicks = (float) fallFlyingTicks + pt;
            float glideFrac = Mth.clamp(rollTicks * rollTicks / 100.0F, 0.0F, 1.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(glideFrac * (-90.0F - headPitch)));
            double d0 = vx * vx + vz * vz;
            double d1 = lx * lx + lz * lz;
            if (d0 > 1.0E-6D && d1 > 1.0E-6D) {
                double d2 = (vx * lx + vz * lz) / Math.sqrt(d0 * d1);
                double d3 = vx * lz - vz * lx;
                poseStack.mulPose(Axis.YP.rotation((float) (Math.signum(d3) * Math.acos(Mth.clamp(d2, -1.0, 1.0)))));
            }
        }

        poseStack.scale(-0.9375F * shellScale, -0.9375F * shellScale, 0.9375F * shellScale);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        model.attackTime = player.getAttackAnim(pt);
        model.riding = player.isPassenger();
        model.young = false;
        model.crouching = false;
        model.setAllVisible(true);
        model.prepareMobModel(player, limbSwing, limbSwingAmount, pt);
        model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // 按招式区分双臂滑翔姿态：俯冲流线后收 vs 振翅闪避外展后掠
        if (diving) {
            model.rightArm.xRot = 0.42F;
            model.rightArm.yRot = -0.06F;
            model.rightArm.zRot = 0.14F;
            model.leftArm.xRot = 0.42F;
            model.leftArm.yRot = 0.06F;
            model.leftArm.zRot = -0.14F;
        } else {
            model.rightArm.xRot = 0.65F;
            model.rightArm.yRot = -0.12F;
            model.rightArm.zRot = 0.72F;
            model.leftArm.xRot = 0.65F;
            model.leftArm.yRot = 0.12F;
            model.leftArm.zRot = -0.72F;
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);

        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityTranslucent(skinTex));
        model.renderToBuffer(poseStack, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                r, g, b, alpha);

        if (includeArmor) {
            renderTranslucentArmor(poseStack, buffers, player, model, r, g, b, alpha);
        }

        if (includeWings) {
            ensureModels();
            if (wingsModel != null) {
                poseStack.pushPose();
                model.body.translateAndRotate(poseStack);
                if (!fallFlying) {
                    poseStack.translate(0.0F, -0.18F, 0.0F);
                    poseStack.scale(0.78F, 0.78F, 0.78F);
                }
                wingsModel.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, 1.0F);
                VertexConsumer wingVc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WINGS_TEX));
                wingsModel.renderToBuffer(poseStack, wingVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        r, g, b, alpha);
                if (goldWingHalo) {
                    poseStack.pushPose();
                    poseStack.scale(1.14F, 1.14F, 1.14F);
                    if (diving) {
                        wingsModel.renderToBuffer(poseStack, wingVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                                1.00F, 0.88F, 0.42F, 0.52F);
                    } else {
                        wingsModel.renderToBuffer(poseStack, wingVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                                0.58F, 0.97F, 1.00F, 0.56F);
                    }
                    poseStack.popPose();
                }
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderTranslucentArmor(PoseStack poseStack, MultiBufferSource buffers,
                                               AbstractClientPlayer player,
                                               PlayerModel<AbstractClientPlayer> parentModel,
                                               float r, float g, float b, float alpha) {
        ensureModels();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armorItem)) {
                continue;
            }
            if (armorItem.getEquipmentSlot() != slot) {
                continue;
            }

            boolean inner = (slot == EquipmentSlot.LEGS);
            HumanoidModel<LivingEntity> baseModel = inner ? defaultInnerArmor : defaultOuterArmor;
            ((HumanoidModel) parentModel).copyPropertiesTo(baseModel);
            setPartVisibility(baseModel, slot);

            Model armorModel = IClientItemExtensions.of(stack)
                    .getGenericArmorModel(player, stack, slot, baseModel);
            if (armorModel instanceof HumanoidModel<?> hm) {
                ((HumanoidModel) parentModel).copyPropertiesTo(hm);
                setPartVisibility(hm, slot);
            }

            ResourceLocation tex = resolveArmorTexture(player, stack, armorItem, slot);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
            armorModel.renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    r, g, b, alpha);
        }
    }

    private static void ensureModels() {
        var models = Minecraft.getInstance().getEntityModels();
        if (defaultInnerArmor == null || defaultOuterArmor == null) {
            defaultInnerArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
            defaultOuterArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        }
        if (wingsModel == null) {
            wingsModel = new SoulWingsModel<>(models.bakeLayer(SoulWingsModel.LAYER_LOCATION));
        }
    }

    private static void setPartVisibility(HumanoidModel<?> model, EquipmentSlot slot) {
        model.setAllVisible(false);
        switch (slot) {
            case HEAD -> {
                model.head.visible = true;
                model.hat.visible = true;
            }
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case LEGS -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            case FEET -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> {}
        }
    }

    private static ResourceLocation resolveArmorTexture(AbstractClientPlayer player, ItemStack stack,
                                                        ArmorItem item, EquipmentSlot slot) {
        String matName = item.getMaterial().getName();
        String domain = "minecraft";
        int idx = matName.indexOf(':');
        if (idx != -1) {
            domain = matName.substring(0, idx);
            matName = matName.substring(idx + 1);
        }
        String defaultPath = String.format("%s:textures/models/armor/%s_layer_%d.png",
                domain, matName, slot == EquipmentSlot.LEGS ? 2 : 1);
        String resolved = ForgeHooksClient.getArmorTexture(player, stack, defaultPath, slot, null);
        return new ResourceLocation(resolved);
    }

    private static final class SprintSnapshot {
        final double x, y, z;
        final float bodyYaw, headYaw, headPitch;
        final float limbSwing, limbSwingAmount;
        final int tickCount;
        final boolean fallFlying;
        final int fallFlyingTicks;
        final double vx, vz, lx, lz;
        final boolean diving;
        final int maxAge;
        int age;

        SprintSnapshot(double x, double y, double z,
                       float bodyYaw, float headYaw, float headPitch,
                       float limbSwing, float limbSwingAmount,
                       int tickCount, boolean fallFlying, int fallFlyingTicks,
                       double vx, double vz, double lx, double lz,
                       boolean diving, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.bodyYaw = bodyYaw;
            this.headYaw = headYaw;
            this.headPitch = headPitch;
            this.limbSwing = limbSwing;
            this.limbSwingAmount = limbSwingAmount;
            this.tickCount = tickCount;
            this.fallFlying = fallFlying;
            this.fallFlyingTicks = fallFlyingTicks;
            this.vx = vx;
            this.vz = vz;
            this.lx = lx;
            this.lz = lz;
            this.diving = diving;
            this.maxAge = maxAge;
        }
    }
}
