package org.kylebeep.legacyconnector.compat.architectury;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Architectury for hosted Fabric mods. Sinytra Connector runs their entrypoints from {@code Main}, before NeoForge has made its {@code ModList} and the
 * mods' containers; Architectury's NeoForge half asks it for the mod's event bus right there ({@code DeferredRegister.register}, a network receiver). Until
 * the list exists each mod id gets a bus that keeps what is registered on it, and {@link #bind} hands that to the container's bus once the containers are
 * there, which is before the registry events. A pack without hosted Fabric mods is left as it was.
 */
public final class EarlyArchitectury {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Architectury");
    private static final Map<String, Kept> BUSES = new LinkedHashMap<>();

    private EarlyArchitectury() {}

    /** Whether Architectury is asked before NeoForge's mod list exists while a hosted Fabric mod is installed. */
    public static boolean tooEarly() {
        return tooEarly(ModList.get() != null, Flags.FABRIC1201_MODS.get(""));
    }

    static boolean tooEarly(boolean listExists, String hostedFabricMods) {
        return !listExists && !hostedFabricMods.isBlank();
    }

    /** The bus that stands for the mod's own until it exists. */
    public static synchronized IEventBus bus(String modId) {
        return BUSES.computeIfAbsent(modId, Kept::new).bus;
    }

    /** {@code isModLoaded} while there is no mod list yet: the files FML found. */
    public static boolean isLoaded(String modId) {
        LoadingModList list = LoadingModList.get();
        return list != null && list.getModFileById(modId) != null;
    }

    /**
     * {@code Platform.getMod} while there is no mod list yet: Architectury's {@code Mod} over the file FML found (its own class asks the mod's container).
     * Not kept by Architectury, so later calls get its own. An unknown id fails as its own does.
     */
    public static Object mod(String modId, ClassLoader loader) {
        LoadingModList list = LoadingModList.get();
        var file = list == null ? null : list.getModFileById(modId);
        ModInfo info = file == null ? null : file.getMods().stream().filter(IModInfo.class::isInstance).map(ModInfo.class::cast)
                .filter(m -> m.getModId().equals(modId)).findFirst().orElse(null);
        if (info == null) throw new NoSuchElementException("No mod " + modId);
        return modView(info, loader, "dev.architectury.platform.Mod");
    }

    /** {@code Platform.getMods} at that time. */
    public static List<Object> mods(ClassLoader loader) {
        List<Object> out = new ArrayList<>();
        LoadingModList list = LoadingModList.get();
        if (list != null) list.getMods().forEach(m -> out.add(modView(m, loader, "dev.architectury.platform.Mod")));
        return out;
    }

    static Object modView(IModInfo info, ClassLoader loader, String type) {
        Class<?> face;
        try {
            face = Class.forName(type, false, loader);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        return Proxy.newProxyInstance(loader, new Class<?>[] {face}, (proxy, method, args) -> switch (method.getName()) {
            case "getModId" -> info.getModId();
            case "getVersion" -> info.getVersion().toString();
            case "getName" -> info.getDisplayName();
            case "getDescription" -> info.getDescription();
            case "getLogoFile" -> info.getLogoFile();
            case "getFilePaths" -> List.of(root(info));
            case "getFilePath" -> root(info);
            case "findResource" -> Optional.of(info.getOwningFile().getFile().findResource((String[]) args[0])).filter(Files::exists);
            case "getAuthors" -> text(info.getConfig().getConfigElement("authors"));
            case "getLicense" -> List.of(info.getOwningFile().getLicense());
            case "getHomepage" -> info.getConfig().getConfigElement("displayURL").map(Object::toString);
            case "getSources", "getIssueTracker" -> Optional.empty();
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "mod " + info.getModId();
            default -> null; // registerConfigurationScreen: there is no list of mods to offer it in yet
        });
    }

    private static Path root(IModInfo info) {
        return org.kylebeep.legacyconnector.core.ModFileRoots.of(info.getOwningFile().getFile());
    }

    private static List<String> text(Optional<Object> value) {
        return value.map(v -> List.of(v.toString())).orElse(List.of());
    }

    public static List<String> modIds() {
        List<String> out = new ArrayList<>();
        LoadingModList list = LoadingModList.get();
        if (list != null) list.getMods().forEach(m -> out.add(m.getModId()));
        return out;
    }

    /**
     * Gives what was kept to the bus of each mod id's container; a namespace that is no mod's (Fabric allows any) goes to {@code fallback}, the layer's own.
     */
    public static void bind(IEventBus fallback) {
        bind(EarlyArchitectury::containerBus, fallback);
    }

    private static IEventBus containerBus(String modId) {
        var container = ModList.get().getModContainerById(modId);
        if (container.isEmpty()) container = ModList.get().getModContainerById(modId.replace('-', '_'));
        return container.isPresent() ? container.get().getEventBus() : null;
    }

    static synchronized void bind(java.util.function.Function<String, IEventBus> busOf, IEventBus fallback) {
        BUSES.forEach((id, kept) -> {
            IEventBus own = busOf.apply(id);
            kept.bind(own != null ? own : fallback);
        });
    }

    /** One stand-in bus: every call is recorded until it is bound, then passed on (a mod may keep the object). */
    private static final class Kept implements InvocationHandler {
        private record Call(Method method, Object[] args) {}

        private final String modId;
        private final IEventBus bus;
        private final List<Call> calls = new ArrayList<>();
        private IEventBus target;

        Kept(String modId) {
            this.modId = modId;
            this.bus = (IEventBus) Proxy.newProxyInstance(IEventBus.class.getClassLoader(), new Class<?>[] {IEventBus.class}, this);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> "event bus of " + modId + " (not made yet)";
                };
            }
            IEventBus to;
            synchronized (this) {
                to = target;
                if (to == null) {
                    calls.add(new Call(method, args));
                    // a registration returns nothing; a posted event comes back unchanged
                    return method.getReturnType() == void.class ? null : args == null ? null : args[args.length - 1];
                }
            }
            try {
                return method.invoke(to, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }

        synchronized void bind(IEventBus to) {
            if (target != null) return;
            target = to;
            for (Call c : calls) {
                try {
                    c.method().invoke(to, c.args());
                } catch (InvocationTargetException e) {
                    LOG.error("What {} registered at its start cannot be put on its event bus", modId, e.getCause());
                } catch (IllegalAccessException e) {
                    LOG.error("What {} registered at its start cannot be put on its event bus", modId, e);
                }
            }
            calls.clear();
        }
    }
}
