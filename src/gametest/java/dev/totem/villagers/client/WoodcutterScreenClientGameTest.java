package dev.totem.villagers.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.core.api.v1.client.observer.*;
import dev.totem.villagers.content.TotemVillagerBlocks;
import dev.totem.villagers.woodcutter.TotemVillagerMenus;
import dev.totem.villagers.woodcutter.WoodcutterMenu;
import dev.totem.villagers.woodcutter.WoodcutterRecipes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises the server-opened menu and the registered production screen. */
@SuppressWarnings("UnstableApiUsage")
public final class WoodcutterScreenClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            verifyCraftingAndHeldModel(context, world);
            var position = new AtomicReference<BlockPos>();
            var previous = new AtomicReference<BlockState>();
            try {
                int containerId = world.getServer().computeOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var level = player.level();
                    var pos = player.blockPosition().offset(1, 2, 0);
                    var oldState = level.getBlockState(pos);
                    require(oldState.isAir(), "Woodcutter fixture position is not empty");
                    position.set(pos);
                    previous.set(oldState);
                    level.setBlockAndUpdate(pos, TotemVillagerBlocks.WOODCUTTER.defaultBlockState());
                    var provider = level.getBlockState(pos).getMenuProvider(level, pos);
                    require(provider != null, "Woodcutter has no menu provider");
                    var opened = player.openMenu(provider);
                    require(opened.isPresent() && player.containerMenu instanceof WoodcutterMenu,
                            "Server did not open the Woodcutter menu");
                    require(player.containerMenu.getType() == TotemVillagerMenus.WOODCUTTER
                                    && player.containerMenu.containerId == opened.getAsInt(),
                            "Server opened the wrong menu");
                    return opened.getAsInt();
                });

                context.waitForScreen(WoodcutterScreen.class);
                context.runOnClient(client -> {
                    var screen = (WoodcutterScreen) client.gui.screen();
                    require(client.player != null && screen.getMenu() == client.player.containerMenu
                                    && screen.getMenu().getType() == TotemVillagerMenus.WOODCUTTER
                                    && screen.getMenu().containerId == containerId,
                            "Server-opened Woodcutter screen has the wrong menu");
                });
                var provider = new WoodcutterObserverScreenProvider();
                var initial = context.computeOnClient(client -> provider.capture(client.gui.screen(), 1).orElseThrow());
                int slab = world.getServer().computeOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var input = new ItemStack(Items.OAK_PLANKS, 12);
                    player.containerMenu.getSlot(0).set(input);
                    player.containerMenu.broadcastChanges();
                    var matches = WoodcutterRecipes.matching(player.level(), input);
                    for (int i = 0; i < matches.size(); i++) if (matches.get(i).output().is(Items.OAK_SLAB)) return i;
                    throw new AssertionError("No oak slab choice");
                });
                context.waitFor(client -> client.gui.screen() instanceof WoodcutterScreen screen
                        && screen.getMenu().getVisibleRecipes().size() > slab);
                context.runOnClient(client -> {
                    var screen = (WoodcutterScreen) client.gui.screen();
                    require(screen.getMenu().getVisibleRecipes().size() == screen.getMenu().recipeCount(),
                            "Client and server disagree on the grid");
                    clickSlab(screen, slab, 3);
                });
                awaitServerSelection(context, world, slab, 3, 6);
                context.waitFor(client -> client.gui.screen() instanceof WoodcutterScreen screen
                        && screen.getMenu().getSlot(1).getItem().is(Items.OAK_SLAB));
                context.waitTicks(3);
                context.takeScreenshot("totem-villagers-woodcutter-server-open");
                // Reload a higher-priority pack while the screen is still open and the input is unchanged.
                var reload = world.getServer().computeOnServer(server -> {
                    var pack = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR)
                            .resolve("woodcutting_test");
                    try {
                        var recipes = java.nio.file.Files.createDirectories(pack.resolve("data/totem/recipe/woodcutting"));
                        java.nio.file.Files.writeString(pack.resolve("pack.mcmeta"), """
                                {"pack":{"description":"Woodcutting reload test","min_format":129,"max_format":129}}
                                """);
                        java.nio.file.Files.writeString(recipes.resolve("oak_slab.json"), """
                                {"type":"totem:woodcutting","ingredient":"minecraft:oak_planks","count":5,
                                 "result":{"id":"minecraft:oak_slab","count":7}}
                                """);
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    var repository = server.getPackRepository();
                    repository.reload();
                    var packs = new java.util.ArrayList<>(repository.getSelectedIds());
                    packs.add("file/woodcutting_test");
                    return server.reloadResources(packs);
                });
                context.waitFor(client -> reload.isDone());
                reload.join();
                context.waitTicks(4);
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var menu = (WoodcutterMenu) player.containerMenu;
                    var choice = WoodcutterRecipes.choices(player.level(), menu.getInputItem()).get(slab);
                    require(menu.selectedRecipeIndex() == -1 && choice.inputCount() == 5
                            && choice.output().getCount() == 7, "Server did not invalidate the old slab selection");
                });
                context.waitFor(client -> client.gui.screen() instanceof WoodcutterScreen screen
                        && screen.getMenu().selectedRecipeIndex() == -1
                        && screen.getMenu().getVisibleRecipes().size() > slab
                        && WoodcutterRecipes.choices(client.level, screen.getMenu().getInputItem()).get(slab).inputCount() == 5);
                context.runOnClient(client -> {
                    var screen = (WoodcutterScreen) client.gui.screen();
                    require(!screen.getMenu().getSlot(1).hasItem(), "Stale output survived reload");
                    clickSlab(screen, slab, 5);
                });
                awaitServerSelection(context, world, slab, 5, 7);
                context.waitFor(client -> client.gui.screen() instanceof WoodcutterScreen screen
                        && screen.getMenu().requiredInputCount() == 5 && screen.getMenu().getSlot(1).getItem().getCount() == 7);
                var selected = context.computeOnClient(client -> provider.capture(client.gui.screen(), 2).orElseThrow());
                context.runOnClient(client -> client.player.closeContainer());
                context.waitFor(client -> client.gui.screen() == null);
                context.waitTicks(2);
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    require(player.containerMenu == player.inventoryMenu,
                            "Server retained the Woodcutter menu after closing");
                });
                var stopped = new AtomicBoolean();
                var handle = context.computeOnClient(client -> provider.create(
                        new ObserverScreenContext(client.player.getUUID(), "Target", () -> stopped.set(true)), initial));
                context.setScreen(handle::screen);
                context.waitTicks(2);
                context.runOnClient(client -> {
                    var screen = (WoodcutterScreen)handle.screen();
                    var menu = screen.getMenu();
                    require(screen.totem$isObserverReadOnly() && !menu.hasInputItem(), "Initial state");
                    handle.applySnapshot(selected);
                    handle.applySnapshot(initial);
                    handle.applySnapshot(new ObserverScreenSnapshot(initial.familyId(), "wrong", 1, 3,
                            initial.title(), initial.slots(), initial.data(), java.util.Map.of(), new byte[0]));
                    handle.applyCursor(new ObserverRemoteCursor(2, 88, 83, 176, 166, new ItemStack(Items.STICK, 2)));
                    handle.applyCursor(new ObserverRemoteCursor(1, 0, 0, 176, 166, ItemStack.EMPTY));
                    require(menu.getVisibleRecipes().size() > slab && menu.selectedRecipeIndex() == slab
                            && menu.requiredInputCount() == 5 && menu.getSlot(1).getItem().is(Items.OAK_SLAB)
                            && menu.getCarried().getCount() == 2, "Observer did not retain latest selection and cursor");
                    menu.clicked(0, 0, ContainerInput.PICKUP, client.player);
                    menu.clicked(0, 0, ContainerInput.SWAP, client.player);
                    var click = button(screen, 0);
                    require(screen.mouseClicked(click, false) && screen.mouseReleased(click)
                            && screen.mouseDragged(click, 1, 1) && screen.mouseScrolled(0, 0, 0, 1)
                            && screen.keyPressed(new KeyEvent(InputConstants.KEY_SPACE, 0, 0, false))
                            && !menu.clickMenuButton(client.player, 0) && menu.quickMoveStack(client.player, 1).isEmpty()
                            && menu.selectedRecipeIndex() == slab && menu.getInputItem().getCount() == 12
                            && client.player.containerMenu == client.player.inventoryMenu
                            && provider.capture(screen, 4).isEmpty(), "Read-only inputs escaped");
                });
                context.waitTicks(3);
                context.takeScreenshot("totem-villagers-woodcutter-observer");
                context.runOnClient(client -> {
                    handle.screen().keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                    require(stopped.get(), "Escape did not request stop");
                });
                context.setScreen(() -> null);
            } finally {
                context.runOnClient(client -> {
                    if (client.player != null && client.gui.screen() instanceof WoodcutterScreen) {
                        client.player.closeContainer();
                    }
                });
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    if (player.containerMenu instanceof WoodcutterMenu) player.closeContainer();
                    if (position.get() != null && previous.get() != null) {
                        player.level().setBlockAndUpdate(position.get(), previous.get());
                    }
                });
            }
        }
    }

    private static void verifyCraftingAndHeldModel(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var plank = new ItemStack(Items.OAK_PLANKS);
            var iron = new ItemStack(Items.IRON_INGOT);
            var grid = CraftingInput.of(3, 2, List.of(
                    plank, iron, plank,
                    plank, plank, plank));
            var recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, player.level()).orElseThrow();
            var result = recipe.value().assemble(grid);
            require(recipe.id().identifier().equals(TotemVillagerBlocks.WOODCUTTER_ID)
                    && result.is(TotemVillagerBlocks.WOODCUTTER_ITEM) && result.getCount() == 1,
                    "Five planks around an iron ingot must craft one Woodcutter");

            var inventory = player.getInventory();
            inventory.setItem(9, plank.copyWithCount(5));
            inventory.setItem(10, iron);
            player.inventoryMenu.broadcastChanges();
            require(player.getRecipeBook().contains(recipe.id()), "Woodcutter recipe did not unlock with materials");
            inventory.setItem(9, ItemStack.EMPTY);
            inventory.setItem(10, ItemStack.EMPTY);
            var previous = inventory.setSelectedItem(result);
            if (!previous.isEmpty()) inventory.add(previous);
            player.inventoryMenu.broadcastChanges();
        });
        context.waitFor(client -> client.player.getMainHandItem().is(TotemVillagerBlocks.WOODCUTTER_ITEM));
        context.runOnClient(client -> {
            var model = client.player.getMainHandItem().get(DataComponents.ITEM_MODEL);
            require(TotemVillagerBlocks.WOODCUTTER_ID.equals(model)
                    && !(client.getModelManager().getItemModel(model) instanceof MissingItemModel),
                    "Woodcutter in hand resolved to the missing item model");
        });
        context.waitTicks(12);
        context.takeScreenshot("totem-villagers-woodcutter-held");
    }

    private static void clickSlab(WoodcutterScreen screen, int index, int cost) {
        var click = button(screen, index);
        require(screen.mouseClicked(click, false), "Native slab button missed");
        screen.mouseReleased(click);
        var menu = screen.getMenu();
        require(menu.selectedRecipeIndex() == index && menu.requiredInputCount() == cost,
                "Wrong client selection " + menu.selectedRecipeIndex() + " with cost " + menu.requiredInputCount());
    }

    private static void awaitServerSelection(ClientGameTestContext context, TestSingleplayerContext world,
                                             int index, int cost, int outputCount) {
        // The vanilla screen predicts selection locally before its button packet reaches the server.
        for (int tick = 0; tick < 60; tick++) {
            if (world.getServer().computeOnServer(server -> {
                var menu = (WoodcutterMenu) server.getPlayerList().getPlayers().getFirst().containerMenu;
                if (menu.selectedRecipeIndex() != index) return false;
                var result = menu.getSlot(1).getItem();
                require(menu.requiredInputCount() == cost && result.is(Items.OAK_SLAB)
                        && result.getCount() == outputCount, "Unexpected server cost or output, got "
                        + menu.requiredInputCount() + " and " + result);
                return true;
            })) return;
            context.waitTicks(1);
        }
        throw new AssertionError("Server did not receive native button " + index);
    }

    private static MouseButtonEvent button(WoodcutterScreen screen, int index) {
        return new MouseButtonEvent((screen.width - 176) / 2 + 60 + 16 * (index % 4),
                (screen.height - 166) / 2 + 24 + 18 * (index / 4), new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
