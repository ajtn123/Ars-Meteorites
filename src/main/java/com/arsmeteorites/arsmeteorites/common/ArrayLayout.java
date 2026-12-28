// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Size;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Tier;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry.MeteoriteType;
import com.hollingsworth.arsnouveau.common.block.tile.ArcanePedestalTile;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Inspect the actual pedestals on both manual and automated starts. Never load a neighbouring chunk. */
record ArrayLayout(Tier tier, @Nullable MeteoriteType type, String issue) {
    record Settings(Size size, int x, int z, String focus) {
        static final Settings DEFAULT = new Settings(Size.VERY_SMALL, 0, 0, "");
        private static final Codec<Integer> OFFSET = Codec.intRange(-MeteoriteArray.REACH, MeteoriteArray.REACH);
        static final MapCodec<Settings> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(0, Size.values().length - 1).fieldOf("size").forGetter(s -> s.size.ordinal()),
                OFFSET.fieldOf("x").forGetter(Settings::x), OFFSET.fieldOf("z").forGetter(Settings::z),
                Codec.STRING.fieldOf("focus").forGetter(Settings::focus)
        ).apply(i, (index, x, z, focus) -> new Settings(Size.values()[index], x, z, focus)));

        BlockPos destination(BlockPos brazier, int radius) {
            return brazier.offset(x, radius + 2, z);
        }

        int maximum() {
            return Math.min(size.max, MeteoriteRitualConfig.MAX_RADIUS.get());
        }

        int minimum() {
            return Math.max(size.min, MeteoriteRitualConfig.BASE_RADIUS.get());
        }
    }

    static ItemStack pedestal(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(BlockRegistry.ARCANE_PEDESTAL.get()) &&
                level.getBlockEntity(pos) instanceof ArcanePedestalTile tile ? tile.getStack() : ItemStack.EMPTY;
    }

    private static Tier pylon(Level level, BlockPos anchor, Direction direction) {
        return RecipeRegistry.pylon(pedestal(level, anchor.relative(direction, MeteoriteArray.PYLON_DISTANCE)));
    }

    static Tier tier(Level level, BlockPos pos) {
        return Tier.weakest(pylon(level, pos, Direction.NORTH), pylon(level, pos, Direction.EAST),
                pylon(level, pos, Direction.SOUTH), pylon(level, pos, Direction.WEST));
    }

    static ArrayLayout inspect(RitualBrazierTile brazier, Settings settings, @Nullable UUID operator, Item offering) {
        var level = brazier.getLevel();
        if (level == null) return new ArrayLayout(Tier.BASIC, null, "chunk");
        return inspect(brazier, settings, operator, offering, tier(level, brazier.getBlockPos()));
    }

    static ArrayLayout inspect(RitualBrazierTile brazier, Settings settings, @Nullable UUID operator, Item offering,
                               Tier tier) {
        var level = brazier.getLevel();
        var pos = brazier.getBlockPos();
        Item input = offering;
        if (RecipeRegistry.production()) {
            for (Direction direction : Direction.values()) {
                var at = pos.relative(direction);
                if (level.isOutsideBuildHeight(at)) continue;
                if (!level.isLoaded(at)) return new ArrayLayout(tier, null, "chunk");
                var stack = pedestal(level, at);
                if (!stack.is(Attunement.ITEM.get())) continue;
                if (level instanceof ServerLevel server && !RecipeRegistry.mayPlace(server, pos, at, operator))
                    return new ArrayLayout(tier, null, "protected");
                if (input != Items.AIR) return new ArrayLayout(tier, null, "duplicate");
                input = Attunement.ingredient(stack);
                if (input == Items.AIR) return new ArrayLayout(tier, null, "focus");
            }
        }
        var type = RecipeRegistry.getTypeByInput(input, level.isClientSide());
        if (type == null) return new ArrayLayout(tier, null, "focus");
        if (!settings.focus().isEmpty() && !settings.focus().equals(BuiltInRegistries.ITEM.getKey(input).toString()))
            return new ArrayLayout(tier, type, "changed");
        if (!tier.supports(settings.size()) || settings.minimum() > settings.maximum())
            return new ArrayLayout(tier, type, "tier");
        int max = settings.maximum();
        if (level.isOutsideBuildHeight(pos.getY() + 2 * max + 2)) return new ArrayLayout(tier, type, "height");
        if (level instanceof ServerLevel server) {
            if (!RecipeRegistry.mayPlace(server, pos, pos, operator) ||
                    !RecipeRegistry.mayPlace(server, pos, settings.destination(pos, max), operator))
                return new ArrayLayout(tier, type, "protected");
            for (var side : Direction.Plane.HORIZONTAL) {
                if (tier != Tier.BASIC && !RecipeRegistry.mayPlace(server, pos,
                        pos.relative(side, MeteoriteArray.PYLON_DISTANCE), operator))
                    return new ArrayLayout(tier, type, "protected");
            }
        }
        if (type.survey() != null) {
            var proof = type.surveyRecord();
            if (proof.isEmpty() || level instanceof ServerLevel server &&
                    server.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, type.survey())) == null)
                return new ArrayLayout(tier, type, "survey");
            boolean matched = false;
            for (Direction direction : Direction.values()) {
                var at = pos.relative(direction);
                if (ItemStack.isSameItemSameComponents(proof, pedestal(level, at)) &&
                        (!(level instanceof ServerLevel server) || RecipeRegistry.mayPlace(server, pos, at, operator))) {
                    matched = true;
                    break;
                }
            }
            if (!matched) return new ArrayLayout(tier, type, "survey");
        }
        return new ArrayLayout(tier, type, "");
    }

    String selector() {
        return type == null ? "" : BuiltInRegistries.ITEM.getKey(type.input()).toString();
    }
}
