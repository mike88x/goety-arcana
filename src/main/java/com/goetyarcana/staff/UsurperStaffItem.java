package com.goetyarcana.staff;

import com.goetyarcana.client.renderer.UsurperStaffItemRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

// Forge calls initializeClient before the staff constructor assigns its tier.
public final class UsurperStaffItem extends OmniforgeStaff {
    public UsurperStaffItem() {
        super(2);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(UsurperStaffItemRenderer.clientExtensions());
    }
}
