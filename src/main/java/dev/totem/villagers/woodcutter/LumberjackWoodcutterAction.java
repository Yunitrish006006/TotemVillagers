package dev.totem.villagers.woodcutter;

import dev.totem.villagers.content.TotemVillagerBlocks;
import dev.totem.villagers.inventory.VillagerWorkInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;


/**
 * Server-side processing at a physical Woodcutter for a Lumberjack's personal
 * inventory. It re-resolves the woodcutting recipe immediately before the
 * atomic material exchange so a data-pack reload can never leave a stale
 * conversion active.
 */
public final class LumberjackWoodcutterAction {
    private static final double WORK_REACH_SQUARED = 16.0D;

    public boolean complete(ServerLevel level, Villager lumberjack, BlockPos station,
                            WoodcutterRecipes.Match selected, VillagerWorkInventory inventory) {
        if (!level.isLoaded(station)
                || !level.getBlockState(station).is(TotemVillagerBlocks.WOODCUTTER)
                || lumberjack.distanceToSqr(Vec3.atCenterOf(station)) > WORK_REACH_SQUARED) {
            return false;
        }
        ItemStack input = selected.input();
        var live = WoodcutterRecipes.matching(level, input).stream()
                .filter(selected::sameConversion).findFirst().orElse(null);
        if (live == null || !inventory.exchangeExactMatching(input, live.output())) {
            return false;
        }
        dev.totem.villagers.trade.GatheredMaterialTrades.recordProducts(lumberjack, java.util.List.of(live.output()));
        lumberjack.playWorkSound();
        level.playSound(null, station, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }
}
