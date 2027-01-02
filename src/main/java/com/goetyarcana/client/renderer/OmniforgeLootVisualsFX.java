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
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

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
    private static final ResourceLocation CHRONO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_chrono_fx.png");
    private static final SoundEvent CHRONO_START_SFX =
            SoundEvent.createVariableRangeEvent(new ResourceLocation(GoetyArcanaMod.MOD_ID, "usurper_chrono_start"));
    private static final SoundEvent CHRONO_TICK_SFX =
            SoundEvent.createVariableRangeEvent(new ResourceLocation(GoetyArcanaMod.MOD_ID, "usurper_chrono_tick"));
    private static final SoundEvent CHRONO_END_SFX =
            SoundEvent.createVariableRangeEvent(new ResourceLocation(GoetyArcanaMod.MOD_ID, "usurper_chrono_end"));

    private static final ResourceLocation FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_edict_focus");
    private static final ResourceLocation FINAL_FOCUS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "final_edict_focus");
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final int T_RUNE_RING = 0;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_RUNE_BEAM = 22;
    private static final int T_DOME_LATTICE = 21;
    private static final float PAD_U = 3.0F / 1024.0F;
    private static final float PAD_V = 3.0F / 512.0F;

    public static final float[][] SCHOOL_RGB = {
            {0.65F, 0.93F, 1.00F}, {0.38F, 0.88F, 0.62F}, {1.00F, 0.45F, 0.17F},
            {0.87F, 0.57F, 1.00F}, {0.38F, 0.87F, 1.00F}, {0.89F, 0.67F, 0.41F},
            {0.76F, 1.00F, 0.98F}, {0.98F, 0.93F, 0.51F}, {0.28F, 0.55F, 1.00F},
            {0.52F, 0.83F, 0.34F}, {0.68F, 0.37F, 1.00F}
    };

    private static final List<EdictBurst> BURSTS = new ArrayList<>();
    private static final List<ShieldFlash> SHIELDS = new ArrayList<>();
    private static final Map<Integer, ChronoState> CHRONO_STATES = new HashMap<>();
    private static final List<ChronoGhost> CHRONO_GHOSTS = new ArrayList<>();
    private static volatile boolean soundEngineMixinActive = false;
    private static final float CHRONO_RADIUS = 16.0F;
    private static final int CHRONO_OPEN_TICKS = 10;   // 0.5s 开启球罩淡出
    private static final int CHRONO_END_TICKS = 24;    // 1.2s 正向回拨与金色碎片消散

    private static final class ChronoState {
        long lastSlowUntil = 0L;
        int startTick = -1000;
        int endTick = -1000;
        int nextTickSfx = 0;
        boolean tickParity = false;
        boolean endPlayed = true;
        float shatterAngle = 0.0F;
        double lastX, lastY, lastZ;
        double ghostLastX, ghostLastY, ghostLastZ;
        int ghostCooldown = 0;
        boolean ghostInit = false;
    }

    private static final class ChronoGhost {
        final int playerId;
        final float x, y, z;
        final float bodyYaw, headYaw, headPitch;
        final float swingPhase, swingAmt;
        final boolean crouching;
        int age = 0;
        final int maxAge = 7;

        ChronoGhost(int playerId, float x, float y, float z, float bodyYaw, float headYaw,
                    float headPitch, float swingPhase, float swingAmt, boolean crouching) {
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.bodyYaw = bodyYaw;
            this.headYaw = headYaw;
            this.headPitch = headPitch;
            this.swingPhase = swingPhase;
            this.swingAmt = swingAmt;
            this.crouching = crouching;
        }
    }

    private static final int ASCENSION_DURATION = 130; // 6.5s @ 20tps
    private static int ascensionMode = 0; // 0 = usurper, 1 = coronation robe, 2 = final edict focus, 3 = staff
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

    /** 保留原公开签名：星环波脉冲 + V6.0 十一律法侍神 3D 接箭/反击演出。 */
    public static void triggerLawRetainerPhantom(double x, double y, double z, int school,
                                                 double tx, double ty, double tz, boolean intercept) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, intercept ? 2.0F : 2.6F, intercept ? 4 : 0, 14)));
        OmniforgeLawWardensFX.triggerRetainer(x, y, z, school, tx, ty, tz, intercept);
    }

    /** V5.3: 触发 22t「以血落款」80% 抹杀绯红竖向斩光 + V6.0 行刑命中收势。 */
    public static void triggerFinalEdictErase(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 2.8F, 3, 22)));
        OmniforgeLawWardensFX.triggerExecutionStrike(x, y, z);
    }

    /** V5.3: 触发 20t「犯驾之罚」绯红古金反震波环 + V6.0 近战横架格挡。 */
    public static void triggerCoronationCastPulse(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> BURSTS.add(new EdictBurst(x, y, z, 5.5F, 4, 20)));
        OmniforgeLawWardensFX.triggerMeleeGuard(x, y, z);
    }

    public static void clear() {
        BURSTS.clear();
        SHIELDS.clear();
        CHRONO_STATES.clear();
        CHRONO_GHOSTS.clear();
        OmniforgeLawWardensFX.clear();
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
        CHRONO_GHOSTS.removeIf(g -> ++g.age >= g.maxAge);
        OmniforgeLawWardensFX.tick(mc);
        tickChronoStates(mc);
    }

    /** V5.8d: 供主工程 SoundEngineMixin 初始化时调用，接管全部新旧音轨后自动禁用事件层二次包装。 */
    public static void markSoundEngineMixinActive() {
        soundEngineMixinActive = true;
    }

    /**
     * V5.8d: 返回当前本地玩家所处时缓领域的音频降速强度 [0.0..1.0]。
     * 开启 0.25s (5t) 快速压满，结束前 2.0s (40t) 平滑回弹。
     */
    public static float getChronoAudioSlowStrength() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return 0.0F;
        long now = mc.level.getGameTime();
        long bestRemain = 0L;
        int bestOpenAge = 999;
        double maxDistSq = (CHRONO_RADIUS + 4.0D) * (CHRONO_RADIUS + 4.0D);
        for (Player p : mc.level.players()) {
            long until = p.getPersistentData().getLong("goetyarcana.time_slow_until");
            if (until <= now) continue;
            if (p.distanceToSqr(mc.player) <= maxDistSq) {
                long rem = until - now;
                if (rem > bestRemain) {
                    bestRemain = rem;
                    ChronoState st = CHRONO_STATES.get(p.getId());
                    bestOpenAge = (st != null && st.startTick >= 0) ? Math.max(0, fxTick - st.startTick) : 999;
                }
            }
        }
        if (bestRemain <= 0L) return 0.0F;
        float enter = Mth.clamp(bestOpenAge / 5.0F, 0.0F, 1.0F);
        float exit = bestRemain > 40L ? 1.0F : Mth.clamp(bestRemain / 40.0F, 0.0F, 1.0F);
        return enter * exit;
    }

    /**
     * V5.8d: 判断音效是否豁免时缓降速。
     * 不豁免 AMBIENT/WEATHER/BLOCKS/HOSTILE/NEUTRAL/PLAYERS/MUSIC/RECORDS，使环境音与 BGM 可同步慢放。
     */
    public static boolean isChronoSlowExempt(@Nullable SoundInstance sound) {
        if (sound == null) return true;
        SoundSource src = sound.getSource();
        if (src == SoundSource.MASTER || src == SoundSource.VOICE) return true;
        ResourceLocation loc = sound.getLocation();
        if (loc != null) {
            String path = loc.getPath();
            if (path.startsWith("ui.") || path.contains("usurper_chrono")
                    || path.contains("omniforge_edict") || path.contains("omniforge_verdict")) {
                return true;
            }
        }
        return false;
    }

    /** V5.8d: 时缓事件兜底降速（未装 SoundEngineMixin 时生效；支持 TickableSoundInstance 动态随开关恢复）。 */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (soundEngineMixinActive) return;
        SoundInstance orig = event.getSound();
        if (orig == null || orig instanceof ChronoSlowSoundInstance || isChronoSlowExempt(orig)) return;
        if (getChronoAudioSlowStrength() <= 0.001F) return;
        if (orig instanceof TickableSoundInstance tickable) {
            event.setSound(new ChronoSlowTickableSoundInstance(tickable));
        } else {
            event.setSound(new ChronoSlowSoundInstance(orig));
        }
    }

    /** 动态代理 SoundInstance：每次读取均实时查询时缓强度，且绝不在构造器读取 delegate 的 pitch/volume。 */
    private static class ChronoSlowSoundInstance implements SoundInstance {
        private final SoundInstance delegate;

        ChronoSlowSoundInstance(SoundInstance delegate) {
            this.delegate = delegate;
        }

        @Override public ResourceLocation getLocation() { return delegate.getLocation(); }
        @Override @Nullable public WeighedSoundEvents resolve(SoundManager manager) { return delegate.resolve(manager); }
        @Override public Sound getSound() { return delegate.getSound(); }
        @Override public SoundSource getSource() { return delegate.getSource(); }
        @Override public boolean isLooping() { return delegate.isLooping(); }
        @Override public boolean isRelative() { return delegate.isRelative(); }
        @Override public int getDelay() { return delegate.getDelay(); }
        @Override public float getVolume() {
            float s = getChronoAudioSlowStrength();
            SoundSource src = delegate.getSource();
            boolean isAmbient = (src == SoundSource.AMBIENT || src == SoundSource.WEATHER);
            float volMul = Mth.lerp(s, 1.0F, isAmbient ? 0.48F : 0.78F);
            return delegate.getVolume() * volMul;
        }
        @Override public float getPitch() {
            float s = getChronoAudioSlowStrength();
            SoundSource src = delegate.getSource();
            boolean isMusic = (src == SoundSource.MUSIC || src == SoundSource.RECORDS);
            float pitchMul = Mth.lerp(s, 1.0F, isMusic ? 0.62F : 0.50F);
            return Mth.clamp(delegate.getPitch() * pitchMul, 0.50F, 2.0F);
        }
        @Override public double getX() { return delegate.getX(); }
        @Override public double getY() { return delegate.getY(); }
        @Override public double getZ() { return delegate.getZ(); }
        @Override public Attenuation getAttenuation() { return delegate.getAttenuation(); }
        @Override public boolean canStartSilent() { return delegate.canStartSilent(); }
        @Override public boolean canPlaySound() { return delegate.canPlaySound(); }
    }

    /** V5.8d: 循环环境音动态代理（不跳过新启动的 TickableSoundInstance）。 */
    private static final class ChronoSlowTickableSoundInstance extends ChronoSlowSoundInstance implements TickableSoundInstance {
        private final TickableSoundInstance tickDelegate;

        ChronoSlowTickableSoundInstance(TickableSoundInstance delegate) {
            super(delegate);
            this.tickDelegate = delegate;
        }

        @Override public boolean isStopped() { return tickDelegate.isStopped(); }
        @Override public void tick() { tickDelegate.tick(); }
    }

    /** V5.8: 每玩家「时序边界」状态机 + 老式机械怀表三段式擒纵音效。 */
    private static void tickChronoStates(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        long now = mc.level.getGameTime();
        for (Player p : mc.level.players()) {
            double distSq = p.distanceToSqr(mc.player);
            if (distSq > 64.0D * 64.0D) continue;
            long cur = p.getPersistentData().getLong("goetyarcana.time_slow_until");
            ChronoState st = CHRONO_STATES.get(p.getId());
            if (cur <= now && st == null) continue;
            if (st == null) {
                st = new ChronoState();
                CHRONO_STATES.put(p.getId(), st);
            }
            st.lastX = p.getX();
            st.lastY = p.getY();
            st.lastZ = p.getZ();

            if (cur > now) {
                if (st.lastSlowUntil <= now || cur > st.lastSlowUntil + 20L) {
                    st.startTick = fxTick;
                    st.endTick = -1000;
                    st.endPlayed = false;
                    st.nextTickSfx = fxTick + 20;
                    st.tickParity = false;
                    if (distSq <= 28.0D * 28.0D) {
                        mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                                CHRONO_START_SFX, SoundSource.PLAYERS, 0.84F, 1.0F, false);
                    }
                } else if (fxTick >= st.nextTickSfx && distSq <= 20.0D * 20.0D) {
                    long rem = cur - now;
                    if (rem > 70L) {
                        mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                                CHRONO_TICK_SFX, SoundSource.PLAYERS, 0.82F,
                                st.tickParity ? 0.86F : 0.78F, false);
                        st.nextTickSfx = fxTick + 20;
                    } else {
                        // V5.8d: 末 3.5s 急促倒计时——间隔收紧 16t->7t，音高不升反微沉 (0.85/0.78 -> 0.79/0.72)
                        float accel = 1.0F - Mth.clamp(rem / 70.0F, 0.0F, 1.0F);
                        int gap = Math.max(7, Math.round(Mth.lerp(accel, 16.0F, 7.0F)));
                        float vol = 0.82F + accel * 0.16F;
                        float pit = (st.tickParity ? 0.85F : 0.78F) - accel * 0.06F;
                        mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                                CHRONO_TICK_SFX, SoundSource.PLAYERS, vol, pit, false);
                        st.nextTickSfx = fxTick + gap;
                    }
                    st.tickParity = !st.tickParity;
                }
                st.lastSlowUntil = cur;
                // V5.8c: 玩家高速移动 16px 原生方块「时序残影」采样（每 2t，步距 > 0.12，上限 5 帧/人）
                if (st.ghostCooldown > 0) {
                    st.ghostCooldown--;
                } else if (!st.ghostInit) {
                    st.ghostLastX = p.getX();
                    st.ghostLastY = p.getY();
                    st.ghostLastZ = p.getZ();
                    st.ghostInit = true;
                } else {
                    double gdx = p.getX() - st.ghostLastX;
                    double gdy = p.getY() - st.ghostLastY;
                    double gdz = p.getZ() - st.ghostLastZ;
                    double gd2 = gdx * gdx + gdy * gdy + gdz * gdz;
                    if (gd2 > 36.0D) {
                        st.ghostLastX = p.getX();
                        st.ghostLastY = p.getY();
                        st.ghostLastZ = p.getZ();
                    } else if (gd2 > 0.12D * 0.12D) {
                        int existing = 0;
                        int oldestIdx = -1;
                        for (int gi = 0; gi < CHRONO_GHOSTS.size(); gi++) {
                            if (CHRONO_GHOSTS.get(gi).playerId == p.getId()) {
                                if (oldestIdx < 0) oldestIdx = gi;
                                existing++;
                            }
                        }
                        if (existing >= 5 && oldestIdx >= 0) {
                            CHRONO_GHOSTS.remove(oldestIdx);
                        }
                        CHRONO_GHOSTS.add(new ChronoGhost(
                                p.getId(),
                                (float) p.getX(), (float) p.getY(), (float) p.getZ(),
                                p.yBodyRot, p.getYHeadRot(), p.getXRot(),
                                p.walkAnimation.position(),
                                Math.min(1.0F, p.walkAnimation.speed()),
                                p.isCrouching()
                        ));
                        st.ghostLastX = p.getX();
                        st.ghostLastY = p.getY();
                        st.ghostLastZ = p.getZ();
                        st.ghostCooldown = 2;
                    }
                }
            } else {
                st.ghostInit = false;
                st.ghostCooldown = 0;
                if (st.lastSlowUntil > 0L && !st.endPlayed) {
                    st.endTick = fxTick;
                    st.endPlayed = true;
                    st.shatterAngle = fxTick * 0.37F;
                    if (distSq <= 28.0D * 28.0D) {
                        mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                                CHRONO_END_SFX, SoundSource.PLAYERS, 0.84F, 0.96F, false);
                    }
                }
                st.lastSlowUntil = 0L;
            }
        }
        Iterator<Map.Entry<Integer, ChronoState>> it = CHRONO_STATES.entrySet().iterator();
        while (it.hasNext()) {
            ChronoState st = it.next().getValue();
            if (st.lastSlowUntil == 0L && st.endPlayed && fxTick > st.endTick + CHRONO_END_TICKS + 4) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        boolean anyPlayerEffect = false;
        boolean anyChrono = !CHRONO_STATES.isEmpty() || !CHRONO_GHOSTS.isEmpty();
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            if (p.getPersistentData().getLong("goetyarcana.time_slow_until") > now) {
                anyChrono = true;
            }
            if (p.getPersistentData().getInt("goetyarcana.edict_charge") > 0
                    || p.getPersistentData().getInt("goetyarcana.final_edict_charge") > 0
                    || wearingRobe(p)
                    || wearingCoronation(p)
                    || wearingUsurper(p)
                    || (p.isUsingItem() && (hasFocusTag(p.getUseItem(), FOCUS_ID, "omniforge_edict_focus")
                        || hasFocusTag(p.getUseItem(), FINAL_FOCUS_ID, "final_edict_focus")))) {
                anyPlayerEffect = true;
                break;
            }
        }
        boolean anyWardens = OmniforgeLawWardensFX.hasActive();
        if (BURSTS.isEmpty() && SHIELDS.isEmpty() && !anyPlayerEffect && !anyChrono && !anyWardens) return;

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
        if (anyPlayerEffect || anyWardens) {
            ps.pushPose();
            OmniforgeLawWardensFX.renderWorld(ps, buffers, mc, camera, cam, pt, time);
            ps.popPose();
        }
        if (anyChrono) {
            ps.pushPose();
            renderChronoEffects(ps, buffers, mc, camera, cam, pt, time, now);
            ps.popPose();
            buffers.endBatch(RenderType.entityTranslucent(CHRONO_TEX));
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

            // 《万法终敕聚晶》保留地面双层绯红终敕星盘（V5.6 Q 版神卫暂缓）
            int finalSync = p.getPersistentData().getInt("goetyarcana.final_edict_charge");
            int finalLocal = (p.isUsingItem() && !com.goetyarcana.staff.OmniforgeStaff.chained(p.getUseItem())
                    && hasFocusTag(p.getUseItem(), FINAL_FOCUS_ID, "final_edict_focus")) ? p.getTicksUsingItem() : 0;
            int fCharge = Math.max(finalSync, finalLocal);
            if (fCharge > 0) {
                float ratio = Mth.clamp(fCharge / 120.0F, 0.0F, 1.0F);
                float rad = Mth.lerp(ratio, 7.0F, 20.0F);
                drawGroundTile(vc, mat, px, py + 0.09F, pz, rad, time * 0.045F, T_RUNE_RING, 1.0F, 0.32F, 0.44F, 0.46F + 0.36F * ratio);
                drawGroundTile(vc, mat, px, py + 0.16F, pz, rad * 0.62F, -time * 0.075F, T_RUNE_RING, 1.0F, 0.84F, 0.46F, 0.44F + 0.32F * ratio);
            }

            // V5.3《万律加冕法袍》施法无敌绯红古金护罩
            if (wearingCoronation(p) && (p.isUsingItem() || p.getPersistentData().getBoolean("goetyarcana.coronation_invuln"))) {
                drawDomeShell(vc, mat, px, py, pz, 2.35F, time * 0.06F, T_DOME_LATTICE, 1.0F, 0.78F, 0.42F, 0.28F);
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

    // ==================== 原生 HUD：四套独立 6.5s 升华蜕变演出 + 时缓条 ====================

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        GuiGraphics gg = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float pt = event.getPartialTick();

        renderTimeSlowEdgePulse(gg, mc, sw, sh, pt);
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

    /** V5.8c: 已彻底移除顶部细横条，改为结束前 2 秒（<=40t）屏幕四角极克制的淡金 L 形刻度微脉冲。 */
    private static void renderTimeSlowEdgePulse(GuiGraphics gg, Minecraft mc, int sw, int sh, float pt) {
        long now = mc.level.getGameTime();
        long slowUntil = mc.player.getPersistentData().getLong("goetyarcana.time_slow_until");
        if (slowUntil <= now) return;
        float remain = Math.max(0.0F, (slowUntil - now) - pt);
        if (remain > 40.0F) return;
        float enterFade = 1.0F - Mth.clamp((remain - 34.0F) / 6.0F, 0.0F, 1.0F);
        float exitFade = Mth.clamp(remain / 10.0F, 0.0F, 1.0F);
        float pulse = 0.55F + 0.45F * Mth.sin((40.0F - remain) * 0.65F);
        int a = Mth.clamp((int) (255.0F * 0.42F * pulse * enterFade * exitFade), 0, 108);
        if (a <= 4) return;
        int col = (a << 24) | 0xF5DE9A;
        int pad = 10;
        int len = 18;
        // 左上
        gg.fill(pad, pad, pad + len, pad + 2, col);
        gg.fill(pad, pad, pad + 2, pad + len, col);
        // 右上
        gg.fill(sw - pad - len, pad, sw - pad, pad + 2, col);
        gg.fill(sw - pad - 2, pad, sw - pad, pad + len, col);
        // 左下
        gg.fill(pad, sh - pad - 2, pad + len, sh - pad, col);
        gg.fill(pad, sh - pad - len, pad + 2, sh - pad, col);
        // 右下
        gg.fill(sw - pad - len, sh - pad - 2, sw - pad, sh - pad, col);
        gg.fill(sw - pad - 2, sh - pad - len, sw - pad, sh - pad, col);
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
        float u0 = tileU0(tile) + PAD_U, v0 = tileV0(tile) + PAD_V;
        float u1 = tileU0(tile) + 0.125F - PAD_U, v1 = tileV0(tile) + 0.25F - PAD_V;
        int segs = 20, rings = 5;
        for (int ri = 0; ri < rings; ri++) {
            float phi0 = (ri / (float) rings) * (Mth.HALF_PI * 0.92F);
            float phi1 = ((ri + 1) / (float) rings) * (Mth.HALF_PI * 0.92F);
            float r0 = Mth.cos(phi0) * radius, y0 = baseY + Mth.sin(phi0) * (radius * 0.65F);
            float r1 = Mth.cos(phi1) * radius, y1 = baseY + Mth.sin(phi1) * (radius * 0.65F);
            float a0f = a * (ri == 0 ? 0.55F : (1.0F - ri * 0.16F));
            float a1f = a * (1.0F - (ri + 1) * 0.17F);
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

    // ==================== V5.8「时序边界」古金怀表渲染（零蜂窝、零全屏压暗） ====================

    private static final float C_PAD = 2.0F / 256.0F;

    private static void renderChronoEffects(PoseStack ps, MultiBufferSource buffers, Minecraft mc,
                                            Camera camera, Vec3 cam, float pt, float time, long now) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(CHRONO_TEX));
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(mc.player) > 64.0D * 64.0D) continue;
            long slowUntil = p.getPersistentData().getLong("goetyarcana.time_slow_until");
            ChronoState st = CHRONO_STATES.get(p.getId());
            if (slowUntil <= now && st == null) continue;

            float wx = (float) Mth.lerp(pt, p.xo, p.getX());
            float wy = (float) Mth.lerp(pt, p.yo, p.getY());
            float wz = (float) Mth.lerp(pt, p.zo, p.getZ());
            float px = (float) (wx - cam.x);
            float py = (float) (wy - cam.y);
            float pz = (float) (wz - cam.z);
            boolean isSelf = (p == mc.player);

            if (slowUntil > now) {
                float remain = (slowUntil - now) - pt;
                float fade = Mth.clamp(remain / 18.0F, 0.0F, 1.0F);
                float openAge = (st != null) ? Math.max(0.0F, (fxTick - st.startTick) + pt) : 99.0F;
                boolean last3s = remain <= 60.0F;
                float handSpeed = last3s ? 1.85F : 1.0F;

                // 1) 地面古金大时钟刻度盘 + 内细金盘 + 表心齿轮 + 逆行双指针
                Matrix4f mat = ps.last().pose();
                drawChronoGroundDial(vc, mat, px, py + 0.08F, pz, CHRONO_RADIUS, -time * 0.004F, 0.96F, 0.84F, 0.56F, 0.78F * fade);
                drawChronoGroundDial(vc, mat, px, py + 0.13F, pz, 9.8F, time * 0.006F, 0.92F, 0.78F, 0.46F, 0.46F * fade);
                drawChronoGearGround(vc, mat, px, py + 0.15F, pz, 1.85F, -time * 0.025F, 0.74F * fade);
                // 逆时针旋转长分针 & 短时针（last 3s 略微抖动加速）
                float minAngle = -time * 0.032F * handSpeed;
                float hrAngle = -time * 0.008F * handSpeed;
                drawChronoGroundHand(vc, mat, px, py + 0.17F, pz, 13.8F, 1.45F, minAngle, false, 0.92F * fade);
                drawChronoGroundHand(vc, mat, px, py + 0.19F, pz, 8.6F, 1.55F, hrAngle, true, 0.88F * fade);

                // 2) 空中稀疏 12 枚悬浮古金罗马数字 I~XII（半径 13.6F，高度 2.4~4.2F，完全不挡中央视野）
                for (int i = 0; i < 12; i++) {
                    float ang = i * (Mth.TWO_PI / 12.0F) - time * 0.003F;
                    float rx = px + Mth.cos(ang) * 13.6F;
                    float rz = pz + Mth.sin(ang) * 13.6F;
                    float ry = py + 3.0F + Mth.sin(time * 0.045F + i * 0.9F) * 0.55F;
                    float u0 = (i % 4) * 0.125F + C_PAD;
                    float v0 = 0.5F + (i / 4) * 0.125F + C_PAD;
                    float u1 = u0 + 0.125F - C_PAD * 2.0F;
                    float v1 = v0 + 0.125F - C_PAD * 2.0F;
                    float numA = (0.64F + 0.18F * Mth.sin(time * 0.06F + i)) * fade;
                    drawChronoBillboard(ps, vc, camera, rx, ry, rz, 0.52F, 0.0F, u0, v0, u1, v1, 1.0F, 0.93F, 0.72F, numA);
                }

                // 3) 4 组外缘微缩逆行副指针圆章
                for (int i = 0; i < 4; i++) {
                    float ang = i * Mth.HALF_PI + 0.42F + time * 0.004F;
                    float rx = px + Mth.cos(ang) * 11.8F;
                    float rz = pz + Mth.sin(ang) * 11.8F;
                    float ry = py + 3.25F + Mth.cos(time * 0.055F + i * 1.5F) * 0.35F;
                    drawChronoBillboard(ps, vc, camera, rx, ry, rz, 0.46F, -time * 0.04F * handSpeed,
                            0.875F + C_PAD, 0.75F + C_PAD, 1.0F - C_PAD, 0.875F - C_PAD,
                            1.0F, 0.88F, 0.62F, 0.56F * fade);
                }

                // 4) 开启瞬间 0~0.5s (10t)：完整古金经纬时序球罩迅速淡出 + 0~9t 贴地古金时序涟漪波
                if (openAge < CHRONO_OPEN_TICKS) {
                    float ot = Mth.clamp(openAge / (float) CHRONO_OPEN_TICKS, 0.0F, 1.0F);
                    float openA = 0.34F * (float) Math.pow(1.0F - ot, 1.5F);
                    float openR = CHRONO_RADIUS * (0.90F + 0.10F * ot);
                    drawChronoDome(vc, ps.last().pose(), px, py, pz, openR, time * 0.010F, openA);
                }
                if (openAge < 9.0F) {
                    float rt = Mth.clamp(openAge / 9.0F, 0.0F, 1.0F);
                    float easeR = 1.0F - (1.0F - rt) * (1.0F - rt);
                    float waveR = Mth.lerp(easeR, 1.2F, CHRONO_RADIUS + 0.5F);
                    drawChronoGroundDial(vc, ps.last().pose(), px, py + 0.14F, pz, waveR, -openAge * 0.18F,
                            1.0F, 0.94F, 0.72F, 0.72F * (1.0F - rt));
                }

                // 4.5) V5.8c: 被减速目标（敌对生物脚下 + 悬停弹射物中心）微型逆行古金刻度圈（上限 18 个）
                AABB targetBox = new AABB(wx - CHRONO_RADIUS, wy - 6.0D, wz - CHRONO_RADIUS,
                        wx + CHRONO_RADIUS, wy + 10.0D, wz + CHRONO_RADIUS);
                int marked = 0;
                for (Entity ent : mc.level.getEntities(p, targetBox,
                        e -> (e instanceof LivingEntity && !(e instanceof Player)) || e instanceof Projectile)) {
                    double hd = Math.hypot(ent.getX() - wx, ent.getZ() - wz);
                    if (hd > CHRONO_RADIUS) continue;
                    float ex = (float) (Mth.lerp(pt, ent.xo, ent.getX()) - cam.x);
                    float ey = (float) (Mth.lerp(pt, ent.yo, ent.getY()) - cam.y);
                    float ez = (float) (Mth.lerp(pt, ent.zo, ent.getZ()) - cam.z);
                    if (ent instanceof Projectile) {
                        drawChronoBillboard(ps, vc, camera, ex, ey + ent.getBbHeight() * 0.5F, ez,
                                0.34F, -time * 0.12F,
                                0.875F + C_PAD, 0.75F + C_PAD, 1.0F - C_PAD, 0.875F - C_PAD,
                                1.0F, 0.92F, 0.68F, 0.68F * fade);
                    } else {
                        float mRad = Mth.clamp(ent.getBbWidth() * 0.95F, 0.55F, 1.85F);
                        drawChronoGroundDial(vc, ps.last().pose(), ex, ey + 0.10F, ez, mRad, -time * 0.09F,
                                1.0F, 0.88F, 0.56F, 0.58F * fade);
                    }
                    if (++marked >= 18) break;
                }

                // 5) 第三人称 & 领域外观察者：保留完整清透古金经纬时序穹顶
                double camHoriz = Math.hypot(cam.x - wx, cam.z - wz);
                if (!firstPerson || (!isSelf && camHoriz >= CHRONO_RADIUS)) {
                    drawChronoDome(vc, ps.last().pose(), px, py, pz, CHRONO_RADIUS, time * 0.003F, 0.20F * fade);
                } else if (!isSelf && camHoriz > CHRONO_RADIUS - 3.0D && camHoriz < CHRONO_RADIUS + 3.0D) {
                    // 其他玩家贴近边界 <3 格：在其方位显现局部弧形结界
                    float proximity = 1.0F - (float) Math.abs(camHoriz - CHRONO_RADIUS) / 3.0F;
                    float theta = (float) Math.atan2(cam.z - wz, cam.x - wx);
                    drawChronoArcPatch(vc, ps.last().pose(), px, py, pz, CHRONO_RADIUS, theta, 0.42F * fade * proximity);
                } else if (isSelf && firstPerson) {
                    // 施法者本人第一人称：若周边敌人/弹射物处于 12.8~16.5 格边界带，局部亮起对应方位弧膜提醒范围
                    AABB box = new AABB(wx - 17.5D, wy - 6.0D, wz - 17.5D, wx + 17.5D, wy + 8.0D, wz + 17.5D);
                    int shown = 0;
                    for (Entity ent : mc.level.getEntities(p, box, e -> (e instanceof LivingEntity && !(e instanceof Player)) || e instanceof Projectile)) {
                        double hd = Math.hypot(ent.getX() - wx, ent.getZ() - wz);
                        if (hd >= 12.8D && hd <= 16.5D) {
                            float prox = 1.0F - (float) Math.abs(hd - CHRONO_RADIUS) / 3.4F;
                            prox = Mth.clamp(prox, 0.25F, 1.0F);
                            float theta = (float) Math.atan2(ent.getZ() - wz, ent.getX() - wx);
                            drawChronoArcPatch(vc, ps.last().pose(), px, py, pz, CHRONO_RADIUS, theta, 0.34F * fade * prox);
                            if (++shown >= 6) break;
                        }
                    }
                }
            } else if (st != null && st.endPlayed) {
                // 6) 结束瞬间 0~24t (1.2s)：指针骤然正向高速回拨 + 36 枚金色时序碎片向外飘散消散
                float eAge = (fxTick - st.endTick) + pt;
                if (eAge >= 0.0F && eAge < CHRONO_END_TICKS) {
                    float t = Mth.clamp(eAge / (float) CHRONO_END_TICKS, 0.0F, 1.0F);
                    float fade = 1.0F - t * t;
                    float ex = (float) (st.lastX - cam.x);
                    float ey = (float) (st.lastY - cam.y);
                    float ez = (float) (st.lastZ - cam.z);
                    Matrix4f mat = ps.last().pose();
                    drawChronoGroundDial(vc, mat, ex, ey + 0.08F, ez, CHRONO_RADIUS * (1.0F + t * 0.04F),
                            t * 0.16F, 1.0F, 0.90F, 0.62F, 0.52F * fade);
                    drawChronoGroundHand(vc, mat, ex, ey + 0.17F, ez, 13.8F, 1.45F, t * 2.4F, false, 0.78F * fade);
                    drawChronoGroundHand(vc, mat, ex, ey + 0.19F, ez, 8.6F, 1.55F, t * 1.1F, true, 0.72F * fade);
                    for (int i = 0; i < 36; i++) {
                        float seed = st.shatterAngle + i * 2.39996F;
                        float baseR = 4.2F + (i % 6) * 2.0F;
                        float rad = baseR + t * (2.6F + (i % 3) * 1.1F);
                        float sx = ex + Mth.cos(seed) * rad;
                        float sz = ez + Mth.sin(seed) * rad;
                        float sy = ey + 0.45F + (i % 4) * 0.55F + t * (1.5F + (i % 5) * 0.35F);
                        int fi = i & 3;
                        float u0 = fi * 0.125F + C_PAD;
                        float v0 = 0.875F + C_PAD;
                        float u1 = u0 + 0.125F - C_PAD * 2.0F;
                        float v1 = 1.0F - C_PAD;
                        drawChronoBillboard(ps, vc, camera, sx, sy, sz, 0.30F + (i % 3) * 0.09F,
                                seed + t * 3.8F, u0, v0, u1, v1, 1.0F, 0.90F, 0.58F, 0.88F * fade);
                    }
                }
            }
        }

        // V5.8c: 渲染玩家 16px 原生方块「时序残影」（第一人称隐藏本人，第三人称与队友视角完整可见）
        for (ChronoGhost g : CHRONO_GHOSTS) {
            if (g.playerId == mc.player.getId() && firstPerson) continue;
            drawChronoPlayerGhost(ps, vc, cam, g, pt);
        }
    }

    private static void drawChronoPlayerGhost(PoseStack ps, VertexConsumer vc, Vec3 cam, ChronoGhost g, float pt) {
        float life = Mth.clamp((g.age + pt) / (float) g.maxAge, 0.0F, 1.0F);
        float alpha = 0.48F * (1.0F - life) * (1.0F - life * 0.45F);
        if (alpha <= 0.02F) return;
        float r = Mth.lerp(life, 1.00F, 0.62F);
        float gr = Mth.lerp(life, 0.88F, 0.44F);
        float b = Mth.lerp(life, 0.56F, 0.96F);
        float swing = Mth.cos(g.swingPhase * 0.6662F) * 0.95F * g.swingAmt;
        float crouchOff = g.crouching ? -0.14F : 0.0F;

        ps.pushPose();
        ps.translate(g.x - cam.x, g.y - cam.y + crouchOff, g.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180.0F - g.bodyYaw));

        // 躯干 (0.5 x 0.75 x 0.25)
        drawGhostBox(ps, vc, -0.25F, 0.75F, -0.125F, 0.25F, 1.50F, 0.125F, r, gr, b, alpha);

        // 头部 (0.5 x 0.5 x 0.5)
        ps.pushPose();
        ps.translate(0.0F, 1.50F, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(g.bodyYaw - g.headYaw));
        ps.mulPose(Axis.XP.rotationDegrees(g.headPitch * 0.65F));
        drawGhostBox(ps, vc, -0.25F, 0.0F, -0.25F, 0.25F, 0.50F, 0.25F,
                Math.min(1.0F, r + 0.06F), Math.min(1.0F, gr + 0.04F), Math.min(1.0F, b + 0.06F), alpha);
        ps.popPose();

        // 左臂
        ps.pushPose();
        ps.translate(-0.375F, 1.40F, 0.0F);
        ps.mulPose(Axis.XP.rotation(-swing));
        drawGhostBox(ps, vc, -0.125F, -0.65F, -0.125F, 0.125F, 0.10F, 0.125F, r, gr, b, alpha * 0.92F);
        ps.popPose();

        // 右臂
        ps.pushPose();
        ps.translate(0.375F, 1.40F, 0.0F);
        ps.mulPose(Axis.XP.rotation(swing));
        drawGhostBox(ps, vc, -0.125F, -0.65F, -0.125F, 0.125F, 0.10F, 0.125F, r, gr, b, alpha * 0.92F);
        ps.popPose();

        // 左腿
        ps.pushPose();
        ps.translate(-0.125F, 0.75F, 0.0F);
        ps.mulPose(Axis.XP.rotation(swing * 0.90F));
        drawGhostBox(ps, vc, -0.125F, -0.75F, -0.125F, 0.125F, 0.0F, 0.125F, r * 0.92F, gr * 0.90F, b, alpha * 0.88F);
        ps.popPose();

        // 右腿
        ps.pushPose();
        ps.translate(0.125F, 0.75F, 0.0F);
        ps.mulPose(Axis.XP.rotation(-swing * 0.90F));
        drawGhostBox(ps, vc, -0.125F, -0.75F, -0.125F, 0.125F, 0.0F, 0.125F, r * 0.92F, gr * 0.90F, b, alpha * 0.88F);
        ps.popPose();

        ps.popPose();
    }

    private static void drawGhostBox(PoseStack ps, VertexConsumer vc,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float r, float g, float b, float a) {
        float u0 = 0.875F + C_PAD;
        float v0 = 0.625F + C_PAD;
        float u1 = 1.0F - C_PAD;
        float v1 = 0.75F - C_PAD;
        Matrix4f mat = ps.last().pose();
        // +Z Front
        vc.vertex(mat, x0, y0, z1).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x1, y0, z1).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, x0, y1, z1).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        // -Z Back
        vc.vertex(mat, x1, y0, z0).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, x0, y1, z0).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, x1, y1, z0).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        // +X Right
        vc.vertex(mat, x1, y0, z1).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(1, 0, 0).endVertex();
        vc.vertex(mat, x1, y0, z0).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(1, 0, 0).endVertex();
        vc.vertex(mat, x1, y1, z0).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(1, 0, 0).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(1, 0, 0).endVertex();
        // -X Left
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(-1, 0, 0).endVertex();
        vc.vertex(mat, x0, y0, z1).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(-1, 0, 0).endVertex();
        vc.vertex(mat, x0, y1, z1).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(-1, 0, 0).endVertex();
        vc.vertex(mat, x0, y1, z0).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(-1, 0, 0).endVertex();
        // +Y Top
        vc.vertex(mat, x0, y1, z1).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x1, y1, z0).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        vc.vertex(mat, x0, y1, z0).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        // -Y Bottom
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        vc.vertex(mat, x1, y0, z0).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        vc.vertex(mat, x1, y0, z1).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        vc.vertex(mat, x0, y0, z1).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
    }

    private static void drawChronoGroundDial(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                             float half, float rot, float r, float g, float b, float a) {
        float u0 = C_PAD, v0 = C_PAD, u1 = 0.5F - C_PAD, v1 = 0.5F - C_PAD;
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

    private static void drawChronoGearGround(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                             float half, float rot, float a) {
        float u0 = 0.875F + C_PAD, v0 = 0.5F + C_PAD, u1 = 1.0F - C_PAD, v1 = 0.625F - C_PAD;
        float co = Mth.cos(rot), si = Mth.sin(rot);
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        float[][] uvs = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(1.0F, 0.90F, 0.62F, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
        for (int i = 3; i >= 0; i--) {
            float rx = corners[i][0] * co - corners[i][1] * si;
            float rz = corners[i][0] * si + corners[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(1.0F, 0.90F, 0.62F, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        }
    }

    private static void drawChronoGroundHand(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                             float length, float halfW, float angle, boolean hourHand, float a) {
        float u0 = (hourHand ? 0.6875F : 0.5F) + C_PAD;
        float u1 = (hourHand ? 0.875F : 0.6875F) - C_PAD;
        float vTip = 0.5F + C_PAD;
        float vPiv = 1.0F - C_PAD;
        float back = length * 0.11F;
        float co = Mth.cos(angle), si = Mth.sin(angle);
        // 局部：-z 为指针尖端，+z 为轴心后尾
        float[][] local = {{-halfW, -length}, {halfW, -length}, {halfW, back}, {-halfW, back}};
        float[][] uvs = {{u0, vTip}, {u1, vTip}, {u1, vPiv}, {u0, vPiv}};
        for (int i = 0; i < 4; i++) {
            float rx = local[i][0] * co - local[i][1] * si;
            float rz = local[i][0] * si + local[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(1.0F, 0.93F, 0.72F, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
        }
        for (int i = 3; i >= 0; i--) {
            float rx = local[i][0] * co - local[i][1] * si;
            float rz = local[i][0] * si + local[i][1] * co;
            vc.vertex(mat, cx + rx, cy, cz + rz).color(1.0F, 0.93F, 0.72F, a).uv(uvs[i][0], uvs[i][1])
                    .overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
        }
    }

    private static void drawChronoDome(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                       float radius, float rot, float a) {
        float u0 = 0.5F + C_PAD, v0 = C_PAD, u1 = 1.0F - C_PAD, v1 = 0.5F - C_PAD;
        int segs = 24, rings = 5;
        for (int ri = 0; ri < rings; ri++) {
            float phi0 = (ri / (float) rings) * (Mth.HALF_PI * 0.90F);
            float phi1 = ((ri + 1) / (float) rings) * (Mth.HALF_PI * 0.90F);
            float r0 = Mth.cos(phi0) * radius, y0 = baseY + Mth.sin(phi0) * (radius * 0.62F);
            float r1 = Mth.cos(phi1) * radius, y1 = baseY + Mth.sin(phi1) * (radius * 0.62F);
            float a0f = a * (ri == 0 ? 0.65F : (1.0F - ri * 0.16F));
            float a1f = a * (1.0F - (ri + 1) * 0.18F);
            for (int si = 0; si < segs; si++) {
                float th0 = rot + si * (Mth.TWO_PI / segs);
                float th1 = rot + (si + 1) * (Mth.TWO_PI / segs);
                float x00 = cx + Mth.cos(th0) * r0, z00 = cz + Mth.sin(th0) * r0;
                float x10 = cx + Mth.cos(th1) * r0, z10 = cz + Mth.sin(th1) * r0;
                float x11 = cx + Mth.cos(th1) * r1, z11 = cz + Mth.sin(th1) * r1;
                float x01 = cx + Mth.cos(th0) * r1, z01 = cz + Mth.sin(th0) * r1;
                vc.vertex(mat, x00, y0, z00).color(0.98F, 0.87F, 0.58F, a0f).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x10, y0, z10).color(0.98F, 0.87F, 0.58F, a0f).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x11, y1, z11).color(0.98F, 0.87F, 0.58F, a1f).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x01, y1, z01).color(0.98F, 0.87F, 0.58F, a1f).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x01, y1, z01).color(0.98F, 0.87F, 0.58F, a1f).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x11, y1, z11).color(0.98F, 0.87F, 0.58F, a1f).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x10, y0, z10).color(0.98F, 0.87F, 0.58F, a0f).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x00, y0, z00).color(0.98F, 0.87F, 0.58F, a0f).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
            }
        }
    }

    private static void drawChronoArcPatch(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                           float radius, float centerTheta, float a) {
        if (a <= 0.015F) return;
        float u0 = 0.5F + C_PAD, v0 = C_PAD, u1 = 1.0F - C_PAD, v1 = 0.5F - C_PAD;
        int hSegs = 6, vRings = 3;
        float span = 0.42F; // ±24°
        float maxPhi = 0.80F; // ~46°
        for (int vi = 0; vi < vRings; vi++) {
            float p0 = (vi / (float) vRings) * maxPhi;
            float p1 = ((vi + 1) / (float) vRings) * maxPhi;
            float r0 = Mth.cos(p0) * radius, y0 = baseY + Mth.sin(p0) * (radius * 0.62F);
            float r1 = Mth.cos(p1) * radius, y1 = baseY + Mth.sin(p1) * (radius * 0.62F);
            float vf0 = 1.0F - (vi / (float) vRings) * 0.55F;
            float vf1 = 1.0F - ((vi + 1) / (float) vRings) * 0.72F;
            for (int hi = 0; hi < hSegs; hi++) {
                float uA = hi / (float) hSegs;
                float uB = (hi + 1) / (float) hSegs;
                float t0 = centerTheta + (uA * 2.0F - 1.0F) * span;
                float t1 = centerTheta + (uB * 2.0F - 1.0F) * span;
                float hf0 = Mth.sin(uA * Mth.PI);
                float hf1 = Mth.sin(uB * Mth.PI);
                float a00 = a * vf0 * hf0, a10 = a * vf0 * hf1;
                float a11 = a * vf1 * hf1, a01 = a * vf1 * hf0;
                float x00 = cx + Mth.cos(t0) * r0, z00 = cz + Mth.sin(t0) * r0;
                float x10 = cx + Mth.cos(t1) * r0, z10 = cz + Mth.sin(t1) * r0;
                float x11 = cx + Mth.cos(t1) * r1, z11 = cz + Mth.sin(t1) * r1;
                float x01 = cx + Mth.cos(t0) * r1, z01 = cz + Mth.sin(t0) * r1;
                float tu0 = Mth.lerp(uA, u0, u1), tu1 = Mth.lerp(uB, u0, u1);
                vc.vertex(mat, x00, y0, z00).color(1.0F, 0.90F, 0.62F, a00).uv(tu0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x10, y0, z10).color(1.0F, 0.90F, 0.62F, a10).uv(tu1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x11, y1, z11).color(1.0F, 0.90F, 0.62F, a11).uv(tu1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x01, y1, z01).color(1.0F, 0.90F, 0.62F, a01).uv(tu0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x01, y1, z01).color(1.0F, 0.90F, 0.62F, a01).uv(tu0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x11, y1, z11).color(1.0F, 0.90F, 0.62F, a11).uv(tu1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x10, y0, z10).color(1.0F, 0.90F, 0.62F, a10).uv(tu1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
                vc.vertex(mat, x00, y0, z00).color(1.0F, 0.90F, 0.62F, a00).uv(tu0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, -1, 0).endVertex();
            }
        }
    }

    private static void drawChronoBillboard(PoseStack ps, VertexConsumer vc, Camera camera,
                                            float cx, float cy, float cz, float half, float spinRad,
                                            float u0, float v0, float u1, float v1,
                                            float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        ps.pushPose();
        ps.translate(cx, cy, cz);
        ps.mulPose(camera.rotation());
        if (spinRad != 0.0F) {
            ps.mulPose(Axis.ZP.rotation(spinRad));
        }
        Matrix4f mat = ps.last().pose();
        vc.vertex(mat, -half, -half, 0.0F).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, half, -half, 0.0F).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, half, half, 0.0F).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, -half, half, 0.0F).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(mat, -half, half, 0.0F).color(r, g, b, a).uv(u0, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, half, half, 0.0F).color(r, g, b, a).uv(u1, v0).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, half, -half, 0.0F).color(r, g, b, a).uv(u1, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        vc.vertex(mat, -half, -half, 0.0F).color(r, g, b, a).uv(u0, v1).overlayCoords(0).uv2(FULL_BRIGHT).normal(0, 0, -1).endVertex();
        ps.popPose();
    }
}
