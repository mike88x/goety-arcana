package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * V5.0b 普通万法掉落物三件套纯原生 3D 特效渲染中心（零 Mixin、零硬编译依赖）。
 * <ul>
 *   <li>《万法裁律聚晶》：蓄力扩张 6->18 格旋转星环 + 释放 32t 金紫裁决光柱与「律法抹除」爆发；</li>
 *   <li>《万法织律长袍》（纯 Curios body 饰品）：周身 1..3 枚「律法回响」派系星晶公转 + 无视 Boss 致死 18t 苍月鎏金护壁爆闪。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeLootVisualsFX {

    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");
    private static final ResourceLocation FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_edict_focus");
    private static final int FULL_BRIGHT = 0xF000F0;

    // VFX 图集网格：8x4（与 OmniforgeAttackVfx 严格对齐）
    private static final int T_RUNE_RING = 0;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_RUNE_BEAM = 22;

    // 11 派系RGB
    public static final float[][] SCHOOL_RGB = {
            {0.65F, 0.93F, 1.00F}, {0.38F, 0.88F, 0.62F}, {1.00F, 0.45F, 0.17F},
            {0.87F, 0.57F, 1.00F}, {0.38F, 0.87F, 1.00F}, {0.89F, 0.67F, 0.41F},
            {0.76F, 1.00F, 0.98F}, {0.98F, 0.93F, 0.51F}, {0.28F, 0.55F, 1.00F},
            {0.52F, 0.83F, 0.34F}, {0.68F, 0.37F, 1.00F}
    };

    private static final List<EdictBurst> BURSTS = new ArrayList<>();
    private static final List<ShieldFlash> SHIELDS = new ArrayList<>();
    private static int fxTick = 0;

    private static final class EdictBurst {
        final double x, y, z;
        final float maxRadius;
        final boolean fullErase;
        int age;
        final int maxAge;

        EdictBurst(double x, double y, double z, float maxRadius, boolean fullErase, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.fullErase = fullErase;
            this.maxAge = maxAge;
        }
    }

    private static final class ShieldFlash {
        final int entityId;
        int age;
        final int maxAge = 18;

        ShieldFlash(int entityId) {
            this.entityId = entityId;
        }
    }

    private OmniforgeLootVisualsFX() {
    }

    public static void triggerEdictBurst(double x, double y, double z, float radius, boolean fullErase) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, Mth.clamp(radius, 4.0F, 24.0F), fullErase, 32)));
    }

    public static void triggerRobeShield(int playerId) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> SHIELDS.add(new ShieldFlash(playerId)));
    }

    public static void triggerEchoWave(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 7.5F, false, 18)));
    }

    public static void clear() {
        BURSTS.clear();
        SHIELDS.clear();
    }

    private static boolean hasFocusTag(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item focus = ForgeRegistries.ITEMS.getValue(FOCUS_ID);
        if (focus != null && stack.is(focus)) return true;
        return stack.hasTag() && stack.getTag().toString().contains("omniforge_edict_focus");
    }

    /** 长袍现为纯 Curios body 饰品，通过服务端同步标记判定佩戴状态。 */
    private static boolean wearingRobe(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.robe_active")
                || player.getPersistentData().getInt("goetyarcana.robe_echo_mask") != 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null) return;
        fxTick++;
        for (Iterator<EdictBurst> it = BURSTS.iterator(); it.hasNext(); ) {
            EdictBurst b = it.next();
            if (++b.age >= b.maxAge) it.remove();
        }
        for (Iterator<ShieldFlash> it = SHIELDS.iterator(); it.hasNext(); ) {
            ShieldFlash s = it.next();
            if (++s.age >= s.maxAge) it.remove();
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        boolean anyPlayerEffect = false;
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            if (p.getPersistentData().getInt("goetyarcana.edict_charge") > 0
                    || wearingRobe(p)
                    || (p.isUsingItem() && hasFocusTag(p.getUseItem()))) {
                anyPlayerEffect = true;
                break;
            }
        }
        if (BURSTS.isEmpty() && SHIELDS.isEmpty() && !anyPlayerEffect) return;

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick();
        float time = fxTick + pt;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ps.pushPose();
        renderAllBatched(ps, buffers, mc, cam, pt, time);
        ps.popPose();
        buffers.endBatch(RenderType.entityTranslucentEmissive(ATLAS_TEX));
    }

    private static void renderAllBatched(PoseStack ps, MultiBufferSource buffers,
                                         Minecraft mc, Vec3 cam, float pt, float time) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        Matrix4f mat = ps.last().pose();

        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);

            int syncedCharge = p.getPersistentData().getInt("goetyarcana.edict_charge");
            int localUse = (p.isUsingItem() && hasFocusTag(p.getUseItem())) ? p.getTicksUsingItem() : 0;
            int charge = Math.max(syncedCharge, localUse);
            if (charge > 0) {
                float ratio = Mth.clamp(charge / 60.0F, 0.0F, 1.0F);
                float rad = Mth.lerp(ratio, 6.0F, 18.0F);
                boolean full = ratio >= 0.85F;
                float cr = full ? 1.0F : 0.78F;
                float cg = full ? 0.84F : 0.90F;
                float cb = full ? 0.42F : 1.0F;
                drawGroundTile(vc, mat, px, py + 0.08F, pz, rad, time * 0.035F, T_RUNE_RING, cr, cg, cb, 0.42F + 0.40F * ratio);
                drawGroundTile(vc, mat, px, py + 0.14F, pz, rad * 0.56F, -time * 0.06F, T_RUNE_RING, 0.88F, 0.74F, 1.0F, 0.55F * ratio);
                drawBeamColumn(vc, mat, px, py, pz, 0.45F + 0.65F * ratio, 5.5F + 10.0F * ratio, time * 0.08F,
                        full ? T_ERASURE_CURTAIN : T_RUNE_BEAM, cr, cg, cb, 0.45F + 0.35F * ratio);
            }

            int echoMask = p.getPersistentData().getInt("goetyarcana.robe_echo_mask") & 0x7FF;
            if (echoMask != 0) {
                int drawn = 0;
                int total = Math.min(3, Integer.bitCount(echoMask));
                for (int i = 0; i < 11 && drawn < 3; i++) {
                    if ((echoMask & (1 << i)) == 0) continue;
                    float ang = time * 0.09F + drawn * (Mth.TWO_PI / Math.max(1, total));
                    float ox = px + Mth.cos(ang) * 0.95F;
                    float oy = py + 1.15F + Mth.sin(time * 0.12F + drawn) * 0.14F;
                    float oz = pz + Mth.sin(ang) * 0.95F;
                    float[] rgb = SCHOOL_RGB[i];
                    drawDiamond(vc, mat, ox, oy, oz, 0.16F, T_RUNE_RING, rgb[0], rgb[1], rgb[2], 0.94F);
                    drawn++;
                }
            }
        }

        for (EdictBurst b : BURSTS) {
            float t = Mth.clamp((b.age + pt) / (float) b.maxAge, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - t) * (1.0F - t);
            float fade = 1.0F - t * t;
            float bx = (float) (b.x - cam.x);
            float by = (float) (b.y - cam.y + 0.10D);
            float bz = (float) (b.z - cam.z);
            float rad = Math.max(0.8F, b.maxRadius * ease);
            float cr = b.fullErase ? 1.0F : 0.76F;
            float cg = b.fullErase ? 0.80F : 0.92F;
            float cb = b.fullErase ? 0.40F : 1.0F;
            drawGroundTile(vc, mat, bx, by, bz, rad, time * 0.05F, T_RUNE_RING, cr, cg, cb, 0.88F * fade);
            drawBeamColumn(vc, mat, bx, by, bz, Math.max(0.4F, (b.fullErase ? 3.2F : 1.3F) * (1.0F - t * 0.65F)),
                    b.fullErase ? 28.0F : 10.0F, time * 0.10F,
                    b.fullErase ? T_ERASURE_CURTAIN : T_RUNE_BEAM, cr, cg, cb, 0.86F * fade);
        }

        for (ShieldFlash s : SHIELDS) {
            if (!(mc.level.getEntity(s.entityId) instanceof Player p)) continue;
            float t = Mth.clamp((s.age + pt) / (float) s.maxAge, 0.0F, 1.0F);
            float fade = 1.0F - t;
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);
            float rad = 1.35F + t * 1.45F;
            drawGroundTile(vc, mat, px, py + 0.12F, pz, rad, -time * 0.08F, T_RUNE_RING, 1.0F, 0.90F, 0.56F, 0.92F * fade);
            drawBeamColumn(vc, mat, px, py, pz, rad * 0.72F, 2.8F, time * 0.12F, T_RUNE_BEAM, 0.84F, 0.94F, 1.0F, 0.78F * fade);
        }
    }

    private static float tileU0(int tile) { return (tile % 8) / 8.0F; }
    private static float tileV0(int tile) { return (tile / 8) / 4.0F; }

    private static void drawGroundTile(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                       float half, float rot, int tile, float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        float co = Mth.cos(rot), si = Mth.sin(rot);
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        float[][] uvs = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(r, g, b, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
        for (int i = 3; i >= 0; i--) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(r, g, b, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        }
    }

    private static void drawBeamColumn(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                       float radius, float height, float rot, int tile,
                                       float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        int sides = 6;
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * (Mth.TWO_PI / sides);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / sides);
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(mat, x0, baseY, z0).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x1, baseY, z1).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x1, baseY + height, z1).color(r, g, b, a * 0.25F).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            vc.vertex(mat, x0, baseY + height, z0).color(r, g, b, a * 0.25F).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
    }

    private static void drawDiamond(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                    float s, int tile, float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        vc.vertex(mat, cx, cy + s, cz).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx + s, cy, cz).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx, cy - s, cz).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx - s, cy, cz).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, cx, cy + s, cz).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy, cz + s).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy - s, cz).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, cx, cy, cz - s).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
