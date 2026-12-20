package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.goetyarcana.entity.SoulCantorEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * 「魂渊双卫 · 同契双翼」对称一体式定制 Boss 血条 HUD（256×128 图集，不显示具体血量数值）。
 * <ul>
 *   <li>零新增网络包：客户端每 tick 扫描玩家 28 格内最近的 {@link SoulBulwarkEntity} 与 {@link SoulCantorEntity}，
 *       直接读取现有 SynchedEntityData 驱动全部联动演出；</li>
 *   <li>左翼（蚀魂重卫）血条锚定中央魂印向左铺开，右翼（蚀魂咏者）向右铺开，掉血从外端向中央收缩；</li>
 *   <li>实时联动：同契青蓝菱印 / 替妻挡刀盾闪微震 / 续魂吟唱流光穿印 / 破盾断契裂徽 / 一方阵亡碎翼焦骸 + 幸存者绯紫狂暴满血。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SanctumDuoBossBannerHud implements IGuiOverlay {

    private static final int ATLAS_W = 256;
    private static final int ATLAS_H = 128;
    private static final int FRAME_W = 256;
    private static final int FRAME_H = 26;
    private static final int SLOT_W = 92;
    private static final int SLOT_H = 10;
    private static final int SEAL_SIZE = 28;
    private static final int ICON_SIZE = 16;
    private static final int PLAQUE_W = 120;
    private static final int PLAQUE_H = 20;

    private static final double SCAN_RADIUS = 28.0D;
    private static final double BOND_RANGE_SQR = 14.0D * 14.0D;
    private static final int INTRO_DURATION = 36;
    private static final int DEATH_DURATION = 42;

    private static final ResourceLocation BAR_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/sanctum_duo_boss_bar.png");

    private static final class HudShard {
        float x, y, vx, vy;
        int age = 0;
        final int life;
        final int rgb;

        HudShard(float x, float y, float vx, float vy, int life, int rgb) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.rgb = rgb;
        }
    }

    // 左翼（重卫）状态
    private static int bulwarkId = -1;
    private static boolean bulwarkSeen = false;
    private static boolean bulwarkAlive = false;
    private static boolean bulwarkFallen = false;
    private static float bulwarkHp = 1.0F;
    private static float bulwarkTrail = 1.0F;
    private static boolean bulwarkBroken = false;
    private static boolean bulwarkEnraged = false;
    private static int bulwarkEnrageAnim = 0;
    private static int bulwarkGuardFlash = 0;
    private static int bulwarkSlamTicks = 0;

    // 右翼（咏者）状态
    private static int cantorId = -1;
    private static boolean cantorSeen = false;
    private static boolean cantorAlive = false;
    private static boolean cantorFallen = false;
    private static float cantorHp = 1.0F;
    private static float cantorTrail = 1.0F;
    private static boolean cantorChanting = false;
    private static boolean cantorEnraged = false;
    private static int cantorEnrageAnim = 0;
    private static int cantorCastTicks = 0;

    // 全局演出状态
    private static boolean active = false;
    private static boolean bonded = false;
    private static boolean dyingState = false;
    private static int deathAge = 0;
    private static boolean deathShardsFired = false;
    private static int introAge = 0;
    private static boolean introPlaying = false;
    private static int graceOutOfRangeTicks = 0;
    private static int sheenTicks = 0;
    private static int hudTicks = 0;
    private static float smoothTopOffset = -1.0F;
    private static Boolean topTooltipModLoaded;
    private static final List<HudShard> HUD_SHARDS = new ArrayList<>();

    private SanctumDuoBossBannerHud() {
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "sanctum_duo_boss_banner",
                new SanctumDuoBossBannerHud());
    }

    /** FORGE 总线钩子：每客户端 tick 扫描附近双卫并处理退出清理，零新增网络包。 */
    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ClientHooks {
        private ClientHooks() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                tickClient();
            }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
        }
    }

    private static boolean hasTopTooltipMod() {
        if (topTooltipModLoaded == null) {
            try {
                ModList modList = ModList.get();
                topTooltipModLoaded = modList != null && (
                        modList.isLoaded("jade")
                                || modList.isLoaded("wthit")
                                || modList.isLoaded("theoneprobe")
                );
            } catch (Throwable ignored) {
                topTooltipModLoaded = Boolean.FALSE;
            }
        }
        return topTooltipModLoaded;
    }

    private static float computeTargetTopOffset(Minecraft mc, int screenHeight) {
        if (!hasTopTooltipMod() || screenHeight < 220) {
            return 0.0F;
        }
        float target = 84.0F;
        if (mc != null && mc.crosshairPickEntity instanceof LivingEntity looked) {
            int effects = looked.getActiveEffects().size();
            if (effects > 0) {
                target = Math.max(target, 102.0F + Math.min(5, effects) * 12.0F);
            }
        }
        return Math.min(target, Math.max(96.0F, screenHeight * 0.40F));
    }

    public static void tickClient() {
        hudTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (active || !HUD_SHARDS.isEmpty()) {
                clear();
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        // 扫描 28 格内最近的活跃男（重卫）与女（咏者）：雕像沉睡期隐藏血条，进入死亡动画即视为已陨落
        AABB box = mc.player.getBoundingBox().inflate(SCAN_RADIUS);
        List<SoulBulwarkEntity> bulwarks = mc.level.getEntitiesOfClass(SoulBulwarkEntity.class, box,
                e -> e.isAlive() && !e.isDormant() && e.getDeathAnimTicks() == 0);
        List<SoulCantorEntity> cantors = mc.level.getEntitiesOfClass(SoulCantorEntity.class, box,
                e -> e.isAlive() && !e.isDormant() && e.getDeathAnimTicks() == 0);
        SoulBulwarkEntity nearestB = bulwarks.stream()
                .min(Comparator.comparingDouble(mc.player::distanceToSqr)).orElse(null);
        SoulCantorEntity nearestC = cantors.stream()
                .min(Comparator.comparingDouble(mc.player::distanceToSqr)).orElse(null);

        boolean foundAny = (nearestB != null || nearestC != null);

        // 双方均不在范围内
        if (!foundAny) {
            if (active && !dyingState) {
                // 若此前见到过且至少一方在 28 格内刚刚死亡，则直接触发全灭崩碎退场
                boolean justKilledAll = (bulwarkSeen && !bulwarkAlive) || (cantorSeen && !cantorAlive);
                if (justKilledAll && (bulwarkFallen || cantorFallen || bulwarkHp <= 0.12F || cantorHp <= 0.12F)) {
                    enterDeathState();
                } else if (++graceOutOfRangeTicks > 36) {
                    clear();
                    return;
                }
            }
        } else {
            graceOutOfRangeTicks = 0;
            // 首次遭遇或重新开始一场遭遇战
            if (!active || (dyingState && deathAge > 6)) {
                resetEncounterState();
                active = true;
                introPlaying = true;
                introAge = 0;
            }
            if (dyingState) {
                // 新的夫妻重新刷出
                dyingState = false;
                deathAge = 0;
                deathShardsFired = false;
            }

            // 更新重卫数据
            boolean prevBAlive = bulwarkAlive;
            boolean prevBEnraged = bulwarkEnraged;
            int prevBFlash = bulwarkGuardFlash;
            if (nearestB != null) {
                boolean switched = (nearestB.getId() != bulwarkId);
                bulwarkId = nearestB.getId();
                bulwarkSeen = true;
                bulwarkAlive = true;
                bulwarkFallen = false;
                float ratio = Mth.clamp(nearestB.getHealth() / Math.max(1.0F, nearestB.getMaxHealth()), 0.0F, 1.0F);
                bulwarkHp = ratio;
                if (switched || ratio > bulwarkTrail) {
                    bulwarkTrail = ratio;
                }
                bulwarkBroken = nearestB.shieldBroken();
                bulwarkEnraged = nearestB.isEnraged();
                bulwarkEnrageAnim = nearestB.getEnrageAnimTicks();
                bulwarkGuardFlash = nearestB.getGuardFlashTicks();
                bulwarkSlamTicks = nearestB.getSlamTicks();
                if (bulwarkGuardFlash > prevBFlash && bulwarkGuardFlash > 0) {
                    sheenTicks = Math.max(sheenTicks, 14);
                }
                if (!prevBEnraged && bulwarkEnraged) {
                    spawnEnrageShards(-1);
                    sheenTicks = 22;
                }
            } else {
                if (prevBAlive && bulwarkSeen) {
                    bulwarkFallen = true;
                    bulwarkHp = 0.0F;
                    spawnWingBreakShards(-1);
                }
                bulwarkAlive = false;
                bulwarkBroken = false;
                bulwarkGuardFlash = 0;
                bulwarkSlamTicks = 0;
            }

            // 更新咏者数据
            boolean prevCAlive = cantorAlive;
            boolean prevCEnraged = cantorEnraged;
            if (nearestC != null) {
                boolean switched = (nearestC.getId() != cantorId);
                cantorId = nearestC.getId();
                cantorSeen = true;
                cantorAlive = true;
                cantorFallen = false;
                float ratio = Mth.clamp(nearestC.getHealth() / Math.max(1.0F, nearestC.getMaxHealth()), 0.0F, 1.0F);
                cantorHp = ratio;
                if (switched || ratio > cantorTrail) {
                    cantorTrail = ratio;
                }
                cantorChanting = nearestC.isChanting();
                cantorEnraged = nearestC.isEnraged();
                cantorEnrageAnim = nearestC.getEnrageAnimTicks();
                cantorCastTicks = nearestC.getCastTicks();
                if (!prevCEnraged && cantorEnraged) {
                    spawnEnrageShards(1);
                    sheenTicks = 22;
                }
            } else {
                if (prevCAlive && cantorSeen) {
                    cantorFallen = true;
                    cantorHp = 0.0F;
                    spawnWingBreakShards(1);
                }
                cantorAlive = false;
                cantorChanting = false;
                cantorCastTicks = 0;
            }

            // 双方均曾见到但一方缺席，标为阵亡残骸态
            if (bulwarkSeen && !bulwarkAlive) {
                bulwarkFallen = true;
            }
            if (cantorSeen && !cantorAlive) {
                cantorFallen = true;
            }

            bonded = (nearestB != null && nearestC != null
                    && !bulwarkEnraged && !cantorEnraged
                    && !bulwarkBroken
                    && nearestB.distanceToSqr(nearestC) <= BOND_RANGE_SQR);
        }

        // 缓降残影条
        bulwarkTrail = (bulwarkTrail > bulwarkHp)
                ? Math.max(bulwarkHp, bulwarkTrail - Math.max(0.004F, (bulwarkTrail - bulwarkHp) * 0.14F))
                : bulwarkHp;
        cantorTrail = (cantorTrail > cantorHp)
                ? Math.max(cantorHp, cantorTrail - Math.max(0.004F, (cantorTrail - cantorHp) * 0.14F))
                : cantorHp;

        if (introPlaying && ++introAge >= INTRO_DURATION) {
            introPlaying = false;
        }
        if (sheenTicks > 0) {
            sheenTicks--;
        }

        // Jade / WTHIT / TOP 顶部高度平滑避让
        int sh = mc.getWindow().getGuiScaledHeight();
        float targetOffset = computeTargetTopOffset(mc, sh);
        if (smoothTopOffset < 0.0F) {
            smoothTopOffset = targetOffset;
        } else {
            smoothTopOffset = Mth.lerp(0.28F, smoothTopOffset, targetOffset);
        }

        // 全灭退场
        if (dyingState) {
            deathAge++;
            if (!deathShardsFired && deathAge >= 12) {
                deathShardsFired = true;
                spawnDeathAllShards();
            }
            if (deathAge >= DEATH_DURATION && HUD_SHARDS.isEmpty()) {
                clear();
                return;
            }
        }

        // 粒子碎片更新
        synchronized (HUD_SHARDS) {
            Iterator<HudShard> it = HUD_SHARDS.iterator();
            while (it.hasNext()) {
                HudShard s = it.next();
                s.x += s.vx;
                s.y += s.vy;
                s.vy += 0.22F;
                if (++s.age >= s.life) {
                    it.remove();
                }
            }
        }
    }

    private static void enterDeathState() {
        dyingState = true;
        deathAge = 0;
        deathShardsFired = false;
        introPlaying = false;
        bonded = false;
        bulwarkHp = 0.0F;
        cantorHp = 0.0F;
        if (bulwarkSeen) bulwarkFallen = true;
        if (cantorSeen) cantorFallen = true;
    }

    private static void resetEncounterState() {
        bulwarkId = -1;
        bulwarkSeen = false;
        bulwarkAlive = false;
        bulwarkFallen = false;
        bulwarkHp = 1.0F;
        bulwarkTrail = 1.0F;
        bulwarkBroken = false;
        bulwarkEnraged = false;
        bulwarkEnrageAnim = 0;
        bulwarkGuardFlash = 0;
        bulwarkSlamTicks = 0;

        cantorId = -1;
        cantorSeen = false;
        cantorAlive = false;
        cantorFallen = false;
        cantorHp = 1.0F;
        cantorTrail = 1.0F;
        cantorChanting = false;
        cantorEnraged = false;
        cantorEnrageAnim = 0;
        cantorCastTicks = 0;

        bonded = false;
        dyingState = false;
        deathAge = 0;
        deathShardsFired = false;
        sheenTicks = 0;
        graceOutOfRangeTicks = 0;
    }

    public static void clear() {
        resetEncounterState();
        active = false;
        introPlaying = false;
        introAge = 0;
        smoothTopOffset = -1.0F;
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
        }
    }

    private static void spawnWingBreakShards(int side) {
        synchronized (HUD_SHARDS) {
            for (int i = 0; i < 24; i++) {
                float u = i / 23.0F;
                float ox = side * (16.0F + u * 88.0F);
                int rgb = (i % 3 == 0) ? 0x5CEEFF : ((i % 3 == 1) ? 0x8C58D6 : 0x262C3C);
                HUD_SHARDS.add(new HudShard(
                        ox, (i % 2 == 0) ? -3.0F : 3.0F,
                        side * (0.8F + u * 2.4F) + ((i % 3) - 1) * 0.7F,
                        -1.6F - (i % 5) * 0.45F,
                        20 + (i % 10), rgb
                ));
            }
        }
    }

    private static void spawnEnrageShards(int side) {
        synchronized (HUD_SHARDS) {
            for (int i = 0; i < 36; i++) {
                float u = (i / 35.0F) - 0.5F;
                float ox = side * (22.0F + (i % 18) * 4.2F) + u * 18.0F;
                int rgb = (i % 3 == 0) ? 0xFFE0EC : ((i % 3 == 1) ? 0xEE386C : 0xA81A48);
                HUD_SHARDS.add(new HudShard(
                        ox, (i % 2 == 0) ? -4.0F : 4.0F,
                        u * 4.8F + side * 0.9F,
                        -2.2F - (i % 6) * 0.48F,
                        24 + (i % 12), rgb
                ));
            }
        }
    }

    private static void spawnDeathAllShards() {
        synchronized (HUD_SHARDS) {
            for (int i = 0; i < 48; i++) {
                float u = (i / 47.0F) - 0.5F;
                int mod = i % 3;
                int rgb = mod == 0 ? 0xEE386C : (mod == 1 ? 0x70EEFF : 0x9A60E0);
                HUD_SHARDS.add(new HudShard(
                        u * 212.0F, (i % 2 == 0) ? -3.0F : 3.0F,
                        u * 5.6F + ((i % 3) - 1) * 0.9F,
                        -2.0F - (i % 7) * 0.5F,
                        24 + (i % 10), rgb
                ));
            }
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if ((!active && HUD_SHARDS.isEmpty()) || screenWidth < 200) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        boolean anyEnraged = (bulwarkAlive && bulwarkEnraged) || (cantorAlive && cantorEnraged);
        float alpha = 1.0F;
        float wingSlide = 1.0F;
        float barFillScale = 1.0F;
        float titleAlpha = 1.0F;

        if (introPlaying) {
            float p = Mth.clamp((introAge + partialTick) / INTRO_DURATION, 0.0F, 1.0F);
            alpha = Mth.clamp(p * 3.0F, 0.0F, 1.0F);
            wingSlide = easeOutCubic(Mth.clamp((p - 0.10F) / 0.52F, 0.0F, 1.0F));
            barFillScale = easeOutCubic(Mth.clamp((p - 0.32F) / 0.55F, 0.0F, 1.0F));
            titleAlpha = Mth.clamp((p - 0.55F) / 0.38F, 0.0F, 1.0F);
        } else if (dyingState) {
            float dp = Mth.clamp((deathAge + partialTick) / DEATH_DURATION, 0.0F, 1.0F);
            alpha = Mth.clamp(1.0F - (dp - 0.35F) / 0.65F, 0.0F, 1.0F);
            titleAlpha = alpha;
        }

        float topOffset = smoothTopOffset < 0.0F ? computeTargetTopOffset(mc, screenHeight) : smoothTopOffset;
        int centerX = screenWidth / 2;
        int barX = centerX - FRAME_W / 2;
        int barY = Math.round(24.0F + topOffset);

        // 挡刀盾闪与重锤冲击微震
        int shakeX = 0;
        int shakeY = 0;
        if (bulwarkGuardFlash > 0) {
            shakeX = ((hudTicks % 2 == 0) ? -1 : 1);
        } else if (bulwarkSlamTicks > 0 && bulwarkSlamTicks <= 12) {
            shakeY = ((hudTicks % 2 == 0) ? 1 : -1);
        }
        int drawX = barX + shakeX;
        int drawY = barY + shakeY;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1. 顶部羽化标题铭牌（无具体血量数字）
        if (titleAlpha > 0.02F) {
            int plaqueY = drawY - 18;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, titleAlpha * 0.96F);
            graphics.blit(BAR_TEX, centerX - PLAQUE_W / 2, plaqueY,
                    136, anyEnraged ? 106 : 84, PLAQUE_W, PLAQUE_H, ATLAS_W, ATLAS_H);
            String titleKey = (bulwarkAlive && bulwarkEnraged) ? "hud.goetyarcana.sanctum_duo.enraged_bulwark"
                    : (cantorAlive && cantorEnraged) ? "hud.goetyarcana.sanctum_duo.enraged_cantor"
                    : "hud.goetyarcana.sanctum_duo.title";
            Component title = Component.translatable(titleKey);
            int titleColor = anyEnraged ? 0xFF9AC0 : 0xB8F4FF;
            int ta = Mth.clamp((int) (titleAlpha * 255.0F), 4, 255);
            graphics.drawCenteredString(mc.font, title, centerX, plaqueY + 6, (ta << 24) | titleColor);
        }

        // 2. 主框架（进场期双翼自中央对称滑开）
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        if (wingSlide >= 0.999F) {
            graphics.blit(BAR_TEX, drawX, drawY, 0, 0, FRAME_W, FRAME_H, ATLAS_W, ATLAS_H);
        } else {
            int halfW = Math.max(12, Math.round(116 * wingSlide));
            int leftSrcX = 116 - halfW;
            graphics.blit(BAR_TEX, drawX + leftSrcX, drawY, leftSrcX, 0, halfW, FRAME_H, ATLAS_W, ATLAS_H);
            graphics.blit(BAR_TEX, drawX + 140, drawY, 140, 0, halfW, FRAME_H, ATLAS_W, ATLAS_H);
        }

        // 3. 左翼（蚀魂重卫）槽位与血条：锚定中央 (barX + 116) 向左铺开
        int leftSlotX = drawX + 24;
        int rightSlotX = drawX + 140;
        int slotY = drawY + 8;

        if (wingSlide > 0.35F) {
            // 左槽底
            if (bulwarkFallen && !bulwarkAlive) {
                graphics.blit(BAR_TEX, leftSlotX, slotY, 96, 28, SLOT_W, SLOT_H, ATLAS_W, ATLAS_H);
            } else {
                graphics.blit(BAR_TEX, leftSlotX, slotY, 0, 28, SLOT_W, SLOT_H, ATLAS_W, ATLAS_H);
                int bTrailW = Math.round(SLOT_W * bulwarkTrail * barFillScale);
                if (bTrailW > 0) {
                    int trailCol = (Mth.clamp((int) (alpha * 170.0F), 0, 255) << 24) | (bulwarkEnraged ? 0xFFAEC4 : 0xD8F8FF);
                    graphics.fill(leftSlotX + SLOT_W - bTrailW, slotY + 1, leftSlotX + SLOT_W, slotY + SLOT_H - 1, trailCol);
                }
                int bFillW = Math.round(SLOT_W * bulwarkHp * barFillScale);
                if (bFillW > 0) {
                    int srcU = SLOT_W - bFillW;
                    int srcV = bulwarkEnraged ? 52 : 40;
                    if (bulwarkEnraged || bulwarkSlamTicks > 0) {
                        float pulse = 0.88F + 0.12F * Mth.sin((hudTicks + partialTick) * (bulwarkSlamTicks > 0 ? 0.55F : 0.28F));
                        RenderSystem.setShaderColor(1.0F, pulse, pulse, alpha);
                    }
                    graphics.blit(BAR_TEX, leftSlotX + srcU, slotY, srcU, srcV, bFillW, SLOT_H, ATLAS_W, ATLAS_H);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
                    // 妻子吟唱回血：青白流光从右向左灌入重卫血条
                    if (cantorChanting && bonded) {
                        drawScrollSheen(graphics, leftSlotX + srcU, slotY, bFillW, 96, 52, true, alpha * 0.85F);
                    }
                }
                if (bulwarkBroken && bFillW > 0) {
                    int brkU = SLOT_W - bFillW;
                    graphics.blit(BAR_TEX, leftSlotX + brkU, slotY, brkU, 64, bFillW, SLOT_H, ATLAS_W, ATLAS_H);
                }
                if (bFillW > 0 && (bulwarkEnraged || sheenTicks > 0 || (hudTicks % 64 < 18))) {
                    drawSweepGlint(graphics, leftSlotX, slotY, leftSlotX + SLOT_W - bFillW, bFillW, alpha * (bulwarkEnraged ? 0.72F : 0.42F));
                }
            }

            // 右槽底（咏者）：锚定中央 (barX + 140) 向右铺开
            if (cantorFallen && !cantorAlive) {
                graphics.blit(BAR_TEX, rightSlotX, slotY, 96, 28, SLOT_W, SLOT_H, ATLAS_W, ATLAS_H);
            } else {
                graphics.blit(BAR_TEX, rightSlotX, slotY, 0, 28, SLOT_W, SLOT_H, ATLAS_W, ATLAS_H);
                int cTrailW = Math.round(SLOT_W * cantorTrail * barFillScale);
                if (cTrailW > 0) {
                    int trailCol = (Mth.clamp((int) (alpha * 170.0F), 0, 255) << 24) | (cantorEnraged ? 0xFFAEC4 : 0xE6D4FF);
                    graphics.fill(rightSlotX, slotY + 1, rightSlotX + cTrailW, slotY + SLOT_H - 1, trailCol);
                }
                int cFillW = Math.round(SLOT_W * cantorHp * barFillScale);
                if (cFillW > 0) {
                    int srcV = cantorEnraged ? 52 : 40;
                    int srcU = cantorEnraged ? 0 : 96;
                    if (cantorEnraged || cantorCastTicks > 0) {
                        float pulse = 0.88F + 0.12F * Mth.sin((hudTicks + partialTick) * (cantorEnraged ? 0.30F : 0.42F));
                        RenderSystem.setShaderColor(1.0F, pulse, pulse, alpha);
                    }
                    graphics.blit(BAR_TEX, rightSlotX, slotY, srcU, srcV, cFillW, SLOT_H, ATLAS_W, ATLAS_H);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
                    if (cantorChanting && bonded) {
                        drawScrollSheen(graphics, rightSlotX, slotY, cFillW, 96, 52, true, alpha * 0.72F);
                    }
                }
                if (cFillW > 0 && (cantorEnraged || sheenTicks > 0 || (hudTicks % 64 < 18))) {
                    drawSweepGlint(graphics, rightSlotX, slotY, rightSlotX, cFillW, alpha * (cantorEnraged ? 0.72F : 0.42F));
                }
            }
        }

        // 4. 中央同契魂印徽章（28×28 叠于 barX + 114, barY - 1）
        int sealX = drawX + 114;
        int sealY = drawY - 1;
        int sealU = anyEnraged ? 100
                : (bulwarkGuardFlash > 0 || (cantorChanting && bonded)) ? 68
                : bonded ? 4
                : 36;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(BAR_TEX, sealX, sealY, sealU, 80, SEAL_SIZE, SEAL_SIZE, ATLAS_W, ATLAS_H);

        // 5. 左右端翼状态微徽（16×16 精准居中嵌在重盾芯 x=9 与提炉芯 x=231）
        if (bulwarkAlive && bulwarkEnraged) {
            graphics.blit(BAR_TEX, drawX + 9, drawY + 5, 64, 110, ICON_SIZE, ICON_SIZE, ATLAS_W, ATLAS_H);
        } else if (bulwarkAlive && bulwarkGuardFlash > 0) {
            graphics.blit(BAR_TEX, drawX + 9, drawY + 5, 24, 110, ICON_SIZE, ICON_SIZE, ATLAS_W, ATLAS_H);
        } else if (bulwarkAlive && bulwarkBroken) {
            graphics.blit(BAR_TEX, drawX + 9, drawY + 5, 4, 110, ICON_SIZE, ICON_SIZE, ATLAS_W, ATLAS_H);
        }

        if (cantorAlive && cantorEnraged) {
            graphics.blit(BAR_TEX, drawX + 231, drawY + 5, 64, 110, ICON_SIZE, ICON_SIZE, ATLAS_W, ATLAS_H);
        } else if (cantorAlive && cantorChanting) {
            graphics.blit(BAR_TEX, drawX + 231, drawY + 5, 44, 110, ICON_SIZE, ICON_SIZE, ATLAS_W, ATLAS_H);
        }

        // 6. 左右翼下方轻巧小字名牌 + 关键状态（不显示具体血量数值）
        if (titleAlpha > 0.05F) {
            int subY = drawY + 23;
            int sa = Mth.clamp((int) (titleAlpha * 235.0F), 4, 255);
            Component leftLabel = buildWingLabel("entity.goetyarcana.soul_bulwark",
                    bulwarkFallen && !bulwarkAlive ? "hud.goetyarcana.sanctum_duo.fallen"
                            : bulwarkBroken ? "hud.goetyarcana.sanctum_duo.shield_broken" : null);
            int leftColor = (bulwarkFallen && !bulwarkAlive) ? 0x7A7480
                    : bulwarkEnraged ? 0xFF8FB4
                    : bulwarkBroken ? 0xC896FF : 0xA8DCE8;
            drawScaledCentered(graphics, mc, leftLabel, leftSlotX + SLOT_W / 2.0F, subY, 0.76F, (sa << 24) | leftColor);

            Component rightLabel = buildWingLabel("entity.goetyarcana.soul_cantor",
                    cantorFallen && !cantorAlive ? "hud.goetyarcana.sanctum_duo.fallen"
                            : cantorChanting ? "hud.goetyarcana.sanctum_duo.chanting" : null);
            int rightColor = (cantorFallen && !cantorAlive) ? 0x7A7480
                    : cantorEnraged ? 0xFF8FB4
                    : cantorChanting ? 0x9CF8FF : 0xCFB6FF;
            drawScaledCentered(graphics, mc, rightLabel, rightSlotX + SLOT_W / 2.0F, subY, 0.76F, (sa << 24) | rightColor);
        }

        // 7. 崩碎 / 狂暴火星碎片
        synchronized (HUD_SHARDS) {
            for (HudShard s : HUD_SHARDS) {
                float lifeAlpha = Mth.clamp(1.0F - (s.age / (float) Math.max(1, s.life)), 0.0F, 1.0F);
                int a = Mth.clamp((int) (lifeAlpha * 255.0F), 0, 255);
                int sx = Math.round(centerX + s.x);
                int sy = Math.round(drawY + 13 + s.y);
                graphics.fill(sx - 1, sy - 1, sx + 2, sy + 2, (a << 24) | s.rgb);
            }
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static Component buildWingLabel(String nameKey, String stateKey) {
        if (stateKey == null) {
            return Component.translatable(nameKey);
        }
        return Component.translatable(nameKey).append(" · ").append(Component.translatable(stateKey));
    }

    private static void drawScaledCentered(GuiGraphics graphics, Minecraft mc, Component text,
                                           float cx, float y, float scale, int argb) {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        int w = mc.font.width(text);
        graphics.drawString(mc.font, text, -w / 2, 0, argb, true);
        graphics.pose().popPose();
    }

    private static void drawScrollSheen(GuiGraphics graphics, int x, int y, int width,
                                        int texU, int texV, boolean reverse, float alpha) {
        if (width <= 0) return;
        int shift = (hudTicks * 3) % SLOT_W;
        int u = reverse ? shift : (SLOT_W - shift) % SLOT_W;
        int firstW = Math.min(width, SLOT_W - u);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        if (firstW > 0) {
            graphics.blit(BAR_TEX, x, y, texU + u, texV, firstW, SLOT_H, ATLAS_W, ATLAS_H);
        }
        int rem = width - firstW;
        if (rem > 0) {
            graphics.blit(BAR_TEX, x + firstW, y, texU, texV, rem, SLOT_H, ATLAS_W, ATLAS_H);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawSweepGlint(GuiGraphics graphics, int slotX, int y,
                                       int fillX, int fillW, float alpha) {
        if (fillW <= 0) return;
        int glintW = 28;
        // 扫光在整条槽位 [0, SLOT_W) 内平滑滑过，再与当前有效血量段求严格交集，绝不溢出空槽
        int sweepStart = ((hudTicks * 2) % (SLOT_W + glintW)) - glintW;
        int sweepEnd = sweepStart + glintW;
        int fillStart = fillX - slotX;
        int fillEnd = fillStart + fillW;
        int drawStart = Math.max(sweepStart, fillStart);
        int drawEnd = Math.min(sweepEnd, fillEnd);
        int drawW = drawEnd - drawStart;
        if (drawW <= 0) return;
        int texOffset = drawStart - sweepStart;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(BAR_TEX, slotX + drawStart, y, 96 + 32 + texOffset, 64, drawW, SLOT_H, ATLAS_W, ATLAS_H);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }
}
