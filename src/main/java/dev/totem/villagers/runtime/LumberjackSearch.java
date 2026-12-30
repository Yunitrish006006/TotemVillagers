package dev.totem.villagers.runtime;

import dev.totem.villagers.inventory.VillagerWorkInventory;
import dev.totem.villagers.runtime.WildResourceSearch.Match;
import dev.totem.villagers.work.WorkOrder;
import dev.totem.villagers.world.NaturalWorkTrees;
import dev.totem.villagers.world.WorldWorkNavigation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.pathfinder.Path;

import java.util.*;

/** A bounded choice between the current plot and nearby mature, indexed trees. */
final class LumberjackSearch {
    private static final int PLANTING_BONUS = 4;
    private static final int STOCK_BONUS = 3;
    private static final int PATH_SAMPLE = 3;
    private record Candidate(Match match, boolean plot, double estimate) {}
    record Choice(Match match, BlockPos from, Path path, double cost) {}

    private final BlockPos home;
    private final BlockPos start;
    private final BlockPos plotBase;
    private final Set<BlockPos> planted = new HashSet<>();
    private final Map<String, WorkOrder> orders = new HashMap<>();
    private final Map<String, Double> shortage = new HashMap<>();
    private final List<ChunkPos> chunks;
    private final PriorityQueue<Candidate> candidates = new PriorityQueue<>(Comparator
            .comparingDouble(Candidate::estimate).thenComparingLong(c -> c.match.pos().asLong()));
    private int chunk, reachable;
    private Choice best;
    private boolean finished;

    LumberjackSearch(Villager worker, BlockPos home, List<WorkOrder> requested, VillagerWorkInventory stock, Match plot) {
        this.home = home;
        start = worker.blockPosition();
        for (var site : VillagerWorkMemory.plantings(worker)) {
            if (site.dimension().equals(worker.level().dimension())) planted.add(site.pos());
        }
        for (var order : requested) {
            var item = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(order.output().itemId()));
            int held = VillageProductionStockPolicy.countItem(stock, item);
            // Only orders below their physical stock cap enter the search.
            shortage.put(order.id(), STOCK_BONUS * (1.0 - (double) held / order.stockCap()));
            orders.putIfAbsent(order.output().itemId(), order);
        }
        plotBase = plot == null ? null : plot.pos();
        if (plot != null) add(plot, true, plot.pos());
        var center = new ChunkPos(home.getX() >> 4, home.getZ() >> 4);
        chunks = ChunkPos.rangeClosed(center, WildResourceSearch.RADIUS / 16)
                .sorted(Comparator.comparingDouble(this::nearest)).toList();
    }

    private double nearest(ChunkPos c) {
        int dx = Math.max(0, Math.max(c.getMinBlockX() - start.getX(), start.getX() - c.getMaxBlockX()));
        int dz = Math.max(0, Math.max(c.getMinBlockZ() - start.getZ(), start.getZ() - c.getMaxBlockZ()));
        return Math.hypot(dx, dz);
    }

    private void add(Match match, boolean plot, BlockPos origin) {
        double distance = Math.sqrt(start.distSqr(match.pos()));
        // A remembered planting can justify a short detour, never an unbounded trip.
        double bonus = (planted.contains(origin) ? PLANTING_BONUS : 0) + shortage.getOrDefault(match.order().id(), 0.0);
        candidates.add(new Candidate(match, plot, distance - bonus));
    }

    /** One loaded chunk index (at most 24 trees), eight validations and one path probe per queue turn. */
    void step(ServerLevel level, Villager worker, VillagerWorkInventory stock, WildResourceSearch queue) {
        if (chunk < chunks.size()) {
            var at = chunks.get(chunk++);
            var loaded = level.getChunkSource().getChunkNow(at.x(), at.z());
            if (loaded != null) for (var tree : NaturalWorkTrees.trees(loaded)) {
                var pos = tree.base();
                if (pos.equals(plotBase) || pos.distSqr(home) > WildResourceSearch.RADIUS * WildResourceSearch.RADIUS) continue;
                var order = orders.get(BuiltInRegistries.ITEM.getKey(tree.log().asItem()).toString());
                if (order != null) add(new Match(pos, order), false, tree.plantedAt().orElse(pos));
            }
        }
        for (int i = 0; i < 8; i++) {
            // A yet-unvisited chunk can reduce the distance estimate by at most the two bonuses.
            double unseen = chunk == chunks.size() ? Double.POSITIVE_INFINITY : nearest(chunks.get(chunk)) - STOCK_BONUS - (planted.isEmpty() ? 0 : PLANTING_BONUS);
            if (best != null && best.cost <= unseen && (candidates.isEmpty() || best.cost <= candidates.peek().estimate)) {
                finished = true;
                return;
            }
            if (candidates.isEmpty() || candidates.peek().estimate > unseen) {
                finished = chunk == chunks.size();
                return;
            }
            var candidate = candidates.remove();
            var match = candidate.match;
            var pos = match.pos();
            if (!level.isLoaded(pos) || queue.unavailableTree(worker, pos, level.getGameTime())) continue;
            if (!candidate.plot && !WildResourceSearch.valid(level, worker, pos, match.order(), stock)) continue;
            // Even an adjacent target needs a line-of-sight probe. Use the shared five-tick budget.
            if (!queue.allowPath(level.getGameTime())) {
                candidates.add(candidate);
                return;
            }
            boolean there = candidate.plot ? WorldWorkNavigation.isWithinReach(worker, pos)
                    : WorldWorkNavigation.atWildTarget(level, worker, pos);
            Path path = null;
            if (!there) {
                path = WorldWorkNavigation.pathToReach(level, worker, pos, !candidate.plot).orElse(null);
                if (path == null) return;
            }
            double cost = candidate.estimate + (there ? 0 : path.getNodeCount());
            if (best == null || cost < best.cost) best = new Choice(match, worker.blockPosition(), path, cost);
            // Candidates and unseen chunks have no lower estimate. An in-reach tree needs no detour.
            if (there || ++reachable >= PATH_SAMPLE) finished = true;
            return;
        }
    }

    boolean finished() { return finished; }
    Choice choice() { return best; }
}
