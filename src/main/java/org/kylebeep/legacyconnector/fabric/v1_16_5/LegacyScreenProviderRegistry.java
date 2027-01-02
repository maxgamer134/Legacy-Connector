package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat;

/** {@code ScreenProviderRegistry} of Fabric API's container v0: the screen of a menu named by an id. The client half of {@link LegacyContainerProviderRegistry}. */
public interface LegacyScreenProviderRegistry {
    LegacyScreenProviderRegistry INSTANCE = new LegacyScreenProviderRegistry() {
        @Override
        @SuppressWarnings("unchecked")
        public void registerFactory(ResourceLocation id, LegacyContainerFactory<?> factory) {
            var providers = (LegacyContainerProviderRegistry.Providers) LegacyContainerProviderRegistry.INSTANCE;
            register(providers.type(id), (menu, inventory, title) ->
                    (AbstractContainerScreen<AbstractContainerMenu>) factory.create(menu.containerId, id, inventory.player, providers.data(menu, inventory.player)));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <C extends AbstractContainerMenu> void registerFactory(ResourceLocation id, LegacyContainerScreenFactory<C> factory) {
            var providers = (LegacyContainerProviderRegistry.Providers) LegacyContainerProviderRegistry.INSTANCE;
            register(providers.type(id), (menu, inventory, title) -> (AbstractContainerScreen<AbstractContainerMenu>) factory.create((C) menu));
        }

        private void register(MenuType<AbstractContainerMenu> type,
                MenuScreens.ScreenConstructor<AbstractContainerMenu, AbstractContainerScreen<AbstractContainerMenu>> factory) {
            ClientCompat.registerMenuScreen(type, factory);
        }
    };

    void registerFactory(ResourceLocation id, LegacyContainerFactory<?> factory);

    <C extends AbstractContainerMenu> void registerFactory(ResourceLocation id, LegacyContainerScreenFactory<C> factory);
}
