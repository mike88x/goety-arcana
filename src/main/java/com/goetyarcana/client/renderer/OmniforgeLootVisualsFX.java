package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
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
 * V5.3 万法掉落物全系纯原生 3D 特效与三套独立 6.5s 升华演出中心（零 Mixin、零硬编译依赖）。
 * <p>完整兼容 V5.0/V5.1 全部入口并新增 V5.3：《万律加冕法袍》升华与十一御侍残影、
 * 《万法终敕聚晶》升华（第二拍骤切绯红震裂）、以血落款抹杀斩光与犯驾之罚反震波环。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeLootVisualsFX {

    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");
    private static final ResourceLocation ASCENSION_ICONS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_ascension_icons.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final ResourceLocation CORONATION_HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/coronation_robe_halo.png");

    private static final ResourceLocation FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_edict_focus");
    private static final ResourceLocation FINAL_FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "final_edict_focus");
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final int T_RUNE_RING = 0;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_RUNE_BEAM = 22;
    private static final int T_DOME_LATTICE = 24;

    public static final float[][] SCHOOL_RGB = {
            {0.65F, 0.93F, 1.00F}, {0.38F, 0.88F, 0.62F}, {1.00F, 0.45F, 0.17F},
            {0.87F, 0.57F, 1.00F}, {0.38F, 0.87F, 1.00F}, {0.89F, 0.67F, 0.41F},
            {0.76F, 1.00F, 0.98F}, {0.98F, 0.93F, 0.51F}, {0.28F, 0.55F, 1.00F},
            {0.52F, 0.83F, 0.34F}, {0.68F, 0.37F, 1.00F}
    };

    private static final List<EdictBurst> BURSTS = new ArrayList<>();
    private static final List<ShieldFlash> SHIELDS = new ArrayList<>();
    private static final List<PhantomCast> PHANTOMS = new ArrayList<>();

    private static final int ASCENSION_DURATION = 130; // 6.5s @ 20tps
    private static int ascensionMode = 0; // 0 = usurper, 1 = coronation robe, 2 = final edict focus
    private static int ascensionAge = -1;
    private static int fxTick = 0;

    private static final class EdictBurst {
        final double x, y, z;
        final float maxRadius;
        final int style; // 0 normal, 1 fullErase, 2 banishGold, 3 crimsonErase, 4 coronationPulse
        int age;
        final int maxAge;

        EdictBurst(double x, double y, double z, float maxRadius, int style, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.style = style;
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

    private static final class PhantomCast {
        final double x, y, z, tx, ty, tz;
        final int school;
        final boolean intercept;
        int age;
        final int maxAge = 28;

        PhantomCast(double x, double y, double z, int school,
                    double tx, double ty, double tz, boolean intercept) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.school = Mth.clamp(school, 0, 10);
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.intercept = intercept;
        }
    }

    private OmniforgeLootVisualsFX() {
    }

    // ==================== V5.0 / V5.1 原有入口（100% 向下兼容） ====================

    public static void triggerEdictBurst(double x, double y, double z, float radius, boolean fullErase) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, Mth.clamp(radius, 4.0F, 24.0F), fullErase ? 1 : 0, 32)));
    }

    public static void triggerRobeShield(int playerId) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> SHIELDS.add(new ShieldFlash(playerId)));
    }

    public static void triggerEchoWave(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 7.5F, 0, 18)));
    }

    public static void triggerUsurperAscension() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ascensionMode = 0;
            ascensionAge = 0;
        });
    }

    public static void triggerUsurperBanish(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 3.6F, 2, 24)));
    }

    // ==================== V5.3 新增 5 个静态反射入口 ====================

    /** V5.3: 触发 6.5s《万律加冕法袍》专属升华演出（十一残影俯首）。 */
    public static void triggerCoronationAscension() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ascensionMode = 1;
            ascensionAge = 0;
        });
    }

    /** V5.3: 触发 6.5s《万法终敕聚晶》专属升华演出（第二拍骤切绯红震裂）。 */
    public static void triggerFinalEdictAscension() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ascensionMode = 2;
            ascensionAge = 0;
        });
    }

    /** V5.5e: 触发 6.5s《万法权杖 · 僭天》专属升华演出（归一裂解，绯环重铸）。 */
    public static void triggerStaffAscension() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ascensionMode = 3;
            ascensionAge = 0;
        });
    }

    /** V5.3: 触发 28t「十一御侍」实景半透明法相闪现（攻击光束或拦截星盾）。 */
    public static void triggerLawRetainerPhantom(double x, double y, double z, int school,
                                                 double tx, double ty, double tz, boolean intercept) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> PHANTOMS.add(new PhantomCast(x, y, z, school, tx, ty, tz, intercept)));
    }

    /** V5.3: 触发 22t「以血落款」80% 抹杀绯红竖向斩光。 */
    public static void triggerFinalEdictErase(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 2.8F, 3, 22)));
    }

    /** V5.3: 触发 20t「犯驾之罚」绯红古金反震波环。 */
    public static void triggerCoronationCastPulse(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 5.5F, 4, 20)));
    }

    public static void clear() {
        BURSTS.clear();
        SHIELDS.clear();
        PHANTOMS.clear();
        ascensionAge = -1;
    }

    private static boolean hasFocusTag(ItemStack stack, ResourceLocation id, String key) {
        if (stack.isEmpty()) return false;
        Item focus = ForgeRegistries.ITEMS.getValue(id);
        if (focus != null && stack.is(focus)) return true;
        return stack.hasTag() && stack.getTag().toString().contains(key);
    }

    private static boolean wearingRobe(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.robe_active")
                || player.getPersistentData().getInt("goetyarcana.robe_echo_mask") != 0;
    }

    private static boolean wearingCoronation(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.coronation_active");
    }

    private static boolean wearingUsurper(Player player) {
        return player.getPersistentData().getBoolean("goetyarcana.usurper_active");
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null) return;
        fxTick++;
        if (ascensionAge >= 0 && ++ascensionAge >= ASCENSION_DURATION) {
            ascensionAge = -1;
        }
        BURSTS.removeIf(b -> ++b.age >= b.maxAge);
        SHIELDS.removeIf(s -> ++s.age >= s.maxAge);
        PHANTOMS.removeIf(p -> ++p.age >= p.maxAge);
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        boolean anyPlayerEffect = false;
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            if (p.getPersistentData().getInt("goetyarcana.edict_charge") > 0
                    || p.getPersistentData().getInt("goetyarcana.final_edict_charge") > 0
                    || wearingRobe(p)
                    || wearingCoronation(p)
                    || wearingUsurper(p)
                    || p.getPersistentData().getLong("goetyarcana.time_slow_until") > now
                    || (p.isUsingItem() && (hasFocusTag(p.getUseItem(), FOCUS_ID, "omniforge_edict_focus")
                        || hasFocusTag(p.getUseItem(), FINAL_FOCUS_ID, "final_edict_focus")))) {
                anyPlayerEffect = true;
                break;
            }
        }
        if (BURSTS.isEmpty() && SHIELDS.isEmpty() && PHANTOMS.isEmpty() && !anyPlayerEffect) return;

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick();
        float time = fxTick + pt;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        if (!BURSTS.isEmpty() || !SHIELDS.isEmpty() || anyPlayerEffect) {
            ps.pushPose();
            renderAtlasEffects(ps, buffers, mc, cam, pt, time, now);
            ps.popPose();
            buffers.endBatch(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        }
        if (!PHANTOMS.isEmpty()) {
            ps.pushPose();
            renderPhantoms(ps, buffers, cam, pt, time);
            ps.popPose();
            buffers.endBatch(RenderType.entityTranslucentEmissive(CORONATION_HALO_TEX));
        }
    }

    private static void renderAtlasEffects(PoseStack ps, MultiBufferSource buffers,
                                           Minecraft mc, Vec3 cam, float pt, float time, long now) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        Matrix4f mat = ps.last().pose();

        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            float px = (float) (Mth.lerp(pt, p.xo, p.getX()) - cam.x);
            float py = (float) (Mth.lerp(pt, p.yo, p.getY()) - cam.y);
            float pz = (float) (Mth.lerp(pt, p.zo, p.getZ()) - cam.z);

            // 普通《万法裁律聚晶》蓄力
            int syncedCharge = p.getPersistentData().getInt("goetyarcana.edict_charge");
            int localUse = (p.isUsingItem() && !com.goetyarcana.staff.OmniforgeStaff.chained(p.getUseItem())
                    && hasFocusTag(p.getUseItem(), FOCUS_ID, "omniforge_edict_focus")) ? p.getTicksUsingItem() : 0;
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

            // V5.3《万法终敕聚晶》长时引导（双层绯红终敕星盘 + 四向派系光柱）
            int finalSync = p.getPersistentData().getInt("goetyarcana.final_edict_charge");
            int finalLocal = (p.isUsingItem() && !com.goetyarcana.staff.OmniforgeStaff.chained(p.getUseItem())
                    && hasFocusTag(p.getUseItem(), FINAL_FOCUS_ID, "final_edict_focus")) ? p.getTicksUsingItem() : 0;
            int fCharge = Math.max(finalSync, finalLocal);
            if (fCharge > 0) {
                float ratio = Mth.clamp(fCharge / 120.0F, 0.0F, 1.0F);
                float rad = Mth.lerp(ratio, 7.0F, 20.0F);
                drawGroundTile(vc, mat, px, py + 0.09F, pz, rad, time * 0.045F, T_RUNE_RING, 1.0F, 0.32F, 0.44F, 0.46F + 0.36F * ratio);
                drawGroundTile(vc, mat, px, py + 0.16F, pz, rad * 0.62F, -time * 0.075F, T_RUNE_RING, 1.0F, 0.84F, 0.46F, 0.44F + 0.32F * ratio);
                for (int k = 0; k < 4; k++) {
                    float a = time * 0.09F + k * Mth.HALF_PI;
                    int scIdx = (fxTick / 6 + k * 3) % 11;
                    float[] rgb = SCHOOL_RGB[scIdx];
                    drawBeamColumn(vc, mat, px + Mth.cos(a) * 3.8F, py, pz + Mth.sin(a) * 3.8F,
                            0.35F, 8.0F + 8.0F * ratio, a, T_RUNE_BEAM, rgb[0], rgb[1], rgb[2], 0.56F);
                }
            }

            // V5.3《万律加冕法袍》施法无敌绯红古金护罩
            if (wearingCoronation(p) && (p.isUsingItem() || p.getPersistentData().getBoolean("goetyarcana.coronation_invuln"))) {
                drawDomeShell(vc, mat, px, py, pz, 2.35F, time * 0.06F, T_DOME_LATTICE, 1.0F, 0.78F, 0.42F, 0.34F);
                drawGroundTile(vc, mat, px, py + 0.11F, pz, 2.6F, -time * 0.09F, T_RUNE_RING, 1.0F, 0.34F, 0.46F, 0.52F);
            }

            // 普通长袍回响星晶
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

            if (wearingUsurper(p)) {
                float pulse = 0.24F + 0.08F * Mth.sin(time * 0.08F);
                drawGroundTile(vc, mat, px, py + 0.06F, pz, 6.0F, -time * 0.015F,
                        T_RUNE_RING, 0.92F, 0.72F, 0.34F, pulse);
            }

            long slowUntil = p.getPersistentData().getLong("goetyarcana.time_slow_until");
            if (slowUntil > now) {
                float remain = (slowUntil - now) - pt;
                float fade = Mth.clamp(remain / 20.0F, 0.0F, 1.0F);
                drawGroundTile(vc, mat, px, py + 0.09F, pz, 16.0F, time * 0.008F,
                        T_RUNE_RING, 0.76F, 0.90F, 1.00F, 0.34F * fade);
                drawGroundTile(vc, mat, px, py + 0.15F, pz, 9.92F, -time * 0.014F,
                        T_RUNE_RING, 1.00F, 0.86F, 0.52F, 0.30F * fade);
                drawDomeShell(vc, mat, px, py, pz, 16.0F, time * 0.006F,
                        T_DOME_LATTICE, 0.74F, 0.86F, 1.00F, 0.24F * fade);
            }
        }

        for (EdictBurst b : BURSTS) {
            float t = Mth.clamp((b.age + pt) / (float) b.maxAge, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - t) * (1.0F - t);
            float fade = 1.0F - t * t;
            float bx = (float) (b.x - cam.x);
            float by = (float) (b.y - cam.y + 0.10D);
            float bz = (float) (b.z - cam.z);
            float rad = Math.max(0.7F, b.maxRadius * ease);

            float cr, cg, cb;
            int beamTile = T_RUNE_BEAM;
            float beamH = 10.0F;
            float beamW = 1.3F;
            switch (b.style) {
                case 1 -> { cr = 1.0F; cg = 0.80F; cb = 0.40F; beamTile = T_ERASURE_CURTAIN; beamH = 28.0F; beamW = 3.2F; }
                case 2 -> { cr = 1.0F; cg = 0.88F; cb = 0.48F; beamH = 24.0F; beamW = 1.8F; }
                case 3 -> { cr = 1.0F; cg = 0.22F; cb = 0.36F; beamTile = T_ERASURE_CURTAIN; beamH = 22.0F; beamW = 1.6F; }
                case 4 -> { cr = 1.0F; cg = 0.74F; cb = 0.36F; beamH = 3.4F; beamW = rad * 0.6F; }
                default -> { cr = 0.76F; cg = 0.92F; cb = 1.0F; }
            }
            drawGroundTile(vc, mat, bx, by, bz, rad, time * 0.05F, T_RUNE_RING, cr, cg, cb, 0.90F * fade);
            drawBeamColumn(vc, mat, bx, by, bz, Math.max(0.32F, beamW * (1.0F - t * 0.62F)),
                    beamH, time * 0.10F, beamTile, cr, cg, cb, 0.92F * fade);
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

    /** V5.3: 单 batch 绘制「十一御侍」实景半透明法相闪现与攻击光束/截击星盾。 */
    private static void renderPhantoms(PoseStack ps, MultiBufferSource buffers,
                                       Vec3 cam, float pt, float time) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CORONATION_HALO_TEX));
        for (PhantomCast ph : PHANTOMS) {
            float t = Mth.clamp((ph.age + pt) / (float) ph.maxAge, 0.0F, 1.0F);
            float fade = Mth.sin(t * Mth.PI);
            float[] rgb = SCHOOL_RGB[ph.school];
            float fx = (float) (ph.x - cam.x);
            float fy = (float) (ph.y - cam.y);
            float fz = (float) (ph.z - cam.z);
            float tx = (float) (ph.tx - cam.x);
            float ty = (float) (ph.ty - cam.y);
            float tz = (float) (ph.tz - cam.z);
            float yaw = (float) Math.atan2(fx - tx, tz - fz);

            ps.pushPose();
            ps.translate(fx, fy + 1.0F + Mth.sin(t * Mth.PI) * 0.18F, fz);
            ps.mulPose(Axis.YP.rotation(-yaw));
            Matrix4f pm = ps.last().pose();
            // 法相剪影 Tile (1,1): u 0.5..1.0, v 0.5..1.0
            emitPhantomQuad(vc, pm, -0.75F, -0.95F, 0.0F, 0.75F, 0.95F, 0.5F, 0.5F, 1.0F, 1.0F, rgb[0], rgb[1], rgb[2], 0.85F * fade);
            emitPhantomQuad(vc, pm, 0.75F, -0.95F, 0.0F, -0.75F, 0.95F, 0.5F, 0.5F, 1.0F, 1.0F, rgb[0], rgb[1], rgb[2], 0.85F * fade);
            if (ph.intercept) {
                // 拦截弹射物：面前展开星盾 Tile (1,0)
                ps.mulPose(Axis.ZP.rotationDegrees(time * 4.5F));
                Matrix4f sm = ps.last().pose();
                emitPhantomQuad(vc, sm, -0.68F, -0.68F, -0.45F, 0.68F, 0.68F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, 0.86F, 0.52F, 0.82F * fade);
            }
            ps.popPose();

            // 连接法相到目标的细派系射线
            Matrix4f wm = ps.last().pose();
            emitRibbon(vc, wm, fx, fy + 1.05F, fz, tx, ty + 0.5F, tz, ph.intercept ? 0.08F : 0.14F,
                    rgb[0], rgb[1], rgb[2], 0.78F * fade);
        }
    }

    // ==================== 原生 HUD：三套独立 6.5s 升华蜕变演出 + 时缓条 ====================

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        GuiGraphics gg = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float pt = event.getPartialTick();

        renderTimeSlowOverlay(gg, mc, sw, sh, pt);
        if (ascensionAge >= 0) {
            float tTick = ascensionAge + pt;
            switch (ascensionMode) {
                case 1 -> renderCoronationCutscene(gg, mc.font, sw, sh, tTick);
                case 2 -> renderFinalEdictCutscene(gg, mc.font, sw, sh, tTick);
                case 3 -> renderStaffCutscene(gg, mc.font, sw, sh, tTick);
                default -> renderUsurperCutscene(gg, mc.font, sw, sh, tTick);
            }
        }
    }

    private static void renderTimeSlowOverlay(GuiGraphics gg, Minecraft mc, int sw, int sh, float pt) {
        long now = mc.level.getGameTime();
        long slowUntil = mc.player.getPersistentData().getLong("goetyarcana.time_slow_until");
        if (slowUntil <= now) return;
        float remain = Math.max(0.0F, (slowUntil - now) - pt);
        float fade = Mth.clamp(remain / 16.0F, 0.0F, 1.0F);
        int edgeA = (int) (72.0F * fade);
        gg.fillGradient(0, 0, sw, sh / 5, (edgeA << 24) | 0x201840, 0x00182038);
        gg.fillGradient(0, sh - sh / 5, sw, sh, 0x00182038, (edgeA << 24) | 0x162448);
        int barW = 128, bx = (sw - barW) / 2, by = 18;
        float ratio = Mth.clamp(remain / 300.0F, 0.0F, 1.0F);
        int bgA = (int) (150.0F * fade);
        gg.fill(bx - 1, by - 1, bx + barW + 1, by + 5, (bgA << 24) | 0x0E0B1A);
        gg.fillGradient(bx, by, bx + Math.round(barW * ratio), by + 4,
                ((int) (220.0F * fade) << 24) | 0xBFE8FF,
                ((int) (220.0F * fade) << 24) | 0xE8C872);
    }

    private static void drawCutsceneLines(GuiGraphics gg, Font font, int cx, int cy, float tTick,
                                          float globalFade, String key1, String def1, int col1,
                                          String key2, String def2, int col2, int lineRgb) {
        PoseStack ps = gg.pose();
        if (tTick >= 72.0F) {
            float a1 = Mth.clamp((tTick - 72.0F) / 14.0F, 0.0F, 1.0F) * globalFade;
            if (a1 > 0.04F) {
                int halfLine = Math.round(96.0F * a1);
                int lineA = (int) (190.0F * a1);
                gg.fillGradient(cx - halfLine, cy + 46, cx, cy + 47, 0x00000000 | lineRgb, (lineA << 24) | lineRgb);
                gg.fillGradient(cx, cy + 46, cx + halfLine, cy + 47, (lineA << 24) | lineRgb, 0x00000000 | lineRgb);
                ps.pushPose();
                ps.translate(cx, cy + 54, 0.0F);
                ps.scale(1.25F, 1.25F, 1.0F);
                gg.drawCenteredString(font, Component.translatableWithFallback(key1, def1), 0, 0,
                        ((int) (255.0F * a1) << 24) | col1);
                ps.popPose();
            }
        }
        if (tTick >= 88.0F) {
            float a2 = Mth.clamp((tTick - 88.0F) / 16.0F, 0.0F, 1.0F) * globalFade;
            if (a2 > 0.04F) {
                ps.pushPose();
                ps.translate(cx, cy + 72, 0.0F);
                ps.scale(1.25F, 1.25F, 1.0F);
                gg.drawCenteredString(font, Component.translatableWithFallback(key2, def2), 0, 0,
                        ((int) (255.0F * a2) << 24) | col2);
                ps.popPose();
            }
        }
    }

    /** V5.3b: 从无 .mcmeta 的 256x256 正方形图集采样升华中央图标，避免纵向 8x 切片。 */
    private static void drawAscensionIcon(GuiGraphics gg, int row, int frame) {
        gg.blit(ASCENSION_ICONS_TEX, -16, -16, (frame & 7) * 32.0F, row * 32.0F, 32, 32, 256, 256);
    }

    /** V5.1b 修复版：《僭神之印》6.5s 升级蜕变演出。 */
    private static void renderUsurperCutscene(GuiGraphics gg, Font font, int sw, int sh, float tTick) {
        int cx = sw / 2, cy = sh / 2 - 14;
        float globalFade = tTick < 10.0F ? tTick / 10.0F
                : (tTick > 114.0F ? Mth.clamp((ASCENSION_DURATION - tTick) / 16.0F, 0.0F, 1.0F) : 1.0F);
        gg.fillGradient(0, 0, sw, sh, ((int) (132.0F * globalFade) << 24) | 0x0A0614, ((int) (164.0F * globalFade) << 24) | 0x160A1E);

        PoseStack ps = gg.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (tTick < 66.0F) {
            float crackT = Mth.clamp(tTick / 32.0F, 0.0F, 1.0F);
            float shake = crackT * (tTick < 32.0F ? 2.5F : 4.2F);
            float ox = Mth.sin(tTick * 2.1F) * shake;
            float oy = Mth.cos(tTick * 2.7F) * shake * 0.7F;
            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F - crackT * 0.25F, 1.0F - crackT * 0.35F, globalFade);
            ps.pushPose();
            ps.translate(cx + ox, cy + oy, 0.0F);
            float sc = (1.0F + crackT * 0.14F) * 2.0F;
            ps.scale(sc, sc, 1.0F);
            drawAscensionIcon(gg, 0, frame);
            ps.popPose();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            float[] crackAngles = {0.38F, 1.36F, 2.41F, 3.58F, 4.57F, 5.55F};
            for (int ci = 0; ci < crackAngles.length; ci++) {
                float local = Mth.clamp((crackT - ci * 0.08F) / 0.60F, 0.0F, 1.0F);
                if (local <= 0.0F) continue;
                int oa = (int) (Mth.clamp(local * 1.15F, 0.0F, 1.0F) * 215.0F * globalFade);
                int wa = (int) (Mth.clamp(local * 1.10F, 0.0F, 1.0F) * 245.0F * globalFade);
                drawJaggedCrack(gg, cx + ox, cy + oy, crackAngles[ci], 10.0F + (34.0F + (ci % 2) * 12.0F) * local,
                        ci * 1.7F, (oa << 24) | 0xFF3355, (wa << 24) | 0xFFF2E6);
            }
        }
        drawSpiralStreams(gg, cx, cy, tTick, globalFade);
        if (tTick >= 66.0F) {
            float revealT = Mth.clamp((tTick - 66.0F) / 22.0F, 0.0F, 1.0F);
            float haloSc = 1.15F + 0.22F * Mth.sin(tTick * 0.08F);
            RenderSystem.setShaderColor(1.0F, 0.84F, 0.56F, 0.72F * globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(tTick * 0.8F)); ps.scale(haloSc * 2.0F, haloSc * 2.0F, 1.0F);
            gg.blit(HALO_TEX, -32, -32, 0.0F, 0.0F, 64, 64, 128, 128); ps.popPose();
            RenderSystem.setShaderColor(0.86F, 0.94F, 1.00F, 0.66F * globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(-tTick * 1.25F)); ps.scale(haloSc * 1.65F, haloSc * 1.65F, 1.0F);
            gg.blit(HALO_TEX, -32, -32, 64.0F, 0.0F, 64, 64, 128, 128); ps.popPose();

            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F);
            float sc = Mth.lerp(revealT, 0.65F, 1.15F) * 2.0F;
            ps.scale(sc, sc, 1.0F);
            drawAscensionIcon(gg, 1, frame); ps.popPose();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (tTick >= 64.0F && tTick <= 76.0F) {
            int fa = (int) (Mth.clamp(1.0F - Math.abs(tTick - 68.0F) / 8.0F, 0.0F, 1.0F) * 190.0F);
            gg.fillGradient(0, 0, sw, sh, (fa << 24) | 0xFFF4DC, (fa << 24) | 0xFFE6EC);
        }
        drawCutsceneLines(gg, font, cx, cy, tTick, globalFade,
                "omniforge.goetyarcana.ascension.line1", "「祂被放逐了。」", 0xF4E4B4,
                "omniforge.goetyarcana.ascension.line2", "「而祂的律法，选择了你。」", 0xFF8C9E, 0xE8C87A);
        gg.flush();
    }

    /** V5.3:《万律加冕法袍》6.5s 专属升华演出（十一道律法残影环形现身并向内俯首朝拜）。 */
    private static void renderCoronationCutscene(GuiGraphics gg, Font font, int sw, int sh, float tTick) {
        int cx = sw / 2, cy = sh / 2 - 14;
        float globalFade = tTick < 10.0F ? tTick / 10.0F
                : (tTick > 114.0F ? Mth.clamp((ASCENSION_DURATION - tTick) / 16.0F, 0.0F, 1.0F) : 1.0F);
        gg.fillGradient(0, 0, sw, sh, ((int) (136.0F * globalFade) << 24) | 0x0E0818, ((int) (170.0F * globalFade) << 24) | 0x1C0A18);

        PoseStack ps = gg.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 11 道律法残影环形现身，第二拍 (tTick >= 72) 集体向中央微微俯首朝拜
        float phAppear = Mth.clamp((tTick - 14.0F) / 26.0F, 0.0F, 1.0F);
        float bow = tTick >= 70.0F ? Mth.clamp((tTick - 70.0F) / 18.0F, 0.0F, 1.0F) : 0.0F;
        if (phAppear > 0.02F) {
            for (int i = 0; i < 11; i++) {
                float ang = i * (Mth.TWO_PI / 11.0F) - Mth.HALF_PI;
                float dist = Mth.lerp(bow, 118.0F, 92.0F);
                float px = cx + Mth.cos(ang) * dist;
                float py = cy + Mth.sin(ang) * dist * 0.62F + bow * 8.0F;
                float[] rgb = SCHOOL_RGB[i];
                RenderSystem.setShaderColor(rgb[0], rgb[1], rgb[2], 0.58F * phAppear * globalFade);
                ps.pushPose();
                ps.translate(px, py, 0.0F);
                float tilt = (Mth.cos(ang) >= 0.0F ? -1.0F : 1.0F) * bow * 24.0F;
                ps.mulPose(Axis.ZP.rotationDegrees(tilt));
                float sc = (0.72F + 0.14F * bow) * (1.0F - bow * 0.12F);
                ps.scale(sc, sc, 1.0F);
                gg.blit(CORONATION_HALO_TEX, -32, -32, 64.0F, 64.0F, 64, 64, 128, 128);
                ps.popPose();
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 双层加冕光环（tTick >= 66 开始逆向旋转）
        float haloA = tTick < 66.0F ? 0.42F * globalFade : (0.85F * globalFade);
        float spin = tTick < 66.0F ? 0.0F : (tTick - 66.0F);
        RenderSystem.setShaderColor(1.0F, 0.84F, 0.48F, haloA);
        ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(spin * 0.85F)); ps.scale(2.1F, 2.1F, 1.0F);
        gg.blit(CORONATION_HALO_TEX, -32, -32, 0.0F, 0.0F, 64, 64, 128, 128); ps.popPose();
        RenderSystem.setShaderColor(1.0F, 0.34F, 0.46F, haloA * 0.90F);
        ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(-spin * 1.4F)); ps.scale(1.65F, 1.65F, 1.0F);
        gg.blit(CORONATION_HALO_TEX, -32, -32, 64.0F, 0.0F, 64, 64, 128, 128); ps.popPose();

        // 中央长袍直立切换（66t 前普通长袍 -> 66t 后《万律加冕法袍》）
        int frame = ((int) (tTick * 0.4F)) & 7;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, globalFade);
        ps.pushPose(); ps.translate(cx, cy, 0.0F);
        float robeSc = tTick < 66.0F ? 2.0F : Mth.lerp(Mth.clamp((tTick - 66.0F) / 18.0F, 0.0F, 1.0F), 1.6F, 2.3F);
        ps.scale(robeSc, robeSc, 1.0F);
        drawAscensionIcon(gg, tTick < 66.0F ? 2 : 3, frame);
        ps.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (tTick >= 64.0F && tTick <= 76.0F) {
            int fa = (int) (Mth.clamp(1.0F - Math.abs(tTick - 68.0F) / 8.0F, 0.0F, 1.0F) * 165.0F);
            gg.fillGradient(0, 0, sw, sh, (fa << 24) | 0xFFEBC0, (fa << 24) | 0xFFD4DE);
        }

        drawCutsceneLines(gg, font, cx, cy, tTick, globalFade,
                "omniforge.goetyarcana.coronation.line1", "「加冕之时，你没有跪下。」", 0xF6E2A8,
                "omniforge.goetyarcana.coronation.line2", "「跪下的是十一道律法。」", 0xFF8C9E, 0xE8C87A);
        gg.flush();
    }

    /** V5.3:《万法终敕聚晶》6.5s 专属升华演出（第二拍骤切绯红震裂，碎星核挣开金缚）。 */
    private static void renderFinalEdictCutscene(GuiGraphics gg, Font font, int sw, int sh, float tTick) {
        int cx = sw / 2, cy = sh / 2 - 14;
        float globalFade = tTick < 10.0F ? tTick / 10.0F
                : (tTick > 114.0F ? Mth.clamp((ASCENSION_DURATION - tTick) / 16.0F, 0.0F, 1.0F) : 1.0F);
        boolean burst = tTick >= 88.0F;
        gg.fillGradient(0, 0, sw, sh,
                ((int) ((burst ? 168.0F : 132.0F) * globalFade) << 24) | (burst ? 0x1C040A : 0x0A0614),
                ((int) ((burst ? 190.0F : 162.0F) * globalFade) << 24) | (burst ? 0x2A0810 : 0x160A1E));

        PoseStack ps = gg.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 第一拍 (0..88t): 普通聚晶锁链剧颤蓄势 -> 第二拍 (88t): 碎星核骤然挣开金缚化为《万法终敕聚晶》
        float shake = burst ? Mth.clamp(1.0F - (tTick - 88.0F) / 22.0F, 0.0F, 1.0F) * 5.2F
                : Mth.clamp(tTick / 88.0F, 0.0F, 1.0F) * 2.8F;
        float ox = Mth.sin(tTick * 2.8F) * shake;
        float oy = Mth.cos(tTick * 3.1F) * shake * 0.75F;

        drawSpiralStreams(gg, cx, cy, tTick, globalFade);

        if (burst) {
            float rev = Mth.clamp((tTick - 88.0F) / 18.0F, 0.0F, 1.0F);
            RenderSystem.setShaderColor(1.0F, 0.24F, 0.36F, 0.85F * globalFade * rev);
            ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(tTick * 1.6F)); ps.scale(2.25F, 2.25F, 1.0F);
            gg.blit(CORONATION_HALO_TEX, -32, -32, 64.0F, 0.0F, 64, 64, 128, 128); ps.popPose();

            float[] crackAngles = {0.25F, 1.05F, 2.15F, 3.30F, 4.45F, 5.45F};
            for (int ci = 0; ci < crackAngles.length; ci++) {
                int oa = (int) (220.0F * rev * globalFade);
                int wa = (int) (245.0F * rev * globalFade);
                drawJaggedCrack(gg, cx + ox, cy + oy, crackAngles[ci], 18.0F + 44.0F * rev,
                        ci * 2.1F, (oa << 24) | 0xFF2040, (wa << 24) | 0xFFF2EE);
            }
        }

        int frame = ((int) (tTick * 0.5F)) & 7;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, globalFade);
        ps.pushPose();
        ps.translate(cx + ox, cy + oy, 0.0F);
        float sc = burst ? Mth.lerp(Mth.clamp((tTick - 88.0F) / 14.0F, 0.0F, 1.0F), 2.8F, 2.3F) : (1.9F + 0.22F * (tTick / 88.0F));
        ps.scale(sc, sc, 1.0F);
        drawAscensionIcon(gg, burst ? 5 : 4, frame);
        ps.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 第二拍骤切绯红震裂闪光 (86..96t)
        if (tTick >= 86.0F && tTick <= 96.0F) {
            int fa = (int) (Mth.clamp(1.0F - Math.abs(tTick - 89.0F) / 7.0F, 0.0F, 1.0F) * 205.0F);
            gg.fillGradient(0, 0, sw, sh, (fa << 24) | 0xFF3852, (fa << 24) | 0xFFB8C4);
        }

        drawCutsceneLines(gg, font, cx, cy, tTick, globalFade,
                "omniforge.goetyarcana.final_edict.line1", "「祂赐你宣读律法的权柄。」", 0xF4E2A8,
                "omniforge.goetyarcana.final_edict.line2", "「谁准你改写它了？」", 0xFF3E56, 0xFF4258);
        gg.flush();
    }

    /** V5.5e:《万法权杖 · 僭天》6.5s 专属升华演出（归一权杖裂解，双层绯红神环重铸为僭天）。 */
    private static void renderStaffCutscene(GuiGraphics gg, Font font, int sw, int sh, float tTick) {
        int cx = sw / 2, cy = sh / 2 - 14;
        float globalFade = tTick < 10.0F ? tTick / 10.0F
                : (tTick > 114.0F ? Mth.clamp((ASCENSION_DURATION - tTick) / 16.0F, 0.0F, 1.0F) : 1.0F);
        gg.fillGradient(0, 0, sw, sh, ((int) (136.0F * globalFade) << 24) | 0x0C0616, ((int) (172.0F * globalFade) << 24) | 0x1E0816);

        PoseStack ps = gg.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (tTick < 66.0F) {
            float crackT = Mth.clamp(tTick / 32.0F, 0.0F, 1.0F);
            float shake = crackT * (tTick < 32.0F ? 2.4F : 4.2F);
            float ox = Mth.sin(tTick * 2.2F) * shake;
            float oy = Mth.cos(tTick * 2.8F) * shake * 0.7F;
            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F - crackT * 0.20F, 1.0F - crackT * 0.30F, globalFade);
            ps.pushPose();
            ps.translate(cx + ox, cy + oy, 0.0F);
            float sc = (1.0F + crackT * 0.14F) * 2.0F;
            ps.scale(sc, sc, 1.0F);
            drawAscensionIcon(gg, 6, frame);
            ps.popPose();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            float[] crackAngles = {0.32F, 1.28F, 2.35F, 3.45F, 4.48F, 5.52F};
            for (int ci = 0; ci < crackAngles.length; ci++) {
                float local = Mth.clamp((crackT - ci * 0.08F) / 0.60F, 0.0F, 1.0F);
                if (local <= 0.0F) continue;
                int oa = (int) (Mth.clamp(local * 1.15F, 0.0F, 1.0F) * 215.0F * globalFade);
                int wa = (int) (Mth.clamp(local * 1.10F, 0.0F, 1.0F) * 245.0F * globalFade);
                drawJaggedCrack(gg, cx + ox, cy + oy, crackAngles[ci], 10.0F + (34.0F + (ci % 2) * 12.0F) * local,
                        ci * 1.9F, (oa << 24) | 0xFF3355, (wa << 24) | 0xFFEBC8);
            }
        }
        drawSpiralStreams(gg, cx, cy, tTick, globalFade);
        if (tTick >= 66.0F) {
            float revealT = Mth.clamp((tTick - 66.0F) / 22.0F, 0.0F, 1.0F);
            float haloSc = 1.15F + 0.22F * Mth.sin(tTick * 0.08F);
            RenderSystem.setShaderColor(1.0F, 0.34F, 0.48F, 0.80F * globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(tTick * 0.9F)); ps.scale(haloSc * 2.1F, haloSc * 2.1F, 1.0F);
            gg.blit(CORONATION_HALO_TEX, -32, -32, 64.0F, 0.0F, 64, 64, 128, 128); ps.popPose();
            RenderSystem.setShaderColor(1.0F, 0.84F, 0.50F, 0.72F * globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F); ps.mulPose(Axis.ZP.rotationDegrees(-tTick * 1.35F)); ps.scale(haloSc * 1.68F, haloSc * 1.68F, 1.0F);
            gg.blit(CORONATION_HALO_TEX, -32, -32, 0.0F, 0.0F, 64, 64, 128, 128); ps.popPose();

            int frame = ((int) (tTick * 0.5F)) & 7;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, globalFade * revealT);
            ps.pushPose(); ps.translate(cx, cy, 0.0F);
            float sc = Mth.lerp(revealT, 0.65F, 1.18F) * 2.0F;
            ps.scale(sc, sc, 1.0F);
            drawAscensionIcon(gg, 7, frame); ps.popPose();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (tTick >= 64.0F && tTick <= 76.0F) {
            int fa = (int) (Mth.clamp(1.0F - Math.abs(tTick - 68.0F) / 8.0F, 0.0F, 1.0F) * 195.0F);
            gg.fillGradient(0, 0, sw, sh, (fa << 24) | 0xFFE8EC, (fa << 24) | 0xFFE6C8);
        }
        drawCutsceneLines(gg, font, cx, cy, tTick, globalFade,
                "omniforge.goetyarcana.staff_ascend.line1", "「祂曾执掌万法。」", 0xF4E4B4,
                "omniforge.goetyarcana.staff_ascend.line2", "「而今，祂执杖侍立于你身后。」", 0xFF7A94, 0xE8C87A);
        gg.flush();
    }

    private static void drawSpiralStreams(GuiGraphics gg, int cx, int cy, float tTick, float globalFade) {
        if (tTick < 30.0F || tTick > 72.0F) return;
        for (int i = 0; i < 11; i++) {
            float baseLocal = (tTick - (30.0F + i * 2.6F)) / 18.0F;
            float[] rgb = SCHOOL_RGB[i];
            int br = (int) (rgb[0] * 255.0F), bg = (int) (rgb[1] * 255.0F), bb = (int) (rgb[2] * 255.0F);
            for (int k = 4; k >= 0; k--) {
                float s = baseLocal - k * 0.045F;
                if (s <= 0.0F || s >= 1.0F) continue;
                float ang = i * (Mth.TWO_PI / 11.0F) + s * 1.85F;
                float dist = Mth.lerp(s * s, 124.0F, 0.0F);
                int sx = cx + Math.round(Mth.cos(ang) * dist);
                int sy = cy + Math.round(Mth.sin(ang) * dist);
                float tailFade = (1.0F - k * 0.19F) * Mth.sin(s * Mth.PI) * globalFade;
                int alpha = Mth.clamp((int) (240.0F * tailFade), 0, 255);
                if (alpha <= 4) continue;
                int rad = k == 0 ? 3 : (k <= 2 ? 2 : 1);
                gg.fill(sx - rad, sy - rad, sx + rad + 1, sy + rad + 1, (alpha << 24) | (br << 16) | (bg << 8) | bb);
                if (k == 0) {
                    gg.fill(sx - 1, sy - 1, sx + 2, sy + 2, (Mth.clamp((int) (255.0F * tailFade), 0, 255) << 24) | 0xFFFDF8);
                }
            }
        }
    }

    private static void drawJaggedCrack(GuiGraphics gg, float cx, float cy, float baseAngle,
                                        float maxLen, float seed, int outerColor, int coreColor) {
        int segs = 12;
        float step = maxLen / segs;
        float px = cx, py = cy;
        for (int i = 1; i <= segs; i++) {
            float ang = baseAngle + Mth.sin(seed + i * 2.35F) * 0.24F;
            float nx = px + Mth.cos(ang) * step;
            float ny = py + Mth.sin(ang) * step;
            for (int k = 0; k < 4; k++) {
                float u = k / 4.0F;
                int rx = Math.round(Mth.lerp(u, px, nx));
                int ry = Math.round(Mth.lerp(u, py, ny));
                int glow = i <= 6 ? 2 : 1;
                gg.fill(rx - glow, ry - glow, rx + glow + 1, ry + glow + 1, outerColor);
                gg.fill(rx, ry, rx + 1, ry + 1, coreColor);
            }
            px = nx;
            py = ny;
        }
    }

    // ==================== 图集与几何辅助 ====================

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

    private static void drawDomeShell(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                      float radius, float rot, int tile,
                                      float r, float g, float b, float a) {
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = u0 + 0.125F, v1 = v0 + 0.25F;
        int segs = 20, rings = 5;
        for (int ri = 0; ri < rings; ri++) {
            float phi0 = (ri / (float) rings) * (Mth.HALF_PI * 0.92F);
            float phi1 = ((ri + 1) / (float) rings) * (Mth.HALF_PI * 0.92F);
            float r0 = Mth.cos(phi0) * radius, y0 = baseY + Mth.sin(phi0) * (radius * 0.65F);
            float r1 = Mth.cos(phi1) * radius, y1 = baseY + Mth.sin(phi1) * (radius * 0.65F);
            float a0f = a * (1.0F - ri * 0.12F);
            float a1f = a * (1.0F - (ri + 1) * 0.14F);
            for (int si = 0; si < segs; si++) {
                float th0 = rot + si * (Mth.TWO_PI / segs);
                float th1 = rot + (si + 1) * (Mth.TWO_PI / segs);
                vc.vertex(mat, cx + Mth.cos(th0) * r0, y0, cz + Mth.sin(th0) * r0).color(r, g, b, a0f).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, cx + Mth.cos(th1) * r0, y0, cz + Mth.sin(th1) * r0).color(r, g, b, a0f).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, cx + Mth.cos(th1) * r1, y1, cz + Mth.sin(th1) * r1).color(r, g, b, a1f).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, cx + Mth.cos(th0) * r1, y1, cz + Mth.sin(th0) * r1).color(r, g, b, a1f).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
            }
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

    private static void emitPhantomQuad(VertexConsumer vc, Matrix4f mat,
                                        float x0, float y0, float z, float x1, float y1,
                                        float u0, float v0, float u1, float v1,
                                        float r, float g, float b, float a) {
        vc.vertex(mat, x0, y1, z).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x1, y1, z).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x1, y0, z).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x0, y0, z).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }

    private static void emitRibbon(VertexConsumer vc, Matrix4f mat,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float w, float r, float g, float b, float a) {
        vc.vertex(mat, x0, y0 - w, z0).color(r, g, b, a).uv(0.55F, 0.55F).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x1, y1 - w * 0.5F, z1).color(r, g, b, a * 0.65F).uv(0.95F, 0.55F).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x1, y1 + w * 0.5F, z1).color(r, g, b, a * 0.65F).uv(0.95F, 0.65F).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x0, y0 + w, z0).color(r, g, b, a).uv(0.55F, 0.65F).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
}
