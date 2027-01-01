package org.kylebeep.legacyconnector.v1_7_10;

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
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.LegacyPlatform;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CreativeTabBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 1.7.10 FML semantics: {@code @Mod} lifecycle handlers, instance/proxy/metadata injection, IMC. */
public final class Platform1710 implements LegacyPlatform {
    /** The {@code @Mod.InstanceFactory} method of the class, or null: FML 1.7.10 took a static one without arguments, and the first of several. */
    static Method factory(Class<?> type) {
        Method factory = null;
        for (Method m : Declared.methods(type)) {
            if (!m.isAnnotationPresent(Mod.InstanceFactory.class)) continue;
            if (!Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0) {
                LoggerFactory.getLogger("LegacyConnector/Mods").warn("Ignoring @Mod.InstanceFactory {}: it must be static and take no arguments", m);
            } else if (factory != null) {
                LoggerFactory.getLogger("LegacyConnector/Mods").warn("Ignoring the second @Mod.InstanceFactory {}", m);
            } else {
                factory = m;
            }
        }
        if (factory != null) factory.setAccessible(true);
        return factory;
    }

    /** The mod's object as FML's Java adapter made it: the factory method's, else a new one. */
    static Object create(Class<?> type) throws ReflectiveOperationException {
        Method factory = factory(type);
        if (factory != null) return factory.invoke(null);
        var ctor = Declared.constructor(type);
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.7.10");
    private static final String SIDED_PROXY = Type.getDescriptor(SidedProxy.class);

    @Override
    public java.util.Map<String, String> modsToTell() {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        for (var mod : legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getActiveModList()) {
            if (mod.getModId() != null) out.put(mod.getModId(), mod.getVersion() == null ? "" : mod.getVersion());
        }
        return out;
    }

    @Override
    public java.util.Map<String, String> refusing(java.util.Map<String, String> mods, boolean ofServer) {
        var side = ofServer ? legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER : legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT;
        return legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLNetworkHandler.mcc$refusing(mods, side);
    }

    @Override
    public String version() {
        return "1.7.10";
    }

    @Override
    public List<LegacyModRecord> steps(List<LegacyModRecord> mods) {
        return legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.mcc$eventOrder(mods);
    }

    private static boolean coreModsConstructed;
    /** The construction event has yet to reach what listens on FML's bus for the base event. */
    private boolean constructionUnfinished;

    /**
     * The later phases tell the id tables a mod's version from its main class ({@code LegacyLifecycle.phase}), which the construction only finds. A 1.6.4 mod that
     * makes its biomes in its constructor was taken for a 1.7.10 one then: ids 23 to 39, free in 1.6.4, replaced vanilla biomes instead of adding new ones (#847).
     */
    static void knowVersion(LegacyModRecord mod, ClassLoader loader) {
        if (!mod.version.equals("1.6.4") && !mod.version.equals("1.5.2") && !mod.version.equals("1.4.7")) return;
        Class<?> main;
        try {
            main = Class.forName(mod.mainClassName, false, loader);
        } catch (ClassNotFoundException | LinkageError e) {
            return; // the construction reports it
        }
        if (LegacyMods.isPre13(mod)) legacyconnector.v1_6_4.net.minecraft.util.Ids.markSource("1.2.5", main.getClassLoader(), main);
        legacyconnector.v1_6_4.net.minecraft.util.Ids.register(mod.version, main.getClassLoader(), main);
    }

    @Override
    public void construct(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.CONSTRUCTING);
        injectBundledLanguages();
        // the untracked host types of entities no mod registered (client-only effect entities: Morph's acquisition, iChunUtil's trails)
        // exist from the start; they could not be registered once the registries are frozen, so a pack without a registering mod had none
        org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.registerFallbacks();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoreModPlugins.runAll(loader);
        // FML constructed the coremods' mod containers before the mods: a library's mod (Immibis Core) checks whether its container already set it up
        if (!coreModsConstructed) {
            coreModsConstructed = true;
            containersFirst(LegacyMods.all());
            coreModPhase("construct");
        }
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$loadApiPackages(loader);
        knowVersion(mod, loader);
        // FML's Scala adapter: an `object` mod is the singleton Foo$.MODULE$, and its handlers live on Foo$.
        Class<?> scalaModule = null;
        try {
            scalaModule = Class.forName(mod.mainClassName + "$", false, loader);
            scalaModule.getField("MODULE$");
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            scalaModule = null;
        }
        mod.mainClass = scalaModule != null ? scalaModule : Class.forName(mod.mainClassName, true, loader);
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodHooks.afterConstruct(loader);
        LegacyModContainer1710 container = mod.platformData instanceof LegacyModContainer1710 c ? c : new LegacyModContainer1710(mod);
        mod.platformData = container;
        LegacyModContainer1710.setActive(container);
        container.constructed();
        legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent violation;
        try {
            // @Mod(modLanguageAdapter): the adapter constructs the mod and sets its proxies (Kotlin objects), as FML's FMLModContainer did
            legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter adapter = languageAdapter(mod, loader);
            if (adapter != null) {
                mod.instance = adapter.getNewInstance(container, mod.mainClass, loader, factory(mod.mainClass));
            } else if (scalaModule != null) {
                mod.instance = scalaModule.getField("MODULE$").get(null);
            } else {
                mod.instance = create(mod.mainClass);
            }
            legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.registry().get(container).mcc$ownCheck(mod.mainClass);
            violation = checkFingerprint(mod, loader);
            injectInstanceAndMetadata(mod, container);
            injectProxies(mod, loader, adapter);
            if (adapter != null) adapter.setInternalProxies(container, FMLEnvironment.dist.isClient()
                    ? legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT : legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER, loader);
            // 1.6.4's @NetworkMod: the channels and handlers it declares are registered as FML did when the mod loaded
            if ("1.6.4".equals(mod.version) || "1.5.2".equals(mod.version) || "1.4.7".equals(mod.version)) org.kylebeep.legacyconnector.v1_6_4.bridge.NetworkModHook.apply(mod);
        } finally {
            LegacyModContainer1710.setActive(null);
        }
        // FML posts the violation before it sets the proxies, but from inside a subscriber of the mod's own bus (FMLModContainer.constructMod)
        dispatch(mod, new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent(), violation);
        // the mod list's Config button opens the mod's @Mod(guiFactory) screen
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.LegacyConfigScreens.register(mod);
    }

    /**
     * FML's check of the jar's signature, asked of the jar as the user installed it; the event FML posted, or null. It was posted to a mod that asks for no
     * fingerprint too, {@code asked} being null when it wrote none. {@code source} is null when that jar is not there any more: the translated one has no signature and says nothing about the author's.
     */
    static legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent fingerprintViolation(String modId, String asked, java.nio.file.Path source, String mainClass) {
        if (source == null) {
            LOG.warn("{}: its original jar is not where it was, so its signature is not checked", modId);
            return null;
        }
        java.util.List<String> found = new java.util.ArrayList<>();
        try {
            for (var certificate : org.kylebeep.legacyconnector.core.OriginalSignature.of(source, mainClass.replace('.', '/') + ".class")) {
                found.add(legacyconnector.v1_7_10.cpw.mods.fml.common.CertificateHelper.getFingerprint(certificate));
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("{}: the signature of {} could not be read: {}", modId, source.getFileName(), e.toString());
            return null;
        }
        boolean directory = java.nio.file.Files.isDirectory(source);
        if (asked != null && !asked.isEmpty()) {
            if (found.contains(asked)) return null;
            if (!directory) LOG.error("The mod {} is expecting signature {} for source {}, however there is no signature matching that description", modId, asked, source.getFileName());
        }
        return new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent(directory, source.toFile(), com.google.common.collect.ImmutableSet.copyOf(found),
                asked);
    }

    /** The event for a mod that listens to it and whose jar lacks the signature, or null. Only a mod that asks for a fingerprint or listens has its jar read. */
    private static legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent checkFingerprint(LegacyModRecord mod, ClassLoader loader) throws Exception {
        Mod annotation = mod.mainClass.getAnnotation(Mod.class);
        if (annotation == null) annotation = Class.forName(mod.mainClassName, false, loader).getAnnotation(Mod.class);
        if (annotation == null) return null;
        boolean listens = false;
        for (Method m : handlers(mod.mainClass)) {
            listens |= m.getParameterTypes()[0].isAssignableFrom(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent.class);
        }
        if (!listens && annotation.certificateFingerprint().isEmpty()) return null;
        var event = fingerprintViolation(mod.legacyId, org.kylebeep.legacyconnector.core.ModValues.fingerprint(org.kylebeep.legacyconnector.core.ModValues.of(mod), annotation.certificateFingerprint()), mod.installedFile(), mod.mainClassName);
        return listens ? event : null;
    }

    /** FML's discovery had made every mod's container before it constructed the first one: a coremod's container asks there which mod an annotated class is of. */
    static void containersFirst(Iterable<LegacyModRecord> mods) {
        for (LegacyModRecord m : mods) {
            if (m.platformData == null && "1.7.10".equals(LegacyMods.family(m.version))) m.platformData = new LegacyModContainer1710(m);
        }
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
                // FML wrote static finals too (AE2's INSTANCE): ReflectionCompat falls back to Unsafe where the JVM refuses.
                if (value != null && f.getType().isInstance(value)) org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, target, value);
            }
            if (meta != null) org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, target, container.getMetadata());
        }
    }

    @Override
    public void registryEvents() {
        injectObjectHolders();
        // between preInit and init, 1.7.10's startGame stitched the block and item atlases once (TextureStitchEvent.Pre/Post)
        try {
            org.kylebeep.legacyconnector.v1_7_10.Assets1710.firstStitch();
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
                    for (Field f : org.kylebeep.legacyconnector.core.HolderFields.ofClass(owner,
                            legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.ObjectHolder.class)) {
                        if (!f.getType().isPrimitive()) applyHolder(f, e.getValue() + ":" + f.getName(), e.getValue());
                    }
                }
                for (var a : fieldHolders) {
                    Class<?> owner = Class.forName(a.clazz().getClassName(), false, loader);
                    Field f = owner.getDeclaredField(a.memberName());
                    applyHolder(f, String.valueOf(a.annotationData().get("value")), classHolders.getOrDefault(owner.getName(), mod.legacyId));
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
            value = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.byName(full);
        }
        if (value == null || !type.isInstance(value)) return;
        f.setAccessible(true);
        org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, null, value);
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
            var ctor = Declared.constructor(Class.forName(annotation.modLanguageAdapter(), true, loader));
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
                var c = Declared.constructor(Class.forName(cls, true, loader));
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

    private static void dispatch(LegacyModRecord mod, FMLEvent event) throws Exception {
        dispatch(mod, event, null);
    }

    /**
     * Sends {@code event} to the mod. {@code meanwhile} is what FML posted on the mod's bus while that bus handed out {@code event}, or null: Guava keeps such
     * an event back until every subscriber had the first one. The mod's state follows when it had both.
     */
    private static void dispatch(LegacyModRecord mod, FMLEvent event, FMLEvent meanwhile) throws Exception {
        try {
            tell(mod, event);
            if (meanwhile != null) tell(mod, meanwhile);
            if (event instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLStateEvent state) {
                legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.mcc$modState(mod.legacyId, state.getModState());
            }
        } catch (Exception | LinkageError e) {
            if (event instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLStateEvent) {
                legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.mcc$modState(mod.legacyId, legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState.ERRORED);
            }
            throw e;
        } finally {
            LegacyModContainer1710.setActive(null);
        }
    }

    /** Invokes every {@code @Mod.EventHandler} method of the mod whose parameter accepts {@code event}, then what else listens on the mod's channel. */
    private static void tell(LegacyModRecord mod, FMLEvent event) throws Exception {
        LegacyModContainer1710.setActive((LegacyModContainer1710) mod.platformData);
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
        legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.mcc$postToChannel(mod.legacyId, event);
    }

    /** {@code @Mod.EventHandler}, or one of the per-event annotations Forge 1.6.4 mods use (@PreInit, @Init, @ServerStarting, ...). */
    private static boolean isLifecycleHandler(Method m) {
        return m.isAnnotationPresent(Mod.EventHandler.class) || m.isAnnotationPresent(Mod.PreInit.class) || m.isAnnotationPresent(Mod.Init.class)
                || m.isAnnotationPresent(Mod.PostInit.class) || m.isAnnotationPresent(Mod.ServerAboutToStart.class)
                || m.isAnnotationPresent(Mod.ServerStarting.class) || m.isAnnotationPresent(Mod.ServerStarted.class)
                || m.isAnnotationPresent(Mod.ServerStopping.class) || m.isAnnotationPresent(Mod.ServerStopped.class)
                || m.isAnnotationPresent(Mod.IMCCallback.class);
    }

    /**
     * The mod's own handlers ({@link org.kylebeep.legacyconnector.core.LifecycleHandlers}), not those of its superclasses. The layer's own base
     * classes are the exception: {@code BaseMod} runs ModLoader's phases through annotated methods no mod calls.
     */
    static List<Method> handlers(Class<?> cls) {
        List<Method> out = org.kylebeep.legacyconnector.core.LifecycleHandlers.of(cls, Platform1710::isLifecycleHandler);
        for (Class<?> c = cls.getSuperclass(); c != null; c = c.getSuperclass()) {
            if (!c.getName().startsWith("legacyconnector.")) continue;
            for (Method m : Declared.methods(c)) if (isLifecycleHandler(m) && m.getParameterCount() == 1) out.add(m);
        }
        return out;
    }

    /**
     * One of FML's server steps: the event goes to what listens on FML's bus, the coremods' containers and the mods, and the loader enters the state
     * afterwards ({@code Loader.serverStarting} and its like: distributeStateMessage, then transition).
     */
    public static void dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState state, java.util.function.Supplier<FMLEvent> event) {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainers(event.get());
        dispatchAll(mod -> event.get());
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(event.get(), true);
        // the stopped state is left at once
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(state == legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_STOPPED
                ? legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE : state);
    }

    /** Dispatches an event to every 1.7.10 mod. */
    public static void dispatchAll(Function<LegacyModRecord, FMLEvent> factory) {
        for (LegacyModRecord mod : legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.mcc$eventOrder(LegacyMods.ordered())) {
            if (!LegacyMods.family(mod.version).equals("1.7.10") || mod.instance == null || org.kylebeep.legacyconnector.core.LegacyLifecycle.hasFailed(mod)) continue;
            FMLEvent event;
            try {
                event = factory.apply(mod);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("{} failed handling a server lifecycle event", mod.legacyId, e);
                continue;
            }
            legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$withLand(mod.legacyId, event, () -> {
                try {
                    dispatch(mod, event);
                } catch (Exception | LinkageError e) {
                    // A mod that failed to link (a missing optional API such as ComputerCraft's turtle API) must not end the server.
                    LOG.error("{} failed handling a server lifecycle event", mod.legacyId, e);
                }
            });
        }
    }

    @Override
    public org.kylebeep.legacyconnector.core.original.OriginalLane originalWorld() {
        return new org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710();
    }

    @Override
    public java.util.List<? extends org.kylebeep.legacyconnector.core.numbers.SavedNumbers.Lane> savedNumbers() {
        java.util.List<org.kylebeep.legacyconnector.core.numbers.SavedNumbers.Lane> out = new java.util.ArrayList<>();
        out.add(new org.kylebeep.legacyconnector.v1_7_10.bridge.Numbers1710(event -> {
            legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainerBuses(event); // the containers are first in FML's mod list
            dispatchAll(mod -> event);
        }));
        // the older versions' mods have number tables of their own
        for (String version : legacyconnector.v1_6_4.net.minecraft.util.Ids.versions()) out.add(new org.kylebeep.legacyconnector.v1_7_10.bridge.NumbersIdEra(version));
        return out;
    }

    @Override
    public org.kylebeep.legacyconnector.core.MissingContent.Lane missingContent() {
        return new org.kylebeep.legacyconnector.v1_7_10.bridge.MissingContent1710(event -> dispatchAll(mod -> {
            event.applyModContainer((LegacyModContainer1710) mod.platformData);
            return event;
        }));
    }

    @Override
    public void beforePreInit() {
        if (FMLEnvironment.dist.isClient()) step("the mods' resource packs", legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler::mcc$addModPacks);
        // content holders of libraries a native successor replaces, read by add-ons in their preInit
        step("the replaced libraries", org.kylebeep.legacyconnector.compat.Compat1710::beforePreInit);
        step("the vanilla structures", org.kylebeep.legacyconnector.v1_7_10.bridge.MapGenStructures1710::provide);
        step("the version bridges", org.kylebeep.legacyconnector.v1_7_10.bridge.VersionBridges1710::beforePreInit); // declared bridges' old names (findItem/findBlock)
        step("Baubles' place at a death", () -> {
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios") && org.kylebeep.legacyconnector.core.LegacyMods.isBridged("Baubles", "1.7.10")) {
                org.kylebeep.legacyconnector.compat.curios.CuriosBaubles.beforeMods();
            }
        });
    }

    @Override
    public void coreModPhase(String phase) {
        // FML put the coremods' containers first in its mod list: a mod's init uses what a container's init did (Immibis Core hands out the ids
        // that the container of Immibis's Microblocks asks for). FML's own bus passed the event on to the mods, so what listens there comes after them.
        if (phase.equals("init") || phase.equals("initDone")) {
            if (phase.equals("init")) {
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.INITIALIZATION);
                legacyconnector.v1_7_10.baubles.common.BaublesConfig.mcc$read(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("Baubles.cfg").toFile());
            }
            legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToCoreModBuses(new FMLInitializationEvent(), phase.equals("initDone"));
            return;
        }
        // FML entered a state before it posted the state's event: who listens may ask the loader for it
        switch (phase) {
            case "construct" -> {
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainers(new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent());
                constructionUnfinished = true;
            }
            case "preInit" -> {
                // every mod is constructed: now what listens on FML's bus for the base event hears of it
                if (constructionUnfinished) {
                    constructionUnfinished = false;
                    legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent(), true);
                }
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.PREINITIALIZATION);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainers(new FMLPreInitializationEvent((LegacyModRecord) null));
            }
            case "preInitDone" -> legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(new FMLPreInitializationEvent((LegacyModRecord) null), true);
            case "postInit" -> {
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.POSTINITIALIZATION);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainers(new FMLPostInitializationEvent());
            }
            case "postInitDone" -> legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(new FMLPostInitializationEvent(), true);
            case "imc" -> {
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.POSTINITIALIZATION);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postImc();
            }
            case "imcDone" -> legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(new FMLInterModComms.IMCEvent(java.util.List.of()), true);
            case "loadComplete" -> {
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToContainers(new FMLLoadCompleteEvent());
            }
            case "loadCompleteDone" -> legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$postToMasterBus(new FMLLoadCompleteEvent(), true);
            default -> { }
        }
        // every mod's init is done: the blocks whose mods gave them an item but never registered them become real now (see registerImplicitDeclared)
        if (phase.equals("postInit")) BlockBridge.registerImplicitDeclared();
    }

    @Override
    public void preInit(LegacyModRecord mod) throws Exception {
        org.kylebeep.legacyconnector.compat.mods.OfflineServiceDefaults.beforePreInit(mod.modernId, java.nio.file.Path.of(System.getProperty("user.dir")));
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.PREINITIALIZATION);
        org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.setDeferDiscovery(true);
        try {
            dispatch(mod, new FMLPreInitializationEvent(mod));
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.setDeferDiscovery(false);
            org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.flush(); // potions the phase left unnamed register by number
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
            org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.markInitDone(mod.modernId);
            org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.retryFailedDiscovery(mod.modernId);
            org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.flush();
        }
    }

    @Override
    public void interMod(LegacyModRecord mod) throws Exception {
        // FML 7.10 went over to this state before it posted the messages (Loader.initializeMods)
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.POSTINITIALIZATION);
        // IMC is delivered after every mod's init and before any postInit, like FML 7.10.
        // bridges that talk to a mod through its own IMC API queue their messages now, when every mod's init has registered its content
        org.kylebeep.legacyconnector.v1_7_10.bridge.ImcHooks.beforeDelivery(mod.legacyId);
        org.kylebeep.legacyconnector.core.crossversion.CrossImc.imcStarting("1.7.10", mod.legacyId);
        var messages = FMLInterModComms.mcc$drain(mod.legacyId);
        // FML 7.10 posted the IMCEvent to every mod, messages or not (Loader.initializeMods: distributeStateMessage(IMCEvent.class)); mods set
        // themselves up in their IMC handler (an API that other mods' messages register into)
        dispatch(mod, new FMLInterModComms.IMCEvent(messages));
        org.kylebeep.legacyconnector.core.crossversion.CrossImc.imcDone("1.7.10", mod.legacyId);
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
            org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.flush();
        }
    }

    private static void step(String what, org.kylebeep.legacyconnector.core.LoadSteps.Step step) {
        org.kylebeep.legacyconnector.core.LoadSteps.step("1.7.10", what, step);
    }

    /** Each step on its own: an error one mod causes in one of them must not cost the other mods the steps after it. */
    @Override
    public void afterPostInit() {
        step("the potions registered by number", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.flush());
        step("the replaced blocks and items", () -> {
            org.kylebeep.legacyconnector.v1_6_4.bridge.BlockSwaps164.flush(); // numeric-id versions' block replacements, before unregistered blocks register
            org.kylebeep.legacyconnector.v1_6_4.bridge.ItemSwaps164.flush(); // and their item replacements (after the blocks: an ItemBlock follows its block)
        });
        step("the blocks no mod registered", () -> BlockBridge.registerImplicit());
        step("the deepslate ores", () -> {
            BlockBridge.flushPendingOreTwins();
            BlockBridge.registerNamedTwins(); // the generators have said what their ores replace
        });
        step("the items no mod registered", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.registerImplicit());
        step("the object holders", () -> injectObjectHolders());
        step("the brewing and crafting lists", () -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.Brewing1710.ensureListener();
            legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance().mcc$syncSwappedList();
        });
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        List<LegacyBlockAdapter> adapters = new ArrayList<>();
        for (var b : BlockBridge.modBlocks()) if (b.mcc$modern instanceof LegacyBlockAdapter a) adapters.add(a);
        step("the subtypes of the items", () -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.markAllInitDone();
            org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.retryFailedDiscovery();
        });
        // every subtype item exists now: the subtypes' blocks, which the host block entity type below must accept
        step("the subtype blocks", () -> adapters.addAll(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockFlattening1710.register()));
        step("the fluids", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.register());
        step("the list of names", () -> org.kylebeep.legacyconnector.core.registry.LegacyRegistrar.dumpLegacyKeys());
        step("the block entity type", () -> TileEntityBridge.registerType(adapters));
        step("air with metadata", () -> org.kylebeep.legacyconnector.v1_7_10.adapter.AirWithMetadata.register());
        step("the coremods' mob hooks", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs.afterPostInit()); // coremod hooks that add eggs or change effect amounts
        step("the mobs registered by name only", () -> org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.registerMapped());
        step("the spawn eggs", () -> org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.registerMissingEggs());
        step("the statistics per block and item", () -> legacyconnector.v1_7_10.net.minecraft.stats.StatList.mcc$fill());
        step("the creative tabs", () -> CreativeTabBridge.registerTabs());
        step("the Baubles items", () -> {
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) {
                org.kylebeep.legacyconnector.compat.curios.CuriosBaubles.registerItems();
                // not with the bridge switched off: the real Baubles has the same channel and numbers
                if (org.kylebeep.legacyconnector.core.LegacyMods.isBridged("Baubles", "1.7.10")) {
                    legacyconnector.v1_7_10.baubles.common.network.PacketHandler.init();
                    if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.compat.curios.BaublesClient.register();
                }
            }
        });
        step("the Waila registrations", () -> org.kylebeep.legacyconnector.compat.waila.WailaBridge.processRegistrations());
        step("the vanilla biomes", () -> {
            // Mods (Biomes O' Plenty) replace the vanilla biome statics by reflection and can leave them null: put the vanilla ones back,
            // and initialise the class on this thread so no generation worker is the first to touch it.
            legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.mcc$restoreVanillaStatics();
        });
        step("the biome placement", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomeLayers.register());
        step("the biome map", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomeClimate.readAhead());
        step("the world types", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyWorldPresets.registerNames());
        org.kylebeep.legacyconnector.core.DevConsoles.registerServerScript();
        org.kylebeep.legacyconnector.v1_7_10.entity.EntitySelfTest.register();
        org.kylebeep.legacyconnector.v1_7_10.entity.BlockSelfTest.register();
        org.kylebeep.legacyconnector.v1_7_10.entity.OracleSelfTest.register();
        org.kylebeep.legacyconnector.v1_7_10.entity.DimensionSelfTest.register();
        org.kylebeep.legacyconnector.v1_7_10.entity.WorldGenSelfTest.register();
        // after the dimension self test: its chunks count in the modern terrain self test (the verdicts are logged either way)
        org.kylebeep.legacyconnector.v1_7_10.dimension.ModernTerrain1710.register();
        org.kylebeep.legacyconnector.v1_7_10.entity.VillageSelfTest.register();
        step("the saving of mobs", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.registerSaving());
        org.kylebeep.legacyconnector.v1_7_10.bridge.DevCommands1710.register();
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyContentSummary.register();
        org.kylebeep.legacyconnector.core.RecipeSyncGuard.register();
        org.kylebeep.legacyconnector.core.JoinPayloadSizeTest.register();
        org.kylebeep.legacyconnector.core.ArrivalUnstick.register();
        org.kylebeep.legacyconnector.core.FarChunks.install();
        org.kylebeep.legacyconnector.v1_7_10.bridge.SneakUse1710.register();
        org.kylebeep.legacyconnector.compat.backport.BackportBoxes.register();
        org.kylebeep.legacyconnector.compat.backport.BackportBarrels.register();
        step("the messages between mods", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.ImcHooks.runAfterLoad());
        LOG.info("1.7.10: {} block(s), {} item(s), {} recipe(s) translated", adapters.size(),
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.modItems().size(), org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.count());
    }

    @Override
    public void loaded() {
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomeClimate.readAhead();
        legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.mcc$takeHeldOdds();
        // their field is filled lazily, and a mod may read it by reflection
        for (var stem : new legacyconnector.v1_7_10.net.minecraft.block.Block[] {legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin_stem,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.melon_stem}) {
            if (stem instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockStem s) s.mcc$fruit();
        }
    }

    @Override
    public void loadComplete(LegacyModRecord mod) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        dispatch(mod, new FMLLoadCompleteEvent());
        legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
    }
}
