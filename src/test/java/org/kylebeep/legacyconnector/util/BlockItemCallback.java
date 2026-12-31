package org.kylebeep.legacyconnector.util;

import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.BaseMappedRegistry;
import net.neoforged.neoforge.registries.callback.AddCallback;

/**
 * NeoForge's own callback of the item registry, which gives a block the item registered last ({@code Item.BY_BLOCK}). NeoForge adds it when its mod is
 * constructed ({@code NeoForgeRegistriesSetup.modifyRegistries}), which no unit test does. {@link #remove} takes it out again: tests share one JVM.
 */
public final class BlockItemCallback {
    private final List<AddCallback<Item>> callbacks;
    private final AddCallback<Item> added;

    @SuppressWarnings("unchecked")
    private BlockItemCallback() throws ReflectiveOperationException {
        Field list = BaseMappedRegistry.class.getDeclaredField("addCallbacks");
        list.setAccessible(true);
        callbacks = (List<AddCallback<Item>>) list.get(BuiltInRegistries.ITEM);
        Field instance = Class.forName("net.neoforged.neoforge.registries.NeoForgeRegistryCallbacks$ItemCallbacks").getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        var callback = (AddCallback<Item>) instance.get(null);
        added = callbacks.contains(callback) ? null : callback;
        if (added != null) callbacks.add(added);
    }

    public static BlockItemCallback add() throws ReflectiveOperationException {
        return new BlockItemCallback();
    }

    public void remove() {
        if (added != null) callbacks.remove(added);
    }
}
