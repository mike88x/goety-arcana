package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;



/** Use the configured Goety wheel and bag bindings only while a linked staff is held. */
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

    public static KeyMapping goetyWandCircleKey() {
        return com.Polarice3.Goety.init.ModKeybindings.wandCircle();
    }

    public static KeyMapping goetyWandSlotKey() {
        return com.Polarice3.Goety.init.ModKeybindings.focusBag();
    }

    /** Newer Goety builds expose a dedicated single-slot wand key; consume it for linked staffs when present. */
    public static KeyMapping goetyNativeWandSlotKey() {
        try {
            return (KeyMapping) com.Polarice3.Goety.init.ModKeybindings.class.getMethod("wandSlot").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException absent) {
            return null;
        }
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

        /** Goety reads focusBag through raw InputEvent.Key, so consumeClick alone cannot stop its bag packet. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onRawKey(net.minecraftforge.client.event.InputEvent.Key event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || heldOmniforgeStaff(mc.player).isEmpty()) return;
            KeyMapping bag = goetyWandSlotKey();
            if (bag != null && bag.matches(event.getKey(), event.getScanCode())) event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onScreenOpening(ScreenEvent.Opening event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || event.getNewScreen() == null) return;
            String screenName = event.getNewScreen().getClass().getName();
            if (!"com.Polarice3.Goety.client.gui.screen.inventory.FocusRadialMenuScreen".equals(screenName)) {
                return;
            }
            ItemStack staff = heldOmniforgeStaff(mc.player);
            if (!staff.isEmpty()) {
                event.setNewScreen(new OmniforgeStaffRadialScreen(staff));
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.START) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            ItemStack staff = heldOmniforgeStaff(mc.player);
            if (staff.isEmpty()) {
                KEY_ADVENT.consumeClick();
                return;
            }

            if (mc.screen == null) {
                KeyMapping zKey = goetyWandCircleKey();
                if (zKey != null && zKey.consumeClick()) {
                    mc.setScreen(new OmniforgeStaffRadialScreen(staff));
                    return;
                }
                KeyMapping xKey = goetyWandSlotKey();
                if (xKey != null && xKey.consumeClick()) {
                    bridge.onOpenVault();
                    return;
                }
                KeyMapping nativeSlotKey = goetyNativeWandSlotKey();
                if (nativeSlotKey != null) while (nativeSlotKey.consumeClick()) {
                    // Linked staffs own their eleven slots; never let Goety open its single-slot UI.
                }
                while (KEY_ADVENT.consumeClick()) {
                    bridge.onTriggerAdvent();
                }
            }
        }
    }
}
