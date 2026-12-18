package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Translated handlers see the mob effect register event after every handler had the block event (Forge 1.20.1's order); other registries keep
 * NeoForge's order.
 */
class RegisterOrder1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void reset() {
        RegisterOrder1201.reset();
    }

    @Test
    void mobEffectsComeAfterEveryHandlersBlockEvent() {
        List<String> seen = new ArrayList<>();
        Consumer<Event> a = RegisterOrder1201.ordered(e -> {
            if (!worldgen(e)) seen.add("a:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        Consumer<Event> b = RegisterOrder1201.ordered(e -> {
            if (!worldgen(e)) seen.add("b:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        // NeoForge's order, each event to both handlers
        for (var key : List.of(Registries.ATTRIBUTE, Registries.SOUND_EVENT, Registries.FLUID, Registries.MOB_EFFECT, Registries.BLOCK, Registries.ITEM)) {
            RegisterEvent event = RegisterOrder1201.newEvent(key);
            a.accept(event);
            b.accept(event);
        }
        assertEquals(List.of("a:attribute", "b:attribute", "a:sound_event", "b:sound_event", "a:fluid", "b:fluid", "a:block", "b:block",
                "a:mob_effect", "b:mob_effect", "a:item", "b:item"), seen);
    }

    /**
     * NeoForge 1.21.1 posts entity types between blocks and items; Forge 1.20.1 posted them after items. A library that keeps the item event and
     * registers into it when the entity type event comes (Moonlight's block set items) must have had the item event by then.
     */
    @Test
    void entityTypesComeAfterEveryHandlersItemEvent() {
        List<String> seen = new ArrayList<>();
        RegisterEvent[] keptItemEvent = {null};
        boolean[] itemEventKeptAtEntityTypes = {false};
        Consumer<Event> library = RegisterOrder1201.ordered(e -> {
            if (worldgen(e)) return;
            RegisterEvent re = (RegisterEvent) e;
            seen.add("lib:" + re.getRegistryKey().location().getPath());
            if (re.getRegistryKey().equals(Registries.ITEM)) keptItemEvent[0] = re;
            if (re.getRegistryKey().equals(Registries.ENTITY_TYPE)) itemEventKeptAtEntityTypes[0] = keptItemEvent[0] != null;
        });
        Consumer<Event> other = RegisterOrder1201.ordered(e -> {
            if (!worldgen(e)) seen.add("other:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        for (var key : List.of(Registries.BLOCK, Registries.ENTITY_TYPE, Registries.ITEM, Registries.POTION)) {
            RegisterEvent event = RegisterOrder1201.newEvent(key);
            library.accept(event);
            other.accept(event);
        }
        assertTrue(itemEventKeptAtEntityTypes[0], "the entity type event came before the item event");
        assertEquals(List.of("lib:block", "other:block", "lib:item", "other:item", "lib:entity_type", "other:entity_type", "lib:potion", "other:potion"),
                seen);
    }

    /**
     * A library that answers the fluid event through a queue it fills at the block event (Forge posted fluids after blocks): its helper consumer
     * registered nothing at NeoForge's fluid event and is called once more after every handler had the block event.
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aConsumerThatRegisteredNothingBeforeBlocksIsCalledAgainAfterThem() {
        List<String> seen = new ArrayList<>();
        int[] fluidCalls = {0};
        Consumer<Event> library = RegisterOrder1201.ordered(e -> {
            RegisterEvent re = (RegisterEvent) e;
            if (worldgen(e)) return;
            seen.add(re.getRegistryKey().location().getPath());
            // the queue stays empty here, so the consumer registers nothing (the built-in registries are frozen in this test)
            legacyconnector.v1_20_1.ForgeApi1201.registerEventHelper(re, Registries.FLUID, helper -> fluidCalls[0]++);
        });
        for (var key : List.of(Registries.SOUND_EVENT, Registries.FLUID)) library.accept(RegisterOrder1201.newEvent(key));
        assertEquals(1, fluidCalls[0]);
        assertEquals(1, RegisterOrder1201.lateCount());
        library.accept(RegisterOrder1201.newEvent(Registries.BLOCK));
        assertEquals(1, fluidCalls[0]); // not during the block event: other handlers may still queue content there
        library.accept(RegisterOrder1201.newEvent(Registries.ITEM));
        assertEquals(2, fluidCalls[0]);
        assertEquals(0, RegisterOrder1201.lateCount());
        // later events never keep a consumer again
        library.accept(RegisterOrder1201.newEvent(Registries.FLUID));
        assertEquals(3, fluidCalls[0]);
        assertEquals(0, RegisterOrder1201.lateCount());
        assertEquals(List.of("sound_event", "fluid", "block", "item", "fluid"), seen);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aConsumerThatRegisteredSomethingIsNotKept() throws ReflectiveOperationException {
        var key = net.minecraft.resources.ResourceKey.<Object>createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "things"));
        var registry = new net.minecraft.core.MappedRegistry<Object>(key, com.mojang.serialization.Lifecycle.stable());
        var ctor = RegisterEvent.class.getDeclaredConstructor(net.minecraft.resources.ResourceKey.class, net.minecraft.core.Registry.class);
        ctor.setAccessible(true);
        RegisterEvent event = ctor.newInstance(key, registry);
        legacyconnector.v1_20_1.ForgeApi1201.registerEventHelper(event, key,
                helper -> ((RegisterEvent.RegisterHelper<Object>) helper).register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "thing"), new Object()));
        assertEquals(1, registry.size());
        assertEquals(0, RegisterOrder1201.lateCount());
    }

    @Test
    void otherEventsPassThrough() {
        List<Event> seen = new ArrayList<>();
        Consumer<Event> listener = RegisterOrder1201.ordered(seen::add);
        Event plain = new Event() {};
        listener.accept(plain);
        assertEquals(List.of(plain), seen);
    }

    /**
     * Forge 1.19.2 posted a register event for each built-in world generation registry, after blocks and items; each translated handler that had the
     * block event gets those once the item event is through, on the registry's stand-in, whose Forge handle is the {@code ForgeRegistries} constant (a
     * library compares them by identity).
     */
    @Test
    void worldgenRegistriesComeAfterTheBlockAndItemEvents() {
        List<String> seen = new ArrayList<>();
        List<RegisterEvent> biomes = new ArrayList<>();
        Consumer<Event> handler = RegisterOrder1201.ordered(e -> {
            RegisterEvent re = (RegisterEvent) e;
            seen.add(re.getRegistryKey().location().getPath());
            if (re.getRegistryKey().equals(Registries.BIOME)) biomes.add(re);
        });
        handler.accept(RegisterOrder1201.newEvent(Registries.SOUND_EVENT));
        handler.accept(RegisterOrder1201.newEvent(Registries.BLOCK));
        handler.accept(RegisterOrder1201.newEvent(Registries.ITEM));
        assertEquals(List.of("sound_event", "block", "item"), seen);
        handler.accept(RegisterOrder1201.newEvent(Registries.ENTITY_TYPE));
        assertEquals("entity_type", seen.get(seen.size() - 1));
        assertTrue(seen.subList(3, seen.size() - 1).containsAll(List.of("worldgen/biome", "worldgen/configured_feature", "worldgen/placed_feature",
                "worldgen/structure", "worldgen/structure_set", "worldgen/template_pool")), seen.toString());
        assertEquals(1, biomes.size());
        assertTrue(org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.isStandIn(biomes.get(0).getRegistry()));
        assertSame(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES,
                legacyconnector.v1_20_1.ForgeApi1201.registerEventForgeRegistry(biomes.get(0)));
        // a handler that has the block event only now gets the same events right after it, never a second time for the first
        int before = seen.size();
        List<String> second = new ArrayList<>();
        Consumer<Event> other = RegisterOrder1201.ordered(e -> second.add(((RegisterEvent) e).getRegistryKey().location().getPath()));
        other.accept(RegisterOrder1201.newEvent(Registries.BLOCK));
        assertEquals("block", second.get(0));
        assertEquals(seen.subList(3, seen.size() - 1), second.subList(1, second.size()));
        assertEquals(before, seen.size());
    }

    /**
     * A registrar handler that builds a mod's world generation objects from that mod's blocks, and the mod's own block handler, registered after it:
     * the registrar's world generation events come after the mod's block event (Structure Gel's registrar and Blue Skies' blocks).
     */
    @Test
    void worldgenEventsWaitForEveryHandlersBlockEvent() {
        List<String> log = new ArrayList<>();
        Consumer<Event> registrar = RegisterOrder1201.ordered(e -> {
            if (worldgen(e)) log.add("registrar:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        Consumer<Event> blocks = RegisterOrder1201.ordered(e -> {
            if (((RegisterEvent) e).getRegistryKey().equals(Registries.BLOCK)) log.add("blocks:block");
        });
        for (var key : List.of(Registries.BLOCK, Registries.ITEM, Registries.ENTITY_TYPE)) {
            RegisterEvent e = RegisterOrder1201.newEvent(key);
            registrar.accept(e);
            blocks.accept(e);
        }
        assertEquals("blocks:block", log.get(0), log.toString());
        assertTrue(log.contains("registrar:worldgen/noise_settings"), log.toString());
    }

    /**
     * Forge posted the world generation events one registry at a time to every handler: a registrar that builds a mod's structures at the structure
     * event finds the biomes the mod's own handler registered at the biome event (Structure Gel's registrar and Blue Skies' biomes), and features come
     * before the biomes that carry them. The order is the same on every start.
     */
    @Test
    void worldgenEventsGoOneRegistryAtATimeInDependencyOrder() {
        List<String> log = new ArrayList<>();
        Consumer<Event> registrar = RegisterOrder1201.ordered(e -> {
            if (worldgen(e)) log.add("registrar:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        Consumer<Event> mod = RegisterOrder1201.ordered(e -> {
            if (worldgen(e)) log.add("mod:" + ((RegisterEvent) e).getRegistryKey().location().getPath());
        });
        for (var key : List.of(Registries.BLOCK, Registries.ITEM, Registries.ENTITY_TYPE)) {
            RegisterEvent e = RegisterOrder1201.newEvent(key);
            registrar.accept(e);
            mod.accept(e);
        }
        assertEquals(30, log.size(), log.toString());
        for (int i = 0; i < log.size(); i += 2) {
            assertTrue(log.get(i).startsWith("registrar:") && log.get(i + 1).startsWith("mod:"), log.toString());
            assertEquals(log.get(i).substring("registrar:".length()), log.get(i + 1).substring("mod:".length()), log.toString());
        }
        List<String> order = new ArrayList<>();
        for (int i = 0; i < log.size(); i += 2) order.add(log.get(i).substring("registrar:".length()));
        assertTrue(order.indexOf("worldgen/configured_feature") < order.indexOf("worldgen/placed_feature"), order.toString());
        assertTrue(order.indexOf("worldgen/placed_feature") < order.indexOf("worldgen/biome"), order.toString());
        assertTrue(order.indexOf("worldgen/biome") < order.indexOf("worldgen/structure"), order.toString());
        assertTrue(order.indexOf("worldgen/template_pool") < order.indexOf("worldgen/structure"), order.toString());
        assertTrue(order.indexOf("worldgen/structure") < order.indexOf("worldgen/structure_set"), order.toString());
        assertTrue(order.indexOf("worldgen/density_function") < order.indexOf("worldgen/noise_settings"), order.toString());
    }

    private static boolean worldgen(Event e) {
        return org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.isStandIn(((RegisterEvent) e).getRegistry());
    }
}
