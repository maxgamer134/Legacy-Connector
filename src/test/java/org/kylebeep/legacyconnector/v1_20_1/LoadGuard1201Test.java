package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;
import org.junit.jupiter.api.Test;

class LoadGuard1201Test {
    public static final class ListenerEvent extends Event {}

    /** A registry freezing with objects of a translated mod's failed registration drops those (put on the mod) and keeps everyone else's for vanilla. */
    @Test
    void unregisteredObjectsOfATranslatedModAreLeftOutAndTheRestKeepVanillasFailure() {
        Object ofMod = new StringBuilder("translated");
        Object ofNative = new java.util.ArrayList<>();
        java.util.Set<Object> drop = LoadGuard1201.containUnregistered("minecraft:block", java.util.List.of(ofMod, ofNative),
                o -> o == ofMod ? "somemod" : null);
        org.junit.jupiter.api.Assertions.assertEquals(1, drop.size());
        org.junit.jupiter.api.Assertions.assertTrue(drop.contains(ofMod));
        org.junit.jupiter.api.Assertions.assertTrue(LoadGuard1201.failed().get("somemod").contains("built and never registered"));
    }

    /** A mod written before 1.18.2 built objects it never registered as a matter of course: they are left out, and the mod is not marked failed. */
    @Test
    void unregisteredObjectsOfAModWrittenBefore1182AreLeftOutWithoutAFailure() {
        Object ofMod = new StringBuilder("lookup helper");
        java.util.Set<Object> drop = LoadGuard1201.containUnregistered("minecraft:item", java.util.List.of(ofMod), o -> "oldmod", mod -> "1.16.5");
        org.junit.jupiter.api.Assertions.assertTrue(drop.contains(ofMod));
        org.junit.jupiter.api.Assertions.assertFalse(LoadGuard1201.failed().containsKey("oldmod"));
    }

    /** The class a missing member belongs to: another mod's class keeps the failing mod (a version mismatch of two mods), the host's never does. */
    @Test
    void theOwnerOfAMissingMemberIsReadFromTheJvmMessage() {
        assertEquals("com.example.other.impl.Config",
                LoadGuard1201.memberOwner("'void com.example.other.impl.Config.<init>(net.neoforged.fml.config.ModConfig)'"));
        assertEquals("com.example.other.Api", LoadGuard1201.memberOwner("'int com.example.other.Api.count'"));
        assertEquals("com.example.other.Api$Inner", LoadGuard1201.memberOwner("'java.util.List com.example.other.Api$Inner.all()'"));
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.memberOwner("no member here"));
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.memberOwner(null));
        // a member of Minecraft or NeoForge missing is a gap of the layer: never put on another mod
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.otherModsMember("somemod",
                new NoSuchMethodError("'void net.minecraft.world.level.Level.oldMethod()'")));
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.otherModsMember("somemod", new IllegalStateException("'void com.example.A.b()'")));
    }

    @Test
    void nonEventTypeFallsBackToInferredListenerRegistration() {
        var bus = BusBuilder.builder().build();
        var seen = new ArrayList<ListenerEvent>();
        Consumer<ListenerEvent> listener = new Consumer<ListenerEvent>() {
            @Override
            public void accept(ListenerEvent event) {
                seen.add(event);
            }
        };
        ForgeApi1201.addListenerSafeTyped(bus, listener, String.class);

        var event = new ListenerEvent();
        bus.post(event);
        assertEquals(List.of(event), seen);
    }

    @Test
    void legacyEquipmentIterationCanIndexAnOriginalSixSlotCache() {
        EquipmentSlot[] slots = Round6Compat.legacyEquipmentSlots();
        assertEquals(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
                EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD), List.of(slots));
        boolean[] visited = new boolean[6];
        for (EquipmentSlot slot : slots) visited[slot.ordinal()] = true;
        for (boolean visit : visited) assertTrue(visit);
        slots[0] = EquipmentSlot.BODY;
        assertSame(EquipmentSlot.MAINHAND, Round6Compat.legacyEquipmentSlots()[0]);
        assertTrue(List.of(EquipmentSlot.values()).contains(EquipmentSlot.BODY));
    }

    /** A switch over the six slots of 1.20.1 throws on BODY (All The Trims: every resource reload failed on 1.21's horse and wolf armour). */
    @Test
    void anAnimalArmourSlotReadsAsTheMainHandItWas() {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            net.minecraft.world.item.Equipable worn = () -> slot;
            assertSame(slot == EquipmentSlot.BODY ? EquipmentSlot.MAINHAND : slot, Round6Compat.legacyEquipmentSlot(worn));
        }
    }

    @Test
    void legacyEquipmentListenerDoesNotReceiveModernSlotsEvenWithContainmentDisabled() {
        for (boolean containment : List.of(false, true)) {
            var seen = new ArrayList<EquipmentSlot>();
            Consumer<LivingEquipmentChangeEvent> original = event -> seen.add(event.getSlot());
            var legacy = LoadGuard1201.legacyListener("test", original, containment);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                legacy.accept(new LivingEquipmentChangeEvent(null, slot, null, null));
            }
            assertEquals(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
                    EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD), seen);
            assertSame(original, LoadGuard1201.guard(null, original));
        }
    }

    @Test
    void registerDispatchVisitsEveryNeoForgeEventPriorityInNativeOrder() {
        List<EventPriority> seen = new ArrayList<>();
        LoadGuard1201.postAtEachPriority(seen::add);
        assertEquals(List.of(EventPriority.values()), seen);
    }

    /**
     * A game-bus handler of a translated mod's subscriber: after loading, a failure in a world's data setup (a loot table handler) is contained and
     * counted on the mod; any other game event's failure is counted and thrown again. While loading, every failure is contained.
     */
    @Test
    void gameBusFailuresAreContainedInDataSetupAndRethrownElsewhere() {
        Consumer<Event> throwing = event -> { throw new IllegalStateException("handler broke"); };
        var loot = new net.neoforged.neoforge.event.LootTableLoadEvent(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "chests/x"), null);

        LoadGuard1201.gameListener("gamemod", throwing, true, () -> true).accept(loot);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.gameListener("gamemod", throwing, true, () -> true).accept(new ListenerEvent()));
        LoadGuard1201.gameListener("gamemod", throwing, true, () -> false).accept(new ListenerEvent());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.gameListener("gamemod", throwing, false, () -> true).accept(loot), "containment off: as the bus would have");
        // a missing API (soft link) in a handler of an unrelated event does not crash the game after loading either
        Consumer<Event> soft = event -> { throw new org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLinkException("m", "a.B.c()", "unavailable"); };
        LoadGuard1201.gameListener("gamemod", soft, true, () -> true).accept(new ListenerEvent());
        org.junit.jupiter.api.Assertions.assertThrows(org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLinkException.class,
                () -> LoadGuard1201.gameListener("gamemod", soft, false, () -> true).accept(new ListenerEvent()), "containment off: as the bus would have");
        // the same for a handler registered with addListener (#795: a client tick handler ended the game on every click)
        LoadGuard1201.<Event>legacyListener("gamemod", soft, true, () -> true, type -> false).accept(new ListenerEvent());
        assertTrue(org.kylebeep.legacyconnector.core.problems.LegacyProblems.count("gamemod", org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.LOAD_FAILURE) >= 1);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.<Event>legacyListener("gamemod", throwing, true, () -> true, type -> false).accept(new ListenerEvent()));
        org.junit.jupiter.api.Assertions.assertThrows(org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLinkException.class,
                () -> LoadGuard1201.<Event>legacyListener("gamemod", soft, false, () -> true, type -> false).accept(new ListenerEvent()));
        // a mod left out for a missing API: a later failure of its handlers is contained after loading too
        Consumer<Event> uninitialized = event -> { throw new IllegalStateException("not set up"); };
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.gameListener("leftoutmod", uninitialized, true, () -> true).accept(new ListenerEvent()));
        LoadGuard1201.LEFT_OUT.add("leftoutmod");
        try {
            LoadGuard1201.gameListener("leftoutmod", uninitialized, true, () -> true).accept(new ListenerEvent());
        } finally {
            LoadGuard1201.LEFT_OUT.remove("leftoutmod");
        }
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.RegisterCommandsEvent.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.level.LevelEvent.Load.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.level.LevelEvent.Unload.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class));
        assertTrue(!LoadGuard1201.containedGameEvent(ListenerEvent.class));
        assertTrue(org.kylebeep.legacyconnector.core.problems.LegacyProblems.count("gamemod", org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR) >= 2, "counted on the mod (once per event)");
    }

    /** A tick handler of both sides that asks for the player's keys, as MCreator writes it: riding the mob ended a dedicated server (#724). */
    @Test
    void aClientClassOnADedicatedServerDoesNotEndTheTick() {
        String refused = "Attempted to load class net/minecraft/client/Minecraft for invalid dist DEDICATED_SERVER";
        for (RuntimeException e : java.util.List.of(new RuntimeException(refused), new RuntimeException("handler", new RuntimeException(refused)))) {
            Consumer<Event> keys = event -> { throw e; };
            for (int i = 0; i < 2; i++) LoadGuard1201.gameListener("keysmod", keys, true, () -> true).accept(new ListenerEvent());
            LoadGuard1201.<Event>legacyListener("keysmod", keys, true, () -> true, type -> false).accept(new ListenerEvent());
            org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                    () -> LoadGuard1201.gameListener("keysmod", keys, false, () -> true).accept(new ListenerEvent()), "containment off: as the bus would have");
            assertTrue(LoadGuard1201.gameReason(e).contains("class of the client"));
        }
        // another mod's class, or the mod's own mistake, stays a failure
        for (String other : new String[] {"Attempted to load class other/Thing for invalid dist DEDICATED_SERVER", "entity is null"}) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> LoadGuard1201.gameListener("keysmod", event -> { throw new IllegalStateException(other); }, true, () -> true).accept(new ListenerEvent()));
        }
    }

    /** A class whose static initializer fails, as the Tinkers' Construct classes did beside the 1.21.1 build of their library. */
    private static final class Broken {
        static final Object VALUE = java.util.Objects.requireNonNull(null, "the library lacks it");
    }

    @Test
    void aHandlerOfAClassThatCannotBeInitializedIsCalledOnce() {
        int[] calls = {0};
        Consumer<Event> jump = event -> {
            calls[0]++;
            Broken.VALUE.hashCode();
        };
        for (Consumer<Event> guarded : java.util.List.of(LoadGuard1201.gameListener("deadmod", jump, true, () -> true),
                LoadGuard1201.<Event>legacyListener("deadmod", jump, true, () -> true, type -> false))) {
            calls[0] = 0;
            for (int i = 0; i < 5; i++) guarded.accept(new ListenerEvent());
            assertEquals(1, calls[0]);
        }
        assertTrue(org.kylebeep.legacyconnector.core.problems.LegacyProblems.reportLines().stream().anyMatch(l -> l.contains("Broken cannot be initialized")
                && l.contains("the library lacks it")));
        // containment off, and an ordinary exception: as before, on every call
        calls[0] = 0;
        Consumer<Event> open = LoadGuard1201.gameListener("deadmod", jump, false, () -> true);
        for (int i = 0; i < 2; i++) org.junit.jupiter.api.Assertions.assertThrows(LinkageError.class, () -> open.accept(new ListenerEvent()));
        Consumer<Event> plain = LoadGuard1201.gameListener("deadmod", event -> { calls[0]++; throw new IllegalStateException("x"); }, true, () -> true);
        for (int i = 0; i < 2; i++) org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> plain.accept(new ListenerEvent()));
        assertEquals(4, calls[0]);
    }

    @Test
    void aBrokenClassOfAnotherEventsHandlerIsNotThisHandlers() {
        var inner = new NoClassDefFoundError("Could not initialize class other.Thing");
        inner.setStackTrace(new StackTraceElement[] {new StackTraceElement("other.Handler", "on", null, 1), new StackTraceElement("net.neoforged.bus.EventBus", "post", null, 1),
                new StackTraceElement("mine.Handler", "on", null, 1), new StackTraceElement("org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201", "x", null, 1)});
        org.junit.jupiter.api.Assertions.assertNull(org.kylebeep.legacyconnector.core.event.DeadClass.of(inner));
        assertEquals("a.B", org.kylebeep.legacyconnector.core.event.DeadClass.of(new RuntimeException(new NoClassDefFoundError("Could not initialize class a.B"))));
        org.junit.jupiter.api.Assertions.assertNull(org.kylebeep.legacyconnector.core.event.DeadClass.of(new NoClassDefFoundError("a/B")), "a missing class is another matter");
    }

    @Test
    void aSetupEventPostedAgainAfterARolledBackReloadReachesALegacyHandlerOnce() {
        int[] runs = {0};
        Consumer<Event> handler = LoadGuard1201.legacyListener("oncemod", event -> runs[0]++, true, () -> false, c -> false);
        handler.accept(new net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent(null, null));
        handler.accept(new net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent(null, null)); // the reload ran again
        assertEquals(1, runs[0], "one-shot lifecycle event: the legacy handler ran once");
        handler.accept(new OtherModEvent());
        handler.accept(new OtherModEvent());
        assertEquals(3, runs[0], "other mod bus events (texture stitch, model bake) run every time");
        assertTrue(LoadGuard1201.oneShot(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class));
        assertTrue(LoadGuard1201.oneShot(net.neoforged.fml.event.lifecycle.InterModProcessEvent.class));
        assertTrue(!LoadGuard1201.oneShot(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult.class));
    }

    @Test
    void aModBusHandlerContainedWhileLoadingIsContainedOnTheNextReloadToo() {
        boolean[] loaded = {false}, fails = {true};
        Consumer<Event> bake = event -> { if (fails[0]) throw new IllegalStateException("bake"); };
        Consumer<Event> before = LoadGuard1201.legacyListener("bakemod", bake, true, () -> loaded[0], c -> false);
        Consumer<Event> fine = LoadGuard1201.legacyListener("bakemod2", bake, true, () -> loaded[0], c -> false);
        before.accept(new OtherModEvent());
        fails[0] = false;
        fine.accept(new OtherModEvent());
        fails[0] = loaded[0] = true;
        before.accept(new OtherModEvent()); // F3+T: the same failure as at the start
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> fine.accept(new OtherModEvent()), "one that worked at the start: as before");
    }

    public static final class AdditiveModEvent extends Event implements net.neoforged.fml.event.IModBusEvent {}
    public static final class OtherModEvent extends Event implements net.neoforged.fml.event.IModBusEvent {}

    @Test
    void additiveModBusFailuresAfterLoadingAreContainedAndOthersRethrown() {
        Consumer<Event> throwing = event -> { throw new IllegalStateException("handler broke"); };
        java.util.function.Predicate<Class<?>> additive = c -> c == AdditiveModEvent.class;

        LoadGuard1201.legacyListener("additivemod", throwing, true, () -> true, additive).accept(new AdditiveModEvent());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.legacyListener("additivemod", throwing, true, () -> true, additive).accept(new OtherModEvent()), "not additive: rethrown");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.legacyListener("additivemod", throwing, false, () -> true, additive).accept(new AdditiveModEvent()), "containment off");
        assertTrue(org.kylebeep.legacyconnector.core.problems.LegacyProblems.count("additivemod", org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR) >= 1);

        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.event.AddPackFindersEvent.class));
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block.class), "subclasses count");
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class));
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class));
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted.class));
        assertTrue(!LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult.class), "edits shared models: rethrown");
        assertTrue(!LoadGuard1201.additiveModEvent(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class));
        for (String name : LoadGuard1201.ADDITIVE_MOD_EVENTS) {
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> Class.forName(name, false, LoadGuard1201Test.class.getClassLoader()), name);
        }
    }

    /** Forge 1.20.1 caught each overlay's failure (Pre handler included): the overlay is skipped for the frame, the client does not crash. */
    @Test
    void aHandlerThatLosesARaceOnItsOwnCacheDoesNotCrashTheGame() {
        java.util.Map<String, String> cache = new java.util.HashMap<>();
        // what the losing thread sees: the other thread's write lands while its computeIfAbsent runs
        Consumer<Event> racing = event -> cache.computeIfAbsent("set", k -> { cache.put("other" + cache.size(), "x"); return "items"; });
        LoadGuard1201.gameListener("racemod", racing, true, () -> true).accept(new ListenerEvent());
        assertTrue(!cache.containsKey("set"), "the failed computation left nothing behind");
        Consumer<Event> wrapped = event -> { throw new IllegalStateException("tick", new java.util.ConcurrentModificationException()); };
        LoadGuard1201.gameListener("racemod", wrapped, true, () -> true).accept(new ListenerEvent());
        org.junit.jupiter.api.Assertions.assertThrows(java.util.ConcurrentModificationException.class,
                () -> LoadGuard1201.gameListener("racemod", racing, false, () -> true).accept(new ListenerEvent()), "containment off: as the bus would have");
    }

    @Test
    void aFailingOverlayPreHandlerSkipsTheOverlayAsForgeDid() {
        Consumer<Event> throwing = event -> { throw new java.util.NoSuchElementException("No value present"); };
        var pre = new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre(null, null, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "hud"), null);
        LoadGuard1201.gameListener("hudmod", throwing, true, () -> true).accept(pre);
        assertTrue(pre.isCanceled(), "the overlay is not drawn this frame");
        var post = new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post(null, null, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "hud"), null);
        LoadGuard1201.gameListener("hudmod", throwing, true, () -> true).accept(post);
    }

    /** The next launch is mentioned only when the quarantine list is on (off by default). */
    @org.junit.jupiter.api.Test
    void theNextLaunchIsMentionedOnlyWithQuarantine() {
        org.junit.jupiter.api.Assertions.assertEquals("", LoadGuard1201.nextLaunch(false));
        org.junit.jupiter.api.Assertions.assertTrue(LoadGuard1201.nextLaunch(true).contains("left out on the next launch"));
    }

    /**
     * FML wraps what a mod's listener threw in a ModLoadingException, as the cause of its issue: the guard reports what is inside, so the player reads which
     * class is missing and not the name of FML's wrapper.
     */
    @Test
    void aFailureInsideFmlsWrapperIsReportedWithItsRealCause() {
        var wrapped = new net.neoforged.fml.ModLoadingException(net.neoforged.fml.ModLoadingIssue
                .error("fml.modloadingissue.errorduringevent", "RegisterEvent").withCause(new NoClassDefFoundError("a/Gone")));
        try {
            LoadGuard1201.fail("wrappedmod", "RegisterEvent", wrapped);
            assertEquals("RegisterEvent: NoClassDefFoundError: a/Gone", LoadGuard1201.leftOut().get("wrappedmod"));
            assertTrue(org.kylebeep.legacyconnector.core.problems.LegacyProblems.reportLines().stream()
                    .anyMatch(l -> l.contains("java.lang.NoClassDefFoundError: a/Gone")), "the problems report names the missing class");
        } finally {
            LoadGuard1201.LEFT_OUT.remove("wrappedmod");
        }
    }

    @Test
    void aClientClassOnADedicatedServerIsNamed() {
        org.junit.jupiter.api.Assertions.assertEquals("net.minecraft.client.renderer.entity.EntityRenderer", LoadGuard1201.clientClassOnServer(
                new RuntimeException("Attempted to load class net/minecraft/client/renderer/entity/EntityRenderer for invalid dist DEDICATED_SERVER")));
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.clientClassOnServer(new RuntimeException("other")));
        org.junit.jupiter.api.Assertions.assertNull(LoadGuard1201.clientClassOnServer(new RuntimeException()));
    }

    /** Forge 36's bake event is the one after the bake: a handler that bakes with a bakery it took by mixin needs the event's there too. */
    @Test
    void aHandlerAfterTheBakeHasTheBakery() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var bakery = (net.minecraft.client.resources.model.ModelBakery) ((sun.misc.Unsafe) unsafe.get(null))
                .allocateInstance(net.minecraft.client.resources.model.ModelBakery.class);
        Object[] seen = new Object[2];
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted> handler = e -> {
            seen[0] = org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.bakery();
            seen[1] = org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.current();
        };
        LoadGuard1201.legacyListener("some_old_mod", handler, true).accept(new net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted(null, java.util.Map.of(), bakery));
        org.junit.jupiter.api.Assertions.assertSame(bakery, seen[0]);
        org.junit.jupiter.api.Assertions.assertNull(seen[1], "the atlases are installed then");
        org.junit.jupiter.api.Assertions.assertNull(org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.bakery(), "forgotten after the event");
    }
}
