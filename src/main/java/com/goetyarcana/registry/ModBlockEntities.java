package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.StarAbyssTrophyBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.*;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, GoetyArcanaMod.MOD_ID);
    public static final RegistryObject<BlockEntityType<StarAbyssTrophyBlockEntity>> STAR_ABYSS_TROPHY =
            TYPES.register("star_abyss_trophy", () -> BlockEntityType.Builder.of(
                    StarAbyssTrophyBlockEntity::new, ModBlocks.STAR_ABYSS_TROPHY.get()).build(null));
}
