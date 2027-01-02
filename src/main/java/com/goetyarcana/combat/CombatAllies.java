package com.goetyarcana.combat;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.utils.MobUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;

public final class CombatAllies {
    private CombatAllies() {}

    // Resolve per caster: an allied field must not cancel an overlapping hostile field.
    public static boolean isAlly(Entity caster, Entity entity) {
        if (caster == null) return false;
        if (caster == entity) return true;
        if (!(caster instanceof ServerPlayer player)) return false;
        // Bound ownership traversal for nested summons and malformed owner cycles.
        for (int depth = 0; entity != null && depth < 8; depth++) {
            if (entity == caster || caster.isAlliedTo(entity) || entity.isAlliedTo(caster)
                    || MobUtil.areAllies(player, entity)) return true;
            if (entity instanceof IOwned servant) {
                if (caster.getUUID().equals(servant.getOwnerId())) return true;
                entity = servant.getTrueOwner();
            } else if (entity instanceof OwnableEntity pet) {
                if (caster.getUUID().equals(pet.getOwnerUUID())) return true;
                entity = pet.getOwner();
            } else if (entity instanceof Projectile shot) {
                entity = shot.getOwner();
            } else if (entity instanceof PrimedTnt tnt) {
                entity = tnt.getOwner();
            } else {
                break;
            }
        }
        return false;
    }
}
