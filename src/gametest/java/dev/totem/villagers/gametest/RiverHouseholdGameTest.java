package dev.totem.villagers.gametest;

import dev.totem.villagers.config.WorkBackedTradingMode;
import dev.totem.villagers.config.WorkBackedTradingSettingsSavedData;
import dev.totem.villagers.inventory.VillagerWorkInventorySavedData;
import dev.totem.villagers.needs.VillagerNutrition;
import dev.totem.villagers.world.NaturalOakTimber;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.HashSet;
import java.util.List;

/** Two-household settlement scenarios driven by server ticks, vanilla brains, growth and real inventories. */
public final class RiverHouseholdGameTest {
    @GameTest(environment = "totem:river_households", structure = "totem:river_households", maxTicks = 96020, padding = 20)
    public void twoResidentsFishAgainAfterLosingTheirFirstRod(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(1, 4, 1));
        var residents = settle(h, origin, true);
        var settings = WorkBackedTradingSettingsSavedData.forServer(level.getServer());
        var previous = settings.settings().mode();
        settings.setMode(WorkBackedTradingMode.ENFORCED);
        var cleaned = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable cleanup = () -> {
            if (!cleaned.compareAndSet(false, true)) return;
            settings.setMode(previous);
            residents.forEach(Villager::discard);
        };
        h.runBeforeTestEnd(cleanup);
        var inventories = VillagerWorkInventorySavedData.forServer(level.getServer());
        boolean[] lostRod = {false};
        long[] lostAt = {-1};
        var stocked = new HashSet<java.util.UUID>();
        var firstRod = new java.util.HashMap<java.util.UUID, Long>();
        var firstWornRod = new java.util.HashMap<java.util.UUID, Long>();
        var peakNutrition = new java.util.HashMap<java.util.UUID, Integer>();
        var lastHome = new java.util.HashMap<java.util.UUID, java.util.Optional<net.minecraft.core.GlobalPos>>();
        String[] rodLoss = {"none"};
        // Allow the same bounded interval for initial crafting and for recovery. A late
        // first rod otherwise leaves less than one full day/night cycle to recover.
        h.runAfterDelay(48000, () -> {
            if (!lostRod[0]) {
                cleanup.run();
                h.fail("Neither household crafted the first rod within 48000 ticks");
            }
        });
        h.succeedWhen(() -> {
            for (var resident : residents) {
                var inventory = inventories.inventory(resident.getUUID());
                var snapshot = inventory.snapshot();
                var id = resident.getUUID();
                var home = resident.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME);
                var previousHome = lastHome.put(id, home);
                if (previousHome != null && !previousHome.equals(home)) {
                    com.mojang.logging.LogUtils.getLogger().info("River household HOME changed tick={} id={} pos={} previous={} current={} beds={}",
                            h.getTick(), id, resident.blockPosition().subtract(origin), previousHome, home,
                            List.of(2, 9).stream().map(x -> {
                                var foot = origin.offset(x, 0, 4);
                                return "foot=" + level.getBlockState(foot) + " head=" + level.getBlockState(foot.north())
                                        + " loaded=" + level.isLoaded(foot);
                            }).toList());
                }
                if (h.getTick() % 4000 == 0) {
                    com.mojang.logging.LogUtils.getLogger().info("River household progress tick={} id={} pos={} sleeping={} home={} stock={} work={} walk={}",
                            h.getTick(), id, resident.blockPosition().subtract(origin), resident.isSleeping(), home,
                            snapshot.stream().filter(s -> !s.isEmpty()).toList(),
                            dev.totem.villagers.work.VillagerWorkSavedData.forServer(level.getServer()).get(id),
                            resident.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET));
                }
                if (snapshot.stream().anyMatch(s -> s.is(Items.FISHING_ROD))) firstRod.putIfAbsent(id, h.getTick());
                if (snapshot.stream().anyMatch(s -> s.is(Items.FISHING_ROD) && s.getDamageValue() > 0)) firstWornRod.putIfAbsent(id, h.getTick());
                int nutrition = snapshot.stream().mapToInt(s -> s.getCount() * VillagerNutrition.nutrition(s)).sum();
                peakNutrition.merge(id, nutrition, Math::max);
                if (!lostRod[0]) {
                    var removed = inventory.takeFirstMatchingItem("minecraft:fishing_rod", 1);
                    if (removed.isPresent()) {
                        lostRod[0] = true;
                        lostAt[0] = h.getTick();
                        rodLoss[0] = "id=" + id + " tick=" + h.getTick() + " damage=" + removed.get().getDamageValue();
                        h.runAfterDelay(48000, () -> {
                            cleanup.run();
                            h.fail("Households did not recover within 48000 ticks after rod loss: " + rodLoss[0]
                                    + " stocked=" + stocked);
                        });
                    }
                }
            }
            h.assertTrue(lostRod[0], "Neither household crafted the first rod");
            for (var resident : residents) {
                var inventory = inventories.inventory(resident.getUUID());
                if (resident.isAlive() && VillagerNutrition.foodLevel(resident) > 8
                        && inventory.snapshot().stream().anyMatch(s -> s.is(Items.FISHING_ROD) && s.getDamageValue() > 0)
                        && inventory.snapshot().stream().mapToInt(s -> s.getCount() * VillagerNutrition.nutrition(s)).sum() >= 20) stocked.add(resident.getUUID());
            }
            for (var resident : residents) {
                var inventory = inventories.inventory(resident.getUUID());
                h.assertTrue(resident.isAlive() && VillagerNutrition.foodLevel(resident) > 8 && stocked.contains(resident.getUUID()),
                        lostAt[0] < 0 || h.getTick() < lostAt[0] + 47990 ? "Waiting for both households" : "Unrecovered household at " + resident.blockPosition().subtract(origin)
                                + " health=" + resident.getHealth() + " hunger=" + VillagerNutrition.foodLevel(resident)
                                + " status=" + dev.totem.villagers.runtime.VillagerHeadStatus.current(resident)
                                + " stock=" + inventory.snapshot().stream().filter(s -> !s.isEmpty()).toList()
                                + " rodLoss=" + rodLoss[0] + " residents=" + residents.stream().map(v -> {
                                    var snapshot = inventories.inventory(v.getUUID()).snapshot();
                                    var home = v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME);
                                    long water = BlockPos.betweenClosedStream(origin.offset(-1, -1, 6), origin.offset(13, 0, 8))
                                            .filter(level::isLoaded).filter(pos -> level.getBlockState(pos).is(Blocks.WATER)).count();
                                    return "{id=" + v.getUUID() + " pos=" + v.blockPosition().subtract(origin)
                                            + " home=" + home + " fixtureWater=" + water
                                            + " walk=" + v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET)
                                            + " work=" + dev.totem.villagers.work.VillagerWorkSavedData.forServer(level.getServer()).get(v.getUUID())
                                            + " rodDamage=" + snapshot.stream().filter(s -> s.is(Items.FISHING_ROD)).map(ItemStack::getDamageValue).toList()
                                            + " firstRod=" + firstRod.get(v.getUUID()) + " firstWorn=" + firstWornRod.get(v.getUUID())
                                            + " peakNutrition=" + peakNutrition.get(v.getUUID()) + " stocked=" + stocked.contains(v.getUUID()) + "}";
                                }).toList());
            }
            cleanup.run();
        });
    }

    @GameTest(environment = "totem:inland_households", structure = "totem:river_households", maxTicks = 160000, padding = 20)
    public void twoHouseholdsBakeBreadFromNaturallyGrownWheat(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(1, 4, 1));
        var residents = settle(h, origin, false);
        var inventories = VillagerWorkInventorySavedData.forServer(level.getServer());
        for (var v : residents) {
            h.assertTrue(inventories.inventory(v.getUUID()).insertExact(new ItemStack(Items.WHEAT_SEEDS)),
                    "Could not provide the household's starting seed");
        }
        var witness = h.makeMockServerPlayerInLevel();
        var observation = origin.offset(0, 0, -1);
        witness.snapTo(observation.getX() + .5, observation.getY() + 1.5, observation.getZ() + .5);
        var settings = WorkBackedTradingSettingsSavedData.forServer(level.getServer());
        var previous = settings.settings().mode();
        settings.setMode(WorkBackedTradingMode.ENFORCED);
        var cleaned = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable cleanup = () -> {
            if (!cleaned.compareAndSet(false, true)) return;
            settings.setMode(previous);
            residents.forEach(Villager::discard);
            level.getServer().getPlayerList().remove(witness);
        };
        h.runBeforeTestEnd(cleanup);
        var firstBake = new java.util.LinkedHashMap<java.util.UUID, Long>();
        var firstPlant = new java.util.LinkedHashMap<java.util.UUID, Long>();
        var firstHarvest = new java.util.LinkedHashMap<java.util.UUID, Long>();
        var parcels = dev.totem.villagers.worker.ProductionParcel.get(level.getServer());
        var previousWheat = new java.util.HashMap<java.util.UUID, Integer>();
        var previousHunger = new java.util.HashMap<java.util.UUID, Integer>();
        var deadline = new java.util.concurrent.atomic.AtomicReference<String>();
        h.succeedWhen(() -> {
            if (deadline.get() != null) h.fail(deadline.get());
            for (var v : residents) {
                var stock = inventories.inventory(v.getUUID());
                var id = v.getUUID();
                int wheat = stock.countMatchingItem(new ItemStack(Items.WHEAT));
                int hunger = VillagerNutrition.foodLevel(v);
                if (!firstPlant.containsKey(id) && parcels.claim(id).filter(c -> c.role().equals("starter")).isPresent())
                    firstPlant.put(id, h.getTick());
                if (wheat > 0) firstHarvest.putIfAbsent(id, h.getTick());
                boolean usedWheat = previousWheat.getOrDefault(id, wheat) - wheat == 3;
                if (usedWheat && (stock.countMatchingItem(new ItemStack(Items.BREAD)) > 0
                        || hunger > previousHunger.getOrDefault(id, hunger))) firstBake.putIfAbsent(id, h.getTick());
                previousWheat.put(id, wheat);
                previousHunger.put(id, hunger);
            }
            if (firstBake.size() == residents.size() && residents.stream().allMatch(Villager::isAlive)) {
                com.mojang.logging.LogUtils.getLogger().info("Household first planting {}, first wheat {}, first bread ticks {}", firstPlant, firstHarvest, firstBake);
                cleanup.run();
                return;
            }
            if (h.getTick() >= 160000 || residents.stream().anyMatch(v -> !v.isAlive())) {
                var evidence = residents.stream().map(v -> {
                    var id = v.getUUID();
                    var claim = dev.totem.villagers.worker.ProductionParcel.get(level.getServer()).claim(id);
                    return "house=" + id + " firstPlant=" + firstPlant.get(id) + " firstHarvest=" + firstHarvest.get(id) + " firstBake=" + firstBake.get(id) + " alive=" + v.isAlive()
                            + " pos=" + v.blockPosition().subtract(origin) + " food=" + VillagerNutrition.foodLevel(v)
                            + " home=" + v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME)
                            + " field=" + claim.map(c -> c.cells().stream().map(pos -> level.getBlockState(pos.above())).toList())
                            + " stock=" + inventories.inventory(id).snapshot().stream().filter(stack -> !stack.isEmpty()).toList();
                }).toList();
                deadline.set("Household baking deadline: " + evidence);
                com.mojang.logging.LogUtils.getLogger().info("{}", deadline.get());
                cleanup.run();
                h.fail(deadline.get());
            }
            h.fail("Waiting for both households");
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Villager> settle(GameTestHelper h, BlockPos origin, boolean river) {
        var level = h.getLevel();
        for (int x = -1; x <= 13; x++) for (int z = -1; z <= 9; z++) {
            var floor = origin.offset(x, -1, z);
            level.setBlock(floor.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(floor, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            if (x == -1 || x == 13 || z == -1 || z == 9) level.setBlockAndUpdate(floor.above(), Blocks.OAK_FENCE.defaultBlockState());
            else if (river && (z == 7 || z == 8)) level.setBlock(floor, Blocks.WATER.defaultBlockState(), 2);
            else if (river && z == 6) level.setBlock(floor, Blocks.GRAVEL.defaultBlockState(), 2);
            else if (z <= 2 || river && (z == 3 || (x + z) % 2 == 0)) level.setBlock(floor.above(), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        }
        var bed = BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")).defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        for (int x : List.of(2, 9)) {
            if (!river) {
                var irrigation = origin.offset(x, -1, 6);
                level.setBlock(irrigation, Blocks.WATER.defaultBlockState(), 2);
                level.setBlock(irrigation.above(), Blocks.OAK_SLAB.defaultBlockState(), 2);
            }
            var foot = origin.offset(x, 0, 4);
            level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), 2);
            level.setBlock(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD), 2);
            var trunk = origin.offset(x + 1, 0, 2);
            var placed = new HashSet<BlockPos>();
            for (int y = 0; y < 5; y++) {
                level.setBlock(trunk.above(y), Blocks.OAK_LOG.defaultBlockState(), 2);
                placed.add(trunk.above(y));
            }
            level.setBlock(trunk.above(5), Blocks.OAK_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1), 2);
            NaturalOakTimber.record(level.getChunkAt(trunk), trunk, placed, java.util.Set.of(trunk.above(5)));
        }
        var type = (EntityType<Villager>)BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:villager"));
        return List.of(h.spawn(type, new BlockPos(3, 4, 6)), h.spawn(type, new BlockPos(10, 4, 6)));
    }
}
