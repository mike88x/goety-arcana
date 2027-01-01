package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;

/**
 * V5.5 万法权杖键位接管器（纯原生 Forge 1.20.1 · 零 Mixin · 零硬依赖 Goety 内部类）。
 *
 * <p>手持「万法权杖·归一」或「万法权杖·僭天」时：
 * - 自动暂代 Goety 的 wandCircle（默认 Z）呼出 11 格星环连携轮盘；
 * - 自动暂代 Goety 的 wandSlot（默认 X）通知后端打开内置 11 格聚晶库；
 * - 独立键 KEY_ADVENT（默认 G，可改键）发动主动技能「万法降临」；
 * - 手持普通 Goety 法杖时 100% 放行，不干预原版行为。</p>
 */
public final class OmniforgeStaffKeyHandler {

    public static final String ID_UNWOVEN = "goetyarcana:unwoven_staff";
    public static final String ID_UNITY = "goetyarcana:omniforge_staff";
    public static final String ID_USURPER = "goetyarcana:usurper_staff";

    public static final KeyMapping KEY_ADVENT = new KeyMapping(
            "key.goetyarcana.omniforge_advent",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "key.categories.goetyarcana"
    );

    /** 后端网络层通过 setBridge 挂接动作回调，客户端包可独立编译与装入。 */
    public interface StaffActionBridge {
        void onSelectPrimary(int slot);
        void onToggleLinked(int slot);
        void onClearLinked();
        void onOpenVault();
        void onTriggerAdvent();
    }

    private static volatile StaffActionBridge bridge = new StaffActionBridge() {
        @Override public void onSelectPrimary(int slot) {}
        @Override public void onToggleLinked(int slot) {}
        @Override public void onClearLinked() {}
        @Override public void onOpenVault() {}
        @Override public void onTriggerAdvent() {}
    };

    private static boolean goetyKeysInit = false;
    private static Method mWandCircle = null;
    private static Method mFocusBag = null;
    private static Method mWandSlot = null;

    private OmniforgeStaffKeyHandler() {}

    public static void setBridge(StaffActionBridge b) {
        if (b != null) bridge = b;
    }

    public static StaffActionBridge bridge() {
        return bridge;
    }

    public static ItemStack heldOmniforgeStaff(Player player) {
        if (player == null) return ItemStack.EMPTY;
        ItemStack main = player.getMainHandItem();
        if (isLinkedStaff(main)) return main;
        ItemStack off = player.getOffhandItem();
        if (isLinkedStaff(off)) return off;
        return ItemStack.EMPTY;
    }

    public static boolean isLinkedStaff(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null) return false;
        String id = key.toString();
        return ID_UNITY.equals(id) || ID_USURPER.equals(id);
    }

    public static boolean isUsurperStaff(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && ID_USURPER.equals(key.toString());
    }

    private static void ensureGoetyKeys() {
        if (goetyKeysInit) return;
        goetyKeysInit = true;
        try {
            Class<?> cls = Class.forName("com.Polarice3.Goety.init.ModKeybindings");
            mWandCircle = findMethod(cls, "wandCircle");
            mFocusBag = findMethod(cls, "focusBag");
            mWandSlot = findMethod(cls, "wandSlot");
        } catch (Throwable ignored) {
            mWandCircle = null;
            mFocusBag = null;
            mWandSlot = null;
        }
    }

    private static Method findMethod(Class<?> cls, String name) {
        try {
            return cls.getMethod(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static KeyMapping invokeKey(Method m) {
        if (m == null) return null;
        try {
            Object v = m.invoke(null);
            return (v instanceof KeyMapping km) ? km : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static KeyMapping goetyWandCircleKey() {
        ensureGoetyKeys();
        return invokeKey(mWandCircle);
    }

    public static KeyMapping goetyFocusBagKey() {
        ensureGoetyKeys();
        return invokeKey(mFocusBag);
    }

    public static KeyMapping goetyWandSlotKey() {
        ensureGoetyKeys();
        return invokeKey(mWandSlot);
    }

    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY_ADVENT);
        }
    }

    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {

        /**
         * V5.6 正确拦截方式（Forge 1.20.1 中 InputEvent.Key 不可取消，严禁调用 setCanceled）：
         * 通过 ScreenEvent.Opening 拦截 Goety 原版轮盘与单槽界面，并在 ClientTick 中消费按键后置 setDown(false)。
         */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onScreenOpening(ScreenEvent.Opening event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || event.getNewScreen() == null) return;
            ItemStack staff = heldOmniforgeStaff(mc.player);
            if (staff.isEmpty()) return;
            String screenName = event.getNewScreen().getClass().getName();
            if ("com.Polarice3.Goety.client.gui.screen.inventory.FocusRadialMenuScreen".equals(screenName)) {
                event.setNewScreen(new OmniforgeStaffRadialScreen(staff));
            } else if ("com.Polarice3.Goety.client.gui.screen.inventory.SoulItemScreen".equals(screenName)) {
                event.setCanceled(true);
                bridge.onOpenVault();
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onKey(InputEvent.Key event) {
            if (event.getAction() == GLFW.GLFW_PRESS || event.getAction() == GLFW.GLFW_REPEAT)
                claimStaffKey(InputConstants.getKey(event.getKey(), event.getScanCode()));
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onMouse(InputEvent.MouseButton.Post event) {
            if (event.getAction() == GLFW.GLFW_PRESS)
                claimStaffKey(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
        }

        private static void claimStaffKey(InputConstants.Key pressed) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || heldOmniforgeStaff(mc.player).isEmpty()) return;
            for (var key : new KeyMapping[]{KEY_ADVENT, goetyWandCircleKey(), goetyFocusBagKey(), goetyWandSlotKey()}) {
                if (key != null && pressed.equals(key.getKey()) && HeldItemKeyPriority.claimPressed(mc, key)) return;
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.START) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            ItemStack staff = heldOmniforgeStaff(mc.player);
            if (staff.isEmpty() || mc.screen != null) {
                while (KEY_ADVENT.consumeClick()) { }
                return;
            }

            while (HeldItemKeyPriority.consumeClick(mc, KEY_ADVENT)) {
                bridge.onTriggerAdvent();
            }
            if (mc.screen == null) {
                KeyMapping zKey = goetyWandCircleKey();
                if (HeldItemKeyPriority.consumeClick(mc, zKey)) {
                    zKey.setDown(false);
                    mc.setScreen(new OmniforgeStaffRadialScreen(staff));
                    return;
                }
                KeyMapping bagKey = goetyFocusBagKey();
                KeyMapping slotKey = goetyWandSlotKey();
                boolean openVault = false;
                if (HeldItemKeyPriority.consumeClick(mc, bagKey)) {
                    bagKey.setDown(false);
                    openVault = true;
                }
                if (HeldItemKeyPriority.consumeClick(mc, slotKey)) {
                    slotKey.setDown(false);
                    openVault = true;
                }
                if (openVault) {
                    bridge.onOpenVault();
                    return;
                }
            }
        }
    }
}
