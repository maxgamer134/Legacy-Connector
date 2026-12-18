package org.kylepitcock.legacyconnector.v1_7_10;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.SidedProxy;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInitializationEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPostInitializationEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.kylepitcock.legacyconnector.core.LegacyModRecord;
import org.kylepitcock.legacyconnector.core.LegacyMods;
import org.kylepitcock.legacyconnector.core.LegacyPlatform;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.CreativeTabBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 1.7.10 FML semantics: {@code @Mod} lifecycle handlers, instance/proxy/metadata injection, IMC. */
public final class Platform1710 implements LegacyPlatform {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.7.10");
    private static final String SIDED_PROXY = Type.getDescriptor(SidedProxy.class);

    @Override
    public String version() {
        return "1.7.10";
    }

    private static boolean coreModsConstructed;

    @Override
    public void construct(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.CONSTRUCTING);
        injectBundledLanguages();
        // the untracked host types of entities no mod registered (client-only effect entities: Morph's acquisition, iChunUtil's trails)
        // exist from the start; they could not be registered once the registries are frozen, so a pack without a registering mod had none
        org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts.registerFallbacks();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CoreModPlugins.runAll(loader);
        // FML constructed the coremods' mod containers before the mods: a library's mod (Immibis Core) checks whether its container already set it up
        if (!coreModsConstructed) {
            coreModsConstructed = true;
            coreModPhase("construct");
        }
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$loadApiPackages(loader);
        // FML's Scala adapter: an `object` mod is the singleton Foo$.MODULE$, and its handlers live on Foo$.
        Class<?> scalaModule = null;
        try {
            scalaModule = Class.forName(mod.mainClassName + "$", false, loader);
            scalaModule.getField("MODULE$");
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            scalaModule = null;
        }
        mod.mainClass = scalaModule != null ? scalaModule : Class.forName(mod.mainClassName, true, loader);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodHooks.afterConstruct(loader);
        LegacyModContainer1710 container = new LegacyModContainer1710(mod);
        mod.platformData = container;
        LegacyModContainer1710.setActive(container);
        try {
            // @Mod(modLanguageAdapter): the adapter constructs the mod and sets its proxies (Kotlin objects), as FML's FMLModContainer did
            legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter adapter = languageAdapter(mod, loader);
            if (adapter != null) {
                mod.instance = adapter.getNewInstance(container, mod.mainClass, loader, null);
            } else if (scalaModule != null) {
                mod.instance = scalaModule.getField("MODULE$").get(null);
            } else {
                var ctor = mod.mainClass.getDeclaredConstructor();
                ctor.setAccessible(true);
                mod.instance = ctor.newInstance();
            }
            injectInstanceAndMetadata(mod, container);
            injectProxies(mod, loader, adapter);
            if (adapter != null) adapter.setInternalProxies(container, FMLEnvironment.dist.isClient()
                    ? legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT : legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER, loader);
            // 1.6.4's @NetworkMod: the channels and handlers it declares are registered as FML did when the mod loaded
            if ("1.6.4".equals(mod.version) || "1.5.2".equals(mod.version) || "1.4.7".equals(mod.version)) org.kylepitcock.legacyconnector.v1_6_4.bridge.NetworkModHook.apply(mod);
        } finally {
            LegacyModContainer1710.setActive(null);
        }
        dispatch(mod, new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent());
        // the mod list's Config button opens the mod's @Mod(guiFactory) screen
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.v1_7_10.client.LegacyConfigScreens.register(mod);
    }

    private static boolean languagesInjected;

    /**
     * FML read every mod's bundled en_US lang into the server translation table before constructing the mods (see
     * {@code LanguageRegistry.mcc$loadLanguagesFor}); done for all 1.7.10 mods before the first one is constructed.
     */
    private static void injectBundledLanguages() {
        if (languagesInjected) return;
        languagesInjected = true;
        for (LegacyModRecord m : LegacyMods.ordered()) {
            if (!LegacyMods.family(m.version).equals("1.7.10")) continue;
            try {
                legacyconnector.v1_7_10.cpw.mods.fml.common.registry.LanguageRegistry.mcc$loadLanguagesFor(m.originalFile());
            } catch (RuntimeException e) {
                LOG.debug("Could not read the lang files of {}: {}", m, e.toString());
            }
        }
    }

    private static void injectInstanceAndMetadata(LegacyModRecord mod, LegacyModContainer1710 container) throws IllegalAccessException {
        for (Field f : mod.mainClass.getDeclaredFields()) {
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
                // FML wrote static finals too (AE2's INSTANCE): ReflectionCompat falls back to Unsafe where the JVM refuses.
                if (value != null && f.getType().isInstance(value)) org.kylepitcock.legacyconnector.compat.jdk.ReflectionCompat.set(f, target, value);
            }
            if (meta != null) org.kylepitcock.legacyconnector.compat.jdk.ReflectionCompat.set(f, target, container.getMetadata());
        }
    }

    @Override
    public void registryEvents() {
        injectObjectHolders();
        // between preInit and init, 1.7.10's startGame stitched the block and item atlases once (TextureStitchEvent.Pre/Post)
        try {
            org.kylepitcock.legacyconnector.v1_7_10.Assets1710.firstStitch();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The first legacy atlas stitch failed: {}", e.toString());
        }
    }

    private static final String OBJECT_HOLDER = Type.getDescriptor(legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.ObjectHolder.class);

    /**
     * FML filled {@code @GameRegistry.ObjectHolder} fields (whole classes keyed by field name, or single fields keyed by
     * "modid:name") from the registries once the mods had registered their content; static finals included.
     */
    private static void injectObjectHolders() {
        for (LegacyModRecord mod : LegacyMods.ordered()) {
            if (!LegacyMods.family(mod.version).equals("1.7.10")) continue;
            try {
                var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
                if (scan == null) continue;
                var loader = mod.mainClass != null ? mod.mainClass.getClassLoader() : Platform1710.class.getClassLoader();
                java.util.Map<String, String> classHolders = new java.util.HashMap<>();
                List<ModFileScanData.AnnotationData> fieldHolders = new ArrayList<>();
                for (var a : scan.getAnnotations()) {
                    if (!a.annotationType().getDescriptor().equals(OBJECT_HOLDER)) continue;
                    if (a.targetType() == java.lang.annotation.ElementType.TYPE) {
                        classHolders.put(a.clazz().getClassName(), String.valueOf(a.annotationData().get("value")));
                    } else {
                        fieldHolders.add(a);
                    }
                }
                for (var e : classHolders.entrySet()) {
                    Class<?> owner = Class.forName(e.getKey(), false, loader);
                    for (Field f : owner.getDeclaredFields()) {
                        if (!Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                        var own = f.getAnnotation(legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.ObjectHolder.class);
                        applyHolder(f, own != null ? own.value() : e.getValue() + ":" + f.getName(), e.getValue());
                    }
                }
                for (var a : fieldHolders) {
                    Class<?> owner = Class.forName(a.clazz().getClassName(), false, loader);
                    Field f = owner.getDeclaredField(a.memberName());
                    if (classHolders.containsKey(owner.getName())) continue;
                    applyHolder(f, String.valueOf(a.annotationData().get("value")), mod.legacyId);
                }
            } catch (Throwable t) {
                LOG.warn("{}: could not inject @ObjectHolder fields: {}", mod.legacyId, t.toString());
            }
        }
    }

    private static void applyHolder(Field f, String name, String defaultMod) throws Exception {
        String full = name.contains(":") ? name : defaultMod + ":" + name;
        Object value = null;
        Class<?> type = f.getType();
        if (legacyconnector.v1_7_10.net.minecraft.block.Block.class.isAssignableFrom(type)) {
            value = BlockBridge.byName(full);
        } else if (legacyconnector.v1_7_10.net.minecraft.item.Item.class.isAssignableFrom(type)) {
            value = org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.byName(full);
        }
        if (value == null || !type.isInstance(value)) return;
        f.setAccessible(true);
        org.kylepitcock.legacyconnector.compat.jdk.ReflectionCompat.set(f, null, value);
    }

    /** @SidedProxy may sit on any class of the mod; FML found them through its annotation scan, as we do. */
    /** The mod's {@code @Mod(modLanguageAdapter)} class, constructed; null when it names none (or it cannot be made: the mod is then built as a Java mod). */
    private static legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter languageAdapter(LegacyModRecord mod, ClassLoader loader) {
        Mod annotation = mod.mainClass.getAnnotation(Mod.class);
        if (annotation == null) {
            try {
                annotation = Class.forName(mod.mainClassName, false, loader).getAnnotation(Mod.class);
            } catch (ClassNotFoundException | LinkageError e) {
                return null;
            }
        }
        if (annotation == null || annotation.modLanguageAdapter().isEmpty()) return null;
        try {
            var ctor = Class.forName(annotation.modLanguageAdapter(), true, loader).getDeclaredConstructor();
            ctor.setAccessible(true);
            return (legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter) ctor.newInstance();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            LOG.error("{}: language adapter {} could not be created: {}", mod.legacyId, annotation.modLanguageAdapter(), e.toString());
            return null;
        }
    }

    private static void injectProxies(LegacyModRecord mod, ClassLoader loader, legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter adapter) throws Exception {
        List<ModFileScanData.AnnotationData> found = new ArrayList<>();
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan != null) {
            for (var a : scan.getAnnotations()) if (a.annotationType().getDescriptor().equals(SIDED_PROXY)) found.add(a);
        }
        boolean client = FMLEnvironment.dist.isClient();
        // The translator's own list: classes moved to shared jars are not in this mod file's scan.
        List<String[]> targets = new ArrayList<>();
        for (var a : found) targets.add(new String[] {a.clazz().getClassName(), a.memberName()});
        if (mod.metadata != null && mod.metadata.has("sidedProxies")) {
            for (var e : mod.metadata.getAsJsonArray("sidedProxies")) {
                String[] parts = e.getAsString().split("#", 2);
                boolean dup = false;
                for (String[] t : targets) if (t[0].equals(parts[0]) && t[1].equals(parts[1])) dup = true;
                if (!dup && parts.length == 2) targets.add(parts);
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
            String cls = client ? sp.clientSide() : sp.serverSide();
            if (cls.isEmpty()) cls = f.getType().getName();
            Object proxy;
            try {
                var c = Class.forName(cls, true, loader).getDeclaredConstructor();
                c.setAccessible(true);
                proxy = c.newInstance();
            } catch (ClassNotFoundException e) {
                LOG.error("{}: proxy class {} not found", mod.legacyId, cls);
                continue;
            }
            if (adapter != null) {
                adapter.setProxy(f, owner, proxy);
                continue;
            }
            f.setAccessible(true);
            if (Modifier.isStatic(f.getModifiers())) {
                f.set(null, proxy);
                continue;
            }
            // FML saw every @SidedProxy of the mod's jar: a jar of two Scala `object` mods has each object's proxy field on its own
            // singleton (FML's Scala adapter set it through Foo$.MODULE$), never on the other mod's instance
            Object receiver = owner.isInstance(mod.instance) ? mod.instance : scalaModule(owner);
            if (receiver == null) {
                LOG.warn("{}: @SidedProxy field {}.{} is an instance field of a class that is not the mod's; left unset", mod.legacyId, owner.getName(), f.getName());
                continue;
            }
            f.set(receiver, proxy);
        }
    }

    /** The Scala singleton ({@code MODULE$}) of {@code owner} ({@code Foo$} itself or the companion of {@code Foo}), or null. */
    public static Object scalaModule(Class<?> owner) {
        try {
            Class<?> module = owner.getName().endsWith("$") ? owner : Class.forName(owner.getName() + "$", true, owner.getClassLoader());
            Field instance = module.getField("MODULE$");
            if (!Modifier.isStatic(instance.getModifiers())) return null;
            Object value = instance.get(null);
            return owner.isInstance(value) ? value : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Invokes every {@code @Mod.EventHandler} method of the mod whose parameter accepts {@code event}. */
    private static void dispatch(LegacyModRecord mod, FMLEvent event) throws Exception {
        LegacyModContainer1710 container = (LegacyModContainer1710) mod.platformData;
        LegacyModContainer1710.setActive(container);
        try {
            for (Method m : handlers(mod.mainClass)) {
                if (m.getParameterTypes()[0].isInstance(event)) {
                    m.setAccessible(true);
                    try {
                        m.invoke(Modifier.isStatic(m.getModifiers()) ? null : mod.instance, event);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause() instanceof Exception ex ? ex : new RuntimeException(e.getCause());
                    }
                }
            }
        } finally {
            LegacyModContainer1710.setActive(null);
        }
    }

    /** {@code @Mod.EventHandler}, or one of the per-event annotations Forge 1.6.4 mods use (@PreInit, @Init, @ServerStarting, ...). */
    private static boolean isLifecycleHandler(Method m) {
        return m.isAnnotationPresent(Mod.EventHandler.class) || m.isAnnotationPresent(Mod.PreInit.class) || m.isAnnotationPresent(Mod.Init.class)
                || m.isAnnotationPresent(Mod.PostInit.class) || m.isAnnotationPresent(Mod.ServerAboutToStart.class)
                || m.isAnnotationPresent(Mod.ServerStarting.class) || m.isAnnotationPresent(Mod.ServerStarted.class)
                || m.isAnnotationPresent(Mod.ServerStopping.class) || m.isAnnotationPresent(Mod.ServerStopped.class);
    }

    private static List<Method> handlers(Class<?> cls) {
        List<Method> out = new ArrayList<>();
        // An override of an annotated superclass method is the same handler: invoking both would run it twice.
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                // Forge 1.5/1.6 only looked at the mod class's own methods for @PreInit/@Init/...: Immibis' ModBase annotates its
                // base _preinit too and every mod calls it from its own handler, so inheriting it would run it twice.
                if (isLifecycleHandler(m) && m.getParameterCount() == 1
                        && (c == cls || m.isAnnotationPresent(Mod.EventHandler.class))
                        && seen.add(m.getName() + ":" + m.getParameterTypes()[0].getName())) out.add(m);
            }
        }
        return out;
    }

    /** Dispatches a server lifecycle event to every 1.7.10 mod. */
    public static void dispatchAll(Function<LegacyModRecord, FMLEvent> factory) {
        for (LegacyModRecord mod : LegacyMods.ordered()) {
            if (!LegacyMods.family(mod.version).equals("1.7.10") || mod.instance == null || org.kylepitcock.legacyconnector.core.LegacyLifecycle.hasFailed(mod)) continue;
            try {
                dispatch(mod, factory.apply(mod));
            } catch (Exception | LinkageError e) {
                // A mod that failed to link (a missing optional API such as ComputerCraft's turtle API) must not end the server.
                LOG.error("{} failed handling a server lifecycle event", mod.legacyId, e);
            }
        }
    }

    @Override
    public void beforePreInit() {
        // content holders of libraries a native successor replaces, read by add-ons in their preInit
        org.kylepitcock.legacyconnector.compat.Compat1710.beforePreInit();
    }

    @Override
    public void coreModPhase(String phase) {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToCoreModBuses(switch (phase) {
            case "construct" -> new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent();
            case "preInit" -> new FMLPreInitializationEvent(null);
            case "init" -> new FMLInitializationEvent();
            default -> new FMLPostInitializationEvent();
        });
        // every mod's init is done: the blocks whose mods gave them an item but never registered them become real now (see registerImplicitDeclared)
        if (phase.equals("postInit")) BlockBridge.registerImplicitDeclared();
    }

    @Override
    public void preInit(LegacyModRecord mod) throws Exception {
        org.kylepitcock.legacyconnector.compat.mods.OfflineServiceDefaults.beforePreInit(mod.modernId, java.nio.file.Path.of(System.getProperty("user.dir")));
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.PREINITIALIZATION);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.setDeferDiscovery(true);
        try {
            dispatch(mod, new FMLPreInitializationEvent(mod));
        } finally {
            org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.setDeferDiscovery(false);
            org.kylepitcock.legacyconnector.v1_7_10.bridge.PotionBridge.flush(); // potions the phase left unnamed register by number
        }
    }

    @Override
    public void init(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.INITIALIZATION);
        try {
            dispatch(mod, new FMLInitializationEvent());
        } finally {
            // Subtypes of the items registered in preInit are listed after the mod's init, not its preInit: getSubItems
            // initializes the mod's classes, and in 1.7.10 nothing called it before init had set them up in their own order
            // (ChromatiCraft's ResearchLevel must initialize before ChromaResearchManager, which init guarantees). Stacks built
            // meanwhile keep their legacy item and meta and resolve to the variant once it exists.
            org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.markInitDone(mod.modernId);
            org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.retryFailedDiscovery(mod.modernId);
            org.kylepitcock.legacyconnector.v1_7_10.bridge.PotionBridge.flush();
        }
    }

    @Override
    public void interMod(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.INITIALIZATION);
        // IMC is delivered after every mod's init and before any postInit, like FML 7.10.
        // bridges that talk to a mod through its own IMC API queue their messages now, when every mod's init has registered its content
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks.beforeDelivery(mod.legacyId);
        var messages = FMLInterModComms.mcc$drain(mod.legacyId);
        if (!messages.isEmpty()) dispatch(mod, new FMLInterModComms.IMCEvent(messages));
    }

    @Override
    public void lateInterMod(LegacyModRecord mod) throws Exception {
        var messages = FMLInterModComms.mcc$drain(mod.legacyId);
        if (!messages.isEmpty()) dispatch(mod, new FMLInterModComms.IMCEvent(messages));
    }

    @Override
    public void postInit(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.POSTINITIALIZATION);
        try {
            dispatch(mod, new FMLPostInitializationEvent());
        } finally {
            org.kylepitcock.legacyconnector.v1_7_10.bridge.PotionBridge.flush();
        }
    }

    @Override
    public void afterPostInit() {
        org.kylepitcock.legacyconnector.v1_7_10.bridge.PotionBridge.flush();
        org.kylepitcock.legacyconnector.v1_6_4.bridge.BlockSwaps164.flush(); // numeric-id versions' block replacements, before unregistered blocks register
        org.kylepitcock.legacyconnector.v1_6_4.bridge.ItemSwaps164.flush(); // and their item replacements (after the blocks: an ItemBlock follows its block)
        BlockBridge.registerImplicit();
        BlockBridge.flushPendingOreTwins();
        BlockBridge.registerNamedTwins(); // the generators have said what their ores replace
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.registerImplicit();
        injectObjectHolders();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.Brewing1710.ensureListener();
        legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance().mcc$syncSwappedList();
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        List<LegacyBlockAdapter> adapters = new ArrayList<>();
        for (var b : BlockBridge.modBlocks()) if (b.mcc$modern instanceof LegacyBlockAdapter a) adapters.add(a);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.markAllInitDone();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.retryFailedDiscovery();
        // every subtype item exists now: the subtypes' blocks, which the host block entity type below must accept
        adapters.addAll(org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockFlattening1710.register());
        org.kylepitcock.legacyconnector.v1_7_10.bridge.FluidBridge.register();
        org.kylepitcock.legacyconnector.core.registry.LegacyRegistrar.dumpLegacyKeys();
        TileEntityBridge.registerType(adapters);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodSitesMobs.afterPostInit(); // coremod hooks that add eggs or change effect amounts
        org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts.registerMapped();
        CreativeTabBridge.registerTabs();
        if (org.kylepitcock.legacyconnector.core.NativeMods.isLoaded("curios")) org.kylepitcock.legacyconnector.compat.curios.CuriosBaubles.registerItems();
        org.kylepitcock.legacyconnector.compat.waila.WailaBridge.processRegistrations();
        // Mods (Biomes O' Plenty) replace the vanilla biome statics by reflection and can leave them null: put the vanilla ones back,
        // and initialise the class on this thread so no generation worker is the first to touch it.
        legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.mcc$restoreVanillaStatics();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyBiomeLayers.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyWorldPresets.registerNames();
        org.kylepitcock.legacyconnector.core.DevConsoles.registerServerScript();
        org.kylepitcock.legacyconnector.v1_7_10.entity.EntitySelfTest.register();
        org.kylepitcock.legacyconnector.v1_7_10.entity.BlockSelfTest.register();
        org.kylepitcock.legacyconnector.v1_7_10.entity.OracleSelfTest.register();
        org.kylepitcock.legacyconnector.v1_7_10.entity.DimensionSelfTest.register();
        org.kylepitcock.legacyconnector.v1_7_10.entity.WorldGenSelfTest.register();
        // after the dimension self test: its chunks count in the modern terrain self test (the verdicts are logged either way)
        org.kylepitcock.legacyconnector.v1_7_10.dimension.ModernTerrain1710.register();
        org.kylepitcock.legacyconnector.v1_7_10.entity.VillageSelfTest.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.registerSaving();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.VillagerBridge.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.DevCommands1710.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyContentSummary.register();
        org.kylepitcock.legacyconnector.core.RecipeSyncGuard.register();
        org.kylepitcock.legacyconnector.core.JoinPayloadSizeTest.register();
        org.kylepitcock.legacyconnector.core.ArrivalUnstick.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.SneakUse1710.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks.runAfterLoad();
        LOG.info("1.7.10: {} block(s), {} item(s), {} recipe(s) translated", adapters.size(),
                org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.modItems().size(), org.kylepitcock.legacyconnector.v1_7_10.bridge.RecipeBridge.count());
    }

    @Override
    public void loadComplete(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        dispatch(mod, new FMLLoadCompleteEvent());
    }
}
