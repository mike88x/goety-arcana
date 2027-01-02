package com.goetyarcana.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Goety Arcana — V6.0b「十一律法侍神」纯客户端 3D 渲染器
 * - 64x64 贴图 omniforge_law_wardens.png（4x4 前两行 + 动态 16px/格 UV 裁切，与本体/原版像素密度一致）
 * - 精简 MC 硬朗方块美学：整体方掌（3 块/手）、减刺加粗王冠、2~3 段折线镂空武器
 * - 全 11 尊 7 大类差异化持握姿态（零脱手硬偏置，告别仪仗队统一扛肩）
 * - 荒野独立双臂双姿态：待机垂弓 / 攻击与行刑侧身满拉弦（FK 精准对齐持弓手-弓把-弦-箭尾）
 * - 绝对零音效调用（复用 V5.9 聚晶三段音效）
 */
public final class OmniforgeLawWardensFX {
    private static final ResourceLocation WARDENS_TEX =
            new ResourceLocation("goetyarcana", "textures/entity/omniforge_law_wardens.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 64x64 贴图 4x4 格子索引 (tx, ty)
    private static final int[] T_ARMOR = {0, 0};
    private static final int[] T_GOLD  = {1, 0};
    private static final int[] T_METAL = {2, 0};
    private static final int[] T_BONE  = {3, 0};
    private static final int[] T_WOOD  = {0, 1};
    private static final int[] T_CLOTH = {1, 1};
    private static final int[] T_WHITE = {2, 1};
    private static final int[] T_RING  = {3, 1};
    private static final int[] T_DARKM = {0, 2};
    private static final int[] T_CRIM  = {1, 2};
    private static final int[] T_ABYS  = {2, 2};

    private static final float[][] ACCENT_RGB = {
            {0.35F, 0.83F, 1.00F}, // 0 魔法
            {0.30F, 0.91F, 0.59F}, // 1 死灵
            {1.00F, 0.42F, 0.17F}, // 2 下界
            {0.94F, 0.24F, 0.35F}, // 3 灾厄
            {0.47F, 0.89F, 1.00F}, // 4 霜冻
            {0.96F, 0.78F, 0.36F}, // 5 占卜
            {0.45F, 0.95F, 0.82F}, // 6 烈风
            {0.53F, 0.85F, 1.00F}, // 7 风暴
            {0.23F, 0.55F, 1.00F}, // 8 深渊
            {0.47F, 0.85F, 0.31F}, // 9 荒野
            {0.78F, 0.36F, 1.00F}  // 10 虚空
    };

    private static final class RetainerInstance {
        double x, y, z;
        double tx, ty, tz;
        int school;
        int mode; // 0 = 接箭拦截, 1 = 反击挥斩, 2 = 近战横架格挡, 3 = 行刑命中收势
        int age;
        int maxAge;
        float yaw;
        int ownerId;

        RetainerInstance(int ownerId, double x, double y, double z, double tx, double ty, double tz,
                         int school, int mode, int maxAge) {
            this.ownerId = ownerId;
            this.x = x; this.y = y; this.z = z;
            this.tx = tx; this.ty = ty; this.tz = tz;
            this.school = Math.floorMod(school, 11);
            this.mode = mode;
            this.age = 0;
            this.maxAge = maxAge;
            this.yaw = (float) (Math.atan2(tx - x, tz - z) * (180.0D / Math.PI));
        }
    }

    private static final List<RetainerInstance> INSTANCES = new ArrayList<>();
    private static ResourceKey<Level> lastDimension = null;
    private static int clientTick = 0;
    private static int execCursor = 0;

    private OmniforgeLawWardensFX() {}

    public static void clear() {
        INSTANCES.clear();
        lastDimension = null;
    }

    public static boolean hasActive() {
        return !INSTANCES.isEmpty();
    }

    public static void triggerRetainer(double x, double y, double z, int school,
                                       double tx, double ty, double tz, boolean intercept) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            int s = Math.floorMod(school, 11);
            int ownerId = mc.player != null ? mc.player.getId() : -1;
            int mode = intercept ? 0 : 1;
            int maxAge = intercept ? 13 : 14;
            if (intercept) {
                for (RetainerInstance inst : INSTANCES) {
                    if (inst.mode == 0 && inst.ownerId == ownerId) {
                        inst.x = x; inst.y = y; inst.z = z;
                        inst.tx = tx; inst.ty = ty; inst.tz = tz;
                        inst.school = s;
                        inst.yaw = (float) (Math.atan2(tx - x, tz - z) * (180.0D / Math.PI));
                        inst.age = Math.min(inst.age, 1);
                        inst.maxAge = maxAge;
                        return;
                    }
                }
            }
            if (INSTANCES.size() >= 14) INSTANCES.remove(0);
            INSTANCES.add(new RetainerInstance(ownerId, x, y, z, tx, ty, tz, s, mode, maxAge));
        });
    }

    public static void triggerMeleeGuard(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null || mc.player == null) return;
            Vec3 look = mc.player.getLookAngle();
            int s = Math.floorMod(execCursor++, 11);
            for (RetainerInstance inst : INSTANCES) {
                if (inst.mode == 2 && inst.ownerId == mc.player.getId()) {
                    inst.x = x; inst.y = y; inst.z = z;
                    inst.tx = x + look.x * 2.0D; inst.ty = y + 1.0D; inst.tz = z + look.z * 2.0D;
                    inst.school = s;
                    inst.yaw = (float) (Math.atan2(look.x, look.z) * (180.0D / Math.PI));
                    inst.age = 0;
                    inst.maxAge = 12;
                    return;
                }
            }
            INSTANCES.add(new RetainerInstance(mc.player.getId(), x, y, z,
                    x + look.x * 2.0D, y + 1.0D, z + look.z * 2.0D, s, 2, 12));
        });
    }

    public static void triggerExecutionStrike(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            int ownerId = mc.player != null ? mc.player.getId() : -1;
            if (INSTANCES.size() >= 16) INSTANCES.remove(0);
            INSTANCES.add(new RetainerInstance(ownerId, x, y, z, x, y + 1.2D, z, Math.floorMod(execCursor++, 11), 3, 14));
        });
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        ResourceKey<Level> dim = mc.level.dimension();
        if (lastDimension != null && !lastDimension.equals(dim)) {
            INSTANCES.clear();
        }
        lastDimension = dim;
        clientTick++;
        Iterator<RetainerInstance> it = INSTANCES.iterator();
        while (it.hasNext()) {
            RetainerInstance inst = it.next();
            if (++inst.age >= inst.maxAge) it.remove();
        }
    }

    private static boolean wearingCoronation(Player p) {
        return p.getPersistentData().getBoolean("goetyarcana.coronation_active");
    }

    public static void renderWorld(PoseStack ps, MultiBufferSource.BufferSource buffers,
                                   Minecraft mc, Camera camera, Vec3 cam, float pt, float time) {
        if (mc.level == null || mc.player == null) return;
        boolean needRender = !INSTANCES.isEmpty();
        if (!needRender) {
            for (Player p : mc.level.players()) {
                if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
                if (wearingCoronation(p) || p.getPersistentData().getInt("goetyarcana.final_edict_charge") > 0) {
                    needRender = true;
                    break;
                }
            }
        }
        if (!needRender) return;

        renderPass(ps, buffers, mc, camera, cam, pt, time, false);
        renderPass(ps, buffers, mc, camera, cam, pt, time, true);
    }

    private static void renderPass(PoseStack ps, MultiBufferSource.BufferSource buffers,
                                   Minecraft mc, Camera camera, Vec3 cam, float pt, float time, boolean emissive) {
        RenderType rt = emissive
                ? RenderType.entityTranslucentEmissive(WARDENS_TEX)
                : RenderType.entityTranslucent(WARDENS_TEX);
        VertexConsumer vc = buffers.getBuffer(rt);
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            boolean isSelfFp = firstPerson && p.getId() == mc.player.getId();
            boolean crown = wearingCoronation(p);
            int fCharge = p.getPersistentData().getInt("goetyarcana.final_edict_charge");
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);
            float bodyYaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);

            if (fCharge > 0) {
                float open = Mth.clamp((fCharge + pt) / 6.0F, 0.0F, 1.0F);
                int activeSlot = Math.floorMod(fCharge / 3, 11);
                renderExecutionSemiDome(ps, vc, px, py, pz, bodyYaw, time, open, activeSlot, isSelfFp, emissive);
            } else if (crown && !isSelfFp) {
                renderIdleWardenPhantoms(ps, vc, px, py, pz, bodyYaw, time, emissive);
            }
        }

        for (RetainerInstance inst : INSTANCES) {
            float t = Mth.clamp((inst.age + pt) / (float) inst.maxAge, 0.0F, 1.0F);
            boolean isSelfFp = firstPerson && inst.ownerId == mc.player.getId();
            if (isSelfFp && (inst.mode == 2 || inst.mode == 0)) {
                renderFirstPersonEdgeBlock(ps, vc, camera, inst.school, t, emissive);
                continue;
            }
            float rx = (float) (inst.x - cam.x);
            float ry = (float) (inst.y - cam.y - 0.85D);
            float rz = (float) (inst.z - cam.z);

            ps.pushPose();
            ps.translate(rx, ry, rz);
            ps.mulPose(Axis.YP.rotationDegrees(inst.yaw));
            if (inst.mode == 0) {
                float aHand = t < 0.35F ? 1.0F : Mth.clamp(1.0F - (t - 0.35F) / 0.40F, 0.0F, 1.0F);
                float aArm = t < 0.15F ? Mth.lerp(t / 0.15F, 0.30F, 0.95F) : Mth.clamp(1.0F - (t - 0.35F) / 0.45F, 0.0F, 1.0F);
                float aShldr = t < 0.16F ? 0.0F : (t < 0.34F ? (t - 0.16F) / 0.18F * 0.78F : Mth.clamp(0.78F - (t - 0.34F) / 0.28F * 0.78F, 0.0F, 0.78F));
                float aTorso = t < 0.14F ? 0.0F : (t < 0.34F ? (t - 0.14F) / 0.20F * 0.82F : Mth.clamp(0.82F - (t - 0.34F) / 0.36F * 0.82F, 0.0F, 0.82F));
                float aHead = t < 0.16F ? 0.0F : (t < 0.36F ? (t - 0.16F) / 0.20F * 0.86F : Mth.clamp(0.86F - (t - 0.36F) / 0.56F * 0.86F, 0.0F, 0.86F));
                float aWeapon = t < 0.20F ? Mth.lerp(t / 0.20F, 0.35F, 0.88F) : Mth.clamp(0.88F - (t - 0.68F) / 0.32F * 0.88F, 0.0F, 0.88F);
                float closed = t < 0.38F ? 1.0F : Mth.clamp(1.0F - (t - 0.38F) / 0.25F, 0.0F, 1.0F);
                float eyeBoost = (t > 0.16F && t < 0.40F) ? 1.4F : (t > 0.72F ? 1.2F : 1.0F);
                emitWarden(ps, vc, inst.school, 0, closed, false, aHead, aTorso, aShldr, aArm, aHand, aWeapon, eyeBoost, emissive, time);
                if (!emissive && t >= 0.38F && t <= 0.78F) {
                    emitCatchShards(ps, vc, inst.school, (t - 0.38F) / 0.40F);
                }
            } else if (inst.mode == 1) {
                float fade = Mth.clamp((1.0F - t) * 2.2F, 0.0F, 1.0F);
                float show = Mth.clamp(t * 4.0F, 0.0F, 1.0F);
                float a = Math.min(fade, show);
                emitWarden(ps, vc, inst.school, 2, 0.85F, true, a, a, a, a, a, a, 1.25F, emissive, time);
            } else if (inst.mode == 2) {
                float fade = Mth.clamp((1.0F - t) * 2.4F, 0.0F, 1.0F);
                float recoil = Mth.sin(t * Mth.PI) * -0.22F;
                ps.translate(0.0F, 0.0F, recoil);
                emitWarden(ps, vc, inst.school, 1, 0.90F, false, fade, fade, fade, fade, fade, fade, 1.3F, emissive, time);
            } else {
                float fade = Mth.clamp((1.0F - t) * 2.0F, 0.0F, 1.0F);
                emitWarden(ps, vc, inst.school, 2, 0.85F, true, fade * 0.65F, fade * 0.45F, fade * 0.35F, fade * 0.55F, fade * 0.65F, fade, 1.4F, emissive, time);
            }
            ps.popPose();
        }
        buffers.endBatch(rt);
    }

    /** V6.0c: 十一律法侍神待机环绕玩家身旁缓慢公转、黄金角呼吸波若隐若现（正前方淡化不挡脸）。 */
    private static void renderIdleWardenPhantoms(PoseStack ps, VertexConsumer vc, float px, float py, float pz,
                                                 float bodyYaw, float time, boolean emissive) {
        ps.pushPose();
        ps.translate(px, py + 0.72F, pz);
        // 局部 +Z = 玩家正前方，局部 -Z = 玩家正后方
        ps.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        for (int i = 0; i < 11; i++) {
            float wave = 0.5F + 0.5F * Mth.sin(time * 0.042F + i * 2.39996F);
            float vis = Mth.clamp((wave - 0.52F) / 0.48F, 0.0F, 1.0F);
            vis = vis * vis * (3.0F - 2.0F * vis);
            if (vis <= 0.03F) continue;
            float orbAng = time * 0.011F + i * (Mth.TWO_PI / 11.0F);
            float ox = Mth.sin(orbAng) * 1.85F;
            float oz = Mth.cos(orbAng) * 1.85F;
            float oy = 0.18F + Mth.sin(time * 0.045F + i * 1.15F) * 0.14F;
            // 正前方 ±33° 扇区额外淡化，避免挡住胸前神印与面部
            if (oz > 0.0F && Mth.abs(ox) < oz * 0.65F) {
                vis *= 0.25F;
                if (vis <= 0.03F) continue;
            }
            float aBody = vis * 0.44F;
            float aHead = vis * 0.48F;
            float aWep = vis * 0.52F;
            float eyeBoost = 0.72F + vis * 0.48F;
            ps.pushPose();
            ps.translate(ox, oy, oz);
            ps.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(orbAng) + 18.0F));
            ps.scale(0.78F, 0.78F, 0.78F);
            emitWarden(ps, vc, i, 0, 0.85F, false, aHead, aBody, aBody * 0.90F, aBody, aBody, aWep, eyeBoost, emissive, time);
            ps.popPose();
        }
        ps.popPose();
    }

    private static void renderExecutionSemiDome(PoseStack ps, VertexConsumer vc, float px, float py, float pz,
                                                float bodyYaw, float time, float open, int activeSlot,
                                                boolean isSelfFp, boolean emissive) {
        ps.pushPose();
        ps.translate(px, py + 0.55F, pz);
        // 修正朝向：局部 -Z 为玩家背后与两侧，全部侍神面朝 +Z 准星前方齐射
        ps.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        for (int i = 0; i < 11; i++) {
            float ang = (-78.0F + 156.0F * (i / 10.0F)) * Mth.DEG_TO_RAD;
            float dist = Mth.lerp(open, 0.65F, 2.35F);
            float heightOff = (i % 2 == 0 ? 0.55F : 0.15F) + Mth.cos(ang) * 0.75F;
            boolean active = (i == activeSlot);
            float a = isSelfFp ? (active ? 0.52F : 0.16F) : (active ? 0.96F : 0.38F);
            float sc = active ? 1.18F : 0.88F;
            ps.pushPose();
            ps.translate(Mth.sin(ang) * dist, heightOff * open + Mth.sin(time * 0.07F + i) * 0.06F, -Math.max(0.85F, Mth.cos(ang) * dist * 0.65F));
            ps.mulPose(Axis.YP.rotationDegrees(ang * 22.0F));
            ps.scale(sc, sc, sc);
            emitWarden(ps, vc, i, 0, 0.85F, active || i == 9, a, a, a * 0.85F, a, a, a, active ? 1.45F : 0.85F, emissive, time);
            ps.popPose();
        }
        ps.popPose();
    }

    private static void renderFirstPersonEdgeBlock(PoseStack ps, VertexConsumer vc, Camera camera,
                                                   int school, float t, boolean emissive) {
        float fade = Mth.clamp((1.0F - t) * 2.4F, 0.0F, 1.0F);
        ps.pushPose();
        ps.mulPose(camera.rotation());
        ps.translate(-1.12F, -0.58F, -1.78F);
        ps.mulPose(Axis.ZP.rotationDegrees(-54.0F));
        ps.mulPose(Axis.YP.rotationDegrees(26.0F));
        ps.scale(0.68F, 0.68F, 0.68F);
        emitWeapon(ps, vc, school, fade * 0.92F, emissive);
        ps.popPose();
    }

    private static float[] rotVecX(float[] v, float deg) {
        float r = deg * Mth.DEG_TO_RAD, c = Mth.cos(r), s = Mth.sin(r);
        return new float[]{v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c};
    }

    private static float[] rotVecY(float[] v, float deg) {
        float r = deg * Mth.DEG_TO_RAD, c = Mth.cos(r), s = Mth.sin(r);
        return new float[]{v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c};
    }

    private static float[] rotVecZ(float[] v, float deg) {
        float r = deg * Mth.DEG_TO_RAD, c = Mth.cos(r), s = Mth.sin(r);
        return new float[]{v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2]};
    }

    private static float[] armHandPos(float sx, float sy, float sz, float shX, float shY, float shZ, float elX) {
        float[] p = rotVecX(new float[]{0.0F, -0.29F, 0.0F}, elX);
        p[1] -= 0.30F;
        p = rotVecX(p, shX);
        p = rotVecY(p, shY);
        p = rotVecZ(p, shZ);
        return new float[]{sx + p[0], sy + p[1], sz + p[2]};
    }

    private static void emitWarden(PoseStack ps, VertexConsumer vc, int school, int pose, float closed, boolean bowAttack,
                                   float aHead, float aTorso, float aShldr, float aArm, float aHand,
                                   float aWeapon, float eyeBoost, boolean emissive, float time) {
        float[] acc = ACCENT_RGB[school];
        float torsoYaw = 0, torsoPitch = 0, headYaw = 0, headPitch = 6;
        float rShX = -24, rShY = 0, rShZ = -28, rElX = -22;
        float lShX = -10, lShY = 0, lShZ = 20, lElX = -20;
        float wRotX = 60, wRotY = 0, wRotZ = 22;

        if (pose == 1) { // 近战格挡
            torsoYaw = 12; torsoPitch = -6; headPitch = 10;
            rShX = -52; rShY = 26; rShZ = -28; rElX = -64;
            lShX = -44; lShY = -22; lShZ = 26; lElX = -52;
            wRotX = 16; wRotY = 14; wRotZ = 68;
        } else if (pose == 2) { // 反击挥斩
            torsoYaw = -34; torsoPitch = 12; headYaw = 26; headPitch = 6;
            rShX = -38; rShY = -32; rShZ = -56; rElX = -16;
            lShX = 18; lShZ = 32; lElX = -28;
            wRotX = 28; wRotY = -22; wRotZ = -76;
        } else { // 7 大类差异化持握姿态（零硬偏置，握点严丝合缝穿掌心）
            switch (school) {
                case 0 -> { torsoYaw = 6; headYaw = -4; rShX = -34; rShZ = -26; rElX = -42; lShX = -38; lShY = -18; lShZ = 24; lElX = -56; wRotX = 76; wRotY = 0; wRotZ = 22; }
                case 1 -> { torsoYaw = -12; torsoPitch = 4; headYaw = 10; headPitch = 8; rShX = -12; rShZ = -24; rElX = -14; lShX = 4; lShZ = 18; lElX = -18; wRotX = 26; wRotY = 18; wRotZ = 28; }
                case 2 -> { torsoYaw = 10; torsoPitch = 6; headYaw = -8; headPitch = 4; rShX = -22; rShZ = -34; rElX = -16; lShX = 8; lShZ = 22; lElX = -24; wRotX = 132; wRotY = 12; wRotZ = 18; }
                case 3 -> { torsoYaw = -12; torsoPitch = 4; headYaw = 10; rShX = -34; rShZ = -44; rElX = -28; lShX = -20; lShZ = 26; lElX = -48; wRotX = 68; wRotY = 14; wRotZ = 28; }
                case 4 -> { torsoYaw = -28; torsoPitch = 8; headYaw = 24; headPitch = 4; rShX = 24; rShZ = -34; rElX = -36; lShX = -56; lShZ = 24; lElX = -20; wRotX = 78; wRotY = -8; wRotZ = 16; }
                case 5 -> { torsoYaw = 0; rShX = -62; rShZ = -38; rElX = -38; lShX = -26; lShZ = 28; lElX = -64; wRotX = 100; wRotY = 12; wRotZ = 32; }
                case 6 -> { torsoYaw = -18; torsoPitch = 8; headYaw = 14; rShX = -64; rShZ = -46; rElX = -22; lShX = 26; lShZ = 36; lElX = -24; wRotX = 36; wRotY = -24; wRotZ = -46; }
                case 7 -> { torsoYaw = 4; torsoPitch = 2; headYaw = -4; rShX = -24; rShZ = -56; rElX = -28; lShX = -20; lShZ = 26; lElX = -38; wRotX = 50; wRotY = 22; wRotZ = 42; }
                case 8 -> { torsoYaw = 8; headYaw = -6; headPitch = 4; rShX = -44; rShZ = -42; rElX = -46; lShX = -14; lShZ = 26; lElX = -28; wRotX = 90; wRotY = 0; wRotZ = 36; }
                case 9 -> {
                    if (bowAttack) {
                        torsoYaw = -52; headYaw = 46; headPitch = 4;
                        rShX = -86; rShY = 18; rShZ = -24; rElX = -84;
                        lShX = -86; lShY = -8; lShZ = 4; lElX = -6;
                    } else {
                        rShX = -6; rShZ = -16; rElX = -14; lShX = -8; lShZ = 22; lElX = -16;
                    }
                }
                default -> { torsoYaw = 16; torsoPitch = 6; headYaw = -14; rShX = 20; rShZ = -34; rElX = -22; lShX = -24; lShZ = 24; lElX = -34; wRotX = 148; wRotY = 18; wRotZ = 28; }
            }
        }

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(torsoYaw));
        ps.mulPose(Axis.XP.rotationDegrees(torsoPitch));

        if (!emissive && aTorso > 0.02F) {
            ps.pushPose();
            ps.translate(0.0F, 1.02F, -0.26F);
            ps.mulPose(Axis.ZP.rotationDegrees(school == 1 ? 18.0F : -14.0F));
            emitBrokenHalo(ps, vc, 0.44F, aTorso * 0.72F);
            ps.popPose();

            float sway = Mth.sin(time * 0.08F + school) * 3.0F;
            float[][] ribbons = {
                    {-0.115F, -0.03F, 0.04F, 0.068F, -6.0F},
                    { 0.000F,  0.02F, -0.02F, 0.082F, 0.0F},
                    { 0.115F, -0.02F, 0.12F, 0.064F,  7.0F}
            };
            for (float[] r : ribbons) {
                ps.pushPose();
                ps.translate(r[0], 0.62F, r[1]);
                ps.mulPose(Axis.ZP.rotationDegrees(r[4] + sway));
                drawBox(ps, vc, -r[3], -(0.62F - r[2]), -0.026F, r[3], 0.0F, 0.026F, T_CLOTH, 0.96F, 0.92F, 1.00F, aTorso, false);
                ps.popPose();
            }
        }

        if (aTorso > 0.02F) {
            if (!emissive) {
                drawBox(ps, vc, -0.112F, 0.54F, -0.098F, 0.112F, 0.68F, 0.098F, T_ARMOR, 1, 0.98F, 1, aTorso, false);
                drawBox(ps, vc, -0.160F, 0.68F, -0.122F, 0.160F, 0.85F, 0.122F, T_ARMOR, 1, 0.98F, 1, aTorso, false);
                drawBox(ps, vc, -0.205F, 0.85F, -0.142F, 0.205F, 1.04F, 0.142F, T_ARMOR, 1, 0.98F, 1, aTorso, false);
                drawBox(ps, vc, -0.130F, 0.87F, 0.138F, 0.130F, 1.01F, 0.168F, T_ARMOR, 1, 0.98F, 1, aTorso, false);
                drawBox(ps, vc, -0.052F, 0.66F, -0.164F, 0.052F, 1.02F, -0.136F, T_GOLD, 0.96F, 0.84F, 0.58F, aTorso, false);
                drawBox(ps, vc, -0.024F, 0.68F, 0.158F, 0.024F, 1.02F, 0.178F, T_GOLD, 0.96F, 0.84F, 0.58F, aTorso, false);
                if (school == 3) {
                    drawSegBar(ps, vc, 0.14F, 1.02F, -0.10F, 0.30F, 0.42F, -0.22F, 0.13F, 0.024F, 0.08F, 0.018F, T_CRIM, 1, 1, 1, aTorso, false);
                }
                if (school == 8) {
                    drawSegBar(ps, vc, -0.12F, 0.96F, -0.16F, -0.28F, 0.54F, -0.34F, 0.032F, 0.024F, 0.012F, 0.012F, T_ABYS, 1, 1, 1, aTorso, false);
                    drawSegBar(ps, vc,  0.00F, 0.96F, -0.16F,  0.00F, 0.44F, -0.34F, 0.032F, 0.024F, 0.012F, 0.012F, T_ABYS, 1, 1, 1, aTorso, false);
                    drawSegBar(ps, vc,  0.12F, 0.96F, -0.16F,  0.28F, 0.54F, -0.34F, 0.032F, 0.024F, 0.012F, 0.012F, T_ABYS, 1, 1, 1, aTorso, false);
                }
            } else {
                drawBox(ps, vc, -0.024F, 0.89F, 0.172F, 0.024F, 0.97F, 0.184F, T_WHITE, acc[0], acc[1], acc[2], aTorso * 0.92F, true);
            }
        }

        if (!emissive && aShldr > 0.02F) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                ps.pushPose();
                ps.translate(sgn * 0.290F, 0.99F, 0.0F);
                ps.mulPose(Axis.ZP.rotationDegrees(sgn * -16.0F));
                drawBox(ps, vc, -0.120F, -0.05F, -0.140F, 0.120F, 0.05F, 0.140F, T_ARMOR, 1, 0.98F, 1, aShldr, false);
                drawBox(ps, vc, -0.08F + sgn * 0.03F, 0.05F, -0.115F, 0.08F + sgn * 0.06F, 0.105F, 0.115F, T_GOLD, 0.96F, 0.84F, 0.58F, aShldr, false);
                ps.popPose();
            }
        }

        if (aHead > 0.02F || (emissive && eyeBoost > 1.1F)) {
            ps.pushPose();
            ps.translate(0.0F, 1.09F, 0.02F);
            ps.mulPose(Axis.YP.rotationDegrees(headYaw));
            ps.mulPose(Axis.XP.rotationDegrees(headPitch));
            if (!emissive && aHead > 0.02F) {
                boolean pale = (school == 1 || school == 3);
                int[] mT = pale ? T_BONE : T_ARMOR;
                if (school == 10) {
                    drawBox(ps, vc, -0.102F, 0.08F, -0.092F, 0.016F, 0.32F, 0.098F, mT, 1, 1, 1, aHead, false);
                } else {
                    drawBox(ps, vc, -0.102F, 0.09F, -0.092F, 0.102F, 0.32F, 0.098F, mT, 1, 1, 1, aHead, false);
                    drawBox(ps, vc, -0.056F, 0.00F, -0.060F, 0.056F, 0.10F, 0.104F, school == 5 ? T_GOLD : mT, 1, 1, 1, aHead, false);
                }
                emitCrown(ps, vc, school, aHead);
            }
            if (emissive && school != 5) {
                float ea = Mth.clamp(Math.max(aHead, 0.48F) * eyeBoost, 0.0F, 1.0F);
                if (school == 0 || school == 10) {
                    float ex = school == 0 ? 0.0F : 0.056F;
                    drawBox(ps, vc, ex - 0.028F, 0.165F, 0.098F, ex + 0.028F, 0.212F, 0.118F, T_WHITE, acc[0], acc[1], acc[2], ea, true);
                } else if (school == 8) {
                    drawBox(ps, vc, -0.018F, 0.125F, 0.100F, 0.018F, 0.242F, 0.120F, T_WHITE, acc[0], acc[1], acc[2], ea, true);
                } else {
                    drawBox(ps, vc, -0.080F, 0.168F, 0.098F, -0.032F, 0.200F, 0.116F, T_WHITE, acc[0], acc[1], acc[2], ea, true);
                    drawBox(ps, vc,  0.032F, 0.168F, 0.098F,  0.080F, 0.200F, 0.116F, T_WHITE, acc[0], acc[1], acc[2], ea, true);
                }
            }
            ps.popPose();
        }

        // 右臂 + 主武器（零脱手硬偏置，握点严丝合缝穿掌心）
        if (aArm > 0.02F || aHand > 0.02F || (school != 9 && aWeapon > 0.02F)) {
            ps.pushPose();
            ps.translate(-0.320F, 0.94F, 0.02F);
            ps.mulPose(Axis.ZP.rotationDegrees(rShZ));
            ps.mulPose(Axis.YP.rotationDegrees(rShY));
            ps.mulPose(Axis.XP.rotationDegrees(rShX));
            if (!emissive && aArm > 0.02F) {
                drawBox(ps, vc, -0.056F, -0.26F, -0.056F, 0.056F, 0.0F, 0.056F, T_ARMOR, 1, 0.98F, 1, aArm, false);
            }
            ps.translate(0.0F, -0.30F, 0.0F);
            ps.mulPose(Axis.XP.rotationDegrees(rElX));
            if (!emissive && aArm > 0.02F) {
                drawBox(ps, vc, -0.048F, -0.25F, -0.048F, 0.048F, 0.0F, 0.048F, T_GOLD, 0.96F, 0.84F, 0.58F, aArm, false);
            }
            ps.translate(0.0F, -0.29F, 0.0F);
            if (!emissive && aHand > 0.02F) {
                emitHand(ps, vc, aHand, closed);
            }
            if (school != 9 && aWeapon > 0.02F) {
                ps.pushPose();
                ps.mulPose(Axis.XP.rotationDegrees(wRotX));
                ps.mulPose(Axis.YP.rotationDegrees(wRotY));
                ps.mulPose(Axis.ZP.rotationDegrees(wRotZ));
                emitWeapon(ps, vc, school, aWeapon, emissive);
                ps.popPose();
            }
            ps.popPose();
        }

        // 左臂 + 左手（烈风持反手短刀）
        if (aArm > 0.02F || ((school == 9 || school == 6) && aWeapon > 0.02F)) {
            ps.pushPose();
            ps.translate(0.320F, 0.94F, 0.02F);
            ps.mulPose(Axis.ZP.rotationDegrees(lShZ));
            ps.mulPose(Axis.YP.rotationDegrees(lShY));
            ps.mulPose(Axis.XP.rotationDegrees(lShX));
            if (!emissive && aArm > 0.02F) {
                drawBox(ps, vc, -0.056F, -0.26F, -0.056F, 0.056F, 0.0F, 0.056F, T_ARMOR, 1, 0.98F, 1, aArm, false);
            }
            ps.translate(0.0F, -0.30F, 0.0F);
            ps.mulPose(Axis.XP.rotationDegrees(lElX));
            if (!emissive && aArm > 0.02F) {
                drawBox(ps, vc, -0.048F, -0.25F, -0.048F, 0.048F, 0.0F, 0.048F, T_GOLD, 0.96F, 0.84F, 0.58F, aArm, false);
            }
            ps.translate(0.0F, -0.29F, 0.0F);
            if (!emissive && aArm > 0.02F) {
                emitHand(ps, vc, aArm, (school == 9 || school == 6) ? 0.88F : 0.30F);
            }
            if (school == 6 && aWeapon > 0.02F) {
                ps.pushPose();
                ps.mulPose(Axis.XP.rotationDegrees(138.0F));
                ps.mulPose(Axis.YP.rotationDegrees(-18.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-24.0F));
                ps.scale(0.72F, 0.72F, 0.72F);
                emitWeapon(ps, vc, 6, aWeapon, emissive);
                ps.popPose();
            }
            ps.popPose();
        }

        // 荒野反曲弓：FK 显式连接持弓左手 & 拉弦右手
        if (school == 9 && aWeapon > 0.02F) {
            float[] pGrip = armHandPos(0.320F, 0.94F, 0.02F, lShX, lShY, lShZ, lElX);
            if (bowAttack) {
                float[] pDraw = armHandPos(-0.320F, 0.94F, 0.02F, rShX, rShY, rShZ, rElX);
                emitWildBowAtFrame(ps, vc, pGrip, pDraw, aWeapon, emissive);
            } else {
                emitWildBowAtFrame(ps, vc, pGrip, null, aWeapon, emissive);
            }
        }
        ps.popPose();
    }

    private static void emitWildBowAtFrame(PoseStack ps, VertexConsumer vc, float[] pGrip, float[] pDraw, float a, boolean emissive) {
        float fx = 0, fy = 0.16F, fz = 0.98F;
        float ux = 0, uy = 0.98F, uz = -0.16F;
        if (pDraw != null) {
            float dx = pGrip[0] - pDraw[0], dy = pGrip[1] - pDraw[1], dz = pGrip[2] - pDraw[2];
            float dl = Math.max(1.0E-4F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
            fx = dx / dl; fy = dy / dl; fz = dz / dl;
            ux = 0; uy = 1; uz = 0;
        }
        float[] px = {0.00F, 0.14F, 0.04F, 0.20F};
        float[] py = {0.14F, 0.44F, 0.78F, 1.00F};
        float[] tipU = new float[3], tipD = new float[3];
        if (!emissive) {
            drawSegBar(ps, vc, pGrip[0] - ux * 0.14F, pGrip[1] - uy * 0.14F, pGrip[2] - uz * 0.14F,
                    pGrip[0] + ux * 0.14F, pGrip[1] + uy * 0.14F, pGrip[2] + uz * 0.14F,
                    0.036F, 0.036F, 0.036F, 0.036F, T_GOLD, 0.94F, 0.82F, 0.50F, a, false);
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                for (int i = 0; i < 3; i++) {
                    float x0 = pGrip[0] + fx * px[i] + ux * (py[i] * sgn);
                    float y0 = pGrip[1] + fy * px[i] + uy * (py[i] * sgn);
                    float z0 = pGrip[2] + fz * px[i] + uz * (py[i] * sgn);
                    float x1 = pGrip[0] + fx * px[i + 1] + ux * (py[i + 1] * sgn);
                    float y1 = pGrip[1] + fy * px[i + 1] + uy * (py[i + 1] * sgn);
                    float z1 = pGrip[2] + fz * px[i + 1] + uz * (py[i + 1] * sgn);
                    drawSegBar(ps, vc, x0, y0, z0, x1, y1, z1, 0.032F - i * 0.004F, 0.026F, 0.028F - i * 0.004F, 0.022F,
                            T_WOOD, 0.92F, 0.84F, 0.72F, a, false);
                }
                float[] dst = sgn > 0 ? tipU : tipD;
                dst[0] = pGrip[0] + fx * 0.18F + ux * sgn;
                dst[1] = pGrip[1] + fy * 0.18F + uy * sgn;
                dst[2] = pGrip[2] + fz * 0.18F + uz * sgn;
            }
            if (pDraw == null) {
                drawSegBar(ps, vc, tipU[0], tipU[1], tipU[2], tipD[0], tipD[1], tipD[2],
                        0.012F, 0.012F, 0.012F, 0.012F, T_WHITE, 0.86F, 0.98F, 0.78F, a, false);
            } else {
                drawSegBar(ps, vc, tipU[0], tipU[1], tipU[2], pDraw[0], pDraw[1], pDraw[2],
                        0.012F, 0.012F, 0.012F, 0.012F, T_WHITE, 0.86F, 0.98F, 0.78F, a, false);
                drawSegBar(ps, vc, tipD[0], tipD[1], tipD[2], pDraw[0], pDraw[1], pDraw[2],
                        0.012F, 0.012F, 0.012F, 0.012F, T_WHITE, 0.86F, 0.98F, 0.78F, a, false);
                float ax = (pGrip[0] - pDraw[0]), ay = (pGrip[1] + 0.055F - pDraw[1]), az = (pGrip[2] - pDraw[2]);
                float al = Math.max(1.0E-4F, Mth.sqrt(ax * ax + ay * ay + az * az));
                ax /= al; ay /= al; az /= al;
                drawSegBar(ps, vc, pDraw[0], pDraw[1], pDraw[2], pDraw[0] + ax * (al + 0.34F), pDraw[1] + ay * (al + 0.34F), pDraw[2] + az * (al + 0.34F),
                        0.016F, 0.016F, 0.016F, 0.016F, T_WOOD, 0.92F, 0.84F, 0.72F, a, false);
            }
        } else if (pDraw != null) {
            float[] acc = ACCENT_RGB[9];
            float ax = (pGrip[0] - pDraw[0]), ay = (pGrip[1] + 0.055F - pDraw[1]), az = (pGrip[2] - pDraw[2]);
            float al = Math.max(1.0E-4F, Mth.sqrt(ax * ax + ay * ay + az * az));
            ax /= al; ay /= al; az /= al;
            float bx = pDraw[0] + ax * (al + 0.34F), by = pDraw[1] + ay * (al + 0.34F), bz = pDraw[2] + az * (al + 0.34F);
            drawSegBar(ps, vc, bx, by, bz, bx + ax * 0.28F, by + ay * 0.28F, bz + az * 0.28F,
                    0.052F, 0.022F, 0.004F, 0.004F, T_WHITE, acc[0], acc[1], acc[2], a, true);
        }
    }

    private static void emitCrown(PoseStack ps, VertexConsumer vc, int school, float a) {
        switch (school) {
            case 0 -> {
                for (int i = 0; i < 4; i++) {
                    float a0 = (18.0F + i * 38.0F) * Mth.DEG_TO_RAD;
                    float a1 = (18.0F + (i + 0.80F) * 38.0F) * Mth.DEG_TO_RAD;
                    drawSegBar(ps, vc, Mth.cos(a0) * 0.22F, 0.24F + Mth.sin(a0) * 0.22F, -0.02F,
                            Mth.cos(a1) * 0.22F, 0.24F + Mth.sin(a1) * 0.22F, -0.02F, 0.032F, 0.024F, 0.032F, 0.024F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                }
            }
            case 1 -> {
                drawSegBar(ps, vc, -0.075F, 0.30F, 0, -0.16F, 0.56F, -0.14F, 0.034F, 0.028F, 0.012F, 0.012F, T_BONE, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.000F, 0.30F, 0,  0.00F, 0.66F, -0.14F, 0.034F, 0.028F, 0.012F, 0.012F, T_BONE, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.075F, 0.30F, 0,  0.16F, 0.56F, -0.14F, 0.034F, 0.028F, 0.012F, 0.012F, T_BONE, 1, 1, 1, a, false);
            }
            case 2 -> {
                drawSegBar(ps, vc, -0.08F, 0.30F, 0, -0.25F, 0.60F, -0.14F, 0.044F, 0.034F, 0.016F, 0.016F, T_ARMOR, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.08F, 0.30F, 0,  0.25F, 0.60F, -0.14F, 0.044F, 0.034F, 0.016F, 0.016F, T_ARMOR, 1, 1, 1, a, false);
            }
            case 3 -> drawSegBar(ps, vc, 0, 0.31F, 0.02F, 0, 0.60F, -0.04F, 0.042F, 0.030F, 0.014F, 0.014F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
            case 4 -> {
                drawSegBar(ps, vc, -0.08F, 0.30F, 0, -0.15F, 0.54F, -0.04F, 0.034F, 0.024F, 0.010F, 0.010F, T_BONE, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.00F, 0.30F, 0,  0.00F, 0.70F, -0.04F, 0.034F, 0.024F, 0.010F, 0.010F, T_BONE, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.08F, 0.30F, 0,  0.15F, 0.54F, -0.04F, 0.034F, 0.024F, 0.010F, 0.010F, T_BONE, 1, 1, 1, a, false);
            }
            case 5 -> {
                drawBox(ps, vc, -0.112F, 0.155F, -0.02F, 0.112F, 0.228F, 0.112F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                drawBox(ps, vc, -0.044F, 0.36F, -0.044F, 0.044F, 0.52F, 0.044F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
            }
            case 6 -> {
                drawSegBar(ps, vc, -0.08F, 0.28F, -0.02F, -0.32F, 0.56F, -0.20F, 0.038F, 0.020F, 0.014F, 0.012F, T_BONE, 1, 1, 1, a, false);
                drawSegBar(ps, vc,  0.08F, 0.28F, -0.02F,  0.32F, 0.56F, -0.20F, 0.038F, 0.020F, 0.014F, 0.012F, T_BONE, 1, 1, 1, a, false);
            }
            case 7 -> {
                drawSegBar(ps, vc, -0.08F, 0.30F, 0, -0.15F, 0.58F, -0.06F, 0.036F, 0.026F, 0.012F, 0.012F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                drawSegBar(ps, vc,  0.00F, 0.30F, 0,  0.00F, 0.70F, -0.06F, 0.036F, 0.026F, 0.012F, 0.012F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                drawSegBar(ps, vc,  0.08F, 0.30F, 0,  0.15F, 0.58F, -0.06F, 0.036F, 0.026F, 0.012F, 0.012F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
            }
            case 8 -> drawSegBar(ps, vc, 0, 0.31F, 0, 0, 0.62F, -0.16F, 0.038F, 0.026F, 0.012F, 0.012F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
            case 9 -> {
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    drawSegBar(ps, vc, sgn * 0.07F, 0.31F, -0.02F, sgn * 0.22F, 0.48F, -0.05F, 0.032F, 0.026F, 0.026F, 0.022F, T_WOOD, 0.96F, 0.84F, 0.58F, a, false);
                    drawSegBar(ps, vc, sgn * 0.22F, 0.48F, -0.05F, sgn * 0.34F, 0.70F, -0.08F, 0.026F, 0.022F, 0.014F, 0.014F, T_WOOD, 0.96F, 0.84F, 0.58F, a, false);
                    drawSegBar(ps, vc, sgn * 0.22F, 0.48F, -0.05F, sgn * 0.26F, 0.62F,  0.08F, 0.022F, 0.018F, 0.010F, 0.010F, T_WOOD, 0.96F, 0.84F, 0.58F, a, false);
                }
            }
            default -> drawSegBar(ps, vc, -0.08F, 0.32F, 0, -0.20F, 0.56F, -0.08F, 0.036F, 0.024F, 0.014F, 0.012F, T_ARMOR, 1, 1, 1, a, false);
        }
    }

    private static void emitWeapon(PoseStack ps, VertexConsumer vc, int school, float a, boolean emissive) {
        float[] acc = ACCENT_RGB[school];
        switch (school) {
            case 0 -> { // 魔法：粗方暗钢杖 + 6 段单圈空心星环
                if (!emissive) {
                    drawBox(ps, vc, -0.028F, -0.82F, -0.028F, 0.028F, 0.72F, 0.028F, T_DARKM, 0.86F, 0.88F, 0.96F, a, false);
                    drawSegBar(ps, vc, 0, 0.70F, 0, -0.22F, 0.88F, 0, 0.028F, 0.024F, 0.020F, 0.018F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                    drawSegBar(ps, vc, 0, 0.70F, 0,  0.22F, 0.88F, 0, 0.028F, 0.024F, 0.020F, 0.018F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                    for (int i = 0; i < 6; i++) {
                        float a0 = Mth.TWO_PI * i / 6.0F, a1 = Mth.TWO_PI * (i + 0.84F) / 6.0F;
                        drawSegBar(ps, vc, Mth.cos(a0) * 0.28F, 1.12F + Mth.sin(a0) * 0.28F, 0,
                                Mth.cos(a1) * 0.28F, 1.12F + Mth.sin(a1) * 0.28F, 0, 0.026F, 0.020F, 0.026F, 0.020F, T_GOLD, 0.96F, 0.84F, 0.58F, a, false);
                    }
                } else {
                    drawBox(ps, vc, -0.072F, 1.048F, -0.068F, 0.072F, 1.192F, 0.068F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 1 -> { // 死灵：3 段硬朗折角大挖空新月粗镰
                if (!emissive) {
                    drawSegBar(ps, vc, 0, -0.82F, 0, 0.02F, 0.36F, 0, 0.028F, 0.028F, 0.026F, 0.026F, T_DARKM, 0.80F, 0.78F, 0.88F, a, false);
                    drawSegBar(ps, vc, 0.02F, 0.36F, 0, -0.04F, 1.24F, 0, 0.026F, 0.026F, 0.026F, 0.026F, T_DARKM, 0.80F, 0.78F, 0.88F, a, false);
                    drawBox(ps, vc, -0.08F, 1.18F, -0.048F, 0.05F, 1.32F, 0.048F, T_GOLD, 0.94F, 0.82F, 0.56F, a, false);
                    drawSegBar(ps, vc, 0.04F, 1.25F, 0, 0.30F, 1.34F, 0, 0.036F, 0.022F, 0.012F, 0.012F, T_BONE, 1, 1, 1, a, false);
                    drawSegBar(ps, vc, -0.04F, 1.26F, 0, -0.54F, 1.36F, 0, 0.036F, 0.024F, 0.032F, 0.020F, T_METAL, 0.68F, 0.70F, 0.82F, a, false);
                    drawSegBar(ps, vc, -0.54F, 1.36F, 0, -0.98F, 0.90F, 0, 0.032F, 0.022F, 0.026F, 0.020F, T_METAL, 0.68F, 0.70F, 0.82F, a, false);
                    drawSegBar(ps, vc, -0.98F, 0.90F, 0, -0.94F, 0.22F, 0, 0.026F, 0.020F, 0.014F, 0.014F, T_METAL, 0.68F, 0.70F, 0.82F, a, false);
                } else {
                    drawSegBar(ps, vc, -0.06F, 1.12F, 0, -0.50F, 1.16F, 0, 0.026F, 0.014F, 0.022F, 0.012F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                    drawSegBar(ps, vc, -0.50F, 1.16F, 0, -0.94F, 0.22F, 0, 0.022F, 0.012F, 0.010F, 0.008F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 2 -> { // 下界：厚黑方脊 + 熔火双翼巨剑
                if (!emissive) {
                    drawBox(ps, vc, -0.034F, -0.52F, -0.032F, 0.034F, 0.02F, 0.032F, T_DARKM, 0.52F, 0.44F, 0.56F, a, false);
                    drawBox(ps, vc, -0.34F, 0.0F, -0.048F, 0.34F, 0.12F, 0.048F, T_GOLD, 0.94F, 0.80F, 0.48F, a, false);
                    drawSegBar(ps, vc, 0, 0.12F, 0, 0, 1.46F, 0, 0.052F, 0.036F, 0.012F, 0.012F, T_ARMOR, 0.52F, 0.44F, 0.56F, a, false);
                } else {
                    drawSegBar(ps, vc, -0.13F, 0.16F, 0, -0.07F, 1.38F, 0, 0.036F, 0.014F, 0.010F, 0.010F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                    drawSegBar(ps, vc,  0.13F, 0.16F, 0,  0.07F, 1.38F, 0, 0.036F, 0.014F, 0.010F, 0.010F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 3 -> { // 灾厄：粗弧下垂倒钩战斧
                if (!emissive) {
                    drawBox(ps, vc, -0.030F, -0.78F, -0.030F, 0.030F, 1.44F, 0.030F, T_DARKM, 0.80F, 0.82F, 0.92F, a, false);
                    drawBox(ps, vc, -0.064F, 0.84F, -0.056F, 0.064F, 1.24F, 0.056F, T_GOLD, 0.94F, 0.80F, 0.50F, a, false);
                    drawSegBar(ps, vc, 0.06F, 1.06F, 0, 0.34F, 1.18F, 0, 0.064F, 0.028F, 0.014F, 0.014F, T_METAL, 0.88F, 0.90F, 0.96F, a, false);
                    drawSegBar(ps, vc, -0.06F, 1.18F, 0, -0.54F, 1.26F, 0, 0.044F, 0.024F, 0.034F, 0.020F, T_METAL, 0.88F, 0.90F, 0.96F, a, false);
                    drawSegBar(ps, vc, -0.06F, 0.88F, 0, -0.52F, 0.52F, 0, 0.044F, 0.024F, 0.030F, 0.018F, T_METAL, 0.88F, 0.90F, 0.96F, a, false);
                    drawSegBar(ps, vc, -0.54F, 1.26F, 0, -0.64F, 0.84F, 0, 0.056F, 0.022F, 0.054F, 0.022F, T_METAL, 0.88F, 0.90F, 0.96F, a, false);
                } else {
                    drawSegBar(ps, vc, -0.68F, 1.24F, 0, -0.52F, 0.36F, 0, 0.022F, 0.014F, 0.016F, 0.012F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 4 -> { // 霜冻：深暗蓝钢长杆 + 宽菱形阶梯冰尖
                if (!emissive) {
                    drawBox(ps, vc, -0.028F, -0.92F, -0.028F, 0.028F, 0.62F, 0.028F, T_DARKM, 0.92F, 0.96F, 1, a, false);
                    drawBox(ps, vc, -0.18F, 0.58F, -0.044F, 0.18F, 0.70F, 0.044F, T_GOLD, 0.92F, 0.84F, 0.60F, a, false);
                    drawBox(ps, vc, -0.048F, 0.70F, -0.056F, 0.048F, 1.24F, 0.056F, T_BONE, 0.88F, 0.96F, 1, a, false);
                } else {
                    drawSegBar(ps, vc, 0, 0.66F, 0, 0, 1.06F, 0, 0.135F, 0.044F, 0.165F, 0.048F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                    drawSegBar(ps, vc, 0, 1.06F, 0, 0, 1.76F, 0, 0.145F, 0.042F, 0.008F, 0.008F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 5 -> { // 占卜：单根粗金吊杆大留空天秤
                if (!emissive) {
                    drawBox(ps, vc, -0.030F, -0.78F, -0.030F, 0.030F, 1.38F, 0.030F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                    drawSegBar(ps, vc, -0.52F, 1.04F, 0, 0.52F, 1.24F, 0, 0.030F, 0.030F, 0.030F, 0.030F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                    drawBox(ps, vc, -0.50F, 0.50F, -0.020F, -0.46F, 1.05F, 0.020F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                    drawBox(ps, vc,  0.46F, 0.70F, -0.020F,  0.50F, 1.23F, 0.020F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                    drawBox(ps, vc, -0.64F, 0.45F, -0.14F, -0.32F, 0.52F, 0.14F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                    drawBox(ps, vc,  0.32F, 0.65F, -0.14F,  0.64F, 0.72F, 0.14F, T_GOLD, 0.96F, 0.82F, 0.52F, a, false);
                } else {
                    drawBox(ps, vc, -0.555F, 0.52F, -0.075F, -0.405F, 0.69F, 0.075F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 6 -> { // 烈风：2 段硬朗折角弯刀
                if (!emissive) {
                    drawBox(ps, vc, -0.14F, 0.0F, -0.036F, 0.14F, 0.06F, 0.036F, T_GOLD, 0.94F, 0.82F, 0.56F, a, false);
                    drawSegBar(ps, vc, 0, 0.06F, 0, 0.18F, 0.68F, 0, 0.044F, 0.016F, 0.036F, 0.014F, T_METAL, 0.88F, 0.92F, 0.98F, a, false);
                    drawSegBar(ps, vc, 0.18F, 0.68F, 0, 0.48F, 1.24F, 0, 0.036F, 0.014F, 0.010F, 0.010F, T_METAL, 0.88F, 0.92F, 0.98F, a, false);
                } else {
                    drawSegBar(ps, vc, 0.05F, 0.08F, 0, 0.50F, 1.22F, 0, 0.016F, 0.010F, 0.008F, 0.008F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 7 -> { // 风暴：宽镂空双极电弧战锤
                if (!emissive) {
                    drawBox(ps, vc, -0.032F, -0.82F, -0.032F, 0.032F, 0.80F, 0.032F, T_DARKM, 0.82F, 0.86F, 0.94F, a, false);
                    drawBox(ps, vc, -0.44F, 0.78F, -0.042F, 0.44F, 0.86F, 0.042F, T_GOLD, 0.96F, 0.84F, 0.54F, a, false);
                    drawBox(ps, vc, -0.44F, 1.20F, -0.042F, 0.44F, 1.28F, 0.042F, T_GOLD, 0.96F, 0.84F, 0.54F, a, false);
                    for (int sgn = -1; sgn <= 1; sgn += 2) {
                        drawBox(ps, vc, sgn * 0.27F - 0.062F, 0.78F, -0.095F, sgn * 0.27F + 0.062F, 1.28F, 0.095F, T_METAL, 0.68F, 0.74F, 0.88F, a, false);
                        drawSegBar(ps, vc, sgn * 0.30F, 1.03F, 0, sgn * 0.56F, 1.03F, 0, 0.145F, 0.092F, 0.042F, 0.058F, T_GOLD, 0.96F, 0.84F, 0.54F, a, false);
                    }
                    drawSegBar(ps, vc, 0, 1.28F, 0, 0, 1.62F, 0, 0.038F, 0.028F, 0.010F, 0.010F, T_GOLD, 0.96F, 0.84F, 0.54F, a, false);
                } else {
                    drawSegBar(ps, vc, -0.18F, 1.03F, 0, 0.0F, 1.14F, 0, 0.028F, 0.026F, 0.026F, 0.024F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                    drawSegBar(ps, vc, 0.0F, 1.14F, 0, 0.18F, 0.96F, 0, 0.026F, 0.024F, 0.024F, 0.022F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            case 8 -> { // 深渊：超宽锚型横托 + 大间距三齿海皇戟
                if (!emissive) {
                    drawBox(ps, vc, -0.030F, -0.88F, -0.030F, 0.030F, 0.78F, 0.030F, T_DARKM, 0.78F, 0.86F, 1, a, false);
                    drawBox(ps, vc, -0.40F, 0.76F, -0.048F, 0.40F, 0.88F, 0.048F, T_GOLD, 0.94F, 0.80F, 0.50F, a, false);
                    for (int sgn = -1; sgn <= 1; sgn += 2) {
                        drawSegBar(ps, vc, sgn * 0.38F, 0.82F, 0, sgn * 0.46F, 1.44F, 0, 0.046F, 0.032F, 0.016F, 0.016F, T_ABYS, 0.70F, 0.86F, 1, a, false);
                        drawSegBar(ps, vc, sgn * 0.38F, 0.80F, 0, sgn * 0.56F, 0.68F, 0, 0.036F, 0.024F, 0.012F, 0.012F, T_GOLD, 0.94F, 0.80F, 0.50F, a, false);
                    }
                } else {
                    drawSegBar(ps, vc, 0, 0.88F, 0, 0, 1.70F, 0, 0.056F, 0.032F, 0.012F, 0.012F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
            default -> { // 虚空：厚错位裂隙双刃
                if (!emissive) {
                    drawSegBar(ps, vc, -0.19F, 0.04F, 0, 0.19F, 0.12F, 0, 0.032F, 0.028F, 0.032F, 0.028F, T_GOLD, 0.90F, 0.80F, 0.56F, a, false);
                    drawSegBar(ps, vc, -0.11F, 0.10F, 0, -0.09F, 1.24F, 0, 0.062F, 0.020F, 0.016F, 0.014F, T_ARMOR, 0.52F, 0.44F, 0.68F, a, false);
                    drawSegBar(ps, vc,  0.12F, 0.24F, 0,  0.12F, 1.54F, 0, 0.062F, 0.020F, 0.016F, 0.014F, T_METAL, 0.76F, 0.64F, 0.94F, a, false);
                } else {
                    drawSegBar(ps, vc, 0.01F, 0.18F, 0, 0.02F, 1.32F, 0, 0.022F, 0.014F, 0.014F, 0.010F, T_WHITE, acc[0], acc[1], acc[2], a, true);
                }
            }
        }
    }

    private static void emitHand(PoseStack ps, VertexConsumer vc, float a, float closed) {
        // MC 整体方掌 + 整体并指块 + 粗拇指块（仅 3 块）
        drawBox(ps, vc, -0.056F, -0.064F, -0.042F, 0.056F, 0.048F, 0.042F, T_BONE, 0.96F, 0.94F, 1, a, false);
        float curl = closed * 78.0F + (1.0F - closed) * 12.0F;
        ps.pushPose();
        ps.translate(0.0F, -0.062F, 0.0F);
        ps.mulPose(Axis.XP.rotationDegrees(curl));
        drawBox(ps, vc, -0.052F, -0.088F, -0.026F, 0.052F, 0.0F, 0.026F, T_BONE, 0.96F, 0.94F, 1, a, false);
        ps.popPose();
        ps.pushPose();
        ps.translate(0.054F, -0.020F, 0.022F);
        ps.mulPose(Axis.ZP.rotationDegrees(-30.0F));
        ps.mulPose(Axis.XP.rotationDegrees(curl * 0.65F));
        drawBox(ps, vc, -0.020F, -0.056F, -0.020F, 0.020F, 0.0F, 0.020F, T_BONE, 0.96F, 0.94F, 1, a, false);
        ps.popPose();
    }

    private static void emitCatchShards(PoseStack ps, VertexConsumer vc, int school, float t) {
        float[] acc = ACCENT_RGB[school];
        float fade = 1.0F - t;
        for (int i = 0; i < 3; i++) {
            float sx = -0.28F + (i - 1.0F) * 0.10F;
            float sy = 0.72F - t * (0.28F + i * 0.08F);
            float sz = 0.24F + (i == 1 ? 0.04F : -0.04F);
            drawBox(ps, vc, sx - 0.022F, sy - 0.022F, sz - 0.022F, sx + 0.022F, sy + 0.022F, sz + 0.022F,
                    T_GOLD, i == 1 ? acc[0] : 0.95F, i == 1 ? acc[1] : 0.82F, i == 1 ? acc[2] : 0.50F, fade, false);
        }
    }

    private static void emitBrokenHalo(PoseStack ps, VertexConsumer vc, float radius, float a) {
        for (int i = 0; i < 5; i++) {
            float a0 = (-68.0F + 196.0F * (i / 5.0F)) * Mth.DEG_TO_RAD;
            float a1 = (-68.0F + 196.0F * ((i + 0.82F) / 5.0F)) * Mth.DEG_TO_RAD;
            drawSegBar(ps, vc, Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0,
                    Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0, 0.028F, 0.020F, 0.028F, 0.020F, T_RING, 0.96F, 0.84F, 0.58F, a, false);
        }
    }

    // 按 16 texels/block 动态居中裁切子 UV（确保严格原版粗像素密度）
    private static float[] dynUv(int[] tile, float spanU, float spanV) {
        if (tile == T_WHITE) {
            return new float[]{0.515F, 0.265F, 0.735F, 0.485F};
        }
        float pw = Mth.clamp(spanU * 16.0F, 2.0F, 14.0F);
        float ph = Mth.clamp(spanV * 16.0F, 2.0F, 14.0F);
        float cx = tile[0] * 16.0F + 8.0F;
        float cy = tile[1] * 16.0F + 8.0F;
        return new float[]{(cx - pw * 0.5F) / 64.0F, (cy - ph * 0.5F) / 64.0F,
                           (cx + pw * 0.5F) / 64.0F, (cy + ph * 0.5F) / 64.0F};
    }

    private static void drawSegBar(PoseStack ps, VertexConsumer vc,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float r0w, float r0t, float r1w, float r1t,
                                   int[] tile, float r, float g, float b, float a, boolean emissive) {
        if (a <= 0.015F) return;
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4F) return;
        float ax = dx / len, ay = dy / len, az = dz / len;
        float ux = 0.0F, uy = 0.0F, uz = 1.0F;
        if (Math.abs(az) > 0.92F) { ux = 1.0F; uz = 0.0F; }
        float bx = ay * uz - az * uy, by = az * ux - ax * uz, bz = ax * uy - ay * ux;
        float bl = Mth.sqrt(bx * bx + by * by + bz * bz);
        bx /= bl; by /= bl; bz /= bl;
        float vx = by * az - bz * ay, vy = bz * ax - bx * az, vz = bx * ay - by * ax;
        Matrix4f mat = ps.last().pose();
        Matrix3f nrm = ps.last().normal();
        float[][] c0 = new float[4][3];
        float[][] c1 = new float[4][3];
        float[] sx = {1, -1, -1, 1}, sy = {1, 1, -1, -1};
        for (int k = 0; k < 4; k++) {
            c0[k][0] = x0 + bx * (sx[k] * r0w) + vx * (sy[k] * r0t);
            c0[k][1] = y0 + by * (sx[k] * r0w) + vy * (sy[k] * r0t);
            c0[k][2] = z0 + bz * (sx[k] * r0w) + vz * (sy[k] * r0t);
            c1[k][0] = x1 + bx * (sx[k] * r1w) + vx * (sy[k] * r1t);
            c1[k][1] = y1 + by * (sx[k] * r1w) + vy * (sy[k] * r1t);
            c1[k][2] = z1 + bz * (sx[k] * r1w) + vz * (sy[k] * r1t);
        }
        float[] uv = dynUv(tile, Math.max(r0w + r1w, r0t + r1t), len);
        int light = emissive ? FULL_BRIGHT : 0x00D000D0;
        for (int k = 0; k < 4; k++) {
            int kn = (k + 1) & 3;
            float sh = (k == 1) ? 0.78F : (k == 2 ? 0.86F : 1.0F);
            quad(vc, mat, nrm, c0[k], c0[kn], c1[kn], c1[k], uv, r * sh, g * sh, b * sh, a, light);
        }
    }

    private static void drawBox(PoseStack ps, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int[] tile, float r, float g, float b, float a, boolean emissive) {
        if (a <= 0.015F) return;
        Matrix4f mat = ps.last().pose();
        Matrix3f nrm = ps.last().normal();
        int light = emissive ? FULL_BRIGHT : 0x00D000D0;
        float sx = Math.abs(x1 - x0), sy = Math.abs(y1 - y0), sz = Math.abs(z1 - z0);
        float[] uvZ = dynUv(tile, sx, sy);
        float[] uvX = dynUv(tile, sz, sy);
        float[] uvY = dynUv(tile, sx, sz);
        float[] p000 = {x0, y0, z0}, p100 = {x1, y0, z0}, p110 = {x1, y1, z0}, p010 = {x0, y1, z0};
        float[] p001 = {x0, y0, z1}, p101 = {x1, y0, z1}, p111 = {x1, y1, z1}, p011 = {x0, y1, z1};
        quad(vc, mat, nrm, p001, p101, p111, p011, uvZ, r, g, b, a, light);
        quad(vc, mat, nrm, p100, p000, p010, p110, uvZ, r * 0.86F, g * 0.86F, b * 0.86F, a, light);
        quad(vc, mat, nrm, p000, p001, p011, p010, uvX, r * 0.82F, g * 0.82F, b * 0.82F, a, light);
        quad(vc, mat, nrm, p101, p100, p110, p111, uvX, r * 0.88F, g * 0.88F, b * 0.88F, a, light);
        quad(vc, mat, nrm, p011, p111, p110, p010, uvY, r * 1.00F, g * 1.00F, b * 1.00F, a, light);
        quad(vc, mat, nrm, p000, p100, p101, p001, uvY, r * 0.72F, g * 0.72F, b * 0.72F, a, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, Matrix3f nrm,
                             float[] a, float[] b, float[] c, float[] d,
                             float[] uv, float r, float g, float bl, float al, int light) {
        vc.vertex(mat, a[0], a[1], a[2]).color(r, g, bl, al).uv(uv[0], uv[3])
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nrm, 0, 1, 0).endVertex();
        vc.vertex(mat, b[0], b[1], b[2]).color(r, g, bl, al).uv(uv[2], uv[3])
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nrm, 0, 1, 0).endVertex();
        vc.vertex(mat, c[0], c[1], c[2]).color(r, g, bl, al).uv(uv[2], uv[1])
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nrm, 0, 1, 0).endVertex();
        vc.vertex(mat, d[0], d[1], d[2]).color(r, g, bl, al).uv(uv[0], uv[1])
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nrm, 0, 1, 0).endVertex();
    }
}
