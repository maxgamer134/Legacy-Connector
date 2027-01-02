package org.kylebeep.legacyconnector.v1_20_1.migrate;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Hand-written adapters (facades) for removed or reshaped Minecraft/Forge members that mods call at load or run time (worker G10, 1.20.1 mods on
 * 1.21.1). Reached from {@code mc-calls.tsv} and {@code forge-call-rewrites.tsv}.
 */
public final class FacadeCompat {
    private FacadeCompat() {
    }

    // ---- CauldronInteraction.fillBucket / emptyBucket: ItemInteractionResult now ------------------------------------------------------------

    /** 1.20.1 {@code CauldronInteraction.fillBucket(...)}: same parameters, but 1.21.1 answers an {@code ItemInteractionResult}; mapped back to the old result. */
    public static InteractionResult fillBucket(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack bucket,
            ItemStack filled, Predicate<BlockState> canFill, SoundEvent sound) {
        return Round9Compat.cauldronResult(CauldronInteraction.fillBucket(state, level, pos, player, hand, bucket, filled, canFill, sound));
    }

    /** 1.20.1 {@code CauldronInteraction.emptyBucket(...)}: see {@link #fillBucket}. */
    public static InteractionResult emptyBucket(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack bucket, BlockState newState,
            SoundEvent sound) {
        return Round9Compat.cauldronResult(CauldronInteraction.emptyBucket(level, pos, player, hand, bucket, newState, sound));
    }

    // ---- Pack.Metadata in the 1.20.2 shape -------------------------------------------------------------------------------------------------

    /**
     * {@code new Pack.Info(description, minFormat, maxFormat, features, hidden)} (1.20.2 / NeoForge 1.20.2-1.20.4 shape, also what 1.20.1 mods built against
     * Forge's extra {@code PackCompatibility} parameter call): the pack is taken as compatible (APPROXIMATION: the format range is not compared), not hidden.
     */
    public static net.minecraft.server.packs.repository.Pack.Metadata newPackMetadata(Component description, int minFormat, int maxFormat,
            FeatureFlagSet features, boolean hidden) {
        return new net.minecraft.server.packs.repository.Pack.Metadata(description, PackCompatibility.COMPATIBLE, features, java.util.List.of());
    }

    // ---- ClientboundCustomPayloadPacket / ServerboundCustomPayloadPacket: (channel id, buffer) pairs --------------------------------------

    /**
     * The payload of {@code new Clientbound/ServerboundCustomPayloadPacket(id, buf)}: the readable bytes become the payload of the 1.20.1 channel that owns the
     * id ({@code SimpleChannel}: the first byte is the message index, as Forge wrote it), so that channel's receiver gets them; a channel no 1.20.1 channel
     * object owns travels as a {@link LegacyRawPayload}, which NeoForge can always send.
     */
    static CustomPacketPayload rawPayload(ResourceLocation id, FriendlyByteBuf data) {
        byte[] bytes = ByteBufUtil.getBytes(data, data.readerIndex(), data.readableBytes());
        CustomPacketPayload owned = legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.fromWire(id, bytes);
        return owned != null ? owned : new LegacyRawPayload(id, bytes);
    }

    /** {@code new ClientboundCustomPayloadPacket(id, buf)}, see {@link #rawPayload}. */
    public static ClientboundCustomPayloadPacket newClientboundPayload(ResourceLocation id, FriendlyByteBuf data) {
        return new ClientboundCustomPayloadPacket(rawPayload(id, data));
    }

    public static ServerboundCustomPayloadPacket newServerboundPayload(ResourceLocation id, FriendlyByteBuf data) {
        return new ServerboundCustomPayloadPacket(rawPayload(id, data));
    }

    /** {@code new ClientboundCustomPayloadPacket(buffer)} of 20.2 to 20.4. */
    public static ClientboundCustomPayloadPacket newClientboundPayload(FriendlyByteBuf data) {
        return newClientboundPayload(data.readResourceLocation(), data);
    }

    public static ServerboundCustomPayloadPacket newServerboundPayload(FriendlyByteBuf data) {
        return newServerboundPayload(data.readResourceLocation(), data);
    }

    /** The channel of a custom payload packet built empty ({@code new SCustomPayloadPlayPacket()}) until the mod names it. */
    private static final ResourceLocation UNNAMED = ResourceLocation.fromNamespaceAndPath("legacyconnector", "unnamed_payload");

    /**
     * Forge 36's {@code new SCustomPayloadPlayPacket()} / {@code new CCustomPayloadPacket()}, which Forge's {@code ICustomPacket.setName(channel)} and
     * {@code setData(buffer)} then named and filled (Forge's own {@code NetworkDirection.buildPacket} built its packets so): an empty packet whose payload
     * the setters replace ({@code ClientboundCustomPayloadAccess}), each time through {@link #rawPayload}, so a channel of the layer still gets its own
     * payload type. The data are the buffer's readable bytes when {@code setData} runs; Forge 36 kept the buffer itself, so bytes a mod wrote to it
     * afterwards were sent too (mods fill it first).
     */
    public static ClientboundCustomPayloadPacket newEmptyClientboundPayload() {
        return new ClientboundCustomPayloadPacket(new LegacyRawPayload(UNNAMED, new byte[0]));
    }

    public static ServerboundCustomPayloadPacket newEmptyServerboundPayload() {
        return new ServerboundCustomPayloadPacket(new LegacyRawPayload(UNNAMED, new byte[0]));
    }

    public static void clientboundSetName(ClientboundCustomPayloadPacket packet, ResourceLocation name) {
        ((org.kylebeep.legacyconnector.mixin.ClientboundCustomPayloadAccess) (Object) packet).legacyconnector$setPayload(rawPayload(name, payloadData(packet.payload())));
    }

    public static void clientboundSetData(ClientboundCustomPayloadPacket packet, FriendlyByteBuf data) {
        ((org.kylebeep.legacyconnector.mixin.ClientboundCustomPayloadAccess) (Object) packet).legacyconnector$setPayload(rawPayload(payloadId(packet.payload()), data));
    }

    public static void serverboundSetName(ServerboundCustomPayloadPacket packet, ResourceLocation name) {
        ((org.kylebeep.legacyconnector.mixin.ServerboundCustomPayloadAccess) (Object) packet).legacyconnector$setPayload(rawPayload(name, payloadData(packet.payload())));
    }

    public static void serverboundSetData(ServerboundCustomPayloadPacket packet, FriendlyByteBuf data) {
        ((org.kylebeep.legacyconnector.mixin.ServerboundCustomPayloadAccess) (Object) packet).legacyconnector$setPayload(rawPayload(payloadId(packet.payload()), data));
    }

    /** {@code packet.getIdentifier()}: the channel of the payload (a raw payload's own channel, not its envelope type). */
    public static ResourceLocation clientboundPayloadId(ClientboundCustomPayloadPacket packet) {
        return payloadId(packet.payload());
    }

    public static ResourceLocation serverboundPayloadId(ServerboundCustomPayloadPacket packet) {
        return payloadId(packet.payload());
    }

    static ResourceLocation payloadId(CustomPacketPayload payload) {
        return LegacyRawPayload.idOf(payload);
    }

    /**
     * {@code packet.getData()}: the bytes the 1.20.1 packet held, as a fresh buffer: a raw payload's bytes, a 1.20.1 channel's payload written in Forge's
     * format (message index first for a {@code SimpleChannel}); any other typed payload gives an empty buffer (APPROXIMATION).
     */
    public static FriendlyByteBuf clientboundPayloadData(ClientboundCustomPayloadPacket packet) {
        return payloadData(packet.payload());
    }

    public static FriendlyByteBuf serverboundPayloadData(ServerboundCustomPayloadPacket packet) {
        return payloadData(packet.payload());
    }

    static FriendlyByteBuf payloadData(CustomPacketPayload payload) {
        if (payload instanceof LegacyRawPayload raw) return new FriendlyByteBuf(Unpooled.wrappedBuffer(raw.data().clone()));
        if (payload instanceof legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.WireBytes wire) return new FriendlyByteBuf(Unpooled.wrappedBuffer(wire.wireBytes()));
        return new FriendlyByteBuf(Unpooled.buffer(0));
    }

    /** {@code ClientboundCustomPayloadPacket.DEBUG_PATHFINDING_PACKET} (a debug channel id; the debug renderers of 1.21.1 are not fed through it). */
    public static ResourceLocation debugPathfindingChannel() {
        return ResourceLocation.withDefaultNamespace("debug/path");
    }

    // ---- ModContainer.dispatchConfigEvent ----------------------------------------------------------------------------------------------------

    /**
     * {@code container.dispatchConfigEvent(event)}: Forge's {@code IConfigEvent} (no such type in NeoForge) was the loading/reloading event of a config;
     * NeoForge's {@code ModConfigEvent} goes to the container's own listeners the same way. Anything else is dropped.
     */
    public static void dispatchConfigEvent(net.neoforged.fml.ModContainer container, Object event) {
        if (event instanceof legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent e) event = e.event();
        if (container != null && event instanceof net.neoforged.fml.event.config.ModConfigEvent e) container.acceptEvent(e);
    }

    // ---- a config loaded by hand ("preload"): ConfigTracker internals, IConfigSpec.acceptConfig(CommentedConfig) -----------------------------

    /**
     * {@code ConfigTracker.INSTANCE.configSets()} (Forge 1.20.1 method; a package-private field of FML 4): FML's own sets, so a mod that removes a config
     * from them (to load it by hand) untracks it as before. A mod's own {@code ModConfig} subclass was never tracked here (it is registered only when added to
     * its container), so removing it changes nothing. Falls back to a copy if FML's field cannot be read.
     */
    @SuppressWarnings("unchecked")
    public static java.util.Map<net.neoforged.fml.config.ModConfig.Type, java.util.Set<net.neoforged.fml.config.ModConfig>> configSets(
            net.neoforged.fml.config.ConfigTracker tracker) {
        Object v = trackerField(tracker, "configSets");
        if (v instanceof java.util.Map<?, ?> m) return (java.util.Map<net.neoforged.fml.config.ModConfig.Type, java.util.Set<net.neoforged.fml.config.ModConfig>>) m;
        java.util.Map<net.neoforged.fml.config.ModConfig.Type, java.util.Set<net.neoforged.fml.config.ModConfig>> copy = new java.util.EnumMap<>(net.neoforged.fml.config.ModConfig.Type.class);
        for (var t : net.neoforged.fml.config.ModConfig.Type.values()) copy.put(t, new java.util.LinkedHashSet<>());
        return copy;
    }

    /** {@code ConfigTracker.INSTANCE.fileMap()}: FML's file name to config map, see {@link #configSets}. */
    @SuppressWarnings("unchecked")
    public static java.util.concurrent.ConcurrentHashMap<String, net.neoforged.fml.config.ModConfig> fileMap(net.neoforged.fml.config.ConfigTracker tracker) {
        Object v = trackerField(tracker, "fileMap");
        return v instanceof java.util.concurrent.ConcurrentHashMap<?, ?> m ? (java.util.concurrent.ConcurrentHashMap<String, net.neoforged.fml.config.ModConfig>) m
                : new java.util.concurrent.ConcurrentHashMap<>();
    }

    private static Object trackerField(net.neoforged.fml.config.ConfigTracker tracker, String name) {
        try {
            java.lang.reflect.Field f = net.neoforged.fml.config.ConfigTracker.class.getDeclaredField(name);
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
            return f.get(tracker == null ? net.neoforged.fml.config.ConfigTracker.INSTANCE : tracker);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code spec.acceptConfig(commentedConfig)} (Forge 1.20.1; FML 4 hands specs a loaded config): the data a mod read itself becomes the spec's loaded config
     * through the FML config the spec belongs to (registered, or the detached config of a mod's own config object that FML does not track); values the spec does
     * not accept are corrected and saved. A spec of no known config gets a detached config of the active mod. {@code null} unloads the spec.
     */
    public static void acceptConfig(net.neoforged.fml.config.IConfigSpec spec, com.electronwill.nightconfig.core.CommentedConfig data) {
        if (spec == null) return;
        if (data == null) {
            spec.acceptConfig(null);
            return;
        }
        net.neoforged.fml.config.ModConfig owner = legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig.modConfigOfSpec(spec);
        if (owner == null) {
            for (net.neoforged.fml.config.ModConfig c : fileMap(null).values()) {
                if (c.getSpec() == spec) {
                    owner = c;
                    break;
                }
            }
        }
        if (owner == null) {
            net.neoforged.fml.ModContainer active = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
            owner = legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig.detachedModConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, spec, active,
                    (active == null ? "legacy" : active.getModId()) + "-" + Integer.toHexString(System.identityHashCode(spec)) + ".toml");
        }
        // the data's own file when it has one (saved through FML's writer like a loaded config); in-memory data is only handed to the spec
        ReflectiveAdapters1201.setConfigData(owner, data, data instanceof com.electronwill.nightconfig.core.file.FileConfig f ? f.getNioPath() : null);
    }

    // ---- SizedFluidIngredient (Create's FluidIngredient of 1.20.1 maps onto it) ------------------------------------------------------------

    /** {@code FluidIngredient.fromFluidStack(stack)}: the stack's fluid in the stack's amount. */
    public static net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient fromFluidStack(net.neoforged.neoforge.fluids.FluidStack stack) {
        return net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient.of(stack);
    }

    /** {@code ingredient.getRequiredAmount()}. */
    public static int getRequiredAmount(net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient ingredient) {
        return ingredient.amount();
    }

    /** {@code FluidIngredient.isFluidIngredient(json)}: an object that names a fluid or a fluid tag (the keys of the 1.20.1 format), or a non-empty array of those. */
    public static boolean isFluidIngredient(com.google.gson.JsonElement json) {
        if (json == null) return false;
        if (json.isJsonArray()) {
            var array = json.getAsJsonArray();
            if (array.isEmpty()) return false;
            for (var e : array) if (!isFluidIngredient(e)) return false;
            return true;
        }
        if (!json.isJsonObject()) return false;
        var o = json.getAsJsonObject();
        return o.has("fluid") || o.has("fluidTag") || o.has("fluid_tag") || o.has("tag") || o.has("fluids");
    }

    // ---- ParticleOptions.writeToString ------------------------------------------------------------------------------------------------------

    /**
     * {@code options.writeToString()} (the command-syntax form of a particle, removed in 1.20.5): the type id followed by the arguments the 1.20.1 type
     * wrote, for the vanilla parameterised types; a mod's options answer with their own method, any other type gives its id only.
     */
    public static String writeToString(net.minecraft.core.particles.ParticleOptions options) {
        String own = ApiCompat.ownText(options);
        if (own != null) return own;
        var key = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
        String id = String.valueOf(key);
        if (options instanceof net.minecraft.core.particles.BlockParticleOption b) {
            return id + " " + net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(b.getState());
        }
        if (options instanceof net.minecraft.core.particles.ItemParticleOption i) {
            net.minecraft.nbt.CompoundTag tag = ItemStackNbt.getTag(i.getItem());
            return id + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.getItem().getItem()) + (tag == null ? "" : tag.toString());
        }
        if (options instanceof net.minecraft.core.particles.DustParticleOptions d) {
            var c = d.getColor();
            return String.format(java.util.Locale.ROOT, "%s %.2f %.2f %.2f %.2f", id, c.x(), c.y(), c.z(), d.getScale());
        }
        if (options instanceof net.minecraft.core.particles.DustColorTransitionOptions d) {
            var from = d.getFromColor();
            var to = d.getToColor();
            return String.format(java.util.Locale.ROOT, "%s %.2f %.2f %.2f %.2f %.2f %.2f %.2f", id, from.x(), from.y(), from.z(), d.getScale(), to.x(), to.y(), to.z());
        }
        if (options instanceof net.minecraft.core.particles.SculkChargeParticleOptions s) return String.format(java.util.Locale.ROOT, "%s %.2f", id, s.roll());
        if (options instanceof net.minecraft.core.particles.ShriekParticleOption s) return String.format(java.util.Locale.ROOT, "%s %d", id, s.getDelay());
        if (options instanceof net.minecraft.core.particles.VibrationParticleOption v) {
            var at = v.getDestination().getPosition(null).orElse(null);   // without a level only a block destination has a position
            if (at != null) return String.format(java.util.Locale.ROOT, "%s %.2f %.2f %.2f %d", id, at.x(), at.y(), at.z(), v.getArrivalInTicks());
        }
        return id;
    }

    // ---- WalkNodeEvaluator.evaluateBlockPathType --------------------------------------------------------------------------------------------

    /**
     * {@code evaluator.evaluateBlockPathType(getter, mobPos, type)}: 1.20.1 adjusted the type of each block in the mob's box for doors and rails (a closed
     * wooden door is walkable for a mob that opens and passes doors, an open door is blocked for one that does not pass doors, a rail is not passable
     * unless the mob stands on or above a rail). 1.21.1 does the same inline in {@code getPathTypeWithinMobBB}. Same rules here (a super call of a
     * mod's own override lands here; WalkNodeEvaluatorLegacyEvaluate1201Mixin calls the override).
     */
    public static net.minecraft.world.level.pathfinder.PathType evaluateBlockPathType(net.minecraft.world.level.pathfinder.WalkNodeEvaluator evaluator,
            net.minecraft.world.level.BlockGetter getter, BlockPos pos, net.minecraft.world.level.pathfinder.PathType type) {
        boolean passDoors = evaluator.canPassDoors();
        if (type == net.minecraft.world.level.pathfinder.PathType.DOOR_WOOD_CLOSED && evaluator.canOpenDoors() && passDoors) {
            type = net.minecraft.world.level.pathfinder.PathType.WALKABLE_DOOR;
        }
        if (type == net.minecraft.world.level.pathfinder.PathType.DOOR_OPEN && !passDoors) type = net.minecraft.world.level.pathfinder.PathType.BLOCKED;
        if (type == net.minecraft.world.level.pathfinder.PathType.RAIL
                && !(getter.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock)
                && !(getter.getBlockState(pos.below()).getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock)) {
            type = net.minecraft.world.level.pathfinder.PathType.UNPASSABLE_RAIL;
        }
        return type;
    }

    // ---- ClientIntentionPacket(host, port, protocol) -------------------------------------------------------------------------------------

    /**
     * {@code new ClientIntentionPacket(host, port, protocol)} (1.20.1: the protocol the connection switches to); 1.21.1 carries the protocol version and a
     * {@code ClientIntent}. STATUS stays STATUS, everything else is a login.
     */
    /** {@code getIntention()}: the protocol the client asks for. A transfer logs in. */
    public static net.minecraft.network.ConnectionProtocol clientIntentionProtocol(net.minecraft.network.protocol.handshake.ClientIntentionPacket packet) {
        return packet.intention() == net.minecraft.network.protocol.handshake.ClientIntent.STATUS ? net.minecraft.network.ConnectionProtocol.STATUS
                : net.minecraft.network.ConnectionProtocol.LOGIN;
    }

    public static net.minecraft.network.protocol.handshake.ClientIntentionPacket newClientIntention(String host, int port,
            net.minecraft.network.ConnectionProtocol protocol) {
        var intent = protocol == net.minecraft.network.ConnectionProtocol.STATUS ? net.minecraft.network.protocol.handshake.ClientIntent.STATUS
                : net.minecraft.network.protocol.handshake.ClientIntent.LOGIN;
        return new net.minecraft.network.protocol.handshake.ClientIntentionPacket(net.minecraft.SharedConstants.getCurrentVersion().getProtocolVersion(), host,
                port, intent);
    }
}
