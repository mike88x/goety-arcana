package com.goetyarcana.staff;

import com.Polarice3.Goety.api.items.magic.IFocus;
import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.*;

public final class FocusMenu extends AbstractContainerMenu {
    public static final DeferredRegister<MenuType<?>> TYPES = DeferredRegister.create(ForgeRegistries.MENU_TYPES, GoetyArcanaMod.MOD_ID);
    public static final RegistryObject<MenuType<FocusMenu>> TYPE = TYPES.register("omniforge_vault",
            () -> IForgeMenuType.create((id, inv, buf) -> new FocusMenu(id, inv, buf.readByte())));
    private final int held;
    private final net.minecraft.world.item.Item staffItem;

    public FocusMenu(int id, Inventory inv, int held) {
        super(TYPE.get(), id);
        this.held = held;
        this.staffItem = inv.getItem(held).getItem();
        var vault = new SimpleContainer(11);
        if (!inv.player.level().isClientSide) {
            var contents = StaffSlots.read(inv.getItem(held));
            for (int i = 0; i < 11; i++) vault.setItem(i, contents[i]);
            vault.addListener(box -> {
                var staff = inv.getItem(held);
                if (staff.isEmpty()) return;
                var updated = new ItemStack[11];
                for (int i = 0; i < 11; i++) updated[i] = box.getItem(i);
                StaffSlots.save(staff, updated, StaffSlots.primary(staff));
                inv.setChanged();
            });
        }
        for (int i = 0; i < 11; i++) {
            addSlot(new Slot(vault, i, i < 6 ? 35 + i * 18 : 44 + (i - 6) * 18, i < 6 ? 20 : 38) {
                @Override public boolean mayPlace(ItemStack item) { return item.getItem() instanceof IFocus; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int row = 0; row < 4; row++) for (int col = 0; col < 9; col++) {
            int index = (row + 1) % 4 * 9 + col;
            addSlot(new Slot(inv, index, 8 + col * 18, 74 + row * 18 + (row == 3 ? 4 : 0)) {
                @Override public boolean mayPickup(Player p) { return index != held; }
                @Override public boolean mayPlace(ItemStack item) { return index != held; }
            });
        }
    }

    @Override public boolean stillValid(Player p) {
        var current = p.getInventory().getItem(held);
        return p.isAlive() && !current.isEmpty() && current.getItem() == staffItem;
    }

    @Override public void clicked(int index, int button, ClickType type, Player p) {
        if (type == ClickType.SWAP && button == held || !stillValid(p)) return;
        super.clicked(index, button, type, p);
    }

    @Override public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        if (!(index < 11 ? moveItemStackTo(stack, 11, slots.size(), true) : moveItemStackTo(stack, 0, 11, false)))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p, stack);
        return before;
    }
}
