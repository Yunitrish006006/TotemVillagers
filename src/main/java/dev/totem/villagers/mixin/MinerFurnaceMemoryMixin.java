package dev.totem.villagers.mixin;

import dev.totem.villagers.worker.TotemVillagerProfessions;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.ValidateNearbyPoi;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(ValidateNearbyPoi.class)
abstract class MinerFurnaceMemoryMixin {
    // Ordinary furnaces have no vanilla POI. MinerFurnaceWorkstation validates ownership and access at work.
    @Inject(method = "create", at = @At("RETURN"), cancellable = true)
    private static void keepMinerFurnace(Predicate<Holder<PoiType>> predicate, MemoryModuleType<GlobalPos> key,
            CallbackInfoReturnable<BehaviorControl<LivingEntity>> result) {
        if (key != MemoryModuleType.JOB_SITE || !(result.getReturnValue() instanceof OneShot<LivingEntity> vanilla)) return;
        result.setReturnValue(BehaviorBuilder.triggerIf(entity -> {
            if (!(entity instanceof Villager worker) || !TotemVillagerProfessions.MINER_ID.equals(
                    BuiltInRegistries.VILLAGER_PROFESSION.getKey(worker.getVillagerData().profession().value()))) return true;
            var site = worker.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
            var level = worker.level();
            return site == null || !site.dimension().equals(level.dimension()) || !level.isLoaded(site.pos())
                    || !level.getBlockState(site.pos()).is(Blocks.FURNACE);
        }, vanilla));
    }
}
