package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Balm 7 (1.20.1) API that Balm 21 (1.21.1) changed, other than networking ({@link BalmNetworkCompat}). Balm is no compile dependency of the
 * layer: its objects come in as {@code Object} and are called reflectively.
 */
public final class BalmCompat {
    private BalmCompat() {}

    private static final String SYNC_CONFIG = "net.blay09.mods.balm.api.network.SyncConfigMessage";

    /** Payload type of each config data class, from {@link #registerSyncConfig}: the message constructor only gets the data. */
    private static final Map<Class<?>, CustomPacketPayload.Type<?>> SYNC_TYPES = new ConcurrentHashMap<>();

    /** {@code BalmItems.registerCreativeModeTab(id, icon)}: Balm 21 kept only the {@code (icon, id)} order. */
    public static Object registerCreativeModeTab(Object items, ResourceLocation id, Supplier<?> icon) {
        return invoke(items, "registerCreativeModeTab", new Class<?>[] {Supplier.class, ResourceLocation.class}, icon, id);
    }

    /**
     * {@code SyncConfigMessage.register(id, messageClass, factory, dataClass, defaults)}: Balm 21 names the message by its payload type and syncs it
     * itself (the mod's message class extends Balm 21's {@code SyncConfigMessage}, a payload).
     */
    public static void registerSyncConfig(ResourceLocation id, Class<?> messageClass, Function<?, ?> factory, Class<?> dataClass, Supplier<?> defaults) {
        CustomPacketPayload.Type<?> type = new CustomPacketPayload.Type<>(id);
        SYNC_TYPES.put(dataClass, type);
        try {
            Class<?> sync = Class.forName(SYNC_CONFIG, true, BalmCompat.class.getClassLoader());
            sync.getMethod("register", CustomPacketPayload.Type.class, Class.class, Function.class, Class.class, Supplier.class)
                    .invoke(null, type, messageClass, factory, dataClass, defaults);
        } catch (InvocationTargetException e) {
            throw rethrow(e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Balm 21 SyncConfigMessage.register is not available", e);
        }
    }

    /** The payload type for {@code new SyncConfigMessage(data)}: the one its data class was registered with. */
    public static CustomPacketPayload.Type<?> syncConfigType(Object data) {
        for (Class<?> c = data == null ? null : data.getClass(); c != null; c = c.getSuperclass()) {
            CustomPacketPayload.Type<?> t = SYNC_TYPES.get(c);
            if (t != null) return t;
        }
        // not registered (a message built before its registration): a stable id from the data class
        String name = data == null ? "unknown" : data.getClass().getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "balm_sync/" + name));
    }

    /**
     * {@code ForgeBalmProviders.register(providerClass, capabilityToken)}: the Forge side of Balm 7 looked providers up through a Forge capability.
     * Balm 21 on NeoForge needs a block and an entity capability for the class (named after it); its own registrations then expose the providers
     * that Balm block entities and entities build.
     */
    public static void registerForgeProvider(Object providers, Class<?> providerClass, Object capabilityToken) {
        ResourceLocation name = ResourceLocation.fromNamespaceAndPath("legacyconnector",
                "balm/" + providerClass.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_"));
        invoke(providers, "registerBlockProvider", new Class<?>[] {Class.class, net.neoforged.neoforge.capabilities.BlockCapability.class},
                providerClass, net.neoforged.neoforge.capabilities.BlockCapability.createSided(name, providerClass));
        invoke(providers, "registerEntityProvider", new Class<?>[] {Class.class, net.neoforged.neoforge.capabilities.EntityCapability.class},
                providerClass, net.neoforged.neoforge.capabilities.EntityCapability.createSided(name, providerClass));
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method m = Declared.publicMethod(target.getClass(), name, types);
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw rethrow(e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Balm 21 " + target.getClass().getName() + "." + name + " is not available", e);
        }
    }

    private static RuntimeException rethrow(InvocationTargetException e) {
        if (e.getCause() instanceof RuntimeException r) return r;
        if (e.getCause() instanceof Error err) throw err;
        return new IllegalStateException(e.getCause());
    }
}
