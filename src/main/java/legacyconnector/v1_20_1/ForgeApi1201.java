package legacyconnector.v1_20_1;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Static replacements for Forge 1.20.1 methods that NeoForge 1.21.1's classes do not have. The translator
 * ({@code Forge1201ApiRewrites}) rewrites a call {@code recv.name(args)} to {@code ForgeApi1201.<helper>(recv, args)}; the table is
 * {@code forward/1.20.1/forge-call-rewrites.tsv}. Only Forge API goes here; Minecraft signature changes are in {@code Compat1201}.
 */
public final class ForgeApi1201 {
    private ForgeApi1201() {
    }

    // ---- mod loading ---------------------------------------------------------------------------------------------------------

    /** {@code ModLoadingContext.get().registerConfig(type, spec)}: NeoForge registers configs on the mod container. */
    public static void registerConfig(net.neoforged.fml.ModLoadingContext ctx, net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec) {
        legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(ctx).registerConfig(type, spec);
    }

    public static void registerConfig(net.neoforged.fml.ModLoadingContext ctx, net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec, String fileName) {
        legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(ctx).registerConfig(type, spec, isolatedConfigName(legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(ctx), fileName));
    }

    /**
     * Forge 47's {@code registerDisplayTest} on a {@code ModLoadingContext} or a {@code ModContainer}: a shorthand for
     * {@code registerExtensionPoint(DisplayTest.class, ...)} on the mod's container, which is what it becomes.
     */
    public static void registerDisplayTest(net.neoforged.fml.ModContainer container, java.util.function.Supplier<legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest> displayTest) {
        container.registerExtensionPoint(legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest.class, displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.ModContainer container, legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest displayTest) {
        registerDisplayTest(container, () -> displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.ModContainer container, String version, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(container, new legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest(version, remoteVersionTest));
    }

    public static void registerDisplayTest(net.neoforged.fml.ModContainer container, java.util.function.Supplier<String> suppliedVersion, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(container, new legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest(suppliedVersion, remoteVersionTest));
    }

    // The call rewrite takes the receiver's own type as the first parameter: a mod's constructor holds its FMLModContainer (Visceral, issue 645).
    public static void registerDisplayTest(net.neoforged.fml.javafmlmod.FMLModContainer container, java.util.function.Supplier<legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest> displayTest) {
        registerDisplayTest((net.neoforged.fml.ModContainer) container, displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.javafmlmod.FMLModContainer container, legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest displayTest) {
        registerDisplayTest((net.neoforged.fml.ModContainer) container, displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.javafmlmod.FMLModContainer container, String version, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest((net.neoforged.fml.ModContainer) container, version, remoteVersionTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.javafmlmod.FMLModContainer container, java.util.function.Supplier<String> suppliedVersion, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest((net.neoforged.fml.ModContainer) container, suppliedVersion, remoteVersionTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.ModLoadingContext ctx, java.util.function.Supplier<legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest> displayTest) {
        registerDisplayTest(legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(ctx), displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.ModLoadingContext ctx, legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest displayTest) {
        registerDisplayTest(ctx, () -> displayTest);
    }

    public static void registerDisplayTest(net.neoforged.fml.ModLoadingContext ctx, String version, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(ctx, new legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest(version, remoteVersionTest));
    }

    public static void registerDisplayTest(net.neoforged.fml.ModLoadingContext ctx, java.util.function.Supplier<String> suppliedVersion, java.util.function.BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(ctx, new legacyconnector.v1_20_1.net.minecraftforge.fml.IExtensionPoint$DisplayTest(suppliedVersion, remoteVersionTest));
    }

    /** The suffix of the FML mod id of a 1.20.1 library that runs side by side with its native build ({@code SideBySide}: {@code citadel_l1201}). */
    static final String ISOLATED_SUFFIX = "_l1201";

    /** The active mod is the side-by-side copy of a library whose native build is installed too. */
    public static boolean isolated(net.neoforged.fml.ModContainer container) {
        return container != null && container.getModId().endsWith(ISOLATED_SUFFIX);
    }

    private static final java.util.Map<String, java.util.concurrent.atomic.AtomicInteger> SKIPPED_GAME_LISTENERS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A listener a side-by-side copy puts on the game bus while the native build of the same mod is loaded. The copy is there for its classes (translated
     * addons link against them); its game logic would run a second time next to the native build's, against the native build's objects (the copy's
     * registry holders resolve to the native entries), and cast them to its own classes. Its mod-bus work (registration, setup, addon entries) stays.
     * {@code owner} is the listener object or class; the copy's module name is its unit id ({@code <id>_l1201}).
     */
    static boolean copyOnGameBus(net.neoforged.bus.api.IEventBus bus, Object owner) {
        if (bus != net.neoforged.neoforge.common.NeoForge.EVENT_BUS || owner == null) return false;
        Class<?> c = owner instanceof Class<?> k ? k : owner.getClass();
        String unit = copyBesideNative(c);
        if (unit == null) return false;
        String base = unit.substring(0, unit.length() - ISOLATED_SUFFIX.length());
        if (SKIPPED_GAME_LISTENERS.computeIfAbsent(unit, u -> new java.util.concurrent.atomic.AtomicInteger()).getAndIncrement() == 0)
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").info("Game-bus listeners of {} left out: the native build of {} runs the game logic", unit, base);
        return true;
    }

    private static final java.util.Set<String> COPY_DUPLICATES_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The active mod is a side-by-side copy whose native build is installed, and it registers an id directly ({@code Registry.register}, the Forge
     * registry handle) that is in the registry already: the native build's entry. 1.21.1 refuses the second key ("Adding duplicate key") and the copy's
     * whole RegisterEvent handler failed; the copy's holders resolve to the native entries anyway, so the native entry stays and the call is skipped.
     */
    public static boolean copyDuplicate(net.minecraft.core.Registry<?> registry, ResourceLocation id) {
        if (registry == null || id == null || !registry.containsKey(id)) return false;
        if (net.neoforged.fml.ModList.get() == null) return false;   // no mods loaded: no copy
        var active = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
        if (!isolated(active)) return false;
        String unit = active.getModId();
        String base = unit.substring(0, unit.length() - ISOLATED_SUFFIX.length());
        if (net.neoforged.fml.ModList.get() == null || !net.neoforged.fml.ModList.get().isLoaded(base)) return false;
        if (COPY_DUPLICATES_LOGGED.add(unit))
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").info("{} registers ids its native build holds already (first: {} {}): the native entries stay",
                    unit, registry.key().location(), id);
        return true;
    }

    /** A side-by-side unit id ({@code <id>_l1201}) back to the original mod id; any other namespace unchanged. */
    public static String originalNamespace(String ns) {
        if (ns != null && ns.endsWith(RESERVED_SUFFIX) && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(ns)) {
            // an in-place mod with a reserved id (computercraft_legacy, SideBySidePlanner.reservedUnits): its content keeps the original namespace
            String base = ns.substring(0, ns.length() - RESERVED_SUFFIX.length());
            if (org.kylebeep.legacyconnector.core.Ids.reserved(base)) return base;
        }
        return ns != null && ns.endsWith(ISOLATED_SUFFIX) && ns.length() > ISOLATED_SUFFIX.length() ? ns.substring(0, ns.length() - ISOLATED_SUFFIX.length()) : ns;
    }

    private static final String RESERVED_SUFFIX = "_legacy";

    /** The unit id ({@code <id>_l1201}) when {@code c} is a class of a side-by-side copy whose native build is installed, else null. */
    public static String copyBesideNative(Class<?> c) {
        if (c == null || !c.getName().startsWith("legacyconnector_relocated.")) return null;
        String unit = c.getModule().getName();
        if (unit == null || !unit.endsWith(ISOLATED_SUFFIX)) return null;
        String base = unit.substring(0, unit.length() - ISOLATED_SUFFIX.length());
        return net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded(base) ? unit : null;
    }

    /**
     * A saved-data name ({@code data/<name>.dat}) the copy chose is the native build's name too: the level kept whichever object came first and the other
     * build's code cast it to its own class. The copy's data gets the unit suffix; {@code code} is a lambda or object of the copy that tells its module.
     */
    public static String isolatedSavedDataName(Object code, String name) {
        if (name == null || code == null) return name;
        return copyBesideNative(code instanceof Class<?> k ? k : code.getClass()) != null ? name + ISOLATED_SUFFIX : name;
    }

    /**
     * A config file name the mod chose itself ({@code ars_nouveau/glyph_projectile.toml}) is the native build's file name too: FML refuses the second
     * registration ("config file conflict") and stops the game. The side-by-side copy's file gets the unit suffix ({@code glyph_projectile_l1201.toml}).
     */
    public static String isolatedConfigName(net.neoforged.fml.ModContainer container, String fileName) {
        if (fileName == null || !isolated(container)) return fileName;
        int dot = fileName.lastIndexOf('.');
        return dot > fileName.lastIndexOf('/') ? fileName.substring(0, dot) + ISOLATED_SUFFIX + fileName.substring(dot) : fileName + ISOLATED_SUFFIX;
    }

    /**
     * A registry the side-by-side copy of a library creates is the native build's registry (same namespace, same name): the copy creating it first made the
     * native build fail ("Registry with name aether:... was already instantiated once"). The copy is handed the registry of that name once it exists.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Supplier nativeRegistry(net.minecraft.resources.ResourceLocation name) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").info("Legacy Connector: registry {} of a side-by-side library copy is the native build's", name);
        return () -> {
            net.minecraft.core.Registry reg = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(name);
            return reg == null ? null : ForgeRegistryWrapper.of(reg);
        };
    }

    /**
     * The config file name of a mod that runs side-by-side next to its native build ({@code ars_nouveau_l1201}): both copies would claim the same explicit file
     * ({@code ars_nouveau/glyph_projectile.toml}), which NeoForge refuses. The isolated copy gets its own: the base id in the name becomes the copy's id, or the
     * copy's id is put in front when the name does not contain it. Other mods keep their name.
     */
    public static String isolatedConfigName(String modId, String fileName) {
        if (modId == null || fileName == null) return fileName;
        var m = java.util.regex.Pattern.compile("(.+)_l\\d{3,4}").matcher(modId);
        if (!m.matches()) return fileName;
        String base = m.group(1);
        var seg = java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(base) + "(?![A-Za-z0-9_])").matcher(fileName);
        return seg.find() ? seg.replaceFirst(java.util.regex.Matcher.quoteReplacement(modId)) : modId + "-" + fileName;
    }

    /**
     * Forge's {@code GameData.checkPrefix(name, warnOverrides)} (NeoForge removed it): a registry name without a namespace gets the namespace of the mod
     * being loaded ("minecraft" outside a mod), as Forge did; one with a namespace keeps it.
     */
    public static net.minecraft.resources.ResourceLocation gameDataCheckPrefix(String name, boolean warnOverrides) {
        int colon = name.lastIndexOf(':');
        if (colon >= 0) return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(name.substring(0, colon), name.substring(colon + 1));
        String mod = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mod == null ? "minecraft" : mod, name);
    }

    // ---- entities ------------------------------------------------------------------------------------------------------------

    /** {@code EntityType.Builder.setCustomClientFactory(..)}: the client spawns the type through it ({@code ClientSpawnFactories1201}). */
    public static <T extends net.minecraft.world.entity.Entity> net.minecraft.world.entity.EntityType.Builder<T> builderCustomClientFactory(
            net.minecraft.world.entity.EntityType.Builder<T> builder, java.util.function.BiFunction<?, ?, ?> factory) {
        org.kylebeep.legacyconnector.v1_20_1.ClientSpawnFactories1201.remember(builder, factory);
        return builder;
    }

    // ---- event bus ----------------------------------------------------------------------------------------------------------

    // ---- listeners on the wrong bus: Forge accepted them and never delivered the event; NeoForge throws ----

    private static boolean wrongBus(IllegalArgumentException e) {
        String m = String.valueOf(e.getMessage());
        return m.contains("not valid for this bus") || m.contains("not allowed on the common");
    }

    private static void ignoredWrongBus(IllegalArgumentException e) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").debug("Listener ignored (its event belongs to the other bus): {}", e.getMessage());
    }

    /**
     * Adds a listener that named the event class {@code asked} for {@code type}, that class or one below it. One for the base class {@code Event} asked for no
     * event of its own, so the report does not count the layer's events that never came against its mod.
     */
    @SuppressWarnings("rawtypes")
    private static void listen(Class<?> asked, net.neoforged.bus.api.IEventBus on, net.neoforged.bus.api.EventPriority priority, boolean receiveCanceled,
            Class<? extends net.neoforged.bus.api.Event> type, java.util.function.Consumer listener, net.neoforged.bus.api.IEventBus named, Object target) {
        if (asked == net.neoforged.bus.api.Event.class)
            org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201.addUncounted(on, priority, receiveCanceled, type, listener, named, target);
        else org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201.addListener(on, priority, receiveCanceled, type, listener, named, target);
    }

    /**
     * Registers a listener wrapped by the load guard. The bus finds a lambda's event type from the lambda's own class, which the wrapper would hide
     * (it would resolve to the abstract {@code Event}), so the type is resolved on the mod's listener first. An unresolvable one is registered unwrapped.
     * Forge also let a listener take an abstract event class (every subclass was delivered: {@code RegisterColorHandlersEvent},
     * {@code PlayerEvent}); NeoForge refuses it, so the listener is added for each concrete subclass ({@link #concreteEvents}). None on this side (client
     * events on a dedicated server): nothing is added, as the event never fires there.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T extends net.neoforged.bus.api.Event> void addGuarded(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority,
            boolean receiveCanceled, java.util.function.Consumer<T> listener) {
        if (copyOnGameBus(bus, listener)) return;
        Class<?> type = listenerEventType(listener);
        if (type == null) {
            bus.addListener(priority, receiveCanceled, listener);
            return;
        }
        java.util.function.Consumer<T> guarded = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod(), listener);
        net.neoforged.bus.api.IEventBus on = org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, type);
        if (!java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
            org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201.addListener(on, priority, receiveCanceled, (Class<T>) type, guarded, bus, listener);
            return;
        }
        java.util.List<Class<? extends net.neoforged.bus.api.Event>> types = concreteEvents((Class<? extends net.neoforged.bus.api.Event>) type);
        if (types.isEmpty()) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").debug("Listener for {} not added: no concrete subclass of it on this side", type.getName());
            return;
        }
        for (Class<? extends net.neoforged.bus.api.Event> t : types) listen(type, on, priority, receiveCanceled, t, guarded, bus, listener);
    }

    /** The event class a listener lambda or method reference takes (the way NeoForge's own {@code addListener(Consumer)} finds it), or null when it cannot be read. */
    static Class<?> listenerEventType(java.util.function.Consumer<?> listener) {
        try {
            Class<?> type = net.jodah.typetools.TypeResolver.resolveRawArgument(java.util.function.Consumer.class, listener.getClass());
            return type == net.jodah.typetools.TypeResolver.Unknown.class || !net.neoforged.bus.api.Event.class.isAssignableFrom(type) ? null : type;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static <T extends net.neoforged.bus.api.Event> void addListenerSafe(net.neoforged.bus.api.IEventBus bus, java.util.function.Consumer<T> listener) {
        if (bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS) bus = org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, listenerEventType(listener));
        try {
            addGuarded(bus, net.neoforged.bus.api.EventPriority.NORMAL, false, listener);
        } catch (IllegalArgumentException e) {
            if (!wrongBus(e)) throw e;
            ignoredWrongBus(e);
        }
    }

    /** Explicit event type recovered by the loader from a lambda's instantiated method type. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addListenerSafeTyped(net.neoforged.bus.api.IEventBus bus, java.util.function.Consumer<?> listener,
            Class<?> type) {
        addListenerSafeTyped(bus, net.neoforged.bus.api.EventPriority.NORMAL, false, listener, type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addListenerSafeTyped(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority,
            java.util.function.Consumer<?> listener, Class<?> type) {
        addListenerSafeTyped(bus, priority, false, listener, type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addListenerSafeTyped(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority, boolean receiveCanceled,
            java.util.function.Consumer<?> listener, Class<?> type) {
        if (type == null || !net.neoforged.bus.api.Event.class.isAssignableFrom(type)) {
            addListenerSafe(bus, priority, receiveCanceled, (java.util.function.Consumer) listener);
            return;
        }
        net.neoforged.bus.api.IEventBus on = org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, type);
        try {
            if (java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                for (Class<? extends net.neoforged.bus.api.Event> concrete : concreteEvents(type.asSubclass(net.neoforged.bus.api.Event.class))) {
                    listen(type, on, priority, receiveCanceled, concrete,
                            (java.util.function.Consumer) org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(
                                    org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod(), (java.util.function.Consumer) listener), bus, listener);
                }
            } else {
                org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201.addListener(on, priority, receiveCanceled, (Class) type, (java.util.function.Consumer) org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(
                        org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod(), (java.util.function.Consumer) listener), bus, listener);
            }
        } catch (IllegalArgumentException e) {
            if (!wrongBus(e)) throw e;
            ignoredWrongBus(e);
        }
    }

    public static <T extends net.neoforged.bus.api.Event> void addListenerSafe(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority,
            java.util.function.Consumer<T> listener) {
        try {
            addGuarded(bus, priority, false, listener);
        } catch (IllegalArgumentException e) {
            if (!wrongBus(e)) throw e;
            ignoredWrongBus(e);
        }
    }

    public static <T extends net.neoforged.bus.api.Event> void addListenerSafe(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority,
            boolean receiveCanceled, java.util.function.Consumer<T> listener) {
        try {
            addGuarded(bus, priority, receiveCanceled, listener);
        } catch (IllegalArgumentException e) {
            if (!wrongBus(e)) throw e;
            ignoredWrongBus(e);
        }
    }

    public static <T extends net.neoforged.bus.api.Event> void addListenerSafe(net.neoforged.bus.api.IEventBus bus, net.neoforged.bus.api.EventPriority priority,
            boolean receiveCanceled, Class<T> type, java.util.function.Consumer<T> listener) {
        if (copyOnGameBus(bus, listener)) return;
        // an abstract event class (rsgauges: PlayerInteractEvent) is spread over its concrete subclasses there, as for the other overloads
        addListenerSafeTyped(bus, priority, receiveCanceled, listener, type);
    }

    // ---- JDK reflection in mod code: Reflect1201 (no game classes; forge-call-rewrites.tsv names it). Kept for jars translated before. ----

    public static Object fieldGet(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        return Early1201.fieldGet(field, target);
    }

    public static void fieldSet(java.lang.reflect.Field field, Object target, Object value) throws IllegalAccessException {
        Early1201.fieldSet(field, target, value);
    }

    public static Object methodInvoke(java.lang.reflect.Method method, Object target, Object... args)
            throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
        return Early1201.methodInvoke(method, target, args);
    }

    public static java.lang.reflect.Constructor<?> classGetConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        return Early1201.classGetConstructor(owner, types);
    }

    public static Object proxyNewProxyInstance(ClassLoader loader, Class<?>[] interfaces, java.lang.reflect.InvocationHandler handler) {
        return Reflect1201.proxyNewProxyInstance(loader, interfaces, handler);
    }

    private static final java.util.Set<String> SKIPPED_REGISTERS =java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code DeferredRegister.register(bus)} of a library that runs next to its native 1.21.1 build ("side-by-side"): both copies register the library's own
     * ids ({@code citadel:lectern}), which the registry refuses twice. The copy loads after the native build (its mods.toml orders it so), and its register
     * adds only entries another mod put into it ({@link #addonCallIntoCopy}: an attribute a 1.20.1 addon registers through the library's API) that the native
     * build does not have. The copy's own entries are the native build's (renamed or removed ones too: no duplicate 1.20.1 content).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final java.util.Set<net.neoforged.neoforge.registries.DeferredRegister<?>> ATTACHED_REGISTERS =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * {@code DeferredRegister.register(IEventBus)} of a 1.20.1 mod. Forge attached a register as often as the mod asked (a second attach doubled the
     * entries and Forge warned about each); NeoForge throws "Cannot register DeferredRegister to more than one event bus" and the mod fails to construct.
     * The second attach is skipped.
     */
    public static void registerOnce(net.neoforged.neoforge.registries.DeferredRegister<?> register, net.neoforged.bus.api.IEventBus bus) {
        if (!ATTACHED_REGISTERS.add(register)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").info("Deferred register {} of {} attached a second time: skipped (Forge 1.20.1 allowed it)",
                    register.getRegistryKey().location(), register.getNamespace());
            return;
        }
        register.register(bus);
    }

    /**
     * One attach of a main class's constructor, contained on its own (loader {@code ConstructionRegisters1201}): a register class that cannot be loaded (it
     * needs an absent library) is the mod's construction failure as before, but the registers after it are still attached.
     */
    public static void registerOnceContained(Supplier<?> register, net.neoforged.bus.api.IEventBus bus) {
        attachContained(() -> registerOnce((net.neoforged.neoforge.registries.DeferredRegister<?>) register.get(), bus));
    }

    public static void skipIsolatedRegisterContained(Supplier<?> register, net.neoforged.bus.api.IEventBus bus) {
        attachContained(() -> skipIsolatedRegister((net.neoforged.neoforge.registries.DeferredRegister<?>) register.get(), bus));
    }

    public static void registerCallContained(net.neoforged.bus.api.IEventBus bus, Consumer<net.neoforged.bus.api.IEventBus> register) {
        attachContained(() -> register.accept(bus));
    }

    private static void attachContained(Runnable attach) {
        try {
            attach.run();
        } catch (LinkageError e) {
            org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.containConstruction(net.neoforged.fml.ModLoadingContext.get().getActiveNamespace(), e);
        }
    }

    public static void skipIsolatedRegister(net.neoforged.neoforge.registries.DeferredRegister<?> register, net.neoforged.bus.api.IEventBus bus) {
        if (!ATTACHED_REGISTERS.add(register)) return;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.registries.RegisterEvent.class, event -> {
            if (!event.getRegistryKey().equals(register.getRegistryKey())) return;
            net.minecraft.core.Registry<?> registry = event.getRegistry();
            java.util.Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, Supplier<?>> entries = isolatedEntries(register);
            int added = 0, kept = 0;
            for (var e : entries.entrySet()) {
                ResourceLocation id = e.getKey().getId();
                if (registry.containsKey(id) || !ADDON_ENTRIES.contains(register.getRegistryKey().location() + "|" + id)) {
                    kept++;
                    continue;
                }
                Supplier<?> supplier = e.getValue();
                event.register((net.minecraft.resources.ResourceKey) register.getRegistryKey(), id, (Supplier) supplier);
                added++;
            }
            if (added > 0 || SKIPPED_REGISTERS.add(String.valueOf(register.getNamespace()) + "/" + register.getRegistryKey().location()))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").info(
                        "Deferred register {} of an isolated library: {} own entr(ies) left to the native build, {} addon entr(ies) added", register.getRegistryKey().location(), kept, added);
        });
    }

    /** Entries another mod put into a side-by-side copy's register ({@code registry|id}): the copy registers these when the native build lacks them. */
    private static final java.util.Set<String> ADDON_ENTRIES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final String RELOCATED = "legacyconnector_relocated.";

    /**
     * A register call made by a side-by-side copy's class (relocated package) on behalf of another mod: an addon calling the library's registration API
     * ({@code PerkAttributes.registerAttribute} of a 1.20.1 addon). Decided by the call stack: the first class that is not the layer's is the copy's, and a
     * class further up belongs to another mod's module.
     */
    private static boolean addonCallIntoCopy() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> {
            boolean inCopy = false;
            String copyModule = null;
            for (var it = frames.iterator(); it.hasNext(); ) {
                Class<?> c = it.next().getDeclaringClass();
                String n = c.getName();
                if (!inCopy) {
                    if (n.startsWith("legacyconnector.") || n.startsWith("org.kylebeep.") || n.startsWith("java.") || n.startsWith("jdk.")) continue;
                    if (!n.startsWith(RELOCATED)) return false;
                    inCopy = true;
                    copyModule = c.getModule().getName();
                    continue;
                }
                if (n.startsWith(RELOCATED) || n.startsWith("legacyconnector.") || n.startsWith("org.kylebeep.") || n.startsWith("java.") || n.startsWith("jdk.")
                        || n.startsWith("kotlin.")) continue;
                String module = c.getModule().getName();
                if (module == null || module.equals(copyModule) || module.equals("minecraft") || module.equals("neoforge") || module.startsWith("fml")
                        || module.startsWith("net.neoforged") || module.startsWith("cpw.") || module.equals("legacyconnector")) continue;
                return true;
            }
            return false;
        });
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, Supplier<?>> isolatedEntries(net.neoforged.neoforge.registries.DeferredRegister<?> register) {
        try {
            java.lang.reflect.Field f = net.neoforged.neoforge.registries.DeferredRegister.class.getDeclaredField("entries");
            f.setAccessible(true);
            return new java.util.LinkedHashMap<>((java.util.Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, Supplier<?>>) f.get(register));
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").warn("Cannot read the entries of deferred register {}: {}", register.getRegistryKey().location(), e.toString());
            return java.util.Map.of();
        }
    }

    /** A register event handler goes through the guarded path, which keeps Forge 1.20.1's register event order (RegisterOrder1201). */
    private static boolean hasRegisterEventSubscriber(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : Declared.methods(c)) {
                if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == net.neoforged.neoforge.registries.RegisterEvent.class
                        && m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class)) return true;
            }
        }
        return false;
    }

    private static boolean hasSubscriber(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : Declared.methods(c)) if (m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class)) return true;
        }
        return false;
    }

    /** {@code BusBuilder.setTrackPhases(boolean)}: NeoForge's bus always tracks phases; the builder remembers the setting. */
    public static net.neoforged.bus.api.BusBuilder busBuilderTrackPhases(net.neoforged.bus.api.BusBuilder builder, boolean track) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.EventBuses1201.setTrackPhases(builder, track);
    }

    /** {@code BusBuilder.useModLauncher()}: NeoForge's bus has no separate mod-launcher mode; the builder is unchanged. */
    public static net.neoforged.bus.api.BusBuilder busBuilderUseModLauncher(net.neoforged.bus.api.BusBuilder builder) {
        return builder;
    }

    /** Forge accepted {@code bus.register(obj)} for an object without subscriber methods (a mod registering its main class "just in case"); NeoForge throws. */
    public static void busRegister(net.neoforged.bus.api.IEventBus bus, Object target) {
        // Forge's register returned at once for a target the bus already had, whichever path put it there (Subscriptions1201)
        if (target == null || !org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201.claim(bus, target)) return;
        try {
            busRegister0(bus, target);
        } catch (RuntimeException | LinkageError e) {
            if (!otherDist(e)) org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201.release(bus, target);
            // listing the listener's methods resolves every signature: a method typed with a class of the other dist (a client-only particle factory
            // getter on a dedicated server) fails the whole registration. Its handlers are found in the class file and bound one by one instead.
            if (!otherDist(e)) throw e;
            try {
                org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201.detach(bus, target);
                bus.unregister(target);
            } catch (RuntimeException | LinkageError notRegistered) {
                // nothing was attached
            }
            registerFromClassFile(bus, target);
            onModBus(bus, target);
        }
    }

    /**
     * {@code IEventBus.unregister(target)} of a translated mod: every handler goes, those the layer put on the bus in the target's place too (a listener per
     * handler method, a guarded or filtered consumer), and the target may be registered again afterwards, as in Forge.
     */
    public static void busUnregister(net.neoforged.bus.api.IEventBus bus, Object target) {
        org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201.release(bus, target);
        bus.unregister(target);
    }

    /** A class of the other physical side: missing ({@code NoClassDefFoundError}) or refused by the dist cleaner. */
    static boolean otherDist(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof NoClassDefFoundError) return true;
            if (t.getMessage() != null && t.getMessage().contains("for invalid dist")) return true;
        }
        return false;
    }

    /**
     * Registers the {@code @SubscribeEvent} methods of {@code target} (an object: its instance methods; a Class: its static ones) without listing the class's
     * methods: they are read from the class file and bound with method handles, which resolve only the handler's own signature. A handler whose event class
     * belongs to the other dist is left out (Forge stripped such {@code @OnlyIn} handlers too).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void registerFromClassFile(net.neoforged.bus.api.IEventBus bus, Object target) {
        boolean isClass = target instanceof Class<?>;
        Class<?> type = isClass ? (Class<?>) target : target.getClass();
        org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201");
        int bound = 0;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (String[] h : SubscriberScan1201.subscriberMethods(c)) {
                boolean isStatic = h[2] != null;
                if (isStatic != isClass) continue;
                try {
                    Class<?> eventType = Class.forName(org.objectweb.asm.Type.getArgumentTypes(h[1])[0].getClassName(), false, c.getClassLoader());
                    if (!net.neoforged.bus.api.Event.class.isAssignableFrom(eventType)) continue;
                    java.lang.invoke.MethodType mt = java.lang.invoke.MethodType.fromMethodDescriptorString(h[1], c.getClassLoader());
                    java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup());
                    java.lang.invoke.MethodHandle mh = isStatic ? lookup.findStatic(c, h[0], mt) : lookup.findVirtual(c, h[0], mt).bindTo(target);
                    net.neoforged.bus.api.EventPriority priority = h[3] == null ? net.neoforged.bus.api.EventPriority.NORMAL : net.neoforged.bus.api.EventPriority.valueOf(h[3]);
                    boolean receiveCanceled = "true".equals(h[4]);
                    java.util.List<Class<? extends net.neoforged.bus.api.Event>> types = java.lang.reflect.Modifier.isAbstract(eventType.getModifiers())
                            ? concreteEvents((Class<? extends net.neoforged.bus.api.Event>) eventType) : java.util.List.of((Class<? extends net.neoforged.bus.api.Event>) eventType);
                    for (Class<? extends net.neoforged.bus.api.Event> t : types) {
                        try {
                            listen(eventType, org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, t), priority, receiveCanceled, t, (java.util.function.Consumer) org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(
                                    org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod(), (java.util.function.Consumer) event -> {
                                try {
                                    mh.invoke(event);
                                } catch (RuntimeException | Error ex) {
                                    throw ex;
                                } catch (Throwable ex) {
                                    throw new RuntimeException(ex);
                                }
                            }), org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, t), target);
                            bound++;
                        } catch (IllegalArgumentException ignored) {
                            // an event of the other bus: Forge never delivered it here either
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    if (!otherDist(e) && !(e instanceof ClassNotFoundException)) {
                        log.warn("Cannot bind event handler {}.{}{}: {}", c.getName(), h[0], h[1], e.toString());
                    }
                }
            }
        }
        log.info("Event listener {} has methods typed with classes of the other side; bound {} handler(s) from its class file", type.getName(), bound);
    }

    private static void busRegister0(net.neoforged.bus.api.IEventBus bus, Object target) {
        if (copyOnGameBus(bus, target)) return;
        // a config event handler goes through the per-method wrapper (it tolerates the config read at the unload, see registerEachMethod)
        for (java.lang.reflect.Method m : Declared.publicMethods(target.getClass())) {
            if (m.getParameterCount() == 1 && m.getAnnotation(net.neoforged.bus.api.SubscribeEvent.class) != null
                    && m.getParameterTypes()[0] == net.neoforged.fml.event.config.ModConfigEvent.class) {
                registerEachMethod(bus, target);
                onModBus(bus, target);
                return;
            }
        }
        // an object or class a translated mod puts on its own mod bus goes through the guarded per-method path: a load-phase handler that throws is contained
        // (a class's static handlers too: Apotheosis registers its client module class, whose item colour handler stopped the client from Minecraft's
        // constructor when one of its items was missing)
        String active = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
        Class<?> listenerType = target instanceof Class<?> c ? c : target.getClass();
        if (bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS && active != null
                && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(active)
                && hasSubscriber(listenerType)) {
            // Game-bus callbacks run while worlds and client levels are created, after mod loading. Keep failures in one translated
            // mod's callback from aborting login or world loading for every other mod.
            registerEachMethod(bus, target);
            onModBus(bus, target);
            return;
        }
        if (active != null && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(active)
                && (bus == legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()).getEventBus() || hasRegisterEventSubscriber(listenerType))
                && hasSubscriber(listenerType)) {
            registerEachMethod(bus, target);
            // the object is on its mod bus now: a game bus registration of it must not route its mod bus handlers there a second time (registerSplit)
            onModBus(bus, target);
            return;
        }
        // a handler of the HUD's events is wrapped (none comes while the HUD is hidden); the bus itself would call it always
        for (java.lang.reflect.Method m : listenerCandidates(listenerType, target instanceof Class<?>)) {
            if (m.getParameterCount() == 1 && m.getAnnotation(net.neoforged.bus.api.SubscribeEvent.class) != null
                    && (org.kylebeep.legacyconnector.core.client.HudShown.isHudEvent(m.getParameterTypes()[0])
                    || org.kylebeep.legacyconnector.v1_13_2.migrate.UnpostedEvents1132.never(m.getDeclaringClass(), m.getParameterTypes()[0]))) {
                registerEachMethod(bus, target);
                onModBus(bus, target);
                return;
            }
        }
        try {
            bus.register(target);
            org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201.registered(bus, target);
            onModBus(bus, target);
        } catch (IllegalArgumentException e) {
            String message = e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : e.getMessage();
            // register may have attached the methods it checked before the one it refused; every fallback below registers the methods again, and a handler
            // left attached twice ran twice per event (a loot table handler added its pool twice: "Attempted to add a duplicate pool", no world loads)
            try {
                bus.unregister(target);
            } catch (RuntimeException notRegistered) {
                // nothing was attached
            }
            if (message != null && message.contains("IModBusEvent events are not allowed")) {
                registerSplit(bus, target);
                return;
            }
            // Forge called a static @SubscribeEvent method of an object registered as an instance; NeoForge insists on register(Class) for it
            if (message != null && message.contains("to NOT be static")) {
                registerEachMethod(bus, target);
                return;
            }
            if (message != null && message.contains("Cannot register listeners for abstract class")) {
                registerEachMethod(bus, target);
                return;
            }
            // Forge's register(Class) took the class's static handlers and ignored its instance ones (Apotheosis registers its client module class, whose
            // handlers are instance methods it never meant for that call); NeoForge refuses the class. registerEachMethod keeps Forge's choice: statics only.
            if (message != null && message.contains("to be static")) {
                registerEachMethod(bus, target);
                return;
            }
            // Forge also registered the @SubscribeEvent methods a superclass declares (Cyclops Core mods extend ModBase); NeoForge refuses the object
            if (message != null && message.contains("however its supertype")) {
                registerEachMethod(bus, target);
                return;
            }
            if (e.getMessage() == null || !e.getMessage().contains("no @SubscribeEvent methods")) throw e;
            if (e.getMessage() == null) throw e;
            if (e.getMessage().contains("no @SubscribeEvent methods")) return;
            // Forge ignored a subscriber method whose event belongs to the other bus (Citadel registers itself on the game bus with a ModConfigEvent
            // handler); NeoForge rejects the whole object. The other methods are registered one by one, the foreign one is dropped.
            if (!e.getMessage().contains("not valid for this bus")) throw e;
            registerEachMethod(bus, target);
        }
    }

    /**
     * Automatic subscription of a {@code @Mod.EventBusSubscriber} class whose hierarchy has instance {@code @SubscribeEvent} methods (Citadel's proxies):
     * Forge registered the class for its static methods and ignored the others; NeoForge rejects the class. The loader removes the annotation and has the
     * mod's main class constructor call this instead.
     *
     * @param owner a class of the mod (its class loader loads the subscriber)
     * @param bus {@code MOD} or {@code GAME}/{@code FORGE}
     * @param dists comma separated {@code CLIENT}/{@code DEDICATED_SERVER}, empty for both
     */
    public static void subscribeStatics(Class<?> owner, String bus, String dists, String className) {
        net.neoforged.api.distmarker.Dist dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (!dists.isEmpty() && !java.util.Arrays.asList(dists.split(",")).contains(dist.name())) return;
        try {
            Class<?> type = Class.forName(className, true, owner.getClassLoader());
            net.neoforged.bus.api.IEventBus target = bus.equals("MOD") ? legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()).getEventBus() : net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            if (copyOnGameBus(target, type)) return;
            registerEachMethod(target, type);
        } catch (ClassNotFoundException | LinkageError e) {
            // contained like the subscriber classes FML would have registered: put on the mod, its other classes still register
            String mod = null;
            try {
                mod = net.neoforged.fml.ModLoadingContext.get().getActiveContainer().getModId();
            } catch (RuntimeException ignored) {
                // no active mod: logged below
            }
            boolean contained = false;
            if (mod != null && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(mod)
                    && org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.containmentEnabled()) {
                try {
                    org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.containSubscriber(mod, className, e);
                    contained = true;
                } catch (Throwable notContained) {
                    // after loading: only the warning, as before
                }
            }
            if (!contained) {
                // a failed static initializer: its own exception is the one that says why (the class's later uses only say "Could not initialize class")
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Subscribers").warn("Subscriber class {} could not be loaded: {}", className, e.toString(),
                        e instanceof ExceptionInInitializerError ? e : null);
            }
        }
    }

    /**
     * The methods Forge's {@code EventBus.register} looked at. For a {@code Class} (static handlers) Forge took {@code getMethods()}: the public ones only, so a
     * private method of a common subscriber class may name a client class (a lambda of client-only item properties taking {@code ClientLevel}) and the class
     * still registered on a dedicated server; {@code getDeclaredMethods()} would load that client class and fail. For an object Forge read the declared methods
     * of the class and its supertypes.
     */
    static java.util.List<java.lang.reflect.Method> listenerCandidates(Class<?> type, boolean isClass) {
        if (isClass) return java.util.Arrays.asList(Declared.publicMethods(type));
        // one method per signature, as Forge's getMethods() gave: a subclass that overrides an @SubscribeEvent method of its parent (Apotheosis's
        // ModularDeferredHelper.register over Placebo's DeferredHelper.register) had a listener for each declaration, and the parent's Method, invoked on the
        // instance, dispatched to the override again: every RegisterEvent reached it twice ("Adding duplicate key"). The most derived declaration is kept, or
        // the parent's when only the parent carries the annotation (invoking it still reaches the override, as on Forge). Private methods override nothing.
        java.util.Map<String, java.lang.reflect.Method> bySignature = new java.util.LinkedHashMap<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : Declared.methods(c)) {
                if (m.isBridge() || m.isSynthetic()) continue;
                String key = (java.lang.reflect.Modifier.isPrivate(m.getModifiers()) ? c.getName() + "#" : "") + m.getName()
                        + java.util.Arrays.toString(m.getParameterTypes());
                java.lang.reflect.Method seen = bySignature.get(key);
                if (seen == null) bySignature.put(key, m);
                else if (!seen.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class) && m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class))
                    bySignature.put(key, m);
            }
        }
        return new java.util.ArrayList<>(bySignature.values());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerEachMethod(net.neoforged.bus.api.IEventBus bus, Object target) {
        boolean isClass = target instanceof Class<?>;
        Class<?> type = isClass ? (Class<?>) target : target.getClass();
        for (java.lang.reflect.Method m : listenerCandidates(type, isClass)) {
            net.neoforged.bus.api.SubscribeEvent sub = m.getAnnotation(net.neoforged.bus.api.SubscribeEvent.class);
            if (sub == null || m.getParameterCount() != 1) continue;
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) != isClass) continue;
            if (!net.neoforged.bus.api.Event.class.isAssignableFrom(m.getParameterTypes()[0])) continue;
            Class<? extends net.neoforged.bus.api.Event> eventType = (Class<? extends net.neoforged.bus.api.Event>) m.getParameterTypes()[0];
            m.setAccessible(true);
            net.neoforged.bus.api.IEventBus on = org.kylebeep.legacyconnector.v1_13_2.migrate.MainBus1132.busOf(bus, eventType);
            if (on != bus && ON_MOD_BUS.contains(target)) continue; // there already, as in registerSplit
            java.util.List<Class<? extends net.neoforged.bus.api.Event>> types = java.lang.reflect.Modifier.isAbstract(eventType.getModifiers())
                    ? concreteEvents(eventType) : java.util.List.of(eventType);
            for (Class<? extends net.neoforged.bus.api.Event> t : types) {
                if (org.kylebeep.legacyconnector.v1_13_2.migrate.UnpostedEvents1132.never(m.getDeclaringClass(), t)) continue;
                try {
                    java.util.function.Consumer callback = event -> {
                        try {
                            m.invoke(java.lang.reflect.Modifier.isStatic(m.getModifiers()) ? null : target, event);
                        } catch (java.lang.reflect.InvocationTargetException ex) {
                            // Forge 1.20.1 kept the spec's values readable after the unload (CoFH Core refreshes its settings from the Unloading event at server stop);
                            // NeoForge clears the loaded config first, so a ConfigValue read fails with "Cannot get config value before config is loaded"
                            if (event instanceof net.neoforged.fml.event.config.ModConfigEvent.Unloading && ex.getCause() instanceof IllegalStateException) return;
                            throw ex.getCause() instanceof RuntimeException r ? r : new RuntimeException(ex.getCause());
                        } catch (IllegalAccessException ex) {
                            throw new IllegalStateException(ex);
                        }
                    };
                    String mod = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
                    java.util.function.Consumer guarded = (java.util.function.Consumer) (on == net.neoforged.neoforge.common.NeoForge.EVENT_BUS
                            ? org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guardGame(mod, callback)
                            : org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(mod, callback));
                    listen(eventType, on, sub.priority(), sub.receiveCanceled(), t, guarded, bus, target);
                    if (on != bus) routed(target, guarded);
                } catch (IllegalArgumentException ignored) {
                    // an event of the other bus: Forge never delivered it here either
                }
            }
        }
    }


    /** The entries of the module or jar a class comes from (the game's own jar is a union file system, which has no default-file-system path). */
    /** The id of the loaded mod whose jar is the named module, or null. */
    private static String fileIdOfModule(String module) {
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            var jar = info.getFile().getSecureJar();
            if (jar != null && module.equals(jar.name()) && !info.getMods().isEmpty()) return info.getMods().get(0).getModId();
        }
        return null;
    }

    private static java.util.List<String> classNames(Class<?> base) throws Exception {
        java.util.List<String> names = new java.util.ArrayList<>();
        // the mod file of the module (the game's own jar is a union file system: no default-file-system path, no module listing)
        try {
            // NeoForge's own events, or this layer's facade events (a union file system too when the layer runs from its mod jar)
            String owner = base.getName().startsWith("net.neoforged.neoforge.") ? "neoforge"
                    : base.getModule() != null && base.getModule().isNamed() ? fileIdOfModule(base.getModule().getName()) : null;
            var file = owner == null ? null : net.neoforged.fml.ModList.get().getModFileById(owner);
            if (file != null) {
                java.nio.file.Path root = file.getFile().getSecureJar().getRootPath();
                try (var walk = java.nio.file.Files.walk(root)) {
                    walk.forEach(p -> {
                        String n = root.relativize(p).toString().replace(java.io.File.separatorChar, '/');
                        if (n.endsWith(".class")) names.add(n);
                    });
                }
                return names;
            }
        } catch (RuntimeException | java.io.IOException ignored) {
            // the jar path below
        }
        java.net.URL where = base.getProtectionDomain().getCodeSource() == null ? null : base.getProtectionDomain().getCodeSource().getLocation();
        if (where != null) {
            java.nio.file.Path path = java.nio.file.Path.of(where.toURI());
            if (java.nio.file.Files.isDirectory(path)) {
                try (var walk = java.nio.file.Files.walk(path)) {
                    walk.filter(p -> p.toString().endsWith(".class")).forEach(p -> names.add(path.relativize(p).toString().replace(java.io.File.separatorChar, '/')));
                }
                return names;
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(path.toFile())) {
                var entries = zip.entries();
                while (entries.hasMoreElements()) names.add(entries.nextElement().getName());
            }
        }
        return names;
    }

    private static final java.util.Map<Class<?>, java.util.List<Class<? extends net.neoforged.bus.api.Event>>> CONCRETE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Forge let a handler listen to an abstract event class (every subclass is delivered: {@code ExplosionEvent}, {@code PlayerEvent}, {@code AdvancementEvent});
     * NeoForge refuses it. The concrete subclasses of all loaded mods are found once and the handler is registered for each
     * ({@link org.kylebeep.legacyconnector.v1_20_1.ParentEvents1201}).
     */
    /**
     * Whether a class file of the base's jar may hold a concrete subclass worth loading: NeoForge's event packages and the base's own. On a dedicated server
     * a client package is never loaded (its events cannot be posted there, and loading a client-only class such as {@code ScreenEvent} makes FML's dist
     * cleaner report an error for each one).
     */
    static boolean subclassCandidate(String entry, String own, boolean dedicatedServer) {
        if (!entry.endsWith(".class")) return false;
        if (!entry.startsWith("net/neoforged/neoforge/event/") && !entry.startsWith("net/neoforged/neoforge/client/event/") && !entry.startsWith(own)) return false;
        return !dedicatedServer || !(entry.startsWith("net/neoforged/neoforge/client/") || entry.contains("/client/"));
    }

    public static java.util.List<Class<? extends net.neoforged.bus.api.Event>> concreteEvents(Class<? extends net.neoforged.bus.api.Event> abstractType) {
        return CONCRETE.computeIfAbsent(abstractType, base -> {
            java.util.List<Class<?>> found = new java.util.ArrayList<>();
            net.neoforged.api.distmarker.Dist dist = net.neoforged.fml.loading.FMLEnvironment.dist;
            boolean server = dist != null && !dist.isClient();
            try {
                java.util.Collection<String> below = org.kylebeep.legacyconnector.v1_20_1.ParentEvents1201.below(base);
                java.util.Collection<String> names = below;
                if (below == null) {
                    // not in a scanned mod: the entries of the class's own jar and the layer's Forge events
                    names = new java.util.ArrayList<>();
                    // the base's own package too: the layer's abstract facade events (TickEvent, RenderGuiOverlayEvent) keep their subclasses beside them
                    String own = base.getPackageName().replace('.', '/') + "/";
                    for (String n : classNames(base)) if (subclassCandidate(n, own, server)) names.add(n.substring(0, n.length() - 6));
                    for (String n : classNames(ForgeApi1201.class)) if (subclassCandidate(n, LAYER_EVENTS, server)) names.add(n.substring(0, n.length() - 6));
                }
                for (String n : names) {
                    if (below != null && server && !subclassCandidate(n + ".class", "", true)) continue;
                    try {
                        // through the game's class loader: the one of the base class Event, or of an FML event, does not know the classes above it
                        found.add(Class.forName(n.replace('/', '.'), false, ForgeApi1201.class.getClassLoader()));
                    } catch (Throwable ignored) {
                        // a client class on a server and the like: not an event this side can get
                    }
                }
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").warn("Could not list the subclasses of {}: {}", base.getName(), e.toString());
            }
            return org.kylebeep.legacyconnector.v1_20_1.ParentEvents1201.registered(abstractType, found);
        });
    }

    private static final String LAYER_EVENTS = "legacyconnector/v1_20_1/net/minecraftforge/";

    /**
     * Forge 1.20.1 let an object on the Forge bus hold handlers of mod bus events (Twigs' {@code BuildCreativeModeTabContentsEvent} listener); NeoForge
     * refuses the whole object. Each {@code @SubscribeEvent} method is registered on its own bus instead: mod bus events on the mod's bus, the rest on {@code bus}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    /** Objects the mods registered on their mod bus (identity), and the mod bus listeners {@link #registerSplit} added for game bus objects. */
    private static final java.util.Set<Object> ON_MOD_BUS = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final java.util.Map<Object, java.util.List<java.util.function.Consumer<?>>> ROUTED = new java.util.IdentityHashMap<>();

    /**
     * A successful register on the active mod's own bus. Mod bus handlers that {@link #registerSplit} had moved there from a game bus registration of
     * the same object are taken away again: Forge never ran a mod bus event's handler through the game bus, so with both registrations it ran once.
     */
    private static synchronized void onModBus(net.neoforged.bus.api.IEventBus bus, Object target) {
        net.neoforged.bus.api.IEventBus modBus = activeModBus();
        if (modBus == null || bus != modBus) return;
        ON_MOD_BUS.add(target);
        java.util.List<java.util.function.Consumer<?>> routed = ROUTED.remove(target);
        if (routed != null) for (var consumer : routed) modBus.unregister(consumer);
    }

    private static net.neoforged.bus.api.IEventBus activeModBus() {
        try {
            var container = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
            return container == null ? null : container.getEventBus();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Event types Forge 1.20.1 posted on the mod bus only, also when the mod's handler sat on an object registered to the Forge bus: Forge's game bus accepted
     * such a listener and never called it. {@link #registerSplit} leaves them out instead of moving them to the mod bus. The overlay registration (a mod that
     * also registers the object on the mod bus would get its overlays twice) and the config events ({@code ModConfigEvent} was an {@code IModBusEvent}, fired
     * by the mod container: Toast Control's game bus {@code Loading} handler casts the toast component the mod installs in client setup, which runs after the
     * first load, and threw when the handler was moved to the mod bus).
     */
    static boolean forgeModBusOnly(Class<?> eventType) {
        return eventType.getName().equals("legacyconnector.v1_20_1.net.minecraftforge.client.event.RegisterGuiOverlaysEvent")
                || net.neoforged.fml.event.config.ModConfigEvent.class.isAssignableFrom(eventType);
    }

    private static synchronized void routed(Object target, java.util.function.Consumer<net.neoforged.bus.api.Event> listener) {
        ROUTED.computeIfAbsent(target, k -> new java.util.ArrayList<>()).add(listener);
    }

    private static synchronized void registerSplit(net.neoforged.bus.api.IEventBus bus, Object target) {
        net.neoforged.bus.api.IEventBus modBus = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()).getEventBus();
        boolean isClass = target instanceof Class<?>;
        Class<?> type = isClass ? (Class<?>) target : target.getClass();
        for (java.lang.reflect.Method method : isClass ? Declared.publicMethods(type) : Declared.methods(type)) { // a Class: public only, as Forge (listenerCandidates)
            net.neoforged.bus.api.SubscribeEvent sub = method.getAnnotation(net.neoforged.bus.api.SubscribeEvent.class);
            if (sub == null || method.getParameterCount() != 1 || !net.neoforged.bus.api.Event.class.isAssignableFrom(method.getParameterTypes()[0])) continue;
            boolean isStatic = java.lang.reflect.Modifier.isStatic(method.getModifiers());
            // Forge's register(Object) took the instance methods only and register(Class) the static ones: a static handler of an object registered as an
            // instance (the main class, also an @EventBusSubscriber) ran once, through the class ("Duplicate DefaultAttributes entry" when it ran twice)
            if (isStatic != isClass) continue;
            Class<? extends net.neoforged.bus.api.Event> eventType = (Class<? extends net.neoforged.bus.api.Event>) method.getParameterTypes()[0];
            // Forge posted the overlay registration on the mod bus only, so a handler of it on a game bus object never ran; mods that also
            // register the same object on the mod bus would get their overlays twice (Paojiao134, paojiao-connector).
            if (forgeModBusOnly(eventType)) continue;
            method.setAccessible(true);
            boolean modEvent = net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(eventType) && modBus != null;
            // the object is on the mod bus already (Forge ran the handler there, once): the game bus copy never ran
            if (modEvent && ON_MOD_BUS.contains(target)) continue;
            net.neoforged.bus.api.IEventBus where = modEvent ? modBus : bus;
            java.util.function.Consumer<net.neoforged.bus.api.Event> listener = event -> {
                try {
                    method.invoke(isStatic ? null : target, event);
                } catch (java.lang.reflect.InvocationTargetException ex) {
                    throw new RuntimeException(ex.getCause());
                } catch (IllegalAccessException ex) {
                    throw new IllegalStateException(ex);
                }
            };
            // a mod-bus handler (setup, registration, config events) gets the load guard, as one added with addListener does: a translated mod that
            // throws there is contained instead of stopping every mod's start
            String active = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
            listener = modEvent ? org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guard(active, listener)
                    : org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.guardGame(active, listener);
            // Forge delivered every subclass's event to a listener of an abstract one (BlockUI's RenderGuiOverlayEvent handler); NeoForge refuses the type
            java.util.List<Class<? extends net.neoforged.bus.api.Event>> types = java.lang.reflect.Modifier.isAbstract(eventType.getModifiers())
                    ? concreteEvents(eventType) : java.util.List.of(eventType);
            for (Class<? extends net.neoforged.bus.api.Event> t : types) listen(eventType, where, sub.priority(), sub.receiveCanceled(), t, listener, bus, target);
            if (modEvent) ROUTED.computeIfAbsent(target, k -> new java.util.ArrayList<>()).add(listener);
        }
    }

    /**
     * {@code DeferredRegister.register(name, supplier)}: a value that is a {@code Codec} made by {@code RecordCodecBuilder.create} is registered as the
     * {@code MapCodec} inside it (registries of codecs such as the global loot modifier serializers hold map codecs in 1.21.1).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    /** The registry and id whose deferred-register supplier runs on this thread (see {@link #suppliedByDeferredRegister}). */
    private static final ThreadLocal<String[]> SUPPLYING = new ThreadLocal<>();

    /**
     * Whether {@code id} of {@code registry} is the entry whose deferred-register supplier is running on this thread. A supplier that also registers its
     * value under its own id ({@code Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab)} inside it: Balm's creative tabs) was harmless on
     * Forge 1.20.1, which let an entry be registered again; 1.21.1 refuses the deferred register's own registration that follows ("Adding duplicate key").
     * That inner registration is left to the deferred register.
     */
    public static boolean suppliedByDeferredRegister(net.minecraft.core.Registry<?> registry, ResourceLocation id) {
        String[] s = SUPPLYING.get();
        return s != null && s[1].equals(id.toString()) && s[0].equals(registry.key().location().toString());
    }

    /** The id whose deferred-register supplier for {@code registry} runs on this thread, or null (a constructor that needs its entry's id). */
    public static ResourceLocation supplyingId(net.minecraft.resources.ResourceKey<?> registry) {
        String[] s = SUPPLYING.get();
        return s != null && s[0].equals(registry.location().toString()) ? ResourceLocation.tryParse(s[1]) : null;
    }

    public static DeferredHolder drRegister(DeferredRegister register, String name, Supplier supplier) {
        if (addonCallIntoCopy()) ADDON_ENTRIES.add(register.getRegistryKey().location() + "|" + register.getNamespace() + ":" + name);
        // Forge 1.20.1 let a mod replace a built-in entry (a deferred register in the minecraft namespace re-registering minecraft:poison); 1.21.1 refuses
        // ("Adding duplicate key") and the whole RegisterEvent fails. The built-in entry stays and the mod's holder points at it.
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(register.getNamespace(), name);
        net.minecraft.core.Registry<?> builtIn = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(register.getRegistryKey().location());
        if (builtIn != null && builtIn.containsKey(id)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn(
                    "Legacy Connector: mod '{}' replaces built-in {} entry {}; 1.21.1 cannot replace a registered entry, the built-in one is kept",
                    net.neoforged.fml.ModLoadingContext.get().getActiveNamespace(), register.getRegistryKey().location(), id);
            return DeferredHolder.create(register.getRegistryKey(), id);
        }
        var entry = new EarlyHolder1201.Entry<Object>(() -> {
            Object value;
            java.util.List<Object> outer = org.kylebeep.legacyconnector.v1_20_1.StandInOrphans1201.begin();
            boolean failed = true;
            String[] outerSupplying = SUPPLYING.get();
            SUPPLYING.set(new String[] {register.getRegistryKey().location().toString(), id.toString()});
            try {
                value = supplier.get();
                if (value == null) throw new NullPointerException("The supplier of " + register.getRegistryKey().location() + " entry '" + name + "' returned null");
                // Forge 36 to 40 named the entry here (setRegistryName); a mod's own entry type reads the name from its own field
                org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.nameDeferredEntry(value, id);
                failed = false;
            } catch (RuntimeException | LinkageError ex) {
                org.kylebeep.legacyconnector.v1_20_1.StandInOrphans1201.end(outer, true);
                outer = null;
                value = standIn(register.getRegistryKey(), register.getNamespace() + ":" + name, ex);
            } finally {
                if (!failed) org.kylebeep.legacyconnector.v1_20_1.StandInOrphans1201.end(outer, false);
                SUPPLYING.set(outerSupplying);
            }
            return deferredValue(register.getRegistryKey(), value);
        });
        DeferredHolder holder;
        try {
            holder = register.register(name, entry);
        } catch (IllegalStateException late) {
            holder = registerLate(register, id, entry, late);
        }
        org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.record(register.getRegistryKey(), id, entry);
        if (holder.getClass() == DeferredHolder.class) {
            EarlyHolder1201 early = new EarlyHolder1201(holder.getKey(), entry);
            listed(register, holder, early);
            return early;
        }
        listed(register, holder, holder);
        return holder;
    }

    private static final class RegisterEntries {
        static final java.lang.reflect.Field FIELD = field();

        private static java.lang.reflect.Field field() {
            try {
                java.lang.reflect.Field f = DeferredRegister.class.getDeclaredField("entries");
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Legacy Connector: DeferredRegister.getEntries() holds other holder objects than register() returned", e);
                return null;
            }
        }
    }

    /**
     * {@code register.getEntries()} holds the very object {@code register(name, supplier)} returned, as Forge 1.20.1's did: a mod filters its creative tab
     * with {@code entry != ITEM}. {@code made} is the holder NeoForge's register filed; the entry keeps its place in the order when it is the last one.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void listed(DeferredRegister register, DeferredHolder made, DeferredHolder returned) {
        if (RegisterEntries.FIELD == null) return;
        try {
            java.util.Map entries = (java.util.Map) RegisterEntries.FIELD.get(register);
            Supplier supplier = (Supplier) entries.get(made);
            if (made == returned && supplier != null) return;
            entries.remove(made);
            // an entry that came after the registry event has gone out was put into the registry already
            entries.put(returned, supplier != null ? supplier : (Supplier) returned::get);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * An entry added to a deferred register whose registry event has already gone out: Forge 36 to 40 posted the events after blocks and items by
     * registry name, so a mod adding a sound event while its blocks are built (a sound per block variant) reached the sound register before its event;
     * NeoForge posts sounds before blocks, and its deferred register refuses late entries. While the registries are still open (every register event
     * runs before they freeze) the entry goes into the registry directly, as the deferred register would have put it; once they are frozen the refusal
     * stands.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static DeferredHolder registerLate(DeferredRegister register, ResourceLocation id, EarlyHolder1201.Entry<Object> entry, IllegalStateException late) {
        String why = late.getMessage();
        if (why == null || !why.contains("after RegisterEvent has been fired")) throw late;
        net.minecraft.core.Registry registry = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(register.getRegistryKey().location());
        if (registry == null) throw late;
        try {
            net.minecraft.core.Registry.register(registry, id, entry.get());
        } catch (IllegalStateException frozen) {
            late.addSuppressed(frozen);
            throw late;
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").debug("{} entry {} registered after its registry event (Forge 36 to 40 event order)",
                register.getRegistryKey().location(), id);
        DeferredHolder holder = DeferredHolder.create(register.getRegistryKey(), id);
        return new EarlyHolder1201(holder.getKey(), entry);
    }

    /** The value a deferred register's entry supplied, as the 1.21.1 registry holds it (see {@link #drRegister}). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object deferredValue(net.minecraft.resources.ResourceKey registryKey, Object value) {
        value = org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152.entry(registryKey, value);
        if (value instanceof String texture && registryKey.equals(net.minecraft.core.registries.Registries.DECORATED_POT_PATTERN)) return legacyCodecValue(registryKey, texture);
        // a Forge 1.18.2 loot modifier serializer (JSON read/write) is registered as its map codec, as on the registry's own register path
        if (net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS.equals(registryKey)) {
            Object converted = org.kylebeep.legacyconnector.v1_18_2.loot.Loot1182.registryValue(value);
            if (converted != value) return converted;
        }
        // a host registry of map codecs (1.20.1 held codecs) takes the map codec; a registry a translated mod made for its own codecs keeps the
        // codec it registered, which the mod's codecs look up by identity (registry.byNameCodec() of a dispatch codec)
        if (value instanceof com.mojang.serialization.Codec<?> && mapCodecRegistry(registryKey)) return legacyCodecValue(registryKey, value); // also one written by hand
        return value instanceof com.mojang.serialization.MapCodec.MapCodecCodec<?> m && !ownRegistryOfTranslatedMod(registryKey)
                ? m.codec() : unregistered(registryKey.location(), value);
    }

    /**
     * A 1.20.1 registry entry whose constructor fails on 1.21.1 (a vanilla constructor that changed, a feature the host lacks): NeoForge would fail the
     * whole RegisterEvent, roll every registry back and stop the game, and the mod's later entries that read this one would fail too ("unbound value").
     * A block, an item or a mob effect gets a plain stand-in under its id instead, so the rest of the mod and the pack load; the failure is logged once and
     * the id is listed in the problems report ({@code stand_in}). Other
     * registries rethrow: no neutral stand-in exists for them.
     */
    public static Object standIn(net.minecraft.resources.ResourceKey<?> registry, String id, Throwable why) {
        Object stub = null;
        if (registry.equals(net.minecraft.core.registries.Registries.BLOCK)) {
            stub = new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        } else if (registry.equals(net.minecraft.core.registries.Registries.ITEM)) {
            stub = new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties());
        } else if (registry.equals(net.minecraft.core.registries.Registries.MOB_EFFECT)) {
            stub = new StandInEffect();
        }
        if (stub == null) {
            if (why instanceof RuntimeException r) throw r;
            if (why instanceof Error e) throw e;
            throw new IllegalStateException(why);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").error(
                "Legacy Connector: {} entry {} " + org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.STAND_IN + ": {}",
                registry.location(), id, why.toString(), why);
        // the player sees missing content, not an error: the report lists every id that is only a stand-in
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null) org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.STAND_IN, rl,
                registry.location().getPath() + ": " + why);
        return stub;
    }

    /** A mob effect that does nothing, in place of one whose class could not be created (it keeps the id, so the mod's other entries register). */
    private static final class StandInEffect extends net.minecraft.world.effect.MobEffect {
        StandInEffect() {
            super(net.minecraft.world.effect.MobEffectCategory.NEUTRAL, 0x808080);
        }
    }

    /**
     * The value itself, or a second instance of it when it already is in the registry. A supplier may register what it returns through a vanilla helper
     * ({@code StructurePieceType.setPieceId}, {@code StructureType.register}) before the deferred register does; 1.20.1 let one object have both names,
     * 1.21.1 throws "Adding duplicate value". Only for lambdas of interfaces: the second instance forwards every call to the first.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object unregistered(ResourceLocation registry, Object value) {
        Class<?> type = value.getClass();
        if (!type.isHidden() || type.getInterfaces().length == 0) return value;
        net.minecraft.core.Registry r = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(registry);
        if (r == null || r.getResourceKey(value).isEmpty()) return value;
        return java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), type.getInterfaces(), new Forwarding(value));
    }

    private record Forwarding(Object target) implements java.lang.reflect.InvocationHandler {
        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                if (method.getName().equals("equals")) return proxy == args[0];
                if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            }
            try {
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    /** A registry made by a translated legacy mod (its namespace is that mod's id): it holds what the mod registers, unchanged. */
    static boolean ownRegistryOfTranslatedMod(net.minecraft.resources.ResourceKey<?> registryKey) {
        String ns = registryKey.location().getNamespace();
        if (ns.equals("minecraft") || ns.equals("neoforge")) return false;
        try {
            return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(ns);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** True for the host registries whose entries became map codecs (a 1.20.1 mod registers a plain codec there). */
    private static boolean mapCodecRegistry(net.minecraft.resources.ResourceKey<?> key) {
        return key.equals(net.minecraft.core.registries.Registries.BIOME_SOURCE)
                || key.equals(net.minecraft.core.registries.Registries.CHUNK_GENERATOR)
                || key.equals(net.minecraft.core.registries.Registries.MATERIAL_CONDITION)
                || key.equals(net.minecraft.core.registries.Registries.MATERIAL_RULE)
                || key.equals(net.minecraft.core.registries.Registries.DENSITY_FUNCTION_TYPE)
                || key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS)
                || key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS)
                || key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
    }

    /**
     * What a mod puts into a registry through the registry itself ({@code WritableRegistry.register(key, codec, lifecycle)}, {@code registerForHolder}): a codec as
     * the map codec the registry holds now ({@link #legacyCodecValue}), anything else as it is.
     */
    @SuppressWarnings("unchecked")
    public static <T> T registryEntry(net.minecraft.core.Registry<?> registry, T value) {
        return value instanceof com.mojang.serialization.Codec<?> && mapCodecRegistry(registry.key()) ? (T) legacyCodecValue(registry.key(), value) : value;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object legacyCodecValue(net.minecraft.resources.ResourceKey key, Object value) {
        value = org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152.entry(key, value);
        // 1.20.1's decorated pot pattern registry held the texture name (a String); 1.21.1 holds DecoratedPotPattern(assetId)
        if (value instanceof String texture && net.minecraft.core.registries.Registries.DECORATED_POT_PATTERN.equals(key)) {
            return new net.minecraft.world.level.block.entity.DecoratedPotPattern(ResourceLocation.parse(texture));
        }
        // a Forge 1.18.2 loot modifier serializer (JSON read/write) is registered as its map codec
        if (net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS.equals(key)) value = org.kylebeep.legacyconnector.v1_18_2.loot.Loot1182.registryValue(value);
        if (!(value instanceof com.mojang.serialization.Codec<?> codec) || !mapCodecRegistry(key)) return value;
        if (codec instanceof com.mojang.serialization.MapCodec.MapCodecCodec<?> wrapped) return wrapped.codec();
        // one map codec per legacy codec: the same codec registered twice is the same entry (see alreadyRegistered), and an object's own codec() leads back
        // to it. With two of them a world whose generator is the mod's own was saved without its settings and did not open again
        return org.kylebeep.legacyconnector.v1_20_1.migrate.EntityCompat.toMapCodec(codec);
    }

    /**
     * Forge's registries only warned when a mod registered the same object twice under one name (a {@code DeferredRegister} entry and a
     * {@code RegisterEvent} handler of the same mod both registering its loot modifier codec); NeoForge's throw "Adding duplicate key". The second
     * registration of the same object is dropped, as Forge did; a different object under a taken name still fails.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static boolean alreadyRegistered(RegisterEvent event, net.minecraft.resources.ResourceKey key, ResourceLocation id, Object value) {
        net.minecraft.core.Registry registry = event.getRegistry(key);
        if (registry == null || !registry.containsKey(id)) return false;
        if (registry.get(id) != value) return vanillaOverride(registry, id, value);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("The object {} has been registered twice for the same name {} ({}); the second registration is ignored, as Forge did",
                value, id, key.location());
        return true;
    }

    /**
     * A Forge 36-47 registry override: a mod registering its own object under a vanilla name replaced the vanilla entry there (overrides were on by
     * default). NeoForge 1.21.1 has none ("Adding duplicate key"), so the layer takes the slot over while the registry is open
     * ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryOverrides1201}: same id, the name bound to the replacement, the item form and POI
     * states moved). True when the call is handled (taken over, or refused): the caller registers nothing. Refused (a frozen registry, a block with other
     * state properties, criteria triggers): the vanilla entry stays and the mod's object is left out, with a warning; the holder its construction made is
     * dropped, or the registry refuses to freeze ("Some intrusive holders were not registered"). Only names of the {@code minecraft} namespace count:
     * a different object under a mod's name still fails, as a conflict between mods.
     */
    @SuppressWarnings({"rawtypes"})
    public static boolean vanillaOverride(net.minecraft.core.Registry registry, ResourceLocation id, Object value) {
        if (!"minecraft".equals(id.getNamespace()) || !registry.containsKey(id) || registry.get(id) == value) return false;
        if (registry instanceof net.minecraft.core.MappedRegistry mapped
                && org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryOverrides1201.take(mapped, id, value)) return true;
        if (registry instanceof net.minecraft.core.MappedRegistry mapped && mapped.unregisteredIntrusiveHolders != null) {
            mapped.unregisteredIntrusiveHolders.remove(value);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("A mod overrides the vanilla entry {} of {} with {}; NeoForge has no registry overrides, the vanilla entry stays",
                id, registry.key().location(), value.getClass().getName());
        if (registry.get(id) instanceof net.minecraft.world.level.block.Block vanilla) {
            returnStates(vanilla, value);
            synchronized (REFUSED_BLOCK_OVERRIDES) {
                REFUSED_BLOCK_OVERRIDES.put(vanilla, value);
            }
        }
        return true;
    }

    /** Refused block overrides (vanilla block to the mod's replacement): see {@link #returnRefusedStates}. */
    private static final java.util.Map<net.minecraft.world.level.block.Block, Object> REFUSED_BLOCK_OVERRIDES = new java.util.IdentityHashMap<>();

    /**
     * Placebo 1.19.2's {@code registerOverride} registers the replacement first and takes over the vanilla states after (its 1.20.1 build does it
     * before): at the refusal there is nothing to give back yet, and every placed vanilla state then answered the unregistered replacement (Apotheosis'
     * enchanting table: "Invalid block entity" stopped a village's chunk). Called after each registry's event, it gives back what was taken since.
     */
    public static void returnRefusedStates() {
        java.util.List<java.util.Map.Entry<net.minecraft.world.level.block.Block, Object>> pairs;
        synchronized (REFUSED_BLOCK_OVERRIDES) {
            if (REFUSED_BLOCK_OVERRIDES.isEmpty()) return;
            pairs = new java.util.ArrayList<>(REFUSED_BLOCK_OVERRIDES.entrySet());
        }
        for (var pair : pairs) returnStates(pair.getKey(), pair.getValue());
    }

    /**
     * A replacement block may have taken over the vanilla block's states before registering (Placebo's {@code overrideStates}: the states and their
     * definition name the replacement as their owner, so that the overriding registry entry and the placed states agree). With the override refused,
     * the states go back to the vanilla block: otherwise every placed vanilla state answers an unregistered block (block entity checks fail, chunk
     * generation stops on "Invalid block entity").
     */
    private static void returnStates(net.minecraft.world.level.block.Block vanilla, Object replacement) {
        var definition = vanilla.getStateDefinition();
        if (definition.getOwner() != replacement && vanilla.defaultBlockState().getBlock() != replacement) return;
        try {
            java.lang.reflect.Field definitionOwner = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.world.level.block.state.StateDefinition.class, "owner");
            java.lang.reflect.Field stateOwner = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.world.level.block.state.StateHolder.class, "owner");
            if (definitionOwner.get(definition) == replacement) definitionOwner.set(definition, vanilla);
            for (net.minecraft.world.level.block.state.BlockState state : definition.getPossibleStates()) {
                if (stateOwner.get(state) == replacement) stateOwner.set(state, vanilla);
            }
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").info("The states of {} went back to the vanilla block from {}",
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(vanilla), replacement.getClass().getName());
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("Could not give the states of {} back to the vanilla block: {}",
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(vanilla), e.toString());
        }
    }

    /** RegisterEvent also accepts legacy codecs for host registries whose entries became map codecs. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerEventValue(RegisterEvent event, net.minecraft.resources.ResourceKey key, ResourceLocation id, Supplier supplier) {
        if (!event.getRegistryKey().equals(key)) return; // NeoForge's register does nothing for the other registries either (the supplier is not called)
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.EVENT_KEYS.contains(key)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.record(key, id, com.google.common.base.Suppliers.memoize(supplier::get)); // one object, as Forge asked once
            return;
        }
        Object value;
        try {
            value = legacyCodecValue(key, supplier.get());
        } catch (RuntimeException | LinkageError ex) {
            value = standIn(key, String.valueOf(id), ex);
        }
        if (alreadyRegistered(event, key, id, value)) return;
        Object registered = value;
        event.register(key, id, () -> registered);
    }

    /**
     * {@code RegisterEvent.register(key, helper -> helper.register(id, CODEC))}: the same conversion for values registered through the helper, and Forge's
     * tolerance of the same object registered twice under one name ({@link #alreadyRegistered}). A consumer that registers nothing at an event NeoForge
     * posts before the block event (fluids, sound events, attributes; Forge posted those after blocks) is called once more after blocks
     * ({@link org.kylebeep.legacyconnector.v1_20_1.RegisterOrder1201#registeredNothing}): a library that fills its fluid queue at the block event
     * registers the fluids then, as on Forge.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerEventHelper(RegisterEvent event, net.minecraft.resources.ResourceKey key, java.util.function.Consumer consumer) {
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.EVENT_KEYS.contains(key)) {
            RegisterEvent.RegisterHelper recording = (id, value) -> org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.record(key, (ResourceLocation) id, () -> value);
            if (event.getRegistryKey().equals(key)) consumer.accept(recording);
            return;
        }
        java.util.function.Consumer<RegisterEvent.RegisterHelper> wrapped = helper -> {
            int[] calls = {0};
            RegisterEvent.RegisterHelper converting = (id, value) -> {
                calls[0]++;
                Object converted = legacyCodecValue(key, value);
                if (!alreadyRegistered(event, key, (ResourceLocation) id, converted)) helper.register((ResourceLocation) id, converted);
            };
            consumer.accept(converting);
            if (calls[0] == 0) org.kylebeep.legacyconnector.v1_20_1.RegisterOrder1201.registeredNothing(key, consumer);
        };
        event.register(key, (java.util.function.Consumer) wrapped);
    }

    /** {@code RegisterHelper.register(String, value)}: the name is in the namespace of the mod being loaded. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerHelper(RegisterEvent.RegisterHelper helper, String name, Object value) {
        ResourceLocation id = name.contains(":") ? ResourceLocation.parse(name) : ResourceLocation.fromNamespaceAndPath(legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name);
        helper.register(id, value);
    }

    /**
     * {@code bus.addGenericListener(Entity.class, handler)}: Forge 1.20.1's generic events (the only one mods used is {@code AttachCapabilitiesEvent<T>}) are
     * delivered when the event's object is an instance of the filter class.
     */
    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter, Consumer<T> handler) {
        busAddGenericListener(bus, filter, net.neoforged.bus.api.EventPriority.NORMAL, false, null, handler);
    }

    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter,
            net.neoforged.bus.api.EventPriority priority, Consumer<T> handler) {
        busAddGenericListener(bus, filter, priority, false, null, handler);
    }

    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter,
            net.neoforged.bus.api.EventPriority priority, boolean receiveCancelled, Consumer<T> handler) {
        busAddGenericListener(bus, filter, priority, receiveCancelled, null, handler);
    }

    /** The forms above with the handler's event class, read by the loader from the handler lambda ({@code GenericListenerType1201}). */
    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter, Consumer<T> handler,
            Class<T> eventClass) {
        busAddGenericListener(bus, filter, net.neoforged.bus.api.EventPriority.NORMAL, false, eventClass, handler);
    }

    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter,
            net.neoforged.bus.api.EventPriority priority, Consumer<T> handler, Class<T> eventClass) {
        busAddGenericListener(bus, filter, priority, false, eventClass, handler);
    }

    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter,
            net.neoforged.bus.api.EventPriority priority, boolean receiveCancelled, Consumer<T> handler, Class<T> eventClass) {
        busAddGenericListener(bus, filter, priority, receiveCancelled, eventClass, handler);
    }

    /**
     * The event class a generic listener given without one takes, read from the handler as NeoForge's bus reads it (typetools): a library's own
     * {@code GenericEvent} subclass (a registry event), or the capability attach event when the handler does not say.
     */
    private static Class<?> genericListenerType(Consumer<?> handler) {
        try {
            Class<?> resolver = Class.forName("net.jodah.typetools.TypeResolver", false, net.neoforged.bus.api.IEventBus.class.getClassLoader());
            Object type = Declared.publicMethod(resolver, "resolveRawArgument", Class.class, Class.class).invoke(null, Consumer.class, handler.getClass());
            if (type instanceof Class<?> c && net.neoforged.bus.api.Event.class.isAssignableFrom(c) && c != net.neoforged.bus.api.Event.class) return c;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // no resolver or an unresolvable lambda: the attach event, as before
        }
        return legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent.class;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends net.neoforged.bus.api.Event> void busAddGenericListener(net.neoforged.bus.api.IEventBus bus, Class<?> filter,
            net.neoforged.bus.api.EventPriority priority, boolean receiveCancelled, Class<T> eventClass, Consumer<T> handler) {
        if (copyOnGameBus(bus, handler)) return;
        net.neoforged.bus.api.IEventBus named = bus;
        Class type = eventClass != null ? eventClass : genericListenerType(handler);
        // an event the game never posts (NeverPosted1182): nothing to listen to
        if (org.kylebeep.legacyconnector.v1_18_2.migrate.NeverPosted1182.class.isAssignableFrom(type)) return;
        // Forge 40's missing mappings, listened to on the game bus (Forge posted it there): the layer posts it on each mod's own bus
        // (MissingMappings1182.post), so the listener moves to the bus of the mod adding it
        if (type == org.kylebeep.legacyconnector.v1_18_2.migrate.MissingMappings1182.class && bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS) {
            net.neoforged.fml.ModContainer active = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
            if (active == null || active.getEventBus() == null) return;
            bus = active.getEventBus();
        }
        // a generic event Forge posted on the mod bus only (Forge 40's registry events), listened to on the game bus: Forge's game bus took the listener and
        // never called it (Titanium subscribes its registry handlers on either bus); NeoForge's game bus refuses it
        if (net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(type) && bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS) return;
        Consumer<Object> filtered = event -> {
            // the attach event is generic too, but filtered by the object: a mod may name a class below the event's type
            if (event instanceof legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent<?> attach) {
                if (!filter.isInstance(attach.getObject())) return;
            } else if (event instanceof legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IGenericEvent<?> generic && generic.getGenericType() != filter
                    && !sameGenericType(generic.getGenericType(), filter.getName())) return;
            handler.accept((T) event);
        };
        bus.addListener(priority, receiveCancelled, type, (Consumer) filtered);
        org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201.added(named, handler, bus, filtered);
    }

    /**
     * Whether {@code event} is a Forge generic event of another type than the class named {@code typeName}: the guard the loader puts at the head of an
     * annotated handler declared for {@code SomeEvent<typeName>} (Forge delivered a generic event only to handlers of its type). By name, so the handler's
     * type argument is never loaded; any other event (and a generic event without a type, which Forge gave to no filtered handler) is decided as on Forge.
     */
    public static boolean genericMismatch(Object event, String typeName) {
        if (!(event instanceof legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IGenericEvent<?> generic)) return false;
        // the attach event is for a base class, not always the declared one: its handlers have their own guard (AttachGuards1201)
        if (event instanceof legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent<?>) return false;
        return !(generic.getGenericType() instanceof Class<?> c && c.getName().equals(typeName)) && !sameGenericType(generic.getGenericType(), typeName);
    }

    /**
     * Entry classes of one registry that older sources name differently after translation: 1.16/1.17's {@code Structure}/{@code StructureFeature} is
     * the layer's 1.17 stand-in, whose registry event the layer posts typed with the 1.18.2 stand-in it extends (one event for every source). A handler
     * filtered on the older name gets that event, as it got its own registry's on Forge. Keyed by the handler's class name, the event's type as value.
     */
    private static final java.util.Map<String, String> SAME_REGISTRY = java.util.Map.of(
            "org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171",
            "org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182");

    private static boolean sameGenericType(java.lang.reflect.Type eventType, String handlerTypeName) {
        return eventType instanceof Class<?> c && c.getName().equals(SAME_REGISTRY.get(handlerTypeName));
    }

    // ---- items --------------------------------------------------------------------------------------------------------------

    /** {@code item.initCapabilities(stack, nbt)} called from outside the item class. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(Object item,
            net.minecraft.world.item.ItemStack stack, net.minecraft.nbt.CompoundTag nbt) {
        return item instanceof Caps1201.InitCapabilities1201 init ? Caps1201.asProvider(init.initCapabilities(stack, nbt)) : null;
    }

    /**
     * {@code super.initCapabilities(stack, nbt)} of an item whose parent is a Minecraft class: no capabilities, except Forge's one for a milk bucket
     * ({@code MilkBucketItem} and its subclasses). A {@code BucketItem} subclass got none: Forge gave the wrapper to that class itself only.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider superInitCapabilities(Object item,
            net.minecraft.world.item.ItemStack stack, net.minecraft.nbt.CompoundTag nbt) {
        return item instanceof net.minecraft.world.item.MilkBucketItem
                ? Caps1201.asProvider(new net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper(stack)) : null;
    }

    // ---- events -------------------------------------------------------------------------------------------------------------

    public static void eventSetCanceled(Object event, boolean canceled) {
        if (event instanceof net.neoforged.bus.api.ICancellableEvent c) c.setCanceled(canceled);
        else if (event instanceof net.neoforged.neoforge.event.entity.item.ItemExpireEvent e) org.kylebeep.legacyconnector.core.ItemExpiry.setCanceled(e, canceled);
        if (canceled && event instanceof net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent notify) {
            org.kylebeep.legacyconnector.core.NeighborRefusals.canceledByMod(notify);
        }
        if (canceled && event instanceof net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent travel) {
            org.kylebeep.legacyconnector.core.entity.EndPortalAsks.oldModRefused(travel.getEntity());
        }
    }

    public static boolean eventIsCanceled(Object event) {
        return event instanceof net.neoforged.bus.api.ICancellableEvent c ? c.isCanceled()
                : event instanceof net.neoforged.neoforge.event.entity.item.ItemExpireEvent e && org.kylebeep.legacyconnector.core.ItemExpiry.canceled(e);
    }

    /** {@code EntityTravelToDimensionEvent.getDimension()}. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> travelDimension(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event) {
        return org.kylebeep.legacyconnector.core.entity.EndPortalAsks.dimensionAsked(event);
    }

    /** {@code ItemExpireEvent.getExtraLife()}: the item's own lifespan until a handler says otherwise. */
    public static int itemExpireExtraLife(net.neoforged.neoforge.event.entity.item.ItemExpireEvent event) {
        return org.kylebeep.legacyconnector.core.ItemExpiry.extraLife(event);
    }

    /** {@code ItemExpireEvent.setExtraLife(int)}: counts only when the event is cancelled, before or after. */
    public static void itemExpireSetExtraLife(net.neoforged.neoforge.event.entity.item.ItemExpireEvent event, int extraLife) {
        org.kylebeep.legacyconnector.core.ItemExpiry.setExtraLife(event, extraLife);
    }

    /** The cancel flag of a legacy event class that answers Forge's isCanceled/setCanceled itself (see {@link #legacyEventIsCanceled}). */
    private static final java.util.Map<Object, Boolean> LEGACY_CANCELED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * Forge's {@code Event.isCanceled()} for a mod event class whose own interface asks for it (an event contract shared by a library's loaders): the loader
     * gives the class this method, because NeoForge's Event no longer has one. Its cancelable subclasses inherit it over ICancellableEvent's default, and the
     * bus asks through that interface, so the flag is kept here (calling the interface back would come straight back to the class's method).
     */
    public static boolean legacyEventIsCanceled(Object event) {
        return Boolean.TRUE.equals(LEGACY_CANCELED.get(event));
    }

    /** Forge's {@code Event.setCanceled(boolean)} for such a class: only a cancelable event takes it, as in Forge (which threw for any other). */
    public static void legacyEventSetCanceled(Object event, boolean canceled) {
        if (!(event instanceof net.neoforged.bus.api.ICancellableEvent)) {
            throw new UnsupportedOperationException("Attempted to call Event#setCanceled() on a non-cancelable event of type: " + event.getClass().getCanonicalName());
        }
        if (canceled) LEGACY_CANCELED.put(event, Boolean.TRUE);
        else LEGACY_CANCELED.remove(event);
    }

    /** Forge's {@code Event.isCancelable()} for such a class: an event annotated {@code @Cancelable} implements ICancellableEvent. */
    public static boolean legacyEventIsCancelable(Object event) {
        return event instanceof net.neoforged.bus.api.ICancellableEvent;
    }

    private static final java.util.Map<Object, Object> RESULTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * Forge 36's {@code WorldEvent.PotentialSpawns.getList()}: the spawns the event offers, which listeners changed in place (InControl adds and removes
     * entries). NeoForge's {@code getSpawnerDataList()} is a read-only view; this list reads it and writes through {@code addSpawnerData} and
     * {@code removeSpawnerData}.
     */
    public static java.util.List<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> potentialSpawnsList(
            net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns event) {
        return writeThrough(event::getSpawnerDataList, event::addSpawnerData, event::removeSpawnerData);
    }

    /** A list that reads {@code view} and changes through {@code add} (at the end only) and {@code remove}: an event's read-only list made editable. */
    static <T> java.util.List<T> writeThrough(java.util.function.Supplier<java.util.List<T>> view, java.util.function.Consumer<T> add,
            java.util.function.Predicate<T> remove) {
        return new WriteThroughList<>(view, add, remove);
    }

    /** {@link #writeThrough}'s list (a named class: an anonymous one here would renumber the class's other anonymous classes, which mods link). */
    private static final class WriteThroughList<T> extends java.util.AbstractList<T> {
        private final java.util.function.Supplier<java.util.List<T>> view;
        private final java.util.function.Consumer<T> add;
        private final java.util.function.Predicate<T> remove;

        WriteThroughList(java.util.function.Supplier<java.util.List<T>> view, java.util.function.Consumer<T> add, java.util.function.Predicate<T> remove) {
            this.view = view;
            this.add = add;
            this.remove = remove;
        }

        @Override
        public T get(int index) {
            return view.get().get(index);
        }

        @Override
        public int size() {
            return view.get().size();
        }

        @Override
        public void add(int index, T value) {
            if (index != size()) throw new UnsupportedOperationException("this list only grows at its end");
            add.accept(value);
        }

        @Override
        public T remove(int index) {
            T value = get(index);
            remove.test(value);
            return value;
        }
    }

    /** Forge's {@code ForgeEventFactory.gatherCapabilities(type, provider)}: what listeners attach to the provider (see {@link Caps1201#gather}). */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(Class<?> type,
            legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider provider) {
        return Caps1201.gather(provider, null);
    }

    /** Forge's {@code ForgeEventFactory.gatherCapabilities(type, provider, parent)}. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(Class<?> type,
            legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider provider,
            legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider parent) {
        return Caps1201.gather(provider, parent);
    }

    /** Forge 36-40's {@code KeyBindingMap.lookupActive(key)}: the first binding of the key that is active now, null if none. */
    public static net.minecraft.client.KeyMapping keyLookupActive(net.neoforged.neoforge.client.settings.KeyMappingLookup lookup,
            com.mojang.blaze3d.platform.InputConstants.Key key) {
        java.util.List<net.minecraft.client.KeyMapping> active = lookup.getAll(key);
        return active.isEmpty() ? null : active.get(0);
    }

    /** Forge 36's {@code EnderTeleportEvent.getAttackDamage()}: the ender pearl's damage when the event is a pearl's, else none (0). */
    public static float teleportGetAttackDamage(net.neoforged.neoforge.event.entity.EntityTeleportEvent event) {
        return event instanceof net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl pearl ? pearl.getAttackDamage() : 0;
    }

    /** Forge 36's {@code EnderTeleportEvent.setAttackDamage(float)}: the ender pearl's damage when the event is a pearl's; other teleports deal none. */
    public static void teleportSetAttackDamage(net.neoforged.neoforge.event.entity.EntityTeleportEvent event, float damage) {
        if (event instanceof net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl pearl) pearl.setAttackDamage(damage);
    }

    /** Forge 36-40's {@code LivingSpawnEvent.getWorld()} (a {@code LevelAccessor}): the spawn event's level. */
    public static net.minecraft.world.level.LevelAccessor mobSpawnLevel(net.neoforged.neoforge.event.entity.living.MobSpawnEvent event) {
        return event.getLevel();
    }

    /**
     * Forge's {@code Event.getListenerList()}: the event class's listener table, which NeoForge's bus does not expose; the detached, empty table of
     * {@code EventListenerHelper} (Registrate's one-time receivers clear it after unregistering through the bus, which NeoForge does).
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.ListenerList eventGetListenerList(Object event) {
        return legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.EventListenerHelper.getListenerList(event.getClass());
    }

    /**
     * Forge's {@code Event.getPhase()} outside a {@code @SubscribeEvent} method (there the loader puts the method's own priority): NeoForge does not say
     * which priority is being dispatched, so the default one.
     */
    public static net.neoforged.bus.api.EventPriority eventGetPhase(Object event) {
        return net.neoforged.bus.api.EventPriority.NORMAL;
    }

    /** Forge's {@code Event.setResult}: kept per event object; the events the layer posts itself read it, NeoForge's own events have their own result types. */
    public static void eventSetResult(Object event, legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result result) {
        RESULTS.put(event, result);
        if (event instanceof legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.EntityItemPickupEvent pickup) {
            // ALLOW on an item meant for another player followed the rule of the mod's own Minecraft version (PlayerItemEvents1201.mayTake)
            pickup.lc$resultFrom = org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor();
        }
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result eventGetResult(Object event) {
        Object r = RESULTS.get(event);
        if (r == null) {
            // a NeoForge event with its own result enum: the value an earlier (native) handler set
            var nativeResult = org.kylebeep.legacyconnector.v1_20_1.NativeResults1201.read(event);
            if (nativeResult != null) return nativeResult;
        }
        return r == null ? legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT : (legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result) r;
    }

    /** The result a mod stored with {@code setResult} for this event, or null. */
    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result storedResult(Object event) {
        return (legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result) RESULTS.get(event);
    }

    /** Forge 1.20.1's events with {@code @HasResult}, under the names their counterparts have here (NeoForge's, or the layer's own of the old name). */
    private static final java.util.Set<String> WITH_RESULT = java.util.Set.of(
            "RenderNameTagEvent", "ScreenEvent$MouseButtonPressed$Post", "ScreenEvent$MouseButtonReleased$Post", "EntityMobGriefingEvent",
            "SpawnClusterSizeEvent", "MobEffectEvent$Applicable", "MobDespawnEvent", "MobSpawnEvent$AllowDespawn", "MobSpawnEvent$PositionCheck",
            "MobSpawnEvent$SpawnPlacementCheck", "ZombieEvent$SummonAidEvent", "BonemealEvent", "CriticalHitEvent", "EntityItemPickupEvent",
            "FillBucketEvent", "PlayerSpawnPhantomsEvent", "SleepingLocationCheckEvent", "SleepingTimeCheckEvent", "CreateFluidSourceEvent",
            "CropGrowEvent$Pre", "BlockGrowFeatureEvent", "SaplingGrowTreeEvent");

    /**
     * Forge's {@code Event.hasResult()}: whether the event's class or one above it has {@code @HasResult}. NeoForge's events no longer say so, hence the
     * list; a mod's own say it themselves, and so do those the layer posts for an older version.
     */
    public static boolean eventHasResult(Object event) {
        for (Class<?> c = event.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (!name.startsWith("net.neoforged.") && !name.startsWith("legacyconnector.v1_20_1.net.minecraftforge.")) {
                if (c.isAnnotationPresent(legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult.class)) return true;
                continue;
            }
            if (WITH_RESULT.contains(name.substring(name.lastIndexOf('.') + 1))) return true;
        }
        return false;
    }

    public static boolean eventIsCancelable(Object event) {
        return event instanceof net.neoforged.bus.api.ICancellableEvent || event instanceof net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
    }

    // ---- registries ---------------------------------------------------------------------------------------------------------

    /** {@code DeferredRegister.create(ForgeRegistries.BLOCKS, modid)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister createDeferred(IForgeRegistry registry, String modid) {
        // the key is enough for DeferredRegister (data driven registries have no object before a world loads)
        return DeferredRegister.create(ForgeApiTail1201.registrationKey(registry.getRegistryKey()), modid);
    }

    /** {@code RegisterRecipeBookCategoriesEvent.registerRecipeCategoryFinder(type, f)}: 1.20.1 handed the recipe to {@code f}, NeoForge 1.21.1 the holder. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void recipeCategoryFinder(net.neoforged.neoforge.client.event.RegisterRecipeBookCategoriesEvent event, net.minecraft.world.item.crafting.RecipeType type,
            java.util.function.Function finder) {
        event.registerRecipeCategoryFinder(type, holder -> (net.minecraft.client.RecipeBookCategories) finder.apply(((net.minecraft.world.item.crafting.RecipeHolder) holder).value()));
    }

    private static final java.util.Map<String, Object> MOD_INSTANCES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Called at the end of every constructor of a {@code @Mod} class: Forge's {@code ModContainer.getMod()} answered with this object. */
    /** The instance of a translated mod's main class, under the FML id it loads as (its {@code @Mod} annotation is on the loader's entry class). */
    public static void rememberModInstance(Object instance, String modId) {
        if (instance != null && modId != null) MOD_INSTANCES.put(modId, instance);
    }

    public static void rememberModInstance(Object instance) {
        net.neoforged.fml.common.Mod mod = instance.getClass().getAnnotation(net.neoforged.fml.common.Mod.class);
        if (mod != null) MOD_INSTANCES.put(mod.value(), instance);
    }

    /**
     * The handler the loader puts around the body of a translated {@code @Mod} constructor: a failure while the game loads is put on that mod
     * ({@code LoadGuard1201}) and the constructor returns; any other is thrown again.
     */
    /**
     * The last step of a translated mod's generated entry constructor, where FML registers the mod's {@code @EventBusSubscriber} classes next: the layer
     * registers them instead, each class contained on its own ({@code AutoSubscribers1201}).
     */
    public static void injectSubscribers(Class<?> entry) {
        org.kylebeep.legacyconnector.v1_20_1.AutoSubscribers1201.inject(entry);
    }

    /** The first step of a translated mod's generated entry constructor: a mod of 1.16 to 1.19 waits for the translated mods it requires ({@code ConstructionOrder1201}). */
    public static void awaitModDependencies(String modId) {
        org.kylebeep.legacyconnector.v1_20_1.ConstructionOrder1201.awaitDependencies(modId);
    }

    /** The last step of a translated mod's generated entry constructor: the mods waiting for it go on. */
    public static void modConstructed(String modId) {
        org.kylebeep.legacyconnector.v1_20_1.ConstructionOrder1201.constructed(modId);
    }

    public static void containModConstruction(Throwable failure, String modId) {
        org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.containConstruction(modId, failure);
    }

    /** {@code ModContainer.getMod()}. */
    public static Object modContainerGetMod(net.neoforged.fml.ModContainer container) {
        String id = container.getModId();
        Object o = MOD_INSTANCES.get(id);
        // a legacy mod not constructed yet answers null, as on Forge; Forge's own containers (minecraft, forge) and every other mod answered an object,
        // so a mod reading getMod().getClass() for "minecraft" (an entity type's namespace) does not meet an empty Optional
        if (o != null || org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(id)) return o;
        return FOREIGN_MOD_OBJECTS.computeIfAbsent(id, k -> new Object());
    }

    private static final java.util.Map<String, Object> FOREIGN_MOD_OBJECTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** {@code RegistryObject.lazyMap(f)}: a supplier that applies {@code f} to the entry on first use and keeps the result. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Supplier holderLazyMap(DeferredHolder holder, java.util.function.Function f) {
        return new java.util.function.Supplier() {
            private volatile Object value;
            private volatile boolean done;

            @Override
            public Object get() {
                if (!done) {
                    synchronized (this) {
                        if (!done) {
                            value = f.apply(holder.get());
                            done = true;
                        }
                    }
                }
                return value;
            }
        };
    }

    /** {@code DeferredRegister.createOptional(registryKey, modid)}: a register for a registry that may not exist; FML never fires its event when it does not. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister createDeferredOptional(net.minecraft.resources.ResourceKey key, String modid) {
        return createDeferredKey(key, modid);
    }

    /** {@code DeferredRegister.createOptional(registryName, modid)}: the registry named by its id. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister createDeferredOptional(ResourceLocation registryName, String modid) {
        return createDeferredKey(net.minecraft.resources.ResourceKey.createRegistryKey(registryName), modid);
    }

    /**
     * {@code DeferredRegister.create(registryKey, modid)}: the registry the entries go to in the layer ({@link ForgeApiTail1201#registrationKey}): a register
     * under {@code Registries.ENCHANTMENT} waited for an event 1.21.1 never fires, and its holders threw on their first read.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister createDeferredKey(net.minecraft.resources.ResourceKey key, String modid) {
        return DeferredRegister.create(ForgeApiTail1201.registrationKey(key), modid);
    }

    /** {@code RegistryObject.create(name, registry)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredHolder holderCreate(ResourceLocation name, IForgeRegistry registry) {
        return DeferredHolder.create(ForgeApiTail1201.registrationKey(registry.getRegistryKey()), name);
    }

    public static boolean holderIsPresent(DeferredHolder<?, ?> holder) {
        return holder.isBound();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void holderIfPresent(DeferredHolder holder, Consumer consumer) {
        if (holder.isBound()) consumer.accept(holder.get());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional holderGetHolder(DeferredHolder holder) {
        return holder.isBound() ? Optional.of(holder.getDelegate()) : Optional.empty();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional holderMap(DeferredHolder holder, Function mapper) {
        return holder.isBound() ? Optional.ofNullable(mapper.apply(holder.get())) : Optional.empty();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional holderFlatMap(DeferredHolder holder, Function mapper) {
        return holder.isBound() ? (Optional) mapper.apply(holder.get()) : Optional.empty();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional holderFilter(DeferredHolder holder, Predicate predicate) {
        return holder.isBound() && predicate.test(holder.get()) ? Optional.of(holder.get()) : Optional.empty();
    }

    /** {@code RegistryObject.filter(predicate)} of the variant returning a RegistryObject: the holder itself when it is bound and matches, else an unbound one. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredHolder holderFilterSelf(DeferredHolder holder, Predicate predicate) {
        if (holder.isBound() && predicate.test(holder.get())) return holder;
        return DeferredHolder.create(net.minecraft.resources.ResourceKey.create(holder.getKey().registryKey(), net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "empty")));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object holderOrElse(DeferredHolder holder, Object other) {
        return holder.isBound() ? holder.get() : other;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object holderOrElseGet(DeferredHolder holder, Supplier other) {
        return holder.isBound() ? holder.get() : other.get();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object holderOrElseThrow(DeferredHolder holder, Supplier exception) throws Throwable {
        if (holder.isBound()) return holder.get();
        throw (Throwable) exception.get();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Stream holderStream(DeferredHolder holder) {
        return holder.isBound() ? Stream.of(holder.get()) : Stream.empty();
    }

    /** {@code RegisterEvent.getForgeRegistry()}: the same handle as the {@code ForgeRegistries} constant of that registry, as on Forge ({@code ==} works). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry registerEventForgeRegistry(RegisterEvent event) {
        Registry<?> registry = event.getRegistry();
        return registry == null ? null : wrap(registry);
    }

    /** {@code DeferredRegister.makeRegistry(() -> new RegistryBuilder<T>()...)}: NeoForge's builder is filled from the Forge one when the registry is created. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Supplier makeRegistry(DeferredRegister register, Supplier builder) {
        if (isolated(legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()))) return nativeRegistry(register.getRegistryKey().location());
        legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder early = null;
        try {
            if (builder.get() instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder fb && fb.mcc$dataCodec() != null) early = fb;
        } catch (RuntimeException e) {
            // a builder that cannot be made yet: made again when NeoForge creates the registry
        }
        if (early != null) return dataPackRegistry(register.getRegistryKey(), early);
        net.minecraft.core.Registry reg = register.makeRegistry(b -> {
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder fb = (legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder) builder.get();
            net.neoforged.neoforge.registries.RegistryBuilder nb = fb.mcc$toNeo(register.getRegistryKey());
            copy(nb, (net.neoforged.neoforge.registries.RegistryBuilder) b);
            fb.mcc$runCreate(register.getRegistryKey());
        });
        dropIfNeverRegistered(register, reg);
        return () -> ForgeRegistryWrapper.of(reg);
    }

    /**
     * Forge built a {@code makeRegistry} registry only once its deferred register was added to the mod bus; a mod that never adds it (its registry key is a
     * data pack registry, declared again through {@code DataPackRegistryEvent}) got nothing. NeoForge builds the registry at once and stops the game when no
     * {@code NewRegistryEvent} took it ("created but not registered"). NeoForge checks after its last registry creation event, {@code ModifyRegistriesEvent}
     * (the register may itself be made during {@code DataPackRegistryEvent.NewRegistry}, which comes after {@code NewRegistryEvent}); when that event comes and
     * the deferred register is on no bus, the pending entry goes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void dropIfNeverRegistered(DeferredRegister register, net.minecraft.core.Registry reg) {
        net.neoforged.fml.ModContainer container = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
        net.neoforged.bus.api.IEventBus bus = container == null ? null : container.getEventBus();
        if (bus == null) return;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.registries.ModifyRegistriesEvent.class, (java.util.function.Consumer) event -> {
            try {
                java.lang.reflect.Field onBus = DeferredRegister.class.getDeclaredField("registeredEventBus");
                onBus.setAccessible(true);
                if (onBus.getBoolean(register)) return;
                java.lang.reflect.Field pending = net.neoforged.neoforge.registries.RegistryManager.class.getDeclaredField("pendingModdedRegistries");
                pending.setAccessible(true);
                Object set = pending.get(null);
                if (set instanceof java.util.Set s && s.remove(reg.key().location())) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").info(
                            "Legacy Connector: registry {} was made by a deferred register that is on no event bus; left out, as Forge 1.20.1 did", reg.key().location());
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Legacy Connector: could not check the registry {}: {}", reg.key().location(), e.toString());
            }
        });
    }

    /** Copies the settings of one NeoForge builder onto the one NeoForge supplied (plain value fields; the key stays). */
    private static void copy(net.neoforged.neoforge.registries.RegistryBuilder from, net.neoforged.neoforge.registries.RegistryBuilder to) {
        for (var f : net.neoforged.neoforge.registries.RegistryBuilder.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
            try {
                f.setAccessible(true);
                f.set(to, f.get(from));
            } catch (ReflectiveOperationException | RuntimeException e) {
                // an unreadable field keeps NeoForge's value
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object readRegistryIdUnsafe(net.minecraft.network.FriendlyByteBuf buf, IForgeRegistry registry) {
        int id = buf.readVarInt();
        return registry instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry r ? r.mcc$byWireId(id) : registry.mcc$registry().byId(id);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void writeRegistryIdUnsafe(net.minecraft.network.FriendlyByteBuf buf, IForgeRegistry registry, Object value) {
        buf.writeVarInt(registry instanceof legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry r ? r.mcc$wireId(value) : registry.mcc$registry().getId(value));
    }

    /** {@code writeRegistryIdUnsafe(registry, key)}: the numeric id of the entry with that name (Forge's overload taking the entry's key). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void writeRegistryIdUnsafeKey(net.minecraft.network.FriendlyByteBuf buf, IForgeRegistry registry, net.minecraft.resources.ResourceLocation key) {
        writeRegistryIdUnsafe(buf, registry, registry.getValue(key));
    }

    /** The "safe" forms carry the registry's name before the id, so the receiver can find the registry itself ({@link #readRegistryIdAny}). */
    public static Object readRegistryId(net.minecraft.network.FriendlyByteBuf buf, IForgeRegistry registry) {
        buf.readResourceLocation();
        return readRegistryIdUnsafe(buf, registry);
    }

    public static void writeRegistryId(net.minecraft.network.FriendlyByteBuf buf, IForgeRegistry registry, Object value) {
        buf.writeResourceLocation(registry.getRegistryName());
        writeRegistryIdUnsafe(buf, registry, value);
    }

    /** {@code buf.readRegistryId()} without a registry: the name written first says which one. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object readRegistryIdAny(Object buf) {
        net.minecraft.network.FriendlyByteBuf b = (net.minecraft.network.FriendlyByteBuf) buf;
        net.minecraft.resources.ResourceLocation name = b.readResourceLocation();
        net.minecraft.core.Registry registry = org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryNumbers1201.named(name);
        if (registry == null) throw new io.netty.handler.codec.DecoderException("Unknown registry " + name);
        return registry.byId(b.readVarInt());
    }

    /** {@code buf.readRegistryIdSafe(Class)}: as {@link #readRegistryIdAny}; the class only checked the registry's type. */
    public static Object readRegistryIdSafeAny(Object buf, Class<?> type) {
        return readRegistryIdAny(buf);
    }

    /** {@code ForgeSpawnEggItem.fromEntityType(type)}. */
    public static net.minecraft.world.item.SpawnEggItem spawnEggFromType(net.minecraft.world.entity.EntityType<?> type) {
        return net.minecraft.world.item.SpawnEggItem.byId(type);
    }

    /** {@code AnvilUpdateEvent.setCost(int)} / {@code getCost()}: the cost is a long now. */
    public static void anvilSetCost(net.neoforged.neoforge.event.AnvilUpdateEvent event, int cost) {
        event.setCost(cost);
    }

    public static int anvilGetCost(net.neoforged.neoforge.event.AnvilUpdateEvent event) {
        return (int) event.getCost();
    }

    private static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result fromTri(net.neoforged.neoforge.common.util.TriState s) {
        return s == net.neoforged.neoforge.common.util.TriState.TRUE ? legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW
                : s == net.neoforged.neoforge.common.util.TriState.FALSE ? legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY
                : legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
    }

    private static net.neoforged.neoforge.common.util.TriState toTri(legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        return r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW ? net.neoforged.neoforge.common.util.TriState.TRUE
                : r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY ? net.neoforged.neoforge.common.util.TriState.FALSE
                : net.neoforged.neoforge.common.util.TriState.DEFAULT;
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result rightClickGetUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        return fromTri(e.getUseBlock());
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result rightClickGetUseItem(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        return fromTri(e.getUseItem());
    }

    public static void rightClickSetUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e, legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        e.setUseBlock(toTri(r));
    }

    public static void rightClickSetUseItem(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e, legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        e.setUseItem(toTri(r));
    }

    /** {@code NewRegistryEvent.create(forgeBuilder)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Supplier newRegistryCreate(net.neoforged.neoforge.registries.NewRegistryEvent event, legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder builder) {
        if (isolated(legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()))) return nativeRegistry(builder.mcc$name());
        if (builder.mcc$dataCodec() != null) return dataPackRegistry(net.minecraft.resources.ResourceKey.createRegistryKey(builder.mcc$name()), builder);
        net.minecraft.core.Registry reg = event.create(builder.mcc$toNeo(net.minecraft.resources.ResourceKey.createRegistryKey(builder.mcc$name())));
        builder.mcc$runCreate(reg.key());
        typeForLegacyEvent(reg.key(), builder);
        // an @ObjectHolder without a registry name (Forge until 1.18.2) picks the registry by the field's type: a registry made here is one of them
        // (Common Capabilities' IngredientComponent.ITEMSTACK, read in its common setup). RegistryBuilder.create() recorded it; this path did not
        if (builder.mcc$type() != null) org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registryType(builder.mcc$type(), reg);
        return () -> ForgeRegistryWrapper.of(reg);
    }

    /**
     * Forge 36-40 posted {@code RegistryEvent.Register<type>} for a registry made in the NewRegistry event ({@code setType}) like for a built-in one;
     * mods fill it there and name each entry ({@code setRegistryName}) before registering it. Without the event the registry stayed empty and every
     * entry nameless ({@code getRegistryName()} null: a stat registry's entries failed their materials' data and every item scan that asked a tool).
     */
    public static void typeForLegacyEvent(net.minecraft.resources.ResourceKey<?> key, legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder<?> builder) {
        if (builder.mcc$type() != null) org.kylebeep.legacyconnector.v1_18_2.Registry1182.modRegistry(key, builder.mcc$type());
    }

    /**
     * A Forge 1.19.2 data pack registry ({@code RegistryBuilder.dataPackRegistry(codec, networkCodec)}): declared through NeoForge's
     * {@code DataPackRegistryEvent.NewRegistry} on the mod's bus, where 1.20 Forge and NeoForge declare them. No static registry is built; the handle
     * answers from the loaded world's registry of that key.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Supplier dataPackRegistry(net.minecraft.resources.ResourceKey key, legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder builder) {
        net.neoforged.fml.ModContainer container = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
        net.neoforged.bus.api.IEventBus bus = container == null ? null : container.getEventBus();
        if (bus == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Legacy Connector: data pack registry {} declared outside a mod's construction; left out", key.location());
        } else {
            com.mojang.serialization.Codec codec = builder.mcc$dataCodec();
            com.mojang.serialization.Codec network = builder.mcc$networkCodec();
            bus.addListener(net.neoforged.neoforge.registries.DataPackRegistryEvent.NewRegistry.class,
                    (java.util.function.Consumer<net.neoforged.neoforge.registries.DataPackRegistryEvent.NewRegistry>) event -> ForgeApiTail1201.dataPackRegistryFullSync(event, key, codec, network));
        }
        builder.mcc$runCreate(key);
        return () -> new ForgeRegistryWrapper(key);
    }

    /** A view of a vanilla registry as Forge's handle: the one handle of a game registry ({@link ForgeRegistryWrapper#of}, mods compare handles by identity). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry wrap(Registry<?> registry) {
        return ForgeRegistryWrapper.of((Registry) registry);
    }

    // ---- registry-aware saving ----------------------------------------------------------------------------------------------

    /** The registries NBT with registry-dependent contents (item stacks, fluid stacks) is saved with: the running server's, else the client level's. */
    public static net.minecraft.core.HolderLookup.Provider registries() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        if (net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            net.minecraft.core.HolderLookup.Provider client = ForgeApiClient1201.registries();
            if (client != null) return client;
        }
        return net.minecraft.core.RegistryAccess.EMPTY;
    }

    public static net.minecraft.nbt.CompoundTag itemHandlerSerialize(net.neoforged.neoforge.items.ItemStackHandler handler) {
        return handler.serializeNBT(registries());
    }

    /** {@code super.serializeNBT()} of a mod's ItemStackHandler subclass: the handler's own (registry-aware) method. */
    public static net.minecraft.nbt.CompoundTag superItemHandlerSerialize(net.neoforged.neoforge.items.ItemStackHandler handler) {
        return itemHandlerSerialize(handler);
    }

    public static void superItemHandlerDeserialize(net.neoforged.neoforge.items.ItemStackHandler handler, net.minecraft.nbt.CompoundTag tag) {
        itemHandlerDeserialize(handler, tag);
    }

    public static void itemHandlerDeserialize(net.neoforged.neoforge.items.ItemStackHandler handler, net.minecraft.nbt.CompoundTag tag) {
        handler.deserializeNBT(registries(), tag);
    }

    public static net.neoforged.neoforge.fluids.capability.templates.FluidTank tankRead(net.neoforged.neoforge.fluids.capability.templates.FluidTank tank, net.minecraft.nbt.CompoundTag tag) {
        return !org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.plainRead(tank) ? tank.readFromNBT(registries(), tag) : superTankRead(tank, tag);
    }

    public static net.minecraft.nbt.CompoundTag tankWrite(net.neoforged.neoforge.fluids.capability.templates.FluidTank tank, net.minecraft.nbt.CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.plainWrite(tank) ? superTankWrite(tank, tag) : tank.writeToNBT(registries(), tag);
    }

    /** {@code super.readFromNBT(tag)} of a mod's FluidTank subclass: Forge's base read the stack from the tag itself (1.20.1 keys), never virtually. */
    public static net.neoforged.neoforge.fluids.capability.templates.FluidTank superTankRead(net.neoforged.neoforge.fluids.capability.templates.FluidTank tank, net.minecraft.nbt.CompoundTag tag) {
        tank.setFluid(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.readTank(tag, registries()));
        return tank;
    }

    /** {@code super.writeToNBT(tag)} of a mod's FluidTank subclass: the stack written into the given tag (1.20.1 keys), the tag returned. */
    public static net.minecraft.nbt.CompoundTag superTankWrite(net.neoforged.neoforge.fluids.capability.templates.FluidTank tank, net.minecraft.nbt.CompoundTag tag) {
        return fluidWriteToNBT(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.stored(tank), tag);
    }

    /** Forge's {@code FluidStack.writeToNBT(tag)}, see {@code LegacyFluidTag}. */
    public static net.minecraft.nbt.CompoundTag fluidWriteToNBT(net.neoforged.neoforge.fluids.FluidStack stack, net.minecraft.nbt.CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.write(stack, tag, registries());
    }

    /** Forge's {@code FluidStack.loadFluidStackFromNBT(tag)}, see {@code LegacyFluidTag}. */
    public static net.neoforged.neoforge.fluids.FluidStack fluidLoad(net.minecraft.nbt.CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag.read(tag, registries());
    }

    /** {@code stack.writeToPacket(buf)}: mods also write into a plain buffer of their own (Ender IO's synced slots), which gets the current registries. */
    public static void fluidWriteToPacket(net.neoforged.neoforge.fluids.FluidStack stack, net.minecraft.network.FriendlyByteBuf buf) {
        net.neoforged.neoforge.fluids.FluidStack.OPTIONAL_STREAM_CODEC.encode(org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registryBuf(buf), stack);
    }

    public static net.neoforged.neoforge.fluids.FluidStack fluidReadFromPacket(net.minecraft.network.FriendlyByteBuf buf) {
        return net.neoforged.neoforge.fluids.FluidStack.OPTIONAL_STREAM_CODEC.decode(org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registryBuf(buf));
    }

    /** A fluid stack's NBT is its {@code CUSTOM_DATA} component; the compound handed out writes through to it ({@code LiveFluidTag}). */
    public static net.minecraft.nbt.CompoundTag fluidGetTag(net.neoforged.neoforge.fluids.FluidStack stack) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LiveFluidTag.getTag(stack);
    }

    public static boolean fluidHasTag(net.neoforged.neoforge.fluids.FluidStack stack) {
        return stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA) != null;
    }

    public static net.minecraft.nbt.CompoundTag fluidGetOrCreateTag(net.neoforged.neoforge.fluids.FluidStack stack) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LiveFluidTag.getOrCreateTag(stack);
    }

    public static void fluidSetTag(net.neoforged.neoforge.fluids.FluidStack stack, net.minecraft.nbt.CompoundTag tag) {
        if (tag == null) stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        else stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
    }

    public static void fluidRemoveChildTag(net.neoforged.neoforge.fluids.FluidStack stack, String key) {
        net.minecraft.nbt.CompoundTag tag = fluidGetTag(stack);
        if (tag == null) return;
        tag.remove(key);
        fluidSetTag(stack, tag.isEmpty() ? null : tag);
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluidUtilBlock(
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction side) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional.ofNullable(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, side));
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<net.neoforged.neoforge.fluids.capability.IFluidHandlerItem> fluidUtilItem(
            net.minecraft.world.item.ItemStack stack) {
        // the item's own initCapabilities provider first, as on Forge: NeoForge's item capabilities are not registered yet in common setup (a mod filling its
        // creative tab entries there asks a stack for its fluid handler), then whatever NeoForge offers
        return Caps1201.getCapability(stack, legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM);
    }

    public static boolean canItemStacksStack(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        return !a.isEmpty() && net.minecraft.world.item.ItemStack.isSameItemSameComponents(a, b);
    }

    public static net.minecraft.world.item.ItemStack copyStackWithSize(net.minecraft.world.item.ItemStack stack, int size) {
        return size == 0 ? net.minecraft.world.item.ItemStack.EMPTY : stack.copyWithCount(size);
    }

    /** {@code SidedInvWrapper.create(inventory, sides)}: one lazily resolved handler per side. */
    @SuppressWarnings("unchecked")
    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<net.neoforged.neoforge.items.IItemHandlerModifiable>[] sidedInvWrappers(
            net.minecraft.world.WorldlyContainer inventory, net.minecraft.core.Direction... sides) {
        legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<net.neoforged.neoforge.items.IItemHandlerModifiable>[] out = new legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional[sides.length];
        for (int i = 0; i < sides.length; i++) {
            net.minecraft.core.Direction side = sides[i];
            out[i] = legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional.of(() -> new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(inventory, side));
        }
        return out;
    }

    // ---- recipes ------------------------------------------------------------------------------------------------------------

    /** {@code ShapedRecipe.itemStackFromJson(json)}: the 1.20.1 result object ({@code item}, {@code count}, {@code nbt}). */
    public static net.minecraft.world.item.ItemStack itemStackFromJson(com.google.gson.JsonObject json) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getItemStack(json, true, false);
    }

    // ---- enum extension -----------------------------------------------------------------------------------------------------

    /** Forge's {@code RecipeBookType.create(name)} (a mod adds its own recipe book tab). */
    public static net.minecraft.world.inventory.RecipeBookType recipeBookTypeCreate(String name) {
        net.minecraft.world.inventory.RecipeBookType type = org.kylebeep.legacyconnector.core.LegacyEnums.create(net.minecraft.world.inventory.RecipeBookType.class, name,
                new Class<?>[0], new Object[0]);
        org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeBookTypes1201.addTagFields(type);
        refreshClientRecipeBookTypes();
        return type;
    }

    /**
     * NeoForge's client keeps a copy of {@code RecipeBookType.values()} taken while the client starts, before mods' setup adds types; the client reads the
     * recipe book settings of a packet with that copy, while the server writes them for every type. A type added later made the client read too few
     * ("found 2 bytes extra" in the recipe packet, a disconnect): the copy is refreshed after each added type.
     */
    private static void refreshClientRecipeBookTypes() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            Class<?> hooks = Class.forName("net.neoforged.neoforge.client.ClientHooks");
            java.lang.reflect.Field types = hooks.getDeclaredField("RECIPE_BOOK_TYPES");
            types.setAccessible(true);
            if (types.get(null) == null) return; // not taken yet: the copy will include the new type
            org.kylebeep.legacyconnector.core.LegacyEnums.setFailsafeFieldValue(types, null, net.minecraft.world.inventory.RecipeBookType.values());
            java.lang.reflect.Field cached = hooks.getDeclaredField("cachedFilteredTypes");
            cached.setAccessible(true);
            cached.set(null, null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("Could not refresh the client's recipe book types: {}", e.toString());
        }
    }

    /** Forge's {@code RecipeBookCategories.create(name, icons...)} (client). */
    public static net.minecraft.client.RecipeBookCategories recipeBookCategoriesCreate(String name, net.minecraft.world.item.ItemStack... icons) {
        return ForgeApiClient1201.categoriesCreate(name, icons);
    }

    /** Moved to {@link Early1201#artifactVersionToString}; kept for jars translated before. */
    public static String artifactVersionToString(org.apache.maven.artifact.versioning.ArtifactVersion artifactVersion) {
        return Early1201.artifactVersionToString(artifactVersion);
    }

    // ---- Forge 1.20.1 ResourcePackLoader -------------------------------------------------------------------------------

    /**
     * Forge 1.20.1 returned a concrete PathPackResources from
     * ResourcePackLoader.createPackForMod(IModFileInfo). NeoForge 1.21.1 returns a
     * Pack.ResourcesSupplier instead. Palladium 4.5.10 consumes the concrete legacy type:
     * it reads the pack ID, builtin flag and source path before constructing its own wrapper.
     *
     * <p>Use the same SecureJar root as NeoForge 1.21.1's own ResourcePackLoader. This is
     * important for ordinary mod JARs and exploded development mods: FML owns the secure
     * filesystem, so the compatibility layer must neither open a second ZIP filesystem nor
     * close/copy the underlying resources itself.
     */
    /**
     * Forge 1.20.1's {@code ServerLifecycleHooks.buildPackFinder(Map<IModFile, PathPackResources>)}: the repository source that adds the given mods'
     * packs as server data (a mod's own data pack reload passes it to {@code ResourcePackLoader.loadResourcePacks}). NeoForge 1.21.1 builds the same
     * source from resources suppliers: each mod file's own pack, opened the way NeoForge opens it.
     */
    public static net.minecraft.server.packs.repository.RepositorySource buildPackFinder(java.util.Map<?, ?> modResourcePacks) {
        java.util.Map<net.neoforged.neoforgespi.locating.IModFile, net.minecraft.server.packs.repository.Pack.ResourcesSupplier> packs = new java.util.LinkedHashMap<>();
        if (modResourcePacks != null) {
            for (Object key : modResourcePacks.keySet()) {
                if (key instanceof net.neoforged.neoforgespi.locating.IModFile file && file.getModFileInfo() != null) {
                    packs.put(file, net.neoforged.neoforge.resource.ResourcePackLoader.createPackForMod(file.getModFileInfo()));
                }
            }
        }
        return net.neoforged.neoforge.resource.ResourcePackLoader.buildPackFinder(packs, net.minecraft.server.packs.PackType.SERVER_DATA);
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources createPackForMod(
            net.neoforged.neoforgespi.language.IModFileInfo modFileInfo) {
        java.util.Objects.requireNonNull(modFileInfo, "modFileInfo");
        var modFile = java.util.Objects.requireNonNull(modFileInfo.getFile(), "modFileInfo.file");
        var mods = java.util.Objects.requireNonNull(modFileInfo.getMods(), "modFileInfo.mods");
        String packId = mods.isEmpty() ? modFile.getFileName() : mods.get(0).getModId();
        java.nio.file.Path root = java.util.Objects.requireNonNull(
                modFile.getSecureJar(), "modFile.secureJar").getRootPath();

        // NeoForge opening a hosted mod's own pack through this method (LegacyModPacks1201): the pack keeps the location the game asked for
        net.minecraft.server.packs.PackLocationInfo opening = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModPacks1201.opening();
        if (opening != null) return new legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources(opening, true, root).withModFile(modFile);
        return new legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources(packId, true, root).withModFile(modFile);
    }



    /** {@code FMLLoader.getLaunchHandler()}: FML 4 keeps the handler in a private field ({@code isData()}, {@code isProduction()} and {@code getDist()} are public on it). */
    public static net.neoforged.fml.loading.targets.CommonLaunchHandler launchHandler() {
        try {
            java.lang.reflect.Field f = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("commonLaunchHandler");
            f.setAccessible(true);
            return (net.neoforged.fml.loading.targets.CommonLaunchHandler) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code DungeonHooks.getRandomDungeonMob(random)}: a monster room's spawner mob, drawn by weight from the {@code neoforge:monster_room_mobs} data map; never throws (see {@code DungeonMobs1201.randomMob}). */
    public static net.minecraft.world.entity.EntityType<?> getRandomDungeonMob(net.minecraft.util.RandomSource random) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DungeonMobs1201.randomMob(random);
    }

    /** Forge 1.16.5-1.18.2's {@code DungeonHooks.getRandomDungeonMob(java.util.Random)}: as the {@code RandomSource} form. */
    public static net.minecraft.world.entity.EntityType<?> getRandomDungeonMob(java.util.Random random) {
        return getRandomDungeonMob(org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    /** {@code DungeonHooks.addDungeonMob(type, rate)}. */
    public static float addDungeonMob(net.minecraft.world.entity.EntityType<?> type, int rate) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DungeonMobs1201.add(type, rate);
    }

    /** {@code DungeonHooks.removeDungeonMob(type)}. */
    public static int removeDungeonMob(net.minecraft.world.entity.EntityType<?> type) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DungeonMobs1201.remove(type);
    }

    /** {@code LoadingModList.getErrors()}: the loading issues of severity error (FML 4 keeps issues, not exceptions). */
    public static java.util.List<net.neoforged.fml.ModLoadingIssue> loadingErrors(net.neoforged.fml.loading.LoadingModList list) {
        return list.getModLoadingIssues().stream().filter(i -> i.severity() == net.neoforged.fml.ModLoadingIssue.Severity.ERROR).toList();
    }

    /**
     * Forge 1.20.1's static {@code ICondition.shouldRegisterEntry(JsonElement)}: a data entry a mod loads itself (upgrades, configs) is skipped when its
     * {@code forge:conditions} fail. NeoForge reads {@code neoforge:conditions} with its own type names; Forge's are renamed for the test.
     */
    public static boolean conditionsShouldRegisterEntry(com.google.gson.JsonElement json) {
        if (!(json instanceof com.google.gson.JsonObject o)) return true;
        com.google.gson.JsonElement conditions = o.has("forge:conditions") ? o.get("forge:conditions") : o.get("neoforge:conditions");
        if (conditions == null) return true;
        com.google.gson.JsonObject probe = new com.google.gson.JsonObject();
        probe.add("neoforge:conditions", modernConditionTypes(conditions.deepCopy()));
        try {
            com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops =
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.provider().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            return net.neoforged.neoforge.common.conditions.ICondition.conditionsMatched(ops, probe);
        } catch (RuntimeException e) {
            return net.neoforged.neoforge.common.conditions.ICondition.conditionsMatched(com.mojang.serialization.JsonOps.INSTANCE, probe);
        }
    }

    private static com.google.gson.JsonElement modernConditionTypes(com.google.gson.JsonElement e) {
        if (e instanceof com.google.gson.JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, modernConditionTypes(a.get(i)));
        } else if (e instanceof com.google.gson.JsonObject o) {
            for (String k : new java.util.ArrayList<>(o.keySet())) {
                com.google.gson.JsonElement v = o.get(k);
                if (k.equals("type") && v.isJsonPrimitive() && v.getAsString().startsWith("forge:")) o.addProperty("type", "neoforge:" + v.getAsString().substring(6));
                else o.add(k, modernConditionTypes(v));
            }
        }
        return e;
    }
}
