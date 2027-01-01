package com.goetyarcana.client;

import com.goetyarcana.client.renderer.OmniforgeAdventFX;
import com.goetyarcana.client.renderer.OmniforgeRitualFX;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.network.StaffPacket;
import com.goetyarcana.network.StaffPacket.Op;
import com.goetyarcana.staff.FocusMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StaffClient implements OmniforgeStaffKeyHandler.StaffActionBridge {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(FocusMenu.TYPE.get(), VaultScreen::new);
            OmniforgeStaffKeyHandler.setBridge(new StaffClient());
        });
    }

    private void send(Op op, int slot) { ModNetwork.CHANNEL.sendToServer(new StaffPacket.Action(op, slot)); }
    public void onSelectPrimary(int slot) { send(Op.SELECT, slot); }
    public void onToggleLinked(int slot) { send(Op.TOGGLE, slot); }
    public void onClearLinked() { send(Op.CLEAR, 0); }
    public void onOpenVault() { send(Op.OPEN, 0); }
    public void onTriggerAdvent() { send(Op.ADVENT, 0); }

    public static void apply(StaffPacket packet) {
        switch (packet.effect()) {
            case StaffPacket.START -> OmniforgeAdventFX.triggerAdventStart(packet.entity(), packet.value() != 0, packet.mask(), packet.duration());
            case StaffPacket.VOLLEY -> OmniforgeAdventFX.triggerAdventVolley(packet.entity(), packet.value(), packet.mask());
            case StaffPacket.END -> OmniforgeAdventFX.triggerAdventEnd(packet.entity());
            case StaffPacket.RITUAL -> OmniforgeRitualFX.updateRitualProgress(packet.pos(), packet.value(), packet.duration(), packet.mask());
            case StaffPacket.FINISH -> OmniforgeRitualFX.triggerRitualFinish(packet.pos());
        }
    }

    private static final class VaultScreen extends AbstractContainerScreen<FocusMenu> {
        VaultScreen(FocusMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            imageHeight = 154;
            inventoryLabelY = 62;
        }

        @Override public void render(GuiGraphics g, int x, int y, float pt) {
            renderBackground(g);
            super.render(g, x, y, pt);
            renderTooltip(g, x, y);
        }

        @Override protected void renderLabels(GuiGraphics g, int x, int y) {
            g.drawCenteredString(font, title, imageWidth / 2, 7, 0xffe5b2);
            g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xccc0dd);
        }

        @Override protected void renderBg(GuiGraphics g, float pt, int x, int y) {
            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xff150e20);
            g.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xffc89e54);
            for (var slot : menu.slots) {
                int sx = leftPos + slot.x, sy = topPos + slot.y;
                g.fill(sx, sy, sx + 16, sy + 16, 0xff282033);
                g.renderOutline(sx - 1, sy - 1, 18, 18, slot.index < 11 ? 0xffac8451 : 0xff544563);
            }
        }
    }
}
