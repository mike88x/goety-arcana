package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.SoulRiftKeystoneBlock;
import com.goetyarcana.block.VoidCreeperHeadBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<Block> SOUL_RIFT_STONE = BLOCKS.register("soul_rift_stone",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE).strength(6.0F, 1200.0F)
                    .requiresCorrectToolForDrops().lightLevel(state -> 6)));
    public static final RegistryObject<Block> SOUL_RIFT_KEYSTONE = BLOCKS.register("soul_rift_keystone",
            () -> new SoulRiftKeystoneBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE).strength(10.0F, 1200.0F).requiresCorrectToolForDrops()
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(SoulRiftKeystoneBlock.LIT) ? 15 : 4)));

    /** 虚空苦力怕头颅 */
    public static final RegistryObject<Block> VOID_CREEPER_HEAD =
            BLOCKS.register("void_creeper_head", () -> new VoidCreeperHeadBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .strength(1.0F)
                            .sound(SoundType.WOOL)
                            .noOcclusion()));

    /** 尖啸之夜祭坛三件套。 */
    public static final RegistryObject<Block> SHRIEK_ALTAR =
            BLOCKS.register("shriek_altar", () -> new com.goetyarcana.block.ShriekAltarBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .strength(4.5F, 12.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.DEEPSLATE_BRICKS)
                            .lightLevel(state -> switch (state.getValue(com.goetyarcana.block.ShriekAltarBlock.STAGE)) {
                        case DORMANT -> 2;
                        case READY -> 6;
                        case ACTIVE -> 13;
                    })));

    public static final RegistryObject<Block> SHRIEK_PILLAR =
            BLOCKS.register("shriek_pillar", () -> new com.goetyarcana.block.ShriekPillarBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .strength(3.5F, 8.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.DEEPSLATE_BRICKS)
                            .noOcclusion()
                            .lightLevel(state -> switch (state.getValue(com.goetyarcana.block.ShriekPillarBlock.STAGE)) {
                        case DORMANT -> 0;
                        case READY -> 5;
                        case ACTIVE -> 10;
                    })));

    public static final RegistryObject<Block> SHRIEK_BRAZIER =
            BLOCKS.register("shriek_brazier", () -> new com.goetyarcana.block.ShriekBrazierBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .strength(3.5F, 8.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.DEEPSLATE_BRICKS)
                            .noOcclusion()
                            .lightLevel(state -> switch (state.getValue(com.goetyarcana.block.ShriekBrazierBlock.STAGE)) {
                        case DORMANT -> 0;
                        case READY -> 5;
                        case ACTIVE -> 15;
                    })));

    private ModBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
