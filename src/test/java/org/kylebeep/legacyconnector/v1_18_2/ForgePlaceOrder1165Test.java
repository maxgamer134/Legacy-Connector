package org.kylebeep.legacyconnector.v1_18_2;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge 36 posted the registry events after blocks and items by name: worldgen/block_placer_type and worldgen/decorator before worldgen/feature,
 * whose handlers configure features with the mod's decorators. The layer's registries for those two get their legacy event at that place, once.
 */
class ForgePlaceOrder1165Test {
    private static ResourceKey<? extends Registry<?>> layer(String path) {
        return ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", path));
    }

    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** The legacy events as they go out while NeoForge fires its own in its own order: blocks, items, then what reads them as on Forge. */
    @Test
    @SuppressWarnings("unchecked")
    void theLegacyEventsGoOutInForgesOrder() throws ReflectiveOperationException {
        String[] flags = {"blocksPosted", "itemsPosted", "afterItemsPosted", "professionsHeld", "pointsPosted", "paintingsPosted"};
        var posted = new java.util.ArrayList<String>();
        java.util.function.Consumer<Object> hook = e -> posted.add(((legacyconnector.v1_20_1.net.minecraftforge.event.RegistryEvent.Register<?>) e).getName().getPath());
        var hooks = (List<Object>) field("AFTER_DISPATCH").get(null);
        for (String flag : flags) assertEquals(false, field(flag).getBoolean(null), flag);
        var mods = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        mods.setAccessible(true);
        Object before = mods.get(null);
        Registry1182.afterDispatch(hook);
        var context = net.neoforged.fml.ModLoadingContext.get();
        try {
            context.setActiveContainer(game());
            var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
            loaded.setAccessible(true);
            loaded.invoke(net.neoforged.fml.ModList.of(List.of(), List.of()), List.of());
            for (ResourceLocation name : net.neoforged.neoforge.registries.GameData.getRegistrationOrder()) {
                if (!name.getNamespace().equals("minecraft") || name.getPath().startsWith("worldgen/")) continue;
                ResourceKey<? extends Registry<?>> key = ResourceKey.createRegistryKey(name);
                Registry1182.afterItems(key, List.of());
                Registry1182.post(key, List.of());
                Registry1182.postLate(List.of(), key);
            }
        } finally {
            hooks.remove(hook);
            context.setActiveContainer(null);
            mods.set(null, before);
            for (String flag : flags) field(flag).setBoolean(null, false);
        }
        assertEquals(List.of("block", "attribute", "item", "entity_type", "fluid", "mob_effect", "sound_event", "potion"),
                posted.stream().filter(n -> !n.equals("painting_variant")).limit(8).toList(), posted.toString());
        assertEquals(List.of("point_of_interest_type", "villager_profession"), posted.stream().filter(n -> n.startsWith("point") || n.startsWith("villager_p")).toList());
        assertEquals(posted.size(), new java.util.HashSet<>(posted).size(), "each once: " + posted);
    }

    /** The game's own container: the active one while the events of the registries go out, which a unit test has none of. */
    private static net.neoforged.fml.ModContainer game() {
        var type = net.neoforged.neoforgespi.language.IModInfo.class;
        var info = (net.neoforged.neoforgespi.language.IModInfo) java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getModId", "getNamespace", "toString" -> "minecraft";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> method.getReturnType() == boolean.class ? false : method.getReturnType() == int.class ? 0 : null;
                });
        return new net.neoforged.fml.ModContainer(info) {
            @Override
            public net.neoforged.bus.api.IEventBus getEventBus() {
                return null;
            }
        };
    }

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var f = Registry1182.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** Forge named the registry {@code minecraft:motive}; NeoForge posts no event for paintings, so theirs goes out before the next one by name. */
    @Test
    void paintingsComeAfterItemsAtTheirForgeName() {
        assertEquals(false, Registry1182.paintingsDueBefore(Registries.SOUND_EVENT, false), "before the items");
        assertEquals(false, Registry1182.paintingsDueBefore(Registries.ITEM, true));
        assertEquals(false, Registry1182.paintingsDueBefore(Registries.MENU, true), "minecraft:menu sorts before");
        assertEquals(true, Registry1182.paintingsDueBefore(Registries.PARTICLE_TYPE, true));
        assertEquals(true, Registry1182.paintingsDueBefore(Registries.FEATURE, true));
    }

    @Test
    void decoratorsAndBlockPlacersGoOutBeforeTheFeatureEventOnce() {
        Registry1182.FORGE_PLACE_POSTED.clear();
        try {
            assertEquals(List.of(), Registry1182.dueBefore(Registries.ITEM), "minecraft:item sorts before them");
            assertEquals(List.of(layer("block_placer_type_1171")), Registry1182.dueBefore(Registries.CARVER));
            assertEquals(List.of(layer("decorator_1171")), Registry1182.dueBefore(Registries.FEATURE));
            assertEquals(List.of(), Registry1182.dueBefore(Registries.FEATURE), "posted once");
            assertEquals(List.of(), Registry1182.dueBefore(layer("decorator_1171")), "its own event triggers nothing");
            Registry1182.FORGE_PLACE_POSTED.clear();
            assertEquals(List.of(layer("block_placer_type_1171"), layer("decorator_1171")), Registry1182.dueBefore(Registries.FEATURE),
                    "both at once, in Forge's order");
        } finally {
            Registry1182.FORGE_PLACE_POSTED.clear();
        }
    }
}
