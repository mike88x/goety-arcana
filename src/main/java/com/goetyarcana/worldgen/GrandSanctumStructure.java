package com.goetyarcana.worldgen;

import com.goetyarcana.registry.ModStructurePoolElements;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

import java.util.Optional;

/** Keep the rigid assembly intact. Sample terrain only when the biome has accepted the start. */
public final class GrandSanctumStructure extends Structure {
    public static final Codec<GrandSanctumStructure> CODEC = JigsawStructure.CODEC.xmap(
            GrandSanctumStructure::new, s -> s.jigsaw);
    private final JigsawStructure jigsaw;

    private GrandSanctumStructure(JigsawStructure jigsaw) {
        super(jigsaw.getModifiedStructureSettings());
        this.jigsaw = jigsaw;
    }

    @Override public StructureType<?> type() {
        return ModStructurePoolElements.GRAND_SANCTUM.get();
    }

    @Override public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return jigsaw.findGenerationPoint(context).map(stub -> new GenerationStub(stub.position(), builder -> {
            var pieces = stub.getPiecesBuilder().build().pieces();
            pieces.forEach(builder::addPiece);
            if (pieces.isEmpty() || !(pieces.get(0) instanceof PoolElementStructurePiece nave)) return;
            int base = nave.getPosition().getY();
            int lift = 0;
            for (var piece : pieces) {
                var box = piece.getBoundingBox();
                boolean gate = box.minY() < base;
                // The gate has a five-block foundation. Floating rooms need air under their crystal tips.
                int clearance = gate ? base : Math.max(base + 2, box.minY() - 1);
                int step = gate ? 5 : 8;
                for (int x = box.minX(); x < box.maxX() + step; x += step) {
                    for (int z = box.minZ(); z < box.maxZ() + step; z += step) {
                        int ground = groundHeight(context, Math.min(x, box.maxX()), Math.min(z, box.maxZ()));
                        if (ground >= context.chunkGenerator().getSeaLevel())
                            lift = Math.max(lift, ground + 2 - clearance);
                    }
                }
            }
            if (lift > 0) builder.offsetPiecesVertically(lift);
        }));
    }

    private static int groundHeight(GenerationContext context, int x, int z) {
        var generator = context.chunkGenerator();
        var column = generator.getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        // The abyss has a separate floating island noise band starting at 92.
        for (int y = 91; y >= generator.getSeaLevel(); y--) {
            if (column.getBlock(y).isSolid()) return y;
        }
        return generator.getSeaLevel() - 1;
    }
}
