package com.goetyarcana.staff;

import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import com.Polarice3.Goety.client.inventory.container.SoulItemContainer;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

/**
 * The eleven-slot staff keeps its authoritative focus list in its own NBT and mirrors the primary
 * focus into Goety's single-slot handler. Native container interaction must not extract or replace
 * that mirror independently, otherwise the same focus can be duplicated across the two views.
 */
@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class ProtectedStaffCapability implements ICapabilitySerializable<Tag> {
    private final ItemStack stack;
    private final LazyOptional<IItemHandler> holder = LazyOptional.of(this::handler);
    private SoulUsingItemHandler handler;

    public ProtectedStaffCapability(ItemStack stack) {
        this.stack = stack;
    }

    private SoulUsingItemHandler handler() {
        if (handler == null) handler = new ProtectedHandler(stack);
        return handler;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return ForgeCapabilities.ITEM_HANDLER.orEmpty(cap, holder);
    }

    @Override
    public Tag serializeNBT() {
        return handler().serializeNBT();
    }

    @Override
    public void deserializeNBT(Tag nbt) {
        if (nbt instanceof CompoundTag compound) handler().deserializeNBT(compound);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getContainer() instanceof SoulItemContainer menu)
                || player.containerMenu != menu) return;
        for (var slot : menu.slots) {
            if (slot instanceof SlotItemHandler itemSlot && itemSlot.getItemHandler() instanceof ProtectedHandler) {
                player.closeContainer();
                return;
            }
        }
    }

    static void mirror(ItemStack wand, ItemStack focus) {
        if (SoulUsingItemHandler.get(wand) instanceof ProtectedHandler protectedHandler)
            protectedHandler.writeMirror(focus);
    }

    private static final class ProtectedHandler extends SoulUsingItemHandler {
        ProtectedHandler(ItemStack stack) {
            super(stack);
        }

        // Goety casts through getSlot(). Forge inventory consumers must see no transferable item.
        @Override public ItemStack getSlot() { return super.getStackInSlot(0).copy(); }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public NonNullList<ItemStack> getContents() { return NonNullList.withSize(1, ItemStack.EMPTY); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public int getSlotLimit(int slot) { return 0; }
        @Override public void setStackInSlot(int slot, ItemStack stack) { }

        private void writeMirror(ItemStack focus) {
            super.setStackInSlot(0, focus.copy());
            setResolvedFocus(ItemStack.EMPTY, Long.MIN_VALUE, false);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }
    }
}
