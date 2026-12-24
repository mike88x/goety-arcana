package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.worldgen.DrySinglePoolElement;
import com.goetyarcana.worldgen.GrandSanctumStructure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModStructurePoolElements {
    private ModStructurePoolElements() {}

    public static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, GoetyArcanaMod.MOD_ID);
    public static final RegistryObject<StructureType<GrandSanctumStructure>> GRAND_SANCTUM =
            STRUCTURES.register("grand_sanctum", () -> () -> GrandSanctumStructure.CODEC);

    public static final DeferredRegister<StructurePoolElementType<?>> POOL_ELEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_POOL_ELEMENT, GoetyArcanaMod.MOD_ID);
    public static final RegistryObject<StructurePoolElementType<DrySinglePoolElement>> DRY_SINGLE_POOL_ELEMENT =
            POOL_ELEMENTS.register("dry_single_pool_element", () -> () -> DrySinglePoolElement.CODEC);
}
