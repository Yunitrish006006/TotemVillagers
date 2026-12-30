package dev.totem.villagers.runtime;

import dev.totem.villagers.worker.WorkerAssignmentSavedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/** A single validated action per scan for jobs without a persistent work order. */
final class PeriodicWorkBehavior extends Behavior<Villager> {
    private final Activity activity;
    private final int interval;
    private final BiPredicate<ServerLevel, Villager> eligible;
    private final BiConsumer<ServerLevel, Villager> action;

    private PeriodicWorkBehavior(Activity activity, int interval, Map<MemoryModuleType<?>, MemoryStatus> memories,
                                 BiPredicate<ServerLevel, Villager> eligible, BiConsumer<ServerLevel, Villager> action) {
        super(memories);
        this.activity = activity;
        this.interval = interval;
        this.eligible = eligible;
        this.action = action;
    }

    static PeriodicWorkBehavior household() {
        return new PeriodicWorkBehavior(Activity.IDLE, HouseholdSurvivalRuntime.WORK_INTERVAL,
                Map.of(MemoryModuleType.HOME, MemoryStatus.VALUE_PRESENT,
                        MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_ABSENT,
                        MemoryModuleType.POTENTIAL_JOB_SITE, MemoryStatus.VALUE_ABSENT),
                (level, worker) -> VillagerResourceWorkforceRuntime.isEligibleCandidate(worker,
                        WorkerAssignmentSavedData.forServer(level.getServer())), HouseholdSurvivalRuntime::work);
    }

    static PeriodicWorkBehavior woodcutter(Activity activity) {
        return new PeriodicWorkBehavior(activity, VillagerRuntimeBudget.IDLE_SCAN_INTERVAL_TICKS, Map.of(),
                (level, worker) -> LumberjackWoodcutterRuntime.isLumberjack(worker), LumberjackWoodcutterRuntime::step);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager worker) {
        return VillagerRuntimeBudget.due(level.getGameTime(), worker.getUUID(), interval)
                && eligible.test(level, worker) && VillagerWorkBehavior.scheduled(level, worker, activity)
                && VillagerWorkBehavior.current(level, worker) == null;
    }

    @Override
    protected void start(ServerLevel level, Villager worker, long time) {
        var before = worker.getNavigation().getPath();
        action.accept(level, worker);
        if (worker.getNavigation().getPath() != before) VillagerWorkGoal.track(worker);
    }
}
