package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.recipe.builder.MeteoriteRegistryHelper;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;

import java.util.*;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import static com.arsmeteorites.arsmeteorites.common.recipe.BasicFormula.BasicFormulaRegistration;
import static com.arsmeteorites.arsmeteorites.common.recipe.LinkageFormula.LinkageFormulaRegistration;

@EventBusSubscriber(modid = ArsMeteorites.MOD_ID)
public class RecipeRegistry {

    public record MeteoriteType(String id, Item input, double source, int model, Item consumeitem, Block[] meteorites,
                                int[] weights, int totalWeight, int[] layer) {}

    private static volatile Map<Item, MeteoriteType> serverRecipes = Map.of();
    private static final Map<Item, MeteoriteType> registeredRecipes = new LinkedHashMap<>();
    private static Map<Item, MeteoriteType> reloadingRecipes;
    private static Map<Item, MeteoriteType> clientRecipes = Map.of();
    private static Consumer<List<MeteoriteType>> clientListener = recipes -> {};

    public static Collection<MeteoriteType> getAllTypes() {
        return List.copyOf(serverRecipes.values());
    }

    @Nullable
    public static MeteoriteType getTypeByInput(Item input) {
        return serverRecipes.get(input);
    }

    public static boolean isItemCanConsume(Item targetItem) {
        return isItemCanConsume(targetItem, false);
    }

    public static boolean isItemCanConsume(Item targetItem, boolean client) {
        var recipes = client ? clientRecipes : serverRecipes;
        return recipes.containsKey(targetItem) ||
                recipes.values().stream().anyMatch(type -> targetItem.equals(type.consumeitem())) ||
                targetItem == BlockRegistry.MENDOSTEEN_POD.get().asItem() ||
                targetItem == BlockRegistry.BASTION_POD.get().asItem() ||
                targetItem == BlockRegistry.FROSTAYA_POD.get().asItem() ||
                targetItem == BlockRegistry.BOMBEGRANTE_POD.get().asItem();
    }

    public static synchronized void registerMeteoriteType(MeteoriteType type) {
        if (reloadingRecipes != null) {
            reloadingRecipes.put(type.input(), type);
            return;
        }
        registeredRecipes.put(type.input(), type);
        var updated = new LinkedHashMap<>(serverRecipes);
        updated.put(type.input(), type);
        serverRecipes = Collections.unmodifiableMap(updated);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, "meteorite_recipes"), new MeteoriteRegistryHelper());
    }

    @SubscribeEvent
    public static void syncRecipes(OnDatapackSyncEvent event) {
        var packet = new MeteoriteRecipeSync(List.copyOf(getAllTypes()));
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, packet));
    }

    public static List<MeteoriteType> getClientRecipes() {
        return List.copyOf(clientRecipes.values());
    }

    public static void setClientRecipeListener(Consumer<List<MeteoriteType>> listener) {
        clientListener = listener;
    }

    public static void setClientRecipes(List<MeteoriteType> recipes) {
        var byInput = new LinkedHashMap<Item, MeteoriteType>();
        recipes.forEach(recipe -> byInput.put(recipe.input(), recipe));
        clientRecipes = byInput;
        clientListener.accept(recipes);
    }

    public static synchronized void reloadRecipes(Runnable dataRecipes) {
        reloadingRecipes = new LinkedHashMap<>();
        try {
            if (MeteoriteRitualConfig.ENABLE_RECIPE.get()) {
                BasicFormulaRegistration();
                LinkageFormulaRegistration();
            }
            dataRecipes.run();
            reloadingRecipes.putAll(registeredRecipes);
            serverRecipes = Collections.unmodifiableMap(reloadingRecipes);
        } finally {
            reloadingRecipes = null;
        }
    }
}
