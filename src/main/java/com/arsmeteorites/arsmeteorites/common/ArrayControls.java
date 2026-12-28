// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.ArsMeteorites;
import com.arsmeteorites.arsmeteorites.MeteoriteRitualConfig;
import com.arsmeteorites.arsmeteorites.common.ArrayLayout.Settings;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Size;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.common.items.RitualTablet;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** The player only sends settings. The server owns the brazier, available equipment and outcome. */
public final class ArrayControls {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ArsMeteorites.MOD_ID);
    private static final Supplier<AttachmentType<Settings>> SETTINGS = ATTACHMENTS.register("array",
            () -> AttachmentType.builder(() -> Settings.DEFAULT).serialize(Settings.CODEC).build());
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static final Identifier TABLET = id("ritual_conjure_meteorites");

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ArsMeteorites.MOD_ID, path);
    }

    private ArrayControls() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener(ArrayControls::network);
        bus.addListener(ArrayControls::setup);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ArrayControls::click);
    }

    static Settings settings(RitualBrazierTile tile) {
        var value = tile.getExistingDataOrNull(SETTINGS);
        return value == null ? Settings.DEFAULT : value;
    }

    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            var tablet = ArsMeteorites.getItem(TABLET);
            if (tablet == null) throw new IllegalStateException("Missing meteorite tablet");
            DispenserBlock.registerBehavior(tablet, new OptionalDispenseItemBehavior() {
                @Override
                protected ItemStack execute(BlockSource from, ItemStack stack) {
                    var level = from.level();
                    var pos = from.pos().relative(from.state().getValue(DispenserBlock.FACING));
                    setSuccess(false);
                    if (!level.isLoaded(pos)) return stack;
                    if (!level.getBlockState(pos).is(BlockRegistry.RITUAL_BLOCK.get())) {
                        setSuccess(true);
                        return super.execute(from, stack);
                    }
                    if (!(level.getBlockEntity(pos) instanceof RitualBrazierTile tile) || tile.ritual != null ||
                            (RecipeRegistry.production() && settings(tile).focus().isEmpty()) ||
                            !RecipeRegistry.mayPlace(level, from.pos(), pos, null) ||
                            !ArrayLayout.inspect(tile, settings(tile), null, Items.AIR).issue().isEmpty()) return stack;
                    tile.setRitual(TABLET);
                    stack.shrink(1);
                    tile.startRitual(null);
                    setSuccess(true);
                    return stack;
                }
            });
        });
    }

    private static final class Session {
        final UUID token = UUID.randomUUID();
        final GlobalPos anchor;
        int lastRefresh = Integer.MIN_VALUE;
        int lastEdit = Integer.MIN_VALUE;
        String viewedFocus = "";

        Session(GlobalPos anchor) {
            this.anchor = anchor;
        }
    }

    public enum Action { REFRESH, SAVE, START }

    public record Request(UUID token, Action action, Size size, int x, int z) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(id("array_order"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
                StreamCodec.ofMember(Request::write, Request::new);

        private Request(RegistryFriendlyByteBuf buf) {
            this(buf.readUUID(), buf.readEnum(Action.class), buf.readEnum(Size.class), buf.readVarInt(), buf.readVarInt());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUUID(token);
            buf.writeEnum(action);
            buf.writeEnum(size);
            buf.writeVarInt(x);
            buf.writeVarInt(z);
        }

        @Override public Type<Request> type() { return TYPE; }
    }

    private record View(CompoundTag data) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(id("array_view"));
        @Override public Type<View> type() { return TYPE; }
    }

    private static void network(RegisterPayloadHandlersEvent event) {
        var network = event.registrar("1");
        network.playToServer(Request.TYPE, Request.CODEC,
                (packet, context) -> handle((ServerPlayer) context.player(), packet));
        network.playToClient(View.TYPE, ByteBufCodecs.COMPOUND_TAG.map(View::new, View::data),
                (packet, context) -> context.enqueueWork(() ->
                        com.arsmeteorites.arsmeteorites.client.ArrayScreen.open(packet.data)));
    }

    private static void click(PlayerInteractEvent.RightClickBlock event) {
        var level = event.getLevel();
        var pos = event.getPos();
        boolean tablet = event.getItemStack().getItem() instanceof RitualTablet;
        boolean compass = event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().is(Items.COMPASS) &&
                RecipeRegistry.production();
        if ((!tablet && !compass) || !level.getBlockState(pos).is(BlockRegistry.RITUAL_BLOCK.get()) ||
                !(level.getBlockEntity(pos) instanceof RitualBrazierTile tile)) return;
        if (tablet && tile.ritual instanceof ConjureMeteoritesRitual && tile.ritual.isRunning()) {
            // Ars normally accepts a replacement tablet for running rituals. Never discard a paid cast.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (!compass) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player && player.mayBuild() && !player.isSpectator() &&
                RecipeRegistry.mayPlace(player.level(), pos, pos, player.getUUID())) {
            var session = new Session(GlobalPos.of(level.dimension(), pos.immutable()));
            SESSIONS.put(player, session);
            send(player, session, tile, false, "");
        }
    }

    private static void handle(ServerPlayer player, Request packet) {
        var session = SESSIONS.get(player);
        var level = player.level();
        if (session == null || !session.token.equals(packet.token) || session.anchor.dimension() != level.dimension() ||
                !player.getMainHandItem().is(Items.COMPASS) || !player.mayBuild() || player.isSpectator()) return;
        var pos = session.anchor.pos();
        if (!player.blockPosition().closerThan(pos, 7) || !level.isLoaded(pos) ||
                !level.getBlockState(pos).is(BlockRegistry.RITUAL_BLOCK.get()) ||
                !(level.getBlockEntity(pos) instanceof RitualBrazierTile tile) ||
                !RecipeRegistry.mayPlace(level, pos, pos, player.getUUID())) return;
        int now = level.getServer().getTickCount();
        if (packet.action == Action.REFRESH) {
            if (session.lastRefresh > now - 8) return;
            session.lastRefresh = now;
            send(player, session, tile, true, "");
            return;
        }
        if (session.lastEdit == now) return;
        session.lastEdit = now;
        String error = configure(tile, player, packet.size, packet.x, packet.z, session.viewedFocus,
                packet.action == Action.START);
        send(player, session, tile, false, error);
    }

    /** Check the indicated recipe against the current pedestals before committing the whole setup. */
    public static String configure(RitualBrazierTile tile, ServerPlayer player, Size size, int x, int z,
                                   String expected, boolean start) {
        int reach = MeteoriteArray.REACH;
        var pos = tile.getBlockPos();
        if (x < -reach || x > reach || z < -reach || z > reach || tile.getLevel() != player.level() ||
                !player.blockPosition().closerThan(pos, 7) || !player.getMainHandItem().is(Items.COMPASS) ||
                !player.mayBuild() || player.isSpectator()) return "protected";
        if (tile.ritual != null && (tile.ritual.isRunning() || !(tile.ritual instanceof ConjureMeteoritesRitual)))
            return "busy";
        if (start && tile.ritual == null) return "tablet";
        if (start && tile.isOff) return "off";
        var layout = ArrayLayout.inspect(tile, new Settings(size, x, z, ""), player.getUUID(), Items.AIR);
        if (!layout.issue().isEmpty()) return layout.issue();
        if (!expected.equals(layout.selector())) return "changed";
        tile.setData(SETTINGS, new Settings(size, x, z, layout.selector()));
        tile.setChanged();
        if (start) tile.startRitual(player);
        return "";
    }

    private static void send(ServerPlayer player, Session session, RitualBrazierTile tile, boolean refresh, String error) {
        var settings = settings(tile);
        var layout = ArrayLayout.inspect(tile, settings, player.getUUID(), Items.AIR);
        var data = new CompoundTag();
        data.putString("token", session.token.toString());
        data.putBoolean("refresh", refresh);
        data.putInt("tier", layout.tier().ordinal());
        data.putInt("size", settings.size().ordinal());
        data.putInt("low", MeteoriteRitualConfig.BASE_RADIUS.get());
        data.putInt("high", MeteoriteRitualConfig.MAX_RADIUS.get());
        data.putInt("x", settings.x());
        data.putInt("z", settings.z());
        data.putLong("anchor", tile.getBlockPos().asLong());
        session.viewedFocus = layout.selector();
        data.putString("focus", session.viewedFocus);
        data.putString("error", error);
        data.putString("issue", layout.issue());
        if (layout.type() != null) {
            data.putDouble("rate", layout.type().source());
            if (layout.type().survey() != null) data.putString("survey", layout.type().survey().toString());
        }
        data.putBoolean("off", tile.isOff);
        data.putBoolean("tablet", tile.ritual instanceof ConjureMeteoritesRitual);
        data.putBoolean("busy", tile.ritual != null && !(tile.ritual instanceof ConjureMeteoritesRitual));
        if (tile.ritual instanceof ConjureMeteoritesRitual ritual && ritual.job != null && ritual.isRunning()) {
            var job = ritual.job;
            data.putInt("radius", job.radius);
            data.putString("shape", job.shape.key());
            data.putLong("paid", job.paid);
            data.putLong("cost", job.cost());
            data.putInt("visited", job.visited());
            data.putInt("placed", job.placed);
            data.putInt("volume", job.body.volume());
            data.putString("issue", ritual.waiting);
            ritual.describe(data);
        }
        PacketDistributor.sendToPlayer(player, new View(data));
    }
}
