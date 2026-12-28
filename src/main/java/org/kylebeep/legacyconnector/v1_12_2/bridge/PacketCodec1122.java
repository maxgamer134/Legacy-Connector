package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** What the 1.12.2 packets need to describe themselves as modern ones: packets without a public constructor and the client's current state. */
public final class PacketCodec1122 {
    private PacketCodec1122() {
    }

    /** A modern packet read from what the given writer writes: the only way to some that take a live entity or objective otherwise. */
    public static <T> T read(StreamDecoder<? super RegistryFriendlyByteBuf, T> decoder, Consumer<RegistryFriendlyByteBuf> writer) {
        var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            writer.accept(buf);
            return decoder.decode(buf);
        } finally {
            buf.release();
        }
    }

    /** 1.12.2's authlib took a profile without an id; the modern one wants one and names the missing id the nil one. */
    public static GameProfile profile(UUID id, String name) {
        return new GameProfile(id == null ? net.minecraft.util.Util.NIL_UUID : id, name);
    }

    /** Whether the client's player sneaks; false on a server. */
    public static boolean sneaking() {
        return FMLEnvironment.getDist().isClient() && Client.sneaking();
    }

    /** The state number of the client's container, when it is the given one: the server resends everything for a wrong number. */
    public static int containerState(int windowId) {
        return FMLEnvironment.getDist().isClient() ? Client.containerState(windowId) : 0;
    }

    /** The stack on the client's cursor while the given container is open. */
    public static ItemStack cursor(int windowId) {
        return FMLEnvironment.getDist().isClient() ? Client.cursor(windowId) : ItemStack.EMPTY;
    }

    /** The client's own settings, the game's defaults on a server. */
    public static ClientInformation clientSettings() {
        return FMLEnvironment.getDist().isClient() ? Client.settings() : ClientInformation.createDefault();
    }

    /** Client classes, loaded on a client only. */
    private static final class Client {
        private static net.minecraft.world.entity.player.Player player() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null ? null : mc.player;
        }

        static boolean sneaking() {
            var p = player();
            return p != null && p.isShiftKeyDown();
        }

        static int containerState(int windowId) {
            var p = player();
            return p == null || p.containerMenu.containerId != windowId ? 0 : p.containerMenu.getStateId();
        }

        static ItemStack cursor(int windowId) {
            var p = player();
            return p == null || p.containerMenu.containerId != windowId ? ItemStack.EMPTY : p.containerMenu.getCarried().copy();
        }

        static ClientInformation settings() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null || mc.options == null ? ClientInformation.createDefault() : mc.options.buildPlayerInformation();
        }
    }
}
