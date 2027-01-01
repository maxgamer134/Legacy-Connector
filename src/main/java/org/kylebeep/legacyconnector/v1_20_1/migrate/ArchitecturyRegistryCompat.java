package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Architectury registrations into registries that 1.21.1 made data driven. A 1.20.1 mod registers enchantment objects with
 * {@code DeferredRegister.create(modId, Registries.ENCHANTMENT)}; in 1.21.1 enchantments come from data packs, so Architectury finds no such registry and
 * throws at mod construction. The key is replaced by the layer's registry of legacy enchantments ({@link LegacyEnchantments}, the one Forge's
 * {@code ForgeRegistries.ENCHANTMENTS} stands for), whose entries become data pack enchantments. Architectury looks registries up in the root registry,
 * which gains that registry only later ({@code NewRegistryEvent}), or in its table of custom registries: the registrar is put there once.
 * Architectury is not on this module's compile path; it is reached by reflection.
 */
public final class ArchitecturyRegistryCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ArchitecturyRegistries");
    private static volatile boolean enchantmentsBound;

    private ArchitecturyRegistryCompat() {
    }

    /**
     * {@code DeferredRegister.create(modId, key)}: the registry key it should use, the legacy registry for one that 1.21.1 made data driven, else the key itself.
     * The registrar is made with the registering mod's own id (Architectury finds that mod's event bus; the first such mod's registrar serves the others too).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceKey registryKey(String modId, ResourceKey key) {
        if (key == Registries.ENCHANTMENT || Registries.ENCHANTMENT.equals(key)) {
            return bindEnchantments(modId) ? LegacyEnchantments.KEY : key;
        }
        return key;
    }

    /** {@code RegistrarManager.get(key)} without a mod id at hand: the same, once a {@code DeferredRegister} has bound the registry (else the layer's own id). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceKey registryKey(ResourceKey key) {
        return registryKey("legacyconnector", key);
    }

    /** {@code RegistrarManager.getId(object, key)}: the id of an enchantment object, which no registry of 1.21.1 holds; any other object as Architectury finds it. */
    public static net.minecraft.resources.ResourceLocation getId(Object value, ResourceKey<?> key) {
        if (key == null) return null;
        if (value instanceof LegacyEnchantment e && Registries.ENCHANTMENT.equals(key)) return e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
        @SuppressWarnings("unchecked")
        var registry = (Registry<Object>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        return registry == null ? null : registry.getKey(value);
    }

    private static synchronized boolean bindEnchantments(String modId) {
        if (enchantmentsBound) return true;
        try {
            ClassLoader loader = ArchitecturyRegistryCompat.class.getClassLoader();
            Class<?> manager = Class.forName("dev.architectury.registry.registries.RegistrarManager", true, loader);
            Class<?> registrarType = Class.forName("dev.architectury.registry.registries.Registrar", true, loader);
            Class<?> provider = Class.forName("dev.architectury.registry.registries.forge.RegistrarManagerImpl$RegistryProviderImpl", true, loader);
            Field custom = provider.getDeclaredField("CUSTOM_REGS");
            custom.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Object, Object> table = (Map<Object, Object>) custom.get(null);
            // the registrar is made on first use: DeferredRegister.create often runs in a static initializer before the mod list exists (Architectury looks the
            // mod's event bus up there); its first registration comes at mod construction
            Object lazy = java.lang.reflect.Proxy.newProxyInstance(registrarType.getClassLoader(), new Class<?>[] {registrarType}, new LazyRegistrar(manager, modId));
            table.putIfAbsent(LegacyEnchantments.KEY, lazy);
            enchantmentsBound = true;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not give Architectury the legacy enchantment registry (mod {}); enchantments registered through Architectury fail", modId, e);
            return false;
        }
    }

    /** The registrar of the legacy enchantment registry, made by Architectury on the first call and used for every call after it. */
    private static final class LazyRegistrar implements java.lang.reflect.InvocationHandler {
        private final Class<?> manager;
        private final String modId;
        private volatile Object target;

        LazyRegistrar(Class<?> manager, String modId) {
            this.manager = manager;
            this.modId = modId;
        }

        private Object target() throws ReflectiveOperationException {
            Object t = target;
            if (t == null) {
                synchronized (this) {
                    t = target;
                    if (t == null) {
                        Object forMod = manager.getMethod("get", String.class).invoke(null, modId);
                        target = t = manager.getMethod("get", Registry.class).invoke(forMod, LegacyEnchantments.REGISTRY);
                    }
                }
            }
            return t;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    case "toString": return "LegacyEnchantmentRegistrar[" + modId + "]";
                    default: break;
                }
            }
            Object answer;
            try {
                answer = method.invoke(target(), args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
            return vanillaFallback(method, args, answer);
        }
    }

    /**
     * The legacy registry holds the mods' enchantments only; 1.20.1's registry (the one {@code RegistrarManager.get(ENCHANTMENTS)} gave) held vanilla's too.
     * {@code get(id)} and {@code contains(id)} for a vanilla id answer as it did: the stand-in of that enchantment ({@link LegacyEnchantment#ofId}), the same
     * object the layer's {@code Registry} view gives for it.
     */
    static Object vanillaFallback(Method method, Object[] args, Object answer) {
        if (args == null || args.length != 1 || !(args[0] instanceof net.minecraft.resources.ResourceLocation id)) return answer;
        switch (method.getName()) {
            case "get":
                return answer == null && HolderCompat.VANILLA_ENCHANTMENTS.contains(id) ? LegacyEnchantment.ofId(id) : answer;
            case "contains":
                return Boolean.FALSE.equals(answer) && HolderCompat.VANILLA_ENCHANTMENTS.contains(id) ? Boolean.TRUE : answer;
            default:
                return answer;
        }
    }
}
