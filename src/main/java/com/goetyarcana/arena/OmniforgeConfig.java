package com.goetyarcana.arena;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class OmniforgeConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.BooleanValue VIZIER = BUILDER.define("enableVizierCameo", true);
    public static final ForgeConfigSpec.BooleanValue APOSTLE = BUILDER.define("enableApostleCameo", true);
    public static final ForgeConfigSpec.BooleanValue REVIVE = BUILDER.comment("Allow lethal damage saves and totems during sub-25% erasure.")
            .define("allowErasureRevival", false);

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BUILDER.build(), "goetyarcana-omniforge.toml");
    }
}
