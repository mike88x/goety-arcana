package com.goetyarcana.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Call only while the relevant item is held. Claims registered mappings for the
 * current input without rebinding keys or cancelling Forge input events.
 */
public final class HeldItemKeyPriority {
    private HeldItemKeyPriority() {}

    /** Run at HIGHEST after Forge dispatches a press, in descending action priority. */
    public static boolean claimPressed(Minecraft mc, KeyMapping owner) {
        if (owner == null || !owner.isDown() || owner.isUnbound() || mc.screen != null
                || mc.player == null || mc.level == null) return false;
        suppressConflicts(mc, owner);
        return true;
    }

    /** Tick fallback also handles a press and release between two client ticks. */
    public static boolean consumeClick(Minecraft mc, KeyMapping owner) {
        if (owner == null || mc.screen != null || mc.player == null || mc.level == null
                || owner.isUnbound() || !owner.consumeClick()) return false;
        suppressConflicts(mc, owner);
        return true;
    }

    private static void suppressConflicts(Minecraft mc, KeyMapping owner) {
        var key = owner.getKey();
        for (var other : mc.options.keyMappings) {
            if (other == owner || !key.equals(other.getKey())
                    || other.getKeyModifier() != owner.getKeyModifier()
                    || !other.getKeyConflictContext().isActive()) continue;
            while (other.consumeClick()) {
                // Drain queued repeats so they cannot fire after switching items.
            }
            other.setDown(false);
        }
    }
}
