package org.kylebeep.legacyconnector.v1_12_2;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Mod;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.SidedProxy;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLConstructionEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInitializationEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.LegacyPlatform;
import org.kylebeep.legacyconnector.util.Declared;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 1.12.2 FML semantics: {@code @Mod} lifecycle handlers, instance/proxy/metadata injection. */
public final class Platform1122 implements LegacyPlatform {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.12.2");
    private static final String SIDED_PROXY = Type.getDescriptor(SidedProxy.class);

    static {
        org.kylebeep.legacyconnector.core.synth.Synth.addStaticResolver(org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122::resolveStatic);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.registerStaticMethods();
        org.kylebeep.legacyconnector.v1_12_2.bridge.SynthMethods1122.register();
        org.kylebeep.legacyconnector.compat.Compat1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.SynthItems1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.SynthBlocks1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.BlockFaces1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.World1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122.register();
        registerServerLifecycle();
        org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.registerSelfTest();
        org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.LootTables1122.register();
        org.kylebeep.legacyconnector.v1_12_2.advancement.Advancements1122.register();
        org.kylebeep.legacyconnector.core.ArrivalUnstick.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldEventsW1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldSynth1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.CommonSynth1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomeClimate1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.ProviderSpawns1122.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.Spawns1122.register();
        org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.register();
        org.kylebeep.legacyconnector.v1_12_2.entity.ModAttributeSync1122.install();
        org.kylebeep.legacyconnector.v1_12_2.entity.ModStats1122.install();
        org.kylebeep.legacyconnector.v1_12_2.bridge.TileViewData1122.install();
        org.kylebeep.legacyconnector.v1_8_9.bridge.TileDescriptions189.install();
        org.kylebeep.legacyconnector.v1_12_2.advancement.AdvancementDisplays1122.install();
        org.kylebeep.legacyconnector.core.FarChunks.install();
        org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeTransfer1122.install();
    }

    /** The modern server's lifecycle as FML's server events, sent to every 1.12.2 mod's {@code @Mod.EventHandler} methods. */
    private static void registerServerLifecycle() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        var legacyServer = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
        bus.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> {
            if ((Object) legacyServer instanceof legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer integrated) {
                try {
                    integrated.mcc$captureSettings(e.getServer());
                } catch (RuntimeException | LinkageError ex) {
                    LOG.warn("Could not read the world settings for 1.12.2 mods: {}", ex.toString());
                }
            }
            dispatchAll(LoaderState.SERVER_ABOUT_TO_START, () -> new legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent(legacyServer));
        });
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e) -> dispatchAll(LoaderState.SERVER_STARTING,
                () -> new legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStartingEvent(legacyServer)));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> dispatchAll(LoaderState.SERVER_STARTED,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStartedEvent::new));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> dispatchAll(LoaderState.SERVER_STOPPING,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStoppingEvent::new));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> dispatchAll(LoaderState.SERVER_STOPPED,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStoppedEvent::new));
        org.kylebeep.legacyconnector.core.original.OriginalIds.onDataFixes(
                () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer.INSTANCE.mcc$active());
        // where Forge wrote the data versions of the mods' fixers: the root of a saved chunk
        bus.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Save.class, e -> org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(e.getData()));
        // after the mods' own handlers, which may still ask the stopped server
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer::mcc$stopped);
    }

    /** A mod of this version that gets the events after loading: one that failed before its content was there is disabled, a partly loaded one goes on. */
    private static boolean running(LegacyModRecord mod) {
        return "1.12.2".equals(mod.version) && mod.instance != null && mod.platformData instanceof LegacyModContainer1122
                && !org.kylebeep.legacyconnector.core.LegacyLifecycle.isDisabled(mod);
    }

    private static void dispatchAll(LoaderState state, java.util.function.Supplier<FMLEvent> event) {
        Object[] data = state == LoaderState.SERVER_ABOUT_TO_START || state == LoaderState.SERVER_STARTING
                ? new Object[] {legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance()} : new Object[0];
        Loader.mcc$serverStep(state, LegacyMods.ordered(), mod -> {
            if (!running(mod)) return;
            try {
                dispatch(mod, event.get());
            } catch (Exception | LinkageError e) {
                LOG.error("{} failed handling a server lifecycle event", mod.legacyId, e);
            }
        }, data);
    }

    @Override
    public void loaded() {
        savedNumbers().getFirst().loaded();
        org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomeClimate1122.readAhead();
    }

    @Override
    public org.kylebeep.legacyconnector.core.original.OriginalLane originalWorld() {
        return new org.kylebeep.legacyconnector.v1_12_2.bridge.OriginalBlocks1122();
    }

    @Override
    public java.util.List<org.kylebeep.legacyconnector.v1_12_2.bridge.Numbers1122> savedNumbers() {
        return java.util.List.of(new org.kylebeep.legacyconnector.v1_12_2.bridge.Numbers1122(event -> {
            Loader.mcc$postToCoreModBuses(event); // the containers are first in FML's mod list
            for (LegacyModRecord mod : LegacyMods.ordered()) {
                if (!running(mod)) continue;
                try {
                    dispatch(mod, event);
                } catch (Exception | LinkageError e) {
                    LOG.error("{} failed handling the new numbers of blocks and items", mod.legacyId, e);
                }
            }
        }));
    }

    @Override
    public org.kylebeep.legacyconnector.core.MissingContent.Lane missingContent() {
        return new org.kylebeep.legacyconnector.v1_12_2.bridge.MissingContent1122(event -> {
            for (LegacyModRecord mod : LegacyMods.ordered()) {
                if (!running(mod) || !(mod.platformData instanceof LegacyModContainer1122 container)) continue;
                event.applyModContainer(container);
                try {
                    dispatch(mod, event);
                } catch (Exception | LinkageError e) {
                    LOG.error("{} failed handling the missing names of a world", mod.legacyId, e);
                }
            }
        }, event -> {
            try {
                post(event);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("A 1.12.2 mod failed handling the missing names of a world", e);
            }
        });
    }

    @Override
    public java.util.Map<String, String> modsToTell() {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        for (var mod : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getActiveModList()) {
            if (mod.getModId() != null) out.put(mod.getModId(), mod.getVersion() == null ? "" : mod.getVersion());
        }
        return out;
    }

    @Override
    public java.util.Map<String, String> refusing(java.util.Map<String, String> mods, boolean ofServer) {
        var side = ofServer ? legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT;
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLNetworkHandler.mcc$refusing(mods, side);
    }

    @Override
    public String version() {
        return "1.12.2";
    }

    @Override
    public void construct(LegacyModRecord mod) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoreModPlugins1122.runAll(loader);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.loadEffectsAndEnchantments();
        // FML's discovery had made every mod's container before the first mod, or a coremod's container, heard of the construction
        LegacyModContainer1122.containersFirst(LegacyMods.all());
        // FML sends the construction boundary once before constructing individual mods. Legacy
        // lifecycle mixins inspect its class loader and complete annotation index at this point.
        if (Loader.instance().getLoaderState() != LoaderState.CONSTRUCTING) {
            Loader.mcc$activate();
            Loader.mcc$distributeState(LoaderState.CONSTRUCTING, Loader.instance().getModClassLoader(),
                    legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get(),
                    reverseRequiredDependencies());
        }
        Loader.mcc$loadApiPackages(loader);
        declareConfigs();
        if (!(mod.platformData instanceof LegacyModContainer1122)) mod.platformData = new LegacyModContainer1122(mod);
        LegacyModContainer1122 container = (LegacyModContainer1122) mod.platformData;
        // the active container is set before the mod class loads: static initializers ask FML which mod they belong to
        LegacyModContainer1122.setActive(container);
        container.constructed();
        org.kylebeep.legacyconnector.compat.Compat1122.beforeConstruct(mod.legacyId);
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLFingerprintViolationEvent violation;
        try {
            // FML's Scala adapter (OpenComputers): an `object` mod is the singleton Foo$.MODULE$, and its handlers live on Foo$
            Class<?> scalaModule;
            try {
                scalaModule = Class.forName(mod.mainClassName + "$", false, loader);
                scalaModule.getField("MODULE$");
            } catch (ClassNotFoundException | NoSuchFieldException e) {
                scalaModule = null;
            }
            Class<?> named = Class.forName(mod.mainClassName, false, loader);
            // @Mod(modLanguageAdapter): the adapter constructs the mod and sets its proxies, as FML's FMLModContainer did
            var adapter = LegacyModInstances1122.adapter(named, mod.legacyId, loader);
            if (adapter != null) {
                mod.instance = adapter.getNewInstance(container, Class.forName(mod.mainClassName, true, loader), loader, LegacyModInstances1122.factory(named));
                mod.mainClass = scalaModule != null && scalaModule.isInstance(mod.instance) ? scalaModule : named;
            } else if (scalaModule != null) {
                mod.mainClass = scalaModule;
                mod.instance = scalaModule.getField("MODULE$").get(null);
            } else {
                mod.mainClass = Class.forName(mod.mainClassName, true, loader);
                mod.instance = LegacyModInstances1122.create(mod.mainClass);
            }
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.registry().get(container).mcc$ownCheck(mod.mainClass);
            violation = checkFingerprint(mod, loader);
            injectInstanceAndMetadata(mod, container);
            injectProxies(mod, loader, adapter);
            if (adapter != null) adapter.setInternalProxies(container, FMLEnvironment.dist.isClient()
                    ? legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER, loader);
            registerSubscribers(mod, loader);
            registerConfigs(mod, loader);
            injectCapabilities(mod, loader);
        } finally {
            LegacyModContainer1122.setActive(null);
        }
        dispatch(mod, new FMLConstructionEvent());
        // FML posts it before it sets the proxies, but from inside a subscriber of the mod's own bus (FMLModContainer.constructMod): Guava keeps such an event
        // back until every subscriber had the construction event, so the mod hears it with its proxies set and after its own construction handlers
        if (violation != null) dispatch(mod, violation);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_12_2.client.ConfigScreens1122.register(mod);
    }

    /** The event for a mod that listens to it and whose jar lacks the signature, or null. Only a mod that asks for a fingerprint or listens has its jar read. */
    private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLFingerprintViolationEvent checkFingerprint(LegacyModRecord mod, ClassLoader loader) throws Exception {
        Mod annotation = mod.mainClass.getAnnotation(Mod.class);
        if (annotation == null) annotation = Class.forName(mod.mainClassName, false, loader).getAnnotation(Mod.class);
        if (annotation == null) return null;
        boolean listens = false;
        for (Method m : LifecycleHandlers1122.of(mod.mainClass, FMLEnvironment.dist.isClient())) {
            listens |= m.getParameterTypes()[0].isAssignableFrom(legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLFingerprintViolationEvent.class);
        }
        if (!listens && annotation.certificateFingerprint().isEmpty()) return null;
        var event = Fingerprints1122.violation(mod.legacyId, org.kylebeep.legacyconnector.core.ModValues.fingerprint(org.kylebeep.legacyconnector.core.ModValues.of(mod), annotation.certificateFingerprint()), mod.installedFile(), mod.mainClassName);
        return listens ? event : null;
    }

    /** Forge's construction payload indexes required dependencies by dependency id. */
    private static com.google.common.collect.ListMultimap<String, String> reverseRequiredDependencies() {
        var reverse = com.google.common.collect.ArrayListMultimap.<String, String>create();
        for (LegacyModRecord mod : LegacyMods.ordered()) {
            if (!"1.12.2".equals(mod.version)) continue;
            for (String part : mod.dependencies().split(";")) {
                int colon = part.indexOf(':');
                if (colon < 0 || !LegacyMods.says(part.substring(0, colon), "required") || LegacyMods.otherSide(part.substring(0, colon))) continue;
                String target = part.substring(colon + 1).trim();
                int at = target.indexOf('@');
                if (at >= 0) target = target.substring(0, at).trim();
                if (!target.isEmpty() && !target.equals("*")) reverse.put(target, mod.legacyId);
            }
        }
        return reverse;
    }

    private static void injectInstanceAndMetadata(LegacyModRecord mod, LegacyModContainer1122 container) throws IllegalAccessException {
        for (Field f : Declared.fields(mod.mainClass)) {
            Mod.Instance inst = f.getAnnotation(Mod.Instance.class);
            Mod.Metadata meta = f.getAnnotation(Mod.Metadata.class);
            if (inst == null && meta == null) continue;
            f.setAccessible(true);
            Object target = Modifier.isStatic(f.getModifiers()) ? null : mod.instance;
            if (inst != null) {
                Object value = mod.instance;
                if (!inst.value().isEmpty() && !inst.value().equals(mod.legacyId)) {
                    LegacyModRecord other = LegacyMods.byLegacyId(inst.value(), mod.version);
                    value = other == null ? null : other.instance;
                }
                if (value != null && f.getType().isInstance(value)) f.set(target, value);
            }
            if (meta != null) f.set(target, container.getMetadata());
        }
    }

    /** @SidedProxy may sit on any class of the mod; FML found them through its annotation scan, as we do. */
    private static final java.util.Set<String> INJECTED_PROXIES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void injectProxies(LegacyModRecord mod, ClassLoader loader,
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.ILanguageAdapter adapter) throws Exception {
        List<ModFileScanData.AnnotationData> found = new ArrayList<>();
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan != null) {
            for (var a : scan.getAnnotations()) if (a.annotationType().getDescriptor().equals(SIDED_PROXY)) found.add(a);
        }
        boolean client = FMLEnvironment.dist.isClient();
        List<String[]> targets = new ArrayList<>();
        for (var a : found) targets.add(new String[] {a.clazz().getClassName(), a.memberName()});
        // the mod class can live outside the mod's own jar (a package several jars carry is merged into one shared jar), where its scan
        // does not reach: its own @SidedProxy fields are read from the class
        Class<?> main = mod.instance != null ? mod.instance.getClass() : mod.mainClass;
        if (main != null) {
            for (Field f : Declared.fields(main)) {
                if (!f.isAnnotationPresent(SidedProxy.class)) continue;
                boolean known = false;
                for (String[] t : targets) known |= t[0].equals(main.getName()) && t[1].equals(f.getName());
                if (!known) targets.add(new String[] {main.getName(), f.getName()});
            }
        }
        for (var t : targets) {
            Class<?> owner;
            try {
                owner = Class.forName(t[0], true, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            Field f = owner.getDeclaredField(t[1]);
            SidedProxy sp = f.getAnnotation(SidedProxy.class);
            if (sp == null) continue;
            if (!sp.modId().isEmpty() && !sp.modId().equals(mod.legacyId)) continue;
            // a jar holding several mods (Tesla Core Lib: teslacorelib + teslacorelib_registries) must not replace the proxy the first one
            // already constructed with a fresh instance that never got the construction event
            if (!INJECTED_PROXIES.add(t[0] + "#" + t[1])) continue;
            String cls = client ? sp.clientSide() : sp.serverSide();
            if (cls.isEmpty()) {
                // Forge's default: the nested ClientProxy / ServerProxy class of the field type
                // (RTG: the field has an abstract type, RTG$RTGProxy, and its ClientProxy/ServerProxy are nested in the class holding the field)
                String suffix = client ? "$ClientProxy" : "$ServerProxy";
                cls = f.getType().getName();
                for (String nested : new String[] {f.getType().getName() + suffix, owner.getName() + suffix}) {
                    try {
                        Class.forName(nested, false, loader);
                        cls = nested;
                        break;
                    } catch (ClassNotFoundException | LinkageError e) {
                        // try the next candidate
                    }
                }
            }
            Object proxy;
            try {
                var c = Declared.constructor(Class.forName(cls, true, loader));
                c.setAccessible(true);
                proxy = c.newInstance();
            } catch (ClassNotFoundException e) {
                LOG.error("{}: proxy class {} not found", mod.legacyId, cls);
                continue;
            } catch (ReflectiveOperationException | LinkageError e) {
                LOG.error("{}: the proxy {} could not be created ({}): {}", mod.legacyId, cls, e.getClass().getSimpleName(),
                        java.lang.reflect.Modifier.isAbstract(Class.forName(cls, false, loader).getModifiers()) ? "it is abstract" : String.valueOf(e.getMessage()));
                continue;
            }
            if (adapter != null) {
                LegacyModInstances1122.setProxy(adapter, f, owner, proxy);
                continue;
            }
            f.setAccessible(true);
            f.set(Modifier.isStatic(f.getModifiers()) ? null : mod.instance, proxy);
        }
    }

    /** {@code @CapabilityInject} fields and methods wait in the manager until their capability type is registered. */
    private static void injectCapabilities(LegacyModRecord mod, ClassLoader loader) {
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan == null) return;
        String desc = Type.getDescriptor(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityInject.class);
        for (var a : scan.getAnnotations()) {
            if (!a.annotationType().getDescriptor().equals(desc)) continue;
            try {
                Class<?> owner = Class.forName(a.clazz().getClassName(), false, loader);
                String member = a.memberName();
                java.lang.reflect.Member target = null;
                if (member.contains("(")) {
                    for (Method m : Declared.methods(owner)) if ((m.getName() + Type.getMethodDescriptor(m)).equals(member)) target = m;
                } else {
                    target = owner.getDeclaredField(member);
                }
                // the capability type may be a class of an absent mod: read its name from the scan data instead of loading it
                Object value = a.annotationData().get("value");
                if (target != null && value instanceof Type t) {
                    legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityManager.INSTANCE.mcc$addInjection(t.getClassName(), target);
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                LOG.warn("{}: cannot prepare the capability injection {}: {}", mod.legacyId, a.memberName(), e.toString());
            }
        }
    }

    /** FML also scanned addon and shared-library classes, which have no mod-file scan of their own. */
    private static void injectLibraryCapabilities(ClassLoader loader) {
        var table = legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get();
        String annotation = legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityInject.class.getName();
        for (var a : table.getAll(annotation)) {
            try {
                Class<?> owner = Class.forName(a.getClassName(), false, loader);
                String member = a.getObjectName();
                java.lang.reflect.Member target = null;
                if (member.contains("(")) {
                    for (Method m : Declared.methods(owner)) if ((m.getName() + Type.getMethodDescriptor(m)).equals(member)) target = m;
                } else {
                    target = owner.getDeclaredField(member);
                }
                Object value = a.getAnnotationInfo().get("value");
                if (target != null && value instanceof Type t)
                    legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityManager.INSTANCE.mcc$addInjection(t.getClassName(), target);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                LOG.warn("Cannot prepare capability injection {}.{}: {}", a.getClassName(), a.getObjectName(), e.toString());
            }
        }
    }

    private static boolean configsDeclared;

    /** The mod ids of every mod's {@code @Config} classes, before the first mod is made ({@code ConfigManager.loadData}). */
    private static synchronized void declareConfigs() {
        if (configsDeclared) return;
        configsDeclared = true;
        for (var config : legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get()
                .getAll(legacyconnector.v1_12_2.net.minecraftforge.common.config.Config.class.getName())) {
            if (config.getAnnotationInfo().get("modid") instanceof String modid) {
                legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager.mcc$declare(modid);
            }
        }
    }

    /** {@code @Config} classes: their static fields are filled from the config file before preInit. */
    private static void registerConfigs(LegacyModRecord mod, ClassLoader loader) {
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan == null) return;
        String desc = Type.getDescriptor(legacyconnector.v1_12_2.net.minecraftforge.common.config.Config.class);
        for (var a : scan.getAnnotations()) {
            if (!a.annotationType().getDescriptor().equals(desc)) continue;
            try {
                legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager.mcc$register(Class.forName(a.clazz().getClassName(), false, loader));
            } catch (ClassNotFoundException | LinkageError e) {
                LOG.warn("{}: cannot read the config class {}: {}", mod.legacyId, a.clazz().getClassName(), e.toString());
            }
        }
    }

    /** {@code @Mod.EventBusSubscriber} classes: their static handlers go on the Forge bus when the mod is constructed. */
    private static void registerSubscribers(LegacyModRecord mod, ClassLoader loader) {
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan == null) return;
        String desc = Type.getDescriptor(Mod.EventBusSubscriber.class);
        boolean client = FMLEnvironment.dist.isClient();
        for (var a : scan.getAnnotations()) {
            if (!a.annotationType().getDescriptor().equals(desc)) continue;
            try {
                Class<?> cls = Class.forName(a.clazz().getClassName(), false, loader);
                Mod.EventBusSubscriber sub = cls.getAnnotation(Mod.EventBusSubscriber.class);
                if (sub == null || !SubscriberOwnership1122.belongsToMod(sub.modid(), mod.legacyId)) continue;
                boolean match = false;
                for (var side : sub.value()) match |= client ? side == legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT
                        : side == legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER;
                if (match) legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(cls);
            } catch (ClassNotFoundException | LinkageError e) {
                LOG.warn("{}: cannot register the event subscriber {}: {}", mod.legacyId, a.clazz().getClassName(), e.toString());
            }
        }
    }

    /** Invokes every {@code @Mod.EventHandler} method of the mod whose parameter accepts {@code event}. */
    private static void dispatch(LegacyModRecord mod, FMLEvent event) throws Exception {
        LegacyModContainer1122 container = (LegacyModContainer1122) mod.platformData;
        LegacyModContainer1122.setActive(container);
        try {
            try {
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter("the code before 1.12.2 registry event " + event.getClass().getSimpleName());
                container.mcc$bus().post(event);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod.legacyId + " (container bus " + event.getClass().getSimpleName() + ")");
                LOG.warn("{}: a lifecycle listener on the container bus failed for {}: {}", mod.legacyId, event.getClass().getSimpleName(), e.toString());
            }
            for (Method m : LifecycleHandlers1122.of(mod.mainClass, FMLEnvironment.dist.isClient())) {
                if (m.getParameterTypes()[0].isInstance(event)) {
                    m.setAccessible(true);
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter("the code before " + mod.legacyId + "'s " + event.getClass().getSimpleName());
                    try {
                        m.invoke(Modifier.isStatic(m.getModifiers()) ? null : mod.instance, event);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod.legacyId + " (" + event.getClass().getSimpleName() + ")");
                        throw e.getCause() instanceof Exception ex ? ex : new RuntimeException(e.getCause());
                    } finally {
                        org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod.legacyId + " (" + event.getClass().getSimpleName() + ")");
                    }
                }
            }
            // handlers other mods added to the container's table (FMLModContainer.eventMethods)
            for (var e : new ArrayList<>(container.mcc$eventMethods().entries())) {
                if (!e.getKey().isInstance(event)) continue;
                Method m = e.getValue();
                m.setAccessible(true);
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter("the code before " + mod.legacyId + "'s " + event.getClass().getSimpleName());
                try {
                    m.invoke(Modifier.isStatic(m.getModifiers()) ? null : mod.instance, event);
                } catch (java.lang.reflect.InvocationTargetException ex) {
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod.legacyId + " (" + event.getClass().getSimpleName() + ")");
                    throw ex.getCause() instanceof Exception cause ? cause : new RuntimeException(ex.getCause());
                } finally {
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod.legacyId + " (" + event.getClass().getSimpleName() + ")");
                }
            }
        } finally {
            org.kylebeep.legacyconnector.core.SafeLog.repairAfter("1.12.2 event " + event.getClass().getSimpleName());
            LegacyModContainer1122.setActive(null);
        }
    }

    /** The capabilities Forge itself registers exist before any mod's preInit. */
    @Override
    public void beforePreInit() {
        Loader.mcc$afterMods(); // every mod is constructed
        step("the vanilla structures", () -> {
            Loader.mcc$buildPackageOwners();
            org.kylebeep.legacyconnector.v1_12_2.bridge.MapGenStructures1122.provide();
        });
        step("the capabilities of the libraries", () -> injectLibraryCapabilities(Thread.currentThread().getContextClassLoader()));
        // Forge populated the vanilla registries before mods indexed them during preInit.
        // the 1.12 sound registry in its original order (numeric ids), before any mod registers its own
        try {
            org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122R.initializeVanillaSoundEvents();
        } catch (Throwable t) {
            LOG.error("Could not populate the vanilla sound registry", t);
        }
        step("the vanilla blocks and items", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.ensureLoaded());
        step("the script libraries", () -> org.kylebeep.legacyconnector.compat.groovyscript.GroovyScript1122Compat.prepareLegacyDecompiler());
        step("the replaced libraries", () -> org.kylebeep.legacyconnector.compat.Compat1122.beforePreInit());
        step("the capabilities", () -> {
            legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.register();
            legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.register();
            legacyconnector.v1_12_2.net.minecraftforge.energy.CapabilityEnergy.register();
        });
        // Baubles' capabilities exist before any mod's @CapabilityInject for them is resolved (only with Curios: the Baubles bridge)
        step("the Baubles capabilities", () -> {
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities.mcc$init();
        });
        step("Baubles' place at a death", () -> {
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios") && LegacyMods.isBridged("Baubles", "1.12.2")) {
                org.kylebeep.legacyconnector.compat.curios.CuriosBaubles1122.beforeMods();
            }
        });
        // Patchouli's guide book is a modern item 1.12 recipes and loot name
        step("the guide book", () -> {
            if (org.kylebeep.legacyconnector.compat.patchouli.PatchouliBooks1122.active()) org.kylebeep.legacyconnector.compat.patchouli.PatchouliBooks1122.registerBridge();
        });
        step("the mods' resource packs", () -> {
            if (FMLEnvironment.dist.isClient()) legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.mcc$addModPacks();
        });
        step("the loading screen's colours", () -> {
            if (FMLEnvironment.dist.isClient()) legacyconnector.v1_12_2.net.minecraftforge.fml.client.SplashProgress.start();
        });
        step("the configuration classes", () -> syncConfigs());
        // mods create their own registries here, before any preInit (EnderIO needs its mod object registry then)
        step("the mods' own registries", () -> post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.NewRegistry()));
        step("the preInit state", () -> Loader.mcc$distributeState(LoaderState.PREINITIALIZATION, legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get(), Loader.instance().getConfigDir()));
    }

    /**
     * The {@code @Config} classes of all mods. Forge syncs them while it constructs a mod, so they are loaded and filled when it posts NewRegistry: a mod may set
     * up content in such a class and read it in a NewRegistry handler. Here it waits for the vanilla registries, which such a class may read.
     */
    private static void syncConfigs() {
        for (LegacyModRecord mod : LegacyMods.ordered()) {
            if (!"1.12.2".equals(mod.version) || org.kylebeep.legacyconnector.core.LegacyLifecycle.hasFailed(mod)
                    || !(mod.platformData instanceof LegacyModContainer1122 container)) continue;
            LegacyModContainer1122.setActive(container);
            try {
                if (mod.mainClass != null) org.kylebeep.legacyconnector.compat.betterconfig.BetterConfigs1122.sync(mod.legacyId,
                        mod.container.getModInfo().getOwningFile().getFile().getScanResult(), mod.mainClass.getClassLoader());
                legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager.sync(mod.legacyId, legacyconnector.v1_12_2.net.minecraftforge.common.config.Config.Type.INSTANCE);
            } finally {
                LegacyModContainer1122.setActive(null);
            }
        }
    }

    private static boolean fillsInstalled;

    /** What add-ons of this version need of a mod whose older version serves them, before the first mod's preInit. */
    private static synchronized void installFills() {
        if (fillsInstalled) return;
        fillsInstalled = true;
        org.kylebeep.legacyconnector.core.crossversion.CrossFills.install("1.12.2");
    }

    @Override
    public List<LegacyModRecord> steps(List<LegacyModRecord> mods) {
        return Loader.mcc$steps(mods, m -> m.platformData instanceof LegacyModContainer1122 c ? c : null);
    }

    @Override
    public void preInit(LegacyModRecord mod) throws Exception {
        installFills();
        var event = new FMLPreInitializationEvent(mod);
        java.io.File own = new java.io.File(new java.io.File(Loader.instance().getConfigDir(), "1.12.2"), mod.legacyId);
        // a mod that once found the shared file unreadable keeps its own folder, so its settings are never overwritten or lost
        if (new java.io.File(own, ".legacyconnector-own-config").isFile()) event.mcc$useConfigDir(own);
        try {
            dispatch(mod, event);
        } catch (Exception e) {
            if (event.mcc$hasConfigDir() || !configParseFailure(e)) throw e;
            // The config folder is shared by every legacy version: a file of the same name that a mod of another Minecraft version wrote
            // (CodeChickenLib 1.7.10's codechickenlib.cfg for the 1.12.2 library) cannot be read by this one. The file stays as it is; this
            // mod gets config/1.12.2/<id>/ from now on.
            LOG.warn("{}: a configuration file in the shared config folder could not be read ({}); using {} for this mod from now on", mod.legacyId, rootMessage(e), own);
            own.mkdirs();
            try {
                java.nio.file.Files.writeString(new java.io.File(own, ".legacyconnector-own-config").toPath(), "config folder of " + mod.legacyId + " (1.12.2)\n");
            } catch (java.io.IOException io) {
                LOG.warn("{}: cannot mark {}: {}", mod.legacyId, own, io.toString());
            }
            var retry = new FMLPreInitializationEvent(mod);
            retry.mcc$useConfigDir(own);
            dispatch(mod, retry);
        }
        if (org.kylebeep.legacyconnector.core.flags.Flags.DEBUG_ASM.get() != null
                && mod.platformData instanceof LegacyModContainer1122 container) {
            try {
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get().mcc$debugFields(container);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Cannot inspect annotation fields for {}: {}", mod.legacyId, e.toString());
            }
        }
    }

    private static boolean configParseFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String n = t.getClass().getName().toLowerCase(java.util.Locale.ROOT), m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (n.contains("config") && (n.contains("exception") || n.contains("error")) && (m.contains("pars") || n.contains("pars") || m.contains("invalid"))) return true;
            if (t.getCause() == t) break;
        }
        return false;
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.toString();
    }

    @Override
    public void init(LegacyModRecord mod) throws Exception {
        Loader.mcc$distributeState(LoaderState.INITIALIZATION);
        dispatch(mod, new FMLInitializationEvent());
    }

    @Override
    public void interMod(LegacyModRecord mod) throws Exception {
        // FML 1.12 went over to this state before it posted the messages (Loader.initializeMods)
        Loader.mcc$setState(LoaderState.POSTINITIALIZATION);
        // IMC is delivered after every mod's init and before any postInit. FML 1.12 posted the IMCEvent to every mod, messages or not
        // (Loader.initializeMods: distributeStateMessage(IMCEvent.class)); mods set themselves up in their IMC handler (1.12.2 EnderIO reads its
        // own recipe files there)
        org.kylebeep.legacyconnector.core.crossversion.CrossImc.imcStarting("1.12.2", mod.legacyId);
        var messages = legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.mcc$drain(mod.legacyId);
        dispatch(mod, new legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.IMCEvent(messages));
        org.kylebeep.legacyconnector.core.crossversion.CrossImc.imcDone("1.12.2", mod.legacyId);
    }

    @Override
    public void lateInterMod(LegacyModRecord mod) throws Exception {
        var messages = legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.mcc$drain(mod.legacyId);
        if (!messages.isEmpty()) dispatch(mod, new legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.IMCEvent(messages));
    }

    @Override
    public void coreModPhase(String phase) {
        if ("imc".equals(phase)) {
            Loader.mcc$setState(LoaderState.POSTINITIALIZATION); // FML went over to this state before it posted the messages
            Loader.mcc$distributeImc();
        }
        if ("loadComplete".equals(phase)) Loader.mcc$distributeState(LoaderState.AVAILABLE);
        if ("postInit".equals(phase)) {
            injectItemStackHolders(); // Forge reinjects after IMC, before postInit
            Loader.mcc$distributeState(LoaderState.POSTINITIALIZATION);
        }
        if (phase.endsWith("Done")) Loader.mcc$afterMods();
    }

    @Override
    public void postInit(LegacyModRecord mod) throws Exception {
        org.kylebeep.legacyconnector.compat.Compat1122.beforePostInit(mod.legacyId);
        dispatch(mod, new FMLPostInitializationEvent());
        org.kylebeep.legacyconnector.compat.Compat1122.afterPostInit(mod.legacyId);
    }

    /** Forge 1.12 posted the registry events after preInit: blocks first, then items (item blocks look their block up). */
    @Override
    public void registryEvents() {
        step("the replaced libraries' content", () -> org.kylebeep.legacyconnector.compat.Compat1122.beforeRegistryEvents());
        post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register<>(
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS));
        // hybrid blocks swapped into an older parent's fields that no 1.12.2 registry took (the parent's 1.12.2 release registered them itself)
        step("the blocks shared between versions", () -> org.kylebeep.legacyconnector.core.crossversion.CrossVersion.registerUnclaimedHybrids());
        MISSING_BLOCK_HOLDERS.clear();
        injectObjectHolders(); // Forge fills the holders after each registry event: item registration reads block holders
        java.util.Set<String> blocksMissingForItems = new java.util.TreeSet<>(MISSING_BLOCK_HOLDERS);
        // Forge registers the enabled universal bucket during the item registry event.
        step("the universal bucket", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.registerForgeBucket());
        post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register<>(
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS));
        injectObjectHolders(); // later registry events (recipes) read the holders
        step("the block items", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.flushPendingBlockItems()); // an ItemBlock whose block came after its item is registered now
        // Forge posted the other registries, the mods' own among them, sorted by name. The holders are filled around the mods' own: Vampirism's skills
        // (vampirism:skills) are built from the actions registered before them (vampirism:actions) through holder fields; and before the events of
        // the potion types and the professions, once the game's own are there. All are populated before the recipes:
        // mods such as CraftTweaker snapshot entity and biome definitions at the start of the recipe registry event.
        for (var registry : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122R.afterItems()) {
            if (registry == org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.POTIONS) {
                step("the potion effects", () -> org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.flush());
            } else if (registry == org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.POTION_TYPES || registry == org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.VILLAGER_PROFESSIONS) {
                step("the potion types and villagers", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122R.postSynthesized(registry, Platform1122::injectObjectHolders, Platform1122::post));
                continue;
            } else if (org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.customRegistries().contains(registry)) {
                step("a mod's own registry", () -> postCustom(registry));
                continue;
            }
            postRegister(registry);
        }
        if (FMLEnvironment.dist.isClient()) {
            post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.ModelRegistryEvent());
            step("the game's font renderers", () -> legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mcc$makeFonts());
            step("the first atlas stitch", () -> org.kylebeep.legacyconnector.v1_12_2.client.Client1122.earlyStitchPre());
        }
        // Forge's Loader.initializeMods came to the recipes after every other registry and the models: the game's own are in the registry, then
        // CraftingHelper.loadRecipes read each mod's assets/<mod>/recipes JSON, and only then the recipe event went out. Its handlers find all of
        // them, and replace or remove what is in their way.
        injectObjectHolders(); // recipe code reads the potion, sound and enchantment holders
        step("the vanilla recipes", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.RECIPES.mcc$fill());
        step("the mods' recipe files", () -> legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.loadRecipes(false));
        step("the mods' recipe files, after a failed step before them", () -> legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.mcc$readRecipeFiles());
        post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register<>(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.RECIPES));
        MISSING_HOLDERS.clear();
        injectObjectHolders();
        if (!MISSING_HOLDERS.isEmpty()) LOG.warn("Object holders with nothing registered under their name: {}", MISSING_HOLDERS);
        // block holders the item registry event saw empty although the name exists by now: item blocks made from them got a null block
        blocksMissingForItems.removeAll(MISSING_HOLDERS);
        if (!blocksMissingForItems.isEmpty()) LOG.warn("Block holders still empty when the items were registered (their names came later): {}", blocksMissingForItems);
        injectItemStackHolders(); // Forge injects these after all registry events, before init
        // declared version bridges: another version's old names of a hosted 1.12.2 mod get its items
        org.kylebeep.legacyconnector.core.crossversion.VersionBridges.registerItems("1.12.2",
                org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.BRIDGE_ITEMS);
        org.kylebeep.legacyconnector.core.crossversion.VersionBridges.itemsReady("1.12.2");
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void postRegister(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.Reg<?> registry) {
        post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register(registry));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void postCustom(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.Reg<?> custom) {
        if (custom.getRegistrySuperType() == null) return;
        injectObjectHolders();
        post(new legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register(custom));
        injectObjectHolders(); // Forge filled the holders right after the registry's event: the recipes event reads them
    }

    private static final java.util.Set<String> LOG_MODDED_HOLDERS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> MISMATCHED_HOLDERS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> MISSING_HOLDERS = new java.util.TreeSet<>();
    private static final java.util.Set<String> MISSING_BLOCK_HOLDERS = new java.util.TreeSet<>();

    /** Populate static stack holders from the active item registry, preserving metadata and SNBT. */
    private static void injectItemStackHolders() {
        int injected = 0;
        java.util.Set<Field> seen = new java.util.HashSet<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        var table = legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get();
        String annotation = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ItemStackHolder.class.getName();
        // The global FML scan also includes legacy classes moved to a shared game library, and
        // avoids visiting one translated file once for each mod container it declares.
        for (var a : table.getAll(annotation)) {
            try {
                Class<?> owner = Class.forName(a.getClassName(), false, loader);
                Field field = owner.getDeclaredField(a.getObjectName());
                if (!seen.add(field)) continue;
                var holder = field.getAnnotation(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ItemStackHolder.class);
                if (holder == null || !Modifier.isStatic(field.getModifiers()) || field.getType() != legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class) continue;
                var value = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.makeItemStack(holder.value(), holder.meta(), 1, holder.nbt());
                org.kylebeep.legacyconnector.core.StaticFields.set(field, value);
                injected++;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                LOG.warn("Cannot inject item stack holder {}.{}: {}", a.getClassName(), a.getObjectName(), e.toString());
            }
        }
        if (injected != 0) LOG.info("Injected {} legacy item stack holder(s)", injected);
    }

    /** {@code ObjectHolderRegistry.applyObjectHolders()}: mods refill their holders after registering late. */
    public static void applyObjectHolders() {
        injectObjectHolders();
    }

    /** {@code @GameRegistry.ObjectHolder} fields (and classes with a mod id) receive the registered block or item of their name. */
    private static void injectObjectHolders() {
        String desc = Type.getDescriptor(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ObjectHolder.class);
        for (LegacyModRecord mod : LegacyMods.all()) {
            if (!"1.12.2".equals(mod.version) || mod.container == null) continue;
            var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
            if (scan == null) continue;
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            for (var a : scan.getAnnotations()) {
                if (!a.annotationType().getDescriptor().equals(desc)) continue;
                try {
                    Class<?> owner = Class.forName(a.clazz().getClassName(), false, loader);
                    String member = a.memberName();
                    if (member.equals(a.clazz().getClassName()) || member.isEmpty()) {
                        var holder = owner.getAnnotation(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ObjectHolder.class);
                        if (holder == null) continue;
                        for (Field f : org.kylebeep.legacyconnector.core.HolderFields.ofClass(owner,
                                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ObjectHolder.class)) {
                            holderField(f, holder.value() + ":" + f.getName().toLowerCase(java.util.Locale.ROOT));
                        }
                    } else {
                        Field f = owner.getDeclaredField(member);
                        var holder = f.getAnnotation(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.ObjectHolder.class);
                        if (holder != null) holderField(f, holder.value().contains(":") ? holder.value() : mod.legacyId + ":" + holder.value());
                    }
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOG.warn("{}: cannot inject the object holder {}: {}", mod.legacyId, a.memberName(), e.toString());
                }
            }
        }
        // API libraries (an original jar beside its native successor): their holders name the native mod's content
        org.kylebeep.legacyconnector.v1_12_2.bridge.ApiLibraryHolders1122.inject();
    }

    /** The registry whose entry type the field type is or extends (a holder may be typed by the entry's own class), quietly null if none. */
    private static legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry<?> registryFor(Class<?> type) {
        java.util.List<legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry> all = new java.util.ArrayList<>();
        java.util.Collections.addAll(all, legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.POTIONS,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.ENCHANTMENTS,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.SOUND_EVENTS,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.BIOMES,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.ENTITIES,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.VILLAGER_PROFESSIONS,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.POTION_TYPES,
                // TerraFirmaCraft reads its serializer back through a holder: without it every one of its animals failed to initialise
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.DATA_SERIALIZERS,
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.RECIPES);
        all.addAll(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.customRegistries());
        for (var reg : all) {
            Class<?> superType = reg == null ? null : reg.getRegistrySuperType();
            if (superType != null && superType.isAssignableFrom(type)) return reg;
        }
        return null;
    }

    private static void holderField(Field f, String name) {
        var key = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name);
        Object value = null;
        if (legacyconnector.v1_12_2.net.minecraft.block.Block.class.isAssignableFrom(f.getType())) value = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(key);
        else if (legacyconnector.v1_12_2.net.minecraft.item.Item.class.isAssignableFrom(f.getType())) value = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.getValue(key);
        else if (legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.class.isAssignableFrom(f.getType())) {
            // any other registry, mods' own included (TerraFirmaCraft's Metal holders, read by its item registration)
            var reg = registryFor(f.getType());
            if (reg != null && reg.containsKey(key)) value = reg.getValue(key);
            else if (LOG_MODDED_HOLDERS.add(f.getDeclaringClass().getName() + "." + f.getName())) {
                // a mod's own registry entry (Vampirism's actions read by its skills): say why it stays null, once per field
                LOG.debug("Object holder {}.{} ({}): {} for {}", f.getDeclaringClass().getSimpleName(), f.getName(), name,
                        reg == null ? "no registry holds " + f.getType().getName() : "nothing registered in " + reg.getRegistrySuperType().getSimpleName(), key);
            }
        }
        else if (org.kylebeep.legacyconnector.core.crossversion.Hybrid.class.isAssignableFrom(f.getType())) value = hybridHolder(f.getType(), key);
        if (value == null || !f.getType().isInstance(value)) {
            if (value == null && (legacyconnector.v1_12_2.net.minecraft.block.Block.class.isAssignableFrom(f.getType())
                    || legacyconnector.v1_12_2.net.minecraft.item.Item.class.isAssignableFrom(f.getType()))) MISSING_HOLDERS.add(name);
            if (value == null && legacyconnector.v1_12_2.net.minecraft.block.Block.class.isAssignableFrom(f.getType())) MISSING_BLOCK_HOLDERS.add(name);
            // found under the name, but not the field's type: the holder stays as it was (Forge 1.12 did the same); say why, once per field
            if (value != null && MISMATCHED_HOLDERS.add(f.getDeclaringClass().getName() + "." + f.getName())) LOG.warn(Holders1122.describeMismatch(f, name, value));
            return;
        }
        try {
            org.kylebeep.legacyconnector.core.StaticFields.set(f, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Cannot inject {} into {}: {}", name, f, e.toString());
        }
    }

    /**
     * A holder typed by an add-on's hybrid class (a 1.12.2 block or item extending another version's): the 1.12 registry holds the hybrid's
     * 1.12.2 view under the name, and the field takes the hybrid itself, as the add-on's own 1.12 registry would have handed it (its item
     * blocks are made from the field). Null when the name holds no view of it.
     */
    static Object hybridHolder(Class<?> type, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key) {
        Object found = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.containsKey(key)
                ? org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(key) : null;
        if (!(found instanceof org.kylebeep.legacyconnector.core.crossversion.Hybrid.View)) {
            found = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.containsKey(key)
                    ? org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.getValue(key) : null;
        }
        return Holders1122.hybridOf(found, type);
    }

    static void post(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event event) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        if (event instanceof legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.Register) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.CoreLibRegistry1122.afterRegistryEvent(event);
        }
    }

    private static void step(String what, org.kylebeep.legacyconnector.core.LoadSteps.Step step) {
        org.kylebeep.legacyconnector.core.LoadSteps.step("1.12.2", what, step);
    }

    /** Each step on its own: an error one mod causes in one of them must not cost the other mods the steps after it. */
    @Override
    public void afterPostInit() {
        Loader.mcc$setState(LoaderState.AVAILABLE); // its event goes out with the mods' loadComplete
        step("reading the blocks' properties again", () -> org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.refreshChanged()); // blocks set up after they were registered
        step("the 1.8 biomes", () -> legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$registerNumbered()); // 1.8 biomes, registered by number only
        // also when no mod registered an entity: one that is spawned without a registration still needs a host
        step("the hosts of unregistered entities", () -> org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.registerFallbacks());
        step("the names without a mod's id", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.GameNamed1122.aliases());
        step("the mods' registry checks", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.validateCustom());
        step("the statistics", () -> legacyconnector.v1_12_2.net.minecraft.stats.StatList.mcc$fillArrays(org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()));
        step("the subtypes of the items", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.completeSubtypes()); // mods' own registries are filled by now
        step("the subtype blocks", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.register()); // ore blocks whose subtypes need different block tags: one block each
        step("the deepslate ores", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122.register()); // the ore dictionary is complete by now
        step("the subtype blocks' deepslate ores", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.finish());
        // multiblocks the mods made in preInit (before their blocks were modern blocks) go to the modern Patchouli now
        step("the guide books' multiblocks", () -> {
            if (org.kylebeep.legacyconnector.compat.patchouli.PatchouliBooks1122.active()) org.kylebeep.legacyconnector.compat.patchouli.PatchouliApi1122.flush();
        });
        PlacementSelfTest1122.register();
        org.kylebeep.legacyconnector.compat.top.TopSelfTest1122.register();
        OracleSelfTest1122.register();
        step("the fluids", () -> {
            org.kylebeep.legacyconnector.compat.Compat1122.beforeFluids();
            org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.register();
            org.kylebeep.legacyconnector.compat.Compat1122.afterFluids();
        });
        step("the version bridges", () -> org.kylebeep.legacyconnector.core.crossversion.VersionBridges.itemsReady("1.12.2")); // the subtypes are complete by now
        step("the block entity type", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.registerType());
        step("the Baubles items", () -> {
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) {
                org.kylebeep.legacyconnector.compat.curios.CuriosBaubles1122.registerItems();
                // not with the bridge switched off: the real Baubles has the same channel and numbers
                if (LegacyMods.isBridged("Baubles", "1.12.2")) legacyconnector.v1_12_2.baubles.common.network.PacketHandler.init();
            }
        });
        step("the Waila plugins", () -> org.kylebeep.legacyconnector.compat.waila.Waila1122.processPlugins());
        step("the TOP registrations", () -> org.kylebeep.legacyconnector.compat.top.TopBridge1122.processRegistrations());
        step("the summary", () -> {
            java.util.Map<String, int[]> perMod = new java.util.TreeMap<>();
            for (var item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
                var name = item.getRegistryName();
                if (name != null) perMod.computeIfAbsent(name.getNamespace(), k -> new int[2])[0]++;
            }
            for (var block : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.getValues()) {
                var name = block.getRegistryName();
                if (name != null && block.mcc$modern != null && !"minecraft".equals(name.getNamespace())) perMod.computeIfAbsent(name.getNamespace(), k -> new int[2])[1]++;
            }
            StringBuilder sb = new StringBuilder();
            perMod.forEach((k, v) -> sb.append(' ').append(k).append('=').append(v[0]).append('/').append(v[1]));
            LOG.info("1.12.2 items/blocks per mod:{}", sb);
            String unlisted = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.unlistedSummary();
            if (!unlisted.isEmpty()) LOG.info("1.12.2 block subtypes no creative tab lists, registered as items:{}", unlisted);
            String dbg = Flags.DEBUG_ITEMS.get();
            if (dbg != null) {
                StringBuilder ids = new StringBuilder();
                for (var item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
                    var name = item.getRegistryName();
                    if (name != null && name.getNamespace().equals(dbg)) ids.append(' ').append(name.getPath());
                }
                LOG.info("1.12.2 items of {}:{}", dbg, ids);
            }
            LOG.info("1.12.2 content registered: {} blocks, {} items, {} recipes, {} fluids, {} ore dictionary names",
                    org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems().stream().filter(i -> i instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock).count(),
                    org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems().size(),
                    org.kylebeep.legacyconnector.v1_12_2.bridge.GameRecipes1122.registeredByMods(),
                    legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getRegisteredFluids().size(),
                    legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreNames().length);
        });
        step("the spawn eggs", () -> org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.registerMissingEggs());
        step("the creative tabs", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.CreativeTabBridge1122.registerTabs());
        step("the world types", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyWorldPresets1122.registerNames());
        step("the biome map", () -> org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomeClimate1122.readAhead());
    }

    @Override
    public void loadComplete(LegacyModRecord mod) throws Exception {
        dispatch(mod, new FMLLoadCompleteEvent());
        legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
    }
}
