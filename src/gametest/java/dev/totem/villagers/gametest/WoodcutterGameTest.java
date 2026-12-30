package dev.totem.villagers.gametest;

import dev.totem.villagers.content.TotemVillagerBlocks;
import dev.totem.villagers.inventory.VillagerWorkInventory;
import dev.totem.villagers.inventory.VillagerWorkInventorySavedData;
import dev.totem.villagers.woodcutter.LumberjackWoodcutterAction;
import dev.totem.villagers.woodcutter.WoodcutterMenu;
import dev.totem.villagers.woodcutter.WoodcutterRecipes;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Verifies that the Woodcutter consumes the declared woodcutting inputs independently of crafting. */
public final class WoodcutterGameTest {
    @GameTest(maxTicks = 20)
    public void woodcutterUsesIndependentRecipeAndExactMaterialCount(net.minecraft.gametest.framework.GameTestHelper helper) {
        BlockPos station = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.setBlock(new BlockPos(3, 2, 3), TotemVillagerBlocks.WOODCUTTER);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            player.teleportTo(station.getX() + 0.5D, station.getY() + 0.5D, station.getZ() + 0.5D);
            Inventory inventory = player.getInventory();
            WoodcutterMenu menu = new WoodcutterMenu(41, inventory,
                    ContainerLevelAccess.create(helper.getLevel(), station));
            Slot input = menu.getSlot(WoodcutterMenu.INPUT_SLOT);
            input.set(new ItemStack(Items.OAK_PLANKS, 3));

            int slabIndex = indexOf(helper, WoodcutterRecipes.matching(helper.getLevel(), new ItemStack(Items.OAK_PLANKS, 64)),
                    Items.OAK_SLAB);
            require(helper, slabIndex >= 0, "Woodcutting recipes did not provide oak slabs to the Woodcutter");
            require(helper, menu.clickMenuButton(player, slabIndex), "Woodcutter rejected its live oak-slab recipe selection");
            require(helper, menu.requiredInputCount() == 3, "Woodcutter did not retain the crafting recipe's three-plank cost");
            require(helper, menu.getSlot(WoodcutterMenu.RESULT_SLOT).getItem().is(Items.OAK_SLAB),
                    "Woodcutter result was not the selected live recipe output");

            ItemStack output = menu.getSlot(WoodcutterMenu.RESULT_SLOT).remove(64);
            menu.getSlot(WoodcutterMenu.RESULT_SLOT).onTake(player, output);
            require(helper, output.getCount() == 6, "Woodcutter did not preserve the vanilla oak-slab result count");
            require(helper, input.getItem().isEmpty(), "Woodcutter did not consume exactly three oak planks");
            require(helper, menu.getSlot(WoodcutterMenu.RESULT_SLOT).getItem().isEmpty(),
                    "Woodcutter left a result after its live recipe no longer had materials");
            require(helper, menu.stillValid(player), "Woodcutter menu was not linked to its physical station");
            helper.succeed();
        } finally {
            player.discard();
        }
    }

    @GameTest(maxTicks = 20)
    public void lumberjackUsesPhysicalWoodcutterForAtomicLiveRecipeExchange(net.minecraft.gametest.framework.GameTestHelper helper) {
        BlockPos station = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.setBlock(new BlockPos(3, 2, 3), TotemVillagerBlocks.WOODCUTTER);
        Villager lumberjack = spawnVillager(helper, new BlockPos(1, 2, 3));
        try {
            VillagerWorkInventory inventory = VillagerWorkInventorySavedData.forServer(helper.getLevel().getServer())
                    .inventory(lumberjack.getUUID());
            require(helper, inventory.insertExact(new ItemStack(Items.OAK_LOG)),
                    "Could not seed the Lumberjack's personal material inventory");
            WoodcutterRecipes.Match planks = WoodcutterRecipes.matching(helper.getLevel(), new ItemStack(Items.OAK_LOG))
                    .stream()
                    .filter(match -> match.output().is(Items.OAK_PLANKS))
                    .findFirst()
                    .orElseThrow(() -> helper.assertionException("Woodcutting recipes did not provide oak planks"));

            require(helper, new LumberjackWoodcutterAction().complete(helper.getLevel(), lumberjack, station, planks, inventory),
                    "Lumberjack could not complete the live recipe at the physical Woodcutter");
            require(helper, count(inventory.snapshot(), Items.OAK_LOG) == 0,
                    "Lumberjack Woodcutter processing left its consumed oak log behind");
            require(helper, count(inventory.snapshot(), Items.OAK_PLANKS) == 4,
                    "Lumberjack Woodcutter processing did not preserve the woodcutting recipe output count");
            helper.succeed();
        } finally {
            lumberjack.discard();
        }
    }

    @GameTest(maxTicks = 20)
    public void separateWoodcuttingBranchChecksCostAndQuickMove(net.minecraft.gametest.framework.GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var station = h.absolutePos(new BlockPos(3, 2, 3));
        h.setBlock(new BlockPos(3, 2, 3), TotemVillagerBlocks.WOODCUTTER);
        try {
            player.teleportTo(station.getX() + .5, station.getY() + .5, station.getZ() + .5);
            var menu = new WoodcutterMenu(42, player.getInventory(), ContainerLevelAccess.create(level, station));
            var input = menu.getSlot(0);
            var result = menu.getSlot(1);
            var bamboo = new ItemStack(Items.BAMBOO_PLANKS, 64);
            var choices = WoodcutterRecipes.matching(level, bamboo);
            int custom = indexOf(h, choices, Items.LADDER);
            require(h, custom >= 0 && level.recipeAccess().stonecutterRecipes().selectByInput(bamboo).isEmpty(),
                    "Test-only woodcutting recipe missing or leaked into stonecutting");
            require(h, !input.mayPlace(new ItemStack(Items.STONE)) && WoodcutterRecipes.matching(level, new ItemStack(Items.STONE)).isEmpty(),
                    "Stonecutting input leaked into woodcutting");
            input.set(bamboo.copyWithCount(1));
            require(h, menu.getVisibleRecipes().size() == choices.size() && menu.clickMenuButton(player, custom)
                    && menu.requiredInputCount() == 5 && !result.hasItem() && !result.mayPickup(player), "Short input produced a result");
            require(h, !menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, choices.size()), "Invalid selection");
            input.set(bamboo.copyWithCount(7));
            require(h, menu.selectedRecipeIndex() == custom && result.getItem().is(Items.LADDER) && result.getItem().getCount() == 2,
                    "Count-only change did not enable the custom recipe");
            for (int i = 2; i < menu.slots.size(); i++) menu.getSlot(i).set(new ItemStack(Items.STONE, 64));
            menu.getSlot(37).set(new ItemStack(Items.LADDER, 63));
            require(h, menu.quickMoveStack(player, 1).isEmpty() && input.getItem().getCount() == 7
                    && menu.getSlot(37).getItem().getCount() == 63, "Partial result transfer");
            menu.getSlot(37).set(ItemStack.EMPTY);
            require(h, menu.quickMoveStack(player, 1).getCount() == 2 && input.getItem().getCount() == 2
                    && menu.getSlot(37).getItem().getCount() == 2 && !result.hasItem(), "Wrong quick-move cost");
            input.set(ItemStack.EMPTY);
            menu.getSlot(37).set(bamboo.copyWithCount(5));
            require(h, !menu.quickMoveStack(player, 37).isEmpty() && input.getItem().getCount() == 5
                    && menu.selectedRecipeIndex() == -1, "Quick-moving wood did not reset the selection");
            input.set(bamboo.copyWithCount(11));
            require(h, menu.clickMenuButton(player, custom), "Cannot reselect custom recipe");
            menu.clicked(1, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, player);
            require(h, input.getItem().getCount() == 1 && menu.getSlot(37).getItem().getCount() == 4
                    && !result.hasItem(), "Shift-click must process exactly two batches");
            var worker = spawnVillager(h, new BlockPos(1, 2, 3));
            var stock = VillagerWorkInventorySavedData.forServer(level.getServer()).inventory(worker.getUUID());
            stock.insertExact(bamboo.copyWithCount(5));
            var action = new LumberjackWoodcutterAction();
            var conversion = choices.get(custom);
            var stale = new WoodcutterRecipes.Match(conversion.id(), bamboo.copyWithCount(1), conversion.output());
            require(h, !action.complete(level, worker, station, stale, stock)
                    && action.complete(level, worker, station, conversion, stock)
                    && count(stock.snapshot(), Items.LADDER) == 2 && count(stock.snapshot(), Items.BAMBOO_PLANKS) == 0,
                    "Lumberjack did not recheck the same custom conversion");
            worker.discard();
            h.succeed();
        } finally {
            player.discard();
        }
    }

    private static int indexOf(net.minecraft.gametest.framework.GameTestHelper helper,
                               java.util.List<WoodcutterRecipes.Match> matches, net.minecraft.world.item.Item item) {
        for (int index = 0; index < matches.size(); index++) {
            if (matches.get(index).output().is(item)) {
                return index;
            }
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    private static Villager spawnVillager(net.minecraft.gametest.framework.GameTestHelper helper, BlockPos position) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("minecraft", "villager"));
        require(helper, type != null, "Missing minecraft:villager entity type");
        return helper.spawnWithNoFreeWill((EntityType<Villager>) type, position);
    }

    private static int count(java.util.List<ItemStack> stacks, net.minecraft.world.item.Item item) {
        return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void require(net.minecraft.gametest.framework.GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            throw helper.assertionException(message);
        }
    }
}
