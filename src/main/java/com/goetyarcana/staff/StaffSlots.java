package com.goetyarcana.staff;

import com.Polarice3.Goety.api.items.magic.IFocus;
import com.Polarice3.Goety.api.magic.*;
import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Set;

public final class StaffSlots {
    static final int COUNT = 11;
    static final int SOLO = -1, INSTANT = 0, SUMMON = 1, CHANNEL = 2, MOVE = 3;
    private static final Set<String> MOVEMENT = Set.of("BlinkSpell", "RecallSpell", "EndWalkSpell",
            "BoltingSpell", "LeapingSpell", "GrappleSpell", "LaunchSpell", "BurrowingSpell", "TunnelSpell");
    private static final Set<String> SOLO_ONLY = Set.of("CraftingSpell", "EnderChestSpell", "CommandSpell", "CallSpell");

    static ISpell spell(ItemStack focus) {
        return focus.getItem() instanceof IFocus f ? f.getSpell() : null;
    }

    static int category(ItemStack focus) {
        ISpell spell = spell(focus);
        if (spell == null) return SOLO;
        String name = spell.getClass().getSimpleName();
        if (spell instanceof ITouchSpell || spell instanceof IBlockSpell || SOLO_ONLY.contains(name)) return SOLO;
        if (spell instanceof IChargingSpell) return CHANNEL;
        if (spell instanceof OmniforgeEdictSpell
                || spell instanceof com.goetyarcana.spell.FinalEdictSpell
                || spell instanceof com.goetyarcana.spell.ResonantShriekSpell) return CHANNEL;
        if (MOVEMENT.contains(name)) return MOVE;
        if (spell instanceof ISummonSpell || name.equals("VoidRuptureSpell")) return SUMMON;
        return INSTANT;
    }

    static int primary(ItemStack staff) {
        return staff.hasTag() ? Mth.clamp(staff.getTag().getInt("PrimarySlot"), 0, COUNT - 1) : 0;
    }

    static int[] links(ItemStack staff) {
        return staff.hasTag() ? staff.getTag().getIntArray("LinkedSlots") : new int[0];
    }

    // The native physical socket owns the primary. A focus reserved in an external bag is never copied.
    static ItemStack[] read(ItemStack staff) {
        var result = new ItemStack[COUNT];
        Arrays.fill(result, ItemStack.EMPTY);
        int primary = primary(staff);
        if (staff.hasTag()) {
            for (Tag entry : staff.getTag().getList("OmniforgeSlots", Tag.TAG_COMPOUND)) {
                var tag = (CompoundTag) entry;
                int i = tag.getByte("Slot");
                if (i >= 0 && i < COUNT && i != primary) result[i] = ItemStack.of(tag);
            }
        }
        result[primary] = SoulUsingItemHandler.get(staff).getSlot().copy();
        return result;
    }

    static void save(ItemStack staff, ItemStack[] slots, int primary) {
        var list = new ListTag();
        int[] cats = new int[COUNT];
        if (primary < 0 || primary >= COUNT) primary = 0;
        if (slots[primary].isEmpty()) {
            for (int i = 0; i < COUNT; i++) if (!slots[i].isEmpty()) {
                primary = i;
                break;
            }
        }
        for (int i = 0; i < COUNT; i++) {
            if (i == primary || slots[i].isEmpty()) continue;
            var entry = slots[i].save(new CompoundTag());
            entry.putByte("Slot", (byte)i);
            list.add(entry);
            cats[i] = category(slots[i]);
        }
        cats[primary] = category(slots[primary]);
        CompoundTag tag = staff.getOrCreateTag();
        tag.put("OmniforgeSlots", list);
        tag.putInt("PrimarySlot", primary);
        tag.putIntArray("SlotCats", cats);
        int[] order = Arrays.stream(links(staff)).filter(i -> i >= 0 && i < COUNT && !slots[i].isEmpty()
                && cats[i] != SOLO).distinct().toArray();
        boolean channel = false;
        int n = 0;
        for (int i : order) {
            if (cats[i] == CHANNEL && channel) continue;
            channel |= cats[i] == CHANNEL;
            order[n++] = i;
        }
        tag.putIntArray("LinkedSlots", Arrays.copyOf(order, n));
        SoulUsingItemHandler.get(staff).setStackInSlot(0, slots[primary].copy());
    }

    public static boolean ascend(net.minecraft.server.level.ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var old = p.getInventory().getItem(i);
            if (!old.is(com.goetyarcana.registry.ModItems.OMNIFORGE_STAFF.get())) continue;
            var nbt = old.save(new CompoundTag());
            nbt.putString("id", "goetyarcana:usurper_staff");
            var upgraded = ItemStack.of(nbt);
            int primary = primary(old);
            var slots = read(old);
            var preserved = StaffCast.originalFocus(p, old);
            if (!preserved.isEmpty()) slots[primary] = preserved;
            save(upgraded, slots, primary);
            p.getInventory().setItem(i, upgraded);
            p.getInventory().setChanged();
            return true;
        }
        return false;
    }
}
