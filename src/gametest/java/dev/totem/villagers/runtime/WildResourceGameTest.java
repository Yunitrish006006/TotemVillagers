package dev.totem.villagers.runtime;

import dev.totem.villagers.config.WorkBackedTradingMode;
import dev.totem.villagers.config.WorkBackedTradingSettingsSavedData;
import dev.totem.villagers.inventory.VillagerWorkInventorySavedData;
import dev.totem.villagers.worker.BlockCoordinate;
import dev.totem.villagers.worker.WorkZone;
import dev.totem.villagers.worker.WorkerAssignment;
import dev.totem.villagers.worker.WorkerAssignmentSavedData;
import dev.totem.villagers.worldgen.GeneratedVillageSavedData;
import dev.totem.villagers.worldgen.GeneratedVillageState;
import dev.totem.villagers.work.WorkOrderDefinitions;
import dev.totem.villagers.world.LumberjackWorldWorkAction;
import dev.totem.villagers.world.NaturalWorkTrees;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import java.util.List;
import java.util.Set;
import java.util.Optional;

public final class WildResourceGameTest {
    @GameTest(environment = "totem:wild_resource_load", structure = "totem:river_households", maxTicks = 650)
    @SuppressWarnings("unchecked")
    public void twentyWorkersShareDiscoveryBudget(GameTestHelper h) {
        h.setTime(3000);
        var level = h.getLevel();
        var type = (EntityType<Villager>)BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:villager"));
        var workers = new java.util.ArrayList<Villager>();
        var center = h.absolutePos(new BlockPos(5, 24, 5));
        var bed = center.west(2);
        level.setBlock(bed, BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")).defaultBlockState(), 2);
        for (var pos : BlockPos.betweenClosed(center.offset(-2,-1,-2), center.offset(8,-1,8)))
            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
        for (int i = 0; i < 20; i++) {
            var worker = h.spawnWithNoFreeWill(type, new BlockPos(5,24,5));
            worker.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
            workers.add(worker);
        }
        for (int x = 2; x < 9; x += 2) for (int z = 0; z < 9; z += 2) {
            var base = center.offset(x,0,z);
            level.setBlock(base, Blocks.OAK_LOG.defaultBlockState(), 2);
            level.setBlock(base.above(), Blocks.OAK_LOG.defaultBlockState(), 2);
            level.setBlock(base.above(2), Blocks.OAK_LEAVES.defaultBlockState(), 2);
            NaturalWorkTrees.record(level.getChunkAt(base), Set.of(base,base.above()), Set.of(base.above(2)));
        }
        var order = WorkOrderDefinitions.catalog().require("totem:lumberjack_oak_logs");
        var queue = WildResourceSearch.get(level);
        long[] previous = {queue.nextPathTick()};
        int[] attempts = {0}, ticks = {0};
        var matched = new java.util.HashSet<java.util.UUID>();
        h.onEachTick(() -> {
            for (var worker : workers) {
                if (!matched.contains(worker.getUUID()) && queue.request(level, worker, List.of(order)) != null)
                    matched.add(worker.getUUID());
            }
            queue.tick(level);
            long next = queue.nextPathTick();
            if (next != previous[0]) {
                h.assertTrue(next - previous[0] >= 5, "Pathfinding ran twice in a five-tick window");
                previous[0] = next;
                attempts[0]++;
            }
            if (++ticks[0] == 500) {
                h.assertTrue(attempts[0] >= 2 && attempts[0] <= 100, "Expected multiple budgeted probes for 20 workers: " + attempts[0]);
                h.assertTrue(matched.size() >= 2, "Discovery did not serve multiple workers");
                System.out.println("Wild resource discovery: workers=20 ticks=500 probes=" + attempts[0] + " matched=" + matched.size());
                h.succeed();
            }
        });
    }

    @GameTest(environment = "totem:wild_resources", structure = "totem:river_households", maxTicks = 300)
    @SuppressWarnings("unchecked")
    public void naturalWorkersShareOneTreeAndReplant(GameTestHelper h) {
        h.setTime(3000);
        var level = h.getLevel();
        var type = (EntityType<Villager>)BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:villager"));
        var a = h.spawnWithNoFreeWill(type, new BlockPos(5, 16, 5));
        var b = h.spawnWithNoFreeWill(type, new BlockPos(5, 16, 6));
        var base = a.blockPosition().east();
        var chunk = level.getChunkAt(base);
        var wood = Blocks.MANGROVE_LOG.defaultBlockState();
        var leaf = base.above(3);
        // An elevated trunk forces the propagule to be planted below the old log.
        level.setBlockAndUpdate(base.below(2), Blocks.MUD.defaultBlockState());
        for (var p : List.of(base, base.above(), base.above(2))) level.setBlockAndUpdate(p, wood);
        level.setBlockAndUpdate(leaf, Blocks.MANGROVE_LEAVES.defaultBlockState());
        NaturalWorkTrees.record(chunk, Set.of(base, base.above(), base.above(2)), Set.of(leaf));
        var order = WorkOrderDefinitions.catalog().require("totem:lumberjack_mangrove_logs");
        var queue = WildResourceSearch.get(level);
        for (var worker : List.of(a, b)) {
            var bed = worker.blockPosition().west(2);
            level.setBlock(bed, BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")).defaultBlockState(), 2);
            worker.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
        }
        queue.request(level, a, List.of(order));
        var stock = VillagerWorkInventorySavedData.forServer(level.getServer()).inventory(a.getUUID());
        stock.insertExact(new ItemStack(Items.IRON_AXE));
        stock.insertExact(new ItemStack(Items.MANGROVE_PROPAGULE));
        var match = new WildResourceSearch.Match[1];
        h.startSequence().thenWaitUntil(() -> {
            queue.tick(level);
            match[0] = queue.request(level, a, List.of(order));
            h.assertTrue(match[0] != null, "First worker must find the indexed mangrove");
        }).thenExecute(() -> {
            h.assertTrue(match[0].pos().equals(base), "First worker selected the wrong tree: " + match[0].pos());
            queue.request(level, b, List.of(order));
            h.assertTrue(!queue.reserve(level, b, base), "Second worker must not take the claimed tree");
            long now = level.getGameTime();
            queue.deferTree(b, base, now);
            h.assertTrue(queue.unavailableTree(b, base, now + 100) && !queue.unavailableTree(b, base, now + 200)
                    && !queue.unavailableTree(a, base, now), "A failed attempt must only defer that worker's next retry");
            h.assertTrue(new LumberjackWorldWorkAction().completeWild(level, a, NaturalWorkTrees.at(level,base), order, stock),
                    "Adjacent worker must harvest and replant");
            h.assertTrue(stock.countMatchingItem(new ItemStack(Items.MANGROVE_LOG)) == 3, "Must receive the three real logs");
            h.assertTrue(NaturalWorkTrees.at(level,base) == null, "Harvest must invalidate the tree");
            var site = base.below();
            h.assertTrue(VillagerWorkMemory.plantings(a).equals(List.of(GlobalPos.of(level.dimension(), site)))
                    && VillagerWorkMemory.plantings(b).isEmpty(), "Only the planter should remember the actual propagule site");
            h.assertTrue(NaturalWorkTrees.isPlanted(chunk,site) && level.getBlockState(site).is(Blocks.MANGROVE_PROPAGULE),
                    "Replant must retain provenance");
            level.setBlockAndUpdate(site, wood);
            h.assertTrue(!NaturalWorkTrees.isPlanted(chunk,site) && NaturalWorkTrees.at(level,site) == null
                    && !WildResourceSearch.valid(level, a, site, order, stock),
                    "Replacing the sapling with a player log must not create a work target");
        }).thenSucceed();
    }

    @GameTest(environment = "totem:forester_return", structure = "totem:forester_return", padding = 6, maxTicks = 500)
    public void foresterChoosesNearbyOakThenReturnsToRegrowth(GameTestHelper h) {
        h.setTime(3000);
        var level = h.getLevel();
        var server = level.getServer();
        var mode = WorkBackedTradingSettingsSavedData.forServer(server);
        var previous = mode.settings().mode();
        mode.setMode(WorkBackedTradingMode.ENFORCED);
        // Keep feature placements inside one chunk, as required by the tree provenance index.
        var anchor = h.absolutePos(new BlockPos(10, 5, 10));
        var base = anchor.offset(inset(anchor.getX()), 0, inset(anchor.getZ()));
        var stand = base.west(2);
        var distant = base.east(10);
        var other = stand.west();
        var bed = stand.north(4);
        for (var p : BlockPos.betweenClosed(base.offset(-6,-1,-6), base.offset(12,-1,5)))
            level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
        var worker = BuilderSettlementGameTest.resident(h, "totem:lumberjack", stand, bed, false);
        worker.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var stock = VillagerWorkInventorySavedData.forServer(server).inventory(worker.getUUID());
        stock.insertExact(new ItemStack(Items.IRON_AXE));
        stock.insertExact(new ItemStack(Items.OAK_SAPLING, 4));
        stock.insertExact(new ItemStack(Items.BREAD, 4));
        var jobs = WorkerAssignmentSavedData.forServer(server);
        var villages = GeneratedVillageSavedData.forServer(server);
        var dimension = level.dimension().identifier().toString();
        var zone = jobs.createZone("totem:lumberjack", new WorkZone(worker.getUUID(), dimension,
                at(distant), at(distant.above(7))));
        String id = "test-forest-" + worker.getUUID();
        villages.discover(new GeneratedVillageState(id, dimension, at(stand.offset(-5,-2,-6)), at(distant.offset(2,9,6)),
                true, Optional.of(zone.id()), Optional.empty()));
        Runnable cleanup = () -> {
            villages.remove(id);
            jobs.removeAssignment(worker.getUUID());
            jobs.removeZone(zone.id());
            worker.discard();
            mode.setMode(previous);
        };
        h.runBeforeTestEnd(cleanup);
        jobs.putAssignment(new WorkerAssignment(worker.getUUID(), "totem:lumberjack", Optional.of(zone.id()), Optional.empty()));
        h.assertTrue(!WildResourceSearch.permitted(level, worker, zone), "A manual assignment must stay inside its boundary");
        jobs.putAssignment(new WorkerAssignment(worker.getUUID(), "totem:lumberjack", Optional.of(zone.id()), Optional.empty(),
                true, Optional.of(GlobalPos.of(level.dimension(), bed))));
        oak(level, distant);
        oak(level, base);
        oak(level, other);
        level.setBlock(other.west(), Blocks.CHEST.defaultBlockState(), 2);
        h.assertTrue(!WildResourceSearch.valid(level, worker, other, WorkOrderDefinitions.catalog().require("totem:lumberjack_oak_logs"), stock),
                "A chest against the closer tree must disqualify it before dispatch");
        h.assertTrue(VillagerWorldWorkRuntime.canKeepSupplying(level, worker, zone), "Assigned plot must be viable");
        var site = GlobalPos.of(level.dimension(), base);
        int[] first = {0};
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(level.getBlockState(base).is(Blocks.OAK_SAPLING), "Expected nearby harvest before the distant plot");
        }).thenExecute(() -> {
            first[0] = stock.countMatchingItem(new ItemStack(Items.OAK_LOG));
            h.assertTrue(first[0] == 4 && VillagerWorkMemory.plantings(worker).equals(List.of(site)), "Missing first planting");
            h.assertTrue(NaturalWorkTrees.at(level, base) == null, "An immature planting cannot be harvested");
            var sapling = (net.minecraft.world.level.block.SaplingBlock) Blocks.OAK_SAPLING;
            var random = net.minecraft.util.RandomSource.create(10);
            for (int i = 0; i < 4 && level.getBlockState(base).is(sapling); i++)
                sapling.advanceTree(level, base, level.getBlockState(base), random);
            var grown = NaturalWorkTrees.at(level, base);
            h.assertTrue(grown != null && grown.plantedAt().filter(base::equals).isPresent(), "Missing regrowth origin");
            // A four-block oak can grow leaves around this stationary villager's head.
            // Give both trees a clear sightline so only their scores decide this test.
            for (var pos : List.of(stand.above(), base.west().above())) {
                if (level.getBlockState(pos).is(Blocks.OAK_LEAVES)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            h.assertTrue(dev.totem.villagers.world.WorldWorkNavigation.atWildTarget(level, worker, base)
                    && dev.totem.villagers.world.WorldWorkNavigation.atWildTarget(level, worker, other),
                    "Both tree trunks must be in reach");
            level.setBlock(other.west(), Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(WildResourceSearch.valid(level, worker, other, WorkOrderDefinitions.catalog().require("totem:lumberjack_oak_logs"), stock),
                    "Closer competing tree must be eligible after removing the chest");
        }).thenWaitUntil(() -> {
            h.assertTrue(stock.countMatchingItem(new ItemStack(Items.OAK_LOG)) > first[0]
                    && level.getBlockState(base).is(Blocks.OAK_SAPLING), "Worker did not return to its mature planting");
        }).thenExecute(() -> {
            h.assertTrue(level.getBlockState(other).is(Blocks.OAK_LOG) && level.getBlockState(distant).is(Blocks.OAK_LOG),
                    "Worker ignored the remembered site");
            h.assertTrue(VillagerWorkMemory.plantings(worker).equals(List.of(site)), "Duplicate planting memory");
            cleanup.run();
        }).thenSucceed();
    }

    private static int inset(int coordinate) {
        int offset = Math.floorMod(coordinate, 16);
        return Math.clamp(offset, 3, 12) - offset;
    }

    private static BlockCoordinate at(BlockPos pos) {
        return new BlockCoordinate(pos.getX(), pos.getY(), pos.getZ());
    }

    private static void oak(net.minecraft.server.level.ServerLevel level, BlockPos base) {
        var trunk = Set.of(base, base.above(), base.above(2), base.above(3));
        for (var p : trunk) level.setBlock(p, Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(base.above(4), Blocks.OAK_LEAVES.defaultBlockState(), 2);
        NaturalWorkTrees.record(level.getChunkAt(base), trunk, Set.of(base.above(4)));
    }
}
