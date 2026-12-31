package com.arsmeteorites.arsmeteorites.jei;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;

import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import org.jetbrains.annotations.NotNull;

public class MeteoritesRecipeCategory implements IRecipeCategory<RecipeRegistry.MeteoriteType> {

    private final IDrawable background;
    private final IDrawable icon;
    private final Component title;
    private final Font font;

    public MeteoritesRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(150, 160);
        this.icon = guiHelper.createDrawableItemStack(
                new ItemStack(BlockRegistry.RITUAL_BLOCK.asItem()));
        this.title = Component.translatable("jei.category.arsmeteorites.meteorites");
        this.font = Minecraft.getInstance().font;
    }

    @Override
    public @NotNull IRecipeType<RecipeRegistry.MeteoriteType> getRecipeType() {
        return MeteoritesJeiPlugin.METEORITES_RECIPE_TYPE;
    }

    @Override
    public @NotNull Component getTitle() {
        return title;
    }

    @Override
    public int getWidth() {
        return background.getWidth();
    }

    @Override
    public int getHeight() {
        return background.getHeight();
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void draw(RecipeRegistry.MeteoriteType recipe, @NotNull IRecipeSlotsView recipeSlotsView,
                     GuiGraphicsExtractor guiGraphics, double mouseX, double mouseY) {
        String price = recipe.source() == (long) recipe.source() ? Long.toString((long) recipe.source()) :
                Double.toString(recipe.source());
        Component costText = Component.translatable("jei.arsmeteorites.source_cost", price);
        guiGraphics.text(font, costText, 20, background.getHeight() - 12, 0xFFFFFFFF, false);

        Identifier bigTexture = Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID,
                "textures/gui/direction.png");
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, bigTexture, 2, 2, 0, 0, 16, 16, 48, 48, 48, 48);
    }

    @Override
    public void getTooltip(@NotNull ITooltipBuilder tooltip, RecipeRegistry.@NotNull MeteoriteType recipe,
                           @NotNull IRecipeSlotsView recipeSlotsView, double mouseX, double mouseY) {
        if (mouseX >= 2 && mouseX < 18 && mouseY >= 2 && mouseY < 18) {
            tooltip.add(Component.translatable(RecipeRegistry.production() ?
                    "arsmeteorites.array.pylons" : "tooltip.arsmeteorites.direction"));
        }
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder, RecipeRegistry.MeteoriteType recipe,
                          @NotNull IFocusGroup focuses) {
        int backgroundWidth = 150;
        int backgroundHeight = 160;

        Block[] meteorites = recipe.meteorites();
        int[] probabilities = recipe.weights();

        int[][] circles = {
                { 19, 8, 0 },
                { 34, 16, 11 },
                { 50, 24, 7 },
                { 66, 32, 5 }
        };

        int remainingItems = meteorites.length;
        int currentCircle = 0;

        int centerX = backgroundWidth / 2 - 8;
        int centerY = backgroundHeight / 2 - 8;

        while (remainingItems > 0 && currentCircle < circles.length) {
            int radius = circles[currentCircle][0];
            int capacity = circles[currentCircle][1];
            int angleOffset = circles[currentCircle][2];

            int itemsInThisCircle = Math.min(remainingItems, capacity);

            for (int i = 0; i < itemsInThisCircle; i++) {
                double angle = Math.toRadians(angleOffset + (360.0 * i / itemsInThisCircle));

                int x = centerX + (int) (radius * Math.cos(angle));
                int y = centerY + (int) (radius * Math.sin(angle));

                int itemIndex = meteorites.length - remainingItems + i;

                if (meteorites[itemIndex] instanceof LiquidBlock fluidBlock) {
                    builder.addSlot(RecipeIngredientRole.OUTPUT, x, y)
                            .addFluidStack(fluidBlock.defaultBlockState().getFluidState().getType())
                            .addRichTooltipCallback((recipeSlotView, tooltip) -> tooltip.add(
                                    Component.translatable("tooltip.arsmeteorites.probability",
                                            probabilities[itemIndex])));
                } else {
                    builder.addSlot(RecipeIngredientRole.OUTPUT, x, y)
                            .addIngredient(VanillaTypes.ITEM_STACK, new ItemStack(meteorites[itemIndex]))
                            .addRichTooltipCallback((recipeSlotView, tooltip) -> tooltip.add(
                                    Component.translatable("tooltip.arsmeteorites.probability",
                                            probabilities[itemIndex])));
                }
            }

            remainingItems -= itemsInThisCircle;
            currentCircle++;
        }

        if (recipe.survey() != null) {
            var record = recipe.surveyRecord();
            var requirement = Component.translatable("tooltip.arsmeteorites.survey",
                    RecipeRegistry.surveyName(recipe.survey()));
            builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 112, 2)
                    .addIngredient(VanillaTypes.ITEM_STACK, new ItemStack(BlockRegistry.ARCANE_PEDESTAL.asItem()))
                    .addRichTooltipCallback((view, tip) -> tip.add(requirement));
            if (!record.isEmpty()) {
                builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 132, 2)
                        .addIngredient(VanillaTypes.ITEM_STACK, record)
                        .addRichTooltipCallback((view, tip) -> tip.add(requirement));
            }
        }

        builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 2, backgroundHeight - 18)
                .addIngredient(VanillaTypes.ITEM_STACK, new ItemStack(BlockRegistry.RITUAL_BLOCK.asItem()))
                .addRichTooltipCallback((recipeSlotView, tooltip) -> tooltip
                        .add(Component.translatable("tooltip.arsmeteorites.placement")));

        builder.addSlot(RecipeIngredientRole.INPUT, 2, backgroundHeight - 34)
                .addIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ArsMeteorites.getItem(ArsMeteorites.MOD_ID, "ritual_conjure_meteorites")))
                .addRichTooltipCallback((recipeSlotView, tooltip) -> tooltip
                        .add(Component.translatable("tooltip.arsmeteorites.model" + recipe.model())));

        if (recipe.input() != net.minecraft.world.item.Items.AIR) {
            builder.addSlot(RecipeIngredientRole.INPUT, 2, backgroundHeight - 50)
                    .addIngredient(VanillaTypes.ITEM_STACK, recipe.focus())
                    .addRichTooltipCallback((recipeSlotView, tooltip) -> tooltip
                            .add(Component.translatable(RecipeRegistry.production() ?
                                    "arsmeteorites.array.reusable" : "tooltip.arsmeteorites.input")));
        }

        if (RecipeRegistry.production()) {
            builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 18, backgroundHeight - 34)
                    .addIngredient(VanillaTypes.ITEM_STACK, net.minecraft.world.item.Items.COMPASS.getDefaultInstance())
                    .addRichTooltipCallback((view, tip) -> tip.add(Component.translatable("arsmeteorites.array.controls")));
            if (recipe.survey() == null && recipe.input() != net.minecraft.world.item.Items.AIR) {
                builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 132, 2)
                        .addIngredient(VanillaTypes.ITEM_STACK, new ItemStack(BlockRegistry.ARCANE_PEDESTAL.asItem()))
                        .addRichTooltipCallback((view, tip) -> tip.add(Component.translatable("arsmeteorites.array.reusable")));
            }
        }
    }
}
