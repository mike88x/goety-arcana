package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * V5.5 万法权杖 11 格星环连携轮盘（纯原生 Screen · 零 Mixin · 仅采无 .mcmeta 正方形图集）。
 *
 * <p>交互约定：
 * - 鼠标悬停外圈 11 槽并左键点击（或松开 Z 键）→ 切换为主聚晶，移回圆心取消；
 * - 右键单击任意槽位 → 勾选 / 移出连携队列并自动编排顺序编号（①②③...）；
 * - 底部快捷栏支持：[X] 打开 11 格聚晶库、[清空连携]、[G] 万法降临。
 *
 * <p>NBT 约定（与 BACKEND_V55_STAFF_AND_RITUAL_SPEC.md 对齐）：
 * - OmniforgeSlots (ListTag of CompoundTag, 含 Byte Slot + ItemStack)；
 * - PrimarySlot (int, 0..10)；
 * - LinkedSlots (int[] 玩家勾选连携顺序)；
 * - SlotCats (int[] 可选分类：0=瞬发 1=召唤 2=引导 3=位移)。</p>
 */
public final class OmniforgeStaffRadialScreen extends Screen {

    private static final int SLOT_COUNT = 11;
    private static final ResourceLocation WHEEL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/omniforge_staff/wheel_rings.png");
    private static final ResourceLocation STAFF_ICONS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/omniforge_staff/staff_icons.png");

    private static final int[] SCHOOL_HEX = {
            0xFF98EAFF, 0xFF66E8A2, 0xFFFF7636, 0xFFB87AE0, 0xFF7AD4FF,
            0xFFD698FF, 0xFFCCF6EE, 0xFF76DEFF, 0xFF3E9EDA, 0xFF78E060, 0xFFB052F2
    };
    private final boolean[] solo = new boolean[SLOT_COUNT];
    private static final int[] CAT_COLOR = {0xFF7AD4FF, 0xFF66E8A2, 0xFFFFD878, 0xFFFF7A90};

    private final ItemStack staff;
    private final boolean usurper;
    private final ItemStack[] slots = new ItemStack[SLOT_COUNT];
    private final int[] slotCats = new int[SLOT_COUNT];
    private int primarySlot = 0;
    private final List<Integer> linkedOrder = new ArrayList<>();
    private int hoveredSlot = -1;

    public OmniforgeStaffRadialScreen(ItemStack staff) {
        super(Component.translatable("gui.goetyarcana.omniforge_staff.radial"));
        this.staff = staff;
        this.usurper = OmniforgeStaffKeyHandler.isUsurperStaff(staff);
        for (int i = 0; i < SLOT_COUNT; i++) {
            this.slots[i] = ItemStack.EMPTY;
            this.slotCats[i] = 0;
        }
        readFromStaffNbt();
        linkedOrder.sort(java.util.Comparator.comparingInt(i -> slotCats[i]));
    }

    private void readFromStaffNbt() {
        CompoundTag tag = staff.getTag();
        if (tag == null) return;
        this.primarySlot = Mth.clamp(tag.getInt("PrimarySlot"), 0, SLOT_COUNT - 1);
        if (tag.contains("OmniforgeSlots", Tag.TAG_LIST)) {
            ListTag list = tag.getList("OmniforgeSlots", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                int idx = entry.contains("Slot") ? entry.getByte("Slot") & 0xFF : i;
                if (idx >= 0 && idx < SLOT_COUNT) {
                    this.slots[idx] = ItemStack.of(entry);
                }
            }
        }
        slots[primarySlot] = com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(staff).getSlot();
        linkedOrder.clear();
        if (tag.contains("LinkedSlots", Tag.TAG_INT_ARRAY)) {
            for (int s : tag.getIntArray("LinkedSlots")) {
                if (s >= 0 && s < SLOT_COUNT && !linkedOrder.contains(s)) {
                    linkedOrder.add(s);
                }
            }
        }
        if (tag.contains("SlotCats", Tag.TAG_INT_ARRAY)) {
            int[] cats = tag.getIntArray("SlotCats");
            for (int i = 0; i < Math.min(cats.length, SLOT_COUNT); i++) {
                solo[i] = cats[i] < 0;
                slotCats[i] = Mth.clamp(cats[i], 0, 3);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int ringRadius() {
        return Math.min(92, Math.max(66, Math.min(this.width, this.height) / 3 - 8));
    }

    private int findHovered(double mx, double my) {
        int cx = this.width / 2;
        int cy = this.height / 2 - 12;
        double dist = Math.hypot(mx - cx, my - cy);
        if (dist < 28.0 || dist > ringRadius() + 30.0) {
            return -1;
        }
        int best = -1;
        double bestD = 32.0;
        int rad = ringRadius();
        for (int i = 0; i < SLOT_COUNT; i++) {
            double ang = -Math.PI / 2.0 + i * (Math.PI * 2.0 / SLOT_COUNT);
            double sx = cx + Math.cos(ang) * rad;
            double sy = cy + Math.sin(ang) * rad;
            double d = Math.hypot(mx - sx, my - sy);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.hoveredSlot = findHovered(mouseX, mouseY);
        int cx = this.width / 2;
        int cy = this.height / 2 - 12;
        int rad = ringRadius();
        int texSize = rad * 2 + 44;

        // 轻量暗幕
        g.fill(0, 0, this.width, this.height, usurper ? 0x6A160812 : 0x5C0C0818);

        // 星环贴图
        RenderSystem.enableBlend();
        g.setColor(usurper ? 1.0F : 0.96F, usurper ? 0.62F : 0.92F, usurper ? 0.72F : 1.0F, 0.92F);
        g.blit(WHEEL_TEX, cx - texSize / 2, cy - texSize / 2, texSize, texSize, 0.0F, 0.0F, 128, 128, 128, 128);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 标题
        String title = "✦ " + staff.getHoverName().getString() + " ✦";
        g.drawCenteredString(this.font, title, cx, Math.max(10, cy - rad - 44), usurper ? 0xFFFF889A : 0xFFF8E094);
        String sub = Component.translatable("gui.goetyarcana.staff.help", OmniforgeStaffKeyHandler.goetyWandCircleKey().getTranslatedKeyMessage()).getString();
        g.drawCenteredString(this.font, sub, cx, Math.max(22, cy - rad - 30), 0xFFB6A6CF);

        // 外圈 11 槽
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < SLOT_COUNT; i++) {
            double ang = -Math.PI / 2.0 + i * (Math.PI * 2.0 / SLOT_COUNT);
            int sx = (int) Math.round(cx + Math.cos(ang) * rad);
            int sy = (int) Math.round(cy + Math.sin(ang) * rad);
            boolean isPri = (i == primarySlot);
            int linkIdx = linkedOrder.indexOf(i);
            boolean isHov = (i == hoveredSlot);

            int border = isPri ? 0xFFF8E094 : (linkIdx >= 0 ? 0xFFFF7A90 : (isHov ? 0xFF98EAFF : SCHOOL_HEX[i]));
            int bg = isHov ? 0xDD281C3E : (isPri ? 0xDD2A2034 : 0xCC120E1F);
            g.fill(sx - 13, sy - 13, sx + 13, sy + 13, border);
            g.fill(sx - 11, sy - 11, sx + 11, sy + 11, bg);

            ItemStack st = slots[i];
            if (!st.isEmpty()) {
                g.renderItem(st, sx - 8, sy - 8);
                if (mc.player != null && com.Polarice3.Goety.utils.SEHelper.isOnCooldown(mc.player, st)) {
                    float pct = com.Polarice3.Goety.utils.SEHelper.getCooldownPercent(mc.player, st);
                    int ch = Math.max(1, (int) (22 * pct));
                    g.fill(sx - 11, sy + 11 - ch, sx + 11, sy + 11, 0xAA0C1A30);
                }
                // 分类角标小点
                g.fill(sx - 10, sy + 8, sx - 6, sy + 10, CAT_COLOR[slotCats[i]]);
            } else {
                g.drawCenteredString(this.font, String.valueOf(i + 1), sx, sy - 4, 0xFF6B6284);
            }

            // 连携序号徽章（① ② ③ ...）
            if (linkIdx >= 0) {
                String num = String.valueOf(linkIdx + 1);
                g.fill(sx + 5, sy - 15, sx + 15, sy - 5, 0xFF1A0E24);
                g.fill(sx + 6, sy - 14, sx + 14, sy - 6, usurper ? 0xFFCC2E4C : 0xFF3E7CA8);
                g.drawCenteredString(this.font, num, sx + 10, sy - 14, 0xFFFFF8E4);
            }
        }

        // 圆心：主聚晶 + 权杖缩略
        int centerBorder = usurper ? 0xFFFF607E : 0xFFF8E094;
        g.fill(cx - 22, cy - 22, cx + 22, cy + 22, centerBorder);
        g.fill(cx - 20, cy - 20, cx + 20, cy + 20, 0xEE141022);
        ItemStack pri = slots[primarySlot];
        if (!pri.isEmpty()) {
            g.renderItem(pri, cx - 8, cy - 8);
        } else {
            int iconX = usurper ? 64 : 32;
            g.blit(STAFF_ICONS_TEX, cx - 16, cy - 16, 32, 32, (float) iconX, 0.0F, 32, 32, 96, 32);
        }
        g.drawCenteredString(this.font, Component.translatable("gui.goetyarcana.staff.primary", primarySlot + 1), cx, cy + 25, 0xFFF4D684);

        // 悬停说明条
        if (hoveredSlot >= 0 && !slots[hoveredSlot].isEmpty()) {
            ItemStack hs = slots[hoveredSlot];
            String cat = Component.translatable("gui.goetyarcana.staff.cat." + (solo[hoveredSlot] ? 4 : slotCats[hoveredSlot])).getString();
            String info = hs.getHoverName().getString() + "  [" + cat + "]";
            g.drawCenteredString(this.font, info, cx, cy + rad + 20, CAT_COLOR[slotCats[hoveredSlot]]);
        } else if (!linkedOrder.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("gui.goetyarcana.staff.linked", linkedOrder.size()),
                    cx, cy + rad + 20, 0xFFC4BCD6);
        }

        // 底部三个快捷操作按钮
        int by = Math.min(this.height - 26, cy + rad + 36);
        drawBtn(g, cx - 134, by, 84, 18, Component.translatable("gui.goetyarcana.staff.vault", OmniforgeStaffKeyHandler.goetyWandSlotKey().getTranslatedKeyMessage()).getString(), mouseX, mouseY, 0xFF7AD4FF);
        drawBtn(g, cx - 42, by, 84, 18, Component.translatable("gui.goetyarcana.staff.clear").getString(), mouseX, mouseY, 0xFFE8C066);
        drawBtn(g, cx + 50, by, 84, 18, Component.translatable("gui.goetyarcana.staff.advent", OmniforgeStaffKeyHandler.KEY_ADVENT.getTranslatedKeyMessage()).getString(), mouseX, mouseY, 0xFFFF607E);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String txt, int mx, int my, int col) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        g.fill(x, y, x + w, y + h, hov ? col : 0xFF4A3C64);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hov ? 0xEE2B1E3E : 0xDD141022);
        g.drawCenteredString(this.font, txt, x + w / 2, y + 5, hov ? 0xFFFFFFFF : col);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int cx = this.width / 2;
        int cy = this.height / 2 - 12;
        int rad = ringRadius();
        int by = Math.min(this.height - 26, cy + rad + 36);

        if (button == 0 && mouseY >= by && mouseY <= by + 18) {
            if (mouseX >= cx - 134 && mouseX <= cx - 50) {
                OmniforgeStaffKeyHandler.bridge().onOpenVault();
                onClose();
                return true;
            }
            if (mouseX >= cx - 42 && mouseX <= cx + 42) {
                linkedOrder.clear();
                OmniforgeStaffKeyHandler.bridge().onClearLinked();
                return true;
            }
            if (mouseX >= cx + 50 && mouseX <= cx + 134) {
                OmniforgeStaffKeyHandler.bridge().onTriggerAdvent();
                onClose();
                return true;
            }
        }

        int slot = findHovered(mouseX, mouseY);
        if (slot >= 0 && !slots[slot].isEmpty()) {
            if (button == 0) {
                primarySlot = slot;
                OmniforgeStaffKeyHandler.bridge().onSelectPrimary(slot);
                onClose();
                return true;
            }
            if (button == 1) {
                if (linkedOrder.contains(slot)) {
                    linkedOrder.remove(Integer.valueOf(slot));
                } else {
                    if (solo[slot] || slotCats[slot] == 2 && linkedOrder.stream().anyMatch(i -> slotCats[i] == 2)) {
                        OmniforgeStaffKeyHandler.bridge().onToggleLinked(slot);
                        return true;
                    }
                    linkedOrder.add(slot);
                    linkedOrder.sort(java.util.Comparator.comparingInt(i -> slotCats[i]));
                }
                OmniforgeStaffKeyHandler.bridge().onToggleLinked(slot);
                return true;
            }
        } else if (button == 0) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        var xKey = OmniforgeStaffKeyHandler.goetyWandSlotKey();
        if (xKey != null && xKey.matches(keyCode, scanCode)) {
            OmniforgeStaffKeyHandler.bridge().onOpenVault();
            onClose();
            return true;
        }
        if (OmniforgeStaffKeyHandler.KEY_ADVENT.matches(keyCode, scanCode)) {
            OmniforgeStaffKeyHandler.bridge().onTriggerAdvent();
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        var zKey = OmniforgeStaffKeyHandler.goetyWandCircleKey();
        if (zKey != null && zKey.matches(keyCode, scanCode)) {
            if (hoveredSlot >= 0 && !slots[hoveredSlot].isEmpty() && hoveredSlot != primarySlot) {
                primarySlot = hoveredSlot;
                OmniforgeStaffKeyHandler.bridge().onSelectPrimary(hoveredSlot);
            }
            onClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }
}
