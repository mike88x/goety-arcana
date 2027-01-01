package com.goetyarcana.staff;

import com.Polarice3.Goety.api.items.magic.IFocus;
import com.Polarice3.Goety.api.magic.*;
import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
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

    static boolean hasStoredPrimary(ItemStack staff) {
        if (!staff.hasTag()) return false;
        int main = primary(staff);
        for (Tag entry : staff.getTag().getList("OmniforgeSlots", Tag.TAG_COMPOUND))
            if (((CompoundTag) entry).getByte("Slot") == main) return true;
        return false;
    }

    // Protected staves store all eleven slots. Legacy saves kept the primary only in Goety.
    static ItemStack[] read(ItemStack staff) {
        var result = new ItemStack[COUNT];
        Arrays.fill(result, ItemStack.EMPTY);
        int primary = primary(staff);
        if (staff.hasTag()) {
            for (Tag entry : staff.getTag().getList("OmniforgeSlots", Tag.TAG_COMPOUND)) {
                var tag = (CompoundTag) entry;
                int i = tag.getByte("Slot");
                if (i >= 0 && i < COUNT) result[i] = ItemStack.of(tag);
            }
        }
        if (result[primary].isEmpty() || !OmniforgeStaff.linked(staff))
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
            if (slots[i].isEmpty()) continue;
            var entry = slots[i].save(new CompoundTag());
            entry.putByte("Slot", (byte)i);
            list.add(entry);
            cats[i] = category(slots[i]);
        }
        if (slots[primary].isEmpty()) cats[primary] = SOLO;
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

    public static boolean upgradeFocus(ServerPlayer p, Item from, Item to) {
        var inv = p.getInventory();
        if (upgradeSocket(p, p.getMainHandItem(), from, to)
                || upgradeSocket(p, p.getOffhandItem(), from, to)) return true;
        for (var stack : inv.items) {
            if (stack != p.getMainHandItem() && upgradeSocket(p, stack, from, to)) return true;
        }
        return false;
    }

    private static boolean upgradeSocket(ServerPlayer p, ItemStack wand, Item from, Item to) {
        if (!(wand.getItem() instanceof OmniforgeStaff)) return false;
        var slots = read(wand);
        int main = primary(wand);
        var original = StaffCast.originalFocus(p, wand);
        if (!original.isEmpty()) slots[main] = original;
        for (int i = 0; i < COUNT; i++) {
            if (!slots[i].is(from) || (i != main && !OmniforgeStaff.linked(wand))) continue;
            var next = new ItemStack(to);
            if (slots[i].hasTag()) next.setTag(slots[i].getTag().copy());
            if (!OmniforgeStaff.linked(wand)) {
                // Tier one still has a writable native socket.
                SoulUsingItemHandler.get(wand).setStackInSlot(0, next);
            } else {
                slots[i] = next;
                if (i == main) StaffCast.replaceOriginalFocus(p, wand, next);
                var mirror = SoulUsingItemHandler.get(wand).getSlot().copy();
                save(wand, slots, main);
                if (!original.isEmpty() && !ItemStack.matches(mirror, original))
                    SoulUsingItemHandler.get(wand).setStackInSlot(0, mirror);
            }
            p.getInventory().setChanged();
            return true;
        }
        return false;
    }

    public static boolean ascend(ServerPlayer p) {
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
