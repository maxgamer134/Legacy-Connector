package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;

/**
 * Forge 36/37 {@code @CapabilityInject(IFoo.class)}: Forge set the annotated static field (or called the annotated static method) once the capability
 * of that interface was registered ({@code CapabilityManager.INSTANCE.register}, Forge 37's {@code RegisterCapabilitiesEvent}; Forge's own were
 * registered from the start), and never when nobody registered it, so mods test the field for null to see whether an optional mod is there. The loader
 * ({@code CapabilityInjectPass}) hands every target to {@link #injectField}/{@link #injectMethod} at the end of the class initializer:
 * <ul>
 * <li>the interface cannot be loaded (its mod is not installed): the target stays null / is not called;</li>
 * <li>the interface belongs to a legacy mod's jar: the target gets the capability when that type is registered, at once if it already is. Another mod
 * that ships the interface (an API copy) without its owner leaves it null, as on Forge;</li>
 * <li>otherwise (Forge's own, the layer's, or a native mod standing in for a legacy library, none of which calls the legacy register): at once.</li>
 * </ul>
 */
public final class CapabilityInject1165 {
    private static int failures;

    private CapabilityInject1165() {}

    /** Forge 36's {@code capability.getName()}: the class name of its type, with dots; {@link Capability#getName} answers Forge 38's internal name. */
    public static String name(Capability<?> capability) {
        return capability.getName().replace('/', '.');
    }

    /** The value for the annotated static field {@code field} of {@code lookup}'s class now: the capability, or null (then it is set at registration). */
    public static Capability<?> injectField(String type, MethodHandles.Lookup lookup, String field) {
        Class<?> iface = load(type, lookup.lookupClass());
        if (iface == null) return null;
        if (!waitsForRegistration(iface) || CapabilityManager.mcc$isRegistered(type)) return capability(type);
        MethodHandle setter;
        try {
            Class<?> owner = lookup.lookupClass();
            setter = lookup.findStaticSetter(owner, field, owner.getDeclaredField(field).getType());
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn("field " + lookup.lookupClass().getName() + "." + field, e);
            return null;
        }
        MethodHandle set = setter;
        CapabilityManager.mcc$whenRegistered(type, cap -> {
            try {
                set.invoke(cap);
            } catch (Throwable t) {
                warn("field " + lookup.lookupClass().getName() + "." + field, t);
            }
        });
        return null;
    }

    /** Calls the annotated static method {@code method} ({@code desc}, one parameter) of {@code lookup}'s class with the capability, now or at registration. */
    public static void injectMethod(String type, MethodHandles.Lookup lookup, String method, String desc) {
        Class<?> owner = lookup.lookupClass();
        Class<?> iface = load(type, owner);
        if (iface == null) return;
        MethodHandle target;
        try {
            target = lookup.findStatic(owner, method, MethodType.fromMethodDescriptorString(desc, owner.getClassLoader()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn("method " + owner.getName() + "." + method, e);
            return;
        }
        java.util.function.Consumer<Capability<?>> call = cap -> {
            try {
                target.invoke(cap);
            } catch (Throwable t) {
                if (t instanceof Error e && !(e instanceof LinkageError)) throw e;
                warn("method " + owner.getName() + "." + method, t);
            }
        };
        if (!waitsForRegistration(iface)) call.accept(capability(type));
        else CapabilityManager.mcc$whenRegistered(type, call);
    }

    /** Older translations: the capability now, or null when the interface cannot be loaded. */
    public static Capability<?> inject(String type, Class<?> caller) {
        return load(type, caller) == null ? null : capability(type);
    }

    private static Class<?> load(String type, Class<?> caller) {
        try {
            return Class.forName(type, false, caller.getClassLoader());
        } catch (ClassNotFoundException | LinkageError absent) {
            return null;
        }
    }

    /** Tests: the interfaces that count as legacy mods' (null: decided from the jars). */
    static volatile java.util.Set<Class<?>> testLegacyTypes;
    private static final java.util.Map<String, Boolean> LEGACY_MODULES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Whether a translated legacy jar holds the interface (so the capability exists once a mod registers it). Decided from the jar (its
     * {@code META-INF/legacyconnector/legacy-mods.json}), not from the mod records: FML constructs mods in parallel, so a mod's classes can initialize
     * before every legacy mod is recorded.
     */
    static boolean waitsForRegistration(Class<?> iface) {
        if (testLegacyTypes != null) return testLegacyTypes.contains(iface);
        String module = iface.getModule().getName();
        if (module == null) return false;
        return LEGACY_MODULES.computeIfAbsent(module, CapabilityInject1165::legacyModule);
    }

    private static boolean legacyModule(String module) {
        try {
            var mods = net.neoforged.fml.ModList.get();
            if (mods == null) return false;
            for (var file : mods.getModFiles()) {
                if (!module.equals(file.moduleName())) continue;
                return java.nio.file.Files.exists(file.getFile().findResource("META-INF", "legacyconnector", "legacy-mods.json"));
            }
        } catch (RuntimeException | LinkageError e) {
            // no mod list (tests, early start): Forge's or a library's type
        }
        return false;
    }

    private static Capability<?> capability(String type) {
        return CapabilityManager.get(new CapabilityToken<Object>() {
            @Override
            protected String getType() {
                return type;
            }
        });
    }

    private static void warn(String what, Throwable t) {
        if (failures++ < 5) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Capabilities").warn("Could not fill the @CapabilityInject target {}", what, t);
    }
}
