package dev.totem.villagers.runtime;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/** Checks the live server raycast and stale-label cleanup without loading remote chunks. */
public final class VillageBellScheduleGameTest {
    @GameTest(maxTicks = 40)
    public void bellViewDoesNotLoadUnloadedChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockServerPlayerInLevel();
        try {
            var feet = helper.absolutePos(new BlockPos(4, 3, 4));
            for (int x = (feet.getX() >> 4) - 1; x <= (feet.getX() >> 4) + 1; x++) {
                for (int z = (feet.getZ() >> 4) - 1; z <= (feet.getZ() >> 4) + 1; z++) level.getChunk(x, z);
            }
            for (int z = 0; z < 3; z++) level.setBlockAndUpdate(feet.offset(0, 1, z), Blocks.AIR.defaultBlockState());
            var bell = feet.offset(0, 1, 3);
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            player.snapTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, 0, 0);
            player.setYHeadRot(0);
            VillageBellSchedule.update(player);
            helper.assertTrue(VillageBellSchedule.current(player) != null
                    && VillageBellSchedule.current(player).bell().pos().equals(bell), "Loaded bell was not observed: "
                    + VillageBellSchedule.current(player) + ", eye=" + player.getEyePosition(1) + ", direction="
                    + player.getViewVector(1) + ", loaded=" + LoadedRayChunks.containsOnlyLoaded(player.getEyePosition(1),
                    player.getEyePosition(1).add(player.getViewVector(1).scale(VillageBellSchedule.RANGE)),
                    (x, z) -> level.getChunkSource().getChunkNow(x, z) != null));

            BlockPos edge = null;
            for (int x = (feet.getX() >> 4) - 12; x <= (feet.getX() >> 4) + 12 && edge == null; x++) {
                for (int z = (feet.getZ() >> 4) - 12; z <= (feet.getZ() >> 4) + 12; z++) {
                    if (level.getChunkSource().getChunkNow(x, z) != null
                            && level.getChunkSource().getChunkNow(x, z + 1) == null) {
                        edge = new BlockPos(x * 16 + 8, 120, z * 16 + 12);
                        break;
                    }
                }
            }
            helper.assertTrue(edge != null, "Could not find a loaded chunk bordering an unloaded chunk");
            var nearBell = edge.south(2).above();
            level.setBlockAndUpdate(edge.above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(edge.south().above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(nearBell, Blocks.BELL.defaultBlockState());
            player.snapTo(edge.getX() + .5, edge.getY(), edge.getZ() + .5, 0, 0);
            player.setYHeadRot(0);
            VillageBellSchedule.update(player);
            helper.assertTrue(VillageBellSchedule.current(player) != null
                    && VillageBellSchedule.current(player).bell().pos().equals(nearBell),
                    "A loaded nearby bell was hidden by an unloaded chunk farther along the ray");
            level.setBlockAndUpdate(edge.south().above(), Blocks.STONE.defaultBlockState());
            VillageBellSchedule.update(player);
            helper.assertTrue(VillageBellSchedule.current(player) == null, "An opaque block did not hide the bell");
            helper.assertTrue(level.getChunkSource().getChunkNow(edge.getX() >> 4, (edge.getZ() >> 4) + 1) == null,
                    "Viewing a nearby bell loaded the remote chunk");
            level.setBlockAndUpdate(edge.south().above(), Blocks.AIR.defaultBlockState());
            VillageBellSchedule.update(player);
            helper.assertTrue(VillageBellSchedule.current(player) != null, "Could not restore the bell label before the unloaded test");

            int chunk = -62500;
            helper.assertTrue(level.getChunkSource().getChunkNow(chunk, chunk) == null, "Remote fixture chunk already loaded");
            player.snapTo(chunk * 16 + 8.5, 80, chunk * 16 + 8.5, 0, 0);
            player.setYHeadRot(0);
            VillageBellSchedule.update(player);
            helper.assertTrue(level.getChunkSource().getChunkNow(chunk, chunk) == null,
                    "Bell raycast loaded the remote chunk");
            helper.assertTrue(VillageBellSchedule.current(player) == null, "Unloaded ray retained a stale bell label");
            helper.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }
}
