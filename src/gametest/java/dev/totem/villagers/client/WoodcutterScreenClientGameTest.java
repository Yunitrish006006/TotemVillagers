package dev.totem.villagers.client;

import dev.totem.villagers.content.TotemVillagerBlocks;
import dev.totem.villagers.woodcutter.TotemVillagerMenus;
import dev.totem.villagers.woodcutter.WoodcutterMenu;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.atomic.AtomicReference;

/** Exercises the server-opened menu and the registered production screen. */
@SuppressWarnings("UnstableApiUsage")
public final class WoodcutterScreenClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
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
                context.waitTicks(2);
                context.takeScreenshot("totem-villagers-woodcutter-server-open");
                context.runOnClient(client -> client.player.closeContainer());
                context.waitFor(client -> client.gui.screen() == null);
                context.waitTicks(2);
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    require(player.containerMenu == player.inventoryMenu,
                            "Server retained the Woodcutter menu after closing");
                });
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

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
