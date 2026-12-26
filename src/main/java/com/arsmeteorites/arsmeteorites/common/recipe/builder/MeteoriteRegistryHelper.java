package com.arsmeteorites.arsmeteorites.common.recipe.builder;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.hollingsworth.arsnouveau.setup.registry.ItemsRegistry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

public class MeteoriteRegistryHelper extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> {

    private static final FileToIdConverter RECIPE_FILES = FileToIdConverter.json("meteorite_recipes");

    @Override
    protected Map<Identifier, JsonElement> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, JsonElement> entries = new TreeMap<>();
        if (MeteoriteRitualConfig.ENABLE_DTAT_RECIPE.get()) {
            RECIPE_FILES.listMatchingResources(manager).forEach((path, resource) -> {
                try (var reader = resource.openAsReader()) {
                    entries.put(RECIPE_FILES.fileToId(path), JsonParser.parseReader(reader));
                } catch (IOException | RuntimeException exception) {
                    ArsMeteorites.LOGGER.error("Could not read meteorite recipe {}", path, exception);
                }
            });
        }
        return entries;
    }

    @Override
    protected void apply(Map<Identifier, JsonElement> entries, @NotNull ResourceManager manager,
                         @NotNull ProfilerFiller profiler) {
        RecipeRegistry.reloadRecipes(() -> entries.forEach((id, json) -> {
            try {
                dataMeteoriteRecipe recipe = dataMeteoriteRecipe.fromJson(json.getAsJsonObject());
                registerMeteoriteType(recipe.inputItemId(), recipe.source(), recipe.model(), recipe.catalysts(),
                        recipe.meteoriteBlockIds(), recipe.weights(), recipe.layer(), recipe.survey());
            } catch (RuntimeException exception) {
                ArsMeteorites.LOGGER.error("Failed to load meteorite recipe {}", id, exception);
            }
        }));
        ArsMeteorites.LOGGER.info("Loaded {} meteorite recipes", RecipeRegistry.getAllTypes().size());
    }

    public static void registerMeteoriteType(String inputItemId, double source, int model, String catalyst,
                                             String[] blockIds, int[] weights) {
        if (model == 3 || model == 4) {
            ArsMeteorites.LOGGER.error(
                    "Unable to register meteorite type: Input item {}, meteorite model {} requires layer information",
                    inputItemId, model);
            return;
        }
        int[] layer = { 0 };
        registerMeteoriteType(inputItemId, source, model, catalyst, blockIds, weights, layer);
    }

    public static void registerMeteoriteType(String inputItemId, double source, int model, String catalyst,
                                             String[] blockIds, int[] weights, int[] layer) {
        registerMeteoriteType(inputItemId, source, model, catalyst, blockIds, weights, layer, null);
    }

    private static void registerMeteoriteType(String inputItemId, double source, int model, String catalyst,
                                              String[] blockIds, int[] weights, int[] layer, @Nullable Identifier survey) {
        String normalizedId = generateNormalizedId(inputItemId);

        Item input = ArsMeteorites.getItem(inputItemId);
        if (input == null) {
            ArsMeteorites.LOGGER.error("Unable to register meteorite type {}: item {} does not exist", normalizedId,
                    inputItemId);
            return;
        }

        Block[] blocks = new Block[blockIds.length];
        for (int i = 0; i < blockIds.length; i++) {
            blocks[i] = ArsMeteorites.getBlock(blockIds[i]);
            if (blocks[i] == null) {
                ArsMeteorites.LOGGER.error("Unable to register meteorite type {}: block {} does not exist",
                        normalizedId, blockIds[i]);
                return;
            }
        }

        Item catalysts = ArsMeteorites.getItem(catalyst);
        if (catalysts == null) {
            ArsMeteorites.LOGGER.error("Unable to register meteorite type {}: Catalyst {} does not exist", normalizedId,
                    catalyst);
            return;
        }

        registerMeteoriteType(normalizedId, input, source, model, catalysts, blocks, weights, layer, survey);
    }

    public static void registerMeteoriteType(Item input, double source, int model, Block[] meteorites, int[] weights) {
        Item catalysts = ItemsRegistry.SOURCE_GEM.get().asItem();
        String normalizedId = generateNormalizedId(input);
        if (model == 3 || model == 4) {
            ArsMeteorites.LOGGER.error(
                    "Unable to register meteorite type {}: Meteorite model {} requires layer information", normalizedId,
                    model);
            return;
        }
        int[] layer = { 0 };
        registerMeteoriteType(normalizedId, input, source, model, catalysts, meteorites, weights, layer);
    }

    public static void registerMeteoriteType(Item input, double source, int model, Block[] meteorites, int[] weights,
                                             int[] layer) {
        Item catalysts = ItemsRegistry.SOURCE_GEM.get().asItem();
        String normalizedId = generateNormalizedId(input);
        registerMeteoriteType(normalizedId, input, source, model, catalysts, meteorites, weights, layer);
    }

    public static void registerMeteoriteType(String id, Item input, double source, int model, Item catalysts,
                                             Block[] meteorites, int[] weights, int[] layer) {
        registerMeteoriteType(id, input, source, model, catalysts, meteorites, weights, layer, null);
    }

    private static void registerMeteoriteType(String id, Item input, double source, int model, Item catalysts,
                                              Block[] meteorites, int[] weights, int[] layer, @Nullable Identifier survey) {
        if (input == null || catalysts == null || !Double.isFinite(source) || source < 0
                || model < 0 || model > 4 || weights.length == 0 || weights.length != meteorites.length
                || Arrays.stream(meteorites).anyMatch(java.util.Objects::isNull)
                || Arrays.stream(weights).anyMatch(weight -> weight < 0)) {
            ArsMeteorites.LOGGER.error("Invalid meteorite recipe {}", id);
            return;
        }

        long weightSum = Arrays.stream(weights).asLongStream().sum();
        if (weightSum <= 0 || weightSum > Integer.MAX_VALUE) {
            ArsMeteorites.LOGGER.error("Invalid total weight for meteorite recipe {}", id);
            return;
        }
        int totalWeight = (int) weightSum;

        int[] newLayer;
        if (model == 3 || model == 4) {
            if (layer.length == 0 || layer.length % 2 != 0
                    || Arrays.stream(layer).anyMatch(value -> value <= 0)) {
                ArsMeteorites.LOGGER.error("Unable to register meteorite type {}: wrong level parameter", id);
                return;
            }

            int TotalLayers = layer.length / 2;

            if (Arrays.stream(layer, 0, TotalLayers).asLongStream().sum() > meteorites.length
                    || Arrays.stream(layer, TotalLayers, layer.length).asLongStream().sum() > Integer.MAX_VALUE) {
                ArsMeteorites.LOGGER.error(
                        "Invalid layer sizes or layer weights for meteorite recipe {}",
                        id);
                return;
            }

            int[] TotalMeteoritesWeights = new int[TotalLayers + 2];
            TotalMeteoritesWeights[TotalLayers] = TotalLayers;
            for (int i = 0; i < TotalLayers; i++) TotalMeteoritesWeights[TotalLayers + 1] += layer[TotalLayers + i];

            int k = 0;
            for (int i = 0; i < TotalLayers; i++) {
                for (int j = 0; j < layer[i]; j++) TotalMeteoritesWeights[i] += weights[k + j];
                if (TotalMeteoritesWeights[i] == 0) {
                    ArsMeteorites.LOGGER.error("Empty weighted layer for meteorite recipe {}", id);
                    return;
                }
                k += layer[i];
            }

            newLayer = IntStream.concat(Arrays.stream(layer), Arrays.stream(TotalMeteoritesWeights)).toArray();
        } else newLayer = layer;

        try {
            RecipeRegistry.registerMeteoriteType(
                    new RecipeRegistry.MeteoriteType(id, input, source, model, catalysts, meteorites, weights,
                            totalWeight, newLayer, survey));
        } catch (IllegalStateException e) {
            ArsMeteorites.LOGGER.error("Unable to register meteorite type {}", id);
        }
    }

    public static String generateNormalizedId(String itemId) {
        return itemId.replace(':', '-');
    }

    public static String generateNormalizedId(Item item) {
        if (item != null) {
            Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
            return itemId.getNamespace() + "-" + itemId.getPath();
        } else {
            return "default";
        }
    }
}
