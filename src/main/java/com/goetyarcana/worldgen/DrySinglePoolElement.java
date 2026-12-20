package com.goetyarcana.worldgen;

import com.goetyarcana.registry.ModStructurePoolElements;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class DrySinglePoolElement extends SinglePoolElement {
    public static final Codec<DrySinglePoolElement> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(templateCodec(), processorsCodec(), projectionCodec())
                    .apply(instance, DrySinglePoolElement::new));

    private DrySinglePoolElement(Either<ResourceLocation, StructureTemplate> template,
                                 Holder<StructureProcessorList> processors, StructureTemplatePool.Projection projection) {
        super(template, processors, projection);
    }

    @Override
    protected StructurePlaceSettings getSettings(Rotation rotation, BoundingBox box, boolean keepJigsaws) {
        StructurePlaceSettings settings = super.getSettings(rotation, box, keepJigsaws);
        settings.setKeepLiquids(false);
        return settings;
    }

    @Override
    public StructurePoolElementType<?> getType() {
        return ModStructurePoolElements.DRY_SINGLE_POOL_ELEMENT.get();
    }
}
