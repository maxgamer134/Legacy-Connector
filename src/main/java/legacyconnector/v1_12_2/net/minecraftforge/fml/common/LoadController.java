package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import java.util.AbstractMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * FML's loading state machine. Its master bus receives each state event once, and {@code eventChannels} maps a mod id to the Guava bus
 * that delivers that mod's lifecycle events (preInit, init, ...), and libraries reach it by reflection through
 * {@code Loader.modController} to register their own lifecycle handlers for a mod (SuperMartijn642's Core Lib).
 */
public class LoadController {
    /** FML's field for the loader it belongs to (mods' mixins read it). */
    private final Loader loader;

    /** For a controller without a loader of its own (tests): the game's is asked when needed. */
    public LoadController() {
        this(null);
    }

    public LoadController(Loader loader) {
        this.loader = loader;
    }

    /** Forge's package-to-container index, also read reflectively by legacy libraries. */
    private final com.google.common.collect.ListMultimap<String, ModContainer> packageOwners =
            com.google.common.collect.ArrayListMultimap.create();

    void mcc$buildPackageOwners() {
        mcc$buildPackageOwners(Loader.instance().getModList());
    }

    void mcc$buildPackageOwners(Iterable<ModContainer> containers) {
        packageOwners.clear();
        for (ModContainer container : containers) {
            if (!container.isImmutable() && container.getMod() != null) {
                for (String name : container.getOwnedPackages()) packageOwners.put(name, container);
            }
        }
    }
    /** Mod id to the container's lifecycle bus, read live (containers are created while mods are discovered). */
    private final Map<String, com.google.common.eventbus.EventBus> eventChannels = new AbstractMap<>() {
        @Override
        public com.google.common.eventbus.EventBus get(Object key) {
            ModContainer c = key instanceof String id ? Loader.instance().getIndexedModList().get(id) : null;
            return c instanceof org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122 legacy ? legacy.mcc$bus() : null;
        }

        @Override
        public Set<Entry<String, com.google.common.eventbus.EventBus>> entrySet() {
            Map<String, com.google.common.eventbus.EventBus> out = new LinkedHashMap<>();
            for (ModContainer c : Loader.instance().getModList()) {
                if (c instanceof org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122 legacy) out.put(c.getModId(), legacy.mcc$bus());
            }
            return out.entrySet();
        }
    };

    private final com.google.common.eventbus.EventBus masterChannel =
            new org.kylebeep.legacyconnector.core.event.MasterBus(legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLEvent.class);
    /** The state event posted last; {@link #mcc$afterMods} hands it to the listeners that come after the mods. */
    private volatile Object mcc$late;

    /**
     * The mods in the order FML hands them each loading step. A mod moves itself in it by writing the field, and the steps after that follow it: see
     * {@link #mcc$steps}.
     */
    private java.util.List<ModContainer> activeModList = java.util.List.of();

    public java.util.List<ModContainer> getActiveModList() {
        return activeModList;
    }

    /** The mods are about to be constructed. */
    void mcc$activate(java.util.Collection<ModContainer> mods) {
        activeModList = new java.util.ArrayList<>(mods);
    }

    /**
     * The entries in the order of {@link #activeModList}. An entry the list does not name (another version's mod) keeps its place, and so does every
     * entry as long as no mod changed the list.
     *
     * @param container an entry's container, or null
     */
    <T> java.util.List<T> mcc$steps(java.util.List<T> entries, java.util.function.Function<T, ModContainer> container) {
        java.util.Map<ModContainer, Integer> places = new java.util.IdentityHashMap<>();
        for (ModContainer mod : java.util.List.copyOf(activeModList)) places.putIfAbsent(mod, places.size());
        java.util.List<T> moved = new java.util.ArrayList<>();
        for (T entry : entries) if (places.containsKey(container.apply(entry))) moved.add(entry);
        moved.sort(java.util.Comparator.comparing(entry -> places.get(container.apply(entry))));
        java.util.Iterator<T> next = moved.iterator();
        java.util.List<T> out = new java.util.ArrayList<>(entries.size());
        for (T entry : entries) out.add(places.containsKey(container.apply(entry)) ? next.next() : entry);
        return out;
    }
    /**
     * FML's field for the mod whose code runs (registrations are attributed to it). One for the game, so it is static here; mods that read it and
     * put another mod's container into it by reflection (to register an entry under that mod) find it as in FML.
     */
    private static volatile ModContainer activeContainer;

    public static ModContainer mcc$active() {
        return activeContainer;
    }

    public static void mcc$setActive(ModContainer container) {
        activeContainer = container;
    }

    /** Forge's global phase entry point. The platform separately dispatches per-mod events with each mod's metadata. */
    public void distributeStateMessage(LoaderState state, Object... eventData) {
        if (!state.hasEvent()) return;
        mcc$post(state.getEvent(eventData));
    }

    /** An event of the loading sequence, to what hears it before the mods; {@link #mcc$afterMods} follows. */
    void mcc$post(Object event) {
        mcc$late = event;
        ((org.kylebeep.legacyconnector.core.event.MasterBus) masterChannel).beforeMods(event);
    }

    /** The last mod has heard the state's event. */
    void mcc$afterMods() {
        Object event = mcc$late;
        mcc$late = null;
        if (event != null) ((org.kylebeep.legacyconnector.core.event.MasterBus) masterChannel).afterMods(event);
    }

    /** The container whose event is being delivered. */
    public ModContainer activeContainer() {
        return Loader.instance().activeModContainer();
    }

    public LoaderState getState() {
        return Loader.instance().getLoaderState();
    }
}
