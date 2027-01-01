package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.SoulRiftKeystoneBlock;
import com.goetyarcana.block.VoidCreeperHeadBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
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
    public static final RegistryObject<Block> STAR_ABYSS_TROPHY = BLOCKS.register("star_abyss_trophy",
            com.goetyarcana.block.StarAbyssTrophyBlock::new);

    // Permanent ritual components. The suspended halo and flames have no collision.
    public static final RegistryObject<Block> OMNIFORGE_LAW_BLOCK = BLOCKS.register("omniforge_law_block",
            () -> new Block(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.OBSIDIAN).strength(4F, 12F)));
    public static final RegistryObject<Block> OMNIFORGE_HALO_PILLAR = BLOCKS.register("omniforge_halo_pillar",
            () -> new RitualDecoration(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.OBSIDIAN).strength(4F, 12F).noOcclusion(),
                    net.minecraft.world.phys.shapes.Shapes.or(Block.box(2, 0, 2, 14, 3, 14), Block.box(5, 3, 5, 11, 16, 11))));
    public static final RegistryObject<Block> OMNIFORGE_STAR_BRAZIER = BLOCKS.register("omniforge_star_brazier",
            () -> new RitualDecoration(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.OBSIDIAN).strength(4F, 12F).noOcclusion().lightLevel(state -> 10),
                    Block.box(2, 0, 2, 14, 11, 14)));

    private static final class RitualDecoration extends Block {
        private final net.minecraft.world.phys.shapes.VoxelShape shape;

        RitualDecoration(BlockBehaviour.Properties properties, net.minecraft.world.phys.shapes.VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter level,
                BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
            return shape;
        }
    }

    // Temporary arena obstacles, deliberately without item forms.
    public static final RegistryObject<Block> OMNIFORGE_GEO_WALL = BLOCKS.register("omniforge_geo_wall",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(-1.0F, 3600000.0F)
                    .sound(SoundType.AMETHYST_CLUSTER).noOcclusion()
                    .lightLevel(s -> 5).isViewBlocking((s, l, p) -> true)));

    public static final RegistryObject<Block> OMNIFORGE_GEO_CORE = BLOCKS.register("omniforge_geo_core",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_MAGENTA).strength(-1.0F, 3600000.0F)
                    .sound(SoundType.AMETHYST).noOcclusion()
                    .lightLevel(s -> 12).isViewBlocking((s, l, p) -> false)));

    public static final RegistryObject<Block> OMNIFORGE_RIME_PILLAR = BLOCKS.register("omniforge_rime_pillar",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.ICE).strength(-1.0F, 3600000.0F)
                    .sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(s -> 6).isViewBlocking((s, l, p) -> false)));

    public static final RegistryObject<Block> OMNIFORGE_SOUL_TOMB = BLOCKS.register("omniforge_soul_tomb",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F)
                    .sound(SoundType.DEEPSLATE).noOcclusion()
                    .lightLevel(s -> 7).isViewBlocking((s, l, p) -> false)));

    public static final RegistryObject<Block> SANCTUM_BARRIER = BLOCKS.register("sanctum_barrier",
            () -> new com.goetyarcana.block.SanctumBarrierBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(-1.0F, 3600000.0F)
                    .noLootTable()
                    .noOcclusion()
                    .sound(SoundType.AMETHYST)
                    .lightLevel(state -> 11)
                    .isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)));

    public static final RegistryObject<Block> SANCTUM_SEAL_NODE = BLOCKS.register("sanctum_seal_node",
            () -> new com.goetyarcana.block.SanctumSealNodeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .strength(-1.0F, 3600000.0F)
                    .noLootTable()
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .lightLevel(state -> state.getValue(com.goetyarcana.block.SanctumSealNodeBlock.LIT) ? 14 : 4)));

    public static final RegistryObject<Block> DREAM_STONE = BLOCKS.register("dream_stone",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(2, 6)
                    .sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> DREAM_TURF = BLOCKS.register("dream_turf",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.8F).sound(SoundType.MOSS)));
    public static final RegistryObject<Block> DREAM_LOG = BLOCKS.register("dream_log",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2).sound(SoundType.WOOD)));
    public static final RegistryObject<Block> DREAM_LEAVES = BLOCKS.register("dream_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(0.2F)
                    .sound(SoundType.GRASS).randomTicks().noOcclusion()
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));
    public static final RegistryObject<Block> DREAM_TILE = BLOCKS.register("dream_tile",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(2.5F, 6)
                    .sound(SoundType.DEEPSLATE_TILES).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> DREAM_BLOOM = BLOCKS.register("dream_bloom",
            () -> new BushBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .sound(SoundType.GRASS).lightLevel(state -> 9)) {
                @Override
                protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
                    return state.is(DREAM_TURF.get()) || state.is(DREAM_STONE.get()) || super.mayPlaceOn(state, level, pos);
                }
            });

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
