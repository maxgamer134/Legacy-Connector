package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.NetworkModHolder;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

public class NetworkRegistry {
    public static final NetworkRegistry INSTANCE = new NetworkRegistry();
    public static final io.netty.util.AttributeKey<String> FML_CHANNEL = io.netty.util.AttributeKey.valueOf("fml:channelName");
    public static final io.netty.util.AttributeKey<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side> CHANNEL_SOURCE =
            io.netty.util.AttributeKey.valueOf("fml:channelSource");
    public static final io.netty.util.AttributeKey<legacyconnector.v1_12_2.net.minecraft.network.INetHandler> NET_HANDLER =
            io.netty.util.AttributeKey.valueOf("fml:netHandler");
    public static final io.netty.util.AttributeKey<Boolean> FML_MARKER = io.netty.util.AttributeKey.valueOf("fml:hasMarker");

    /** FML's private mod -> network holder map (mods read it reflectively); a mod never registered still gets a holder. */
    private final java.util.Map<Object, NetworkModHolder> registry = new java.util.concurrent.ConcurrentHashMap<>() {
        @Override
        public NetworkModHolder get(Object key) {
            return key == null ? null : computeIfAbsent(key, mod -> new NetworkModHolder(mod instanceof ModContainer c ? c : null));
        }
    };

    public java.util.Map<Object, NetworkModHolder> registry() {
        return registry;
    }

    public boolean isVanillaAccepted(Side remoteSide) {
        return registry.values().stream().allMatch(holder -> holder.acceptsVanilla(remoteSide));
    }

    public java.util.Collection<String> getRequiredMods(Side remoteSide) {
        return registry.values().stream().filter(holder -> holder.getContainer() != null && !holder.acceptsVanilla(remoteSide))
                .map(holder -> holder.getContainer().getName()).sorted().collect(java.util.stream.Collectors.toList());
    }

    public SimpleNetworkWrapper newSimpleChannel(String name) {
        return new SimpleNetworkWrapper(name);
    }

    /** Every mod channel by its end and name (FML's private map; mods read it reflectively and through mixins). */
    private final java.util.EnumMap<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, java.util.Map<String, FMLEmbeddedChannel>> channels =
            new java.util.EnumMap<>(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.class);

    {
        for (var side : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.values()) channels.put(side, new java.util.concurrent.ConcurrentHashMap<>());
    }

    public java.util.EnumMap<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, FMLEmbeddedChannel> newChannel(String name, io.netty.channel.ChannelHandler... handlers) {
        var map = new java.util.EnumMap<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, FMLEmbeddedChannel>(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.class);
        for (var side : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.values()) map.put(side, new FMLEmbeddedChannel(name, side, handlers));
        map.forEach((side, channel) -> channels.get(side).put(name, channel));
        org.kylebeep.legacyconnector.v1_12_2.bridge.FmlChannelBridge1122.register(name, map);
        return map;
    }

    /** FML's own form: the channel of a mod it names. */
    public java.util.EnumMap<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, FMLEmbeddedChannel> newChannel(ModContainer container, String name, io.netty.channel.ChannelHandler... handlers) {
        return newChannel(name, handlers);
    }

    public boolean hasChannel(String name, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
        // a message channel gets its pipelines only when someone looks into them
        return channels.get(side).containsKey(name) || org.kylebeep.legacyconnector.v1_12_2.bridge.NetworkBridge1122.has(name);
    }

    /** The channels made so far. */
    public java.util.Set<String> mcc$channelNames() {
        var names = new java.util.TreeSet<String>();
        for (var side : channels.values()) names.addAll(side.keySet());
        return names;
    }

    public FMLEmbeddedChannel getChannel(String name, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
        FMLEmbeddedChannel made = channels.get(side).get(name);
        return made != null ? made : org.kylebeep.legacyconnector.v1_12_2.bridge.NetworkBridge1122.pipeline(name, side);
    }

    /** The names of every mod channel. */
    public java.util.Set<String> channelNamesFor(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
        return channels.get(side).keySet();
    }

    public FMLEventChannel newEventDrivenChannel(String name) {
        FMLEventChannel channel = new FMLEventChannel(name);
        // Forge 1.12 built it over a regular channel ending in a NetworkEventFiringHandler; only listed here (packets reach the event channel directly)
        var map = new java.util.EnumMap<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, FMLEmbeddedChannel>(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.class);
        var handler = new NetworkEventFiringHandler(channel);
        for (var side : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.values()) map.put(side, new FMLEmbeddedChannel(name, side, handler));
        map.forEach((side, embedded) -> channels.get(side).putIfAbsent(name, embedded));
        return channel;
    }

    public void registerGuiHandler(Object mod, IGuiHandler handler) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.register(mod, handler);
    }

    /** What the mod's handler shows on this client for the GUI id; the mod must have registered one, as in FML. */
    public Object getLocalGuiContainer(ModContainer container, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int id,
            legacyconnector.v1_12_2.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$guiHandler(container).getClientGuiElement(id, player, world, x, y, z);
    }

    /** The container the mod's handler gives the server for the GUI id; null without a handler. */
    public legacyconnector.v1_12_2.net.minecraft.inventory.Container getRemoteGuiContainer(ModContainer container,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player, int id, legacyconnector.v1_12_2.net.minecraft.world.World world, int x, int y, int z) {
        IGuiHandler handler = mcc$guiHandler(container);
        return handler == null ? null : (legacyconnector.v1_12_2.net.minecraft.inventory.Container) handler.getServerGuiElement(id, player, world, x, y, z);
    }

    private static IGuiHandler mcc$guiHandler(ModContainer container) {
        IGuiHandler handler = org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.handler(container.getMod());
        return handler != null ? handler : org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.handler(container.getModId());
    }

    public static class TargetPoint {
        public final int dimension;
        public final double x;
        public final double y;
        public final double z;
        public final double range;

        public TargetPoint(int dimension, double x, double y, double z, double range) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.range = range;
        }
    }
}
