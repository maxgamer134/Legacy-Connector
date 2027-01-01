package legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;

/**
 * Forge 1.20.1's way for a mod constructor to reach its mod event bus ({@code FMLJavaModLoadingContext.get().getModEventBus()}). NeoForge 1.21.1 injects the
 * bus into the constructor instead; this reads it from the container FML is constructing the mod for.
 *
 * <p>Approximation: 1.21.1 runs {@code Bootstrap.validate} (vanilla registry bootstrap, which runs mixins of mods) before any mod container exists, so a mod
 * whose class initializer is reached from such a mixin (it asks for its bus there) finds no {@link ModList}. It gets a recording bus instead, keyed by the
 * module that asked; the recorded registrations are replayed into that mod's real bus at the first request after the containers exist (a mod constructor).
 *
 * <p>As in Forge it is a {@code ModLoadingContext}: mods pass it where one is expected (Evolved Mekanism's {@code registerConfigs}).
 */
public class FMLJavaModLoadingContext extends FMLJavaModLoadingContextBase {
    private static final FMLJavaModLoadingContext INSTANCE = new FMLJavaModLoadingContext();
    /** Recording buses by owner (the module name of the caller, which is the mod id for translated mods); replayed and dropped once the containers exist. */
    private static final Map<String, Recorder> EARLY = new ConcurrentHashMap<>();

    /** Forge's field: a language provider makes a context of its own without a constructor and writes its container here. Null in the shared one. */
    private net.neoforged.fml.javafmlmod.FMLModContainer container;

    private FMLJavaModLoadingContext() {
    }

    public static FMLJavaModLoadingContext get() {
        return INSTANCE;
    }

    /** NeoForge keeps the container on the thread's context, not on this shared one. */
    @Override
    public ModContainer getActiveContainer() {
        if (container != null) return container;
        return activeContainer(ModLoadingContext.get());   // Forge's answer outside loading too (NeoForge throws without a minecraft container)
    }

    private static final class Recorder {
        final List<Object[]> calls = new ArrayList<>();
    }

    public IEventBus getModEventBus() {
        if (container != null) return container.getEventBus();
        if (ModList.get() == null) {
            Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
            String owner = caller.getModule().getName();
            if (owner == null) owner = caller.getName();
            Recorder rec = EARLY.computeIfAbsent(owner, k -> new Recorder());
            return (IEventBus) Proxy.newProxyInstance(IEventBus.class.getClassLoader(), new Class<?>[] {IEventBus.class}, (proxy, m, args) -> {
                String n = m.getName();
                if (n.equals("addListener") || n.equals("register") || n.equals("addGenericListener")) {
                    synchronized (rec.calls) {
                        rec.calls.add(new Object[] {m, args});
                    }
                    return null;
                }
                if (n.equals("post") && args != null && args.length > 0) return args[0];
                if (n.equals("hashCode")) return System.identityHashCode(proxy);
                if (n.equals("equals")) return proxy == args[0];
                if (n.equals("toString")) return "early mod bus";
                Class<?> r = m.getReturnType();
                return r == boolean.class ? (Object) Boolean.FALSE : r.isPrimitive() ? (Object) 0 : null;
            });
        }
        flushEarly();
        IEventBus bus = activeContainer(ModLoadingContext.get()).getEventBus();
        return bus != null ? bus : busOfCallingMod();
    }

    private static IEventBus busOfCallingMod() {
        ModContainer c = callingModContainer();
        return c == null ? null : c.getEventBus();
    }

    /**
     * The container of the mod that is running when FML has no active one (NeoForge then answers with the {@code minecraft} container): a language provider
     * that clears the context before it constructs the mod (Scalable Cats Force reads a Scala object's {@code MODULE$}, running its initializer, after
     * clearing it; Forge's build kept it set). The outermost mod on the call stack is the one Forge would have answered: the mod being constructed, also
     * when the call comes from a library it runs. Null when no mod is on the stack.
     */
    public static ModContainer callingModContainer() {
        Map<String, ModContainer> byModule = containersByModule();
        if (byModule == null) return null;
        ModContainer[] outermost = new ModContainer[1];
        StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).forEach(f -> {
            String module = f.getDeclaringClass().getModule().getName();   // null for the unnamed module; the immutable map rejects a null key
            ModContainer c = module == null ? null : byModule.get(module);
            if (c != null) outermost[0] = c;
        });
        return outermost[0];
    }

    /** Mod containers by module name; built once the {@link ModList} holds its containers (they never change after that). */
    private static volatile Map<String, ModContainer> containersByModule;

    private static Map<String, ModContainer> containersByModule() {
        Map<String, ModContainer> byModule = containersByModule;
        if (byModule != null) return byModule;
        ModList list = ModList.get();
        if (list == null || list.getModContainerById("minecraft").isEmpty()) return null;   // the list exists before its containers are set
        byModule = new java.util.HashMap<>();
        String self = FMLJavaModLoadingContext.class.getModule().getName();   // the layer: its lifecycle code calls into mods, it is never the asker
        for (var info : list.getMods()) {
            if (info.getModId().equals("minecraft") || info.getModId().equals("neoforge")) continue;
            String module = info.getOwningFile() == null ? null : info.getOwningFile().moduleName();
            if (module == null || module.equals(self)) continue;
            Map<String, ModContainer> target = byModule;
            list.getModContainerById(info.getModId()).ifPresent(c -> { if (c.getEventBus() != null) target.putIfAbsent(module, c); });
        }
        containersByModule = byModule = Map.copyOf(byModule);
        return byModule;
    }

    /** {@code ModLoadingContext.getActiveContainer()} of a 1.20.1 mod: the {@code minecraft} fallback is replaced by the calling mod when there is one. */
    public static ModContainer activeContainer(ModLoadingContext context) {
        ModContainer c;
        try {
            c = context.getActiveContainer();
        } catch (RuntimeException e) {
            // outside mod loading NeoForge falls back to the minecraft container and throws when there is none (a development run: "Where is
            // minecraft???!"); a mod that builds its config from a late static initializer reached it
            c = null;
        }
        if (c != null && !"minecraft".equals(c.getModId())) return c;
        ModContainer calling = callingModContainer();
        if (calling != null) return calling;
        if (c != null) return c;
        return net.neoforged.fml.ModList.get().getModContainerById("neoforge").orElseThrow();
    }

    /**
     * {@code ModLoadingContext.getActiveNamespace()} of a 1.20.1 mod. The calling-mod fallback of {@link #activeContainer} applies only on FML's
     * loading threads, where a mod is being constructed or set up (the language provider case it exists for). Elsewhere Forge 1.20.1 answered
     * {@code minecraft}, and mods test exactly that to tell whether mod loading is still running (Moonlight's {@code isInitializing()}: with the
     * calling mod answered on the render thread, it never generated its runtime resource packs).
     */
    public static String activeNamespace(ModLoadingContext context) {
        if (!onModLoadingThread(Thread.currentThread())) {
            ModContainer c;
            try {
                c = context.getActiveContainer();
            } catch (RuntimeException e) {
                c = null;
            }
            if (c == null || "minecraft".equals(c.getModId())) return "minecraft";
            return c.getNamespace();
        }
        return activeContainer(context).getNamespace();
    }

    /** FML's mod construction and setup threads ({@code modloading-worker-N}, {@code modloading-sync-worker}). */
    public static boolean onModLoadingThread(Thread thread) {
        return thread.getName().startsWith("modloading-");
    }

    /** Forge 1.20.1's return type (NeoForge's {@code FMLModContainer}): every Java mod's container is one, translated mods included. */
    @Override
    public net.neoforged.fml.javafmlmod.FMLModContainer getContainer() {
        if (container != null) return container;
        flushEarly();
        ModContainer c;
        try {
            c = ModLoadingContext.get().getActiveContainer();
        } catch (RuntimeException e) {
            return null; // outside mod loading with no minecraft container (a development run), as outside mod loading before
        }
        if (c == null) return null; // outside mod loading, as before
        if (c instanceof net.neoforged.fml.javafmlmod.FMLModContainer f) return f;
        throw new IllegalStateException("Legacy Connector: getContainer() called outside a Java mod's loading (active container: " + c + ")");
    }

    /** Forge 1.20.1 also registered configs and extension points through the loading context; NeoForge has them on the container. */
    public void registerConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec) {
        getContainer().registerConfig(type, spec);
    }

    public void registerConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec, String fileName) {
        getContainer().registerConfig(type, spec, legacyconnector.v1_20_1.ForgeApi1201.isolatedConfigName(getContainer(), fileName));
    }

    /** Forge 47's {@code registerDisplayTest} shorthands: the display test becomes the container's {@code DisplayTest} extension point. */
    public void registerDisplayTest(java.util.function.Supplier<legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest> displayTest) {
        legacyconnector.v1_20_1.ForgeApi1201.registerDisplayTest(getContainer(), displayTest);
    }

    public void registerDisplayTest(legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest displayTest) {
        legacyconnector.v1_20_1.ForgeApi1201.registerDisplayTest(getContainer(), displayTest);
    }

    public void registerDisplayTest(String version, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        legacyconnector.v1_20_1.ForgeApi1201.registerDisplayTest(getContainer(), version, remoteVersionTest);
    }

    public void registerDisplayTest(java.util.function.Supplier<String> suppliedVersion, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        legacyconnector.v1_20_1.ForgeApi1201.registerDisplayTest(getContainer(), suppliedVersion, remoteVersionTest);
    }

    @Override
    public <T extends net.neoforged.fml.IExtensionPoint> void registerExtensionPoint(Class<T> extension, java.util.function.Supplier<T> factory) {
        getContainer().registerExtensionPoint(extension, factory);
    }

    private static void flushEarly() {
        if (EARLY.isEmpty() || ModList.get() == null) return;
        for (String owner : new ArrayList<>(EARLY.keySet())) {
            var container = ModList.get().getModContainerById(owner);
            if (container.isEmpty()) continue;
            Recorder rec = EARLY.remove(owner);
            if (rec == null) continue;
            IEventBus bus = container.get().getEventBus();
            if (bus == null) continue;
            synchronized (rec.calls) {
                for (Object[] c : rec.calls) {
                    try {
                        ((Method) c[0]).invoke(bus, (Object[]) c[1]);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        org.slf4j.LoggerFactory.getLogger("legacyconnector").warn("Could not replay an early event bus registration of {}: {}", owner, e.toString());
                    }
                }
            }
        }
    }
}
