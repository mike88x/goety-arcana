package com.goetyarcana.staff;

import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.items.magic.DarkStaff;
import com.goetyarcana.client.renderer.OmniforgeStaffItemRenderer;
import com.goetyarcana.network.StaffPacket.Op;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.network.NetworkHooks;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

public class OmniforgeStaff extends DarkStaff {
    final int tier;

    public OmniforgeStaff(int tier) {
        super(new Properties().stacksTo(1).fireResistant(), 1D, SpellType.NONE);
        this.tier = tier;
    }

    @Override public List<SpellType> getSpellTypes() {
        return tier == 0 ? super.getSpellTypes() : List.of(SpellType.values());
    }

    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(
            ItemStack stack, @javax.annotation.Nullable CompoundTag nbt) {
        if (tier > 0) return new ProtectedStaffCapability(stack);
        return new com.Polarice3.Goety.common.items.capability.SoulUsingItemCapability(stack);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        if (tier == 1) consumer.accept(OmniforgeStaffItemRenderer.clientExtensions());
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> text, TooltipFlag flags) {
        super.appendHoverText(stack, level, text, flags);
        String key = getDescriptionId().replace("item.", "tooltip.");
        for (int i = 1; i <= 2; i++) text.add(Component.translatable(key + ".lore" + i).withStyle(ChatFormatting.GRAY));
    }

    public static void action(ServerPlayer p, Op op, int slot) {
        if (!p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu) return;
        InteractionHand hand = linked(p.getMainHandItem()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = p.getItemInHand(hand);
        if (!linked(stack)) return;
        if (StaffCast.busy(p)) {
            if (op == Op.ADVENT) StaffCast.cancel(p);
            return;
        }
        if (p.isUsingItem()) return;
        if (op == Op.OPEN) {
            int index = hand == InteractionHand.MAIN_HAND ? p.getInventory().selected : 40;
            NetworkHooks.openScreen(p, new SimpleMenuProvider((id, inv, player) -> new FocusMenu(id, inv, index),
                    Component.translatable("menu.goetyarcana.staff")), buf -> buf.writeByte(index));
            return;
        }
        if (op == Op.ADVENT) {
            StaffCast.start(p, hand, true);
            return;
        }
        var slots = StaffSlots.read(stack);
        int primary = StaffSlots.primary(stack);
        var tag = stack.getOrCreateTag();
        if (op == Op.CLEAR) tag.remove("LinkedSlots");
        else {
            if (slot < 0 || slot >= slots.length || slots[slot].isEmpty()) return;
            if (op == Op.SELECT) primary = slot;
            else {
                int[] order = StaffSlots.links(stack);
                if (Arrays.stream(order).anyMatch(i -> i == slot)) {
                    tag.putIntArray("LinkedSlots", Arrays.stream(order).filter(i -> i != slot).toArray());
                } else {
                    int cat = StaffSlots.category(slots[slot]);
                    if (cat == StaffSlots.SOLO) {
                        p.displayClientMessage(Component.translatable("message.goetyarcana.staff.solo"), true);
                        return;
                    }
                    if (cat == StaffSlots.CHANNEL && Arrays.stream(order).anyMatch(i -> i >= 0 && i < slots.length
                            && StaffSlots.category(slots[i]) == StaffSlots.CHANNEL)) {
                        p.displayClientMessage(Component.translatable("message.goetyarcana.staff.channel"), true);
                        return;
                    }
                    tag.putIntArray("LinkedSlots", IntStream.concat(Arrays.stream(order), IntStream.of(slot)).toArray());
                }
            }
        }
        StaffSlots.save(stack, slots, primary);
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
    }

    static boolean linked(ItemStack stack) {
        return stack.getItem() instanceof OmniforgeStaff staff && staff.tier > 0;
    }

    @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        if (tier > 0 && StaffSlots.links(context.getItemInHand()).length > 0) return InteractionResult.PASS;
        return super.useOn(context);
    }

    @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (tier > 0 && StaffSlots.links(stack).length > 0) return InteractionResult.PASS;
        return super.interactLivingEntity(stack, player, target, hand);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        var wand = p.getItemInHand(hand);
        if (p instanceof ServerPlayer server && StaffCast.busy(server)) return InteractionResultHolder.consume(wand);
        if (tier == 0 || StaffSlots.links(wand).length == 0) return super.use(level, p, hand);
        if (p instanceof ServerPlayer server) {
            StaffCast.start(server, hand, false);
            if (StaffCast.busy(server)) StaffCast.holdUse(p, hand);
        } else {
            // The client mirrors the holding state only so its release packet can stop a channel early.
            StaffCast.holdUse(p, hand);
        }
        return InteractionResultHolder.consume(wand);
    }

    @Override public int getUseDuration(ItemStack stack) {
        // The chained driver owns cast timing; a long hold state only exists to observe release.
        if (tier > 0 && StaffSlots.links(stack).length > 0) return 72000;
        return super.getUseDuration(stack);
    }

    /** True for the queued cast, where the hold state is not the native channel timer. */
    public static boolean chained(ItemStack stack) {
        return stack.getItem() instanceof OmniforgeStaff staff && staff.tier > 0
                && StaffSlots.links(stack).length > 0;
    }

    @Override public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remaining) {
        if (tier > 0 && StaffSlots.links(stack).length > 0) return;
        super.onUseTick(level, living, stack, remaining);
    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (tier > 0 && StaffSlots.links(stack).length > 0) {
            if (user instanceof ServerPlayer p) StaffCast.interrupted(p, stack);
            return stack;
        }
        var result = super.finishUsingItem(stack, level, user);
        if (user instanceof ServerPlayer p) StaffCast.completed(p, stack);
        return result;
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (tier > 0 && StaffSlots.links(stack).length > 0) {
            if (user instanceof ServerPlayer p) StaffCast.interrupted(p, stack);
            return;
        }
        super.releaseUsing(stack, level, user, remaining);
        if (user instanceof ServerPlayer p) StaffCast.interrupted(p, stack);
    }
}
