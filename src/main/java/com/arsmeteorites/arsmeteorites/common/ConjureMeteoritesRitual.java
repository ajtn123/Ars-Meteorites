// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.ArrayLayout.Settings;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Shape;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry.MeteoriteType;
import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.api.util.SourceUtil;
import com.hollingsworth.arsnouveau.client.particle.ParticleColor;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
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

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

public class ConjureMeteoritesRitual extends AbstractRitual {
    private static final Map<MinecraftServer, FormationBudget> BUDGETS = new WeakHashMap<>();
    private Identifier selector = Identifier.withDefaultNamespace("air");
    private @Nullable Identifier survey;
    private BlockPos center = BlockPos.ZERO;
    private RitualBrazierTile owner;
    private Settings active;
    private int retry;
    private int drawLimit = Integer.MAX_VALUE;
    private int signature;
    private MeteoriteType verified;
    MeteoriteJob job;
    String waiting = "";

    // Outside the pack, direct selectors and offset fruit still work without a GT dependency.
    Item offering() {
        if (!RecipeRegistry.production()) {
            boolean client = getWorld() != null && getWorld().isClientSide();
            for (var stack : getConsumedItems()) {
                if (RecipeRegistry.getTypeByInput(stack.getItem(), client) != null) return stack.getItem();
            }
        }
        return Items.AIR;
    }

    private int count(Item item) {
        return itemConsumedCount(stack -> stack.is(item));
    }

    @Override
    public boolean canConsumeItem(ItemStack stack) {
        var item = stack.getItem();
        if (!RecipeRegistry.isItemCanConsume(item, getWorld() != null && getWorld().isClientSide())) return false;
        return RecipeRegistry.isOffsetPod(item) ? count(item) < MeteoriteArray.REACH : offering() == Items.AIR;
    }

    Settings settings() {
        var base = ArrayControls.settings(owner == null ? tile : owner);
        if (RecipeRegistry.production()) return base;
        int x = count(BlockRegistry.MENDOSTEEN_POD.get().asItem()) - count(BlockRegistry.BASTION_POD.get().asItem());
        int z = count(BlockRegistry.BOMBEGRANTE_POD.get().asItem()) - count(BlockRegistry.FROSTAYA_POD.get().asItem());
        return new Settings(base.size(), x, z, "");
    }

    @Override
    public boolean canStart(@Nullable Player player) {
        return tile != null && !isRunning() && !isDone() &&
                ArrayLayout.inspect(tile, settings(), player == null ? null : player.getUUID(), offering()).issue().isEmpty();
    }

    @Override
    public void onStart(@Nullable Player player) {
        if (tile == null || isRunning() || isDone() || !(getWorld() instanceof ServerLevel)) return;
        var settings = settings();
        var layout = ArrayLayout.inspect(tile, settings, player == null ? null : player.getUUID(), offering());
        var type = layout.type();
        if (type == null || !layout.issue().isEmpty()) return;
        int low = settings.minimum(), high = settings.maximum();
        var size = settings.size();
        int radius = size.radius(low, high, rand.nextInt(size.tickets(low, high)));
        super.onStart(player);
        owner = tile;
        selector = BuiltInRegistries.ITEM.getKey(type.input());
        survey = type.survey();
        signature = type.signature();
        verified = type;
        center = settings.destination(owner.getBlockPos(), radius);
        active = new Settings(size, settings.x(), settings.z(), selector.toString());
        job = new MeteoriteJob(radius, Shape.select(rand.nextInt(100)), rand.nextLong(), type.source(), type.industrial());
        owner.updateBlock();
    }

    void describe(net.minecraft.nbt.CompoundTag data) {
        data.putString("focus", selector.toString());
        data.putLong("center", center.asLong());
        if (survey != null) data.putString("survey", survey.toString());
    }

    private void waitFor(String reason, int now) {
        waiting = reason;
        retry = now + 10;
    }

    @Override
    protected void tick() {
        if (!(getWorld() instanceof ServerLevel level)) return;
        if (owner == null || job == null || job.done()) {
            setFinished();
            return;
        }
        int now = level.getServer().getTickCount();
        if (retry > now) return;
        var type = RecipeRegistry.getTypeByInput(BuiltInRegistries.ITEM.getValue(selector));
        if (type == null || job.rate != type.source() || job.industrial != type.industrial() ||
                !Objects.equals(survey, type.survey()) ||
                (verified != type && signature != type.signature())) {
            waitFor("recipe", now);
            return;
        }
        verified = type;
        var tier = ArrayLayout.tier(level, owner.getBlockPos());
        if (!tier.supports(active.size())) {
            waitFor("tier", now);
            return;
        }
        var budget = BUDGETS.computeIfAbsent(level.getServer(), key -> new FormationBudget());
        long due = job.due();
        var slice = budget.take(now, tier.sites, due > 0);
        if (due > 0 ? !slice.draw() : slice.sites() == 0) return;
        // Recheck the live equipment before each payment or placement batch, even between shell boundaries.
        if (RecipeRegistry.production()) {
            var layout = ArrayLayout.inspect(owner, active, playerUUID, Items.AIR, tier);
            if (!layout.issue().isEmpty()) {
                waitFor(layout.issue(), now);
                return;
            }
        }
        if (due > 0) {
            int draw = (int) Math.min(due, Math.min(drawLimit, tier.source));
            // The relay can supply Source. Only the original brazier owns and saves the cast.
            if (SourceUtil.takeSourceMultiple(tile.getBlockPos(), level, 6, draw) == null) {
                drawLimit = Math.max(1, draw / 2);
                if (!needsSourceNow()) setNeedsSource(true);
                waitFor("source", now);
                return;
            }
            if (needsSourceNow()) setNeedsSource(false);
            if (draw >= drawLimit) drawLimit = Math.min(tier.source, draw * 2);
            else if (due <= draw) drawLimit = Integer.MAX_VALUE;
            job.pay(draw);
            owner.setChanged();
            waiting = "";
            return;
        }
        waiting = "";
        int start = job.cursor;
        int shell = job.shell;
        placeBatch(level, type, slice, now);
        if (start != job.cursor || shell != job.shell) owner.setChanged();
        if (job.done()) {
            level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0f, 0.7f);
            setFinished();
            owner.updateBlock();
        }
    }

    private void placeBatch(ServerLevel level, MeteoriteType type, FormationBudget.Slice slice, int now) {
        int shell = job.shell;
        boolean industrial = job.industrial;
        int[] layers = type.layer();
        int first = 0;
        int length = type.meteorites().length;
        int weight = type.totalWeight();
        if (type.model() == 3 || type.model() == 4) {
            int layer = industrial ? 0 : MeteoriteShell.layer(layers, shell, job.radius);
            for (int i = 0; i < layer; i++) first += layers[i];
            length = layers[layer];
            weight = layers[2 * layers[layers.length - 2] + layer];
        }
        int fixed = switch (type.model()) {
            case 1 -> shell == 0 ? 0 : select(type.weights(), first, length, (int) ((long) (shell - 1) * weight / job.radius));
            case 2, 4 -> select(type.weights(), first, length, job.pick(-shell - 1, weight));
            default -> -1;
        };
        int start = first, count = length, total = weight;
        job.advance(slice.sites(), slice.columns(), (x, y, z) -> {
            var pos = center.offset(x, y, z);
            if (!RecipeRegistry.mayPlace(level, owner.getBlockPos(), pos, playerUUID)) return true;
            if (!level.isLoaded(pos)) {
                waitFor("chunk", now);
                return false;
            }
            var existing = level.getBlockState(pos);
            if (!existing.isAir() && !canClear(level, pos, existing)) return true;
            int choice = shell == 0 || industrial && !job.oreRoll() ? 0 : fixed >= 0 ? fixed :
                    select(type.weights(), start, count, job.pick(job.visited(), total));
            Block block = type.meteorites()[choice];
            if (block != Blocks.AIR && level.setBlock(pos, block.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) job.placed++;
            return true;
        });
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
        if (job == null) return;
        if (playerUUID != null) output.store("meteorite_initiator", UUIDUtil.CODEC, playerUUID);
        output.store("meteorite_input", Identifier.CODEC, selector);
        if (survey != null) output.store("meteorite_survey", Identifier.CODEC, survey);
        output.store("meteorite_center", BlockPos.CODEC, center);
        output.putInt("meteorite_signature", signature);
        output.putInt("meteorite_radius", job.radius);
        output.putInt("meteorite_shape", job.shape.ordinal());
        output.putLong("meteorite_seed", job.seed);
        output.putDouble("meteorite_rate", job.rate);
        output.putBoolean("meteorite_industrial", job.industrial);
        output.putInt("meteorite_shell", job.shell);
        output.putInt("meteorite_cursor", job.cursor);
        output.putInt("meteorite_rank", job.rank);
        output.putInt("meteorite_placed", job.placed);
        output.putLong("meteorite_paid", job.paid);
    }

    @Override
    public void read(ValueInput input) {
        super.read(input);
        owner = tile;
        if (!isRunning()) return;
        playerUUID = input.read("meteorite_initiator", UUIDUtil.CODEC).orElse(null);
        selector = input.read("meteorite_input", Identifier.CODEC).orElse(null);
        survey = input.read("meteorite_survey", Identifier.CODEC).orElse(null);
        center = input.read("meteorite_center", BlockPos.CODEC).orElse(null);
        signature = input.getIntOr("meteorite_signature", 0);
        int radius = input.getIntOr("meteorite_radius", 0);
        int shape = input.getIntOr("meteorite_shape", -1);
        double rate = input.getDoubleOr("meteorite_rate", -1);
        if (owner == null || selector == null || center == null || radius < MeteoriteArray.MIN_RADIUS ||
                radius > MeteoriteArray.MAX_RADIUS || shape < 0 || shape >= Shape.values().length ||
                !Double.isFinite(rate) || rate < 0 || center.getY() != owner.getBlockPos().getY() + radius + 2 ||
                Math.abs((long) center.getX() - owner.getBlockPos().getX()) > MeteoriteArray.REACH ||
                Math.abs((long) center.getZ() - owner.getBlockPos().getZ()) > MeteoriteArray.REACH) {
            setFinished();
            return;
        }
        active = new Settings(MeteoriteArray.Size.forRadius(radius), center.getX() - owner.getBlockPos().getX(),
                center.getZ() - owner.getBlockPos().getZ(), selector.toString());
        job = new MeteoriteJob(radius, Shape.values()[shape], input.getLongOr("meteorite_seed", 0), rate,
                input.getBooleanOr("meteorite_industrial", false));
        job.shell = input.getIntOr("meteorite_shell", 0);
        job.cursor = input.getIntOr("meteorite_cursor", 0);
        job.rank = input.getIntOr("meteorite_rank", 0);
        job.placed = input.getIntOr("meteorite_placed", 0);
        job.paid = input.getLongOr("meteorite_paid", 0);
        int width = 2 * radius + 1;
        if (job.shell < 0 || job.done() || job.cursor < 0 || job.cursor >= width * width * width ||
                job.rank < 0 || job.rank > job.body.sites(job.shell) || job.placed < 0 || job.placed > job.visited() ||
                job.paid < 0 || job.due() < 0 || (job.cursor != 0 && job.due() != 0)) setFinished();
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
    public String getDescriptionKey() {
        return RecipeRegistry.production() ? super.getDescriptionKey() : "arsmeteorites.ritual_desc.basic";
    }

    @Override
    public String getLangDescription() {
        return getDescriptionKey();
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
