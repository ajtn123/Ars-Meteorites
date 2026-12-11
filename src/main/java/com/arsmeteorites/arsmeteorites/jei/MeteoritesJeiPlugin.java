package com.arsmeteorites.arsmeteorites.jei;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;

import net.minecraft.resources.Identifier;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@JeiPlugin
public class MeteoritesJeiPlugin implements IModPlugin {

    public static final IRecipeType<RecipeRegistry.MeteoriteType> METEORITES_RECIPE_TYPE = IRecipeType
            .create(ArsMeteorites.MOD_ID, "meteorites", RecipeRegistry.MeteoriteType.class);
    private List<RecipeRegistry.MeteoriteType> shownRecipes = List.of();

    @Override
    public @NotNull Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, "jei_plugin");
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
        RecipeRegistry.setClientRecipeListener(recipes -> {
            if (recipes.equals(shownRecipes)) return;
            var manager = runtime.getRecipeManager();
            manager.hideRecipes(METEORITES_RECIPE_TYPE, shownRecipes);
            manager.addRecipes(METEORITES_RECIPE_TYPE, recipes);
            shownRecipes = recipes;
        });
    }

    @Override
    public void onRuntimeUnavailable() {
        RecipeRegistry.setClientRecipeListener(recipes -> {});
        shownRecipes = List.of();
    }
}
