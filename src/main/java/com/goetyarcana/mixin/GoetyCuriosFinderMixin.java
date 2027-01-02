package com.goetyarcana.mixin;

import com.Polarice3.Goety.utils.CuriosFinder;
import com.goetyarcana.combat.OmniforgeGear;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CuriosFinder.class, remap = false)
public abstract class GoetyCuriosFinderMixin {
    // Only school equipment. In particular, never spoof arbitrary Curios slots or inventory queries.
    @Inject(method = {
            "hasDarkRobe", "hasMagicHat", "hasWildRobe", "hasWildCrown", "hasWildSet",
            "hasGeoRobe", "hasGeoSet", "hasVoidRobe", "hasVoidCrown", "hasVoidSet",
            "hasIllusionRobe", "hasWitchHat", "hasWitchRobe", "hasWarlockRobe", "hasWitchSet",
            "hasNetherRobe", "hasNetherCrown", "hasNetherSet", "hasUnholyRobe", "hasUnholyHat",
            "hasNecroCrown", "hasNecroCape", "hasNecroSet", "hasNamelessCrown", "hasNamelessCape",
            "hasNamelessSet", "hasUndeadCrown", "hasUndeadCape", "hasUndeadSet",
            "hasFrostRobes", "hasFrostCrown", "hasFrostSet", "hasWindyRobes", "hasWindRobes",
            "hasWindCrown", "hasWindSet", "hasStormRobes", "hasStormCrown", "hasStormSet",
            "hasAbyssCrown", "hasAbyssRobes", "hasAbyssSet"
    }, at = @At("HEAD"), cancellable = true)
    private static void arcana$school(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (entity instanceof Player && OmniforgeGear.coronationRobe(entity)) result.setReturnValue(true);
    }

    // Goety 2.5.61.1 also uses the unholy set for villager/trader conversion, including
    // a callback mixed into Villager itself. Restrict this exception to that set query.
    @Inject(method = "hasUnholySet", at = @At("HEAD"), cancellable = true)
    private static void arcana$unholy(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (!(entity instanceof Player) || !OmniforgeGear.coronationRobe(entity)) return;
        boolean conversion = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames ->
                frames.map(StackWalker.StackFrame::getDeclaringClass)
                        .dropWhile(type -> type == CuriosFinder.class).findFirst()
                        .map(type -> type == com.Polarice3.Goety.common.events.ModEvents.class
                                || net.minecraft.world.entity.npc.AbstractVillager.class.isAssignableFrom(type))
                        .orElse(false));
        result.setReturnValue(!conversion);
    }
}
