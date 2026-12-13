package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.VoidSoulReworkFX;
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
 * 虚空套「虚空疾行 / 虚空状态」零 Mixin 全身动作、紫黑虚化与 4 具全身残影渲染器。
 *
 * <ul>
 *   <li>当玩家处于虚空状态时，接管第三人称渲染（与灵魂形态互斥，灵魂形态优先）；</li>
 *   <li>本体：整体前倾低姿疾驰 + 双臂后掠风切 + 幽紫半透明虚化 + 外层相位轮廓辉光 + 3D 盔甲同步；</li>
 *   <li>拖尾：每 2 tick 采集一次全身姿势快照，最多保留 4 具紫靛半透明全身残影随速度向后褪散。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class VoidPhasePlayerRenderer {

    private static final int MAX_GHOSTS = 4;
    private static final int GHOST_MAX_AGE = 10;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final Map<Integer, Deque<PhaseSnapshot>> GHOST_TRAILS = new ConcurrentHashMap<>();

    private static HumanoidModel<LivingEntity> defaultInnerArmor;
    private static HumanoidModel<LivingEntity> defaultOuterArmor;

    private VoidPhasePlayerRenderer() {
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
        // 推进并淘汰所有过期残影
        Iterator<Map.Entry<Integer, Deque<PhaseSnapshot>>> mapIt = GHOST_TRAILS.entrySet().iterator();
        while (mapIt.hasNext()) {
            Deque<PhaseSnapshot> deque = mapIt.next().getValue();
            synchronized (deque) {
                Iterator<PhaseSnapshot> it = deque.iterator();
                while (it.hasNext()) {
                    PhaseSnapshot snap = it.next();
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
        // 每 2 tick 为所有虚空状态玩家采样 1 具全身残影
        for (AbstractClientPlayer player : mc.level.players()) {
            int pid = player.getId();
            if (!VoidSoulReworkFX.isVoidPhasing(pid)
                    || player.hasEffect(ModEffects.SOUL_FORM.get())
                    || player.isSpectator()) {
                continue;
            }
            if ((player.tickCount & 1) != 0) {
                continue;
            }
            float speedRatio = VoidSoulReworkFX.getVoidPhaseSpeedRatio(pid);
            PhaseSnapshot snap = new PhaseSnapshot(
                    player.getX(), player.getY(), player.getZ(),
                    player.yBodyRot, player.yHeadRot, player.getXRot(),
                    player.walkAnimation.position(), Math.min(1.0F, player.walkAnimation.speed()),
                    player.tickCount, speedRatio, GHOST_MAX_AGE);
            Deque<PhaseSnapshot> deque = GHOST_TRAILS.computeIfAbsent(pid, k -> new ArrayDeque<>());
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
        if (!VoidSoulReworkFX.isVoidPhasing(pid)) {
            return;
        }
        // 灵魂形态由 SoulFormGhostRenderer 接管，绝不冲突
        if (player.hasEffect(ModEffects.SOUL_FORM.get()) || player.isSpectator()) {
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

        // 1) 先绘制至多 4 具落后于当前位置的紫靛全身残影（含相机近距防糊镜头剔除与淡出）
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Deque<PhaseSnapshot> deque = GHOST_TRAILS.get(pid);
        if (deque != null) {
            List<PhaseSnapshot> snaps;
            synchronized (deque) {
                snaps = new ArrayList<>(deque);
            }
            for (PhaseSnapshot snap : snaps) {
                double camDx = snap.x - camPos.x;
                double camDy = (snap.y + 0.9D) - camPos.y;
                double camDz = snap.z - camPos.z;
                double camDist = Math.sqrt(camDx * camDx + camDy * camDy + camDz * camDz);
                if (camDist < 1.65D) {
                    continue;
                }
                float camFade = Mth.clamp((float) ((camDist - 1.65D) / 1.40D), 0.0F, 1.0F);
                float t = Mth.clamp((snap.age + pt) / snap.maxAge, 0.0F, 1.0F);
                float ghostAlpha = Mth.lerp(t, 0.32F, 0.05F) * camFade;
                float r = Mth.lerp(t, 0.56F, 0.34F);
                float g = Mth.lerp(t, 0.24F, 0.16F);
                float b = Mth.lerp(t, 0.96F, 0.78F);

                poseStack.pushPose();
                poseStack.translate(snap.x - curX, snap.y - curY, snap.z - curZ);
                renderStridingFigure(poseStack, buffers, player, model, skinTex,
                        snap.bodyYaw, snap.headYaw, snap.headPitch,
                        snap.limbSwing, snap.limbSwingAmount, snap.tickCount, pt,
                        snap.speedRatio, 1.0F, r, g, b, ghostAlpha, false);
                poseStack.popPose();
            }
        }

        // 2) 再渲染当前玩家本体（全身前倾疾驰姿态 + 暗紫虚化 + 外层相位轮廓辉光）
        float speedRatio = VoidSoulReworkFX.getVoidPhaseSpeedRatio(pid);
        float phaseAge = VoidSoulReworkFX.getVoidPhaseAge(pid) + pt;
        float bodyAlpha = 0.48F + 0.08F * Mth.sin(phaseAge * 0.45F);
        float bodyYaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(pt, player.yHeadRotO, player.yHeadRot);
        float headPitch = Mth.lerp(pt, player.xRotO, player.getXRot());
        float limbSwing = player.walkAnimation.position(pt);
        float limbSwingAmount = Math.min(1.0F, player.walkAnimation.speed(pt));

        // 本体半透明幽紫虚影（含全身 3D 虚空盔甲）
        renderStridingFigure(poseStack, buffers, player, model, skinTex,
                bodyYaw, headYaw, headPitch, limbSwing, limbSwingAmount,
                player.tickCount, pt, speedRatio, 1.0F,
                0.58F, 0.28F, 0.96F, bodyAlpha, true);

        // 外层幽紫相位轮廓辉光 Pass
        renderStridingFigure(poseStack, buffers, player, model, skinTex,
                bodyYaw, headYaw, headPitch, limbSwing, limbSwingAmount,
                player.tickCount, pt, speedRatio, 1.045F,
                0.80F, 0.45F, 1.00F, 0.18F, false);

        model.crouching = savedCrouching;
    }

    private static void renderStridingFigure(PoseStack poseStack, MultiBufferSource buffers,
                                             AbstractClientPlayer player,
                                             PlayerModel<AbstractClientPlayer> model,
                                             ResourceLocation skinTex,
                                             float bodyYaw, float headYaw, float headPitch,
                                             float limbSwing, float limbSwingAmount,
                                             float tickCount, float pt,
                                             float speedRatio, float shellScale,
                                             float r, float g, float b, float alpha,
                                             boolean includeArmor) {
        if (alpha <= 0.01F) {
            return;
        }
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float ageInTicks = tickCount + pt;
        float leanDeg = 16.0F + 10.0F * Mth.clamp(speedRatio, 0.0F, 1.0F);
        float leanRad = leanDeg * ((float) Math.PI / 180.0F);
        float hoverOffset = 0.08F + 0.04F * Mth.sin(ageInTicks * 0.45F);

        poseStack.pushPose();
        poseStack.translate(0.0F, hoverOffset, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        // 绕骨盆（约 Y=0.85）前倾做出高速疾驰破风姿态
        poseStack.translate(0.0F, 0.85F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(-leanDeg));
        poseStack.translate(0.0F, -0.85F, 0.0F);

        poseStack.scale(-0.9375F * shellScale, -0.9375F * shellScale, 0.9375F * shellScale);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        model.attackTime = player.getAttackAnim(pt);
        model.riding = player.isPassenger();
        model.young = false;
        model.crouching = false;
        model.setAllVisible(true);
        model.prepareMobModel(player, limbSwing, limbSwingAmount, pt);
        model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // 在 setupAnim 之后覆写：双臂后掠风切 + 双腿步幅减半轻掠 + 头部反向微抬盯紧前方
        float armBackX = 1.12F + 0.18F * Mth.clamp(speedRatio, 0.0F, 1.0F);
        float sway = 0.05F * Mth.sin(ageInTicks * 0.5F);
        model.rightArm.xRot = armBackX + sway;
        model.rightArm.yRot = -0.10F;
        model.rightArm.zRot = 0.26F;
        model.rightSleeve.copyFrom(model.rightArm);

        model.leftArm.xRot = armBackX - sway;
        model.leftArm.yRot = 0.10F;
        model.leftArm.zRot = -0.26F;
        model.leftSleeve.copyFrom(model.leftArm);

        model.rightLeg.xRot *= 0.55F;
        model.rightPants.copyFrom(model.rightLeg);
        model.leftLeg.xRot *= 0.55F;
        model.leftPants.copyFrom(model.leftLeg);

        model.head.xRot -= leanRad * 0.70F;
        model.hat.copyFrom(model.head);

        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityTranslucent(skinTex));
        model.renderToBuffer(poseStack, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                r, g, b, alpha);

        if (includeArmor) {
            renderTranslucentArmor(poseStack, buffers, player, model, r, g, b, alpha);
        }
        poseStack.popPose();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderTranslucentArmor(PoseStack poseStack, MultiBufferSource buffers,
                                               AbstractClientPlayer player,
                                               PlayerModel<AbstractClientPlayer> parentModel,
                                               float r, float g, float b, float alpha) {
        ensureDefaultArmorModels();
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

    private static void ensureDefaultArmorModels() {
        if (defaultInnerArmor == null || defaultOuterArmor == null) {
            var models = Minecraft.getInstance().getEntityModels();
            defaultInnerArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
            defaultOuterArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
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

    private static final class PhaseSnapshot {
        final double x, y, z;
        final float bodyYaw, headYaw, headPitch;
        final float limbSwing, limbSwingAmount;
        final int tickCount;
        final float speedRatio;
        final int maxAge;
        int age;

        PhaseSnapshot(double x, double y, double z,
                      float bodyYaw, float headYaw, float headPitch,
                      float limbSwing, float limbSwingAmount,
                      int tickCount, float speedRatio, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.bodyYaw = bodyYaw;
            this.headYaw = headYaw;
            this.headPitch = headPitch;
            this.limbSwing = limbSwing;
            this.limbSwingAmount = limbSwingAmount;
            this.tickCount = tickCount;
            this.speedRatio = speedRatio;
            this.maxAge = maxAge;
        }
    }
}
