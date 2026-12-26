package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry.MeteoriteType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

public record MeteoriteRecipeSync(List<MeteoriteType> recipes) implements CustomPacketPayload {
    public static final Type<MeteoriteRecipeSync> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, "meteorite_recipes"));
    private static final StreamCodec<RegistryFriendlyByteBuf, MeteoriteRecipeSync> CODEC =
            StreamCodec.ofMember(MeteoriteRecipeSync::write, MeteoriteRecipeSync::read);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC,
                (packet, context) -> RecipeRegistry.setClientRecipes(packet.recipes()));
    }

    @Override
    public Type<MeteoriteRecipeSync> type() {
        return TYPE;
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeCollection(recipes, (out, recipe) -> {
            out.writeUtf(recipe.id());
            out.writeIdentifier(BuiltInRegistries.ITEM.getKey(recipe.input()));
            out.writeDouble(recipe.source());
            out.writeVarInt(recipe.model());
            out.writeIdentifier(BuiltInRegistries.ITEM.getKey(recipe.consumeitem()));
            out.writeCollection(List.of(recipe.meteorites()), (target, block) ->
                    target.writeIdentifier(BuiltInRegistries.BLOCK.getKey(block)));
            out.writeVarIntArray(recipe.weights());
            out.writeVarInt(recipe.totalWeight());
            out.writeVarIntArray(recipe.layer());
            out.writeBoolean(recipe.survey() != null);
            if (recipe.survey() != null) out.writeIdentifier(recipe.survey());
        });
    }

    private static MeteoriteRecipeSync read(RegistryFriendlyByteBuf buffer) {
        List<MeteoriteType> recipes = buffer.readCollection(ArrayList::new, in -> {
            String id = in.readUtf();
            var input = BuiltInRegistries.ITEM.getValue(in.readIdentifier());
            double source = in.readDouble();
            int model = in.readVarInt();
            var catalyst = BuiltInRegistries.ITEM.getValue(in.readIdentifier());
            var blocks = in.readCollection(ArrayList::new, sourceBuffer ->
                    BuiltInRegistries.BLOCK.getValue(sourceBuffer.readIdentifier()));
            return new MeteoriteType(id, input, source, model, catalyst, blocks.toArray(Block[]::new),
                    in.readVarIntArray(), in.readVarInt(), in.readVarIntArray(),
                    in.readBoolean() ? in.readIdentifier() : null);
        });
        return new MeteoriteRecipeSync(recipes);
    }
}
