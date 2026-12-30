package dev.totem.villagers.mixin;

import dev.totem.villagers.worker.TotemVillagerProfessions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.ResetProfession;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResetProfession.class)
abstract class ResetProfessionMixin {
    // Cancelling setVillagerData alone still lets vanilla rebuild the Brain on every stationless tick.
    @Inject(method = "lambda$create$2", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/npc/villager/Villager;getVillagerXp()I"), cancellable = true)
    private static void keepAssignedCareer(ServerLevel level, Villager worker, long time, CallbackInfoReturnable<Boolean> result) {
        if (TotemVillagerProfessions.assignedSpecialist(level, worker)) result.setReturnValue(false);
    }
}
