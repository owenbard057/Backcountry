package com.owenbard.backcountry_wilds.mixin;
import java.util.function.Predicate;
import com.owenbard.backcountry_wilds.structure.StructureSuitability;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Structure.class)
public abstract class StructureTerrainMixin {
    @Inject(method="generate",at=@At("RETURN"),cancellable=true)
    private void backcountry_wilds$validate(Holder<Structure> holder,ResourceKey<Level> dimension,RegistryAccess registries,
        ChunkGenerator generator,BiomeSource biomes,RandomState random,StructureTemplateManager templates,long seed,
        ChunkPos chunk,int references,LevelHeightAccessor accessor,Predicate<Holder<Biome>> biomePredicate,CallbackInfoReturnable<StructureStart> cir) {
        if(!(generator instanceof BackcountryChunkGenerator backcountry_wilds)||!cir.getReturnValue().isValid())return;
        var start=cir.getReturnValue();var result=StructureSuitability.validate(holder,start,backcountry_wilds.context());
        StructureSuitability.debug(holder,start,backcountry_wilds.context(),result);
        if(!result.accepted())cir.setReturnValue(StructureStart.INVALID_START);
    }
}
