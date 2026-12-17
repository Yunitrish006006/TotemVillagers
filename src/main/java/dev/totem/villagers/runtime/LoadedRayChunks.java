package dev.totem.villagers.runtime;

import java.util.function.BiPredicate;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class LoadedRayChunks {
    private LoadedRayChunks() {}

    static BlockHitResult clip(ServerLevel level, ClipContext context) {
        BlockGetter loadedOnly = new BlockGetter() {
            @Override public int getHeight() { return level.getHeight(); }
            @Override public int getMinY() { return level.getMinY(); }
            @Override public BlockState getBlockState(BlockPos pos) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(pos);
            }
            @Override public FluidState getFluidState(BlockPos pos) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                return chunk == null ? net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState() : chunk.getFluidState(pos);
            }
            @Override public BlockEntity getBlockEntity(BlockPos pos) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                return chunk == null ? null : chunk.getBlockEntity(pos);
            }
        };
        return loadedOnly.clip(context);
    }

    static boolean containsOnlyLoaded(Vec3 start, Vec3 end, BiPredicate<Integer, Integer> loaded) {
        // Include a block of margin for boundary-touching collision shapes.
        int minX = Mth.floor(Math.min(start.x, end.x) - 1) >> 4;
        int maxX = Mth.floor(Math.max(start.x, end.x) + 1) >> 4;
        int minZ = Mth.floor(Math.min(start.z, end.z) - 1) >> 4;
        int maxZ = Mth.floor(Math.max(start.z, end.z) + 1) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!loaded.test(x, z)) return false;
            }
        }
        return true;
    }
}
