package dev.totem.villagers.mixin;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import dev.totem.villagers.runtime.VillagerWorkBehavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VillagerGoalPackages.class)
abstract class VillagerWorkBehaviorMixin {
    @Inject(method = "getWorkPackage", at = @At("RETURN"), cancellable = true)
    private static void addWork(CallbackInfoReturnable<ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>>> result) {
        result.setReturnValue(VillagerWorkBehavior.append(result.getReturnValue(), Activity.WORK));
    }

    // Without a JOB_SITE vanilla uses IDLE even during work hours. Keep the vanilla activity requirements intact.
    @Inject(method = "getIdlePackage", at = @At("RETURN"), cancellable = true)
    private static void addStationlessWork(CallbackInfoReturnable<ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>>> result) {
        result.setReturnValue(VillagerWorkBehavior.append(result.getReturnValue(), Activity.IDLE));
    }
}
