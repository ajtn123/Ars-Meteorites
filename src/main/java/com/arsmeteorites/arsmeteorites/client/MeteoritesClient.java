package com.arsmeteorites.arsmeteorites.client;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.List;

@EventBusSubscriber(modid = ArsMeteorites.MOD_ID, value = Dist.CLIENT)
public final class MeteoritesClient {
    private MeteoritesClient() {}

    @SubscribeEvent
    public static void clearRecipes(ClientPlayerNetworkEvent.LoggingOut event) {
        RecipeRegistry.setClientRecipes(List.of());
    }
}
