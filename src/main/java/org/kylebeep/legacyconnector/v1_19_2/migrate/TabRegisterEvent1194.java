package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Forge 1.19.3/1.19.4's {@code CreativeModeTabEvent.Register}: how a mod made its creative tab before tabs were a registry. The layer posts it when the tab
 * registry is filled and registers what mods made. The contents event of those versions is today's {@code BuildCreativeModeTabContentsEvent}.
 */
public final class TabRegisterEvent1194 extends Event implements IModBusEvent {
    private final Map<Identifier, CreativeModeTab> tabs = new LinkedHashMap<>();

    public CreativeModeTab registerCreativeModeTab(Identifier name, Consumer<CreativeModeTab.Builder> configurator) {
        CreativeModeTab.Builder builder = CreativeModeTab.builder();
        configurator.accept(builder);
        CreativeModeTab tab = builder.build();
        tabs.put(name, tab);
        return tab;
    }

    /** The overload that placed the tab among others (tabs or their ids): the game orders tabs by their registration now. */
    public CreativeModeTab registerCreativeModeTab(Identifier name, List<Object> beforeEntries, List<Object> afterEntries,
            Consumer<CreativeModeTab.Builder> configurator) {
        return registerCreativeModeTab(name, configurator);
    }

    /** On the layer's mod bus: asks the mods for their tabs when the registry is filled. */
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) return;
        TabRegisterEvent1194 ask = new TabRegisterEvent1194();
        ModLoader.postEvent(ask);
        ask.tabs.forEach((name, tab) -> event.register(Registries.CREATIVE_MODE_TAB, name, () -> tab));
    }

    /** 1.19.3/1.19.4's {@code CreativeModeTabs.<name>}: the game's tab itself. */
    public static CreativeModeTab vanillaTab(String field) {
        return BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.withDefaultNamespace(field.toLowerCase(Locale.ROOT)));
    }
}
