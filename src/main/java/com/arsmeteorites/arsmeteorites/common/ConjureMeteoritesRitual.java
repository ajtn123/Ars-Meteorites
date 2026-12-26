// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry.MeteoriteType;
import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.api.util.SourceUtil;
import com.hollingsworth.arsnouveau.client.particle.ParticleColor;
import com.hollingsworth.arsnouveau.common.block.tile.ArcanePedestalTile;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

public class ConjureMeteoritesRitual extends AbstractRitual {
    private Identifier selector = Identifier.withDefaultNamespace("air");
    private @Nullable Identifier survey;
    private BlockPos center = BlockPos.ZERO;
    private int targetRadius;
    private int shell;
    private int cursor;
    private int shellBlock = -1;
    // -1 starts a new shell. Zero means the whole shell was paid for, even across chunk unloads.
    private long sourceDue = -1;
    private RitualBrazierTile owner;

    private @Nullable MeteoriteType selection() {
        boolean client = getWorld() != null && getWorld().isClientSide();
        for (var stack : getConsumedItems()) {
            var type = RecipeRegistry.getTypeByInput(stack.getItem(), client);
            if (type != null) return type;
        }
        return RecipeRegistry.getTypeByInput(Items.AIR, client);
    }

    private int count(Item item) {
        return itemConsumedCount(stack -> stack.is(item));
    }

    private int radius(MeteoriteType type) {
        return Math.min(MeteoriteRitualConfig.MAX_RADIUS.get(),
                MeteoriteRitualConfig.BASE_RADIUS.get() + count(type.consumeitem()));
    }

    @Override
    public boolean canConsumeItem(ItemStack stack) {
        Item item = stack.getItem();
        boolean client = getWorld() != null && getWorld().isClientSide();
        if (!RecipeRegistry.isItemCanConsume(item, client)) return false;
        if (RecipeRegistry.isOffsetPod(item)) return count(item) < 32;
        var type = selection();
        if (type != null && type.consumeitem() == item) {
            return radius(type) < MeteoriteRitualConfig.MAX_RADIUS.get();
        }
        return (type == null || type.input() == Items.AIR) && RecipeRegistry.getTypeByInput(item, client) != null;
    }

    private BlockPos destination(BlockPos marker, int radius) {
        int x = count(BlockRegistry.MENDOSTEEN_POD.get().asItem()) - count(BlockRegistry.BASTION_POD.get().asItem());
        int z = count(BlockRegistry.BOMBEGRANTE_POD.get().asItem()) - count(BlockRegistry.FROSTAYA_POD.get().asItem());
        return marker.offset(x, radius + 2, z);
    }

    @Override
    public boolean canStart(@Nullable Player player) {
        var level = getWorld();
        var marker = getPos();
        var type = selection();
        if (level == null || marker == null || type == null) return false;
        if (level.isOutsideBuildHeight(marker.getY() + 2 * radius(type) + 2)) return false;
        if (level instanceof ServerLevel server && !RecipeRegistry.mayPlace(server, marker,
                destination(marker, radius(type)), player == null ? null : player.getUUID())) return false;
        if (type.survey() == null) return true;

        // A reusable record on a touching pedestal works for manual and redstone starts alike.
        var record = type.surveyRecord();
        if (record.isEmpty()) return false;
        if (level instanceof ServerLevel server &&
                server.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, type.survey())) == null) return false;
        for (Direction side : Direction.values()) {
            var position = marker.relative(side);
            if (level.isLoaded(position) && level.getBlockEntity(position) instanceof ArcanePedestalTile pedestal &&
                    ItemStack.isSameItemSameComponents(record, pedestal.getStack())) return true;
        }
        return false;
    }

    @Override
    public List<String> getFormattedConsumedItems() {
        var lines = super.getFormattedConsumedItems();
        var type = selection();
        if (!isRunning() && type != null && type.survey() != null) {
            lines.add(Component.translatable("tooltip.arsmeteorites.survey", type.survey().toString()).getString());
        }
        return lines;
    }

    @Override
    public void onStart(@Nullable Player player) {
        if (!canStart(player)) return;
        super.onStart(player);
        if (!(getWorld() instanceof ServerLevel)) return;
        owner = tile;
        var type = Objects.requireNonNull(selection());
        selector = BuiltInRegistries.ITEM.getKey(type.input());
        survey = type.survey();
        targetRadius = radius(type);
        center = destination(owner.getBlockPos(), targetRadius);
        owner.setChanged();
    }

    @Override
    protected void tick() {
        if (!(getWorld() instanceof ServerLevel level)) return;
        var type = RecipeRegistry.getTypeByInput(BuiltInRegistries.ITEM.getValue(selector));
        if (type == null || !Objects.equals(survey, type.survey()) || targetRadius < 1 ||
                targetRadius > MeteoriteShell.MAX_RADIUS || shell < 0 || shell > targetRadius) {
            setFinished();
            return;
        }

        if (sourceDue < 0) sourceDue = MeteoriteShell.price(type.source(), shell);
        if (sourceDue > 0) {
            if (needsSourceNow() && level.getGameTime() % 10 != 0) return;
            int draw = (int) Math.min(sourceDue, MeteoriteShell.MAX_SOURCE);
            // A linked relay can draw from its own jars. Only the original brazier saves the job.
            if (SourceUtil.takeSourceMultiple(tile.getBlockPos(), level, 6, draw) == null) {
                if (!needsSourceNow()) setNeedsSource(true);
                return;
            }
            if (needsSourceNow()) setNeedsSource(false);
            sourceDue -= draw;
            owner.setChanged();
            if (sourceDue > 0) return;
        }

        int start = cursor;
        boolean done = placeBatch(level, type);
        if (cursor != start) owner.setChanged();
        if (!done) return;
        if (shell == targetRadius) {
            level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0f, 0.7f);
            setFinished();
        } else {
            shell++;
            cursor = 0;
            shellBlock = -1;
            sourceDue = -1;
        }
        owner.setChanged();
    }

    private boolean placeBatch(ServerLevel level, MeteoriteType type) {
        int start = 0;
        int length = type.meteorites().length;
        int weight = type.totalWeight();
        if (type.model() == 3 || type.model() == 4) {
            int[] layers = type.layer();
            int layer = MeteoriteShell.layer(layers, shell, targetRadius);
            for (int i = 0; i < layer; i++) start += layers[i];
            length = layers[layer];
            weight = layers[2 * layers[layers.length - 2] + layer];
        }
        if (shell == 0) shellBlock = 0;
        else if (shellBlock < 0 || shellBlock >= type.meteorites().length) {
            if (type.model() == 1) {
                int pick = (int) ((long) (shell - 1) * weight / targetRadius);
                shellBlock = select(type.weights(), start, length, pick);
            } else if (type.model() == 2 || type.model() == 4) {
                shellBlock = select(type.weights(), start, length, rand.nextInt(weight));
            }
        }

        int layerStart = start;
        int layerLength = length;
        int layerWeight = weight;
        int next = MeteoriteShell.advance(shell, cursor, (x, y, z) -> {
            var pos = center.offset(x, y, z);
            if (!RecipeRegistry.mayPlace(level, owner.getBlockPos(), pos, playerUUID)) return true;
            if (!level.isLoaded(pos)) return false;
            var existing = level.getBlockState(pos);
            if (!existing.isAir() && !canClear(level, pos, existing)) return true;
            int choice = shellBlock >= 0 ? shellBlock :
                    select(type.weights(), layerStart, layerLength, rand.nextInt(layerWeight));
            Block block = type.meteorites()[choice];
            if (block != Blocks.AIR) {
                level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            return true;
        });
        if (next < 0) return true;
        cursor = next;
        return false;
    }

    private static boolean canClear(ServerLevel level, BlockPos pos, BlockState state) {
        if (!MeteoriteRitualConfig.METEORITR_WAY.get() || state.hasBlockEntity() || state.is(BlockTags.WITHER_IMMUNE)
                || state.getDestroySpeed(level, pos) < 0) return false;
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) ||
                state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.END_STONE);
    }

    private static int select(int[] weights, int start, int length, int pick) {
        for (int i = start; i < start + length; i++) {
            pick -= weights[i];
            if (pick < 0) return i;
        }
        throw new IllegalStateException("Invalid meteorite palette weights");
    }

    @Override
    public void write(ValueOutput output) {
        super.write(output);
        if (playerUUID != null) output.store("meteorite_initiator", UUIDUtil.CODEC, playerUUID);
        output.store("meteorite_input", Identifier.CODEC, selector);
        if (survey != null) output.store("meteorite_survey", Identifier.CODEC, survey);
        output.store("meteorite_center", BlockPos.CODEC, center);
        output.putInt("meteorite_target_radius", targetRadius);
        output.putInt("meteorite_current_radius", shell);
        output.putInt("meteorite_cursor", cursor);
        output.putInt("meteorite_shell_block", shellBlock);
        output.putLong("meteorite_source_due", sourceDue);
    }

    @Override
    public void read(ValueInput input) {
        super.read(input);
        owner = tile;
        playerUUID = input.read("meteorite_initiator", UUIDUtil.CODEC).orElse(null);
        selector = input.read("meteorite_input", Identifier.CODEC).orElse(Identifier.withDefaultNamespace("air"));
        survey = input.read("meteorite_survey", Identifier.CODEC).orElse(null);
        center = input.read("meteorite_center", BlockPos.CODEC).orElse(BlockPos.ZERO);
        targetRadius = input.getIntOr("meteorite_target_radius", 0);
        shell = input.getIntOr("meteorite_current_radius", 0);
        cursor = Math.max(0, input.getIntOr("meteorite_cursor", 0));
        shellBlock = input.getIntOr("meteorite_shell_block", -1);
        sourceDue = input.getLongOr("meteorite_source_due", -1);
    }

    @Override
    public Identifier getRegistryName() {
        return Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, "ritual_conjure_meteorites");
    }

    @Override
    public ParticleColor getCenterColor() {
        return new ParticleColor(255, 100, 0);
    }

    @Override
    public String getLangName() {
        return "arsmeteorites.ritual_conjure_meteorites";
    }

    @Override
    public String getLangDescription() {
        return "arsmeteorites.ritual_desc.ritual_conjure_meteorites";
    }

    @Override
    public int getParticleIntensity() {
        return 10;
    }

    @Override
    @Deprecated(since = "4.11.0", forRemoval = true)
    public boolean canBeTraded() {
        return false;
    }
}
