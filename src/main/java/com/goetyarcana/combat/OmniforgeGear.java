package com.goetyarcana.combat;

import com.goetyarcana.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraftforge.fml.ModList;

public final class OmniforgeGear {
    public static boolean robe(LivingEntity entity) {
        return ModList.get().isLoaded("curios") && Equipped.in(entity, "body", ModItems.OMNIFORGE_ROBE.get());
    }

    public static boolean charm(LivingEntity entity) {
        return ModList.get().isLoaded("curios") && Equipped.in(entity, "charm", ModItems.OMNIFORGE_RESONANCE_CHARM.get());
    }

    private static final class Equipped {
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
