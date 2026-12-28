package com.arsmeteorites.arsmeteorites.jei;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.common.Attunement;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@JeiPlugin
public class MeteoritesJeiPlugin implements IModPlugin {

    public static final IRecipeType<RecipeRegistry.MeteoriteType> METEORITES_RECIPE_TYPE = IRecipeType
            .create(ArsMeteorites.MOD_ID, "meteorites", RecipeRegistry.MeteoriteType.class);
    private List<RecipeRegistry.MeteoriteType> shownRecipes = List.of();
    private Set<Item> listed = Set.of();

    @Override
    public @NotNull Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerFromDataComponentTypes(Attunement.ITEM.get(), DataComponents.CUSTOM_DATA);
    }

    private static Set<Item> selectors(List<RecipeRegistry.MeteoriteType> recipes) {
        if (!RecipeRegistry.production()) return Set.of();
        var items = new LinkedHashSet<Item>();
        for (var recipe : recipes) if (recipe.input() != Items.AIR) items.add(recipe.input());
        return items;
    }

    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        listed = selectors(RecipeRegistry.getClientRecipes());
        if (!listed.isEmpty()) registration.addExtraItemStacks(listed.stream().map(Attunement::of).toList());
    }

    private void update(IJeiRuntime runtime, List<RecipeRegistry.MeteoriteType> recipes) {
        var next = selectors(recipes);
        var removed = listed.stream().filter(item -> !next.contains(item)).map(Attunement::of).toList();
        var added = next.stream().filter(item -> !listed.contains(item)).map(Attunement::of).toList();
        var ingredients = runtime.getIngredientManager();
        if (!removed.isEmpty()) ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, removed);
        if (!added.isEmpty()) ingredients.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, added);
        listed = next;
        if (!recipes.equals(shownRecipes)) {
            var manager = runtime.getRecipeManager();
            manager.hideRecipes(METEORITES_RECIPE_TYPE, shownRecipes);
            manager.addRecipes(METEORITES_RECIPE_TYPE, recipes);
            shownRecipes = recipes;
        }
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MeteoritesRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        shownRecipes = RecipeRegistry.getClientRecipes();
        registration.addRecipes(METEORITES_RECIPE_TYPE, shownRecipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(METEORITES_RECIPE_TYPE, BlockRegistry.RITUAL_BLOCK,
                ArsMeteorites.getItem(ArsMeteorites.MOD_ID, "ritual_conjure_meteorites"));
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        RecipeRegistry.setClientRecipeListener(recipes -> update(runtime, recipes));
        update(runtime, RecipeRegistry.getClientRecipes());
    }

    @Override
    public void onRuntimeUnavailable() {
        RecipeRegistry.setClientRecipeListener(recipes -> {});
        shownRecipes = List.of();
        listed = Set.of();
    }
}
