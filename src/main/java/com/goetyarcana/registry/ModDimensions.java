package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

public final class ModDimensions {
    private static final ResourceLocation ID = new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_abyss");
    public static final ResourceKey<Level> DREAM_ABYSS = ResourceKey.create(Registries.DIMENSION, ID);
    public static final ResourceKey<DimensionType> DREAM_ABYSS_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, ID);

    private ModDimensions() {}
}
