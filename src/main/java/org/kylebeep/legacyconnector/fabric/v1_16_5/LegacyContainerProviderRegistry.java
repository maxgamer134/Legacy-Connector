package org.kylebeep.legacyconnector.fabric.v1_16_5;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricScreens;

/**
 * {@code ContainerProviderRegistry} of Fabric API's container v0 (gone since 1.17): a mod named a menu by an id, registered how it is made and opened it
 * with data for the client. Here each id is a menu type that carries that data as its bytes.
 */
public interface LegacyContainerProviderRegistry {
    LegacyContainerProviderRegistry INSTANCE = new Providers();

    void registerFactory(ResourceLocation id, LegacyContainerFactory<?> factory);

    void openContainer(ResourceLocation id, ServerPlayer player, Consumer<FriendlyByteBuf> writer);

    default void openContainer(ResourceLocation id, Player player, Consumer<FriendlyByteBuf> writer) {
        if (!(player instanceof ServerPlayer server)) throw new IllegalArgumentException("A container is opened on the server");
        openContainer(id, server, writer);
    }

    final class Providers implements LegacyContainerProviderRegistry {
        private final Map<ResourceLocation, LegacyContainerFactory<?>> factories = new HashMap<>();
        private final Map<ResourceLocation, MenuType<AbstractContainerMenu>> types = new HashMap<>();
        /** What a menu was made from, for the client's screen factory of the same id. */
        private final Map<AbstractContainerMenu, byte[]> data = Collections.synchronizedMap(new WeakHashMap<>());

        @Override
        public void registerFactory(ResourceLocation id, LegacyContainerFactory<?> factory) {
            if (factories.putIfAbsent(id, factory) != null) throw new RuntimeException("A factory has already been registered as " + id + "!");
            type(id);
        }

        @Override
        public void openContainer(ResourceLocation id, ServerPlayer player, Consumer<FriendlyByteBuf> writer) {
            if (!factories.containsKey(id)) throw new IllegalArgumentException("No container factory is registered as " + id);
            FriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
            writer.accept(buf);
            byte[] bytes = ByteBufUtil.getBytes(buf);
            player.openMenu(new ExtendedScreenHandlerFactory<FriendlyByteBuf>() {
                @Override
                public Component getDisplayName() {
                    return Component.empty();
                }

                @Override
                public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player who) {
                    return make(id, syncId, who, buffer(bytes, who));
                }

                @Override
                public FriendlyByteBuf getScreenOpeningData(ServerPlayer who) {
                    return buffer(bytes, who);
                }
            });
        }

        /** The menu type of an id; made on the first call, which is a mod's registration of either side. */
        MenuType<AbstractContainerMenu> type(ResourceLocation id) {
            return types.computeIfAbsent(id, key -> {
                ExtendedScreenHandlerType<AbstractContainerMenu, FriendlyByteBuf> type =
                        FabricScreens.type((syncId, inventory, buf) -> make(key, syncId, inventory.player, buf));
                Registry.register(BuiltInRegistries.MENU, key, type);
                return type;
            });
        }

        /** A new buffer over the bytes a menu was made from: every reader starts at the first. */
        FriendlyByteBuf data(AbstractContainerMenu menu, Player player) {
            return buffer(data.getOrDefault(menu, new byte[0]), player);
        }

        private static FriendlyByteBuf buffer(byte[] bytes, Player player) {
            return new RegistryFriendlyByteBuf(Unpooled.copiedBuffer(bytes), player.registryAccess());
        }

        private AbstractContainerMenu make(ResourceLocation id, int syncId, Player player, FriendlyByteBuf buf) {
            LegacyContainerFactory<?> factory = factories.get(id);
            if (factory == null) throw new IllegalStateException("No container factory is registered as " + id);
            byte[] bytes = ByteBufUtil.getBytes(buf);   // before the factory reads them
            AbstractContainerMenu menu = (AbstractContainerMenu) factory.create(syncId, id, player, buf);
            if (menu != null) {
                setType(menu, types.get(id));
                data.put(menu, bytes);
            }
            return menu;
        }

        /** A menu of that time has no type (or vanilla's), and the game tells the client which screen to open by it. */
        static void setType(AbstractContainerMenu menu, MenuType<?> type) {
            try {
                Field field = AbstractContainerMenu.class.getDeclaredField("menuType");
                field.setAccessible(true);
                field.set(menu, type);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
