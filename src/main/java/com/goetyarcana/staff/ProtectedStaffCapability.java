package com.goetyarcana.staff;

import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import net.minecraft.core.Direction;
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

    private static final class ProtectedHandler extends SoulUsingItemHandler {
        ProtectedHandler(ItemStack stack) {
            super(stack);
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
