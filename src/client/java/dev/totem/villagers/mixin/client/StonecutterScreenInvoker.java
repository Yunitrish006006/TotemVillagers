package dev.totem.villagers.mixin.client;

import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Rebuild vanilla buttons for an already populated observer screen or a recipe reload. */
@Mixin(StonecutterScreen.class)
public interface StonecutterScreenInvoker {
    @Invoker("initButtons")
    void totemVillagers$initRecipes();
}
