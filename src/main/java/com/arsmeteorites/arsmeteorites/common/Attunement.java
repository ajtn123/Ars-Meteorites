// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A reusable recipe key. The same component is used by crafting, the pedestal and JEI. */
public final class Attunement extends Item {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ArsMeteorites.MOD_ID);
    public static final DeferredItem<Attunement> ITEM = ITEMS.registerItem("meteorite_attunement", Attunement::new);

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }

    private Attunement(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static ItemStack of(Item ingredient) {
        if (ingredient == Items.AIR) return ItemStack.EMPTY;
        var stack = new ItemStack(ITEM.get());
        var tag = new CompoundTag();
        tag.putString("meteorite", BuiltInRegistries.ITEM.getKey(ingredient).toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Item ingredient(ItemStack stack) {
        if (!stack.is(ITEM.get())) return Items.AIR;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Items.AIR;
        var id = Identifier.tryParse(data.copyTag().getStringOr("meteorite", ""));
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
    }

    @Override
    public Component getName(ItemStack stack) {
        var item = ingredient(stack);
        return item == Items.AIR ? super.getName(stack) :
                Component.translatable("item.arsmeteorites.attuned", item.getDefaultInstance().getHoverName());
    }
}
