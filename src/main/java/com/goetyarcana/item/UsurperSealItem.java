package com.goetyarcana.item;

import com.goetyarcana.arena.OmniforgeConfig;
import com.goetyarcana.registry.*;
import com.goetyarcana.event.OmniforgeLootEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import java.util.*;
import static com.goetyarcana.network.OmniforgeLootPacket.*;

public final class UsurperSealItem extends Item implements ICurioItem {
    private record Intent(int index, long tick) {}
    private final Map<ServerPlayer, Intent> removals = new WeakHashMap<>();

    public UsurperSealItem() {
        super(new Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
        MinecraftForge.EVENT_BUS.addListener(this::changed);
    }

    private static Optional<IDynamicStackHandler> charms(ServerPlayer p) {
        return CuriosApi.getCuriosInventory(p).resolve().flatMap(i -> i.getStacksHandler("charm"))
                .map(handler -> handler.getStacks());
    }

    public static void ascend(ServerPlayer p) {
        charms(p).ifPresent(slots -> {
            for (int i = 0; i < slots.getSlots(); i++) {
                if (!slots.getStackInSlot(i).is(ModItems.OMNIFORGE_RESONANCE_CHARM.get())) continue;
                slots.setStackInSlot(i, new ItemStack(ModItems.USURPER_SEAL.get()));
                p.getPersistentData().putBoolean(SEAL, true);
                send(p, ASCENSION, 0, true);
                p.level().playSound(null, p.blockPosition(), ModSounds.OMNIFORGE_RESONANCE_CLAIM.get(),
                        p.getSoundSource(), 1.2F, .72F);
                break;
            }
        });
    }

    // Follow the actual stack through shift-click/number-key swaps, which can bypass extractItem.
    private static final String TOKEN = "goetyarcana.seal_id";

    @Override public void curioTick(SlotContext slot, ItemStack stack) {
        if (slot.entity() instanceof ServerPlayer && !slot.cosmetic() && !stack.getOrCreateTag().hasUUID(TOKEN))
            stack.getOrCreateTag().putUUID(TOKEN, UUID.randomUUID());
    }

    private boolean moved(ItemStack stack, ItemStack old) {
        return stack.is(this) && stack.hasTag() && stack.getTag().hasUUID(TOKEN)
                && old.hasTag() && old.getTag().hasUUID(TOKEN)
                && stack.getTag().getUUID(TOKEN).equals(old.getTag().getUUID(TOKEN));
    }

    @Override public boolean canUnequip(SlotContext slot, ItemStack stack) {
        if (slot.cosmetic() || !(slot.entity() instanceof ServerPlayer p) || p.isCreative() || !p.isAlive()) return true;
        // Curios also probes this hook during simulated extraction. Charge only on a confirmed change.
        boolean menu = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames ->
                frames.anyMatch(f -> AbstractContainerMenu.class.isAssignableFrom(f.getDeclaringClass())));
        if (menu) removals.put(p, new Intent(slot.index(), p.level().getGameTime()));
        return menu;
    }

    private void changed(CurioChangeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !"charm".equals(e.getIdentifier())
                || !e.getFrom().is(this) || e.getTo().is(this)) return;
        var intent = removals.remove(p);
        if (!p.isAlive() || p.isRemoved() || p.isCreative() || p.isSpectator() || p.isChangingDimension()) return;
        int i = e.getSlotIndex();
        var original = e.getFrom().copy();
        boolean transferred = moved(p.containerMenu.getCarried(), original)
                || p.getInventory().hasAnyMatching(stack -> moved(stack, original));
        boolean curioMenu = p.containerMenu.getClass().getName().startsWith("top.theillusivec4.curios.");
        if ((intent != null && intent.index == i && p.level().getGameTime() - intent.tick <= 2)
                || (curioMenu && transferred)) {
            // Finish Curios' stack iteration before the death handler drops equipment.
            p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount(), () -> OmniforgeLootEvents.unbind(p)));
            return;
        }
        // A raw handler overwrite bypasses canUnequip. Recheck after Curios updates its previous-stack snapshot.
        p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount(), () -> charms(p).ifPresent(slots -> {
            if (!p.isAlive() || p.isRemoved() || i >= slots.getSlots()) return;
            var displaced = slots.getStackInSlot(i);
            if (displaced.is(this)) return;
            for (int j = 0; j < slots.getSlots(); j++) {
                if (moved(slots.getStackInSlot(j), original)) return;
            }
            if (moved(p.containerMenu.getCarried(), original)) p.containerMenu.setCarried(ItemStack.EMPTY);
            else p.getInventory().clearOrCountMatchingItems(stack -> moved(stack, original), 1, p.inventoryMenu.getCraftSlots());
            slots.setStackInSlot(i, original);
            if (!displaced.isEmpty()) p.getInventory().placeItemBackInInventory(displaced);
        })));
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        boolean expanded = OmniforgeTooltip.expanded();
        if (expanded) {
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill1",
                    OmniforgeTooltip.pct(OmniforgeConfig.USURPER_DAMAGE_REDUCTION.get()),
                    OmniforgeTooltip.pct(OmniforgeConfig.USURPER_MAX_HIT_RATIO.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill2");
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill3",
                    OmniforgeTooltip.pct(OmniforgeConfig.USURPER_BANISH_CHANCE.get()),
                    OmniforgeTooltip.pct(OmniforgeConfig.USURPER_BANISH_BOSS_CHANCE.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill4",
                    OmniforgeTooltip.pct(OmniforgeConfig.USURPER_DEBUFF_REFLECT_RATIO.get()), reflectCap());
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill5",
                    OmniforgeTooltip.num(OmniforgeConfig.USURPER_SILENCE_RADIUS.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill6",
                    OmniforgeTooltip.timeSlowKey(),
                    OmniforgeTooltip.seconds(OmniforgeConfig.USURPER_TIME_SLOW_DURATION_TICKS.get()),
                    OmniforgeTooltip.num(OmniforgeConfig.USURPER_TIME_SLOW_RADIUS.get()),
                    OmniforgeTooltip.seconds(OmniforgeConfig.USURPER_TIME_SLOW_COOLDOWN_TICKS.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.usurper.skill7");
        } else {
            for (int i = 1; i <= 4; i++)
                lines.add(Component.translatable("tooltip.goetyarcana.usurper.lore" + i)
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            OmniforgeTooltip.hint(lines);
        }
        lines.add(Component.translatable("tooltip.goetyarcana.usurper.curse").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
    }

    private static Component reflectCap() {
        float cap = OmniforgeConfig.USURPER_DEBUFF_REFLECT_CAP.get().floatValue();
        return cap > 0.0F
                ? Component.translatable("tooltip.goetyarcana.usurper.cap", OmniforgeTooltip.num(cap))
                : Component.translatable("tooltip.goetyarcana.usurper.no_cap");
    }
}
