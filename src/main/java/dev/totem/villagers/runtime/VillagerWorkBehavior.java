package dev.totem.villagers.runtime;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import dev.totem.villagers.config.WorkBackedTradingMode;
import dev.totem.villagers.config.WorkBackedTradingSettingsSavedData;
import dev.totem.villagers.work.ActiveWork;
import dev.totem.villagers.work.TradeDiagnostic;
import dev.totem.villagers.work.VillagerWorkSavedData;
import dev.totem.villagers.work.WorkSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;

import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/** One behavior instance per task and per Brain. Only the order persists across brain rebuilds. */
public final class VillagerWorkBehavior extends Behavior<Villager> {
    private enum Task {
        HARVEST_AND_REPLANT("minecraft:farmer", WorkSource.WORLD, VillagerFarmerWorkRuntime::step),
        CRAFT(null, WorkSource.WORKSHOP, VillagerWorkshopRuntime::step),
        MINE("totem:miner", WorkSource.WORLD, VillagerWorldWorkRuntime::step),
        CHOP_AND_REPLANT("totem:lumberjack", WorkSource.WORLD, VillagerWorldWorkRuntime::step),
        SHEAR("minecraft:shepherd", WorkSource.WORLD, VillagerShepherdWorkRuntime::step),
        FISH("minecraft:fisherman", WorkSource.WORLD, VillagerFishermanWorkRuntime::step),
        ENCHANT("minecraft:librarian", WorkSource.ENCHANTING, VillagerLibrarianEnchantingRuntime::step);

        final ResourceKey<VillagerProfession> profession;
        final WorkSource source;
        final BiConsumer<ServerLevel, Villager> step;

        Task(String profession, WorkSource source, BiConsumer<ServerLevel, Villager> step) {
            this.profession = profession == null ? null : ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.parse(profession));
            this.source = source;
            this.step = step;
        }

        boolean matches(Villager worker) {
            return profession == null || worker.getVillagerData().profession().is(profession);
        }
    }

    private final Activity activity;
    private final Task task;
    private ActiveWork order;
    private long lastStep = Long.MIN_VALUE;

    private VillagerWorkBehavior(Activity activity, Task task) {
        super(Map.of());
        this.activity = activity;
        this.task = task;
    }

    public static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> append(
            ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> vanilla, Activity activity) {
        var result = ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder().addAll(vanilla);
        // Brain starts behaviors in priority order. Ripe crops precede optional workshop recipes.
        for (Task task : Task.values()) {
            int priority = task == Task.HARVEST_AND_REPLANT ? 1 : task == Task.CRAFT ? 2 : 3;
            result.add(Pair.of(priority, new VillagerWorkBehavior(activity, task)));
        }
        if (activity == Activity.IDLE) result.add(Pair.of(3, PeriodicWorkBehavior.household()));
        result.add(Pair.of(4, PeriodicWorkBehavior.woodcutter(activity)));
        return result.build();
    }

    static boolean enabled(MinecraftServer server) {
        return WorkBackedTradingSettingsSavedData.forServer(server).settings().mode() == WorkBackedTradingMode.ENFORCED;
    }

    static boolean scheduled(ServerLevel level, Villager worker, Activity activity) {
        return worker.isAlive() && !worker.isNoAi() && worker.getBrain().isActive(activity)
                && (activity != Activity.IDLE || !worker.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE))
                && LoadedVillagerCache.workTime(level, worker)
                && enabled(level.getServer());
    }

    static ActiveWork current(ServerLevel level, Villager worker) {
        return VillagerWorkSavedData.forServer(level.getServer()).get(worker.getUUID())
                .flatMap(state -> state.activeWork()).orElse(null);
    }

    /** A persisted order cannot be resumed by a different profession, even after a Brain refresh. */
    public static void careerChanged(ServerLevel level, Villager worker) {
        if (level.getEntity(worker.getUUID()) != worker) return; // Entity construction and NBT restoration.
        var states = VillagerWorkSavedData.forServer(level.getServer());
        states.get(worker.getUUID()).ifPresent(state -> state.activeWork().ifPresent(active -> {
            var reason = new TradeDiagnostic(active.orderId(), active.source(),
                    active.elapsedTicks(), "profession changed");
            states.put(state.withActiveWork(Optional.empty(), Optional.of(reason)));
        }));
        VillagerWorkGoal.release(worker);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager worker) {
        if (!task.matches(worker)) return false;
        var active = current(level, worker);
        if (active != null) return active.source() == task.source && scheduled(level, worker, activity);
        // A workshop needs a native job site. Other actions validate their own target
        // (e.g. an enchanting table), claim a furnace or report a missing station.
        if (activity == Activity.IDLE && task == Task.CRAFT) return false;
        return VillagerRuntimeBudget.dueForIdleScan(level, worker) && scheduled(level, worker, activity);
    }

    @Override
    protected void start(ServerLevel level, Villager worker, long time) {
        order = current(level, worker);
        if (order == null) advance(level, worker, time);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Villager worker, long time) {
        return order != null && order == current(level, worker) && task.matches(worker)
                && scheduled(level, worker, activity);
    }

    @Override
    protected void tick(ServerLevel level, Villager worker, long time) {
        // Vanilla can start and tick a behavior in the same pass.
        if (lastStep != time) advance(level, worker, time);
    }

    private void advance(ServerLevel level, Villager worker, long time) {
        lastStep = time;
        var before = worker.getNavigation().getPath();
        task.step.accept(level, worker);
        order = current(level, worker);
        // Seeking a supplier or a remembered flock can start a walk before there is an order.
        if (order == null) LoadedVillagerCache.recordWorkPath(worker, before);
    }

    @Override
    protected boolean timedOut(long time) {
        // Work duration, travel and target validity belong to the server scheduler.
        return false;
    }

    @Override
    protected void stop(ServerLevel level, Villager worker, long time) {
        if (order != null && current(level, worker) == order) VillagerWorkGoal.release(worker);
        order = null;
    }

    @Override
    public String debugString() {
        return "totem:" + task.name().toLowerCase(java.util.Locale.ROOT);
    }
}
