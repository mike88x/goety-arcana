package com.goetyarcana.entity;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public final class LunarHareEntity extends DreamLandMob {
    public LunarHareEntity(EntityType<? extends LunarHareEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() { return attributes(6, 0.24); }

    @Override protected void customServerAiStep() {
        if (onGround() && !navigation.isDone() && tickCount % 12 == 0) {
            jumpFromGround();
            if (random.nextInt(4) == 0) playSound(ModSounds.LUNAR_HARE_HOP.get(), 0.5F, 1);
        }
    }
}
