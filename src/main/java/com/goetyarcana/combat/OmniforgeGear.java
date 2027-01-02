package com.goetyarcana.combat;

import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import com.goetyarcana.network.OmniforgeLootPacket;
import com.goetyarcana.arena.OmniforgeConfig;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import java.util.Set;

public final class OmniforgeGear {
    public static boolean robe(LivingEntity entity) {
        return coronationRobe(entity) || ModList.get().isLoaded("curios") && Equipped.in(entity, "body", ModItems.OMNIFORGE_ROBE.get());
    }

    public static boolean coronationRobe(LivingEntity entity) {
        return ModList.get().isLoaded("curios") && Equipped.in(entity, "body", ModItems.CORONATION_ROBE.get());
    }

    public static float costScale(LivingEntity entity) {
        return coronationRobe(entity) ? OmniforgeConfig.CORONATION_COST_SCALE.get().floatValue() : robe(entity) ? .7F : 1F;
    }

    public static boolean charm(LivingEntity entity) {
        return ModList.get().isLoaded("curios") && Equipped.in(entity, "charm", ModItems.OMNIFORGE_RESONANCE_CHARM.get());
    }

    public static boolean usurper(LivingEntity entity) {
        return ModList.get().isLoaded("curios") && Equipped.in(entity, "charm", ModItems.USURPER_SEAL.get());
    }

    public static void ascend(ServerPlayer p) {
        // Close the cached vault before replacing a staff or its contents.
        if (p.containerMenu instanceof com.goetyarcana.staff.FocusMenu) p.closeContainer();
        if (com.goetyarcana.staff.StaffSlots.ascend(p)) {
            announce(p, 11, "staff_ascend");
        } else if (upgrade(p, "charm", ModItems.OMNIFORGE_RESONANCE_CHARM.get(), ModItems.USURPER_SEAL.get())) {
            announce(p, 4, "ascension");
        } else if (upgrade(p, "body", ModItems.OMNIFORGE_ROBE.get(), ModItems.CORONATION_ROBE.get())) {
            announce(p, 6, "coronation");
        } else if (com.goetyarcana.staff.StaffSlots.upgradeFocus(p, ModItems.OMNIFORGE_EDICT_FOCUS.get(), ModItems.FINAL_EDICT_FOCUS.get())
                || upgrade(p, null, ModItems.OMNIFORGE_EDICT_FOCUS.get(), ModItems.FINAL_EDICT_FOCUS.get())) {
            announce(p, 7, "final_edict");
        }
    }

    private static void announce(ServerPlayer p, int fx, String name) {
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
        p.getPersistentData().putBoolean(OmniforgeLootPacket.SEAL, usurper(p));
        p.getPersistentData().putBoolean(OmniforgeLootPacket.CROWN, coronationRobe(p));
        OmniforgeLootPacket.send(p, fx, 0, true);
        p.level().playSound(null,p.blockPosition(),ModSounds.OMNIFORGE_RESONANCE_CLAIM.get(),p.getSoundSource(),1.2F,.72F);
        String key = "omniforge.goetyarcana." + name;
        p.sendSystemMessage(Component.translatable(key+".line1").withStyle(ChatFormatting.GOLD));
        com.goetyarcana.event.FrostPhase2Handler.schedule(p.serverLevel(), 65, () -> {
            if (!p.isRemoved()) p.sendSystemMessage(Component.translatable(key+".line2").withStyle(ChatFormatting.RED));
        });
    }

    private static boolean upgrade(ServerPlayer p, String slot, Item from, Item to) {
        if (slot != null && ModList.get().isLoaded("curios") && Equipped.replace(p,slot,from,to)) return true;
        var inv = p.getInventory();
        for (var hand : net.minecraft.world.InteractionHand.values()) {
            var stack = p.getItemInHand(hand);
            if (stack.is(from)) {
                p.setItemInHand(hand, upgraded(stack,to));
                return true;
            }
            if (slot == null && socket(stack,from,to)) return true;
        }
        if (slot == null) for (var stack : inv.items) if (socket(stack,from,to)) return true;
        for (int i=0; i<inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack.is(from)) {
                inv.setItem(i, upgraded(stack,to));
                return true;
            }
        }
        return false;
    }

    private static boolean socket(ItemStack wand, Item from, Item to) {
        if (wand.getItem() instanceof com.goetyarcana.staff.OmniforgeStaff || !(wand.getItem() instanceof IWand)) return false;
        // Resolved foci may be reservations in another inventory. Only replace physical sockets.
        var handler = SoulUsingItemHandler.get(wand);
        if (!handler.getSlot().is(from)) return false;
        handler.setStackInSlot(0, upgraded(handler.getSlot(),to));
        return true;
    }

    private static ItemStack upgraded(ItemStack old, Item to) {
        var result = new ItemStack(to);
        if (old.hasTag()) result.setTag(old.getTag().copy());
        return result;
    }

    private static final Set<String> RELIC_IDS = Set.of("goetyarcana:usurper_seal",
            "goetyarcana:coronation_robe", "goetyarcana:final_edict_focus");

    public static boolean isEmpoweredRelic(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ModItems.USURPER_SEAL.get()) || stack.is(ModItems.CORONATION_ROBE.get())
                || stack.is(ModItems.FINAL_EDICT_FOCUS.get()));
    }

    public static boolean fullRelicTeam(net.minecraft.server.level.ServerLevel level, int index) {
        var data = com.goetyarcana.arena.DreamArenaSession.get(level);
        Set<String> found = new java.util.HashSet<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || data.instanceOf(player.getUUID()) != index) continue;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++)
                if (scan(player.getInventory().getItem(i), 0, found)) return true;
            if (ModList.get().isLoaded("curios") && scanCurios(player, found)) return true;
        }
        return false;
    }

    private static boolean scanCurios(ServerPlayer player, Set<String> found) {
        var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).resolve();
        if (inventory.isEmpty()) return false;
        for (var handler : inventory.get().getCurios().values()) {
            var stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++)
                if (scan(stacks.getStackInSlot(i), 0, found)) return true;
            var cosmetic = handler.getCosmeticStacks();
            for (int i = 0; i < cosmetic.getSlots(); i++)
                if (scan(cosmetic.getStackInSlot(i), 0, found)) return true;
        }
        return false;
    }

    private static boolean scan(ItemStack stack, int depth, Set<String> found) {
        if (stack.isEmpty() || depth > 5) return false;
        if (isEmpoweredRelic(stack)) {
            found.add(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
            return found.size() == RELIC_IDS.size();
        }
        var tag = stack.getTag();
        if (tag != null && scanTag(tag, depth, found)) return true;
        var handler = stack.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).resolve();
        if (handler.isPresent()) {
            var inv = handler.get();
            for (int i = 0; i < inv.getSlots(); i++)
                if (scan(inv.getStackInSlot(i), depth + 1, found)) return true;
        }
        return false;
    }

    private static boolean scanTag(Tag tag, int depth, Set<String> found) {
        if (depth > 5) return false;
        if (tag instanceof CompoundTag compound) {
            if (compound.contains("id", Tag.TAG_STRING) && RELIC_IDS.contains(compound.getString("id"))) {
                found.add(compound.getString("id"));
                return found.size() == RELIC_IDS.size();
            }
            for (String key : compound.getAllKeys())
                if (scanTag(compound.get(key), depth + 1, found)) return true;
        } else if (tag instanceof ListTag list) {
            for (Tag entry : list)
                if (scanTag(entry, depth + 1, found)) return true;
        }
        return false;
    }

    private static final class Equipped {
        static boolean replace(ServerPlayer p, String slot, Item from, Item to) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).resolve()
                    .flatMap(inv -> inv.getStacksHandler(slot)).map(handler -> {
                        var stacks = handler.getStacks();
                        for (int i=0; i<stacks.getSlots(); i++) {
                            var old = stacks.getStackInSlot(i);
                            if (!old.is(from)) continue;
                            stacks.setStackInSlot(i, upgraded(old,to));
                            return true;
                        }
                        return false;
                    }).orElse(false);
        }
        static boolean in(LivingEntity entity, String slot, Item item) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(entity).resolve()
                    .flatMap(inv -> inv.getStacksHandler(slot)).map(handler -> {
                        var stacks = handler.getStacks();
                        for (int i=0; i<stacks.getSlots(); i++) if (stacks.getStackInSlot(i).is(item)) return true;
                        return false;
                    }).orElse(false);
        }
    }
}
