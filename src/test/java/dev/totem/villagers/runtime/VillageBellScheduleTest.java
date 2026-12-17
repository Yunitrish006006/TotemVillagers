package dev.totem.villagers.runtime;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VillageBellScheduleTest {
    @Test
    void crossingNegativeChunkBoundaryRequiresEveryTouchedChunk() {
        var start = new Vec3(-15.5, 64, -8);
        var end = new Vec3(-17.5, 64, -8);
        Set<String> checked = new HashSet<>();
        assertTrue(LoadedRayChunks.containsOnlyLoaded(start, end, (x, z) -> {
            checked.add(x + "," + z);
            return true;
        }));
        assertEquals(Set.of("-1,-1", "-2,-1"), checked);
        assertFalse(LoadedRayChunks.containsOnlyLoaded(start, end, (x, z) -> x != -2));
    }

    @Test
    void boundaryMarginChecksNeighbourBeforeRaycast() {
        var point = new Vec3(15.5, 70, 8);
        assertFalse(LoadedRayChunks.containsOnlyLoaded(point, point, (x, z) -> x == 0 && z == 0));
        assertTrue(LoadedRayChunks.containsOnlyLoaded(point, point, (x, z) -> (x == 0 || x == 1) && z == 0));
    }
}
