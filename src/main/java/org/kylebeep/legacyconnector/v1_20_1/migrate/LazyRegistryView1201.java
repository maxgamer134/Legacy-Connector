package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * The 1.20.1 {@code BuiltInRegistries} field of a registry that is data-driven in 1.21.1 (banner patterns...). 1.20.1 code may read such a field while
 * the game starts, before any world and its registries exist (a library's static initializer that builds a serializer for it), and keep it: the
 * reference is a view that asks the registry of the running world on every call. Only {@code key()} answers without a world. The root registry names
 * such a view by its key (MappedRegistryLazyViewMixin).
 */
public final class LazyRegistryView1201 {
    private static final Map<ResourceKey<?>, Registry<?>> VIEWS = new ConcurrentHashMap<>();

    private LazyRegistryView1201() {}

    @SuppressWarnings("unchecked")
    public static <T> Registry<T> of(ResourceKey<? extends Registry<T>> key) {
        return (Registry<T>) VIEWS.computeIfAbsent(key, k -> create((ResourceKey<? extends Registry<T>>) k));
    }

    private static <T> Registry<T> create(ResourceKey<? extends Registry<T>> key) {
        @SuppressWarnings("unchecked")
        Registry<T> view = (Registry<T>) java.lang.reflect.Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[] {Registry.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("key") && method.getParameterCount() == 0) return key;
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (name) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "lazy registry " + key.identifier();
                        };
                    }
                    Registry<T> real = MigrateContext.registryOrVanilla(key);
                    // a mod's own entry, which the world knows as another object: its number and name are those of the name it was registered under
                    if (args != null && args.length == 1 && (name.equals("getId") || name.equals("getIdOrThrow"))) {
                        int id = RegistryNumbers1201.of(real, key, args[0]);
                        if (id != -1 || name.equals("getId")) return id;
                    }
                    if (args != null && args.length == 1 && (name.equals("getKey") || name.equals("getResourceKey"))) {
                        net.minecraft.resources.Identifier inCode = DataDrivenEntries1201.registeredName(key, args[0]);
                        if (inCode != null) return name.equals("getKey") ? inCode : java.util.Optional.of(ResourceKey.create(key, inCode));
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        return view;
    }
}
