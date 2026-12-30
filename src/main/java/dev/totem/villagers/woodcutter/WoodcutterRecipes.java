package dev.totem.villagers.woodcutter;

import net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess;
import net.fabricmc.fabric.api.recipe.v1.FabricRecipeManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/** Both sides list the synchronized woodcutting branch in the same stable order. */
public final class WoodcutterRecipes {
    public static final TagKey<Item> INPUTS = TagKey.create(Registries.ITEM, Identifier.parse("totem:woodcutter_inputs"));
    public static final TagKey<Item> OUTPUTS = TagKey.create(Registries.ITEM, Identifier.parse("totem:woodcutter_outputs"));

    private WoodcutterRecipes() {}

    public static boolean acceptsInput(ItemStack stack) {
        return !stack.isEmpty() && stack.is(INPUTS);
    }

    /** Keep the grid stable while the input count changes, including when a cost is not met yet. */
    public static List<Match> choices(Level level, ItemStack stack) {
        if (!acceptsInput(stack)) return List.of();
        var access = level.recipeAccess();
        var recipes = access instanceof RecipeManager manager
                ? ((FabricRecipeManager) manager).getAllOfType(WoodcuttingRecipe.TYPE)
                : ((FabricRecipeAccess) access).getSynchronizedRecipes().getAllOfType(WoodcuttingRecipe.TYPE);
        var input = new SingleRecipeInput(stack);
        return recipes.stream()
                .filter(holder -> holder.value().input().test(stack))
                .map(holder -> match(holder, input))
                .filter(m -> m.output().is(OUTPUTS) && m.output().getCount() <= m.output().getMaxStackSize())
                .sorted(Comparator.comparing(m -> m.id().toString()))
                .toList();
    }

    private static Match match(RecipeHolder<WoodcuttingRecipe> holder, SingleRecipeInput input) {
        var recipe = holder.value();
        return new Match(holder.id().identifier(), input.item().copyWithCount(recipe.cost()), recipe.assemble(input));
    }

    public static List<Match> matching(Level level, ItemStack stack) {
        return choices(level, stack).stream().filter(m -> stack.getCount() >= m.inputCount()).toList();
    }

    public record Match(Identifier id, ItemStack input, ItemStack output) {
        public int inputCount() { return input.getCount(); }
        public boolean sameConversion(Match other) {
            return id.equals(other.id) && ItemStack.matches(input, other.input) && ItemStack.matches(output, other.output);
        }
    }
}
