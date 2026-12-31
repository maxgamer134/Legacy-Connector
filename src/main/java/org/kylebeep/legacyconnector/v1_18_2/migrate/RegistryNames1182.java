package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Forge 1.18.2's registry entry names ({@code IForgeRegistryEntry}: {@code Block}, {@code Item}, ... extended {@code ForgeRegistryEntry} and carried
 * their own name; 1.19 removed it, the registry knows the name). Forward stage B maps {@code IForgeRegistryEntry} to {@code Object} (its erasure in every
 * descriptor) and turns {@code getRegistryName()}, {@code setRegistryName(...)} and {@code getRegistryType()} on any receiver into these helpers
 * (mc-calls.tsv). A name a mod set before registering is kept per object; otherwise the registry holding the object answers.
 */
public final class RegistryNames1182 {
    /**
     * Names mods gave objects with {@code setRegistryName} (weak: an object that was never registered is not kept alive). Keyed by identity, as Forge kept
     * the name in the entry's own field: an entry whose {@code hashCode}/{@code equals} use its registry name (Astral Sorcery 1.16's {@code Constellation})
     * would otherwise ask for its name again from inside this lookup and recurse until the stack overflows.
     */
    private static final Map<Object, ResourceLocation> NAMES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The registry that last held an object of a class: the first one asked next time. */
    private static final ClassValue<Registry<?>[]> LAST = new ClassValue<>() {
        @Override
        protected Registry<?>[] computeValue(Class<?> type) {
            return new Registry<?>[1];
        }
    };

    /** A public {@code getRegistryName()} of the receiver's own class (a library class that still has one, a mod's own entry type), or null. */
    private static final ClassValue<Optional<Method>> OWN = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                Method m = Declared.publicMethod(type, "getRegistryName");
                if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != ResourceLocation.class) return Optional.empty();
                // the layer's own method of a former ForgeRegistryEntry subclass calls back here; an interface default never answered for an entry
                // on Forge 40 (the entry's inherited method won) and may ask another object of the mod, which asks the entry: neither is the class's own
                if (m.isSynthetic() || m.getDeclaringClass().isInterface()) return Optional.empty();
                return Optional.of(m);
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                // getMethod resolves every public method's signature: a block with a client-only method (a RenderType getter) cannot be
                // looked at on a dedicated server ("Attempted to load class ... for invalid dist"); it has no own getRegistryName for us then
                return Optional.empty();
            }
        }
    };

    /**
     * A public {@code setRegistryName(ResourceLocation)} the entry's class declares itself (a mod's own registry entry type implementing Forge's
     * {@code IForgeRegistryEntry}, with its own name field), or none: not a bridge, not an interface default, not one of the layer's classes.
     */
    private static final ClassValue<Optional<Method>> OWN_SETTER = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                for (Method m : Declared.publicMethods(type)) {
                    if (!m.getName().equals("setRegistryName") || m.getParameterCount() != 1 || m.getParameterTypes()[0] != ResourceLocation.class) continue;
                    if (Modifier.isStatic(m.getModifiers()) || m.isSynthetic() || m.isBridge() || m.getDeclaringClass().isInterface()) continue;
                    String owner = m.getDeclaringClass().getName();
                    if (owner.startsWith("legacyconnector.") || owner.startsWith("org.kylebeep.legacyconnector.")) continue;
                    return Optional.of(m);
                }
            } catch (RuntimeException | LinkageError e) {
                // a class with a method of another dist cannot be looked at here; it is named through the registry then
            }
            return Optional.empty();
        }
    };

    private RegistryNames1182() {}

    /**
     * Forge 36 to 40's {@code DeferredRegister.register(name, supplier)} named each new entry ({@code entry.setRegistryName(id)}) before registering
     * it. Entries of the game's types are named by their registry here; a mod's own entry type that keeps its name in a field of its own (and reads that
     * field, not {@code getRegistryName()}) is named through its own setter, once, as Forge did. A setter that refuses (a name already set) is left alone.
     */
    public static void nameDeferredEntry(Object entry, ResourceLocation id) {
        if (entry == null || id == null) return;
        Optional<Method> setter = OWN_SETTER.get(entry.getClass());
        if (setter.isEmpty()) return;
        try {
            setter.get().invoke(entry, id);
        } catch (IllegalAccessException | RuntimeException e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(entry.getClass(), "setRegistryName could not be called, the entry keeps no name of its own", e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            // Forge refused a second name too ("Attempted to set registry name with existing registry name!"): the first one stays
        }
    }

    /** {@code entry.delegate} (Forge 40's field of every registry entry): the entry's one delegate. */
    public static RegistryDelegate1182<?> delegate(Object entry) {
        return RegistryDelegate1182.Holder.of(entry);
    }

    /**
     * A cast to Forge's delegate type (loader {@code DelegateCasts1182}): a delegate passes; a modern holder, which a field that held a delegate
     * in Forge 1.16-1.18 holds now (read by reflection), becomes its entry's delegate; anything else fails as the cast did.
     */
    public static RegistryDelegate1182<?> asDelegate(Object o) {
        if (o == null || o instanceof RegistryDelegate1182<?>) return (RegistryDelegate1182<?>) o;
        if (o instanceof net.minecraft.core.Holder<?> holder && holder.isBound()) return delegate(holder.value());
        throw new ClassCastException("class " + o.getClass().getName() + " cannot be cast to class " + RegistryDelegate1182.class.getName());
    }

    /** {@code entry.getRegistryName()}. */
    public static ResourceLocation getRegistryName(Object entry) {
        if (entry == null) throw new NullPointerException("getRegistryName() on null");
        ResourceLocation set = NAMES.get(entry);
        if (set != null) return set;
        // a vanilla or native enchantment as the legacy registry hands it out (1.21.1 enchantments are data, not in a built-in registry)
        if (entry instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment enchantment && enchantment.wrappedId() != null) {
            return enchantment.wrappedId();
        }
        if (entry instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryEntry<?> own) return own.getRegistryName();
        if (entry instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> registry) return registry.getRegistryName();
        Optional<Method> method = OWN.get(entry.getClass());
        if (method.isPresent() && ASKING.get() != entry) {
            Object outer = ASKING.get();
            ASKING.set(entry);
            try {
                return (ResourceLocation) method.get().invoke(entry);
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(entry.getClass(), "getRegistryName() failed, the name the registry has is used", e);
            } finally {
                ASKING.set(outer);
            }
        }
        return lookup(entry);
    }

    /**
     * The entry whose own {@code getRegistryName} is being asked. A layer stand-in for a Forge base class (the loot modifier serializer, ...)
     * answers through this class, which would ask the entry again: the second ask goes to the registries (it recursed until a
     * StackOverflowError while the world's data loaded a 1.16 loot modifier serializer that nothing had named).
     */
    private static final ThreadLocal<Object> ASKING = new ThreadLocal<>();

    /** The name of {@code entry} in whichever registry holds it, or null (not registered yet, as Forge answered then). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static ResourceLocation lookup(Object entry) {
        Registry<?>[] last = LAST.get(entry.getClass());
        Registry hint = last[0];
        if (hint != null) {
            ResourceLocation id = hint.getKey(entry);
            if (id != null && hint.get(id) == entry) return id;
        }
        for (Registry registry : BuiltInRegistries.REGISTRY) {
            Optional<ResourceKey> key = registry.getResourceKey(entry);
            if (key.isPresent()) {
                last[0] = registry;
                return key.get().location();
            }
        }
        // data driven registries (biomes, enchantments): only while a world runs
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (var reg : server.registryAccess().registries().toList()) {
                Optional<ResourceKey> key = ((Registry) reg.value()).getResourceKey(entry);
                if (key.isPresent()) return key.get().location();
            }
        }
        // the game's own paintings (data since 1.21) and Forge 36's surface builders (no registry any more), as an @ObjectHolder field holds them
        if (entry instanceof net.minecraft.world.entity.decoration.PaintingVariant painting) return Members1182.paintingName(painting);
        if (entry instanceof org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165 builder) {
            return org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165.nameOf(builder);
        }
        // a biome (or another data entry) of the game handed out before any world, as ForgeRegistries.BIOMES gives them to a mod's common setup
        ResourceLocation vanilla = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(entry);
        // a mod's biome registered under a name it never set on the object: the biome list walked before a world has it under that name
        return vanilla == null && entry instanceof net.minecraft.world.level.biome.Biome biome
                ? org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152.nameBeforeWorld(biome) : vanilla;
    }

    /** {@code entry.setRegistryName(name)}: Forge's answer was the entry itself. */
    public static Object setRegistryName(Object entry, ResourceLocation name) {
        if (entry instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryEntry<?> own) return own.setRegistryName(name);
        NAMES.put(entry, name);
        return entry;
    }

    /** {@code entry.setRegistryName("name")} or {@code "modid:name"}: without a namespace the mod being loaded owns the name (Forge's checkPrefix). */
    public static Object setRegistryName(Object entry, String name) {
        return setRegistryName(entry, withPrefix(name));
    }

    /** {@code entry.setRegistryName("modid", "name")}. */
    public static Object setRegistryName(Object entry, String namespace, String path) {
        return setRegistryName(entry, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    /**
     * {@code entry.getRegistryType()}: the class the entry's registry was declared for ({@code Block} for every block: Forge's
     * {@code ForgeRegistryEntry<Block>}), which mods compare with {@code IForgeRegistry.getRegistrySuperType()} to pick a registry for an entry
     * (LibX's registration registers only entries whose type equals the event's registry type). The type argument of the {@code ForgeRegistryEntry<V>}
     * the class extends, as Forge read it with a {@code TypeToken} (a mod's own registry type: Astral Sorcery 1.16's constellations are
     * {@code ForgeRegistryEntry<IConstellation>}, and its registration primer files and fills them under that type); else the most specific 1.18.2
     * registry class the object is an instance of; the object's own class when it belongs to none.
     */
    public static Class<?> getRegistryType(Object entry) {
        return registryTypeOf(entry.getClass());
    }

    /** Whether a class extended Forge's {@code ForgeRegistryEntry}: the loader recorded its registry type, or its generic superclass names one. */
    public static boolean registryTypeOfRecorded(Class<?> type) {
        return recordedType(type) != null || entryTypeArgument(type) != null;
    }

    /** {@link #registryTypeOf} for the {@code ForgeRegistryEntry} facade. */
    public static Class<?> registryTypeOfPublic(Class<?> type) {
        return REGISTRY_TYPE.get(type);
    }

    static Class<?> registryTypeOf(Class<?> type) {
        return REGISTRY_TYPE.get(type);
    }

    private static final ClassValue<Class<?>> REGISTRY_TYPE = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> type) {
            Class<?> declared = recordedType(type);
            if (declared == null) declared = entryTypeArgument(type);
            if (declared != null) return declared;
            Class<?> best = null;
            for (Class<?> candidate : org.kylebeep.legacyconnector.v1_18_2.Registry1182.registryTypes()) {
                if (candidate.isAssignableFrom(type) && (best == null || best.isAssignableFrom(candidate))) best = candidate;
            }
            return best != null ? best : type;
        }
    };

    /**
     * The registry type the loader recorded on a class that extended Forge's {@code ForgeRegistryEntry<V>} (its synthetic static
     * {@code mcc$registryType()}, RegistryEntry1182Pass), on the class or a superclass; null when none did.
     */
    static Class<?> recordedType(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Method m = Declared.method(c, "mcc$registryType");
                if (m.isSynthetic() && java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == Class.class) {
                    m.setAccessible(true);
                    return (Class<?>) m.invoke(null);
                }
            } catch (NoSuchMethodException e) {
                // not on this class: its superclass may have it
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }
        return null;
    }

    private static final String FORGE_ENTRY = "legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryEntry";

    /**
     * The class {@code V} of the {@code ForgeRegistryEntry<V>} that {@code type} extends, following type variables bound by its subclasses
     * ({@code class Base<T extends IConstellation> extends ForgeRegistryEntry<T>}, {@code class Major extends Base<IMajorConstellation>}); null when the
     * class extends none or the argument cannot be read.
     */
    static Class<?> entryTypeArgument(Class<?> type) {
        try {
            java.util.Map<java.lang.reflect.TypeVariable<?>, java.lang.reflect.Type> bound = new java.util.HashMap<>();
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                java.lang.reflect.Type g = c.getGenericSuperclass();
                if (!(g instanceof java.lang.reflect.ParameterizedType p) || !(p.getRawType() instanceof Class<?> raw)) continue;
                java.lang.reflect.Type[] args = p.getActualTypeArguments();
                if (raw.getName().equals(FORGE_ENTRY)) return rawClass(args.length == 1 ? args[0] : null, bound);
                java.lang.reflect.TypeVariable<?>[] vars = raw.getTypeParameters();
                for (int i = 0; i < vars.length && i < args.length; i++) {
                    java.lang.reflect.Type a = args[i];
                    bound.put(vars[i], a instanceof java.lang.reflect.TypeVariable<?> v && bound.containsKey(v) ? bound.get(v) : a);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a generic signature naming a class this side cannot load: no declared type
        }
        return null;
    }

    private static Class<?> rawClass(java.lang.reflect.Type t, java.util.Map<java.lang.reflect.TypeVariable<?>, java.lang.reflect.Type> bound) {
        for (int i = 0; i < 8 && t != null; i++) {
            if (t instanceof Class<?> c) return c;
            if (t instanceof java.lang.reflect.ParameterizedType p) return p.getRawType() instanceof Class<?> c ? c : null;
            if (t instanceof java.lang.reflect.TypeVariable<?> v) {
                java.lang.reflect.Type b = bound.get(v);
                t = b != null && b != v ? b : (v.getBounds().length > 0 ? v.getBounds()[0] : null);
            } else {
                return null;
            }
        }
        return null;
    }

    /** {@code ResourceKey.getRegistryName()}: the name of the registry the key belongs to ({@code registry()} since 1.19). */
    public static ResourceLocation keyRegistryName(ResourceKey<?> key) {
        return key.registry();
    }

    /** Forge's checkPrefix, for the {@code ForgeRegistryEntry} facade. */
    public static ResourceLocation withPrefixPublic(String name) {
        return withPrefix(name);
    }

    static ResourceLocation withPrefix(String name) {
        int colon = name.indexOf(':');
        if (colon >= 0) return ResourceLocation.parse(name);
        String namespace = ModLoadingContext.get().getActiveNamespace();
        return ResourceLocation.fromNamespaceAndPath(namespace == null ? "minecraft" : namespace, name);
    }
}
