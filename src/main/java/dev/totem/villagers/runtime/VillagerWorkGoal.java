package dev.totem.villagers.runtime;

import dev.totem.villagers.work.VillagerWorkState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.pathfinder.Path;

import java.util.Map;
import java.util.WeakHashMap;

/** Movement for a validated order. The profession still chooses the reachable stance and commits the work. */
final class VillagerWorkGoal {
    private static final Map<Villager, Route> ROUTES = new WeakHashMap<>();

    private record Route(Path path, WalkTarget walk) {}

    private VillagerWorkGoal() {}

    /** Called after the scheduler has checked safety, ownership, target and available supplies. */
    static boolean needsPath(ServerLevel level, Villager worker, VillagerWorkState next, boolean arrived) {
        if (next.activeWork().isEmpty()) {
            release(worker);
            return false;
        }
        var navigation = worker.getNavigation();
        var brain = worker.getBrain();
        if (arrived) {
            // Do not let an idle stroll pull a worker away during a multi-tick action.
            release(worker);
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            navigation.stop();
            return false;
        }
        if (!VillagerRuntimeBudget.dueForNavigationRetry(level, worker)) return false;
        var route = ROUTES.get(worker);
        if (route != null && route.path() == navigation.getPath() && !navigation.isDone()
                && brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == route.walk()) {
            publish(worker, route);
            return false;
        }
        // A vanilla stroll or a trip back to the workstation can otherwise starve a field order indefinitely.
        release(worker);
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        navigation.stop();
        return true;
    }

    static void track(Villager worker) {
        var navigation = worker.getNavigation();
        var path = navigation.getPath();
        if (navigation.isDone() || path == null || path.getEndNode() == null) return;
        var route = new Route(path, new WalkTarget(path.getEndNode().asBlockPos(), .5F, 0));
        ROUTES.put(worker, route);
        publish(worker, route);
    }

    private static void publish(Villager worker, Route route) {
        var brain = worker.getBrain();
        int lifetime = VillagerRuntimeBudget.NAVIGATION_RETRY_INTERVAL_TICKS + 5;
        // The vanilla door behavior reads PATH. Keep it and WALK_TARGET aligned with the actual stance.
        brain.setMemoryWithExpiry(MemoryModuleType.PATH, route.path(), lifetime);
        brain.setMemoryWithExpiry(MemoryModuleType.WALK_TARGET, route.walk(), lifetime);
    }

    static void clear() {
        for (var worker : java.util.List.copyOf(ROUTES.keySet())) release(worker);
    }

    static void release(Villager worker) {
        var route = ROUTES.remove(worker);
        if (route == null) return;
        var brain = worker.getBrain();
        if (brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == route.walk())
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        if (brain.getMemory(MemoryModuleType.PATH).orElse(null) == route.path())
            brain.eraseMemory(MemoryModuleType.PATH);
        if (worker.getNavigation().getPath() == route.path()) worker.getNavigation().stop();
    }
}
