package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.event.VoidArmorEvents;
import com.goetyarcana.event.VoidSoulReworkVisuals;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 虚空套与灵魂套共用「套装副技」按键与统一双槽位 HUD 渲染。
 *
 * <ul>
 *   <li>槽位 0（主技 V/R）：距快捷栏或副手槽左缘统一 {@code 6px}；</li>
 *   <li>槽位 1（副技 Left Alt）：距槽位 0 左缘统一 {@code 4px}，含充能层数与冷却读秒；</li>
 *   <li>玩家副手持有物品时整体自动左移 {@code 29px} 避让原版副手框。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ArmorSubSkillHud implements IGuiOverlay {

    public static final KeyMapping KEY_ARMOR_SUBSKILL = new KeyMapping(
            "key.goetyarcana.armor_subskill",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            "key.categories.goetyarcana");

    public static final int ICON_SIZE = 16;

    private static final ResourceLocation TEX_RIFT_STEP =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/rift_step_hud.png");
    private static final ResourceLocation TEX_RIFT_STEP_CD =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/rift_step_hud_cd.png");
    private static final ResourceLocation TEX_SOUL_AEGIS =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_aegis_hud.png");
    private static final ResourceLocation TEX_SOUL_AERIAL_DASH =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_aerial_dash_hud.png");

    private ArmorSubSkillHud() {
    }

    /**
     * 统一计算快捷栏左侧技能槽 X 坐标（供 AbyssalHud、SoulSiphonHud 与本 HUD 共用）。
     *
     * @param screenWidth 当前窗口宽
     * @param hasOffhand  副手是否持有物品（true 时自动避让 29px）
     * @param slotIndex   0 = 主技（V/R），1 = 副技（Left Alt）
     */
    public static int computeAnchorX(int screenWidth, boolean hasOffhand, int slotIndex) {
        int base = screenWidth / 2 - 91 - 6 - ICON_SIZE - (hasOffhand ? 29 : 0);
        return base - Math.max(0, slotIndex) * (ICON_SIZE + 4);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_ARMOR_SUBSKILL);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "armor_subskill_cooldown",
                new ArmorSubSkillHud());
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                       int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        boolean isVoid = VoidArmorEvents.isFullSet(mc.player);
        boolean isSoul = !isVoid && SoulArmor.isFullSet(mc.player);
        if (!isVoid && !isSoul) {
            return;
        }

        boolean hasOffhand = !mc.player.getOffhandItem().isEmpty();
        int x = computeAnchorX(screenWidth, hasOffhand, 1);
        int y = screenHeight - 22;

        int charges = VoidSoulReworkVisuals.getSubSkillCharges();
        int maxCharges = VoidSoulReworkVisuals.getSubSkillMaxCharges();
        int remaining = VoidSoulReworkVisuals.getSubSkillRemainingTicks();
        int total = VoidSoulReworkVisuals.getSubSkillTotalTicks();

        ResourceLocation tex;
        if (isVoid) {
            tex = (charges <= 0 && remaining > 0) ? TEX_RIFT_STEP_CD : TEX_RIFT_STEP;
        } else {
            tex = mc.player.isFallFlying() ? TEX_SOUL_AERIAL_DASH : TEX_SOUL_AEGIS;
        }

        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(ICON_SIZE / 32.0F, ICON_SIZE / 32.0F, 1.0F);
        graphics.blit(tex, 0, 0, 0, 0, 32, 32, 32, 32);
        graphics.pose().popPose();

        // 冷却遮罩与剩余秒数
        if (remaining > 0 && charges < maxCharges) {
            float ratio = Math.min(1.0F, remaining / (float) Math.max(1, total));
            int maskHeight = Math.round(ICON_SIZE * ratio);
            if (charges <= 0) {
                graphics.fill(x, y, x + ICON_SIZE, y + maskHeight, 0xB0000000);
            } else {
                // 仍有充能可用时采用更轻的进度暗纹，不遮住图标主体
                graphics.fill(x, y, x + ICON_SIZE, y + maskHeight, 0x48000000);
            }
            if (charges <= 0) {
                int seconds = (int) Math.ceil(remaining / 20.0F);
                if (seconds > 0) {
                    String text = String.valueOf(seconds);
                    int w = mc.font.width(text);
                    int textColor = isVoid ? 0xFFE8CEFF : 0xFFA6F6FF;
                    graphics.drawString(mc.font, text, x + (ICON_SIZE - w) / 2, y + 4, textColor, true);
                }
            }
        }

        // 多层充能角标（虚空裂界步 2 层）
        if (maxCharges > 1) {
            String chargeText = String.valueOf(charges);
            int w = mc.font.width(chargeText);
            int chargeColor = charges > 0 ? 0xFFFFE58F : 0xFF887799;
            graphics.drawString(mc.font, chargeText, x + ICON_SIZE - w + 1, y + ICON_SIZE - 7, chargeColor, true);
        }
    }

    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Events {

        private static int lastCastClientTick = -100;

        private static void tryFireSubSkill(Minecraft mc) {
            if (mc.player == null || mc.screen != null) {
                return;
            }
            if (!VoidArmorEvents.isFullSet(mc.player) && !SoulArmor.isFullSet(mc.player)) {
                return;
            }
            int now = mc.player.tickCount;
            if (now >= lastCastClientTick && now - lastCastClientTick < 4) {
                return;
            }
            lastCastClientTick = now;
            if (!VoidSoulReworkVisuals.requestSubSkillCast()) {
                GoetyArcanaMod.LOGGER.warn("[VoidSoulRework] subSkillCastSender is null! Check ClientEvents.onClientSetup.");
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) {
                return;
            }
            while (KEY_ARMOR_SUBSKILL.consumeClick()) {
                tryFireSubSkill(mc);
            }
        }

        @SubscribeEvent
        public static void onKeyInput(net.minecraftforge.client.event.InputEvent.Key event) {
            if (event.getAction() != GLFW.GLFW_PRESS) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.screen != null) {
                return;
            }
            if (KEY_ARMOR_SUBSKILL.isDown() && KEY_ARMOR_SUBSKILL.matches(event.getKey(), event.getScanCode())) {
                tryFireSubSkill(mc);
            }
        }

        private Events() {
        }
    }
}
