package dev.totem.villagers.woodcutter;

import dev.totem.villagers.content.TotemVillagerBlocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/** Vanilla layout, listener and selection slot, with a separate recipe source and material accounting. */
public final class WoodcutterMenu extends StonecutterMenu {
    private static final int INVENTORY_START = 2;
    private static final int INVENTORY_END = 38;

    private final ContainerLevelAccess access;
    private final Level level;
    private final DataSlot recipeCount = DataSlot.standalone();
    private final DataSlot requiredInputCount = DataSlot.standalone();
    private List<WoodcutterRecipes.Match> recipes = List.of();
    private SelectableRecipe.SingleInputSet<StonecutterRecipe> visible = SelectableRecipe.SingleInputSet.empty();
    private ItemStack listedInput = ItemStack.EMPTY;
    private Object recipeSource;
    private long lastSoundTime = Long.MIN_VALUE;

    public WoodcutterMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL);
    }

    public WoodcutterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        super(containerId, playerInventory, access);
        this.access = access;
        level = playerInventory.player.level();
        addDataSlot(recipeCount);
        addDataSlot(requiredInputCount);
    }

    /** Called by the vanilla constructor. Keep its slot identities, positions and inventory indices. */
    @Override
    protected Slot addSlot(Slot slot) {
        if (slot.getSection() == Slot.Section.INPUT) {
            return super.addSlot(new Slot(slot.container, 0, slot.x, slot.y, slot.getSection()) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return WoodcutterRecipes.acceptsInput(stack);
                }
            });
        }
        if (slot.getSection() == Slot.Section.RESULT) {
            return super.addSlot(new Slot(slot.container, 0, slot.x, slot.y, slot.getSection()) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }

                @Override public boolean mayPickup(Player player) {
                    return liveSelectedRecipe().filter(m -> ItemStack.matches(m.output(), getItem())).isPresent();
                }

                @Override public void onTake(Player player, ItemStack stack) {
                    consumeSelectedRecipe();
                    super.onTake(player, stack);
                }
            });
        }
        return super.addSlot(slot);
    }

    @Override public MenuType<?> getType() { return TotemVillagerMenus.WOODCUTTER; }
    @Override public boolean stillValid(Player player) { return stillValid(access, player, TotemVillagerBlocks.WOODCUTTER); }
    @Override public boolean hasInputItem() { return !getInputItem().isEmpty(); }
    @Override public SelectableRecipe.SingleInputSet<StonecutterRecipe> getVisibleRecipes() { return visible; }
    public int selectedRecipeIndex() { return getSelectedRecipeIndex(); }
    public int recipeCount() { return recipeCount.get(); }
    public int requiredInputCount() { return requiredInputCount.get(); }

    @Override public void clicked(int slot, int button, ContainerInput action, Player player) {
        if (containerId >= 0) super.clicked(slot, button, action, player);
    }

    @Override public boolean clickMenuButton(Player player, int index) {
        if (containerId < 0 || refreshChoices() || index < 0 || index >= recipes.size()) return false;
        setData(0, index);
        setupResult();
        broadcastChanges();
        return true;
    }

    @Override public void slotsChanged(Container changed) {
        if (changed != container) return;
        refreshChoices();
        setupResult();
        broadcastChanges();
    }

    /** A reload replaces the recipe manager or the client's synchronized view, even for an unchanged input. */
    public boolean refreshChoices() {
        var stack = getInputItem();
        var source = level.isClientSide() ? ((net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess)
                level.recipeAccess()).getSynchronizedRecipes() : level.recipeAccess();
        if (source == recipeSource && ItemStack.isSameItemSameComponents(listedInput, stack)) return false;
        recipeSource = source;
        listedInput = stack.copy();
        recipes = WoodcutterRecipes.choices(level, stack);
        recipeCount.set(recipes.size());
        setData(0, -1);
        visible = new SelectableRecipe.SingleInputSet<>(recipes.stream().map(match ->
                new SelectableRecipe.SingleInputEntry<>(Ingredient.of(stack.getItem()),
                        new SelectableRecipe<StonecutterRecipe>(new SlotDisplay.ItemStackSlotDisplay(
                                ItemStackTemplate.fromNonEmptyStack(match.output())), Optional.empty()))).toList());
        setupResult();
        return true;
    }

    @Override public void broadcastChanges() {
        if (!level.isClientSide()) refreshChoices();
        super.broadcastChanges();
    }

    private void setupResult() {
        int index = selectedRecipeIndex();
        var selected = index >= 0 && index < recipes.size() ? recipes.get(index) : null;
        requiredInputCount.set(selected == null ? 0 : selected.inputCount());
        getSlot(RESULT_SLOT).set(selected != null && getInputItem().getCount() >= selected.inputCount()
                ? selected.output().copy() : ItemStack.EMPTY);
    }

    private Optional<WoodcutterRecipes.Match> liveSelectedRecipe() {
        int index = selectedRecipeIndex();
        if (index < 0 || index >= recipes.size()) return Optional.empty();
        var selected = recipes.get(index);
        return WoodcutterRecipes.matching(level, getInputItem()).stream().filter(selected::sameConversion).findFirst();
    }

    private void consumeSelectedRecipe() {
        var match = liveSelectedRecipe().orElse(null);
        if (match == null) return;
        getInputItem().shrink(match.inputCount());
        container.setChanged();
        access.execute((world, pos) -> {
            if (lastSoundTime != world.getGameTime()) {
                world.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
                lastSoundTime = world.getGameTime();
            }
        });
    }

    private boolean fitsEntireBatch(ItemStack batch) {
        int remaining = batch.getCount();
        for (int i = INVENTORY_START; i < INVENTORY_END; i++) {
            var destination = getSlot(i);
            var existing = destination.getItem();
            if (destination.mayPlace(batch) && (existing.isEmpty() || ItemStack.isSameItemSameComponents(batch, existing)))
                remaining -= Math.max(0, destination.getMaxStackSize(batch) - existing.getCount());
            if (remaining <= 0) return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (containerId < 0 || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == RESULT_SLOT) {
            if (!slot.mayPickup(player) || !fitsEntireBatch(stack)) return ItemStack.EMPTY;
            if (!moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stack, original);
        } else if (index == INPUT_SLOT) {
            if (!moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, false)) {
                return ItemStack.EMPTY;
            }
        } else if (WoodcutterRecipes.acceptsInput(stack)) {
            if (!moveItemStackTo(stack, INPUT_SLOT, RESULT_SLOT, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index < 29) {
            if (!moveItemStackTo(stack, 29, INVENTORY_END, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, INVENTORY_START, 29, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }
}
