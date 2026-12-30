package dev.totem.villagers.woodcutter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** A homogeneous stack, with a separate quantity from the result stack. */
public final class WoodcuttingRecipe extends SingleItemRecipe {
    private static final Identifier ID = Identifier.parse("totem:woodcutting");
    public static final RecipeType<WoodcuttingRecipe> TYPE = new RecipeType<>() {
        @Override public String toString() { return ID.toString(); }
    };
    private static final RecipeSerializer<WoodcuttingRecipe> SERIALIZER = new RecipeSerializer<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Ingredient.CODEC.fieldOf("ingredient").forGetter(WoodcuttingRecipe::input),
                    Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(WoodcuttingRecipe::cost),
                    ItemStackTemplate.CODEC.fieldOf("result").forGetter(WoodcuttingRecipe::result)
            ).apply(i, WoodcuttingRecipe::new)),
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, WoodcuttingRecipe::input,
                    ByteBufCodecs.VAR_INT, WoodcuttingRecipe::cost,
                    ItemStackTemplate.STREAM_CODEC, WoodcuttingRecipe::result,
                    WoodcuttingRecipe::new));

    public static void register() {
        Registry.register(BuiltInRegistries.RECIPE_TYPE, ID, TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, ID, SERIALIZER);
        RecipeSynchronization.synchronizeRecipeSerializer(SERIALIZER);
    }

    private final int cost;

    private WoodcuttingRecipe(Ingredient ingredient, int cost, ItemStackTemplate output) {
        super(new Recipe.CommonInfo(false), ingredient, output);
        if (cost < 1 || cost > 64) throw new IllegalArgumentException("Invalid woodcutting cost");
        this.cost = cost;
    }

    public int cost() { return cost; }
    @Override public boolean matches(SingleRecipeInput input, Level level) {
        return input.item().getCount() >= cost && super.matches(input, level);
    }
    @Override public RecipeSerializer<WoodcuttingRecipe> getSerializer() { return SERIALIZER; }
    @Override public RecipeType<WoodcuttingRecipe> getType() { return TYPE; }
    @Override public String group() { return ""; }
    @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.STONECUTTER; }
}
