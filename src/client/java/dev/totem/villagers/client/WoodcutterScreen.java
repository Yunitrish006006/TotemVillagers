package dev.totem.villagers.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.villagers.woodcutter.WoodcutterMenu;
import dev.totem.villagers.mixin.client.StonecutterScreenInvoker;
import dev.totem.core.api.v1.client.observer.ObserverReadOnlyScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Native recipe grid, scrolling, tooltips, slot widgets and narration. */
public final class WoodcutterScreen extends StonecutterScreen implements ObserverReadOnlyScreen {
    private final boolean observerReadOnly;
    private Object displayedRecipes;
    private boolean initialized;
    private final Runnable observerStop;

    public WoodcutterScreen(WoodcutterMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, false, () -> { });
    }

    public WoodcutterScreen(WoodcutterMenu menu, Inventory inventory, Component title,
                            boolean observerReadOnly, Runnable observerStop) {
        super(menu, inventory, title);
        this.observerReadOnly = observerReadOnly;
        this.observerStop = observerStop;
        // Snapshots may populate slots before Screen.init and the vanilla listener assumes a live layout.
        menu.registerUpdateListener(this::updateGrid);
    }

    @Override public WoodcutterMenu getMenu() { return (WoodcutterMenu) super.getMenu(); }

    @Override protected void init() {
        super.init();
        initialized = true;
        displayedRecipes = null;
        updateGrid();
    }

    private void updateGrid() {
        if (!initialized || displayedRecipes == getMenu().getVisibleRecipes()) return;
        displayedRecipes = getMenu().getVisibleRecipes();
        ((StonecutterScreenInvoker) (Object) this).totemVillagers$initRecipes();
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (!observerReadOnly) getMenu().refreshChoices();
        updateGrid();
    }

    @Override protected void extractLabels(GuiGraphicsExtractor graphics) {
        super.extractLabels(graphics);
        int cost = getMenu().requiredInputCount();
        if (cost > 0) {
            String label = "×" + cost;
            boolean enough = getMenu().getInputItem().getCount() >= cost;
            graphics.text(font, label, 28 - font.width(label) / 2, 54, enough ? 0xFF404040 : 0xFF9A1616, false);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return observerReadOnly || super.mouseClicked(event, doubled);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return observerReadOnly || super.mouseDragged(event, dragX, dragY);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        return observerReadOnly || super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return observerReadOnly || super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (!observerReadOnly) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_ESCAPE) onClose();
        return true;
    }
    @Override public boolean keyReleased(KeyEvent event) {
        return observerReadOnly || super.keyReleased(event);
    }
    @Override public boolean charTyped(CharacterEvent event) {
        return observerReadOnly || super.charTyped(event);
    }
    @Override public boolean preeditUpdated(PreeditEvent event) {
        return observerReadOnly || super.preeditUpdated(event);
    }
    @Override public void onClose() {
        if (observerReadOnly) observerStop.run(); else super.onClose();
    }
    @Override public boolean totem$isObserverReadOnly() { return observerReadOnly; }
}
