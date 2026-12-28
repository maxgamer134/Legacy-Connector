package org.kylebeep.legacyconnector.fabric.v1_20_1;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/**
 * Fabric API's extended screen handlers: in 1.20.1 the menu provider wrote its data into a buffer and the client's factory read it, since 1.20.5 the data
 * is an object with a codec. Here that object is the buffer itself.
 */
public final class FabricScreens {
    /** The bytes that are left to read, with the registries of the connection on the reading side. */
    static StreamCodec<RegistryFriendlyByteBuf, FriendlyByteBuf> bytes() {
        return StreamCodec.of(
                (out, data) -> out.writeByteArray(ByteBufUtil.getBytes(data, data.readerIndex(), data.readableBytes())),
                in -> new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(in.readByteArray()), in.registryAccess()));
    }

    private FabricScreens() {}

    /** {@code new ExtendedScreenHandlerType(factory)}. */
    public static <T extends AbstractContainerMenu> ExtendedScreenHandlerType<T, FriendlyByteBuf> type(ExtendedScreenHandlerType.ExtendedFactory<T, FriendlyByteBuf> factory) {
        return new ExtendedScreenHandlerType<>(factory, bytes());
    }

    /** The factory's last parameter. */
    public static FriendlyByteBuf data(Object data) {
        return (FriendlyByteBuf) data;
    }

    /** {@code getScreenOpeningData} of a mod's menu provider. */
    public static Object openingData(Object provider, ServerPlayer player) {
        FriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        ((LegacyScreenOpeningData) provider).writeScreenOpeningData(player, buf);
        return buf;
    }

    // ---- ScreenHandlerRegistry (deprecated in 1.20.1, gone since)

    public static <T extends AbstractContainerMenu> MenuType<T> registerSimple(Identifier id, MenuType.MenuSupplier<T> factory) {
        return Registry.register(BuiltInRegistries.MENU, id, new MenuType<>(factory, FeatureFlags.VANILLA_SET));
    }

    public static <T extends AbstractContainerMenu> MenuType<T> registerExtended(Identifier id, ExtendedScreenHandlerType.ExtendedFactory<T, FriendlyByteBuf> factory) {
        return Registry.register(BuiltInRegistries.MENU, id, type(factory));
    }
}
