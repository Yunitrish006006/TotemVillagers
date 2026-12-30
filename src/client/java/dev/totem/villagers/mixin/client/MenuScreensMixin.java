package dev.totem.villagers.mixin.client;

import dev.totem.villagers.client.WoodcutterScreen;
import dev.totem.villagers.woodcutter.TotemVillagerMenus;
import dev.totem.villagers.woodcutter.WoodcutterMenu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.StonecutterMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MenuScreens.class)
abstract class MenuScreensMixin {
    @Invoker("register")
    private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void totem$register(
            WritableRegistry<MenuScreens.ScreenConstructor<?, ?>> registry,
            MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
        throw new AssertionError();
    }

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void totem$registerWoodcutterScreen(
            WritableRegistry<MenuScreens.ScreenConstructor<?, ?>> registry, CallbackInfo ci) {
        MenuScreens.ScreenConstructor<StonecutterMenu, WoodcutterScreen> factory =
                (menu, inventory, title) -> new WoodcutterScreen((WoodcutterMenu) menu, inventory, title);
        totem$register(registry, TotemVillagerMenus.WOODCUTTER, factory);
    }
}
