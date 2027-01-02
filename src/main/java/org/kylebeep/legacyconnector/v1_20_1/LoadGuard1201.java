package org.kylebeep.legacyconnector.v1_20_1;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.Quarantine;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Containment of load-phase failures of one translated 1.20.1 mod. A listener a mod put on its mod bus (setup, registration, config, IMC and load complete
 * events) that throws while the game is still loading would make FML stop the whole start with a loading error. The guard catches it, attributes it to the
 * mod that registered the listener, records the event and exception ({@link LegacyProblems} {@code load_failure}, the log, for a link failure the quarantine list so the
 * next launch leaves the mod out) and lets the other mods continue.
 *
 * <p>Limits: only listeners that go through {@code ForgeApi1201.addListenerSafe}, {@code busRegister}'s per-method path and {@code subscribeStatics} are guarded.
 * The mod constructor is guarded twice ({@link #containConstruction}): FML constructs a loader-generated entry class that builds the main class inside a
 * handler (a main class that cannot be linked, a failure in the arguments of its {@code super(...)} call), and the body of the constructor has a handler of
 * its own. The mod's {@code @EventBusSubscriber} classes are registered by {@link AutoSubscribers1201} and contained per class ({@link #containSubscriber});
 * exceptions outside a mod-bus event stay with FML.
 */
public final class LoadGuard1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/LoadGuard");
    private static final Map<String, String> FAILED = new ConcurrentHashMap<>();
    /** Mods whose loading failed on a missing API (package-private for tests). */
    static final java.util.Set<String> LEFT_OUT = ConcurrentHashMap.newKeySet();
    private static volatile boolean loadingDone;

    private LoadGuard1201() {}

    /** The mod being constructed, or null when no (or a native) mod is active. */
    public static String activeMod() {
        try {
            ModContainer c = ModLoadingContext.get().getActiveContainer();
            return c == null ? null : c.getModId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void loadingDone() {
        loadingDone = true;
    }

    public static int failedCount() {
        return FAILED.size();
    }

    public static Map<String, String> failed() {
        return Map.copyOf(FAILED);
    }

    /** The failed mods that cannot run here (a link failure; left out on the next launch when {@code quarantine.enabled} is on), with their reasons; the rest of {@link #failed()} keep loading. */
    public static Map<String, String> leftOut() {
        Map<String, String> out = new java.util.TreeMap<>();
        for (var e : FAILED.entrySet()) if (LEFT_OUT.contains(e.getKey())) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** The end of a message about a mod that cannot run here: it is left out next time only when the quarantine list is on (off by default). */
    static String nextLaunch(boolean quarantine) {
        return quarantine ? " and is left out on the next launch (quarantine.enabled is on)" : "";
    }

    /** The failed mods whose failure was contained and that keep loading (not a missing API), with their reasons. */
    public static Map<String, String> kept() {
        Map<String, String> out = new java.util.TreeMap<>();
        for (var e : FAILED.entrySet()) if (!LEFT_OUT.contains(e.getKey())) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Wraps a listener registered by {@code modId}; the original when the mod is not a translated one. */
    public static <T extends Event> Consumer<T> guard(String modId, Consumer<T> listener) {
        if (modId == null || !Forge1201Runtime.modIds().contains(modId)) return listener;
        // translated handlers see blocks registered before mob effects, as on Forge 1.20.1; outside the containment, so a held event that throws
        // later is still put on this mod
        return RegisterOrder1201.ordered(legacyListener(modId, listener, enabled()));
    }

    /**
     * Game-bus events a world load posts to set up its data: a handler that throws there fails the world load for every mod (ATM7: LootTableLoadEvent
     * handlers of several mods, a RegisterCommandsEvent handler). A translated mod's failure in one of these is contained and put on the mod.
     */
    static final java.util.Set<String> CONTAINED_GAME_EVENTS = java.util.Set.of(
            "net.neoforged.neoforge.event.level.LevelEvent$Load",
            "net.neoforged.neoforge.event.level.LevelEvent$Unload",
            "net.neoforged.neoforge.event.LootTableLoadEvent",
            "net.neoforged.neoforge.event.RegisterCommandsEvent",
            "net.neoforged.neoforge.event.AddReloadListenerEvent",
            "net.neoforged.neoforge.event.TagsUpdatedEvent",
            "net.neoforged.neoforge.event.server.ServerAboutToStartEvent",
            "net.neoforged.neoforge.event.server.ServerStartingEvent",
            // notification events posted from a packet handler that many listeners wait for (JEI starts on RecipesUpdatedEvent): NeoForge stops a
            // dispatch at the first listener that throws, so one legacy listener failing on something the translation could not supply kept every
            // later listener, JEI's included, from seeing the event (JEI never started; mods keeping the client recipe manager from it had none)
            "net.neoforged.neoforge.client.event.RecipesUpdatedEvent",
            "net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent$LoggingIn",
            "net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent$LoggingOut",
            "net.neoforged.neoforge.event.OnDatapackSyncEvent",
            // Forge 1.20.1's ForgeGui ran each overlay (its Pre event, render, Post event) in a try/catch ("Error rendering overlay"): a handler that
            // threw skipped that overlay for the frame and the game went on. NeoForge's GuiLayerManager lets it crash the client (a HUD handler
            // reading a capability before the server's join sync arrived crashed every join).
            "net.neoforged.neoforge.client.event.RenderGuiLayerEvent",
            // ScreenEvent (Opening, Init, Render, Closing...) fires on every screen transition — including Minecraft.onGameLoadFinished opening
            // TitleScreen at the end of resource reload. A legacy mod throwing there (e.g. a broken main-menu mixin accessor) aborted the initial
            // reload and triggered a fallback reload without resource packs, or crashed every time a screen opened.
            "net.neoforged.neoforge.client.event.ScreenEvent",
            // ViewportEvent (ComputeCameraAngles, ComputeFov, ComputeFogColor, RenderFog) fires on every rendered frame; a failing legacy handler
            // should be logged once and skipped rather than crashing the client on every frame.
            "net.neoforged.neoforge.client.event.ViewportEvent");

    /**
     * Wraps a game-bus listener of a translated mod's {@code @EventBusSubscriber} ({@link AutoSubscribers1201}); the original for any other mod. A failure
     * while the game loads, or in one of {@link #CONTAINED_GAME_EVENTS}, is contained: logged once per mod and event and counted on the mod in the problems
     * report (no quarantine: the game had started). Any other failure is put on the mod the same way and thrown again, as the bus would have.
     */
    public static <T extends Event> Consumer<T> guardGame(String modId, Consumer<T> listener) {
        if (modId == null || !Forge1201Runtime.modIds().contains(modId)) return listener;
        return gameListener(modId, listener, enabled(), () -> loadingDone);
    }

    /**
     * NeoForge 1.21.1 fires {@code ViewportEvent.ComputeCameraAngles} from inside {@code Camera.setup}, whereas Forge 1.16.5–1.20.1 fired it from
     * {@code GameRenderer.renderLevel} after {@code Camera.setup}. A translated listener that constructs a helper {@code Camera} and calls
     * {@code setup()} would otherwise recurse infinitely into itself and overflow the stack.
     */
    private static final ThreadLocal<Boolean> IN_COMPUTE_CAMERA_ANGLES = ThreadLocal.withInitial(() -> Boolean.FALSE);

    static <T extends Event> Consumer<T> gameListener(String modId, Consumer<T> listener, boolean contain, java.util.function.BooleanSupplier loaded) {
        java.util.concurrent.atomic.AtomicBoolean dropped = new java.util.concurrent.atomic.AtomicBoolean();
        return whenTheCameraStands(Forge1201Runtime.sourceVersion(modId), event -> {
            if (dropped.get()) return;
            boolean cameraAngles = event.getClass().getName().equals("net.neoforged.neoforge.client.event.ViewportEvent$ComputeCameraAngles");
            if (cameraAngles) {
                if (IN_COMPUTE_CAMERA_ANGLES.get()) return;
                IN_COMPUTE_CAMERA_ANGLES.set(Boolean.TRUE);
            }
            // a thread Forge never fired game events on (the creative search tree's tooltip workers): main-thread state answers it with copies
            boolean offThread = LegacyThreads.enter();
            // a render event's pose stack: what the listener leaves pushed is popped after it (client only; the class touches client rendering)
            Object[] pose = enterPose(event);
            try {
                listener.accept(event);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                if (contain && dropsHandler(modId, event, t, dropped)) return;
                boolean contained = contain && (!loaded.getAsBoolean() || containedGameEvent(event.getClass()) || containedInGame(modId, t));
                failGame(modId, event.getClass().getSimpleName(), t, contained);
                if (!contained) sneaky(t);
                skipAsForgeDid(event);
            } finally {
                if (offThread) LegacyThreads.exit();
                if (cameraAngles) IN_COMPUTE_CAMERA_ANGLES.set(Boolean.FALSE);
                if (pose != null) org.kylebeep.legacyconnector.core.client.EventPoseGuard.after(pose, modId, event);
            }
        });
    }

    /** The camera's angles are asked for after the camera is set up, as Forge did from 1.14.4 on ({@link org.kylebeep.legacyconnector.core.client.OldCameraAngles}). */
    static <T extends Event> Consumer<T> whenTheCameraStands(String sourceVersion, Consumer<T> listener) {
        boolean atOnce = "1.13.2".equals(sourceVersion); // its event came with the entity's own angles and turned the view round the player, as NeoForge's
        return event -> {
            if (atOnce && client && event instanceof net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles angles) {
                org.kylebeep.legacyconnector.core.client.OldCameraAngles.atOnce(angles, () -> listener.accept(event));
                return;
            }
            if (!atOnce && client && event instanceof net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles angles
                    && org.kylebeep.legacyconnector.core.client.OldCameraAngles.later(angles, later -> listener.accept(cast(later)))) return;
            listener.accept(event);
        };
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> T cast(Event event) {
        return (T) event;
    }

    /** Whether this is a client, which alone has render events (replaced in unit tests, which are neither side). */
    static boolean client = clientDist();

    /**
     * What a listener of a render event needs around it ({@link org.kylebeep.legacyconnector.core.client.EventPoseGuard}), however it was registered:
     * {@link #gameListener} for annotated handlers, {@link #legacyListener} for {@code addListener}. Null for any other event, on a server, and for the mod
     * bus, whose events come while the game starts and must not load its render classes. The caller gives it back to {@code EventPoseGuard.after}.
     */
    private static Object[] enterPose(Event event) {
        return client && !(event instanceof IModBusEvent) ? org.kylebeep.legacyconnector.core.client.EventPoseGuard.before(event) : null;
    }

    private static boolean clientDist() {
        try {
            return net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * A contained failure in an overlay's Pre event: Forge's catch around the overlay skipped its rendering and the later Pre listeners for that frame;
     * cancelling does the same here (listeners that do not receive cancelled events are skipped, the layer is not drawn).
     */
    static void skipAsForgeDid(Event event) {
        if (event instanceof net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre pre) pre.setCanceled(true);
    }

    /**
     * A handler that lost a race on its own shared state: the client and the integrated server tick players at once, and a mod's static cache in a
     * plain HashMap, filled on first use from both threads, throws ConcurrentModificationException in the thread that saw the other one's write
     * (Forge 1.18.2 had the same race). The failing read or computeIfAbsent left the map unchanged, and the next tick asks again, so the call is
     * skipped instead of crashing the game.
     */
    static boolean sharedStateRace(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause() == c ? null : c.getCause()) if (c instanceof java.util.ConcurrentModificationException) return true;
        return false;
    }

    /**
     * Whether a game-bus failure of this kind is contained after loading too, whatever the event and however the handler was registered (an annotated
     * method or {@code addListener}). A missing API (soft link, missing class or member) fails every time and is the layer's gap, not a state the game
     * could be left corrupt by: a handler of an unrelated screen or tick must not end the game (logged once per mod and event). The same for a mod
     * already left out for a missing API: what fails later ("Could not initialize class") follows from that gap.
     */
    static boolean containedInGame(String modId, Throwable t) {
        return LEFT_OUT.contains(modId) || org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t) || sharedStateRace(t)
                || onlyOnClient(t);
    }

    /**
     * A handler of both sides that uses a client class (the keys of the player, #724): on a dedicated server it can never get past that line, and rethrown
     * from an entity's tick it stops the server as often as the player does it again.
     */
    static boolean onlyOnClient(Throwable t) {
        return refusedClass(t) != null;
    }

    private static String refusedClass(Throwable t) {
        for (int i = 0; t != null && i < 16; i++, t = t.getCause()) {
            String name = clientClassOnServer(t);
            if (name != null) return name;
        }
        return null;
    }

    /** What the log says about a failure in a game event. */
    static String gameReason(Throwable t) {
        if (onlyOnClient(t)) return "it uses a class of the client, which a dedicated server does not have; the mod does not check the side";
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t)) return "it uses something 1.21.1 lacks";
        return sharedStateRace(t) ? "a race between threads on the mod's own state" : "not a missing API";
    }

    static boolean containedGameEvent(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) if (CONTAINED_GAME_EVENTS.contains(c.getName())) return true;
        return false;
    }

    /**
     * A game-bus handler that uses a class whose static initializer threw ({@link org.kylebeep.legacyconnector.core.event.DeadClass}) is not called again:
     * it would throw for every mob on every tick. Said once, with
     * the first cause. False for any other failure, which is treated as before.
     */
    private static boolean dropsHandler(String modId, Event event, Throwable t, java.util.concurrent.atomic.AtomicBoolean dropped) {
        String dead = org.kylebeep.legacyconnector.core.event.DeadClass.of(t);
        if (dead == null) return false;
        if (!dropped.getAndSet(true)) {
            String name = event.getClass().getSimpleName(), reason = org.kylebeep.legacyconnector.core.event.DeadClass.reason(t);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, modId, name + " handler removed", "class " + dead + " cannot be initialized: " + reason);
            LOG.error("Legacy {} mod {}: its {} handler {} is not called any more, because the class {} cannot be initialized (first cause: {}). That part of the "
                    + "mod does nothing; look for an earlier error of this mod in the log", Forge1201Runtime.sourceVersion(modId), modId, name,
                    org.kylebeep.legacyconnector.core.event.DeadClass.handler(t), dead, reason, t);
        }
        skipAsForgeDid(event);
        return true;
    }

    private static final java.util.Set<String> GAME_REPORTED = ConcurrentHashMap.newKeySet();

    static void failGame(String modId, String eventName, Throwable t, boolean contained) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        boolean link = org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t);
        LegacyProblems.record(link ? LegacyProblems.Kind.LOAD_FAILURE : LegacyProblems.Kind.RUNTIME_ERROR, modId, eventName, root.toString());
        if (!GAME_REPORTED.add(modId + "|" + eventName)) return;
        String refused = contained ? refusedClass(t) : null;
        if (refused != null) org.kylebeep.legacyconnector.core.LegacyLogFilter.explained(refused);
        String version = Forge1201Runtime.sourceVersion(modId);
        if (contained) LOG.error("Legacy {} mod {} threw in its {} handler ({}); the failure is contained, so this mod's part of it is missing. If it repeats, "
                + "report it with latest.log", version, modId, eventName, gameReason(t), t);
        else LOG.error("Legacy {} mod {} threw in its {} handler ({}); the event continues to fail as it would have", version, modId, eventName, gameReason(t), t);
    }

    /** The parallel setup event a legacy handler is running in on this thread (Forge 36's {@code DeferredWorkQueue.runLater} queues onto it). */
    private static final ThreadLocal<net.neoforged.fml.event.lifecycle.ParallelDispatchEvent> PARALLEL = new ThreadLocal<>();

    /** The parallel setup event a legacy handler is running in on this thread, or null. */
    public static net.neoforged.fml.event.lifecycle.ParallelDispatchEvent currentParallelEvent() {
        return PARALLEL.get();
    }

    /**
     * Mod-bus events whose handlers only add to a collection (pack finders, registrations of renderers, colors, layers, attributes, capabilities...). A
     * handler that throws there loses only its own mod's additions, so after loading too (AddPackFindersEvent is posted again on every world creation) a
     * translated mod's failure is put on the mod (runtime error, with the event name) and the event goes on. Every other mod-bus event still rethrows
     * after loading: a half-done handler there can leave shared state inconsistent. Nested event types are listed by their binary name.
     */
    static final java.util.Set<String> ADDITIVE_MOD_EVENTS = java.util.Set.of(
            "net.neoforged.neoforge.event.AddPackFindersEvent",
            "net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent",
            "net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent",
            "net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent",
            "net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent",
            "net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent",
            "net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent",
            "net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent",
            "net.neoforged.neoforge.client.event.RegisterColorHandlersEvent",
            "net.neoforged.neoforge.client.event.RegisterEntitySpectatorShadersEvent",
            "net.neoforged.neoforge.client.event.RegisterGuiLayersEvent",
            "net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent",
            "net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent",
            "net.neoforged.neoforge.client.event.RegisterMenuScreensEvent",
            "net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent",
            "net.neoforged.neoforge.client.event.RegisterShadersEvent",
            "net.neoforged.neoforge.client.event.EntityRenderersEvent",
            "net.neoforged.neoforge.client.event.ModelEvent$RegisterAdditional",
            // --- ATM8 client gaps: BakingCompleted comes after the models are final (NeoForge posts it for reading them; a legacy handler builds its own
            // wrappers there). A half-done one misses only its own models; rethrown, it failed the whole client resource reload and the rerun of mod
            // setup broke every mod (pack client runs 20-23). ModifyBakingResult stays rethrown: its handlers edit the shared result.
            "net.neoforged.neoforge.client.event.ModelEvent$BakingCompleted");

    static boolean additiveModEvent(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) if (ADDITIVE_MOD_EVENTS.contains(c.getName())) return true;
        return false;
    }

    private static final String KEYS_EVENT = "net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent";
    private static final String BAKE_EVENT = "net.neoforged.neoforge.client.event.ModelEvent$ModifyBakingResult";

    static <T extends Event> Consumer<T> legacyListener(String modId, Consumer<T> listener, boolean containLoadFailures) {
        return legacyListener(modId, listener, containLoadFailures, () -> loadingDone, LoadGuard1201::additiveModEvent);
    }

    static <T extends Event> Consumer<T> legacyListener(String modId, Consumer<T> listener, boolean containLoadFailures, java.util.function.BooleanSupplier loaded,
            java.util.function.Predicate<Class<?>> additive) {
        java.util.Set<Class<?>> ranOnce = ConcurrentHashMap.newKeySet();
        java.util.Set<Class<?>> failedLoading = ConcurrentHashMap.newKeySet();
        java.util.concurrent.atomic.AtomicBoolean dropped = new java.util.concurrent.atomic.AtomicBoolean();
        return whenTheCameraStands(Forge1201Runtime.sourceVersion(modId), event -> {
            if (dropped.get()) return;
            if (oneShot(event.getClass()) && !ranOnce.add(event.getClass())) {
                // a failed first resource reload is rolled back and the reload runs again: NeoForge then posts the setup events a second time, and
                // handlers written for one call (registries, message kinds, config files) failed with "already registered" errors
                if (CONTAINED.add("again:" + modId + ":" + event.getClass().getName()))
                    LOG.warn("{} posted a second time (a resource reload was rolled back); the handler of legacy mod {} already ran and is not run again",
                            event.getClass().getSimpleName(), modId);
                return;
            }
            // Forge 1.20.1 never emitted equipment changes for the new BODY slot.
            if (event instanceof LivingEquipmentChangeEvent change && !legacyEquipmentSlot(change.getSlot())) return;
            if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent set
                    && org.kylebeep.legacyconnector.core.event.SpawnSet.changesNothing(set)) return;
            if (event instanceof net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent spawn
                    && !specialSpawnPosted(Forge1201Runtime.sourceVersion(modId), spawn.getSpawnType())) return;
            Object[] pose = enterPose(event);
            try {
                if (event instanceof net.neoforged.neoforge.event.LootTableLoadEvent loot) {
                    // which mod's handler leaves a null pool entry (dropped later by LootNullEntries1201, the loss goes to this mod)
                    int before = org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201.nullCount(loot.getTable());
                    listener.accept(event);
                    if (org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201.nullCount(loot.getTable()) > before) {
                        org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201.noteAdder(loot.getName(), modId);
                    }
                } else if (event.getClass().getName().equals(KEYS_EVENT)) {
                    // its keys give way to a native mod's of the same name in options.txt
                    org.kylebeep.legacyconnector.core.input.OptionKeyNames.registering(() -> listener.accept(event));
                } else if (event.getClass().getName().equals(BAKE_EVENT)) {
                    // the bake's own sprites while a legacy handler runs (atlases are installed after the bake; see BakeTextures)
                    org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.during(event, () -> listener.accept(event));
                } else if (event instanceof net.neoforged.fml.event.lifecycle.ParallelDispatchEvent parallel) {
                    net.neoforged.fml.event.lifecycle.ParallelDispatchEvent outer = PARALLEL.get();
                    PARALLEL.set(parallel);
                    try {
                        listener.accept(event);
                    } finally {
                        if (outer == null) PARALLEL.remove();
                        else PARALLEL.set(outer);
                    }
                } else {
                    listener.accept(event);
                }
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                if (event instanceof net.neoforged.neoforge.event.LootTableLoadEvent loot && org.kylebeep.legacyconnector.v1_15_2.migrate.LootAfterStart1152
                        .later(modId, Forge1201Runtime.sourceVersion(modId), loot, t, () -> listener.accept(event))) return;
                if (containLoadFailures && !(event instanceof IModBusEvent) && dropsHandler(modId, event, t, dropped)) return;
                if (event instanceof ContainedLegacyEvent) {
                    containedOnce(modId, event.getClass().getSimpleName(), t);
                    return;
                }
                if (!(event instanceof IModBusEvent) && (containedGameEvent(event.getClass()) || containLoadFailures && loaded.getAsBoolean() && containedInGame(modId, t))) {
                    failGame(modId, event.getClass().getSimpleName(), t, true);
                    skipAsForgeDid(event);
                    return;
                }
                if (!containLoadFailures || !(event instanceof IModBusEvent)) sneaky(t);
                else if (!loaded.getAsBoolean()) {
                    failedLoading.add(event.getClass());
                    fail(modId, event.getClass().getSimpleName(), t);
                }
                // a handler contained while the game loaded (the model bake) is contained on the next reload too: rethrown there, F3+T failed and put
                // the player out of the world for a failure the game had started with
                else if (additive.test(event.getClass()) || failedLoading.contains(event.getClass())) failGame(modId, event.getClass().getSimpleName(), t, true);
                else sneaky(t);
            } finally {
                if (pose != null) org.kylebeep.legacyconnector.core.client.EventPoseGuard.after(pose, modId, event);
            }
        });
    }

    private static final java.util.Set<String> CONTAINED = ConcurrentHashMap.newKeySet();

    /** The mod lifecycle events Forge posted once per game start; a legacy handler of one of them runs once (see {@link #legacyListener}). */
    private static final java.util.Set<String> ONE_SHOT = java.util.Set.of(
            "net.neoforged.fml.event.lifecycle.FMLConstructModEvent",
            "net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent",
            "net.neoforged.fml.event.lifecycle.FMLClientSetupEvent",
            "net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent",
            "net.neoforged.fml.event.lifecycle.InterModEnqueueEvent",
            "net.neoforged.fml.event.lifecycle.InterModProcessEvent",
            "net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent");

    static boolean oneShot(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) if (ONE_SHOT.contains(c.getName())) return true;
        return false;
    }

    /** A legacy listener of a {@link ContainedLegacyEvent} threw: the stack once per mod and event, the rest of the listeners still run. */
    private static void containedOnce(String modId, String eventName, Throwable t) {
        if (CONTAINED.add(modId + " " + eventName)) {
            LOG.warn("Legacy mod {} threw in its {} listener; the failure is contained (logged once), the other listeners and the server go on", modId, eventName, t);
        }
    }

    /**
     * Whether a mod made for {@code source} saw the finalize event of a mob spawned this way. Up to 1.19.2 the event was Forge's
     * {@code LivingSpawnEvent.SpecialSpawn} (the layer renames it to NeoForge's {@code FinalizeSpawnEvent}), which Forge posted from spawners and
     * natural spawning, never for the mobs a structure template places while chunks generate: Forge 1.19.3 began posting the finalize event there.
     * A 1.18.2 handler reading the mob's own level there (Sophisticated Backpacks asks it for the local difficulty) loads a chunk synchronously from a
     * world generation thread, which waits for the very chunk being generated: the world never finished loading.
     */
    static boolean specialSpawnPosted(String source, net.minecraft.world.entity.MobSpawnType type) {
        if (type != net.minecraft.world.entity.MobSpawnType.STRUCTURE) return true;
        return !(source.startsWith("1.16") || source.startsWith("1.17") || source.startsWith("1.18")
                || source.equals("1.19") || source.equals("1.19.1") || source.equals("1.19.2"));
    }

    private static boolean legacyEquipmentSlot(EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND, OFFHAND, FEET, LEGS, CHEST, HEAD -> true;
            default -> false;
        };
    }

    /**
     * Called by the catch block the loader wraps around a mod's mod-bus handler: swallows the exception when it belongs to a translated mod that is
     * still loading, rethrows it otherwise.
     */
    public static void contain(Object event, Throwable t) {
        String mod = activeMod();
        if (loadingDone && !(t instanceof VirtualMachineError) && enabled() && mod != null && Forge1201Runtime.modIds().contains(mod)
                && event instanceof IModBusEvent && additiveModEvent(event.getClass())) {
            failGame(mod, event.getClass().getSimpleName(), t, true);
            return;
        }
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, event == null ? "?" : event.getClass().getSimpleName(), t);
    }

    /**
     * A translated mod's {@code @Mod} constructor threw (the loader wraps its body, after the {@code super(...)} call): put on that mod, so FML does not
     * stop the start and refuse every later event to every mod. A native mod, a failure after loading or with containment off is thrown again.
     */
    public static void containConstruction(String mod, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, "construction", t);
    }

    /**
     * NeoForge's {@code ModLoader.postEventWrapContainerInModOrder} for the registry events: each mod in order, as the active container. A handler of a
     * translated mod that throws there (its {@code DeferredRegister}, a scanned subscriber: the handlers the other guards do not reach) would stop the
     * event for every mod after it, and the game then rolls every registry back to vanilla. While the game loads, such a failure is put on its mod (log,
     * problems, quarantine) and the next mod still gets the event; a failure of any other mod stops the start as before.
     * <p>Like NeoForge (and Forge 1.20.1), the event goes out one priority phase at a time across all mods: every mod's HIGHEST listeners, then every
     * mod's HIGH listeners, and so on. A LOWEST listener of one mod (Registrate's {@code onRegisterLate}) must see the NORMAL registrations of every
     * other mod; posting each mod's whole bus in turn broke that (native mods found other mods' blocks unbound when their items registered). A mod that
     * failed in one phase gets no later phase of the same event.
     */
    public static void postInModOrder(Event event) {
        if (!(event instanceof IModBusEvent)) return;
        ModLoadingContext context = ModLoadingContext.get();
        java.util.Set<String> failed = new java.util.HashSet<>();
        postAtEachPriority(phase -> net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
            if (failed.contains(container.getModId())) return;
            context.setActiveContainer(container);
            try {
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter("before registry callback " + container.getModId());
                container.acceptEvent(phase, (Event & IModBusEvent) event);
            } catch (RuntimeException | LinkageError t) {
                String mod = container.getModId();
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod + " (" + event.getClass().getSimpleName() + ")");
                if (loadingDone || !enabled() || !Forge1201Runtime.modIds().contains(mod)) throw t;
                failed.add(mod);
                fail(mod, event.getClass().getSimpleName(), t);
            } finally {
                context.setActiveContainer(null);
                // one thread runs every mod's handlers: a mod that broke log4j's state would make every later mod's log calls throw
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter(container.getModId() + " (" + event.getClass().getSimpleName() + ")");
            }
        }));
    }

    static void postAtEachPriority(Consumer<EventPriority> dispatch) {
        for (EventPriority priority : EventPriority.values()) dispatch.accept(priority);
    }

    /**
     * Forge 1.20.1's {@code ModLoader.postEventWithWrapInModOrder(event, pre, post)}: each mod in order, {@code pre} and {@code post} around its bus (the
     * caller sets the active container there). A translated mod that throws while the game loads (in its handler or in the caller's {@code pre}/{@code post})
     * has the failure put on it and the next mod still gets the event; a failure of any other mod, or after loading, propagates as on Forge.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <E extends Event> void postInModOrder(E event, java.util.function.BiConsumer<ModContainer, E> pre, java.util.function.BiConsumer<ModContainer, E> post) {
        if (!(event instanceof IModBusEvent)) return;
        java.util.Set<String> failed = new java.util.HashSet<>();
        for (EventPriority phase : EventPriority.values()) {
            net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
                if (failed.contains(container.getModId())) return;
                boolean inPost = false;
                // as in the loop above: a native mod's handler can leave the log counter broken too, and the failure below has to be logged
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter("the code before " + container.getModId() + "'s " + event.getClass().getSimpleName());
                try {
                    if (pre != null) pre.accept(container, event);
                    container.acceptEvent(phase, (Event & IModBusEvent) event);
                    inPost = true;
                    if (post != null) post.accept(container, event);
                } catch (RuntimeException | LinkageError t) {
                    String mod = container.getModId();
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod + " (" + event.getClass().getSimpleName() + ")");
                    if (loadingDone || !enabled() || !Forge1201Runtime.modIds().contains(mod)) throw t;
                    failed.add(mod);
                    fail(mod, event.getClass().getSimpleName(), t);
                    if (post != null && !inPost) {
                        try {
                            post.accept(container, event);
                        } catch (RuntimeException | LinkageError ignored) {
                            // the failure is already on this mod
                        }
                    }
                } finally {
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(container.getModId() + " (" + event.getClass().getSimpleName() + ")");
                }
            });
        }
    }

    /**
     * Forge's {@code ModLoader.get().postEvent(event)} of a translated mod (a library posting its own mod bus event to every mod, often from inside its
     * own handler): each mod in order, like NeoForge's {@code ModLoader.postEvent}, but a listener of a translated mod that throws while the game loads
     * is put on that mod and the next mod still gets the event; before, the failure travelled back through the poster and stopped the start. The
     * active mod is left as it is (the poster's). Returns false when containment does not apply; the caller then posts as NeoForge does.
     */
    public static boolean postToEachMod(Event event) {
        if (!(event instanceof IModBusEvent) || !containsRegisterEvents()) return false;
        java.util.Set<String> failed = new java.util.HashSet<>();
        for (EventPriority phase : EventPriority.values()) {
            net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
                if (failed.contains(container.getModId())) return;
                org.kylebeep.legacyconnector.core.SafeLog.repairAfter("the code before " + container.getModId() + "'s " + event.getClass().getSimpleName());
                try {
                    container.acceptEvent(phase, (Event & IModBusEvent) event);
                } catch (RuntimeException | LinkageError t) {
                    String mod = container.getModId();
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(mod + " (" + event.getClass().getSimpleName() + ")");
                    if (!Forge1201Runtime.modIds().contains(mod)) throw t;
                    failed.add(mod);
                    fail(mod, event.getClass().getSimpleName(), t);
                } finally {
                    org.kylebeep.legacyconnector.core.SafeLog.repairAfter(container.getModId() + " (" + event.getClass().getSimpleName() + ")");
                }
            });
        }
        return true;
    }

    /** Whether {@link #postInModOrder} replaces NeoForge's loop: translated mods are hosted and containment is on. */
    public static boolean containsRegisterEvents() {
        return enabled() && !loadingDone && !Forge1201Runtime.modIds().isEmpty();
    }

    private static boolean enabled() {
        return !Flags.NO_LOAD_CONTAINMENT.on();
    }

    /** Whether load failures of translated mods are contained (off: FML's own paths, as for a native mod). */
    public static boolean containmentEnabled() {
        return enabled();
    }

    /**
     * One {@code @EventBusSubscriber} class of a translated mod could not be loaded or registered ({@link AutoSubscribers1201}, {@code subscribeStatics}):
     * put on that mod like a failing handler (a link failure leaves the mod out on the next launch, any other exception keeps it), and the mod's other
     * subscriber classes still register. A native mod, a failure after loading or with containment off is thrown again, as FML would have failed.
     */
    public static void containSubscriber(String mod, String className, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, "@EventBusSubscriber class " + className, t);
    }

    /**
     * A registry freezes with objects that were built and never registered (vanilla fails the whole start with "Some intrusive holders were not
     * registered"). Objects whose class belongs to a translated mod are the trace of a registration that failed and was contained (the mod's register
     * handler threw before it registered them): they are left out of the freeze and put on that mod as a runtime error, the mod is kept. Returns the
     * objects to drop; the rest keep vanilla's failure. Nothing is dropped for a native mod, after loading or with containment off.
     */
    public static java.util.Set<Object> containUnregistered(String registry, java.util.Collection<Object> pending) {
        if (Forge1201Runtime.modIds().isEmpty()) return java.util.Set.of();
        return containUnregistered(registry, pending, LoadGuard1201::builderOf,
                // the pipeline's own version says 1.18.2 for a 1.18 or 1.18.1 jar too, whose game had no intrusive holders yet
                mod -> org.kylebeep.legacyconnector.util.LegacyCallers.exactSource(mod, Forge1201Runtime.sourceVersion(mod)));
    }

    static java.util.Set<Object> containUnregistered(String registry, java.util.Collection<Object> pending, java.util.function.Function<Object, String> modOf) {
        return containUnregistered(registry, pending, modOf, mod -> null);
    }

    /**
     * {@code versionOf} gives the version a mod was written for: one written before 1.18.2 (1.16.5...) built objects it never registered as a matter of
     * course (Create's lookup helpers), since those versions had no intrusive holders; its objects are dropped with a warning, not put on it as a failure.
     */
    static java.util.Set<Object> containUnregistered(String registry, java.util.Collection<Object> pending, java.util.function.Function<Object, String> modOf,
            java.util.function.Function<String, String> versionOf) {
        java.util.Set<Object> drop = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (loadingDone || !enabled()) return drop;
        Map<String, java.util.List<String>> byMod = new java.util.LinkedHashMap<>();
        for (Object value : pending) {
            if (value == null) continue;
            String mod = modOf.apply(value);
            if (mod == null) continue;
            drop.add(value);
            java.util.List<String> names = byMod.computeIfAbsent(mod, k -> new java.util.ArrayList<>());
            if (names.size() < 10) names.add(value.getClass().getName());
        }
        byMod.forEach((mod, names) -> {
            if (org.kylebeep.legacyconnector.util.LegacyCallers.beforeIntrusiveHolders(versionOf.apply(mod))) {
                LOG.warn("Registry {}: object(s) legacy mod {} built and never registered (harmless before 1.18.2) are left out: {}", registry, mod, names);
                return;
            }
            fail(mod, "registration (" + registry + ")", new IllegalStateException("built and never registered, left out of the registry: " + names));
        });
        return drop;
    }

    /** By identity: the object is still in its constructor here, and its own {@code hashCode} may read fields not set yet or ask for its registry name. */
    private static final Map<Object, String> BUILT_BY = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    /**
     * A built-in registry made a holder for a new object (every block, item, ... does in its constructor): while mods load, the translated mod whose code
     * built it is remembered, so an object of a vanilla class ({@code new Item(...)}) that never gets registered is put on that mod at the freeze.
     */
    public static void noteBuilt(Object value) {
        if (value == null || loadingDone || !enabled() || Forge1201Runtime.modIds().isEmpty()) return;
        String mod = WALKER.walk(frames -> frames.map(f -> f.getDeclaringClass()).filter(c -> !isPlatform(c.getName())).map(LoadGuard1201::translatedModOf)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null));
        if (mod != null) BUILT_BY.put(value, mod);
    }

    private static boolean isPlatform(String n) {
        return n.startsWith("java.") || n.startsWith("jdk.") || n.startsWith("sun.") || n.startsWith("net.minecraft.") || n.startsWith("net.neoforged.")
                || n.startsWith("org.kylebeep.") || n.startsWith("legacyconnector.") || n.startsWith("com.mojang.");
    }

    /** The translated mod an object belongs to: its class's jar, else the mod whose code built it ({@link #noteBuilt}). */
    /**
     * An object a translated mod built and left out of its registry ON PURPOSE: the mod bound its intrusive holder itself (to a placeholder key), the
     * way 1.18.2 and 1.19.2 mods dismissed an object they would not register; up to 1.19.2 the freeze failed only on unbound intrusive holders,
     * 1.20+ fails on every unregistered one. Such an object is no failure of the mod.
     */
    public static boolean dismissedByTranslatedMod(Object value, net.minecraft.core.Holder.Reference<?> holder) {
        return value != null && holder != null && holder.isBound() && !loadingDone && enabled() && !Forge1201Runtime.modIds().isEmpty()
                && builderOf(value) != null;
    }

    public static String builderOf(Object value) {
        String mod = translatedModOf(value.getClass());
        return mod != null ? mod : BUILT_BY.get(value);
    }

    private static final Map<String, String> MOD_OF_MODULE = new ConcurrentHashMap<>();

    /** The translated mod whose jar holds {@code c}, or null. */
    public static String translatedModOf(Class<?> c) {
        String module = c.getModule().getName();
        if (module == null) return null;
        String mod = MOD_OF_MODULE.computeIfAbsent(module, LoadGuard1201::translatedModOfModule);
        return mod.isEmpty() ? null : mod;
    }

    private static final Map<String, String> HOSTED_OF_MODULE = new ConcurrentHashMap<>();

    /**
     * As {@link #translatedModOf}, also for a Fabric mod the layer translated: for rules of the 1.20.1 game itself, which held under either loader. Blame and
     * containment stay with {@link #translatedModOf}, since Sinytra Connector loads the Fabric mods.
     */
    public static String hostedModOf(Class<?> c) {
        String module = c.getModule().getName();
        if (module == null) return null;
        String mod = HOSTED_OF_MODULE.computeIfAbsent(module, m -> modOfModule(m, Forge1201Runtime.contentModIds()));
        return mod.isEmpty() ? null : mod;
    }

    private static String translatedModOfModule(String module) {
        return modOfModule(module, Forge1201Runtime.modIds());
    }

    private static String modOfModule(String module, java.util.Set<String> ids) {
        try {
            for (var file : net.neoforged.fml.ModList.get().getModFiles()) {
                if (!module.equals(file.moduleName())) continue;
                for (var info : file.getMods()) if (ids.contains(info.getModId())) return info.getModId();
            }
        } catch (RuntimeException e) {
            // no mod list yet: not attributable
        }
        return "";
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void sneaky(Throwable t) throws E {
        throw (E) t;
    }

    /** Whether deferred work ({@code enqueueWork}) of this mod is guarded: a translated mod, containment on, the game still loading. */
    public static boolean guardsWork(String mod) {
        return mod != null && enabled() && !loadingDone && Forge1201Runtime.modIds().contains(mod);
    }

    /** Deferred work of a translated mod threw while the game loads: put on that mod (see {@link #guardsWork}); otherwise rethrown. */
    public static void containWork(String mod, Throwable t) {
        if (!guardsWork(mod)) sneaky(t);
        fail(mod, "deferred setup", t);
    }

    /**
     * A failure the layer contained itself while posting a legacy event to one hosted mod (no loader-made catch around that handler): recorded and
     * quarantined like a contained one. Not for mods the layer does not host, nor after loading.
     */
    public static boolean recordContained(String modId, String eventName, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || modId == null || !Forge1201Runtime.modIds().contains(modId)) return false;
        fail(modId, eventName, t);
        return true;
    }

    /**
     * Whether the class comes from a hosted mod whose loading failed and was contained: objects it built and never registered are left over from
     * the failure.
     */
    public static boolean ofFailedMod(Class<?> c) {
        if (FAILED.isEmpty() || c == null) return false;
        String module = c.getModule().getName();
        if (module == null) return false;
        for (String id : FAILED.keySet()) {
            var container = net.neoforged.fml.ModList.get().getModContainerById(id).orElse(null);
            if (container != null && module.equals(container.getModInfo().getOwningFile().moduleName())) return true;
        }
        return false;
    }

    /**
     * The owner of the member a {@code NoSuchMethodError} or {@code NoSuchFieldError} names when that class is another mod's (not the JDK's, Minecraft's,
     * NeoForge's, the layer's, nor a class of {@code modId} itself), else null. Such a link failure is a mismatch between two mods' versions: the class is
     * there and lacks the member, as it did on the original loader.
     */
    public static String otherModsMember(String modId, Throwable root) {
        if (!(root instanceof NoSuchMethodError || root instanceof NoSuchFieldError)) return null;
        String owner = memberOwner(root.getMessage());
        if (owner == null || hostOwned(owner)) return null;
        try {
            Class<?> c = Class.forName(owner, false, Thread.currentThread().getContextClassLoader());
            String module = c.getModule().getName();
            if (module == null) return null;
            var own = net.neoforged.fml.ModList.get().getModContainerById(modId).orElse(null);
            if (own == null || module.equals(own.getModInfo().getOwningFile().moduleName())) return null;
            return owner;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException notFound) {
            return null;
        }
    }

    /**
     * The id of the native (not translated) mod whose jar holds {@code owner}, or null when the owner is a translated legacy mod's class or unknown. A
     * legacy mod that misses a member of a NATIVE 1.21.1 mod (GeckoLib 4 for 1.21.1 no longer has {@code GeckoLib.initialize()}) is not a version mismatch
     * the original loader had: it is an API of the library's 1.20.1 build that the layer does not translate for the native build yet.
     */
    public static String nativeModOf(String owner) {
        try {
            Class<?> c = Class.forName(owner, false, Thread.currentThread().getContextClassLoader());
            String module = c.getModule().getName();
            if (module == null) return null;
            for (var file : net.neoforged.fml.ModList.get().getModFiles()) {
                if (!module.equals(file.moduleName())) continue;
                java.util.Set<String> legacy = Forge1201Runtime.modIds();
                String first = null;
                for (var mod : file.getMods()) {
                    if (legacy.contains(mod.getModId())) return null;
                    if (first == null) first = mod.getModId();
                }
                return first;
            }
            return null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException notFound) {
            return null;
        }
    }

    /** The class a JVM {@code NoSuchMethodError}/{@code NoSuchFieldError} message names ({@code 'void a.b.C.m(x.Y)'}, {@code 'int a.b.C.f'}), or null. */
    static String memberOwner(String message) {
        if (message == null) return null;
        String m = message.trim();
        if (m.length() > 1 && m.charAt(0) == '\'' && m.charAt(m.length() - 1) == '\'') m = m.substring(1, m.length() - 1);
        int paren = m.indexOf('(');
        String head = paren < 0 ? m : m.substring(0, paren);
        int space = head.lastIndexOf(' ');
        String member = space < 0 ? head : head.substring(space + 1);
        int dot = member.lastIndexOf('.');
        if (dot <= 0) return null;
        String owner = member.substring(0, dot);
        return owner.matches("[\\w$]+(\\.[\\w$]+)+") ? owner : null;
    }

    private static boolean hostOwned(String owner) {
        for (String p : new String[] {"java.", "javax.", "jdk.", "sun.", "net.minecraft.", "com.mojang.", "net.neoforged.", "net.minecraftforge.", "cpw.mods.",
                "legacyconnector.", "org.kylebeep."}) if (owner.startsWith(p)) return true;
        return false;
    }

    private static final java.util.regex.Pattern WRONG_SIDE =
            java.util.regex.Pattern.compile("Attempted to load class (net/minecraft/client/\\S+) for invalid dist DEDICATED_SERVER");

    /** The client class of the game whose load the loader refused on a dedicated server, or null when {@code root} is another failure. */
    static String clientClassOnServer(Throwable root) {
        java.util.regex.Matcher m = root.getMessage() == null ? null : WRONG_SIDE.matcher(root.getMessage());
        return m != null && m.find() ? m.group(1).replace('/', '.') : null;
    }

    static void fail(String modId, String eventName, Throwable t) {
        t = org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.unwrapLoading(t);
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String reason = (eventName + ": " + root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage())).replaceAll("\\s+", " ").trim();
        if (reason.length() > 200) reason = reason.substring(0, 200) + "...";
        boolean first = FAILED.putIfAbsent(modId, reason) == null;
        String version = Forge1201Runtime.sourceVersion(modId);
        String otherMod = otherModsMember(modId, root);
        if (otherMod != null) {
            // a member another installed mod lacks: the two mods' versions do not match, as they would not on the original loader; leaving this mod
            // out would not help it, so it is kept
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, modId, eventName, root.toString());
            String nativeMod = nativeModOf(otherMod);
            if (first && nativeMod != null) LOG.error("Legacy {} mod {} uses {} in its {} handler, which the installed native 1.21.1 build of {} no longer has: "
                    + "Legacy Connector does not translate that part of the library's {} API for its 1.21.1 build yet (a gap of the layer, not of the mod). The "
                    + "failure is contained and the mod is kept; that part of it may be missing", version, modId, otherMod, eventName, nativeMod, version, t);
            else if (first) LOG.error("Legacy {} mod {} uses {} in its {} handler, which the installed version of that mod does not have (the two versions do not "
                    + "match, also on the original loader). The failure is contained and the mod is kept; that part of it may be missing", version, modId,
                    otherMod, eventName, t);
            else LOG.error("Legacy {} mod {} threw again in its {} handler: {}", version, modId, eventName, root.toString());
            return;
        }
        if (!org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t)) {
            // an exception in the mod's own code (not a missing API): contained, the mod is kept (it may come from another mod or from the layer)
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, modId, eventName, root.toString());
            String clientClass = clientClassOnServer(root);
            if (first && clientClass != null) LOG.error("Legacy {} mod {} needs the client class {} in its {} handler, which a dedicated server does not have "
                    + "(Forge's own dedicated servers had none of these classes either, so this version of the mod most likely works in single player only). The failure "
                    + "is contained; the mod's content is missing on this server. Report it if this mod file does run on a dedicated server of Minecraft {}",
                    version, modId, clientClass, eventName, version, t);
            else if (first) LOG.error("Legacy {} mod {} threw in its {} handler; the failure is contained and the mod may be incomplete. It is not a missing API, "
                    + "so the mod is kept; if it repeats, report it with latest.log", version, modId, eventName, t);
            else LOG.error("Legacy {} mod {} threw again in its {} handler: {}", version, modId, eventName, root.toString());
            return;
        }
        LegacyProblems.record(LegacyProblems.Kind.LOAD_FAILURE, modId, eventName, root.toString());
        LEFT_OUT.add(modId);
        if (first) {
            LOG.error("Legacy {} mod {} cannot run here ({} in its {} handler); the failure is contained, the mod may be incomplete{}{}",
                    version, modId, root.getClass().getSimpleName(), eventName, org.kylebeep.legacyconnector.core.LibraryNeeds.notInstalled(version, t), nextLaunch(LegacyConfig.quarantineEnabled()), t);
            try {
                Quarantine.recordNow(modId, reason);
            } catch (RuntimeException e) {
                LOG.warn("Could not quarantine {}: {}", modId, e.toString());
            }
        } else {
            LOG.error("Mod {} threw again in its {} handler: {}", modId, eventName, root.toString());
        }
    }
}
