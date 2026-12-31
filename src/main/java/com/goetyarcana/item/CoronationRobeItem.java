package com.goetyarcana.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import java.util.*;
import static com.goetyarcana.arena.OmniforgeConfig.*;
import static com.goetyarcana.item.OmniforgeTooltip.*;

public final class CoronationRobeItem extends Item implements ICurioItem {
    private static final String ID = "goetyarcana.robe_id";
    private final Set<UUID> restoring = new HashSet<>();

    public CoronationRobeItem() {
        super(new Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
        MinecraftForge.EVENT_BUS.addListener(this::changed);
    }

    @Override public boolean canUnequip(SlotContext ctx, ItemStack stack) {
        return ctx.entity() instanceof Player p && p.isCreative();
    }

    @Override public ICurio.DropRule getDropRule(SlotContext ctx, DamageSource source, int looting, boolean hit, ItemStack stack) {
        return ICurio.DropRule.ALWAYS_KEEP;
    }

    @Override public void curioTick(SlotContext ctx, ItemStack stack) {
        if (ctx.entity() instanceof ServerPlayer && !stack.getOrCreateTag().hasUUID(ID))
            stack.getTag().putUUID(ID, UUID.randomUUID());
    }

    private boolean same(ItemStack stack, ItemStack old) {
        return stack.is(this) && old.hasTag() && old.getTag().hasUUID(ID) && stack.hasTag()
                && stack.getTag().hasUUID(ID) && old.getTag().getUUID(ID).equals(stack.getTag().getUUID(ID));
    }

    private void changed(CurioChangeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !e.getIdentifier().equals("body")
                || !e.getFrom().is(this) || e.getTo().is(this) || p.isCreative() || p.isSpectator()
                || !p.isAlive() || p.isChangingDimension() || !restoring.add(p.getUUID())) return;
        try {
            CuriosApi.getCuriosInventory(p).resolve().flatMap(inv -> inv.getStacksHandler("body")).ifPresent(body -> {
                var slots = body.getStacks();
                int i = e.getSlotIndex();
                if (i >= slots.getSlots()) return;
                var old = e.getFrom().copy();
                for (int j=0;j<slots.getSlots();j++) if (same(slots.getStackInSlot(j),old)) return;
                var displaced = slots.getStackInSlot(i);
                if (same(p.containerMenu.getCarried(),old)) p.containerMenu.setCarried(ItemStack.EMPTY);
                else p.getInventory().clearOrCountMatchingItems(s -> same(s,old),1,p.inventoryMenu.getCraftSlots());
                slots.setStackInSlot(i,old);
                if (!displaced.isEmpty()) p.getInventory().placeItemBackInInventory(displaced);
                p.containerMenu.broadcastChanges();
            });
        } finally { restoring.remove(p.getUUID()); }
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        String key = "tooltip.goetyarcana.coronation.";
        if (expanded()) {
            skill(lines,key+"skill1",pct(1-CORONATION_COST_SCALE.get()),pct(1-CORONATION_CAST_TIME_SCALE.get()));
            skill(lines,key+"skill2",seconds(CORONATION_HURT_IFRAME_TICKS.get()));
            skill(lines,key+"skill3");
            skill(lines,key+"skill4",pct(CORONATION_RETALIATE_RATIO.get()),pct(CORONATION_BANISH_CHANCE.get()));
            skill(lines,key+"skill5");
            skill(lines,key+"skill6");
        } else {
            lore(lines,"coronation");
            hint(lines);
        }
        lines.add(Component.translatable(key+"binding").withStyle(ChatFormatting.GOLD,ChatFormatting.ITALIC));
    }
}
