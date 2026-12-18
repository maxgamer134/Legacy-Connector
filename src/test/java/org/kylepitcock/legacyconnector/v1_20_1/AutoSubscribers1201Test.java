package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.ElementType;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.modscan.ModAnnotation;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** The layer's registration of translated mods' {@code @EventBusSubscriber} classes follows FML 4's rules and contains a failing class on its own. */
class AutoSubscribers1201Test {
    public static final class GameSub {
        @SubscribeEvent
        public static void onStart(ServerStartingEvent e) {}
    }

    public static final class ModSub {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent e) {}
    }

    public static final class MixedSub {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent e) {}

        @SubscribeEvent
        public static void onStart(ServerStartingEvent e) {}
    }

    public static final class BadShape {
        @SubscribeEvent
        public static void onWhat(String notAnEvent) {}
    }

    /** The shape Kotlin compiles {@code object GameObject { @SubscribeEvent fun onStart(e: ServerStartingEvent) {} }} to. */
    public static final class GameObject {
        public static final GameObject INSTANCE = new GameObject();

        private GameObject() {}

        @SubscribeEvent
        public void onStart(ServerStartingEvent e) {}
    }

    public static final class MixedObject {
        public static final MixedObject INSTANCE = new MixedObject();

        private MixedObject() {}

        @SubscribeEvent
        public void onSetup(FMLCommonSetupEvent e) {}

        @SubscribeEvent
        public void onStart(ServerStartingEvent e) {}
    }

    /** The same subscriber class injected twice on one bus adds its listener once, as EventBus.register(type) did (a second registration crashed). */
    @Test
    void aClassInjectedTwiceOnOneBusIsRegisteredOnce() {
        List<Object> mod = new ArrayList<>();
        IEventBus modBus = recording(mod);
        IEventBus gameBus = recording(new ArrayList<>());
        for (int i = 0; i < 2; i++)
            AutoSubscribers1201.register("twice", List.of(subscriber(ModSub.class, Map.of("modid", "twice"))), Map.of(), getClass().getClassLoader(), Dist.CLIENT,
                    modBus, gameBus, (c, t) -> {});
        assertEquals(1, mod.size(), String.valueOf(mod));
    }

    public static final class InstanceSub {
        @SubscribeEvent
        public void onSetup(FMLCommonSetupEvent e) {}
    }

    /** Instance listeners are keyed by bus + method + instance: the same object twice is one listener, two objects of the class are two. */
    @Test
    void anInstanceInjectedTwiceIsOneListenerAndTwoInstancesAreTwo() throws Exception {
        java.lang.reflect.Method registerObject = AutoSubscribers1201.class.getDeclaredMethod("registerObject", String.class, Object.class, IEventBus.class,
                IEventBus.class);
        registerObject.setAccessible(true);
        List<Object> mod = new ArrayList<>();
        IEventBus modBus = recording(mod);
        IEventBus gameBus = recording(new ArrayList<>());
        InstanceSub first = new InstanceSub();
        registerObject.invoke(null, "twice", first, modBus, gameBus);
        registerObject.invoke(null, "twice", first, modBus, gameBus);
        assertEquals(1, mod.size(), String.valueOf(mod));
        registerObject.invoke(null, "twice", new InstanceSub(), modBus, gameBus);
        assertEquals(2, mod.size(), String.valueOf(mod));
        registerObject.invoke(null, "twice", first, recording(mod), gameBus);
        assertEquals(3, mod.size(), "another bus is another listener");
    }

    /** A mod-bus event of the client registration kind (posted from Minecraft's constructor through FML's ModLoader.postEvent). */
    public static final class ColorsLike extends net.neoforged.bus.api.Event implements net.neoforged.fml.event.IModBusEvent {}

    public static final class ThrowingModSub {
        @SubscribeEvent
        public static void onColors(ColorsLike e) {
            throw new IllegalStateException("handler cannot run");
        }
    }

    /** A translated mod's static mod-bus handler that throws is put on its mod (runtime_error) instead of stopping the game; FML's loop never sees it. */
    @Test
    void aThrowingStaticModBusHandlerIsContainedOnItsMod() throws Exception {
        java.lang.reflect.Field ids = Forge1201Runtime.class.getDeclaredField("modIds");
        ids.setAccessible(true);
        Object before = ids.get(null);
        ids.set(null, java.util.Set.of("pt"));
        try {
            List<Object> listeners = new ArrayList<>();
            IEventBus modBus = (IEventBus) Proxy.newProxyInstance(IEventBus.class.getClassLoader(), new Class<?>[] {IEventBus.class}, (p, m, a) -> {
                if (m.getName().equals("addListener")) listeners.add(a[a.length - 1]);
                return null;
            });
            Map<String, Throwable> contained = new HashMap<>();
            AutoSubscribers1201.register("pt", List.of(subscriber(ThrowingModSub.class, Map.of("modid", "pt"))), Map.of(), getClass().getClassLoader(), Dist.CLIENT,
                    modBus, recording(new ArrayList<>()), contained::put);
            assertTrue(contained.isEmpty());
            assertEquals(1, listeners.size());
            long before2 = org.kylepitcock.legacyconnector.core.problems.LegacyProblems.count("pt", org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR);
            @SuppressWarnings("unchecked")
            java.util.function.Consumer<Object> listener = (java.util.function.Consumer<Object>) listeners.get(0);
            listener.accept(new ColorsLike());
            assertEquals(before2 + 1, org.kylepitcock.legacyconnector.core.problems.LegacyProblems.count("pt", org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR));
        } finally {
            ids.set(null, before);
        }
    }

    /** A bus that records what is registered on it. */
    private static IEventBus recording(List<Object> registered) {
        return (IEventBus) Proxy.newProxyInstance(IEventBus.class.getClassLoader(), new Class<?>[] {IEventBus.class}, (p, m, a) -> {
            if (m.getName().equals("register")) registered.add(a[0]);
            if (m.getName().equals("addListener")) registered.add(a[a.length - 2]); // the event type of the 4-argument form
            return null;
        });
    }

    private static ModFileScanData.AnnotationData subscriber(String className, Map<String, Object> values) {
        return new ModFileScanData.AnnotationData(AutoSubscribers1201.SUBSCRIBER, ElementType.TYPE, Type.getObjectType(className.replace('.', '/')), className,
                values);
    }

    private static ModFileScanData.AnnotationData subscriber(Class<?> type, Map<String, Object> values) {
        return subscriber(type.getName(), values);
    }

    private static ModFileScanData.AnnotationData mod(String className, String id) {
        return new ModFileScanData.AnnotationData(AutoSubscribers1201.MOD, ElementType.TYPE, Type.getObjectType(className.replace('.', '/')), className,
                Map.of("value", id));
    }

    private record Run(List<Object> mod, List<Object> game, Map<String, Throwable> contained) {}

    private static Run register(String modId, List<ModFileScanData.AnnotationData> subscribers, Dist dist) {
        return register(modId, subscribers, dist, false);
    }

    private static Run register(String modId, List<ModFileScanData.AnnotationData> subscribers, Dist dist, boolean objects) {
        Run r = new Run(new ArrayList<>(), new ArrayList<>(), new LinkedHashMap<>());
        AutoSubscribers1201.register(modId, subscribers, Map.of(), AutoSubscribers1201Test.class.getClassLoader(), dist, recording(r.mod()), recording(r.game()),
                objects, r.contained()::put);
        return r;
    }

    @Test
    void aKotlinObjectOfAKotlinModIsRegisteredByItsInstanceAsKotlinForForgeDoes() {
        Run kotlin = register("a", List.of(subscriber(GameObject.class, Map.of())), Dist.CLIENT, true);
        assertEquals(List.of(ServerStartingEvent.class), kotlin.game(), "each game-bus method is a guarded listener of its own");
        assertTrue(kotlin.contained().isEmpty());

        Run java = register("a", List.of(subscriber(GameObject.class, Map.of())), Dist.CLIENT, false);
        assertTrue(java.contained().get(GameObject.class.getName()) instanceof IllegalArgumentException, "FML refuses instance methods: contained, as before");
    }

    @Test
    void aKotlinObjectWithBothKindsGetsOneListenerPerFunction() {
        Run r = register("a", List.of(subscriber(MixedObject.class, Map.of())), Dist.CLIENT, true);
        assertEquals(List.of(FMLCommonSetupEvent.class), r.mod());
        assertEquals(List.of(ServerStartingEvent.class), r.game());
    }

    @Test
    void aMultiModJarRoutesByModidAndRegistersUnnamedClassesForEachMod() {
        List<ModFileScanData.AnnotationData> subs = List.of(subscriber(GameSub.class, Map.of("modid", "b")), subscriber(ModSub.class, Map.of()));

        Run a = register("a", subs, Dist.CLIENT);
        assertEquals(List.of(FMLCommonSetupEvent.class), a.mod(), "each mod-bus method is a guarded listener of its own");
        assertTrue(a.game().isEmpty(), "the class naming mod b is not registered for mod a");

        Run b = register("b", subs, Dist.CLIENT);
        assertEquals(List.of(ServerStartingEvent.class), b.game());
        assertEquals(List.of(FMLCommonSetupEvent.class), b.mod(), "a class without modid goes to every mod of the file, as FML does");
        assertTrue(a.contained().isEmpty() && b.contained().isEmpty());
    }

    @Test
    void aClassOfTheOtherSideIsSkippedAndNeverLoaded() {
        Map<String, Object> serverOnly = new HashMap<>();
        serverOnly.put("value", List.of(new ModAnnotation.EnumHolder("Lnet/neoforged/api/distmarker/Dist;", "DEDICATED_SERVER")));
        Run r = register("a", List.of(subscriber("x.y.ServerOnlyMissing", serverOnly)), Dist.CLIENT);
        assertTrue(r.contained().isEmpty(), "the class is not loaded on the client, so its absence is no failure");
        assertTrue(r.mod().isEmpty() && r.game().isEmpty());
    }

    @Test
    void aFailingClassIsContainedAndTheNextClassStillRegisters() {
        Run r = register("a", List.of(subscriber("x.y.Missing", Map.of()), subscriber(BadShape.class, Map.of()), subscriber(GameSub.class, Map.of())),
                Dist.CLIENT);
        assertEquals(List.of("x.y.Missing", BadShape.class.getName()), new ArrayList<>(r.contained().keySet()));
        assertTrue(r.contained().get("x.y.Missing") instanceof ClassNotFoundException);
        assertTrue(r.contained().get(BadShape.class.getName()) instanceof IllegalArgumentException);
        assertEquals(List.of(ServerStartingEvent.class), r.game());
    }

    @Test
    void aClassWithBothKindsIsRegisteredPerMethod() throws Exception {
        Run r = register("a", List.of(subscriber(MixedSub.class, Map.of())), Dist.CLIENT);
        assertEquals(List.of(FMLCommonSetupEvent.class), r.mod());
        assertEquals(List.of(ServerStartingEvent.class), r.game());
    }

    @Test
    void takenEntriesLeaveTheScanDataSoFmlDoesNotRegisterThemAgain() {
        ModFileScanData scan = new ModFileScanData();
        scan.getAnnotations().add(mod("p.A_LcModEntry", "a"));
        scan.getAnnotations().add(subscriber(GameSub.class, Map.of()));
        scan.getAnnotations().add(subscriber(ModSub.class, Map.of("modid", "a")));

        List<ModFileScanData.AnnotationData> taken = AutoSubscribers1201.take(scan);

        assertEquals(2, taken.size());
        assertEquals(GameSub.class.getName(), taken.get(0).clazz().getClassName(), "the scan data's order is kept");
        assertFalse(scan.getAnnotations().stream().anyMatch(a -> a.annotationType().equals(AutoSubscribers1201.SUBSCRIBER)));
        assertEquals(1, scan.getAnnotations().size(), "the @Mod entry stays");
        assertSame(taken, AutoSubscribers1201.take(scan), "the second mod of the file gets the same list");
        assertEquals(Map.of("p.A_LcModEntry", "a"), AutoSubscribers1201.modClasses(scan));
    }

    public static final class HandRegistered {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent e) {}
    }

    /**
     * A mod that registers its {@code @EventBusSubscriber} class on its mod bus by hand as well gets the handler once, as Forge's register returned for a
     * target it had (a handler that runs twice puts the same entry twice); after unregister it may come back.
     */
    @Test
    void aSubscriberClassTheModAlsoRegistersByHandIsOneListener() {
        List<Object> mod = new ArrayList<>();
        IEventBus modBus = recording(mod);
        IEventBus gameBus = recording(new ArrayList<>());
        AutoSubscribers1201.register("byhand", List.of(subscriber(HandRegistered.class, Map.of("modid", "byhand"))), Map.of(), getClass().getClassLoader(),
                Dist.CLIENT, modBus, gameBus, (c, t) -> {});
        assertEquals(1, mod.size(), String.valueOf(mod));

        legacyconnector.v1_20_1.ForgeApi1201.busRegister(modBus, HandRegistered.class);
        assertEquals(1, mod.size(), "the hand registration adds nothing: " + mod);

        legacyconnector.v1_20_1.ForgeApi1201.busUnregister(modBus, HandRegistered.class);
        assertFalse(Subscriptions1201.registered(modBus, HandRegistered.class));
    }
}
