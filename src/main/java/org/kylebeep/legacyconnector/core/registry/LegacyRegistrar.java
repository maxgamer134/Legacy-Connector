package org.kylebeep.legacyconnector.core.registry;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyLifecycle;

/**
 * All legacy registrations go through here. Legacy mods register imperatively (GameRegistry.registerBlock in
 * preInit or even init), so the whole legacy loading sequence runs inside NeoForge's registration window,
 * while every built-in registry is unfrozen, and entries are written straight into the registries.
 */
public final class LegacyRegistrar {
    private LegacyRegistrar() {}

    public static <T> T register(Registry<T> registry, ResourceLocation id, T value) {
        if (!LegacyLifecycle.isRegistrationOpen() && registry instanceof MappedRegistry<?> mapped && isFrozen(mapped) && LegacyLifecycle.isDeferredPhase()) {
            // a postInit that waited for the native mods' common setup: the registries are frozen by now, so the entry is left out (and counted)
            org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.LATE_REGISTRATION,
                    id.getNamespace(), id + " in " + registry.key().location(), "registered in a postInit that ran after native mods' common setup");
            return value;
        }
        if (!LegacyLifecycle.isRegistrationOpen() && registry instanceof MappedRegistry<?> mapped && isFrozen(mapped)) {
            throw new IllegalStateException("Legacy mod registered " + id + " into " + registry.key().location()
                    + " after registries were frozen. Legacy registrations are only possible during preInit/init/postInit.");
        }
        if (registry.containsKey(id)) {
            // Legacy FML tolerated (and warned about) duplicate names; the modern registry would throw.
            org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("Duplicate legacy registration of {} in {}; keeping the first (dropped {})", id, registry.key().location(),
                    value instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder h && h.legacyItem() != null ? h.legacyItem().getClass().getName() : value.getClass().getName());
            return registry.get(id);
        }
        return Registry.register(registry, id, value);
    }

    /**
     * Registers more kinds (subtypes) of a block's item after the first ones. NeoForge gives a block the item registered last ({@code Item.byBlock},
     * {@code Block.asItem}), so a kind that comes late would become the block's own item: the block keeps the one it has.
     */
    public static void lateKinds(net.minecraft.world.level.block.Block block, Runnable register) {
        var own = net.minecraft.world.item.Item.BY_BLOCK.get(block);
        register.run();
        if (own != null) net.minecraft.world.item.Item.BY_BLOCK.put(block, own);
    }

    /**
     * The id of a second legacy object whose own name the layer made into {@code id}, which another one holds: the first of {@code id_lc2},
     * {@code id_lc3}... that is no block, no item and not {@linkplain org.kylebeep.legacyconnector.core.NameMappings#reserved spoken for}. (A bare
     * number is a subtype's, or part of a mod's own name: such an id could later be asked for.)
     * The first keeps {@code id}; registration order decides, the same at every start.
     */
    public static ResourceLocation ownId(ResourceLocation id) {
        for (int n = 2; ; n++) {
            ResourceLocation free = id.withSuffix("_lc" + n);
            if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(free) && !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(free)
                    && !org.kylebeep.legacyconnector.core.NameMappings.reserved(free)) {
                org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("{} is the id of other legacy content; registered as {}", id, free);
                return free;
            }
        }
    }

    /**
     * Blocks/items a legacy mod constructed but never got registered (the mod failed half-way, or registered a
     * duplicate name) still own an "intrusive holder", and 1.21 refuses to freeze a registry with orphans. Drop the
     * orphans that belong to legacy content once legacy loading is over.
     */
    public static int discardOrphans() {
        int removed = 0;
        for (Registry<?> registry : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
            if (!(registry instanceof MappedRegistry<?> mapped)) continue;
            try {
                java.lang.reflect.Field f = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
                f.setAccessible(true);
                java.util.Map<?, ?> orphans = (java.util.Map<?, ?>) f.get(mapped);
                if (orphans == null) continue;
                var it = orphans.keySet().iterator();
                while (it.hasNext()) {
                    Object value = it.next();
                    if (isLegacyContent(value)) {
                        it.remove();
                        removed++;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("Legacy Connector").debug("Cannot inspect {} for orphaned legacy entries", registry.key(), e);
            }
        }
        return removed;
    }

    /**
     * Writes the keys of the legacy blocks, items and mob effects to {@code .legacyconnector/registry-keys.txt}. A client that the server
     * kicks with "registries with unknown keys" and that server each write one; a diff of the two names the differing keys.
     */
    public static void dumpLegacyKeys() {
        try {
            java.util.TreeSet<String> lines = new java.util.TreeSet<>();
            for (Registry<?> registry : java.util.List.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK,
                    net.minecraft.core.registries.BuiltInRegistries.ITEM, net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT)) {
                for (var e : registry.entrySet()) {
                    if (isLegacyContent(e.getValue())) lines.add(registry.key().location().getPath() + " " + e.getKey().location());
                }
            }
            java.nio.file.Path file = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("registry-keys.txt");
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.write(file, lines);
            org.slf4j.LoggerFactory.getLogger("Legacy Connector").info("Wrote {} legacy registry keys to {}", lines.size(), file);
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("Legacy Connector").debug("Could not write the legacy registry key list", e);
        }
    }

    private static boolean isLegacyContent(Object value) {
        String n = value.getClass().getName();
        if (n.startsWith("org.kylebeep.legacyconnector.") || n.startsWith("legacyconnector.") || n.startsWith("legacyconnector_synth.")) return true;
        synchronized (LEGACY_BUILT) {
            return LEGACY_BUILT.contains(value);
        }
    }

    /** Objects a legacy mod built that had no registry holder in its version (see {@link #legacyBuilt}); weak, by identity. */
    private static final java.util.Set<Object> LEGACY_BUILT = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * An object a legacy mod built whose type had no registry holder in the mod's version ({@code BlockEntityType} before 1.21: a mod could build one
     * only to hand its factory around, never registering it). 1.21.1 gives it a holder at construction; if the mod never registers it, it is an orphan
     * the freeze refuses, so {@link #discardOrphans} drops it, as the mod's version never knew of it. A registered one is unaffected.
     */
    public static <T> T legacyBuilt(T value) {
        if (value != null) {
            synchronized (LEGACY_BUILT) {
                LEGACY_BUILT.add(value);
            }
        }
        return value;
    }

    /** Whether {@link #register} would leave an entry for this registry out or refuse it: legacy loading is over and the registry is closed. */
    public static boolean refuses(Registry<?> registry) {
        return !LegacyLifecycle.isRegistrationOpen() && isClosed(registry);
    }

    private static final java.util.Set<Class<?>> LATE_ENTITIES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * An entity class a legacy mod registered when the game took no more types. It can still be spawned, on a type that is never saved; said once per
     * class, as its entities are gone when their chunk is unloaded.
     */
    public static void lateEntity(Class<?> cls, String modId, String name) {
        if (!LATE_ENTITIES.add(cls)) return;
        org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("Entity {} ({}) of {} was registered after the game closed its registries: it can be spawned, but it is not saved with the world",
                name, cls.getName(), modId);
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.LATE_REGISTRATION,
                modId, cls.getName() + " in " + net.minecraft.core.registries.Registries.ENTITY_TYPE.location(), "entity registered after the registries closed: spawned, but not saved");
    }

    /** Whether the game takes no more entries for this registry. */
    public static boolean isClosed(Registry<?> registry) {
        return registry instanceof MappedRegistry<?> mapped && isFrozen(mapped);
    }

    private static boolean isFrozen(MappedRegistry<?> registry) {
        return registry.frozen; // made public by META-INF/accesstransformer.cfg
    }
}
