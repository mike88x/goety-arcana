package com.goetyarcana.entity;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public final class LunarSnailEntity extends DreamLandMob {
    public LunarSnailEntity(EntityType<? extends LunarSnailEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() { return attributes(8, 0.06); }

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return ModSounds.LUNAR_SNAIL_CHIME.get();
    }
}
