package org.kylebeep.legacyconnector.v1_12_2;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ILanguageAdapter;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderException;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Mod;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Forge 1.12's annotated factory takes precedence over ordinary Java construction; a mod's own language adapter over both. */
final class LegacyModInstances1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private LegacyModInstances1122() {}

    /**
     * The mod's {@code @Mod(modLanguageAdapter)} object, or null when it names none. One that cannot be made is told, and the mod is built as a Java mod then
     * (the adapter's library may be one the layer does not load).
     */
    static ILanguageAdapter adapter(Class<?> type, String modId, ClassLoader loader) {
        Mod mod = type.getAnnotation(Mod.class);
        if (mod == null || mod.modLanguageAdapter().isEmpty()) return null;
        try {
            var ctor = Declared.constructor(Class.forName(mod.modLanguageAdapter(), true, loader));
            ctor.setAccessible(true);
            return (ILanguageAdapter) ctor.newInstance();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            LOG.error("{}: the language adapter {} could not be created", modId, mod.modLanguageAdapter(), e);
            return null;
        }
    }

    /** FML's {@code ProxyInjector}: the adapter sets the field, which has to be static and of the proxy's type where the language has statics. */
    static void setProxy(ILanguageAdapter adapter, java.lang.reflect.Field field, Class<?> owner, Object proxy) throws ReflectiveOperationException {
        if (adapter.supportsStatics() && !Modifier.isStatic(field.getModifiers())) {
            throw new LoaderException(String.format("Attempted to load a proxy type %s into %s.%s, but the field is not static",
                    proxy.getClass().getName(), owner.getName(), field.getName()));
        }
        if (!field.getType().isInstance(proxy)) {
            throw new LoaderException(String.format("Attempted to load a proxy type %s into %s.%s, but the types don't match",
                    proxy.getClass().getName(), owner.getName(), field.getName()));
        }
        field.setAccessible(true);
        adapter.setProxy(field, owner, proxy);
    }

    /** The {@code @Mod.InstanceFactory} method of the class, or null. */
    static Method factory(Class<?> type) {
        Method factory = null;
        for (Method candidate : Declared.methods(type)) {
            if (!candidate.isAnnotationPresent(Mod.InstanceFactory.class)) continue;
            if (!Modifier.isStatic(candidate.getModifiers()) || candidate.getParameterCount() != 0) {
                LOG.warn("Ignoring invalid @Mod.InstanceFactory {}: it must be static and take no arguments", candidate);
            } else if (factory != null) {
                LOG.warn("Ignoring duplicate @Mod.InstanceFactory {} on {}", candidate, type.getName());
            } else {
                factory = candidate;
            }
        }
        if (factory != null) factory.setAccessible(true);
        return factory;
    }

    static Object create(Class<?> type) throws ReflectiveOperationException {
        Method factory = factory(type);
        if (factory != null) {
            Object instance = factory.invoke(null);
            if (!type.isInstance(instance)) throw new IllegalStateException("@Mod.InstanceFactory " + factory + " did not return a " + type.getName());
            return instance;
        }
        var constants = type.getEnumConstants();
        if (constants != null && constants.length > 0) return constants[0];
        var ctor = Declared.constructor(type);
        ctor.setAccessible(true);
        return ctor.newInstance();
    }
}
