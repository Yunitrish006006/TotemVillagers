package dev.totem.villagers.mixin;

import dev.totem.villagers.world.NaturalStoneFaces;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class NaturalStoneSurfaceMixin {
    @Inject(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;Lnet/minecraft/world/level/levelgen/NoiseSettings;)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("RETURN"))
    private void totemVillagers$recordRock(ChunkAccess chunk,
            net.minecraft.world.level.levelgen.blending.Blender blender,
            net.minecraft.world.level.levelgen.RandomState random,
            net.minecraft.world.level.StructureManager structures,
            net.minecraft.server.level.WorldGenRegion region,
            java.util.Set<?> possibleBiomes,
            net.minecraft.world.level.levelgen.NoiseSettings settings,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<ChunkAccess> cir) {
        NaturalStoneFaces.recordSurface(chunk);
    }
}
